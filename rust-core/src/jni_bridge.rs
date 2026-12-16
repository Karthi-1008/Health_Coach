//! JNI glue. Two functions are exported to Kotlin class `com.healthcoach.app.core.NativeCore`:
//!   init(dbPath: String): String
//!   call(method: String, argsJson: String): String
//! If you rename the Kotlin package or class, rename the `Java_...` symbols below to match.

use crate::api;
use crate::engine::Core;
use crate::error::{CoreError, Res};
use jni::objects::{JObject, JString};
use jni::sys::jstring;
use jni::JNIEnv;
use serde_json::{json, Value};
use std::panic::{catch_unwind, AssertUnwindSafe};
use std::sync::OnceLock;

static CORE: OnceLock<Core> = OnceLock::new();

fn respond(res: Res<Value>) -> String {
    match res {
        Ok(v) => json!({ "ok": v }).to_string(),
        Err(e) => json!({ "err": e.to_string(), "kind": e.kind() }).to_string(),
    }
}

fn to_jstring(env: &mut JNIEnv, s: String) -> jstring {
    env.new_string(s).map(|j| j.into_raw()).unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_com_healthcoach_app_core_NativeCore_init<'local>(
    mut env: JNIEnv<'local>,
    _this: JObject<'local>,
    db_path: JString<'local>,
) -> jstring {
    let path: String = env.get_string(&db_path).map(String::from).unwrap_or_default();
    let out = if CORE.get().is_some() {
        respond(Ok(json!(true)))
    } else {
        match Core::open(&path) {
            Ok(core) => {
                let _ = CORE.set(core);
                respond(Ok(json!(true)))
            }
            Err(e) => respond(Err(e)),
        }
    };
    to_jstring(&mut env, out)
}

#[no_mangle]
pub extern "system" fn Java_com_healthcoach_app_core_NativeCore_call<'local>(
    mut env: JNIEnv<'local>,
    _this: JObject<'local>,
    method: JString<'local>,
    args: JString<'local>,
) -> jstring {
    let method: String = env.get_string(&method).map(String::from).unwrap_or_default();
    let args: String = env.get_string(&args).map(String::from).unwrap_or_default();

    let out = match CORE.get() {
        None => respond(Err(CoreError::msg("Core is not initialised."))),
        Some(core) => {
            let parsed: Value = serde_json::from_str(&args).unwrap_or(Value::Null);
            let result = catch_unwind(AssertUnwindSafe(|| core.rt.block_on(api::dispatch(core, &method, parsed))));
            match result {
                Ok(r) => respond(r),
                Err(_) => respond(Err(CoreError::msg("Internal error."))),
            }
        }
    };
    to_jstring(&mut env, out)
}
