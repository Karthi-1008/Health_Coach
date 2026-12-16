use crate::db;
use crate::error::{CoreError, Res};
use chrono::{Duration, NaiveDateTime, Utc};
use rusqlite::Connection;
use std::sync::atomic::{AtomicI32, Ordering};
use std::sync::{Mutex, RwLock};

/// The connected AI provider for this app run. The API key lives only in memory here:
/// Kotlin keeps it encrypted and hands it over with `provider_restore` at startup.
#[derive(Default, Clone)]
pub struct Session {
    pub provider_id: String,
    pub api_key: String,
    pub models: Vec<String>,
    pub account_id: Option<String>,
}

/// The last food-database lookup in this app run, so the user can see which source was used.
#[derive(Clone)]
pub struct FoodDbEvent {
    pub at: i64,
    pub query: String,
    /// What the USDA call did: "ok", "HTTP 401 (key rejected)", "not called (saved result)", ...
    pub usda: String,
    /// Where the saved numbers came from: "USDA FoodData Central", "India seed table (approximate)", "AI estimate", ...
    pub source: String,
}

pub struct Core {
    pub db: Mutex<Connection>,
    pub http: reqwest::Client,
    pub rt: tokio::runtime::Runtime,
    pub session: RwLock<Session>,
    pub tz_min: AtomicI32,
    pub usda_key: RwLock<String>,
    pub food_db: RwLock<Option<FoodDbEvent>>,
}

impl Core {
    pub fn open(path: &str) -> Res<Core> {
        let conn = Connection::open(path)?;
        db::init(&conn)?;
        let http = reqwest::Client::builder()
            .timeout(std::time::Duration::from_secs(60))
            .user_agent("HealthCoach/0.1")
            .build()
            .map_err(|e| CoreError::msg(e.to_string()))?;
        let rt = tokio::runtime::Builder::new_multi_thread()
            .worker_threads(2)
            .enable_all()
            .build()
            .map_err(|e| CoreError::msg(e.to_string()))?;
        Ok(Core {
            db: Mutex::new(conn),
            http,
            rt,
            session: RwLock::new(Session::default()),
            tz_min: AtomicI32::new(0),
            usda_key: RwLock::new("DEMO_KEY".to_string()),
            food_db: RwLock::new(None),
        })
    }

    /// Phone-local time. The phone passes its UTC offset with `set_context` because
    /// Android has no tz database for chrono to read.
    pub fn now_local(&self) -> NaiveDateTime {
        let off = self.tz_min.load(Ordering::Relaxed) as i64;
        (Utc::now() + Duration::minutes(off)).naive_utc()
    }

    pub fn today(&self) -> String {
        self.now_local().format("%Y-%m-%d").to_string()
    }

    pub fn now_ts(&self) -> i64 {
        Utc::now().timestamp()
    }

    pub fn with_db<T>(&self, f: impl FnOnce(&Connection) -> Res<T>) -> Res<T> {
        let guard = self.db.lock().map_err(|_| CoreError::msg("database lock poisoned"))?;
        f(&guard)
    }
}
