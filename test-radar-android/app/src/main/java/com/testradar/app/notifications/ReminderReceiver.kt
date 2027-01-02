package com.testradar.app.notifications

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.testradar.app.data.local.SettingsRepository
import com.testradar.app.data.local.TestRadarDatabase
import com.testradar.app.data.local.TestRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_MARK_STUDIED -> handleMarkStudied(context, intent)
            ACTION_SNOOZE_2H -> handleSnooze2h(context, intent)
            ACTION_MORNING_BRIEFING -> handleMorningBriefing(context)
            else -> handleFireReminder(context, intent)
        }
    }

    private fun handleSnooze2h(context: Context, intent: Intent) {
        val notifId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1)
        if (notifId != -1) {
            NotificationManagerCompat.from(context).cancel(notifId)
        }
        val testId = intent.getLongExtra(EXTRA_TEST_ID, -1L)
        val subject = intent.getStringExtra(EXTRA_SUBJECT).orEmpty()
        if (testId <= 0L || subject.isBlank()) return

        ReminderScheduler.scheduleSnooze(
            context = context.applicationContext,
            testId = testId,
            subject = subject,
            type = intent.getStringExtra(EXTRA_TYPE).orEmpty(),
            topic = intent.getStringExtra(EXTRA_TOPIC).orEmpty(),
            offsetDays = intent.getIntExtra(EXTRA_OFFSET_DAYS, 1),
            isPolish = intent.getBooleanExtra(EXTRA_IS_POLISH, false)
        )
    }

    private fun handleMorningBriefing(context: Context) {
        val appContext = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                withTimeout(8_000L) {
                    val db = TestRadarDatabase.getInstance(appContext)
                    val repo = TestRepository(db.testDao(), db)
                    val settings = SettingsRepository(appContext).current()
                    val isPolish = settings.language == com.testradar.app.data.model.AppLanguage.PL

                    // Always reschedule tomorrow's briefing first (forceTomorrow prevents double-fire on early delivery)
                    ReminderScheduler.syncMorningBriefing(appContext, settings, forceTomorrow = true)

                    if (!settings.morningBriefingEnabled) return@withTimeout
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED
                    ) {
                        return@withTimeout
                    }

                    val summary = ReminderCalculator.buildMorningBriefingSummary(
                        tests = repo.getAllTests(),
                        today = java.time.LocalDate.now(),
                        isPolish = isPolish
                    ) ?: return@withTimeout

                    ReminderScheduler.ensureChannel(appContext)
                    val launchIntent = appContext.packageManager.getLaunchIntentForPackage(appContext.packageName)
                    val contentPi = launchIntent?.let {
                        PendingIntent.getActivity(
                            appContext,
                            ReminderScheduler.MORNING_BRIEFING_REQUEST_CODE,
                            it,
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                        )
                    }
                    val notification = NotificationCompat.Builder(appContext, ReminderScheduler.CHANNEL_ID)
                        .setSmallIcon(com.testradar.app.R.drawable.ic_stat_radar)
                        .setContentTitle(summary.first)
                        .setContentText(summary.second)
                        .setStyle(NotificationCompat.BigTextStyle().bigText(summary.second))
                        .setPriority(NotificationCompat.PRIORITY_HIGH)
                        .setAutoCancel(true)
                        .apply { if (contentPi != null) setContentIntent(contentPi) }
                        .build()

                    NotificationManagerCompat.from(appContext)
                        .notify(ReminderScheduler.MORNING_BRIEFING_REQUEST_CODE, notification)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to deliver morning briefing", t)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun handleMarkStudied(context: Context, intent: Intent) {
        val testId = intent.getLongExtra(EXTRA_TEST_ID, -1L)
        val notifId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1)
        if (notifId != -1) {
            NotificationManagerCompat.from(context).cancel(notifId)
        }
        if (testId <= 0L) return

        val appContext = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                withTimeout(8_000L) {
                    val db = TestRadarDatabase.getInstance(appContext)
                    val repo = TestRepository(db.testDao(), db)
                    repo.setStudied(testId, true)
                    val settings = SettingsRepository(appContext).current()
                    ReminderScheduler.syncAll(appContext, repo.getAllTests(), settings)
                    com.testradar.app.widget.WidgetUpdater.refreshAll(appContext)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to mark test $testId studied from notification", t)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun handleFireReminder(context: Context, intent: Intent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val testId = intent.getLongExtra(EXTRA_TEST_ID, 0L)
        val subject = intent.getStringExtra(EXTRA_SUBJECT).orEmpty()
        val type = intent.getStringExtra(EXTRA_TYPE).orEmpty()
        val topic = intent.getStringExtra(EXTRA_TOPIC).orEmpty()
        val offsetDays = intent.getIntExtra(EXTRA_OFFSET_DAYS, 1)
        val isPolish = intent.getBooleanExtra(EXTRA_IS_POLISH, false)
        if (subject.isBlank()) return

        ReminderScheduler.ensureChannel(context)

        val whenLabel = if (isPolish) {
            when (offsetDays) {
                0 -> "Dzisiaj"
                1 -> "Jutro"
                else -> "Za $offsetDays dni"
            }
        } else {
            when (offsetDays) {
                0 -> "Today"
                1 -> "Tomorrow"
                else -> "In $offsetDays days"
            }
        }
        val title = "$whenLabel: $subject ($type)"
        val body = when {
            topic.isNotBlank() -> topic
            isPolish -> "Nadchodzący: $type — stuknij, aby otworzyć plan."
            else -> "Upcoming $type — tap to review your schedule."
        }
        val actionLabel = if (isPolish) "Oznacz jako nauczone" else "Mark Studied"
        val snoozeLabel = if (isPolish) "Drzemka 2h" else "Snooze 2h"

        val notifId = ReminderCalculator.requestCodeFor(testId, offsetDays)
        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
        val contentPi = launchIntent?.let {
            PendingIntent.getActivity(
                context,
                notifId,
                it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        val markStudiedIntent = Intent(context, ReminderReceiver::class.java).apply {
            action = ACTION_MARK_STUDIED
            putExtra(EXTRA_TEST_ID, testId)
            putExtra(EXTRA_NOTIFICATION_ID, notifId)
        }
        val markStudiedPi = PendingIntent.getBroadcast(
            context,
            notifId xor 0x4000_0000,
            markStudiedIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozeIntent = Intent(context, ReminderReceiver::class.java).apply {
            action = ACTION_SNOOZE_2H
            putExtra(EXTRA_TEST_ID, testId)
            putExtra(EXTRA_SUBJECT, subject)
            putExtra(EXTRA_TYPE, type)
            putExtra(EXTRA_TOPIC, topic)
            putExtra(EXTRA_OFFSET_DAYS, offsetDays)
            putExtra(EXTRA_IS_POLISH, isPolish)
            putExtra(EXTRA_NOTIFICATION_ID, notifId)
        }
        val snoozePi = PendingIntent.getBroadcast(
            context,
            notifId xor 0x3000_0000,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, ReminderScheduler.CHANNEL_ID)
            .setSmallIcon(com.testradar.app.R.drawable.ic_stat_radar)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .apply {
                if (contentPi != null) setContentIntent(contentPi)
            }
            .addAction(0, actionLabel, markStudiedPi)
            .addAction(0, snoozeLabel, snoozePi)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(notifId, notification)
        }.onFailure {
            Log.e(TAG, "Failed to post notification $notifId", it)
        }
    }

    companion object {
        private const val TAG = "ReminderReceiver"
        const val ACTION_FIRE_REMINDER = "com.testradar.app.ACTION_FIRE_REMINDER"
        const val ACTION_MARK_STUDIED = "com.testradar.app.ACTION_MARK_STUDIED"
        const val ACTION_SNOOZE_2H = "com.testradar.app.ACTION_SNOOZE_2H"
        const val ACTION_MORNING_BRIEFING = "com.testradar.app.ACTION_MORNING_BRIEFING"
        const val EXTRA_TEST_ID = "extra_test_id"
        const val EXTRA_SUBJECT = "extra_subject"
        const val EXTRA_TYPE = "extra_type"
        const val EXTRA_TOPIC = "extra_topic"
        const val EXTRA_DATE_ISO = "extra_date_iso"
        const val EXTRA_OFFSET_DAYS = "extra_offset_days"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
        const val EXTRA_IS_POLISH = "extra_is_polish"
    }
}
