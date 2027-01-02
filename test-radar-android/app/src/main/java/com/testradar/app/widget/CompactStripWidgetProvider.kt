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
 * Slim 4x1 Pixel OS Material You strip widget combining the closest upcoming test badge,
 * subject name, study progress percentage, animated squiggly bar (static at 0%/100% to save
 * battery), and a Quick Scan shortcut in a single home screen row.
 */
class CompactStripWidgetProvider : AppWidgetProvider() {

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
                Log.e(TAG, "Failed to update CompactStrip widget", t)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val TAG = "CompactStripWidget"

        private val frameIds = intArrayOf(
            R.id.widget_strip_squiggly_0,
            R.id.widget_strip_squiggly_1,
            R.id.widget_strip_squiggly_2,
            R.id.widget_strip_squiggly_3,
            R.id.widget_strip_squiggly_4,
            R.id.widget_strip_squiggly_5
        )

        fun renderWidgets(
            context: Context,
            manager: AppWidgetManager,
            appWidgetIds: IntArray,
            loaded: LoadedWidgetState
        ) {
            val openPi = WidgetDataLoader.openAppPendingIntent(context, requestCode = 301)
            val scanPi = WidgetDataLoader.quickScanPendingIntent(context, requestCode = 302)
            val snapshot = loaded.snapshot
            val isPl = loaded.isPolish

            val activeColor = ContextCompat.getColor(context, R.color.widget_progress_fill)
            val trackColor = ContextCompat.getColor(context, R.color.widget_progress_track)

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
                val views = RemoteViews(context.packageName, R.layout.widget_compact_strip)
                views.setOnClickPendingIntent(R.id.widget_strip_root, openPi)
                views.setOnClickPendingIntent(R.id.widget_strip_scan_btn, scanPi)

                views.setTextViewText(R.id.widget_strip_percent, "${snapshot.progressPercent}%")

                if (animateWave && waveFrames != null) {
                    views.setViewVisibility(R.id.widget_strip_squiggly_flipper, View.VISIBLE)
                    views.setViewVisibility(R.id.widget_strip_squiggly_static, View.GONE)
                    for (i in frameIds.indices) {
                        views.setImageViewBitmap(frameIds[i], waveFrames[i])
                    }
                } else if (staticFrame != null) {
                    views.setViewVisibility(R.id.widget_strip_squiggly_flipper, View.GONE)
                    views.setViewVisibility(R.id.widget_strip_squiggly_static, View.VISIBLE)
                    views.setImageViewBitmap(R.id.widget_strip_squiggly_static, staticFrame)
                }

                val next = snapshot.nextUp
                if (next == null) {
                    views.setTextViewText(R.id.widget_strip_badge, "✓")
                    views.setInt(
                        R.id.widget_strip_badge,
                        "setBackgroundResource",
                        R.drawable.widget_pill_bg
                    )
                    NextUpWidgetProvider.applyAdaptiveTextColor(
                        context,
                        views,
                        R.id.widget_strip_badge,
                        R.color.widget_pill_fg
                    )
                    views.setTextViewText(
                        R.id.widget_strip_subject,
                        if (isPl) "Wszystko opanowane" else "All clear"
                    )
                } else {
                    val days = next.daysUntil(loaded.today)
                    val badgeText = WidgetStatsCalculator.formatCountdownBadge(days, isPl)
                    val (bgRes, fgRes) = when (WidgetStatsCalculator.urgencyFor(days)) {
                        WidgetUrgency.URGENT -> R.drawable.widget_badge_urgent to R.color.widget_urgent_fg
                        WidgetUrgency.SOON -> R.drawable.widget_badge_soon to R.color.widget_soon_fg
                        WidgetUrgency.NORMAL -> R.drawable.widget_badge_normal to R.color.widget_on_accent_bg
                    }
                    views.setTextViewText(R.id.widget_strip_badge, badgeText)
                    views.setInt(R.id.widget_strip_badge, "setBackgroundResource", bgRes)
                    NextUpWidgetProvider.applyAdaptiveTextColor(context, views, R.id.widget_strip_badge, fgRes)
                    views.setTextViewText(R.id.widget_strip_subject, next.subject)
                }

                manager.updateAppWidget(widgetId, views)
            }
        }
    }
}
