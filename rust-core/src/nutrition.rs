//! Turns "2 boiled eggs" into nutrient numbers and a saved meal entry.
//!
//! Lookup order for a plain food (fast and light: nothing big is bundled):
//!   1. local cache (every earlier lookup is saved, so repeats are instant and work offline)
//!   2. India only: the small bundled seed table (data/seed_foods_in.json), gap-filled from USDA
//!   3. USDA FoodData Central web API (free; set a personal key for higher limits)
//!   4. AI estimate, always flagged as estimated
//! Packaged foods use the label values the user read out. Homemade dishes sum their ingredients.
//! To add a national table for another country, add a lookup step before USDA in `lookup`.

use crate::db::{self, EntryRow};
use crate::engine::Core;
use crate::error::{CoreError, Res};
use crate::models::{ChatMsg, Nutrients, Profile};
use crate::nutrients;
use crate::util;
use chrono::Timelike;
use serde_json::{json, Value};
use std::sync::OnceLock;

const SEED_JSON: &str = include_str!("../data/seed_foods_in.json");

struct Seed {
    name: String,
    aliases: Vec<String>,
    per100: Nutrients,
    usda_query: Option<String>,
}

fn seeds() -> &'static Vec<Seed> {
    static SEEDS: OnceLock<Vec<Seed>> = OnceLock::new();
    SEEDS.get_or_init(|| {
        let v: Value = serde_json::from_str(SEED_JSON).unwrap_or(Value::Null);
        v["foods"]
            .as_array()
            .map(|a| {
                a.iter()
                    .map(|f| Seed {
                        name: f["name"].as_str().unwrap_or("").to_string(),
                        aliases: f["aliases"]
                            .as_array()
                            .map(|x| x.iter().filter_map(|s| s.as_str().map(|s| s.to_string())).collect())
                            .unwrap_or_default(),
                        per100: f["per100"]
                            .as_object()
                            .map(|o| o.iter().filter_map(|(k, v)| v.as_f64().map(|x| (k.clone(), x))).collect())
                            .unwrap_or_default(),
                        usda_query: f["usda_query"].as_str().map(|s| s.to_string()),
                    })
                    .collect()
            })
            .unwrap_or_default()
    })
}

/// Words that change a food's nutrition a lot. A seed is skipped when the query has one the seed does not.
const MODIFIERS: &[&str] = &[
    "fried", "pudding", "kheer", "pulao", "biryani", "flour", "raw", "uncooked", "dry", "powder", "cake", "noodles", "juice", "dried",
];

fn find_seed(query: &str) -> Option<&'static Seed> {
    let qt = util::tokens(query);
    if qt.is_empty() {
        return None;
    }
    let mut best: Option<(f64, &'static Seed)> = None;
    for s in seeds() {
        let mut names = vec![s.name.clone()];
        names.extend(s.aliases.iter().cloned());
        let seed_tokens: Vec<String> = names.iter().flat_map(|n| util::tokens(n)).collect();
        if qt.iter().any(|w| MODIFIERS.contains(&w.as_str()) && !seed_tokens.contains(w)) {
            continue;
        }
        for n in &names {
            let nt = util::tokens(n);
            if nt.is_empty() || !nt.iter().all(|w| qt.contains(w)) || qt.len() > nt.len() + 2 {
                continue;
            }
            let score = nt.len() as f64 + util::jaccard(&nt, &qt);
            if best.map(|b| score > b.0).unwrap_or(true) {
                best = Some((score, s));
            }
        }
    }
    best.map(|b| b.1)
}

struct Resolved {
    per100: Nutrients,
    source: String,
    estimated: bool,
}

fn record_event(core: &Core, query: &str, usda: &str, source: &str) {
    if let Ok(mut w) = core.food_db.write() {
        *w = Some(crate::engine::FoodDbEvent {
            at: core.now_ts(),
            query: query.to_string(),
            usda: usda.to_string(),
            source: source.to_string(),
        });
    }
}

fn key_info(core: &Core) -> (String, bool, String) {
    let k = core.usda_key.read().map(|k| k.clone()).unwrap_or_else(|_| "DEMO_KEY".into());
    let personal = !k.is_empty() && k != "DEMO_KEY";
    let hint = if personal {
        let tail: String = k.chars().rev().take(4).collect::<Vec<_>>().into_iter().rev().collect();
        format!("…{tail}")
    } else {
        String::new()
    };
    (k, personal, hint)
}

