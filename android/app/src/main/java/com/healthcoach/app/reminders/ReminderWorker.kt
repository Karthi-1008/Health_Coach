package com.healthcoach.app.reminders

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.healthcoach.app.HealthApp
import com.healthcoach.app.MainActivity
import com.healthcoach.app.R
import com.healthcoach.app.core.Core
import com.healthcoach.app.core.Reminder
import java.util.concurrent.TimeUnit

private const val CHANNEL = "health_reminders"
private const val NOTIFICATION_ID = 1001

object ReminderScheduler {
    /** Runs about every 2 hours. The Rust core decides whether anything is worth saying (daytime only, nothing spammy). */
    fun schedule(ctx: Context) {
        val request = PeriodicWorkRequestBuilder<ReminderWorker>(2, TimeUnit.HOURS).build()
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("health_reminders", ExistingPeriodicWorkPolicy.KEEP, request)
    }
}

class ReminderWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val prefs = (applicationContext as HealthApp).prefs
        if (!prefs.remindersEnabled) return Result.success()
        try {
            Core.setContext(prefs.usdaKey)
            val pick = Core.reminders().firstOrNull() ?: return Result.success()
            val now = System.currentTimeMillis()
            val repeated = pick.id == prefs.lastReminderId && now - prefs.lastReminderAt < 3 * 3_600_000L
            if (!repeated && post(applicationContext, pick)) {
                prefs.lastReminderId = pick.id
                prefs.lastReminderAt = now
            }
        } catch (e: Exception) {
            // No profile yet, or the core is busy. Try again next time.
        }
        return Result.success()
    }

    private fun post(ctx: Context, r: Reminder): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false

        ctx.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, "Health reminders", NotificationManager.IMPORTANCE_DEFAULT))

        val open = PendingIntent.getActivity(
            ctx, 0,
            Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_health)
            .setContentTitle(r.title)
            .setContentText(r.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(r.body))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(ctx).notify(NOTIFICATION_ID, n)
        return true
    }
}
