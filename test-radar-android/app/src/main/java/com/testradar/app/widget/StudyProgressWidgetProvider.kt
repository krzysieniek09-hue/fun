package com.testradar.app.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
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
 * 4x2 / 4x1 Pixel OS Material You widget styled after Android's Media Player widget:
 * displays completed counts, an animated 6-frame squiggly progress line with vertical pill thumb
 * (switching to a zero-overhead static render at 0% or 100%), and a bottom tonal card for the
 * closest upcoming test.
 */
class StudyProgressWidgetProvider : AppWidgetProvider() {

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
                Log.e(TAG, "Failed to update StudyProgress widget", t)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val TAG = "StudyProgressWidget"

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

            // Only animate the 6-frame ViewFlipper when study progress is actively in progress (1..99%).
            // At 0% or 100%, send a single static bitmap (46 KB instead of 276 KB) and stop flipping to save battery.
            val animateWave = snapshot.totalTests > 0 && snapshot.progressPercent in 1..99
            val staticFrame = if (!animateWave) {
                SquigglyProgressRenderer.renderFrame(
                    progressPercent = snapshot.progressPercent,
                    frameIndex = 0,
                    activeColor = activeColor,
                    trackColor = trackColor
                )
            } else {
                null
            }
            val waveFrames = if (animateWave) {
                Array(frameIds.size) { idx ->
                    SquigglyProgressRenderer.renderFrame(
                        progressPercent = snapshot.progressPercent,
                        frameIndex = idx,
                        activeColor = activeColor,
                        trackColor = trackColor
                    )
                }
            } else {
                null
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

                if (animateWave && waveFrames != null) {
                    views.setViewVisibility(R.id.widget_squiggly_flipper, View.VISIBLE)
                    views.setViewVisibility(R.id.widget_squiggly_static, View.GONE)
                    for (i in frameIds.indices) {
                        views.setImageViewBitmap(frameIds[i], waveFrames[i])
                    }
                } else if (staticFrame != null) {
                    views.setViewVisibility(R.id.widget_squiggly_flipper, View.GONE)
                    views.setViewVisibility(R.id.widget_squiggly_static, View.VISIBLE)
                    views.setImageViewBitmap(R.id.widget_squiggly_static, staticFrame)
                }

                val next = snapshot.nextUp
                if (next == null) {
                    views.setTextViewText(R.id.widget_progress_next_badge, "✓")
                    views.setInt(
                        R.id.widget_progress_next_badge,
                        "setBackgroundResource",
                        R.drawable.widget_pill_bg
                    )
                    NextUpWidgetProvider.applyAdaptiveTextColor(
                        context,
                        views,
                        R.id.widget_progress_next_badge,
                        R.color.widget_pill_fg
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
                    NextUpWidgetProvider.applyAdaptiveTextColor(
                        context,
                        views,
                        R.id.widget_progress_next_badge,
                        fgRes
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