/// Which USDA key is active and what the last food lookup used.
pub fn food_db_status(core: &Core) -> Value {
    let (_key, personal, hint) = key_info(core);
    let last = core.food_db.read().ok().and_then(|e| e.clone());
    json!({
        "personal_key": personal,
        "key_hint": hint,
        "using": if personal { "Your USDA key" } else { "Shared DEMO_KEY" },
        "last": last.map(|e| json!({ "at": e.at, "query": e.query, "usda": e.usda, "source": e.source })),
    })
}

/// Sends one tiny USDA request with the saved key and reports whether it works.
pub async fn food_db_check(core: &Core) -> Res<Value> {
    let (key, personal, hint) = key_info(core);
    let url = format!(
        "https://api.nal.usda.gov/fdc/v1/foods/search?query=apple&pageSize=1&dataType=Foundation,SR%20Legacy&api_key={}",
        urlencoding::encode(&key)
    );
    let (ok, usda, message) = match core.http.get(url).timeout(std::time::Duration::from_secs(12)).send().await {
        Ok(r) => {
            let code = r.status().as_u16();
            if r.status().is_success() {
                (true, "ok".to_string(), "USDA FoodData Central answered. Food lookups will use this key.".to_string())
            } else {
                let why = match code {
                    401 | 403 => "USDA rejected this key. Check that you copied the whole key.".to_string(),
                    429 => "USDA says the daily limit is used up for now. Try again later or use another key.".to_string(),
                    _ => format!("USDA returned HTTP {code}."),
                };
                (false, format!("HTTP {code}"), why)
            }
        }
        Err(_) => (false, "network error".into(), "Could not reach USDA. Check your internet connection.".into()),
    };
    record_event(core, "test lookup (apple)", &usda, if ok { "USDA FoodData Central" } else { "test only" });
    Ok(json!({
        "ok": ok, "usda": usda, "message": message,
        "personal_key": personal, "key_hint": hint,
        "using": if personal { "Your USDA key" } else { "Shared DEMO_KEY" },
        "last": food_db_status(core)["last"],
    }))
}

/// USDA FoodData Central search. Returns the per-100 g nutrients of the best match and a short
/// outcome text ("ok", "HTTP 401", "network error", "no good match", ...).
async fn usda_lookup(core: &Core, query: &str) -> Res<(Option<Nutrients>, String)> {
    let key = core.usda_key.read().map(|k| k.clone()).unwrap_or_else(|_| "DEMO_KEY".into());
    let url = format!(
        "https://api.nal.usda.gov/fdc/v1/foods/search?query={}&pageSize=8&dataType=Foundation,SR%20Legacy&api_key={}",
        urlencoding::encode(query),
        urlencoding::encode(&key)
    );
    let resp = match core.http.get(url).timeout(std::time::Duration::from_secs(12)).send().await {
        Ok(r) => r,
        Err(_) => return Ok((None, "network error".into())),
    };
    if !resp.status().is_success() {
        let code = resp.status().as_u16();
        let why = match code {
            401 | 403 => format!("HTTP {code} (key rejected)"),
            429 => "HTTP 429 (rate limit)".to_string(),
            _ => format!("HTTP {code}"),
        };
        return Ok((None, why)); // includes 429 (DEMO_KEY limits): fall through to the AI estimate
    }
    let v: Value = match resp.json().await {
        Ok(v) => v,
        Err(_) => return Ok((None, "bad response".into())),
    };
    let qt = util::tokens(query);
    let mut best: Option<(f64, &Value)> = None;
    for f in v["foods"].as_array().map(|a| a.iter()).into_iter().flatten() {
        let desc = f["description"].as_str().unwrap_or("");
        let score = util::jaccard(&util::tokens(desc), &qt);
        if best.map(|b| score > b.0).unwrap_or(true) {
            best = Some((score, f));
        }
    }
    let Some((score, food)) = best else { return Ok((None, "no result".into())) };
    if score < 0.15 {
        return Ok((None, "no good match".into()));
    }
    let mut out = Nutrients::new();
    let mut atwater: Option<f64> = None;
    for n in food["foodNutrients"].as_array().map(|a| a.iter()).into_iter().flatten() {
        let (Some(id), Some(val)) = (n["nutrientId"].as_u64(), n["value"].as_f64()) else { continue };
        if id == 2047 || id == 2048 {
            atwater = Some(val);
        }
        if let Some(cat_id) = nutrients::usda_map(id as u32) {
            out.insert(cat_id.to_string(), val);
        }
    }
    if !out.contains_key("energy") {
        if let Some(e) = atwater {
            out.insert("energy".into(), e);
        }
    }
    Ok(if out.is_empty() { (None, "no nutrient match".into()) } else { (Some(out), "ok".into()) })
}

