package com.healthcoach.app.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.util.TimeZone

/** Thrown for any error reported by the Rust core. `kind`: bad_key | rate_limited | network | error. */
class CoreException(val kind: String, message: String) : Exception(message)

/** Typed Kotlin face of the Rust core. Every call runs off the main thread. */
object Core {
    val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; explicitNulls = false }

    fun start(dbPath: String) {
        val out = json.parseToJsonElement(NativeCore.init(dbPath)).jsonObject
        out["err"]?.let { throw CoreException(out["kind"]?.jsonPrimitive?.contentOrNull ?: "error", it.jsonPrimitive.content) }
    }

    private suspend fun raw(method: String, args: JsonElement = JsonObject(emptyMap())): JsonElement =
        withContext(Dispatchers.IO) {
            val out = json.parseToJsonElement(NativeCore.call(method, args.toString())).jsonObject
            val err = out["err"]
            if (err != null) {
                throw CoreException(out["kind"]?.jsonPrimitive?.contentOrNull ?: "error", err.jsonPrimitive.content)
            }
            out["ok"] ?: JsonNull
        }

    private suspend fun <T> req(method: String, ser: KSerializer<T>, args: JsonElement = JsonObject(emptyMap())): T =
        json.decodeFromJsonElement(ser, raw(method, args))

    // ---- context ----
    /** Call at start and on every resume so the core knows the phone's UTC offset and the USDA key ("" means the shared DEMO_KEY). */
    suspend fun setContext(usdaKey: String? = null) {
        val offsetMin = TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60_000
        raw("set_context", buildJsonObject {
            put("tz_offset_min", offsetMin)
            put("usda_key", usdaKey ?: "")
        })
    }

    /** Which USDA key is active and what the last food lookup used. */
    suspend fun foodDbStatus(): FoodDbStatus = req("food_db_status", FoodDbStatus.serializer())

    /** Sends one tiny USDA request with the saved key and reports whether it works. */
    suspend fun foodDbCheck(): FoodDbStatus = req("food_db_check", FoodDbStatus.serializer())

    // ---- profile ----
    suspend fun profile(): Profile? = raw("profile_get").let { if (it is JsonNull) null else json.decodeFromJsonElement(Profile.serializer(), it) }
    suspend fun saveProfile(p: Profile): Profile = req("profile_save", Profile.serializer(), json.encodeToJsonElement(Profile.serializer(), p))

    // ---- providers ----
    suspend fun providers(): List<ProviderInfo> = req("providers_list", ListSerializer(ProviderInfo.serializer()))
    suspend fun connect(providerId: String, apiKey: String): ConnectResult =
        req("provider_connect", ConnectResult.serializer(), buildJsonObject { put("provider_id", providerId); put("api_key", apiKey) })
    suspend fun restore(apiKey: String): RestoreResult =
        req("provider_restore", RestoreResult.serializer(), buildJsonObject { put("api_key", apiKey) })

    // ---- targets ----
    suspend fun refreshTargets(): TargetsResult = req("targets_refresh", TargetsResult.serializer())

    // ---- chat ----
    suspend fun chat(text: String, via: String): ChatResult =
        req("chat_send", ChatResult.serializer(), buildJsonObject { put("text", text); put("via", via) })
    suspend fun chatHistory(limit: Int = 40): List<ChatLine> =
        req("chat_history", ListSerializer(ChatLine.serializer()), buildJsonObject { put("limit", limit) })

    // ---- dashboard and data ----
    suspend fun dashboard(): Dashboard = req("dashboard", Dashboard.serializer())
    suspend fun meals(): List<Meal> = req("meals", ListSerializer(Meal.serializer()))
    suspend fun history(id: String, days: Int = 7): History =
        req("history", History.serializer(), buildJsonObject { put("id", id); put("days", days) })
    suspend fun reminders(): List<Reminder> = req("reminders", ListSerializer(Reminder.serializer()))
    suspend fun deleteMeal(id: Long) { raw("meal_delete", buildJsonObject { put("id", id) }) }
    suspend fun updateMeal(id: Long, grams: Double) { raw("meal_update", buildJsonObject { put("id", id); put("grams", grams) }) }
    suspend fun logLifestyle(kind: String, value: Double) { raw("lifestyle_log", buildJsonObject { put("kind", kind); put("value", value) }) }
}
