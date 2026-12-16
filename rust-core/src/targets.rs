//! Daily targets. Two layers:
//!  1. `baseline`: deterministic reference values computed from the profile (works offline, no AI).
//!  2. `refresh`: the AI, grounded by web snippets, adjusts the baseline for the user's country, age, sex,
//!     diet and conditions. Its numbers are sanity-checked against the baseline before they are saved.
//!
//! The baseline uses well-known reference values (WHO/FAO for macros, sodium, potassium, activity; NIH ODS adult
//! RDAs for vitamins and minerals). They are approximate and adult-oriented: pregnancy, lactation, children and
//! medical conditions are only handled through the AI refinement and should be reviewed by a professional.

use crate::db;
use crate::engine::Core;
use crate::error::{CoreError, Res};
use crate::models::{ChatMsg, Profile};
use crate::nutrients::{self, CATALOG};
use crate::profile as prof;
use crate::util;
use crate::websearch;
use serde::{Deserialize, Serialize};
use serde_json::{json, Value};

#[derive(Serialize, Deserialize, Clone, Debug)]
pub struct Target {
    pub id: String,
    pub min: Option<f64>,
    pub max: Option<f64>,
    pub source: String,
}

impl Target {
    /// The single number used for progress rings.
    pub fn value(&self) -> f64 {
        match (self.min, self.max) {
            (Some(a), Some(b)) => (a + b) / 2.0,
            (Some(a), None) => a,
            (None, Some(b)) => b,
            _ => 0.0,
        }
    }
}

fn t(id: &str, min: Option<f64>, max: Option<f64>, source: &str) -> Target {
    Target { id: id.to_string(), min, max, source: source.to_string() }
}

pub fn daily_energy(p: &Profile) -> f64 {
    let (w, h, a) = (p.weight_kg, p.height_cm, p.age as f64);
    let base = 10.0 * w + 6.25 * h - 5.0 * a;
    let bmr = match p.gender.as_str() {
        "male" => base + 5.0,
        "female" => base - 161.0,
        _ => base - 78.0,
    };
    let mult = match p.activity.as_str() {
        "sedentary" => 1.2,
        "light" => 1.375,
        "moderate" => 1.55,
        "active" => 1.725,
        "very_active" => 1.9,
        _ => 1.375,
    };
    let mut kcal = bmr * mult;
    match p.goal.as_str() {
        "lose" => kcal -= 500.0,
        "gain" => kcal += 300.0,
        _ => {}
    }
    let floor = if p.gender == "male" { 1500.0 } else { 1200.0 };
    kcal.max(floor).round()
}

