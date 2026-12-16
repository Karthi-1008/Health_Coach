use crate::error::Res;
use crate::models::Nutrients;
use crate::targets::Target;
use rusqlite::{params, Connection, OptionalExtension, Row};

pub fn init(c: &Connection) -> Res<()> {
    c.execute_batch(
        "PRAGMA journal_mode=WAL;
         PRAGMA synchronous=NORMAL;
         CREATE TABLE IF NOT EXISTS settings(key TEXT PRIMARY KEY, value TEXT NOT NULL);
         CREATE TABLE IF NOT EXISTS entries(
            id INTEGER PRIMARY KEY AUTOINCREMENT, ts INTEGER NOT NULL, date TEXT NOT NULL,
            meal TEXT NOT NULL, name TEXT NOT NULL, quantity REAL, unit TEXT, grams REAL NOT NULL,
            nutrients TEXT NOT NULL, source TEXT NOT NULL, estimated INTEGER NOT NULL DEFAULT 0,
            packaged INTEGER NOT NULL DEFAULT 0, note TEXT);
         CREATE INDEX IF NOT EXISTS idx_entries_date ON entries(date);
         CREATE TABLE IF NOT EXISTS lifestyle(
            id INTEGER PRIMARY KEY AUTOINCREMENT, ts INTEGER NOT NULL, date TEXT NOT NULL,
            kind TEXT NOT NULL, value REAL NOT NULL, unit TEXT);
         CREATE INDEX IF NOT EXISTS idx_life_date ON lifestyle(date, kind);
         CREATE TABLE IF NOT EXISTS targets(
            id TEXT PRIMARY KEY, tmin REAL, tmax REAL, source TEXT NOT NULL, updated INTEGER NOT NULL);
         CREATE TABLE IF NOT EXISTS food_cache(
            key TEXT PRIMARY KEY, name TEXT NOT NULL, per100 TEXT NOT NULL, source TEXT NOT NULL,
            estimated INTEGER NOT NULL DEFAULT 0, ts INTEGER NOT NULL);
         CREATE TABLE IF NOT EXISTS messages(
            id INTEGER PRIMARY KEY AUTOINCREMENT, ts INTEGER NOT NULL, role TEXT NOT NULL,
            content TEXT NOT NULL, raw TEXT NOT NULL, via TEXT);",
    )?;
    Ok(())
}

// ---------- settings ----------

pub fn get_setting(c: &Connection, key: &str) -> Res<Option<String>> {
    Ok(c.query_row("SELECT value FROM settings WHERE key=?1", [key], |r| r.get(0))
        .optional()?)
}

pub fn set_setting(c: &Connection, key: &str, value: &str) -> Res<()> {
    c.execute(
        "INSERT INTO settings(key,value) VALUES(?1,?2) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
        params![key, value],
    )?;
    Ok(())
}

// ---------- meal entries ----------

#[derive(Clone, Debug)]
pub struct EntryRow {
    pub id: i64,
    pub ts: i64,
    pub date: String,
    pub meal: String,
    pub name: String,
    pub quantity: f64,
    pub unit: String,
    pub grams: f64,
    pub nutrients: Nutrients,
    pub source: String,
    pub estimated: bool,
    pub packaged: bool,
    pub note: String,
}

fn row_to_entry(r: &Row) -> rusqlite::Result<EntryRow> {
    let nj: String = r.get("nutrients")?;
    Ok(EntryRow {
        id: r.get("id")?,
        ts: r.get("ts")?,
        date: r.get("date")?,
        meal: r.get("meal")?,
        name: r.get("name")?,
        quantity: r.get::<_, Option<f64>>("quantity")?.unwrap_or(0.0),
        unit: r.get::<_, Option<String>>("unit")?.unwrap_or_default(),
        grams: r.get("grams")?,
        nutrients: serde_json::from_str(&nj).unwrap_or_default(),
        source: r.get("source")?,
        estimated: r.get::<_, i64>("estimated")? != 0,
        packaged: r.get::<_, i64>("packaged")? != 0,
        note: r.get::<_, Option<String>>("note")?.unwrap_or_default(),
    })
}

