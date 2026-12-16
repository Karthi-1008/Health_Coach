//! The conversation engine. One user message in, one reply out. The AI answers in a strict JSON format;
//! the Rust side saves whatever it says is fully clear (foods, water, sleep, ...) into the local database.

use crate::dashboard;
use crate::db;
use crate::engine::Core;
use crate::error::{CoreError, Res};
use crate::models::{ChatMsg, Profile};
use crate::nutrients;
use crate::nutrition;
use crate::profile as prof;
use crate::providers;
use crate::util;
use serde_json::{json, Value};

const PROTOCOL: &str = r#"
YOU ARE ALSO THE FOOD-LOGGING ENGINE. Every reply MUST be exactly one JSON object and nothing else (no markdown, no code fences):
{
 "reply": "what the user sees and hears",
 "foods": [ { "name": "...", "search_name": "...", "meal": "breakfast|lunch|dinner|snack", "quantity": 2, "unit": "piece", "grams": 100, "grams_basis": "2 medium eggs at 50 g", "cooking": "boiled", "packaged": false, "label": null, "ingredients": null } ],
 "lifestyle": [ { "kind": "water|sleep|steps|activity|weight", "value": 500, "unit": "ml|h|steps|min|kg" } ],
 "needs_info": ["..."]
}
RULES:
1. When the user says what they ate or drank, make sure you know for each item: the exact name, the quantity, and how it was cooked or what quality it was when that changes nutrition (fried or boiled, full-fat or toned milk, brand). Ask ONE short question for what is missing (cover at most two items per question). Do not log an item until it is clear.
2. If an item is PACKAGED, ask the user to read out the nutrition label (energy, protein, carbohydrate, sugars, fat, saturated fat, fibre, sodium or salt, and any vitamins or minerals printed) and the serving size. Put it in "label": {"basis":"per_100g" or "per_serving","serving_g":number or null,"nutrients":{id:value}} using ONLY these ids and units: {NUTRIENT_LIST}. Convert units yourself (for example salt in g to sodium in mg: salt x 400).
3. If a dish is HOMEMADE, ask for the main ingredients and rough amounts, then fill "ingredients": [{"name":"...","grams":number,"cooking":"..."}] and leave "label" null. Simple single foods (an apple, boiled eggs) need no ingredients.
4. ALWAYS convert household measures to grams yourself and fill "grams" (total eaten, for the whole quantity) and "grams_basis" (short). Use local portion sizes for the user's region. For liquids use ml as grams. If the user gave grams, use them.
5. "search_name" is a short English food-database name such as "Rice, white, cooked" or "Egg, whole, boiled".
6. Put ONLY items that are fully clear and NOT already logged today into "foods". Never repeat an item listed under ALREADY LOGGED TODAY. Use [] when asking a question or just chatting.
7. Water, sleep, steps, exercise minutes and body weight that the user reports go into "lifestyle" (water in ml, sleep in hours, activity in minutes, weight in kg).
8. After logging, confirm briefly what you logged and, when useful, add one short coaching comment based on TODAY'S PROGRESS. If the user asks how they are doing, answer from TODAY'S PROGRESS. Percentages are the share of the daily target reached.
9. Never invent label values. If the user does not know them, estimate from the product type and say so in "reply".
10. "reply" is plain text in the user's language, no markdown, no emojis, 1 to 3 short sentences. It is also read aloud.
"#;

fn build_system(core: &Core, p: &Profile, date: &str) -> Res<String> {
    let now = core.now_local().format("%A %d %B %Y, %H:%M").to_string();
    let ctx = dashboard::compact(core, date)?;
    let protocol = PROTOCOL.replace("{NUTRIENT_LIST}", &nutrients::food_list_for_prompt());
    Ok(format!("{}\n{}\nNOW: {}\n\n{}", prof::system_prompt(p), protocol, now, ctx))
}