pub fn baseline(p: &Profile) -> Vec<Target> {
    let g = |m: f64, f: f64| match p.gender.as_str() {
        "male" => m,
        "female" => f,
        _ => (m + f) / 2.0,
    };
    let age = p.age;
    let kcal = daily_energy(p);
    let asian = prof::is_asian(&p.country);
    let veg = matches!(p.diet.as_str(), "veg" | "vegan" | "eggetarian");
    let rda = "NIH ODS adult RDA (approx.)";
    let mut v: Vec<Target> = Vec::new();

    // Reference weight for protein: use the healthy-range top when BMI is high, to avoid overshooting.
    let (_, hi) = prof::healthy_weight_range(p.height_cm, asian);
    let ref_w = if p.weight_kg > hi { hi } else { p.weight_kg };
    let protein_per_kg = if age >= 65 { 1.0 } else { 0.83 };

    v.push(t("energy", Some((kcal * 0.9).round()), Some((kcal * 1.1).round()), "Mifflin-St Jeor estimate x activity"));
    v.push(t("protein", Some((protein_per_kg * ref_w).round()), None, "WHO/FAO safe level 0.83 g/kg (1.0 for 65+)"));
    v.push(t("carbs", Some((0.45 * kcal / 4.0).round()), Some((0.65 * kcal / 4.0).round()), "45-65% of energy (WHO/FAO, EFSA ranges)"));
    v.push(t("fat", Some((0.20 * kcal / 9.0).round()), Some((0.30 * kcal / 9.0).round()), "WHO: up to 30% of energy"));
    v.push(t("sat_fat", None, Some((0.10 * kcal / 9.0).round()), "WHO: under 10% of energy"));
    v.push(t("sugars", None, Some((0.10 * kcal / 4.0).round()), "WHO: free sugars under 10% of energy (app tracks total sugars)"));
    v.push(t("fibre", Some(25.0_f64.max((14.0 * kcal / 1000.0).round())), None, "WHO: at least 25 g"));
    v.push(t("sodium", None, Some(2000.0), "WHO: under 2,000 mg sodium (5 g salt)"));
    v.push(t("potassium", Some(3510.0), None, "WHO: at least 3,510 mg"));

    v.push(t("vit_a", Some(g(900.0, 700.0)), None, rda));
    v.push(t("vit_c", Some(g(90.0, 75.0)), None, rda));
    v.push(t("vit_d", Some(if age >= 71 { 20.0 } else { 15.0 }), None, rda));
    v.push(t("vit_e", Some(15.0), None, rda));
    v.push(t("vit_k", Some(g(120.0, 90.0)), None, rda));
    v.push(t("b1", Some(g(1.2, 1.1)), None, rda));
    v.push(t("b2", Some(g(1.3, 1.1)), None, rda));
    v.push(t("b3", Some(g(16.0, 14.0)), None, rda));
    v.push(t("b5", Some(5.0), None, rda));
    v.push(t("b6", Some(if age >= 51 { g(1.7, 1.5) } else { 1.3 }), None, rda));
    v.push(t("folate", Some(400.0), None, rda));
    v.push(t("b12", Some(2.4), None, rda));

    let calcium = if age < 19 { 1300.0 } else if (p.gender == "female" && age >= 51) || age >= 71 { 1200.0 } else { 1000.0 };
    v.push(t("calcium", Some(calcium), None, rda));
    let iron_base = if age < 19 { g(11.0, 15.0) } else if age >= 51 { 8.0 } else { g(8.0, 18.0) };
    let (iron, iron_src) = if veg {
        (iron_base * 1.8, "NIH ODS RDA x1.8 for plant-based iron (approx.)")
    } else {
        (iron_base, rda)
    };
    v.push(t("iron", Some((iron * 10.0).round() / 10.0), None, iron_src));
    let mg = if age < 19 { g(410.0, 360.0) } else if age <= 30 { g(400.0, 310.0) } else { g(420.0, 320.0) };
    v.push(t("magnesium", Some(mg), None, rda));
    v.push(t("phosphorus", Some(if age < 19 { 1250.0 } else { 700.0 }), None, rda));
    v.push(t("zinc", Some(if age < 19 { g(11.0, 9.0) } else { g(11.0, 8.0) }), None, rda));
    v.push(t("copper", Some(0.9), None, rda));
    v.push(t("manganese", Some(g(2.3, 1.8)), None, rda));
    v.push(t("selenium", Some(55.0), None, rda));

    v.push(t("water", Some(((35.0 * p.weight_kg).clamp(1500.0, 4000.0) / 50.0).round() * 50.0), None, "Approx. 35 ml per kg (no single WHO figure)"));
    let (smin, smax, ssrc) = if age < 18 {
        (8.0, 10.0, "AASM consensus for teens")
    } else if age >= 65 {
        (7.0, 8.0, "AASM/SRS consensus for 65+")
    } else {
        (7.0, 9.0, "AASM/SRS consensus for adults")
    };
    v.push(t("sleep", Some(smin), Some(smax), ssrc));
    v.push(t("activity", Some(30.0), None, "WHO: at least 150 min/week; 30 min a day is a practical target"));
    v.push(t("steps", Some(8000.0), None, "Common practical target, not a WHO figure"));
    v
}

/// Stored targets, or the baseline (saved) when none exist yet.
pub fn ensure(core: &Core) -> Res<Vec<Target>> {
    let stored = core.with_db(|c| db::load_targets(c))?;
    if !stored.is_empty() {
        return Ok(stored);
    }
    let p = prof::load(core)?;
    let b = baseline(&p);
    let ts = core.now_ts();
    core.with_db(|c| db::save_targets(c, ts, &b))?;
    Ok(b)
}

pub fn get_json(core: &Core) -> Res<Value> {
    let list = ensure(core)?;
    let priority = priority(core);
    Ok(json!({ "targets": list, "priority": priority }))
}

