package com.testradar.app.widget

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
 * mutations (such as one-tap Mark Studied) so third-party apps cannot forge broadcasts
 * against exported AppWidgetProviders.
 */
class WidgetActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_MARK_NEXT_STUDIED) return
        val testId = intent.getLongExtra(EXTRA_TEST_ID, -1L)
        if (testId <= 0L) return

        val appContext = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                withTimeout(8_000L) {
                    val db = TestRadarDatabase.getInstance(appContext)
                    val repo = TestRepository(db.testDao(), db)
                    repo.setStudied(testId, true)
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

    companion object {
        private const val TAG = "WidgetActionReceiver"
        const val ACTION_MARK_NEXT_STUDIED = "com.testradar.app.widget.ACTION_MARK_NEXT_STUDIED"
        const val EXTRA_TEST_ID = "extra_widget_test_id"
    }
}
