package com.testradar.app.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.testradar.app.data.local.SettingsRepository
import com.testradar.app.data.local.TestRadarDatabase
import com.testradar.app.data.local.TestRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            return
        }

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = TestRepository(TestRadarDatabase.getInstance(context).testDao())
                val settings = SettingsRepository(context).current()
                ReminderScheduler.syncAll(context, repo.getAllTests(), settings)
                com.testradar.app.widget.WidgetUpdater.refreshAll(context)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
