//! Everything the home screen shows, computed from the local database:
//! per-factor progress, status, nudges, ranking for this user, category cards, weekly history and reminders.

use crate::db::{self, EntryRow, LifeRow};
use crate::engine::Core;
use crate::error::{CoreError, Res};
use crate::models::Profile;
use crate::nutrients::{self, Cat, Nutrient, CATALOG};
use crate::profile as prof;
use crate::targets::{self, Target};
use crate::util::{round1, round2};
use chrono::{Duration, NaiveDate, Timelike};
use serde::Serialize;
use serde_json::{json, Value};
use std::cmp::Ordering;

#[derive(Serialize, Clone, Debug)]
pub struct Factor {
    pub id: String,
    pub name: String,
    pub unit: String,
    pub icon: String,
    pub category: String,
    pub consumed: f64,
    pub min: Option<f64>,
    pub max: Option<f64>,
    pub target: f64,
    /// consumed / target (can exceed 1.0)
    pub pct: f64,
    /// nodata | low | building | on_track | ok | near | over
    pub status: String,
    /// Share of today's food energy whose entries carry a value for this nutrient (0..1).
    pub coverage: f64,
    /// True when too many entries lack this nutrient to trust the total (no "low" alarms are raised).
    pub partial: bool,
    pub source: String,
    pub tip: String,
    pub nudge: Option<String>,
    pub score: f64,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub extra: Option<Value>,
}

pub struct Computed {
    pub factors: Vec<Factor>,
    pub profile: Profile,
    pub entries: Vec<EntryRow>,
    pub expected: f64,
}

fn shift(date: &str, days: i64) -> String {
    NaiveDate::parse_from_str(date, "%Y-%m-%d")
        .map(|d| (d + Duration::days(days)).format("%Y-%m-%d").to_string())
        .unwrap_or_else(|_| date.to_string())
}

fn fmt(x: f64) -> String {
    if x.abs() >= 100.0 || (x - x.round()).abs() < 0.05 {
        format!("{:.0}", x)
    } else {
        format!("{:.1}", x)
    }
}

/// How much of a cumulative daily target should be done by now (06:00 to 22:00). Past days: 100%.
fn expected_fraction(core: &Core, date: &str) -> f64 {
    if date != core.today() {
        return 1.0;
    }
    let n = core.now_local();
    let h = n.hour() as f64 + n.minute() as f64 / 60.0;
    ((h - 6.0) / 16.0).clamp(0.05, 1.0)
}

fn life_value(kind: &str, rows: &[&LifeRow]) -> Option<f64> {
    if rows.is_empty() {
        return None;
    }
    Some(match kind {
        "water" | "activity" => rows.iter().map(|r| r.value).sum(),
        "steps" => rows.iter().map(|r| r.value).fold(0.0, f64::max),
        _ => rows.iter().max_by_key(|r| r.ts).map(|r| r.value).unwrap_or(0.0), // sleep: latest log
    })
}

fn status_of(consumed: f64, min: Option<f64>, max: Option<f64>, expected: f64, has_data: bool, partial: bool) -> &'static str {
    if !has_data {
        return "nodata";
    }
    if let Some(mx) = max {
        if consumed > mx {
            return "over";
        }
    }
    match (min, max) {
        (Some(mn), _) => {
            let pct = consumed / mn.max(1e-9);
            if pct >= 1.0 {
                "ok"
            } else if pct >= expected * 0.8 {
                "on_track"
            } else if pct >= expected * 0.5 || partial {
                "building"
            } else {
                "low"
            }
        }
        (None, Some(mx)) => {
            if consumed > mx * 0.85 {
                "near"
            } else {
                "ok"
            }
        }
        _ => "nodata",
    }
}