pub fn insert_entry(c: &Connection, e: &EntryRow) -> Res<i64> {
    c.execute(
        "INSERT INTO entries(ts,date,meal,name,quantity,unit,grams,nutrients,source,estimated,packaged,note)
         VALUES(?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,?12)",
        params![
            e.ts,
            e.date,
            e.meal,
            e.name,
            e.quantity,
            e.unit,
            e.grams,
            serde_json::to_string(&e.nutrients)?,
            e.source,
            e.estimated as i64,
            e.packaged as i64,
            e.note
        ],
    )?;
    Ok(c.last_insert_rowid())
}

pub fn entries_for_date(c: &Connection, date: &str) -> Res<Vec<EntryRow>> {
    let mut st = c.prepare("SELECT * FROM entries WHERE date=?1 ORDER BY ts")?;
    let rows = st.query_map([date], row_to_entry)?;
    Ok(rows.collect::<rusqlite::Result<Vec<_>>>()?)
}

pub fn entries_between(c: &Connection, from: &str, to: &str) -> Res<Vec<EntryRow>> {
    let mut st = c.prepare("SELECT * FROM entries WHERE date>=?1 AND date<=?2 ORDER BY ts")?;
    let rows = st.query_map([from, to], row_to_entry)?;
    Ok(rows.collect::<rusqlite::Result<Vec<_>>>()?)
}

pub fn get_entry(c: &Connection, id: i64) -> Res<Option<EntryRow>> {
    Ok(c.query_row("SELECT * FROM entries WHERE id=?1", [id], row_to_entry)
        .optional()?)
}

pub fn delete_entry(c: &Connection, id: i64) -> Res<()> {
    c.execute("DELETE FROM entries WHERE id=?1", [id])?;
    Ok(())
}

pub fn update_entry_amount(c: &Connection, id: i64, grams: f64, n: &Nutrients) -> Res<()> {
    c.execute(
        "UPDATE entries SET grams=?1, nutrients=?2 WHERE id=?3",
        params![grams, serde_json::to_string(n)?, id],
    )?;
    Ok(())
}

// ---------- lifestyle logs (water, sleep, steps, activity, weight) ----------

pub struct LifeRow {
    pub ts: i64,
    pub date: String,
    pub kind: String,
    pub value: f64,
}

pub fn add_lifestyle(c: &Connection, ts: i64, date: &str, kind: &str, value: f64, unit: &str) -> Res<()> {
    c.execute(
        "INSERT INTO lifestyle(ts,date,kind,value,unit) VALUES(?1,?2,?3,?4,?5)",
        params![ts, date, kind, value, unit],
    )?;
    Ok(())
}

pub fn lifestyle_between(c: &Connection, from: &str, to: &str) -> Res<Vec<LifeRow>> {
    let mut st = c.prepare("SELECT ts,date,kind,value FROM lifestyle WHERE date>=?1 AND date<=?2 ORDER BY ts")?;
    let rows = st.query_map([from, to], |r| {
        Ok(LifeRow { ts: r.get(0)?, date: r.get(1)?, kind: r.get(2)?, value: r.get(3)? })
    })?;
    Ok(rows.collect::<rusqlite::Result<Vec<_>>>()?)
}

/// Latest weight log on or before `date`.
pub fn latest_weight(c: &Connection, date: &str) -> Res<Option<f64>> {
    Ok(c.query_row(
        "SELECT value FROM lifestyle WHERE kind='weight' AND date<=?1 ORDER BY ts DESC LIMIT 1",
        [date],
        |r| r.get(0),
    )
    .optional()?)
}

// ---------- targets ----------

