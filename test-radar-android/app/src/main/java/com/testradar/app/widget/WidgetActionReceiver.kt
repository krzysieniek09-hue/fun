package com.testradar.app.widget

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.testradar.app.data.local.SettingsRepository
import com.testradar.app.data.local.TestRadarDatabase
import com.testradar.app.data.local.TestRepository
import com.testradar.app.notifications.ReminderScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/**
 * Unexported BroadcastReceiver (`android:exported="false"`) handling interactive widget
 * actions (one-tap Mark Studied and Next Up prev/next cycling) so third-party apps cannot
 * forge broadcasts against exported AppWidgetProviders.
 */
class WidgetActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val appContext = context.applicationContext

        when (action) {
            ACTION_MARK_NEXT_STUDIED -> {
                val testId = intent.getLongExtra(EXTRA_TEST_ID, -1L)
                if (testId <= 0L) return
                val widgetId = intent.getIntExtra(EXTRA_WIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)

                val pendingResult = goAsync()
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    try {
                        withTimeout(8_000L) {
                            val db = TestRadarDatabase.getInstance(appContext)
                            val repo = TestRepository(db.testDao(), db)
                            repo.setStudied(testId, true)
                            if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                                setNextUpIndex(appContext, widgetId, 0)
                            }
                            val settings = SettingsRepository(appContext).current()
                            ReminderScheduler.syncAll(appContext, repo.getAllTests(), settings)
                            WidgetUpdater.refreshAll(appContext)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (t: Throwable) {
                        Log.e(TAG, "Failed to mark test $testId studied from widget", t)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }

            ACTION_NEXT_UP_PREV, ACTION_NEXT_UP_NEXT -> {
                val widgetId = intent.getIntExtra(EXTRA_WIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
                if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return
                val delta = if (action == ACTION_NEXT_UP_NEXT) 1 else -1

                val pendingResult = goAsync()
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    try {
                        withTimeout(8_000L) {
                            val loaded = WidgetDataLoader.load(appContext)
                            val count = loaded.snapshot.upcomingUnstudied.size
                            val current = getNextUpIndex(appContext, widgetId)
                            val nextIndex = wrapIndex(current, delta, count)
                            setNextUpIndex(appContext, widgetId, nextIndex)
                            val manager = AppWidgetManager.getInstance(appContext)
                            NextUpWidgetProvider.renderWidgets(appContext, manager, intArrayOf(widgetId), loaded)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (t: Throwable) {
                        Log.e(TAG, "Failed to cycle Next Up widget $widgetId", t)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
    }

    companion object {
        private const val TAG = "WidgetActionReceiver"
        private const val PREFS_NAME = "testradar_widget_prefs"
        private const val KEY_PREFIX_NEXT_UP_INDEX = "next_up_idx_"

        const val ACTION_MARK_NEXT_STUDIED = "com.testradar.app.widget.ACTION_MARK_NEXT_STUDIED"
        const val ACTION_NEXT_UP_PREV = "com.testradar.app.widget.ACTION_NEXT_UP_PREV"
        const val ACTION_NEXT_UP_NEXT = "com.testradar.app.widget.ACTION_NEXT_UP_NEXT"
        const val EXTRA_TEST_ID = "extra_widget_test_id"
        const val EXTRA_WIDGET_ID = "extra_widget_id"

        fun wrapIndex(current: Int, delta: Int, count: Int): Int {
            if (count <= 0) return 0
            return ((current + delta) % count + count) % count
        }

        fun getNextUpIndex(context: Context, widgetId: Int): Int {
            return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getInt("$KEY_PREFIX_NEXT_UP_INDEX$widgetId", 0)
        }

        fun setNextUpIndex(context: Context, widgetId: Int, index: Int) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putInt("$KEY_PREFIX_NEXT_UP_INDEX$widgetId", index.coerceAtLeast(0))
                .apply()
        }

        fun clearNextUpIndex(context: Context, widgetId: Int) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .remove("$KEY_PREFIX_NEXT_UP_INDEX$widgetId")
                .apply()
        }
    }
}
