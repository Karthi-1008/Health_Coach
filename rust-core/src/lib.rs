//! HealthCore: the Rust brain of the health coach app.
//! Kotlin talks to it through a single JSON-in / JSON-out JNI entry point (see jni_bridge.rs and api.rs).

mod api;
mod chat;
mod dashboard;
mod db;
mod engine;
mod error;
mod jni_bridge;
mod models;
mod nutrients;
mod nutrition;
mod profile;
mod providers;
mod targets;
mod util;
mod websearch;
