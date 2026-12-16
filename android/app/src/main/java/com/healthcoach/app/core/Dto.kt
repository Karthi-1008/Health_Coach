package com.healthcoach.app.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonPrimitive

// These classes mirror the JSON produced by the Rust core (rust-core/src). Keep both sides in sync.

@Serializable
data class Profile(
    val name: String = "",
    val age: Int = 0,
    val gender: String = "male",
    @SerialName("height_cm") val heightCm: Double = 0.0,
    @SerialName("weight_kg") val weightKg: Double = 0.0,
    val country: String = "India",
    val state: String = "",
    val city: String = "",
    val diet: String = "veg",
    val activity: String = "light",
    val goal: String = "maintain",
    val conditions: List<String> = emptyList(),
    val allergies: List<String> = emptyList(),
    val language: String = "English",
    val bmi: Double = 0.0,
    @SerialName("bmi_category") val bmiCategory: String = "",
)

@Serializable
data class ProviderInfo(
    val id: String,
    val name: String,
    /** free | trial | paid */
    val tier: String,
    @SerialName("key_url") val keyUrl: String = "",
    val limits: String = "",
    val voice: String = "",
    val connected: Boolean = false,
)

@Serializable
data class ConnectResult(
    @SerialName("provider_id") val providerId: String = "",
    val name: String = "",
    val models: List<String> = emptyList(),
)

@Serializable
data class RestoreResult(
    val connected: Boolean = false,
    @SerialName("provider_id") val providerId: String = "",
)

@Serializable
data class TargetsResult(
    val updated: Int = 0,
    val priority: List<String> = emptyList(),
    val notes: String = "",
    @SerialName("used_web") val usedWeb: Boolean = false,
)

@Serializable
data class Factor(
    val id: String,
    val name: String,
    val unit: String,
    val icon: String,
    val category: String,
    val consumed: Double = 0.0,
    val min: Double? = null,
    val max: Double? = null,
    val target: Double = 0.0,
    val pct: Double = 0.0,
    /** nodata | low | building | on_track | ok | near | over */
    val status: String = "nodata",
    val coverage: Double = 1.0,
    val partial: Boolean = false,
    val source: String = "",
    val tip: String = "",
    val nudge: String? = null,
    val score: Double = 0.0,
    val extra: JsonObject? = null,
) {
    val bmi: Double? get() = extra?.get("bmi")?.jsonPrimitive?.doubleOrNull
    val weightDelta7d: Double? get() = extra?.get("delta_7d")?.let { runCatching { it.jsonPrimitive.doubleOrNull }.getOrNull() }
}

@Serializable
data class Category(
    val id: String,
    val title: String,
    val icon: String,
    val color: String,
    @SerialName("ring_pct") val ringPct: Double = 0.0,
    @SerialName("on_track") val onTrack: Int = 0,
    val total: Int = 0,
    val headline: String = "",
    val attention: Boolean = false,
    val factors: List<Factor> = emptyList(),
)

@Serializable
data class MiniFactor(
    val id: String,
    val name: String,
    val unit: String,
    val consumed: Double = 0.0,
    val target: Double = 0.0,
    val pct: Double = 0.0,
)

@Serializable
data class Summary(
    val kcal: MiniFactor? = null,
    val macros: List<MiniFactor> = emptyList(),
    val coach: String = "",
    val bmi: Double = 0.0,
    @SerialName("bmi_category") val bmiCategory: String = "",
    @SerialName("meals_logged") val mealsLogged: Int = 0,
)

@Serializable
data class Dashboard(
    val date: String = "",
    val summary: Summary = Summary(),
    val categories: List<Category> = emptyList(),
    @SerialName("for_you") val forYou: List<Factor> = emptyList(),
)

@Serializable
data class Logged(
    val id: Long = 0,
    val name: String = "",
    val grams: Double = 0.0,
    val meal: String = "",
    val kcal: Double = 0.0,
    val estimated: Boolean = false,
    val source: String = "",
)

@Serializable
data class FoodDbLast(
    val at: Long = 0,
    val query: String = "",
    /** What the USDA call did: ok, HTTP 401 (key rejected), not called (saved result), ... */
    val usda: String = "",
    /** Where the saved numbers came from: USDA FoodData Central, India seed table (approximate), AI estimate, ... */
    val source: String = "",
)

@Serializable
data class FoodDbStatus(
    @SerialName("personal_key") val personalKey: Boolean = false,
    @SerialName("key_hint") val keyHint: String = "",
    /** "Your USDA key" or "Shared DEMO_KEY" */
    val using: String = "",
    val last: FoodDbLast? = null,
    val ok: Boolean = true,
    val message: String = "",
)

@Serializable
data class LifeLogged(val kind: String = "", val value: Double = 0.0, val unit: String = "")

@Serializable
data class ChatResult(
    val reply: String = "",
    val logged: List<Logged> = emptyList(),
    @SerialName("lifestyle_logged") val lifestyleLogged: List<LifeLogged> = emptyList(),
)

@Serializable
data class ChatLine(val role: String, val text: String, val ts: Long = 0)

@Serializable
data class Meal(
    val id: Long,
    val ts: Long = 0,
    val meal: String = "",
    val name: String = "",
    val grams: Double = 0.0,
    val quantity: Double = 0.0,
    val unit: String = "",
    val kcal: Double = 0.0,
    val protein: Double = 0.0,
    val carbs: Double = 0.0,
    val fat: Double = 0.0,
    val estimated: Boolean = false,
    val packaged: Boolean = false,
    val source: String = "",
    val note: String = "",
)

@Serializable
data class HistoryPoint(val date: String, val value: Double = 0.0)

@Serializable
data class History(
    val id: String,
    val name: String = "",
    val unit: String = "",
    val target: Double = 0.0,
    val points: List<HistoryPoint> = emptyList(),
)

@Serializable
data class Reminder(val id: String, val title: String, val body: String = "")
