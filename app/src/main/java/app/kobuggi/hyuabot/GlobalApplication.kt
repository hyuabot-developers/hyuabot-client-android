package app.kobuggi.hyuabot

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import app.kobuggi.hyuabot.service.assistant.AssistantShortcutPublisher
import app.kobuggi.hyuabot.service.NotificationService
import app.kobuggi.hyuabot.service.appauth.appCheckProviderFactory
import app.kobuggi.hyuabot.service.cafeteria.MenuPhotoLoader
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import com.google.firebase.appcheck.FirebaseAppCheck
import app.kobuggi.hyuabot.service.preferences.UserPreferencesRepository
import app.kobuggi.hyuabot.util.AnalyticsManager
import app.kobuggi.hyuabot.util.CrashlyticsManager
import dagger.hilt.android.HiltAndroidApp
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class GlobalApplication : Application(), SingletonImageLoader.Factory {
    @Inject @ApplicationContext
    lateinit var context: Context

    @Inject
    lateinit var userPreferencesRepository: UserPreferencesRepository

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        installAppCheck()
        createNotificationChannels()
        AssistantShortcutPublisher.publish(this)
        applicationScope.launch {
            val enabled = userPreferencesRepository.analyticsConsent.first()
            AnalyticsManager.setCollectionEnabled(enabled)
            CrashlyticsManager.setCollectionEnabled(enabled)
        }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader = MenuPhotoLoader.create(context)

    /**
     * Must run before anything asks App Check for a token. Auto-refresh is off: only the app session
     * exchange needs a (limited-use) token, so background refreshes would only spend attestation quota.
     */
    private fun installAppCheck() {
        runCatching {
            FirebaseAppCheck.getInstance().apply {
                installAppCheckProviderFactory(appCheckProviderFactory())
                setTokenAutoRefreshEnabled(false)
            }
        }
    }

    private fun createNotificationChannels() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            getString(R.string.shuttle_alarm_channel_id),
            getString(R.string.shuttle_alarm_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.shuttle_alarm_channel_desc)
        }
        nm.createNotificationChannel(channel)
        // 승차 · 하차 시간 도달 알림은 진행 알림(LOW)과 달리 헤드업으로 보여 준다.
        nm.createNotificationChannel(
            NotificationChannel(
                getString(R.string.shuttle_alarm_alert_channel_id),
                getString(R.string.shuttle_alarm_alert_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply { description = getString(R.string.shuttle_alarm_alert_channel_desc) }
        )
        NotificationService.ensureInquiryChannel(this)
    }
}
