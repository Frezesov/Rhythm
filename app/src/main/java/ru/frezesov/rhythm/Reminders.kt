package ru.frezesov.rhythm

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.compose.ui.graphics.toArgb
import androidx.core.net.toUri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.ZonedDateTime

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Reminders.TICK, Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_TIME_CHANGED -> Unit
            else -> return
        }
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                Reminders.refresh(context.applicationContext)
            } finally {
                pending.finish()
            }
        }
    }
}

object Reminders {
    const val TICK = "ru.frezesov.rhythm.REMINDER"
    private const val CHANNEL = "payments"
    const val OPEN = "open_subscription"
    private const val DUE = "due_day"
    private const val TAG = "payment-"
    private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

    fun allowed(context: Context): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java)
        return manager.areNotificationsEnabled() &&
            manager.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    fun afterRestore(context: Context) {
        runCatching {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.activeNotifications.filter { it.tag?.startsWith(TAG) == true }
                .forEach { manager.cancel(it.tag, it.id) }
        }.onFailure { Log.w("Rhythm", "Unable to dismiss previous reminders", it) }
        refresh(context)
    }

    // Получатель будильника и экран могут запуститься одновременно. Для обоих читаем свежие данные.
    @Synchronized
    fun refresh(context: Context, runningJob: Int? = null) {
        try {
            Storage(context).use { sync(context, it, runningJob) }
        } catch (e: Exception) {
            Log.e("Rhythm", "Unable to update reminders", e)
        }
    }

    private fun sync(context: Context, storage: Storage, runningJob: Int?) {
        val prefs = context.getSharedPreferences("preferences", Context.MODE_PRIVATE)
        val systemLanguage = context.resources.configuration.locales[0].language
        val lang = prefs.getInt("language", 0)
        val words = Words(lang == 2 || lang == 0 && systemLanguage != "ru")
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL,
            words("Оплата подписок", "Subscription payments"), NotificationManager.IMPORTANCE_DEFAULT))

        val now = ZonedDateTime.now()
        val plan = storage.planReminders(storage.reminderSettings(), now)
        val alarm = context.getSystemService(AlarmManager::class.java)
        val tick = PendingIntent.getBroadcast(context, 0,
            Intent(context, ReminderReceiver::class.java).setAction(TICK), FLAGS)
        // Достаточно одного будильника на ближайшую группу платежей. Точная минута не обязательна.
        val target = plan.next?.toInstant()?.toEpochMilli()
        runCatching {
            if (target != null) alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, target, tick)
            else alarm.cancel(tick)
        }.onFailure { Log.e("Rhythm", "Alarm scheduling failed", it) }
        runCatching { ReminderJob.schedule(context, target, runningJob) }
            .onFailure { Log.e("Rhythm", "Backup scheduling failed", it) }

        val active = plan.relevant.associate { (TAG + it.id) to it.due.toEpochDay() }
        manager.activeNotifications.forEach {
            if (it.tag?.startsWith(TAG) == true && active[it.tag] != it.notification.extras.getLong(DUE)) {
                manager.cancel(it.tag, it.id)
            }
        }

        if (!allowed(context)) return
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED) return
        val accent = Accent.entries.firstOrNull { it.name == prefs.getString("accent", null) } ?: Accent.IRIS
        for (s in plan.ready) {
            val launch = Intent(context, MainActivity::class.java).apply {
                data = "rhythm://subscription/${s.id}".toUri()
                putExtra(OPEN, s.id)
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val open = PendingIntent.getActivity(context, 0, launch, FLAGS)
            val until = s.due.plusDays(1).atStartOfDay(now.zone)
            val service = listOf(s.name, s.plan).filter { it.isNotBlank() }.joinToString(" ")
            val title = words.countdown(s.due, now.toLocalDate()) + " · " + service
            val body = words.amount(s.price, s.money) + "  ·  " + words.date(s.due, true)
            val notification = Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_reminder)
                .setColor(accent.middle.toArgb())
                .setCategory(Notification.CATEGORY_REMINDER)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setContentTitle(title).setContentText(body)
                .setContentIntent(open).setAutoCancel(true).setOnlyAlertOnce(true)
                .setTimeoutAfter(Duration.between(now, until).toMillis())
                .addExtras(Bundle().apply { putLong(DUE, s.due.toEpochDay()) })
                .build()
            manager.notify(TAG + s.id, 1, notification)
            storage.markReminded(s)
        }
    }
}
