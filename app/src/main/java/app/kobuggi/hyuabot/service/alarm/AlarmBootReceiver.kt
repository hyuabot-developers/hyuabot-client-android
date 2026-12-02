package app.kobuggi.hyuabot.service.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.kobuggi.hyuabot.service.preferences.UserPreferencesRepository
import app.kobuggi.hyuabot.widget.refreshHyuabotWidgets
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

/**
 * AlarmManager alarms are dropped on reboot (and on some devices on app update), so reminders would never fire
 * until the app is opened again. Re-register the reading room extension reminder and the shuttle service notice
 * reminders scheduled by [ShuttleServiceNoticeScheduler] from what was stored, then try a fresh notice sync in case
 * the network is already up.
 */
@AndroidEntryPoint
class AlarmBootReceiver : BroadcastReceiver() {
    @Inject lateinit var scheduler: ShuttleServiceNoticeScheduler

    @Inject lateinit var userPreferencesRepository: UserPreferencesRepository

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val appContext = context.applicationContext
        val pendingResult = goAsync()
        scope.launch {
            try {
                // A failure here must not keep the shuttle notices from being restored.
                try {
                    ReadingRoomExtendAlarm.rescheduleStored(appContext, userPreferencesRepository)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                }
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
