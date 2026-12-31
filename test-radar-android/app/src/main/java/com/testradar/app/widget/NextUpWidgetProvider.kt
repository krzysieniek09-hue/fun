package com.testradar.app.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import com.testradar.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 2x2 Pixel OS Material 3 Expressive widget displaying ONLY the single closest
 * upcoming unstudied test inside a scalloped countdown emblem, plus completion badge.
 */
class NextUpWidgetProvider : AppWidgetProvider() {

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
                    R.id.widget_next_label,
                    if (isPl) "NAJBLIŻSZY" else "NEXT UP"
                )
                views.setTextViewText(
                    R.id.widget_next_completed_pill,
                    WidgetStatsCalculator.formatCompletedPill(snapshot)
                )

                val next = snapshot.nextUp
                if (next == null) {
                    views.setImageViewResource(R.id.widget_next_cookie_bg, R.drawable.widget_shape_cookie_done)
                    views.setTextViewText(R.id.widget_next_countdown, "✓")
                    views.setTextColor(
                        R.id.widget_next_countdown,
                        ContextCompat.getColor(context, R.color.widget_done_fg)
                    )
                    views.setTextViewText(
                        R.id.widget_next_subject,
                        if (isPl) "Czysty radar" else "All clear"
                    )
                    views.setTextViewText(
                        R.id.widget_next_meta,
                        if (isPl) "Stuknij, aby zeskanować" else "Tap to scan Vulcan"
                    )
                } else {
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