pub async fn send(core: &Core, text: &str, via: &str) -> Res<Value> {
    let text = text.trim();
    if text.is_empty() {
        return Err(CoreError::msg("Say or type something first."));
    }
    let p = prof::load(core)?;
    let date = core.today();
    let system = build_system(core, &p, &date)?;
    let history = core.with_db(|c| db::recent_messages(c, 14))?;

    let mut msgs = vec![ChatMsg::new("system", system)];
    for (role, raw) in history {
        msgs.push(ChatMsg::new(&role, raw));
    }
    msgs.push(ChatMsg::new("user", text));

    let ts = core.now_ts();
    core.with_db(|c| db::add_message(c, ts, "user", text, text, via))?;

    let raw = providers::complete(core, &msgs, 1200).await?;
    let parsed = match util::extract_json(&raw) {
        Some(v) => v,
        None => {
            msgs.push(ChatMsg::new("assistant", raw.clone()));
            msgs.push(ChatMsg::new(
                "user",
                "Your last reply was not a single valid JSON object. Reply again with ONLY the JSON object described in the rules.",
            ));
            let raw2 = providers::complete(core, &msgs, 1200).await?;
            util::extract_json(&raw2)
                .unwrap_or_else(|| json!({ "reply": util::strip_think(&raw2).trim().to_string(), "foods": [], "lifestyle": [] }))
        }
    };

    let mut reply = parsed["reply"].as_str().unwrap_or("").trim().to_string();
    let mut logged: Vec<Value> = Vec::new();
    let mut failed: Vec<String> = Vec::new();
    for f in parsed["foods"].as_array().cloned().unwrap_or_default() {
        match nutrition::resolve_and_log(core, &p, &f, &date).await {
            Ok(v) => {
                if v["duplicate"].as_bool() != Some(true) {
                    logged.push(v);
                }
            }
            Err(e) => failed.push(e.to_string()),
        }
    }

    let mut life_logged: Vec<Value> = Vec::new();
    for l in parsed["lifestyle"].as_array().cloned().unwrap_or_default() {
        let kind = l["kind"].as_str().unwrap_or("");
        let value = l["value"].as_f64().unwrap_or(0.0);
        if let Ok(v) = log_lifestyle(core, kind, value, &date) {
            life_logged.push(v);
        }
    }

    if !failed.is_empty() {
        reply = format!("{reply} {}", failed.join(" ")).trim().to_string();
    }
    if reply.is_empty() {
        reply = if logged.is_empty() && life_logged.is_empty() {
            "Sorry, could you say that again?".to_string()
        } else {
            "Done, I've logged that.".to_string()
        };
    }

    let ts2 = core.now_ts();
    let stored = parsed.to_string();
    core.with_db(|c| db::add_message(c, ts2, "assistant", &reply, &stored, via))?;

    Ok(json!({
        "reply": reply,
        "logged": logged,
        "lifestyle_logged": life_logged,
        "needs_info": parsed["needs_info"].clone(),
    }))
}

/// Saves one water / sleep / steps / activity / weight value after sanity checks.
pub fn log_lifestyle(core: &Core, kind: &str, value: f64, date: &str) -> Res<Value> {
    let ok = match kind {
        "water" => (1.0..=6000.0).contains(&value),
        "sleep" => (0.5..=16.0).contains(&value),
        "steps" => (1.0..=100_000.0).contains(&value),
        "activity" => (1.0..=600.0).contains(&value),
        "weight" => (15.0..=350.0).contains(&value),
        _ => false,
    };
    if !ok {
        return Err(CoreError::msg("That value does not look right."));
    }
    let unit = nutrients::find(kind).map(|n| n.unit).unwrap_or("");
    let ts = core.now_ts();
    core.with_db(|c| db::add_lifestyle(c, ts, date, kind, value, unit))?;
    if kind == "weight" {
        prof::update_weight(core, value)?;
    }
    Ok(json!({ "kind": kind, "value": value, "unit": unit }))
}

pub fn history(core: &Core, limit: i64) -> Res<Value> {
    let rows = core.with_db(|c| db::message_history(c, limit.clamp(1, 200)))?;
    let list: Vec<Value> = rows
        .into_iter()
        .map(|(role, text, ts)| json!({ "role": role, "text": text, "ts": ts }))
        .collect();
    Ok(json!(list))
}