fn boost(id: &str, p: &Profile) -> f64 {
    let cond = p.conditions.join(" ").to_lowercase();
    let has = |words: &[&str]| words.iter().any(|w| cond.contains(w));
    let mut b = 0.0;
    let mut add = |ids: &[&str], v: f64| {
        if ids.contains(&id) {
            b += v;
        }
    };
    if has(&["diabet", "sugar"]) {
        add(&["sugars", "carbs", "fibre", "energy"], 0.6);
    }
    if has(&["hypertens", "blood pressure", "bp"]) {
        add(&["sodium", "potassium", "magnesium"], 0.6);
    }
    if has(&["anaem", "anem", "low hemoglobin", "low haemoglobin"]) {
        add(&["iron", "b12", "folate", "vit_c"], 0.6);
    }
    if has(&["cholesterol", "heart", "cardio"]) {
        add(&["sat_fat", "fibre", "fat", "sodium"], 0.6);
    }
    if has(&["thyroid"]) {
        add(&["selenium", "zinc"], 0.4);
    }
    if has(&["osteopor", "bone", "arthritis"]) {
        add(&["calcium", "vit_d", "vit_k", "magnesium"], 0.6);
    }
    if has(&["kidney", "ckd"]) {
        add(&["sodium", "potassium", "phosphorus", "protein"], 0.6);
    }
    if has(&["pcos", "pcod"]) {
        add(&["fibre", "sugars", "carbs"], 0.4);
    }
    if has(&["obes", "overweight"]) || p.goal == "lose" {
        add(&["energy", "fibre", "sugars", "protein"], 0.4);
    }
    if p.goal == "gain" {
        add(&["energy", "protein"], 0.4);
    }
    if matches!(p.diet.as_str(), "veg" | "vegan" | "eggetarian") {
        add(&["b12", "iron", "protein", "zinc", "vit_d"], 0.4);
    }
    if p.diet == "vegan" {
        add(&["calcium"], 0.3);
    }
    if p.gender == "female" {
        add(&["iron", "calcium", "folate"], 0.2);
    }
    b
}

fn nudge_for(n: &Nutrient, status: &str, consumed: f64, pct: f64, partial: bool, expected: f64, max: Option<f64>, target: f64) -> Option<String> {
    let pct_i = (pct * 100.0).round() as i64;
    match (status, n.id) {
        ("over", _) => Some(format!(
            "{} is over your daily limit: {} of {} {}.",
            n.name,
            fmt(consumed),
            fmt(max.unwrap_or(0.0)),
            n.unit
        )),
        ("low", "water") => Some(format!("You've had {} ml of water so far, target {} ml. Have a glass now.", fmt(consumed), fmt(target))),
        ("low", "activity") | ("low", "steps") if expected >= 0.6 => {
            Some(format!("Only {}% of your {} target so far. A short walk would help.", pct_i, n.name.to_lowercase()))
        }
        ("low", "sleep") => Some(format!("You slept {} h, under your target. Try an earlier night.", fmt(consumed))),
        ("low", _) if n.food && !partial && expected >= 0.55 => Some(format!(
            "Only {}% of your {} target so far. Try: {}.",
            pct_i,
            n.name.to_lowercase(),
            n.sources
        )),
        _ => None,
    }
}

