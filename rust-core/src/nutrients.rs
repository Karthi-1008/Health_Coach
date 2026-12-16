//! The catalog of tracked health factors. Add a row here and it flows through targets, the dashboard,
//! the AI prompts and the USDA mapping automatically. Units listed here are the ONLY units used anywhere.

#[derive(Clone, Copy, PartialEq, Eq, Debug)]
pub enum Cat {
    Macros,
    Vitamins,
    Minerals,
    Hydration,
    Sleep,
    Activity,
    Body,
}

impl Cat {
    pub const ALL: [Cat; 7] = [
        Cat::Macros,
        Cat::Vitamins,
        Cat::Minerals,
        Cat::Hydration,
        Cat::Sleep,
        Cat::Activity,
        Cat::Body,
    ];

    pub fn id(&self) -> &'static str {
        match self {
            Cat::Macros => "macros",
            Cat::Vitamins => "vitamins",
            Cat::Minerals => "minerals",
            Cat::Hydration => "hydration",
            Cat::Sleep => "sleep",
            Cat::Activity => "activity",
            Cat::Body => "body",
        }
    }
    pub fn title(&self) -> &'static str {
        match self {
            Cat::Macros => "Energy & macros",
            Cat::Vitamins => "Vitamins",
            Cat::Minerals => "Minerals",
            Cat::Hydration => "Hydration",
            Cat::Sleep => "Sleep & rest",
            Cat::Activity => "Activity",
            Cat::Body => "Body",
        }
    }
    pub fn icon(&self) -> &'static str {
        match self {
            Cat::Macros => "flame",
            Cat::Vitamins => "citrus",
            Cat::Minerals => "bone",
            Cat::Hydration => "water",
            Cat::Sleep => "moon",
            Cat::Activity => "walk",
            Cat::Body => "scale",
        }
    }
    /// Colour key; Kotlin maps it to a palette colour.
    pub fn color(&self) -> &'static str {
        match self {
            Cat::Macros => "orange",
            Cat::Vitamins => "green",
            Cat::Minerals => "purple",
            Cat::Hydration => "blue",
            Cat::Sleep => "indigo",
            Cat::Activity => "teal",
            Cat::Body => "pink",
        }
    }
}

pub struct Nutrient {
    pub id: &'static str,
    pub name: &'static str,
    pub unit: &'static str,
    pub cat: Cat,
    pub icon: &'static str,
    /// USDA FoodData Central nutrient id, when it exists.
    pub usda: Option<u32>,
    /// Base importance 0..1 used when ranking what to show first.
    pub weight: f32,
    /// True when the amount comes from meals. False for lifestyle logs.
    pub food: bool,
    /// Plain-language food sources for nudges.
    pub sources: &'static str,
}

const fn n(
    id: &'static str,
    name: &'static str,
    unit: &'static str,
    cat: Cat,
    icon: &'static str,
    usda: Option<u32>,
    weight: f32,
    food: bool,
    sources: &'static str,
) -> Nutrient {
    Nutrient { id, name, unit, cat, icon, usda, weight, food, sources }
}