async fn ai_estimate(core: &Core, name: &str, search: &str, cooking: &str) -> Res<Nutrients> {
    let prompt = format!(
        "Estimate the nutrient content per 100 g of this food as eaten: \"{name}\" (database name: \"{search}\"; preparation: \"{cooking}\"). \
         Return ONLY JSON like {{\"per100\":{{\"energy\":130,\"protein\":2.7}}}} using only these ids and units: {}. \
         Include every nutrient you can estimate reasonably; leave out the ones you cannot.",
        nutrients::food_list_for_prompt()
    );
    let msgs = vec![
        ChatMsg::new("system", "You are a food composition database. Answer with JSON only."),
        ChatMsg::new("user", prompt),
    ];
    let raw = crate::providers::complete(core, &msgs, 700).await?;
    let v = util::extract_json(&raw).ok_or_else(|| CoreError::msg("Could not estimate nutrients."))?;
    let mut out = Nutrients::new();
    if let Some(o) = v["per100"].as_object() {
        for (k, x) in o {
            if nutrients::find(k).map(|n| n.food).unwrap_or(false) {
                if let Some(x) = x.as_f64() {
                    if x >= 0.0 {
                        out.insert(k.clone(), x);
                    }
                }
            }
        }
    }
    if out.is_empty() {
        return Err(CoreError::msg("Could not estimate nutrients."));
    }
    Ok(out)
}

async fn lookup(core: &Core, p: &Profile, name: &str, search: &str, cooking: &str) -> Res<Resolved> {
    let country = util::normalize(&p.country);
    let q = if search.trim().is_empty() { name } else { search };
    let key = format!("{}|{}", util::normalize(q), country);
    let ts = core.now_ts();

    if let Some((per100, source, estimated)) = core.with_db(|c| db::cache_get(c, &key))? {
        record_event(core, q, "not called (saved result)", &source);
        return Ok(Resolved { per100, source, estimated });
    }

    if country == "india" {
        if let Some(seed) = find_seed(q).or_else(|| find_seed(name)) {
            let mut per100 = seed.per100.clone();
            let mut usda_outcome = "not called (India seed table)".to_string();
            if let Some(uq) = &seed.usda_query {
                if let Ok((u, outcome)) = usda_lookup(core, uq).await {
                    usda_outcome = outcome;
                    if let Some(u) = u {
                        for (k, v) in u {
                            per100.entry(k).or_insert(v);
                        }
                    }
                }
            }
            let source = "India seed table (approximate)".to_string();
            record_event(core, q, &usda_outcome, &source);
            core.with_db(|c| db::cache_put(c, &key, &seed.name, &per100, &source, true, ts))?;
            return Ok(Resolved { per100, source, estimated: true });
        }
    }

    let (usda, usda_outcome) = match usda_lookup(core, q).await {
        Ok((u, outcome)) => (u, outcome),
        Err(e) => (None, format!("error: {}", util::truncate(&e.to_string(), 60))),
    };
    if let Some(per100) = usda {
        let source = "USDA FoodData Central".to_string();
        record_event(core, q, &usda_outcome, &source);
        core.with_db(|c| db::cache_put(c, &key, q, &per100, &source, false, ts))?;
        return Ok(Resolved { per100, source, estimated: false });
    }

    let per100 = ai_estimate(core, name, q, cooking).await?;
    let source = "AI estimate".to_string();
    record_event(core, q, &format!("not used ({})", usda_outcome), &source);
    core.with_db(|c| db::cache_put(c, &key, q, &per100, &source, true, ts))?;
    Ok(Resolved { per100, source, estimated: true })
}

fn scale(per100: &Nutrients, grams: f64) -> Nutrients {
    per100.iter().map(|(k, v)| (k.clone(), util::round2(v * grams / 100.0))).collect()
}

fn from_label(label: &Value, grams: f64, quantity: f64) -> Nutrients {
    let basis = label["basis"].as_str().unwrap_or("per_100g");
    let serving_g = label["serving_g"].as_f64().unwrap_or(0.0);
    let factor = if basis == "per_serving" {
        if serving_g > 0.0 { grams / serving_g } else { quantity.max(1.0) }
    } else {
        grams / 100.0
    };
    let mut out = Nutrients::new();
    if let Some(obj) = label["nutrients"].as_object() {
        for (k, v) in obj {
            if nutrients::find(k).map(|n| n.food).unwrap_or(false) {
                if let Some(x) = v.as_f64() {
                    if x >= 0.0 {
                        out.insert(k.clone(), util::round2(x * factor));
                    }
                }
            }
        }
    }
    // Labels sometimes omit energy; derive it from the macros (Atwater factors) when possible.
    if !out.contains_key("energy") {
        let derived = match (out.get("protein"), out.get("carbs"), out.get("fat")) {
            (Some(p), Some(c), Some(f)) => Some(util::round2(4.0 * p + 4.0 * c + 9.0 * f)),
            _ => None,
        };
        if let Some(e) = derived {
            out.insert("energy".into(), e);
        }
    }
    out
}

