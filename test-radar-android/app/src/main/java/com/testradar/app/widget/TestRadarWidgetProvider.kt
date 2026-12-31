package com.testradar.app.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import com.testradar.app.R
import com.testradar.app.data.model.TestItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate

class TestRadarWidgetProvider : AppWidgetProvider() {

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
        private data class RowIds(
            val row: Int,
            val badge: Int,
            val subject: Int,
            val meta: Int
        )

        private val rowSlots = listOf(
            RowIds(R.id.widget_row_1, R.id.widget_badge_1, R.id.widget_subject_1, R.id.widget_meta_1),
            RowIds(R.id.widget_row_2, R.id.widget_badge_2, R.id.widget_subject_2, R.id.widget_meta_2),
            RowIds(R.id.widget_row_3, R.id.widget_badge_3, R.id.widget_subject_3, R.id.widget_meta_3)
        )

        fun refreshAll(context: Context) {
            WidgetUpdater.refreshAll(context)
        }

        private fun stackedRowBackground(index: Int, visibleCount: Int): Int {
            if (visibleCount <= 1) return R.drawable.widget_row_bg
            return when (index) {
                0 -> R.drawable.widget_row_top
                visibleCount - 1 -> R.drawable.widget_row_bottom
                else -> R.drawable.widget_row_middle
            }
        }

        fun renderWidgets(
            context: Context,
            manager: AppWidgetManager,
            appWidgetIds: IntArray,
            loaded: LoadedWidgetState
        ) {
            val openPi = WidgetDataLoader.openAppPendingIntent(context, requestCode = 0)
            val scanPi = WidgetDataLoader.quickScanPendingIntent(context, requestCode = 1)
            val snapshot = loaded.snapshot
            val upcoming = snapshot.upcomingUnstudied
            val visibleCount = minOf(upcoming.size, rowSlots.size)
            val isPl = loaded.isPolish
            val today = loaded.today

            for (widgetId in appWidgetIds) {
                val views = RemoteViews(context.packageName, R.layout.widget_test_radar)
                views.setOnClickPendingIntent(R.id.widget_root, openPi)
                views.setOnClickPendingIntent(R.id.widget_scan_btn, scanPi)

                views.setTextViewText(
                    R.id.widget_count,
                    WidgetStatsCalculator.formatCompletedPill(snapshot)
                )

                if (visibleCount == 0) {
                    views.setViewVisibility(R.id.widget_empty, View.VISIBLE)
                    views.setTextViewText(
                        R.id.widget_empty,
                        if (isPl) "Brak nadchodzących sprawdzianów — stuknij, aby zeskanować"
                        else "Your radar is clear — tap to scan"
                    )
                    rowSlots.forEach { slot -> views.setViewVisibility(slot.row, View.GONE) }
                } else {
                    views.setViewVisibility(R.id.widget_empty, View.GONE)
                    rowSlots.forEachIndexed { index, slot ->
                        val item = upcoming.getOrNull(index)
                        if (item == null) {
                            views.setViewVisibility(slot.row, View.GONE)
                        } else {
                            views.setViewVisibility(slot.row, View.VISIBLE)
                            views.setInt(
                                slot.row,
                                "setBackgroundResource",
                                stackedRowBackground(index, visibleCount)
                            )
                            bindRow(context, views, slot, item, today, isPl)
                        }
                    }
                }

                manager.updateAppWidget(widgetId, views)
            }
        }

        private fun bindRow(
            context: Context,
            views: RemoteViews,
            slot: RowIds,
            item: TestItem,
            today: LocalDate,
            isPl: Boolean
        ) {
            val days = item.daysUntil(today)
            val badgeText = WidgetStatsCalculator.formatCountdownBadge(days, isPl)
            val (bgRes, fgRes) = when (WidgetStatsCalculator.urgencyFor(days)) {
                WidgetUrgency.URGENT -> R.drawable.widget_badge_urgent to R.color.widget_urgent_fg
                WidgetUrgency.SOON -> R.drawable.widget_badge_soon to R.color.widget_soon_fg
                WidgetUrgency.NORMAL -> R.drawable.widget_badge_normal to R.color.widget_on_accent_bg
            }

            views.setTextViewText(slot.badge, badgeText)
            views.setInt(slot.badge, "setBackgroundResource", bgRes)
            views.setTextColor(slot.badge, ContextCompat.getColor(context, fgRes))
            views.setTextViewText(slot.subject, item.subject)

            val datePart = WidgetDataLoader.formatShortDate(item.localDate(), item.dateIso, isPl)
            val meta = buildString {
                append(item.type.labelPl)
                append(" • ")
                append(datePart)
                if (item.topic.isNotBlank()) {
                    append(" — ")
                    append(item.topic)
                }
            }
            views.setTextViewText(slot.meta, meta)
        }
    }
}
