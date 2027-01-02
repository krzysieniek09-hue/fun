package com.testradar.app.notifications

import android.Manifest
import android.app.AlarmManager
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
import com.testradar.app.data.model.AppLanguage
import com.testradar.app.data.model.AppSettings
import com.testradar.app.data.model.TestItem
import java.time.ZonedDateTime

object ReminderScheduler {

    const val CHANNEL_ID = "testradar_reminders"
    internal const val TEST_NOTIFICATION_ID = 999_001
    private const val PREFS_NAME = "testradar_scheduled_alarms"
    private const val KEY_CODES = "codes"

    /**
     * Single canonical action used for both scheduling and cancelling PendingIntents
     * so `Intent.filterEquals()` always matches and deleted/studied alarms never linger.
     */
    internal const val SCHEDULE_ACTION = ReminderReceiver.ACTION_FIRE_REMINDER
    internal const val CANCEL_ACTION = ReminderReceiver.ACTION_FIRE_REMINDER

    internal fun buildCancelIntent(context: Context): Intent {
        return Intent(context, ReminderReceiver::class.java).apply {
            action = CANCEL_ACTION
        }
    }

    internal fun buildScheduleIntent(
        context: Context,
        test: TestItem,
        offsetDays: Int,
        isPolish: Boolean = false
    ): Intent {
        return Intent(context, ReminderReceiver::class.java).apply {
            action = SCHEDULE_ACTION
            putExtra(ReminderReceiver.EXTRA_TEST_ID, test.id)
            putExtra(ReminderReceiver.EXTRA_SUBJECT, test.subject)
            putExtra(ReminderReceiver.EXTRA_TYPE, test.type.label(isPolish))
            putExtra(ReminderReceiver.EXTRA_TOPIC, test.topic)
            putExtra(ReminderReceiver.EXTRA_DATE_ISO, test.dateIso)
            putExtra(ReminderReceiver.EXTRA_OFFSET_DAYS, offsetDays)
            putExtra(ReminderReceiver.EXTRA_IS_POLISH, isPolish)
        }
    }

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

    /**
     * Fires an immediate sample notification so users can verify Android notification
     * permissions and channel settings from the Settings screen.
     */
    fun sendTestNotification(context: Context, isPolish: Boolean): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        ensureChannel(context)
        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
        val contentPi = launchIntent?.let {
            PendingIntent.getActivity(
                context,
                TEST_NOTIFICATION_ID,
                it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
        val title = if (isPolish) {
            "TestRadar: Powiadomienia działają"
        } else {
            "TestRadar: Reminders are working"
        }
        val body = if (isPolish) {
            "Tak będzie wyglądać przypomnienie przed sprawdzianem z Vulcana."
        } else {
            "This is how upcoming Vulcan test alerts will appear on your phone."
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(com.testradar.app.R.drawable.ic_stat_radar)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .apply {
                if (contentPi != null) setContentIntent(contentPi)
            }
            .build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(TEST_NOTIFICATION_ID, notification)
            true
        }.getOrDefault(false)
    }

    @Synchronized
    fun syncAll(
        context: Context,
        tests: List<TestItem>,
        settings: AppSettings
    ) {
        ensureChannel(context)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val isPolish = settings.language == AppLanguage.PL

        // Cancel previously registered alarms cleanly (matching action + component)
        val oldCodes = prefs.getStringSet(KEY_CODES, emptySet()).orEmpty()
        for (codeStr in oldCodes) {
            val code = codeStr.toIntOrNull() ?: continue
            val intent = buildCancelIntent(context)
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

        val now = ZonedDateTime.now()
        if (!settings.remindersEnabled) {
            prefs.edit().putStringSet(KEY_CODES, emptySet()).apply()
            syncMorningBriefing(context, settings, now)
            return
        }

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
                val intent = buildScheduleIntent(context, test, trigger.offsetDays, isPolish = isPolish)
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
        syncMorningBriefing(context, settings, now)
    }

    @Synchronized
    fun syncMorningBriefing(
        context: Context,
        settings: AppSettings,
        now: ZonedDateTime = ZonedDateTime.now(),
        forceTomorrow: Boolean = false
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderReceiver.ACTION_MORNING_BRIEFING
        }
        val existingPi = PendingIntent.getBroadcast(
            context,
            MORNING_BRIEFING_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (!settings.morningBriefingEnabled) {
            if (existingPi != null) {
                alarmManager.cancel(existingPi)
                existingPi.cancel()
            }
            return
        }

        val triggerAtMillis = ReminderCalculator.computeNextMorningBriefingMillis(
            hour = settings.morningBriefingHour,
            minute = settings.morningBriefingMinute,
            now = now,
            forceTomorrow = forceTomorrow
        )
        val pi = PendingIntent.getBroadcast(
            context,
            MORNING_BRIEFING_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleAlarmCompat(alarmManager, triggerAtMillis, pi)
    }

    @Synchronized
    fun scheduleSnooze(
        context: Context,
        testId: Long,
        subject: String,
        type: String,
        topic: String,
        offsetDays: Int,
        isPolish: Boolean,
        delayMillis: Long = SNOOZE_DELAY_MILLIS
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val snoozeIntent = Intent(context, ReminderReceiver::class.java).apply {
            action = SCHEDULE_ACTION
            putExtra(ReminderReceiver.EXTRA_TEST_ID, testId)
            putExtra(ReminderReceiver.EXTRA_SUBJECT, subject)
            putExtra(ReminderReceiver.EXTRA_TYPE, type)
            putExtra(ReminderReceiver.EXTRA_TOPIC, topic)
            putExtra(ReminderReceiver.EXTRA_OFFSET_DAYS, offsetDays)
            putExtra(ReminderReceiver.EXTRA_IS_POLISH, isPolish)
        }
        val requestCode = ReminderCalculator.requestCodeFor(testId, offsetDays) xor 0x2000_0000
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleAlarmCompat(alarmManager, System.currentTimeMillis() + delayMillis, pi)

        // Track snooze request code so syncAll() cancels it if the test is studied/deleted or alerts are disabled
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val updated = HashSet(prefs.getStringSet(KEY_CODES, emptySet()).orEmpty())
        updated.add(requestCode.toString())
        prefs.edit().putStringSet(KEY_CODES, updated).apply()
    }

    private fun scheduleAlarmCompat(
        alarmManager: AlarmManager,
        triggerAtMillis: Long,
        pi: PendingIntent
    ) {
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
        val scheduledExact = if (canExact) {
            runCatching {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            }.isSuccess
        } else {
            false
        }
        if (!scheduledExact) {
            runCatching {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            }
        }
    }

    internal const val MORNING_BRIEFING_REQUEST_CODE = 999_050
    internal const val SNOOZE_DELAY_MILLIS = 2L * 60L * 60L * 1000L // 2 hours
}