pub fn compute(core: &Core, date: &str) -> Res<Computed> {
    let p = prof::load(core)?;
    let tg: Vec<Target> = targets::ensure(core)?;
    let prio = targets::priority(core);
    let entries = core.with_db(|c| db::entries_for_date(c, date))?;
    let life = core.with_db(|c| db::lifestyle_between(c, date, date))?;
    let latest_w = core.with_db(|c| db::latest_weight(c, date))?;
    let week_ago_w = core.with_db(|c| db::latest_weight(c, &shift(date, -7)))?;
    let expected = expected_fraction(core, date);
    let asian = prof::is_asian(&p.country);

    let weight_of = |e: &EntryRow| e.nutrients.get("energy").copied().unwrap_or(0.0).max(10.0);
    let total_w: f64 = entries.iter().map(weight_of).sum();

    let mut factors: Vec<Factor> = Vec::new();
    for n in CATALOG {
        let tgt = tg.iter().find(|t| t.id == n.id).cloned();
        let (mut min, mut max, source) = match &tgt {
            Some(t) => (t.min, t.max, t.source.clone()),
            None => (None, None, String::new()),
        };

        let mut coverage = 1.0;
        let (consumed, has_data) = if n.food {
            let sum: f64 = entries.iter().map(|e| e.nutrients.get(n.id).copied().unwrap_or(0.0)).sum();
            let cov_w: f64 = entries.iter().filter(|e| e.nutrients.contains_key(n.id)).map(weight_of).sum();
            coverage = if total_w > 0.0 { cov_w / total_w } else { 1.0 };
            (sum, !entries.is_empty())
        } else if n.id == "weight" {
            (latest_w.unwrap_or(0.0), latest_w.is_some())
        } else {
            let rows: Vec<&LifeRow> = life.iter().filter(|r| r.kind == n.id).collect();
            let v = life_value(n.id, &rows);
            (v.unwrap_or(0.0), v.is_some())
        };

        let mut extra: Option<Value> = None;
        let (target, pct, status, partial);
        if n.id == "weight" {
            let (lo, hi) = prof::healthy_weight_range(p.height_cm, asian);
            let (lo, hi) = (round1(lo), round1(hi));
            min = Some(lo);
            max = Some(hi);
            target = round1((lo + hi) / 2.0);
            let inside = has_data && consumed >= lo && consumed <= hi;
            status = if !has_data { "nodata" } else if inside { "ok" } else { "near" };
            pct = if inside { 1.0 } else { 0.6 };
            partial = false;
            let bmi = round1(prof::bmi(consumed, p.height_cm));
            extra = Some(json!({
                "bmi": bmi,
                "bmi_category": prof::bmi_category(bmi, asian),
                "delta_7d": match (latest_w, week_ago_w) { (Some(a), Some(b)) => Some(round1(a - b)), _ => None },
                "healthy_min": lo, "healthy_max": hi,
            }));
        } else {
            let tv = tgt.as_ref().map(|t| t.value()).unwrap_or(0.0);
            target = tv;
            pct = if tv > 0.0 { consumed / tv } else { 0.0 };
            partial = n.food && !entries.is_empty() && coverage < 0.7;
            let exp = if n.id == "sleep" { 1.0 } else { expected };
            status = status_of(consumed, min, max, exp, has_data, partial);
        }

        let nudge = nudge_for(n, status, consumed, pct, partial, expected, max, target);
        let mut score = n.weight as f64 + boost(n.id, &p);
        if prio.iter().any(|x| x == n.id) {
            score += 1.0;
        }
        match status {
            "low" => score += 0.5,
            "over" => score += 0.6,
            "near" => score += 0.2,
            _ => {}
        }

        factors.push(Factor {
            id: n.id.into(),
            name: n.name.into(),
            unit: n.unit.into(),
            icon: n.icon.into(),
            category: n.cat.id().into(),
            consumed: round2(consumed),
            min,
            max,
            target: round2(target),
            pct: round2(pct),
            status: status.into(),
            coverage: round2(coverage),
            partial,
            source,
            tip: n.sources.into(),
            nudge,
            score: round2(score),
            extra,
        });
    }
    factors.sort_by(|a, b| b.score.partial_cmp(&a.score).unwrap_or(Ordering::Equal));
    Ok(Computed { factors, profile: p, entries, expected })
}

fn is_good(status: &str) -> bool {
    matches!(status, "ok" | "on_track")
}

fn headline(fs: &[Factor]) -> String {
    if fs.iter().all(|f| f.status == "nodata") {
        return "Nothing logged yet".into();
    }
    if let Some(f) = fs.iter().find(|f| f.status == "over") {
        return format!("{} is over the limit", f.name);
    }
    if let Some(f) = fs.iter().find(|f| f.nudge.is_some()) {
        return format!("{} is running low", f.name);
    }
    "On track so far".into()
}

