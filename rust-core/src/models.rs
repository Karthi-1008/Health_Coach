use serde::{Deserialize, Serialize};
use std::collections::BTreeMap;

/// Nutrient amounts keyed by catalog id (see nutrients.rs), in the catalog unit.
pub type Nutrients = BTreeMap<String, f64>;

#[derive(Serialize, Deserialize, Clone, Debug, Default)]
#[serde(default)]
pub struct Profile {
    pub name: String,
    pub age: u32,
    /// "male" | "female" | "other"
    pub gender: String,
    pub height_cm: f64,
    pub weight_kg: f64,
    pub country: String,
    pub state: String,
    pub city: String,
    /// "veg" | "non_veg" | "eggetarian" | "vegan"
    pub diet: String,
    /// "sedentary" | "light" | "moderate" | "active" | "very_active"
    pub activity: String,
    /// "maintain" | "lose" | "gain"
    pub goal: String,
    pub conditions: Vec<String>,
    pub allergies: Vec<String>,
    /// Language name the AI should reply in, e.g. "English", "Hindi", "Tamil".
    pub language: String,
    /// Computed by the core, ignored on input.
    pub bmi: f64,
    pub bmi_category: String,
}

#[derive(Clone, Debug)]
pub struct ChatMsg {
    pub role: String,
    pub content: String,
}

impl ChatMsg {
    pub fn new(role: &str, content: impl Into<String>) -> Self {
        ChatMsg {
            role: role.to_string(),
            content: content.into(),
        }
    }
}
