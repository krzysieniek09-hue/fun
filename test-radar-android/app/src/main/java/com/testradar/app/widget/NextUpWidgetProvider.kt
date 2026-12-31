package com.testradar.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import com.testradar.app.R
import com.testradar.app.data.local.SettingsRepository
import com.testradar.app.data.local.TestRadarDatabase
import com.testradar.app.data.local.TestRepository
import com.testradar.app.notifications.ReminderScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 2x2 Google Pixel Clock/Weather-inspired widget displaying ONLY the single closest
 * upcoming unstudied test inside a scalloped countdown emblem, with completion badge
 * and one-tap Mark Studied + Quick Scan actions.
 */
class NextUpWidgetProvider : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_MARK_NEXT_STUDIED) {
            val testId = intent.getLongExtra(EXTRA_TEST_ID, -1L)
            if (testId > 0L) {
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val repo = TestRepository(TestRadarDatabase.getInstance(context).testDao())
                        repo.setStudied(testId, true)
                        val settings = SettingsRepository(context).current()
                        ReminderScheduler.syncAll(context, repo.getAllTests(), settings)
                        WidgetUpdater.refreshAll(context)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
            return
        }
        super.onReceive(context, intent)
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val loaded = WidgetDataLoader.load(context)
                renderWidgets(context, appWidgetManager, appWidgetIds, loaded)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_MARK_NEXT_STUDIED = "com.testradar.app.widget.ACTION_MARK_NEXT_STUDIED"
        private const val EXTRA_TEST_ID = "extra_widget_test_id"

        fun renderWidgets(
            context: Context,
            manager: AppWidgetManager,
            appWidgetIds: IntArray,
            loaded: LoadedWidgetState
        ) {
            val openPi = WidgetDataLoader.openAppPendingIntent(context, requestCode = 101)
            val scanPi = WidgetDataLoader.quickScanPendingIntent(context, requestCode = 102)
            val snapshot = loaded.snapshot
            val isPl = loaded.isPolish

            for (widgetId in appWidgetIds) {
                val views = RemoteViews(context.packageName, R.layout.widget_next_up)
                views.setOnClickPendingIntent(R.id.widget_next_root, openPi)
                views.setOnClickPendingIntent(R.id.widget_next_scan_btn, scanPi)

                views.setTextViewText(
                    R.id.widget_next_completed_pill,
                    WidgetStatsCalculator.formatCompletedPill(snapshot)
                )

                val next = snapshot.nextUp
                if (next == null) {
                    views.setViewVisibility(R.id.widget_next_done_btn, View.GONE)
                    views.setImageViewResource(R.id.widget_next_cookie_bg, R.drawable.widget_shape_cookie_done)
                    views.setTextViewText(R.id.widget_next_countdown, "✓")
                    views.setTextColor(
                        R.id.widget_next_countdown,
                        ContextCompat.getColor(context, R.color.widget_done_fg)
                    )
                    views.setTextViewText(
                        R.id.widget_next_label,
                        if (isPl) "GOTOWE" else "ALL CLEAR"
                    )
                    views.setTextViewText(
                        R.id.widget_next_subject,
                        if (isPl) "Czysty radar" else "No tests left"
                    )
                    views.setTextViewText(
                        R.id.widget_next_meta,
                        if (isPl) "Stuknij, aby zeskanować" else "Tap to scan Vulcan"
                    )
                } else {
                    views.setViewVisibility(R.id.widget_next_done_btn, View.VISIBLE)
                    val markDoneIntent = Intent(context, NextUpWidgetProvider::class.java).apply {
                        action = ACTION_MARK_NEXT_STUDIED
                        putExtra(EXTRA_TEST_ID, next.id)
                    }
                    val markDonePi = PendingIntent.getBroadcast(
                        context,
                        103 + widgetId,
                        markDoneIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    views.setOnClickPendingIntent(R.id.widget_next_done_btn, markDonePi)

                    val days = next.daysUntil(loaded.today)
                    val countdown = WidgetStatsCalculator.formatCountdownBadge(days, isPl)
                    val (cookieRes, fgRes) = when (WidgetStatsCalculator.urgencyFor(days)) {
                        WidgetUrgency.URGENT -> R.drawable.widget_shape_cookie_urgent to R.color.widget_urgent_fg
                        WidgetUrgency.SOON -> R.drawable.widget_shape_cookie_soon to R.color.widget_soon_fg
                        WidgetUrgency.NORMAL -> R.drawable.widget_shape_cookie_normal to R.color.widget_on_accent_bg
                    }
                    views.setImageViewResource(R.id.widget_next_cookie_bg, cookieRes)
                    views.setTextViewText(R.id.widget_next_countdown, countdown)
                    views.setTextColor(
                        R.id.widget_next_countdown,
                        ContextCompat.getColor(context, fgRes)
                    )
                    views.setTextViewText(
                        R.id.widget_next_label,
                        if (isPl) "NAJBLIŻSZY" else "NEXT UP"
                    )
                    views.setTextViewText(R.id.widget_next_subject, next.subject)

                    val shortDate = WidgetDataLoader.formatShortDate(next.localDate(), next.dateIso, isPl)
                    views.setTextViewText(
                        R.id.widget_next_meta,
                        "${next.type.labelPl} • $shortDate"
                    )
                }

                manager.updateAppWidget(widgetId, views)
            }
        }
    }
}