fn mini(f: &Factor) -> Value {
    json!({ "id": f.id, "name": f.name, "unit": f.unit, "consumed": f.consumed, "target": f.target, "pct": f.pct })
}

pub fn build(core: &Core, date: &str) -> Res<Value> {
    let c = compute(core, date)?;
    let get = |id: &str| c.factors.iter().find(|f| f.id == id).cloned();

    let mut cats: Vec<Value> = Vec::new();
    let mut attention_flags: Vec<bool> = Vec::new();
    for cat in Cat::ALL {
        let fs: Vec<Factor> = c.factors.iter().filter(|f| f.category == cat.id()).cloned().collect(); // already ranked
        let with_data: Vec<&Factor> = fs.iter().filter(|f| f.status != "nodata").take(6).collect();
        let ring = if with_data.is_empty() {
            0.0
        } else {
            with_data.iter().map(|f| f.pct.min(1.0)).sum::<f64>() / with_data.len() as f64
        };
        let attention = fs.iter().any(|f| f.nudge.is_some() || f.status == "over");
        attention_flags.push(attention);
        cats.push(json!({
            "id": cat.id(), "title": cat.title(), "icon": cat.icon(), "color": cat.color(),
            "ring_pct": round2(ring),
            "on_track": fs.iter().filter(|f| is_good(&f.status)).count(),
            "total": fs.len(),
            "headline": headline(&fs),
            "attention": attention,
            "factors": fs,
        }));
    }
    // Cards that need attention move to the top; order is otherwise stable.
    let mut idx: Vec<usize> = (0..cats.len()).collect();
    idx.sort_by_key(|i| !attention_flags[*i]);
    let cats: Vec<Value> = idx.into_iter().map(|i| cats[i].clone()).collect();

    let for_you: Vec<&Factor> = c.factors.iter().filter(|f| f.id != "energy").take(8).collect();
    let coach = if c.entries.is_empty() {
        "Tell me what you've eaten today and I'll track it for you.".to_string()
    } else if let Some(n) = c.factors.iter().find_map(|f| f.nudge.clone()) {
        n
    } else {
        "You're on track so far. Keep it up.".to_string()
    };

    let weight = get("weight");
    let (bmi, bmi_cat) = match weight.as_ref().and_then(|w| w.extra.as_ref()) {
        Some(e) => (e["bmi"].as_f64().unwrap_or(c.profile.bmi), e["bmi_category"].as_str().unwrap_or("").to_string()),
        None => (c.profile.bmi, c.profile.bmi_category.clone()),
    };

    let macros: Vec<Value> = ["protein", "carbs", "fat"].iter().filter_map(|id| get(id)).map(|f| mini(&f)).collect();
    Ok(json!({
        "date": date,
        "summary": {
            "kcal": get("energy").map(|f| mini(&f)),
            "macros": macros,
            "coach": coach,
            "bmi": bmi,
            "bmi_category": bmi_cat,
            "meals_logged": c.entries.len(),
        },
        "categories": cats,
        "for_you": for_you,
    }))
}

pub fn meals(core: &Core, date: &str) -> Res<Value> {
    let entries = core.with_db(|c| db::entries_for_date(c, date))?;
    let list: Vec<Value> = entries
        .iter()
        .map(|e| {
            let g = |k: &str| e.nutrients.get(k).copied().unwrap_or(0.0).round();
            json!({
                "id": e.id, "ts": e.ts, "meal": e.meal, "name": e.name, "grams": e.grams,
                "quantity": e.quantity, "unit": e.unit, "kcal": g("energy"), "protein": g("protein"),
                "carbs": g("carbs"), "fat": g("fat"), "estimated": e.estimated, "packaged": e.packaged,
                "source": e.source, "note": e.note,
            })
        })
        .collect();
    Ok(json!(list))
}

