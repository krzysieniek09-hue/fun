package com.testradar.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.testradar.app.MainActivity
import com.testradar.app.data.local.SettingsRepository
import com.testradar.app.data.local.TestRadarDatabase
import com.testradar.app.data.model.AppLanguage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

data class LoadedWidgetState(
    val snapshot: WidgetSnapshot,
    val isPolish: Boolean,
    val today: LocalDate
)

object WidgetDataLoader {

    private val dateFmtPl = DateTimeFormatter.ofPattern("d MMM", Locale.forLanguageTag("pl-PL"))
    private val dateFmtEn = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)

    suspend fun load(context: Context): LoadedWidgetState {
        val dao = TestRadarDatabase.getInstance(context).testDao()
        val settings = SettingsRepository(context).current()
        val today = LocalDate.now()
        val snapshot = WidgetStatsCalculator.compute(dao.getAll(), today)
        return LoadedWidgetState(
            snapshot = snapshot,
            isPolish = settings.language == AppLanguage.PL,
            today = today
        )
    }

    fun formatShortDate(date: LocalDate?, fallbackIso: String, isPolish: Boolean): String {
        if (date == null) return fallbackIso
        return date.format(if (isPolish) dateFmtPl else dateFmtEn)
    }

    fun openAppPendingIntent(context: Context, requestCode: Int): PendingIntent {
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun quickScanPendingIntent(context: Context, requestCode: Int): PendingIntent {
        val scanIntent = Intent(context, MainActivity::class.java).apply {
            action = MainActivity.ACTION_QUICK_SCAN
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            scanIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

object WidgetUpdater {
    fun refreshAll(context: Context) {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext)
        val listIds = manager.getAppWidgetIds(ComponentName(appContext, TestRadarWidgetProvider::class.java))
        val nextUpIds = manager.getAppWidgetIds(ComponentName(appContext, NextUpWidgetProvider::class.java))
        val progressIds = manager.getAppWidgetIds(ComponentName(appContext, StudyProgressWidgetProvider::class.java))
        val compactStripIds = manager.getAppWidgetIds(ComponentName(appContext, CompactStripWidgetProvider::class.java))

        if (listIds.isEmpty() && nextUpIds.isEmpty() && progressIds.isEmpty() && compactStripIds.isEmpty()) return

        CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                val loaded = WidgetDataLoader.load(appContext)
                if (listIds.isNotEmpty()) {
                    TestRadarWidgetProvider.renderWidgets(appContext, manager, listIds, loaded)
                }
                if (nextUpIds.isNotEmpty()) {
                    NextUpWidgetProvider.renderWidgets(appContext, manager, nextUpIds, loaded)
                }
                if (progressIds.isNotEmpty()) {
                    StudyProgressWidgetProvider.renderWidgets(appContext, manager, progressIds, loaded)
                }
                if (compactStripIds.isNotEmpty()) {
                    CompactStripWidgetProvider.renderWidgets(appContext, manager, compactStripIds, loaded)
                }
            }
        }
    }
}
