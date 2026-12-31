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
 * 4x2 / 4x1 Pixel OS Material You widget styled after Android's Media Player widget:
 * displays completed counts, an animated 6-frame squiggly progress line with vertical pill thumb,
 * and a bottom tonal card for the closest upcoming test.
 */
class StudyProgressWidgetProvider : AppWidgetProvider() {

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
        private val frameIds = intArrayOf(
            R.id.widget_squiggly_frame_0,
            R.id.widget_squiggly_frame_1,
            R.id.widget_squiggly_frame_2,
            R.id.widget_squiggly_frame_3,
            R.id.widget_squiggly_frame_4,
            R.id.widget_squiggly_frame_5
        )

        fun renderWidgets(
            context: Context,
            manager: AppWidgetManager,
            appWidgetIds: IntArray,
            loaded: LoadedWidgetState
        ) {
            val openPi = WidgetDataLoader.openAppPendingIntent(context, requestCode = 201)
            val scanPi = WidgetDataLoader.quickScanPendingIntent(context, requestCode = 202)
            val snapshot = loaded.snapshot
            val isPl = loaded.isPolish

            val activeColor = ContextCompat.getColor(context, R.color.widget_progress_fill)
            val trackColor = ContextCompat.getColor(context, R.color.widget_progress_track)

            // Pre-render 6 seamless phase-shifted Pixel Media Player squiggle frames once per update
            val waveFrames = Array(frameIds.size) { idx ->
                SquigglyProgressRenderer.renderFrame(
                    progressPercent = snapshot.progressPercent,
                    frameIndex = idx,
                    activeColor = activeColor,
                    trackColor = trackColor
                )
            }

            for (widgetId in appWidgetIds) {
                val views = RemoteViews(context.packageName, R.layout.widget_study_progress)
                views.setOnClickPendingIntent(R.id.widget_progress_root, openPi)
                views.setOnClickPendingIntent(R.id.widget_progress_scan_btn, scanPi)

                views.setTextViewText(
                    R.id.widget_progress_title,
                    if (isPl) "Postęp nauki" else "Study Progress"
                )
                views.setTextViewText(
                    R.id.widget_progress_percent,
                    "${snapshot.progressPercent}%"
                )
                views.setTextViewText(
                    R.id.widget_progress_fraction,
                    "${snapshot.completedTests} / ${snapshot.totalTests}"
                )
                views.setTextViewText(
                    R.id.widget_progress_subtitle,
                    WidgetStatsCalculator.formatProgressSubtitle(snapshot, isPl)
                )

                for (i in frameIds.indices) {
                    views.setImageViewBitmap(frameIds[i], waveFrames[i])
                }

                val next = snapshot.nextUp
                if (next == null) {
                    views.setTextViewText(R.id.widget_progress_next_badge, "✓")
                    views.setInt(
                        R.id.widget_progress_next_badge,
                        "setBackgroundResource",
                        R.drawable.widget_pill_bg
                    )
                    views.setTextColor(
                        R.id.widget_progress_next_badge,
                        ContextCompat.getColor(context, R.color.widget_pill_fg)
                    )
                    views.setTextViewText(
                        R.id.widget_progress_next_text,
                        if (isPl) "Wszystko opanowane — stuknij, aby zeskanować"
                        else "All clear — tap to scan Vulcan"
                    )
                } else {
                    val days = next.daysUntil(loaded.today)
                    val badgeText = WidgetStatsCalculator.formatCountdownBadge(days, isPl)
                    val (bgRes, fgRes) = when (WidgetStatsCalculator.urgencyFor(days)) {
                        WidgetUrgency.URGENT -> R.drawable.widget_badge_urgent to R.color.widget_urgent_fg
                        WidgetUrgency.SOON -> R.drawable.widget_badge_soon to R.color.widget_soon_fg
                        WidgetUrgency.NORMAL -> R.drawable.widget_badge_normal to R.color.widget_on_accent_bg
                    }
                    views.setTextViewText(R.id.widget_progress_next_badge, badgeText)
                    views.setInt(R.id.widget_progress_next_badge, "setBackgroundResource", bgRes)
                    views.setTextColor(
                        R.id.widget_progress_next_badge,
                        ContextCompat.getColor(context, fgRes)
                    )
                    val shortDate = WidgetDataLoader.formatShortDate(next.localDate(), next.dateIso, isPl)
                    val prefix = if (isPl) "Następny: " else "Next: "
                    views.setTextViewText(
                        R.id.widget_progress_next_text,
                        "$prefix${next.subject} • $shortDate"
                    )
                }

                manager.updateAppWidget(widgetId, views)
            }
        }
    }
}