fn meal_for_now(core: &Core) -> &'static str {
    match core.now_local().hour() {
        0..=10 => "breakfast",
        11..=15 => "lunch",
        16..=18 => "snack",
        _ => "dinner",
    }
}

/// Resolves one food from the AI's JSON and saves it as a meal entry. Returns a small JSON summary.
pub async fn resolve_and_log(core: &Core, p: &Profile, f: &Value, date: &str) -> Res<Value> {
    let name = f["name"].as_str().unwrap_or("").trim().to_string();
    if name.is_empty() {
        return Err(CoreError::msg("A food had no name."));
    }
    let grams = f["grams"].as_f64().unwrap_or(0.0);
    if grams <= 0.0 || grams > 5000.0 {
        return Err(CoreError::msg(format!("I still need the quantity of {name}.")));
    }
    let quantity = f["quantity"].as_f64().unwrap_or(1.0);
    let unit = f["unit"].as_str().unwrap_or("serving").to_string();
    let search = f["search_name"].as_str().unwrap_or("").to_string();
    let cooking = f["cooking"].as_str().unwrap_or("").to_string();
    let packaged = f["packaged"].as_bool().unwrap_or(false);
    let meal = match f["meal"].as_str() {
        Some(m @ ("breakfast" | "lunch" | "dinner" | "snack")) => m.to_string(),
        _ => meal_for_now(core).to_string(),
    };

    // Skip an identical entry logged within the last 10 minutes (the AI sometimes repeats itself).
    let now = core.now_ts();
    let norm = util::normalize(&name);
    let dup = core.with_db(|c| {
        Ok(db::entries_for_date(c, date)?
            .iter()
            .any(|e| util::normalize(&e.name) == norm && (e.grams - grams).abs() < 1.0 && now - e.ts < 600))
    })?;
    if dup {
        return Ok(json!({ "duplicate": true, "name": name }));
    }

    let (nutrients, source, estimated) = if let Some(label) = f.get("label").filter(|l| l.is_object()) {
        (from_label(label, grams, quantity), "Package label".to_string(), false)
    } else if let Some(ings) = f["ingredients"].as_array().filter(|a| !a.is_empty()) {
        let mut total = Nutrients::new();
        let mut any_estimated = false;
        for ing in ings {
            let iname = ing["name"].as_str().unwrap_or("").to_string();
            let ig = ing["grams"].as_f64().unwrap_or(0.0);
            if iname.is_empty() || ig <= 0.0 {
                continue;
            }
            let r = lookup(core, p, &iname, &iname, ing["cooking"].as_str().unwrap_or("")).await?;
            any_estimated |= r.estimated;
            for (k, v) in scale(&r.per100, ig) {
                *total.entry(k).or_insert(0.0) += v;
            }
        }
        if total.is_empty() {
            return Err(CoreError::msg(format!("I could not work out the ingredients of {name}.")));
        }
        (total, "Homemade (sum of ingredients)".to_string(), any_estimated)
    } else {
        let r = lookup(core, p, &name, &search, &cooking).await?;
        (scale(&r.per100, grams), r.source, r.estimated)
    };

    let entry = EntryRow {
        id: 0,
        ts: now,
        date: date.to_string(),
        meal,
        name: name.clone(),
        quantity,
        unit,
        grams,
        nutrients: nutrients.clone(),
        source: source.clone(),
        estimated,
        packaged,
        note: f["grams_basis"].as_str().unwrap_or("").to_string(),
    };
    let id = core.with_db(|c| db::insert_entry(c, &entry))?;
    Ok(json!({
        "id": id, "name": name, "grams": grams, "meal": entry.meal,
        "kcal": nutrients.get("energy").copied().unwrap_or(0.0).round(),
        "estimated": estimated, "source": source,
    }))
}

/// Rescales an existing entry to a new weight (used when the user edits a quantity).
pub fn rescale_entry(core: &Core, id: i64, new_grams: f64) -> Res<()> {
    if new_grams <= 0.0 || new_grams > 5000.0 {
        return Err(CoreError::msg("Please enter a quantity between 1 and 5000 g."));
    }
    core.with_db(|c| {
        let e = db::get_entry(c, id)?.ok_or_else(|| CoreError::msg("Entry not found."))?;
        let ratio = new_grams / e.grams.max(0.001);
        let scaled: Nutrients = e.nutrients.iter().map(|(k, v)| (k.clone(), util::round2(v * ratio))).collect();
        db::update_entry_amount(c, id, new_grams, &scaled)
    })
}
