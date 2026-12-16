package com.healthcoach.app

import android.app.Application
import com.healthcoach.app.core.Core
import com.healthcoach.app.data.Prefs
import com.healthcoach.app.reminders.ReminderScheduler

class HealthApp : Application() {
    lateinit var prefs: Prefs
        private set

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        val db = getDatabasePath("health.db")
        db.parentFile?.mkdirs()
        runCatching { Core.start(db.absolutePath) }
        ReminderScheduler.schedule(this)
    }
}
