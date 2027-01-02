package com.testradar.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import com.testradar.app.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/**
 * 2x2 Google Pixel Clock/Weather-inspired widget displaying ONLY the single closest
 * upcoming unstudied test inside a scalloped countdown emblem, with completion badge
 * and one-tap Mark Studied + Quick Scan actions.
 */
class NextUpWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val appContext = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                withTimeout(8_000L) {
                    val loaded = WidgetDataLoader.load(appContext)
                    renderWidgets(appContext, appWidgetManager, appWidgetIds, loaded)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to update NextUp widget", t)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val TAG = "NextUpWidgetProvider"

        internal fun applyAdaptiveTextColor(context: Context, views: RemoteViews, viewId: Int, colorRes: Int) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                views.setColorStateList(viewId, "setTextColor", colorRes)
            } else {
                views.setTextColor(viewId, ContextCompat.getColor(context, colorRes))
            }
        }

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
                    applyAdaptiveTextColor(context, views, R.id.widget_next_countdown, R.color.widget_done_fg)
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
                    val markDoneIntent = Intent(context, WidgetActionReceiver::class.java).apply {
                        action = WidgetActionReceiver.ACTION_MARK_NEXT_STUDIED
                        putExtra(WidgetActionReceiver.EXTRA_TEST_ID, next.id)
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
                    applyAdaptiveTextColor(context, views, R.id.widget_next_countdown, fgRes)
                    views.setTextViewText(
                        R.id.widget_next_label,
                        if (isPl) "NAJBLIŻSZY" else "NEXT UP"
                    )
                    views.setTextViewText(R.id.widget_next_subject, next.subject)

                    val shortDate = WidgetDataLoader.formatShortDate(next.localDate(), next.dateIso, isPl)
                    views.setTextViewText(
                        R.id.widget_next_meta,
                        "${next.type.label(isPl)} • $shortDate"
                    )
                }

                manager.updateAppWidget(widgetId, views)
            }
        }
    }
}