pub fn priority(core: &Core) -> Vec<String> {
    core.with_db(|c| db::get_setting(c, "priority"))
        .ok()
        .flatten()
        .and_then(|s| serde_json::from_str(&s).ok())
        .unwrap_or_default()
}

pub async fn refresh(core: &Core) -> Res<Value> {
    let p = prof::load(core)?;
    let base = ensure(core)?;
    let snippets = websearch::guideline_snippets(core, &p).await;

    let base_compact: Vec<Value> = base
        .iter()
        .map(|b| json!({"id": b.id, "min": b.min, "max": b.max}))
        .collect();
    let ids: String = CATALOG
        .iter()
        .filter(|n| n.food || matches!(n.id, "water" | "sleep" | "activity" | "steps"))
        .map(|n| format!("{} ({})", n.id, n.unit))
        .collect::<Vec<_>>()
        .join(", ");
    let web = if snippets.is_empty() {
        "(no web results available; use your own knowledge of the guidelines)".to_string()
    } else {
        snippets
            .iter()
            .map(|s| format!("- {} | {} | {}", s.title, s.snippet, s.url))
            .collect::<Vec<_>>()
            .join("\n")
    };

    let prompt = format!(
        "Using the profile, the baseline daily targets and the web snippets, return improved daily targets for this person \
         according to WHO guidance and the official guidelines of their country.\n\
         Return ONLY one JSON object: {{\"targets\":[{{\"id\":\"calcium\",\"min\":1000,\"max\":null,\"source\":\"ICMR-NIN 2020\"}}],\"priority\":[\"iron\",\"calcium\"],\"notes\":\"one short sentence\"}}\n\
         Rules: use only these ids and units: {ids}. Include a target only when you are confident it should differ from the baseline \
         for this person (age, sex, pregnancy or lactation, conditions, diet, country). \"min\" = at least, \"max\" = at most; use null when not applicable. \
         \"priority\" = up to 8 ids that matter most for this person. Name a real guideline as \"source\" (max 6 words); never invent one.\n\
         PROFILE: {profile}\nBASELINE: {baseline}\nWEB SNIPPETS:\n{web}",
        profile = serde_json::to_string(&p)?,
        baseline = serde_json::to_string(&base_compact)?,
    );
    let msgs = vec![
        ChatMsg::new("system", prof::system_prompt(&p)),
        ChatMsg::new("user", prompt),
    ];
    let raw = crate::providers::complete(core, &msgs, 1500).await?;
    let parsed = util::extract_json(&raw).ok_or_else(|| CoreError::msg("The AI did not return usable targets."))?;

    let mut changed: Vec<Target> = Vec::new();
    for item in parsed["targets"].as_array().cloned().unwrap_or_default() {
        let id = item["id"].as_str().unwrap_or("");
        let Some(b) = base.iter().find(|b| b.id == id) else { continue };
        if nutrients::find(id).is_none() {
            continue;
        }
        let min = item["min"].as_f64();
        let max = item["max"].as_f64();
        if min.is_none() && max.is_none() {
            continue;
        }
        // Sanity guard: reject numbers far from the baseline so a hallucination cannot set a silly target.
        let bv = b.value();
        let ok = |x: Option<f64>| x.map(|x| x >= 0.0 && (bv <= 0.0 || (x >= bv * 0.4 && x <= bv * 2.5))).unwrap_or(true);
        if !ok(min) || !ok(max) {
            continue;
        }
        let source = util::truncate(item["source"].as_str().unwrap_or("AI-refined guideline"), 60);
        changed.push(Target { id: id.to_string(), min, max, source });
    }

    let priority: Vec<String> = parsed["priority"]
        .as_array()
        .map(|a| a.iter().filter_map(|x| x.as_str()).filter(|x| nutrients::find(x).is_some()).map(|s| s.to_string()).take(8).collect())
        .unwrap_or_default();
    let ts = core.now_ts();
    let n = changed.len();
    core.with_db(|c| {
        db::save_targets(c, ts, &changed)?;
        db::set_setting(c, "priority", &serde_json::to_string(&priority)?)?;
        db::set_setting(c, "targets_refreshed", &ts.to_string())?;
        Ok(())
    })?;
    Ok(json!({
        "updated": n,
        "priority": priority,
        "notes": parsed["notes"].as_str().unwrap_or(""),
        "used_web": !snippets.is_empty(),
    }))
}