pub fn save_targets(c: &Connection, ts: i64, list: &[Target]) -> Res<()> {
    for t in list {
        c.execute(
            "INSERT INTO targets(id,tmin,tmax,source,updated) VALUES(?1,?2,?3,?4,?5)
             ON CONFLICT(id) DO UPDATE SET tmin=excluded.tmin, tmax=excluded.tmax, source=excluded.source, updated=excluded.updated",
            params![t.id, t.min, t.max, t.source, ts],
        )?;
    }
    Ok(())
}

pub fn clear_targets(c: &Connection) -> Res<()> {
    c.execute("DELETE FROM targets", [])?;
    Ok(())
}

pub fn load_targets(c: &Connection) -> Res<Vec<Target>> {
    let mut st = c.prepare("SELECT id,tmin,tmax,source FROM targets")?;
    let rows = st.query_map([], |r| {
        Ok(Target { id: r.get(0)?, min: r.get(1)?, max: r.get(2)?, source: r.get(3)? })
    })?;
    Ok(rows.collect::<rusqlite::Result<Vec<_>>>()?)
}

// ---------- food cache ----------

pub fn cache_get(c: &Connection, key: &str) -> Res<Option<(Nutrients, String, bool)>> {
    let row: Option<(String, String, i64)> = c
        .query_row(
            "SELECT per100,source,estimated FROM food_cache WHERE key=?1",
            [key],
            |r| Ok((r.get(0)?, r.get(1)?, r.get(2)?)),
        )
        .optional()?;
    Ok(row.map(|(j, s, e)| (serde_json::from_str(&j).unwrap_or_default(), s, e != 0)))
}

pub fn cache_put(c: &Connection, key: &str, name: &str, per100: &Nutrients, source: &str, estimated: bool, ts: i64) -> Res<()> {
    c.execute(
        "INSERT INTO food_cache(key,name,per100,source,estimated,ts) VALUES(?1,?2,?3,?4,?5,?6)
         ON CONFLICT(key) DO UPDATE SET per100=excluded.per100, source=excluded.source, estimated=excluded.estimated, ts=excluded.ts",
        params![key, name, serde_json::to_string(per100)?, source, estimated as i64, ts],
    )?;
    Ok(())
}

/// Drops cached AI estimates so foods are looked up again, for example after the user adds a USDA key.
pub fn cache_clear_estimates(c: &Connection) -> Res<()> {
    c.execute("DELETE FROM food_cache WHERE source='AI estimate'", [])?;
    Ok(())
}

// ---------- chat messages ----------

pub fn add_message(c: &Connection, ts: i64, role: &str, content: &str, raw: &str, via: &str) -> Res<()> {
    c.execute(
        "INSERT INTO messages(ts,role,content,raw,via) VALUES(?1,?2,?3,?4,?5)",
        params![ts, role, content, raw, via],
    )?;
    Ok(())
}

/// (role, raw) of the last `n` messages, oldest first. Used to rebuild the AI conversation.
pub fn recent_messages(c: &Connection, n: i64) -> Res<Vec<(String, String)>> {
    let mut st = c.prepare("SELECT role,raw FROM messages ORDER BY id DESC LIMIT ?1")?;
    let rows = st.query_map([n], |r| Ok((r.get::<_, String>(0)?, r.get::<_, String>(1)?)))?;
    let mut v = rows.collect::<rusqlite::Result<Vec<_>>>()?;
    v.reverse();
    Ok(v)
}

/// (role, display text, ts) of the last `n` messages, oldest first. Used by the chat screen.
pub fn message_history(c: &Connection, n: i64) -> Res<Vec<(String, String, i64)>> {
    let mut st = c.prepare("SELECT role,content,ts FROM messages ORDER BY id DESC LIMIT ?1")?;
    let rows = st.query_map([n], |r| Ok((r.get::<_, String>(0)?, r.get::<_, String>(1)?, r.get::<_, i64>(2)?)))?;
    let mut v = rows.collect::<rusqlite::Result<Vec<_>>>()?;
    v.reverse();
    Ok(v)
}
