package com.healthcoach.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * The AI API key is kept in Keystore-backed encrypted preferences. If encryption is unavailable on a device,
 * the key is held in memory only (the user pastes it again next launch) rather than stored in plain text.
 */
class Prefs(ctx: Context) {
    private val plain: SharedPreferences = ctx.getSharedPreferences("hc_prefs", Context.MODE_PRIVATE)

    private val secure: SharedPreferences? = try {
        val master = MasterKey.Builder(ctx).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        EncryptedSharedPreferences.create(
            ctx, "hc_secure", master,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    } catch (e: Exception) {
        null
    }

    private var memoryKey: String = ""

    var apiKey: String
        get() = secure?.getString("api_key", "") ?: memoryKey
        set(v) {
            memoryKey = v
            secure?.edit()?.putString("api_key", v)?.apply()
        }

    /** Optional personal USDA FoodData Central key. The default shared DEMO_KEY has very low limits. */
    var usdaKey: String
        get() = plain.getString("usda_key", "") ?: ""
        set(v) = plain.edit().putString("usda_key", v.trim()).apply()

    var remindersEnabled: Boolean
        get() = plain.getBoolean("reminders", true)
        set(v) = plain.edit().putBoolean("reminders", v).apply()

    var lastReminderId: String
        get() = plain.getString("last_reminder_id", "") ?: ""
        set(v) = plain.edit().putString("last_reminder_id", v).apply()

    var lastReminderAt: Long
        get() = plain.getLong("last_reminder_at", 0L)
        set(v) = plain.edit().putLong("last_reminder_at", v).apply()

    var askedNotifications: Boolean
        get() = plain.getBoolean("asked_notifications", false)
        set(v) = plain.edit().putBoolean("asked_notifications", v).apply()
}