/// One short block for the AI prompt: what is logged today and where the user stands.
pub fn compact(core: &Core, date: &str) -> Res<String> {
    let c = compute(core, date)?;
    if c.entries.is_empty() {
        return Ok("ALREADY LOGGED TODAY: nothing.\nTODAY'S PROGRESS: nothing logged yet.".into());
    }
    let logged = c
        .entries
        .iter()
        .map(|e| format!("- {} {} g ({})", e.name, fmt(e.grams), e.meal))
        .collect::<Vec<_>>()
        .join("\n");
    let progress = c
        .factors
        .iter()
        .filter(|f| f.status != "nodata" && !f.partial)
        .take(12)
        .map(|f| format!("{} {}% ({}/{} {})", f.id, (f.pct * 100.0).round(), fmt(f.consumed), fmt(f.target), f.unit))
        .collect::<Vec<_>>()
        .join("; ");
    Ok(format!("ALREADY LOGGED TODAY:\n{logged}\nTODAY'S PROGRESS (share of daily target): {progress}"))
}

pub fn reminders(core: &Core) -> Res<Value> {
    let date = core.today();
    let c = compute(core, &date)?;
    let hour = core.now_local().hour();
    let mut out: Vec<Value> = Vec::new();
    if !(8..22).contains(&hour) {
        return Ok(json!(out));
    }
    if let Some(w) = c.factors.iter().find(|f| f.id == "water") {
        if w.target > 0.0 && w.pct < c.expected * 0.6 {
            out.push(json!({
                "id": "water", "title": "Time for some water",
                "body": format!("You've had {} ml of {} ml today.", fmt(w.consumed), fmt(w.target)),
            }));
        }
    }
    if c.entries.is_empty() && hour >= 10 {
        out.push(json!({ "id": "log_meals", "title": "What have you eaten today?", "body": "Tell me and I'll log it for you." }));
    }
    if hour >= 17 {
        for f in c.factors.iter().filter(|f| f.nudge.is_some() && f.category != "hydration").take(2) {
            out.push(json!({ "id": format!("nutrient_{}", f.id), "title": format!("{} check", f.name), "body": f.nudge }));
        }
    }
    Ok(json!(out))
}

/// Daily values for one factor over the last `days` days, for the detail chart.
pub fn history(core: &Core, id: &str, days: i64) -> Res<Value> {
    let n = nutrients::find(id).ok_or_else(|| CoreError::msg("Unknown health factor."))?;
    let days = days.clamp(2, 60);
    let today = core.today();
    let from = shift(&today, -(days - 1));
    let entries = core.with_db(|c| db::entries_between(c, &from, &today))?;
    let life = core.with_db(|c| db::lifestyle_between(c, &from, &today))?;
    let mut carry = core.with_db(|c| db::latest_weight(c, &shift(&from, -1)))?;
    let mut points: Vec<Value> = Vec::new();
    for i in 0..days {
        let d = shift(&from, i);
        let value = if n.food {
            entries.iter().filter(|e| e.date == d).map(|e| e.nutrients.get(n.id).copied().unwrap_or(0.0)).sum::<f64>()
        } else {
            let rows: Vec<&LifeRow> = life.iter().filter(|r| r.date == d && r.kind == n.id).collect();
            if n.id == "weight" {
                if let Some(v) = life_value("weight", &rows) {
                    carry = Some(v);
                }
                carry.unwrap_or(0.0)
            } else {
                life_value(n.id, &rows).unwrap_or(0.0)
            }
        };
        points.push(json!({ "date": d, "value": round2(value) }));
    }
    let target = targets::ensure(core)?.iter().find(|t| t.id == id).map(|t| t.value()).unwrap_or(0.0);
    Ok(json!({ "id": id, "name": n.name, "unit": n.unit, "target": round2(target), "points": points }))
}
