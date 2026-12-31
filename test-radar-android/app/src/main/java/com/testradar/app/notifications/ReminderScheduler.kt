package com.testradar.app.notifications

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.testradar.app.data.model.AppSettings
import com.testradar.app.data.model.TestItem
import java.time.ZonedDateTime

object ReminderScheduler {

    const val CHANNEL_ID = "testradar_reminders"
    private const val PREFS_NAME = "testradar_scheduled_alarms"
    private const val KEY_CODES = "codes"

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return

        val channel = NotificationChannel(
            CHANNEL_ID,
            "Upcoming Test Reminders",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Alerts before upcoming school tests from your Vulcan schedule"
            enableVibration(true)
        }
        manager.createNotificationChannel(channel)
    }

    fun syncAll(
        context: Context,
        tests: List<TestItem>,
        settings: AppSettings
    ) {
        ensureChannel(context)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        // Cancel previously registered alarms cleanly
        val oldCodes = prefs.getStringSet(KEY_CODES, emptySet()).orEmpty()
        for (codeStr in oldCodes) {
            val code = codeStr.toIntOrNull() ?: continue
            val intent = Intent(context, ReminderReceiver::class.java)
            val pi = PendingIntent.getBroadcast(
                context,
                code,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pi != null) {
                alarmManager.cancel(pi)
                pi.cancel()
            }
        }

        if (!settings.remindersEnabled) {
            prefs.edit().putStringSet(KEY_CODES, emptySet()).apply()
            return
        }

        val now = ZonedDateTime.now()
        val newCodes = mutableSetOf<String>()
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()

        for (test in tests) {
            val triggers = ReminderCalculator.computeTriggers(
                test = test,
                offsetsDays = settings.reminderOffsetsDays,
                hour = settings.reminderHour,
                minute = settings.reminderMinute,
                now = now
            )

            for (trigger in triggers) {
                val intent = Intent(context, ReminderReceiver::class.java).apply {
                    action = ReminderReceiver.ACTION_FIRE_REMINDER
                    putExtra(ReminderReceiver.EXTRA_TEST_ID, test.id)
                    putExtra(ReminderReceiver.EXTRA_SUBJECT, test.subject)
                    putExtra(ReminderReceiver.EXTRA_TYPE, test.type.labelPl)
                    putExtra(ReminderReceiver.EXTRA_TOPIC, test.topic)
                    putExtra(ReminderReceiver.EXTRA_DATE_ISO, test.dateIso)
                    putExtra(ReminderReceiver.EXTRA_OFFSET_DAYS, trigger.offsetDays)
                }
                val pi = PendingIntent.getBroadcast(
                    context,
                    trigger.requestCode,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                val scheduledExact = if (canExact) {
                    runCatching {
                        alarmManager.setExactAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP,
                            trigger.triggerAtMillis,
                            pi
                        )
                    }.isSuccess
                } else {
                    false
                }

                if (!scheduledExact) {
                    runCatching {
                        alarmManager.setAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP,
                            trigger.triggerAtMillis,
                            pi
                        )
                    }
                }
                newCodes += trigger.requestCode.toString()
            }
        }

        prefs.edit().putStringSet(KEY_CODES, newCodes).apply()
    }
}
