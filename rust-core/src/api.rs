//! The single entry point Kotlin calls: `call(method, args_json) -> {"ok": ...} | {"err": "...", "kind": "..."}`.
//! Every method takes and returns JSON. See android/.../core/Core.kt for the typed wrappers.

use crate::engine::Core;
use crate::error::{CoreError, Res};
use crate::models::Profile;
use crate::{chat, dashboard, db, nutrition, profile, providers, targets};
use serde_json::{json, Value};
use std::sync::atomic::Ordering;

fn s<'a>(v: &'a Value, k: &str) -> &'a str {
    v[k].as_str().unwrap_or("")
}

fn date_arg(core: &Core, v: &Value) -> String {
    match v["date"].as_str() {
        Some(d) if !d.is_empty() => d.to_string(),
        _ => core.today(),
    }
}

pub async fn dispatch(core: &Core, method: &str, args: Value) -> Res<Value> {
    match method {
        // { tz_offset_min, usda_key? }  Call at app start and whenever the app returns to the foreground.
        "set_context" => {
            if let Some(m) = args["tz_offset_min"].as_i64() {
                core.tz_min.store(m as i32, Ordering::Relaxed);
            }
            if let Some(k) = args["usda_key"].as_str() {
                let val = if k.trim().is_empty() { "DEMO_KEY".to_string() } else { k.trim().to_string() };
                let changed = core.usda_key.read().map(|w| *w != val).unwrap_or(true);
                if changed {
                    if let Ok(mut w) = core.usda_key.write() {
                        *w = val.clone();
                    }
                    // Old AI estimates were saved while no personal key was active. Retry them.
                    if val != "DEMO_KEY" {
                        core.with_db(|c| db::cache_clear_estimates(c))?;
                    }
                }
            }
            Ok(json!({ "today": core.today() }))
        }

        // Which food database key is active, and what the last lookup used.
        "food_db_status" => Ok(nutrition::food_db_status(core)),
        // Makes one small USDA request with the saved key and reports whether it works.
        "food_db_check" => nutrition::food_db_check(core).await,

        // ---- profile ----
        "profile_get" => Ok(match profile::try_load(core)? {
            Some(p) => serde_json::to_value(p)?,
            None => Value::Null,
        }),
        "profile_save" => {
            let p: Profile = serde_json::from_value(args)?;
            Ok(serde_json::to_value(profile::save(core, p)?)?)
        }

        // ---- providers ----
        "providers_list" => Ok(providers::list_json(core)),
        "provider_status" => Ok(providers::status(core)),
        "provider_connect" => providers::connect(core, s(&args, "provider_id"), s(&args, "api_key")).await,
        "provider_restore" => providers::restore(core, s(&args, "api_key")),

        // ---- targets ----
        "targets_get" => targets::get_json(core),
        "targets_refresh" => targets::refresh(core).await,

        // ---- chat ----
        "chat_send" => chat::send(core, s(&args, "text"), if s(&args, "via").is_empty() { "text" } else { s(&args, "via") }).await,
        "chat_history" => chat::history(core, args["limit"].as_i64().unwrap_or(40)),

        // ---- dashboard and data ----
        "dashboard" => dashboard::build(core, &date_arg(core, &args)),
        "meals" => dashboard::meals(core, &date_arg(core, &args)),
        "history" => dashboard::history(core, s(&args, "id"), args["days"].as_i64().unwrap_or(7)),
        "reminders" => dashboard::reminders(core),
        "meal_delete" => {
            let id = args["id"].as_i64().ok_or_else(|| CoreError::msg("Missing id."))?;
            core.with_db(|c| db::delete_entry(c, id))?;
            Ok(json!(true))
        }
        "meal_update" => {
            let id = args["id"].as_i64().ok_or_else(|| CoreError::msg("Missing id."))?;
            let grams = args["grams"].as_f64().ok_or_else(|| CoreError::msg("Missing grams."))?;
            nutrition::rescale_entry(core, id, grams)?;
            Ok(json!(true))
        }
        // { kind: water|sleep|steps|activity|weight, value, date? }  Manual log from a button in the UI.
        "lifestyle_log" => chat::log_lifestyle(core, s(&args, "kind"), args["value"].as_f64().unwrap_or(0.0), &date_arg(core, &args)),

        _ => Err(CoreError::msg(format!("Unknown method: {method}"))),
    }
}
