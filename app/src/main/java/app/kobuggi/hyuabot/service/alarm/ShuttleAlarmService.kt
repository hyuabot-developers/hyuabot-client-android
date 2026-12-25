package app.kobuggi.hyuabot.service.alarm

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.location.Location
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.ui.MainActivity
import app.kobuggi.hyuabot.widget.ShuttleWidgetSupport
import com.google.android.gms.location.Priority
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class ShuttleAlarmService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var updateJob: Job? = null

    companion object {
        const val ACTION_START_BOARDING = "app.kobuggi.hyuabot.START_BOARDING_ALARM"
        const val ACTION_START_ALIGHTING = "app.kobuggi.hyuabot.START_ALIGHTING_ALARM"
        const val ACTION_CANCEL = "app.kobuggi.hyuabot.CANCEL_ALARM"

        const val EXTRA_STOP_NAME = "extra_stop_name"
        const val EXTRA_STOP_LAT = "extra_stop_lat"
        const val EXTRA_STOP_LNG = "extra_stop_lng"
        const val EXTRA_MINUTES = "extra_minutes"
        const val EXTRA_DEPARTURE_TIME_MILLIS = "extra_departure_time_millis"
        const val EXTRA_ALARM_KEY = "extra_alarm_key"
        const val EXTRA_CHECKPOINT_NAMES = "extra_checkpoint_names"
        const val EXTRA_CHECKPOINT_TIMES_MILLIS = "extra_checkpoint_times_millis"
        const val EXTRA_DEST_STOP_NAME = "extra_dest_stop_name"
        const val EXTRA_DEST_STOP_LAT = "extra_dest_stop_lat"
        const val EXTRA_DEST_STOP_LNG = "extra_dest_stop_lng"
        const val EXTRA_DEST_ARRIVAL_TIME_MILLIS = "extra_dest_arrival_time_millis"

        const val NOTIFICATION_ID_ONGOING = 2001
        const val NOTIFICATION_ID_ALERT = 2002
        private const val UPDATE_INTERVAL_MS = 5_000L
        private const val ALIGHTING_ALERT_RADIUS_M = 300
        private const val LOCATION_MAX_AGE_MS = 15_000L
        private const val LOCATION_TIMEOUT_MS = 3_000L

        enum class ActiveAlarmType {
            BOARDING,
            ALIGHTING
        }

        @Volatile
        private var activeAlarmType: ActiveAlarmType? = null

        @Volatile
        private var activeAlarmLabel: String? = null

        @Volatile
        private var activeAlarmKey: String? = null

        fun activeAlarmType(): ActiveAlarmType? = activeAlarmType
        fun activeAlarmLabel(): String? = activeAlarmLabel
        fun activeAlarmKey(): String? = activeAlarmKey
        fun isBoardingAlarmActive(alarmKey: String): Boolean = activeAlarmType == ActiveAlarmType.BOARDING && activeAlarmKey == alarmKey
        fun isAlightingAlarmActive(alarmKey: String): Boolean = activeAlarmType == ActiveAlarmType.ALIGHTING && activeAlarmKey == alarmKey

        fun buildAlarmKey(boardingStopId: String, timetableSeq: Int): String {
            return "$boardingStopId|$timetableSeq"
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CANCEL -> {
                val alarmKey = intent.getStringExtra(EXTRA_ALARM_KEY)
                if (alarmKey == null || alarmKey == activeAlarmKey) {
                    stopAlarm()
                } else {
                    stopIfIdle()
                }
                return START_NOT_STICKY
            }
            ACTION_START_BOARDING -> {
                val stopName = intent.getStringExtra(EXTRA_STOP_NAME) ?: return START_NOT_STICKY
                val minutes = intent.getIntExtra(EXTRA_MINUTES, 0)
                val departureTimeMillis = intent.getLongExtra(
                    EXTRA_DEPARTURE_TIME_MILLIS,
                    System.currentTimeMillis() + minutes * 60_000L
                )
                val alarmKey = intent.getStringExtra(EXTRA_ALARM_KEY).orEmpty()
                // 하차 정류장 도착 시각은 선택(없으면 보조 문구에서 생략). 하차 알림과 같은 엑스트라를 쓴다.
                val arrivalTimeMillis = intent.getLongExtra(EXTRA_DEST_ARRIVAL_TIME_MILLIS, 0L)
                startBoardingAlert(alarmKey, stopName, departureTimeMillis, arrivalTimeMillis)
            }
            ACTION_START_ALIGHTING -> {
                val destName = intent.getStringExtra(EXTRA_DEST_STOP_NAME) ?: return START_NOT_STICKY
                val destLat = intent.getDoubleExtra(EXTRA_DEST_STOP_LAT, 0.0)
                val destLng = intent.getDoubleExtra(EXTRA_DEST_STOP_LNG, 0.0)
                val minutes = intent.getIntExtra(EXTRA_MINUTES, 0)
                val arrivalTimeMillis = intent.getLongExtra(
                    EXTRA_DEST_ARRIVAL_TIME_MILLIS,
                    System.currentTimeMillis() + minutes * 60_000L
                )
                val alarmKey = intent.getStringExtra(EXTRA_ALARM_KEY).orEmpty()
                val checkpointNames = intent.getStringArrayExtra(EXTRA_CHECKPOINT_NAMES) ?: emptyArray()
                val checkpointTimes = intent.getLongArrayExtra(EXTRA_CHECKPOINT_TIMES_MILLIS) ?: LongArray(0)
                startAlightingAlert(alarmKey, destName, destLat, destLng, arrivalTimeMillis, checkpointNames, checkpointTimes)
            }
            // 프로세스가 죽은 뒤 인텐트 없이 다시 시작된 경우: 이어 갈 알림이 없으면 남아 있지 않는다.
            else -> stopIfIdle()
        }
        return START_STICKY
    }

    private class LiveSession(
        val kind: ShuttleLiveKind,
        /** 승차 알림은 승차 정류장, 하차 알림은 하차 정류장. */
        val stopName: String,
        /** 출발(승차) 또는 도착(하차) 시각. */
        val targetMillis: Long,
        /** 승차 알림에서 보조 문구에 쓰는 하차 정류장 도착 시각. 없으면 0. */
        val arrivalMillis: Long,
        val checkpointNames: List<String>,
        val checkpointTimes: LongArray,
        val cancelPi: PendingIntent,
        val openPi: PendingIntent,
    )

    private fun startBoardingAlert(
        alarmKey: String,
        stopName: String,
        departureTimeMillis: Long,
        arrivalTimeMillis: Long
    ) {
        activeAlarmType = ActiveAlarmType.BOARDING
        activeAlarmLabel = stopName
        activeAlarmKey = alarmKey
        val session = LiveSession(
            ShuttleLiveKind.BOARDING, stopName, departureTimeMillis, arrivalTimeMillis,
            emptyList(), LongArray(0), buildCancelPendingIntent(), buildOpenPendingIntent()
        )
        startForeground(NOTIFICATION_ID_ONGOING, buildNotification(session, buildModel(session, null)))

        updateJob?.cancel()
        updateJob = serviceScope.launch {
            var lastModel: ShuttleLiveModel? = null
            var endAlertFired = false
            while (isActive && !shuttleLiveExpired(session.kind, session.targetMillis, System.currentTimeMillis())) {
                val now = System.currentTimeMillis()
                if (!endAlertFired && now >= session.targetMillis) {
                    endAlertFired = true
                    fireEndAlert(getString(R.string.shuttle_live_status_wait), getString(R.string.shuttle_live_end_boarding))
                }
                val model = buildModel(session, null)
                if (model != lastModel) {
                    lastModel = model
                    notifyOngoing(buildNotification(session, model))
                }
                delay(UPDATE_INTERVAL_MS)
            }
            stopAlarm()
        }
    }

    @SuppressLint("MissingPermission")
    private fun startAlightingAlert(
        alarmKey: String,
        destStopName: String,
        destLat: Double,
        destLng: Double,
        arrivalTimeMillis: Long,
        checkpointNames: Array<String>,
        checkpointTimes: LongArray
    ) {
        activeAlarmType = ActiveAlarmType.ALIGHTING
        activeAlarmLabel = destStopName
        activeAlarmKey = alarmKey
        val session = LiveSession(
            ShuttleLiveKind.ALIGHTING, destStopName, arrivalTimeMillis, arrivalTimeMillis,
            checkpointNames.toList(), checkpointTimes, buildCancelPendingIntent(), buildOpenPendingIntent()
        )
        startForeground(NOTIFICATION_ID_ONGOING, buildNotification(session, buildModel(session, null)))

        updateJob?.cancel()
        updateJob = serviceScope.launch {
            var lastModel: ShuttleLiveModel? = null
            while (isActive && !shuttleLiveExpired(session.kind, session.targetMillis, System.currentTimeMillis())) {
                if (System.currentTimeMillis() >= session.targetMillis) {
                    fireAlightingAlert(destStopName, null)
                    stopAlarm()
                    return@launch
                }
                val location = getAlarmLocation()
                var distance: Int? = null
                if (location != null) {
                    val result = FloatArray(1)
                    Location.distanceBetween(location.latitude, location.longitude, destLat, destLng, result)
                    distance = result[0].toInt()
                    if (distance <= ALIGHTING_ALERT_RADIUS_M) {
                        fireAlightingAlert(destStopName, distance)
                        stopAlarm()
                        return@launch
                    }
                }
                val model = buildModel(session, distance)
                if (model != lastModel) {
                    lastModel = model
                    notifyOngoing(buildNotification(session, model))
                }
                delay(UPDATE_INTERVAL_MS)
            }
            stopAlarm()
        }
    }

    private fun buildModel(session: LiveSession, distanceM: Int?): ShuttleLiveModel = buildShuttleLiveModel(
        session.kind, session.targetMillis, session.checkpointNames, session.checkpointTimes,
        System.currentTimeMillis(), distanceM
    )

    private fun buildCancelPendingIntent(): PendingIntent {
        val cancelIntent = Intent(this, ShuttleAlarmService::class.java).apply {
            action = ACTION_CANCEL
        }
        return PendingIntent.getService(this, 0, cancelIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    /** 카드 · '모든 정류장' 버튼: 셔틀 화면을 연다. */
    private fun buildOpenPendingIntent(): PendingIntent {
        val openIntent = Intent(Intent.ACTION_VIEW, "hyuabot://shuttle".toUri(), this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(this, 1, openIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private suspend fun getAlarmLocation(): Location? {
        return ShuttleWidgetSupport.getLocation(
            context = applicationContext,
            priority = Priority.PRIORITY_HIGH_ACCURACY,
            maxAgeMillis = LOCATION_MAX_AGE_MS,
            currentTimeoutMillis = LOCATION_TIMEOUT_MS
        )
    }

    private fun notifyOngoing(notification: Notification) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID_ONGOING, notification)
    }

    private fun fireEndAlert(title: String, content: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notification = NotificationCompat.Builder(this, getString(R.string.shuttle_alarm_alert_channel_id))
            .setContentTitle(title)
            .setContentText(content)
            .setSmallIcon(R.drawable.ic_notification_shuttle)
            .setColor(ContextCompat.getColor(this, R.color.hanyang_blue))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(buildOpenPendingIntent())
            .setAutoCancel(true)
            .build()
        nm.notify(NOTIFICATION_ID_ALERT, notification)
    }

    private fun fireAlightingAlert(destStopName: String, distanceM: Int?) {
        val content = if (distanceM != null) {
            getString(R.string.shuttle_alarm_alighting_alert_content, destStopName, formatAlarmDistance(distanceM))
        } else {
            getString(R.string.shuttle_live_end_alighting)
        }
        fireEndAlert(getString(R.string.shuttle_alarm_alighting_alert_title), content)
    }

    private fun buildNotification(session: LiveSession, model: ShuttleLiveModel): Notification {
        val arrival = session.arrivalMillis.takeIf { it > 0 }?.let { formatAlarmTime(it) }
        val status: String
        val title: String
        val text: String
        when (model.phase) {
            ShuttleLivePhase.WAIT -> {
                status = getString(R.string.shuttle_live_status_wait)
                title = getString(R.string.shuttle_live_wait_title, session.stopName, formatAlarmTime(session.targetMillis))
                text = if (arrival != null) {
                    getString(R.string.shuttle_live_wait_text, session.stopName, arrival)
                } else {
                    getString(R.string.shuttle_live_wait_text_no_arrival, session.stopName)
                }
            }
            ShuttleLivePhase.RIDE -> {
                status = getString(R.string.shuttle_live_status_ride, session.stopName)
                title = getString(R.string.shuttle_live_ride_title, session.stopName)
                val arrivalText = formatAlarmTime(session.targetMillis)
                text = model.passedStopName?.let { getString(R.string.shuttle_live_ride_text, it, arrivalText) }
                    ?: getString(R.string.shuttle_alarm_alighting_live_arrival, arrivalText)
            }
            ShuttleLivePhase.ALIGHT -> {
                status = getString(R.string.shuttle_live_status_alight)
                title = getString(R.string.shuttle_live_alight_title, model.nextStopName ?: session.stopName)
                text = getString(R.string.shuttle_live_alight_text, formatAlarmTime(session.targetMillis))
            }
        }
        val shortText = if (model.minutes <= 0) {
            getString(R.string.shuttle_live_chip_now)
        } else {
            getString(R.string.shuttle_live_chip_minutes, model.minutes)
        }
        val colorRes = if (model.phase == ShuttleLivePhase.ALIGHT) R.color.live_activity_alight else R.color.live_activity_accent
        val color = ContextCompat.getColor(this, colorRes)
        val expireInMs = expireAtMillis(session) - System.currentTimeMillis()
        val cancelLabel = getString(R.string.shuttle_live_action_off)
        val stopsLabel = getString(R.string.shuttle_live_action_stops)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            buildLiveUpdateNotification(session, model, title, text, status, shortText, color, expireInMs, cancelLabel, stopsLabel)
        } else {
            NotificationCompat.Builder(this, getString(R.string.shuttle_alarm_channel_id))
                .setContentTitle(title)
                .setContentText(text)
                .setSubText(status)
                .setSmallIcon(R.drawable.ic_notification_shuttle)
                .setColor(color)
                .setCategory(NotificationCompat.CATEGORY_PROGRESS)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setWhen(session.targetMillis)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
                .setTimeoutAfter(expireInMs.coerceAtLeast(1))
                .setContentIntent(session.openPi)
                .setProgress(100, model.progress, false)
                .addAction(android.R.drawable.ic_delete, cancelLabel, session.cancelPi)
                .addAction(R.drawable.ic_notification_shuttle, stopsLabel, session.openPi)
                .build()
        }
    }

    private fun expireAtMillis(session: LiveSession): Long = session.targetMillis + when (session.kind) {
        ShuttleLiveKind.BOARDING -> SHUTTLE_LIVE_BOARDING_GRACE_MS
        ShuttleLiveKind.ALIGHTING -> SHUTTLE_LIVE_ALIGHTING_GRACE_MS
    }

    /**
     * Android 16(36.0)부터 ProgressStyle, 36.1부터 `setRequestPromotedOngoing` · `setShortCriticalText`.
     * 36.0에서는 승격 요청을 엑스트라로 보내고 칩 글자는 생략한다.
     */
    @RequiresApi(Build.VERSION_CODES.BAKLAVA)
    @SuppressLint("NewApi")
    private fun buildLiveUpdateNotification(
        session: LiveSession,
        model: ShuttleLiveModel,
        title: String,
        text: String,
        status: String,
        shortText: String,
        color: Int,
        expireInMs: Long,
        cancelLabel: String,
        stopsLabel: String,
    ): Notification {
        val style = Notification.ProgressStyle()
        model.segments.forEach { length ->
            style.addProgressSegment(Notification.ProgressStyle.Segment(length).setColor(color))
        }
        model.points.forEach { position ->
            style.addProgressPoint(Notification.ProgressStyle.Point(position).setColor(color))
        }
        style.setProgress(model.progress.coerceIn(0, 100)).setStyledByProgress(true)
        if (model.progress > 0) {
            style.setProgressTrackerIcon(Icon.createWithResource(this, R.drawable.ic_live_update_shuttle).setTint(color))
        }
        val builder = Notification.Builder(this, getString(R.string.shuttle_alarm_channel_id))
            .setContentTitle(title)
            .setContentText(text)
            .setSubText(status)
            .setSmallIcon(R.drawable.ic_notification_shuttle)
            .setColor(color)
            .setCategory(Notification.CATEGORY_PROGRESS)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setWhen(session.targetMillis)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setTimeoutAfter(expireInMs.coerceAtLeast(1))
            .setContentIntent(session.openPi)
            .setStyle(style)
            .addAction(Notification.Action.Builder(Icon.createWithResource(this, android.R.drawable.ic_delete), cancelLabel, session.cancelPi).build())
            .addAction(Notification.Action.Builder(Icon.createWithResource(this, R.drawable.ic_notification_shuttle), stopsLabel, session.openPi).build())
        if (Build.VERSION.SDK_INT_FULL >= Build.VERSION_CODES_FULL.BAKLAVA_1) {
            builder.setRequestPromotedOngoing(true).setShortCriticalText(shortText)
        } else {
            builder.addExtras(Bundle().apply { putBoolean(Notification.EXTRA_REQUEST_PROMOTED_ONGOING, true) })
        }
        return builder.build()
    }

    private fun formatAlarmDistance(distanceM: Int): String {
        return if (distanceM >= 1_000) {
            if (distanceM % 1_000 == 0) {
                "${distanceM / 1_000}km"
            } else {
                String.format(Locale.US, "%.1fkm", distanceM / 1_000.0)
            }
        } else {
            "${distanceM}m"
        }
    }

    private fun formatAlarmTime(timeMillis: Long): String = Instant.ofEpochMilli(timeMillis)
        .atZone(ZoneId.of("Asia/Seoul"))
        .format(DateTimeFormatter.ofPattern("HH:mm", Locale.US))

    private fun stopAlarm() {
        updateJob?.cancel()
        updateJob = null
        activeAlarmType = null
        activeAlarmLabel = null
        activeAlarmKey = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    /** 켜진 알림이 없는데 끄기 요청 등으로 시작됐으면 바로 멈춘다(포그라운드가 아닌 채로 남지 않게). */
    private fun stopIfIdle() {
        if (activeAlarmType == null) stopSelf()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        activeAlarmType = null
        activeAlarmLabel = null
        activeAlarmKey = null
        updateJob?.cancel()
        serviceScope.cancel()
    }
}
