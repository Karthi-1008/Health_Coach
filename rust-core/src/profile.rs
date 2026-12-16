use crate::db;
use crate::engine::Core;
use crate::error::{CoreError, Res};
use crate::models::Profile;
use crate::util::round1;

pub fn bmi(weight_kg: f64, height_cm: f64) -> f64 {
    let m = height_cm / 100.0;
    if m <= 0.0 {
        0.0
    } else {
        weight_kg / (m * m)
    }
}

/// WHO Asian cut-offs (23 / 27.5) are used for Asian populations, standard WHO cut-offs elsewhere.
pub fn is_asian(country: &str) -> bool {
    const C: [&str; 14] = [
        "india", "pakistan", "bangladesh", "sri lanka", "nepal", "china", "japan", "south korea",
        "vietnam", "thailand", "malaysia", "indonesia", "philippines", "singapore",
    ];
    let c = country.trim().to_lowercase();
    C.iter().any(|x| c == *x)
}

pub fn bmi_category(bmi: f64, asian: bool) -> &'static str {
    let (over, obese) = if asian { (23.0, 27.5) } else { (25.0, 30.0) };
    if bmi <= 0.0 {
        "Unknown"
    } else if bmi < 18.5 {
        "Underweight"
    } else if bmi < over {
        "Normal"
    } else if bmi < obese {
        "Overweight"
    } else {
        "Obese"
    }
}

/// Healthy weight range in kg for the user's height, from the BMI cut-offs above.
pub fn healthy_weight_range(height_cm: f64, asian: bool) -> (f64, f64) {
    let m = height_cm / 100.0;
    let upper_bmi = if asian { 22.9 } else { 24.9 };
    (18.5 * m * m, upper_bmi * m * m)
}

pub fn try_load(core: &Core) -> Res<Option<Profile>> {
    let raw = core.with_db(|c| db::get_setting(c, "profile"))?;
    Ok(match raw {
        Some(s) => serde_json::from_str(&s).ok(),
        None => None,
    })
}

pub fn load(core: &Core) -> Res<Profile> {
    try_load(core)?.ok_or_else(|| CoreError::msg("Please complete your profile first."))
}

/// Validates, computes BMI, stores the profile, logs the weight and resets targets to the baseline.
pub fn save(core: &Core, mut p: Profile) -> Res<Profile> {
    if p.age < 5 || p.age > 110 {
        return Err(CoreError::msg("Please enter a valid age."));
    }
    if p.height_cm < 80.0 || p.height_cm > 250.0 {
        return Err(CoreError::msg("Please enter height in centimetres (80 to 250)."));
    }
    if p.weight_kg < 15.0 || p.weight_kg > 350.0 {
        return Err(CoreError::msg("Please enter weight in kilograms (15 to 350)."));
    }
    if p.country.trim().is_empty() {
        return Err(CoreError::msg("Please choose your country."));
    }
    if p.gender.is_empty() {
        p.gender = "other".into();
    }
    if p.language.trim().is_empty() {
        p.language = "English".into();
    }
    p.bmi = round1(bmi(p.weight_kg, p.height_cm));
    p.bmi_category = bmi_category(p.bmi, is_asian(&p.country)).to_string();

    let json = serde_json::to_string(&p)?;
    let (ts, date) = (core.now_ts(), core.today());
    let weight = p.weight_kg;
    core.with_db(|c| {
        db::set_setting(c, "profile", &json)?;
        let last = db::latest_weight(c, &date)?;
        if last.map(|w| (w - weight).abs() > 0.05).unwrap_or(true) {
            db::add_lifestyle(c, ts, &date, "weight", weight, "kg")?;
        }
        // Targets depend on the profile; they are rebuilt (baseline now, AI refinement on `targets_refresh`).
        db::clear_targets(c)?;
        Ok(())
    })?;
    Ok(p)
}

/// Updates the stored weight and BMI without touching the targets (used when a new weight is logged).
pub fn update_weight(core: &Core, kg: f64) -> Res<()> {
    let mut p = load(core)?;
    p.weight_kg = kg;
    p.bmi = round1(bmi(kg, p.height_cm));
    p.bmi_category = bmi_category(p.bmi, is_asian(&p.country)).to_string();
    let json = serde_json::to_string(&p)?;
    core.with_db(|c| db::set_setting(c, "profile", &json))
}

/// Typical household portions per region. These help the AI convert "1 plate rice" into grams.
pub fn portion_hints(country: &str) -> &'static str {
    if country.trim().eq_ignore_ascii_case("india") {
        "Typical Indian portions (cooked, approximate): 1 roti/chapati 35-40 g; 1 paratha 60-80 g; 1 katori dal or curry 150 g; \
         1 plate rice (restaurant/home) 200-250 g; 1 katori rice 150 g; 1 idli 40 g; 1 plain dosa 80-100 g; 1 egg 50 g; \
         1 glass milk 200-250 ml; 1 cup chai 150 ml; 1 teaspoon sugar 4 g; 1 teaspoon ghee or oil 5 g; 1 medium banana 100 g; 1 medium apple 150 g."
    } else {
        "Use typical household portion sizes for the user's country when converting to grams."
    }
}

pub fn system_prompt(p: &Profile) -> String {
    let name = if p.name.trim().is_empty() { "the user" } else { p.name.trim() };
    let conditions = if p.conditions.is_empty() { "none reported".to_string() } else { p.conditions.join(", ") };
    let allergies = if p.allergies.is_empty() { "none reported".to_string() } else { p.allergies.join(", ") };
    let place = [p.city.as_str(), p.state.as_str(), p.country.as_str()]
        .iter()
        .filter(|s| !s.trim().is_empty())
        .cloned()
        .collect::<Vec<_>>()
        .join(", ");
    let bmi = p.bmi;
    format!(
        "You are a warm, knowledgeable personal nutrition and health coach inside a mobile app.\n\
         USER PROFILE: {name}, a {age}-year-old {gender} living in {place}. Height {h} cm, weight {w} kg, BMI {bmi:.1} ({cat}). \
         Diet: {diet}. Activity level: {act}. Goal: {goal}. Health conditions: {conditions}. Allergies or foods to avoid: {allergies}.\n\
         GUIDELINES: base advice on WHO guidance and the official dietary guidelines of {country} (for India: ICMR-NIN). \
         Adapt to the user's region ({state}) and the foods people there actually eat, including local dish names and portion sizes. \
         Never diagnose. For medical conditions, remind the user to follow their doctor's advice when it matters.\n\
         LANGUAGE: reply in {lang}.\n\
         {portions}",
        age = p.age,
        gender = p.gender,
        h = p.height_cm,
        w = p.weight_kg,
        cat = p.bmi_category,
        diet = p.diet,
        act = p.activity,
        goal = p.goal,
        country = p.country,
        state = p.state,
        lang = p.language,
        portions = portion_hints(&p.country),
    )
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn bmi_and_category() {
        let b = bmi(70.0, 170.0);
        assert!((b - 24.2).abs() < 0.1);
        assert_eq!(bmi_category(b, true), "Overweight");
        assert_eq!(bmi_category(b, false), "Normal");
    }
}
