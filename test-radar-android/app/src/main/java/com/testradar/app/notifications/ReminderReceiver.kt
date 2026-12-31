package com.testradar.app.notifications

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.testradar.app.data.local.SettingsRepository
import com.testradar.app.data.local.TestRadarDatabase
import com.testradar.app.data.local.TestRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_MARK_STUDIED -> handleMarkStudied(context, intent)
            else -> handleFireReminder(context, intent)
        }
    }

    private fun handleMarkStudied(context: Context, intent: Intent) {
        val testId = intent.getLongExtra(EXTRA_TEST_ID, -1L)
        val notifId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1)
        if (notifId != -1) {
            NotificationManagerCompat.from(context).cancel(notifId)
        }
        if (testId <= 0L) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = TestRepository(TestRadarDatabase.getInstance(context).testDao())
                repo.setStudied(testId, true)
                val settings = SettingsRepository(context).current()
                ReminderScheduler.syncAll(context, repo.getAllTests(), settings)
                com.testradar.app.widget.WidgetUpdater.refreshAll(context)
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
        if (subject.isBlank()) return

        ReminderScheduler.ensureChannel(context)

        val whenLabel = when (offsetDays) {
            0 -> "Today"
            1 -> "Tomorrow"
            else -> "In $offsetDays days"
        }
        val title = "$whenLabel: $subject ($type)"
        val body = if (topic.isNotBlank()) topic else "Upcoming $type — tap to review your schedule."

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
            notifId + 100_000,
            markStudiedIntent,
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
            .addAction(0, "Mark Studied", markStudiedPi)
            .build()

        NotificationManagerCompat.from(context).notify(notifId, notification)
    }

    companion object {
        const val ACTION_FIRE_REMINDER = "com.testradar.app.ACTION_FIRE_REMINDER"
        const val ACTION_MARK_STUDIED = "com.testradar.app.ACTION_MARK_STUDIED"
        const val EXTRA_TEST_ID = "extra_test_id"
        const val EXTRA_SUBJECT = "extra_subject"
        const val EXTRA_TYPE = "extra_type"
        const val EXTRA_TOPIC = "extra_topic"
        const val EXTRA_DATE_ISO = "extra_date_iso"
        const val EXTRA_OFFSET_DAYS = "extra_offset_days"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
    }
}
