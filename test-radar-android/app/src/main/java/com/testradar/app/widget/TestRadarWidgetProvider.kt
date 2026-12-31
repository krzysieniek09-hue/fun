package com.testradar.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import com.testradar.app.MainActivity
import com.testradar.app.R
import com.testradar.app.data.local.SettingsRepository
import com.testradar.app.data.local.TestRadarDatabase
import com.testradar.app.data.model.AppLanguage
import com.testradar.app.data.model.TestItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

class TestRadarWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                updateWidgets(context, appWidgetManager, appWidgetIds)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private val dateFmt = DateTimeFormatter.ofPattern("d MMM", Locale.forLanguageTag("pl-PL"))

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
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, TestRadarWidgetProvider::class.java))
            if (ids.isEmpty()) return
            CoroutineScope(Dispatchers.IO).launch {
                runCatching { updateWidgets(context, manager, ids) }
            }
        }

        private suspend fun updateWidgets(
            context: Context,
            manager: AppWidgetManager,
            appWidgetIds: IntArray
        ) {
            val dao = TestRadarDatabase.getInstance(context).testDao()
            val settings = SettingsRepository(context).current()
            val isPl = settings.language == AppLanguage.PL
            val today = LocalDate.now()

            val upcoming = dao.getAll()
                .filter { !it.isStudied && it.daysUntil(today) >= 0L }
                .sortedBy { it.dateIso }

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val clickPi = PendingIntent.getActivity(
                context,
                0,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            for (widgetId in appWidgetIds) {
                val views = RemoteViews(context.packageName, R.layout.widget_test_radar)
                views.setOnClickPendingIntent(R.id.widget_root, clickPi)

                val countLabel = when {
                    upcoming.isEmpty() -> if (isPl) "Czysto" else "Clear"
                    isPl -> "Nadchodzące: ${upcoming.size}"
                    else -> "${upcoming.size} upcoming"
                }
                views.setTextViewText(R.id.widget_count, countLabel)

                if (upcoming.isEmpty()) {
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
            val badgeText = when {
                days == 0L -> if (isPl) "DZIŚ" else "TODAY"
                days == 1L -> if (isPl) "1d" else "1d"
                else -> "${days}d"
            }
            val (bgRes, fgRes) = when {
                days <= 2L -> R.drawable.widget_badge_urgent to R.color.widget_urgent_fg
                days in 3L..5L -> R.drawable.widget_badge_soon to R.color.widget_soon_fg
                else -> R.drawable.widget_badge_normal to R.color.widget_on_accent_bg
            }

            views.setTextViewText(slot.badge, badgeText)
            views.setInt(slot.badge, "setBackgroundResource", bgRes)
            views.setTextColor(slot.badge, ContextCompat.getColor(context, fgRes))
            views.setTextViewText(slot.subject, item.subject)

            val datePart = item.localDate()?.format(dateFmt) ?: item.dateIso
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
