package app.kobuggi.hyuabot.service.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.kobuggi.hyuabot.widget.refreshHyuabotWidgets
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

/**
 * AlarmManager alarms are dropped on reboot (and on some devices on app update), so the shuttle service notice
 * reminders scheduled by [ShuttleServiceNoticeScheduler] would never fire until the app is opened again.
 * Re-register them from the last sync, then try a fresh sync in case the network is already up.
 */
@AndroidEntryPoint
class ShuttleServiceNoticeBootReceiver : BroadcastReceiver() {
    @Inject lateinit var scheduler: ShuttleServiceNoticeScheduler

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val appContext = context.applicationContext
        val pendingResult = goAsync()
        scope.launch {
            try {
                scheduler.rescheduleStored()
                // A failed sync leaves the stored alarms untouched.
                withTimeoutOrNull(SYNC_TIMEOUT_MILLIS) { scheduler.sync() }
                // Widgets re-arm their own refresh alarms when they update.
                refreshHyuabotWidgets(appContext)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private companion object {
        /** Stay well inside the ~10 s a goAsync() receiver may run. */
        const val SYNC_TIMEOUT_MILLIS = 8_000L
    }
}