pub const CATALOG: &[Nutrient] = &[
    // Energy & macros
    n("energy", "Calories", "kcal", Cat::Macros, "flame", Some(1008), 1.0, true, "balanced meals across the day"),
    n("protein", "Protein", "g", Cat::Macros, "protein", Some(1003), 0.9, true, "dal, eggs, paneer, curd, fish, chicken, soya, sprouts"),
    n("carbs", "Carbohydrates", "g", Cat::Macros, "grain", Some(1005), 0.6, true, "whole grains, millets, fruit, pulses"),
    n("fat", "Total fat", "g", Cat::Macros, "oil", Some(1004), 0.6, true, "nuts, seeds, groundnut or mustard oil, ghee in small amounts"),
    n("fibre", "Fibre", "g", Cat::Macros, "fiber", Some(1079), 0.7, true, "whole grains, vegetables, fruit, dal, beans"),
    n("sugars", "Sugars", "g", Cat::Macros, "sugar", Some(2000), 0.7, true, "fewer sweets, sweet drinks and added sugar"),
    n("sat_fat", "Saturated fat", "g", Cat::Macros, "heart", Some(1258), 0.5, true, "less ghee, butter, fried food and processed snacks"),
    // Vitamins
    n("vit_a", "Vitamin A", "mcg RAE", Cat::Vitamins, "eye", Some(1106), 0.5, true, "carrot, sweet potato, spinach, papaya, eggs"),
    n("vit_c", "Vitamin C", "mg", Cat::Vitamins, "citrus", Some(1162), 0.5, true, "amla, guava, citrus, capsicum, tomato"),
    n("vit_d", "Vitamin D", "mcg", Cat::Vitamins, "sun", Some(1114), 0.7, true, "morning sunlight, egg yolk, fatty fish, fortified milk"),
    n("vit_e", "Vitamin E", "mg", Cat::Vitamins, "shield", Some(1109), 0.3, true, "almonds, sunflower seeds, vegetable oils"),
    n("vit_k", "Vitamin K", "mcg", Cat::Vitamins, "leaf", Some(1185), 0.3, true, "leafy greens like spinach, methi and cabbage"),
    n("b1", "Vitamin B1 (thiamin)", "mg", Cat::Vitamins, "science", Some(1165), 0.3, true, "whole grains, pulses, nuts"),
    n("b2", "Vitamin B2 (riboflavin)", "mg", Cat::Vitamins, "science", Some(1166), 0.3, true, "milk, curd, eggs, leafy greens"),
    n("b3", "Vitamin B3 (niacin)", "mg", Cat::Vitamins, "science", Some(1167), 0.3, true, "peanuts, whole grains, chicken, fish"),
    n("b5", "Vitamin B5", "mg", Cat::Vitamins, "science", Some(1170), 0.2, true, "eggs, legumes, whole grains, mushrooms"),
    n("b6", "Vitamin B6", "mg", Cat::Vitamins, "science", Some(1175), 0.3, true, "banana, chickpeas, potato, fish"),
    n("folate", "Folate", "mcg DFE", Cat::Vitamins, "leaf", Some(1190), 0.5, true, "leafy greens, dal, chickpeas, oranges"),
    n("b12", "Vitamin B12", "mcg", Cat::Vitamins, "blood", Some(1178), 0.7, true, "milk, curd, paneer, eggs, fish, fortified foods"),
    // Minerals
    n("calcium", "Calcium", "mg", Cat::Minerals, "bone", Some(1087), 0.8, true, "milk, curd, paneer, ragi, sesame, tofu"),
    n("iron", "Iron", "mg", Cat::Minerals, "blood", Some(1089), 0.8, true, "lentils, spinach, rajma, chickpeas, jaggery, red meat; pair with vitamin C"),
    n("magnesium", "Magnesium", "mg", Cat::Minerals, "bolt", Some(1090), 0.5, true, "nuts, seeds, whole grains, legumes"),
    n("phosphorus", "Phosphorus", "mg", Cat::Minerals, "bone", Some(1091), 0.3, true, "dairy, pulses, nuts, whole grains"),
    n("potassium", "Potassium", "mg", Cat::Minerals, "bolt", Some(1092), 0.6, true, "banana, coconut water, potato, beans, spinach"),
    n("sodium", "Sodium", "mg", Cat::Minerals, "salt", Some(1093), 0.8, true, "less salt, pickles, papad and packaged snacks"),
    n("zinc", "Zinc", "mg", Cat::Minerals, "shield", Some(1095), 0.5, true, "pulses, nuts, seeds, dairy, meat"),
    n("copper", "Copper", "mg", Cat::Minerals, "shield", Some(1098), 0.2, true, "nuts, seeds, legumes, whole grains"),
    n("manganese", "Manganese", "mg", Cat::Minerals, "shield", Some(1101), 0.2, true, "whole grains, nuts, tea, legumes"),
    n("selenium", "Selenium", "mcg", Cat::Minerals, "shield", Some(1103), 0.3, true, "eggs, fish, seeds, whole grains"),
    // Lifestyle
    n("water", "Water", "ml", Cat::Hydration, "water", None, 0.9, false, "water, buttermilk, coconut water, unsweetened drinks"),
    n("sleep", "Sleep", "h", Cat::Sleep, "moon", None, 0.8, false, "a regular bedtime, less screen time at night"),
    n("activity", "Active minutes", "min", Cat::Activity, "walk", None, 0.7, false, "brisk walking, cycling, sports, yoga"),
    n("steps", "Steps", "steps", Cat::Activity, "steps", None, 0.5, false, "short walks after meals"),
    n("weight", "Weight", "kg", Cat::Body, "scale", None, 0.6, false, ""),
];

pub fn find(id: &str) -> Option<&'static Nutrient> {
    CATALOG.iter().find(|n| n.id == id)
}

pub fn usda_map(usda_id: u32) -> Option<&'static str> {
    CATALOG.iter().find(|n| n.usda == Some(usda_id)).map(|n| n.id)
}

/// "energy (kcal), protein (g), ..." for AI prompts.
pub fn food_list_for_prompt() -> String {
    CATALOG
        .iter()
        .filter(|n| n.food)
        .map(|n| format!("{} ({})", n.id, n.unit))
        .collect::<Vec<_>>()
        .join(", ")
}
