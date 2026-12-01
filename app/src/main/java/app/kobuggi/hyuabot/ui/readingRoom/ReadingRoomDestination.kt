package app.kobuggi.hyuabot.ui.readingRoom

import android.Manifest.permission.POST_NOTIFICATIONS
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import app.kobuggi.hyuabot.BuildConfig
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.ui.common.coachmark.AnchorHost
import app.kobuggi.hyuabot.ui.common.coachmark.CoachmarkStep
import app.kobuggi.hyuabot.ui.common.coachmark.Coachmarks
import app.kobuggi.hyuabot.ui.common.coachmark.rememberAnchorViews
import app.kobuggi.hyuabot.ui.common.coachmark.showCoachmarkOnceFrom
import app.kobuggi.hyuabot.util.AnalyticsContentType
import app.kobuggi.hyuabot.util.AnalyticsItem
import app.kobuggi.hyuabot.util.AnalyticsManager
import app.kobuggi.hyuabot.widget.CafeteriaWidgetEntryPoint
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

private const val PREFS = "reading_room"
private const val KEY_ASKED = "notification_asked"
private const val COACHMARK_DELAY_MS = 400L

private enum class NotificationAccess { Granted, Ask, Denied }

/** 열람실: 좌석 현황(15초마다 자동 갱신), 빈자리 알림(FCM 토픽), 이용 종료 알림(알람). 알림 권한은 필요한 순간에 안내한다. */
@Composable
fun ReadingRoomDestination(
    onBack: () -> Unit,
    fixture: String = "",
    viewModel: ReadingRoomViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val anchors = rememberAnchorViews(ReadingRoomAnchor.entries)
    val repository = remember(context) {
        EntryPointAccessors.fromApplication(context.applicationContext, CafeteriaWidgetEntryPoint::class.java).userPreferencesRepository()
    }

    // 정확한 알람 설정 화면에 다녀오는 중이면 true. 돌아오면(ON_RESUME) 보류한 예약을 이어서 한다.
    val awaitingExactAlarm = remember { BooleanArray(1) }

    fun canScheduleExactAlarms(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val manager = ContextCompat.getSystemService(context, AlarmManager::class.java) ?: return false
        return manager.canScheduleExactAlarms()
    }

    fun notificationAccess(): NotificationAccess {
        if (NotificationManagerCompat.from(context).areNotificationsEnabled()) return NotificationAccess.Granted
        // 13 미만은 시스템 팝업이 없으므로 꺼져 있으면 설정 안내뿐이다.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return NotificationAccess.Denied
        val asked = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ASKED, false)
        val canAsk = activity != null && ActivityCompat.shouldShowRequestPermissionRationale(activity, POST_NOTIFICATIONS)
        // 영구 거부: 이미 물어봤고 더는 시스템 팝업을 띄울 수 없다.
        return if (asked && !canAsk) NotificationAccess.Denied else NotificationAccess.Ask
    }

    /** 알림 권한이 꺼져 있는지 다시 확인한다. 설정 앱에 다녀오면 바로 반영된다 (픽스처는 고정값). */
    fun refreshNotificationState() {
        if (viewModel.isFixture) return
        viewModel.setNotificationsDenied(notificationAccess() == NotificationAccess.Denied)
    }

    fun openSheet(sheet: ReadingRoomSheet, job: ReadingRoomJob? = null) {
        AnalyticsManager.logSelect(AnalyticsItem.READING_ROOM_PERMISSION_SHEET, name = sheet.name.lowercase())
        viewModel.openSheet(sheet, job)
    }

    /** 권한이 갖춰진 뒤 이어서 하는 동작. 이용 종료 알림은 정확한 알람 권한도 필요하다. */
    fun proceed(job: ReadingRoomJob) {
        when (job) {
            is ReadingRoomJob.Bell -> viewModel.toggleSubscription(job.seq)
            is ReadingRoomJob.Alarm ->
                if (canScheduleExactAlarms()) viewModel.scheduleAlarm(job.hours) else openSheet(ReadingRoomSheet.Exact, job)
        }
    }

    /** 누른 순간에 권한을 확인한다: 있으면 바로, 처음이면 안내 시트 → 시스템 팝업, 영구 거부면 설정 안내 시트. */
    fun request(job: ReadingRoomJob) {
        viewModel.setJob(job)
        when (notificationAccess()) {
            NotificationAccess.Granted -> proceed(job)
            NotificationAccess.Ask -> openSheet(ReadingRoomSheet.Perm)
            NotificationAccess.Denied -> openSheet(ReadingRoomSheet.Denied)
        }
    }

    /** 설정 화면이 없는 기기에서도 죽지 않게, 열지 못하면 앱 정보 화면으로 돌린다. 열었으면 true. */
    fun openSettings(intent: Intent): Boolean =
        runCatching { context.startActivity(intent) }.isSuccess ||
            runCatching {
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri()))
            }.isSuccess

    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        refreshNotificationState()
        val job = viewModel.state.value.job
        if (granted && job != null) {
            proceed(job)
        } else {
            viewModel.setJob(null)
            if (!granted) viewModel.showMessage(ReadingRoomMessage.PermissionDenied)
        }
    }

    fun onSheetPrimary() {
        val sheet = viewModel.state.value.sheet ?: return
        when (sheet) {
            ReadingRoomSheet.Perm -> {
                AnalyticsManager.logSelect(AnalyticsItem.READING_ROOM_PERMISSION_SHEET, name = "perm_allow")
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ASKED, true).apply()
                // 시트만 닫고 이어서 할 동작은 남겨 둔다. 허용하면 방금 누른 동작을 이어서 한다.
                viewModel.hideSheet()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notificationPermission.launch(POST_NOTIFICATIONS)
                } else {
                    viewModel.state.value.job?.let(::proceed)
                }
            }
            ReadingRoomSheet.Denied -> {
                viewModel.dismissSheet()
                openSettings(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
            }
            ReadingRoomSheet.Exact -> {
                viewModel.hideSheet()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    awaitingExactAlarm[0] = openSettings(
                        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, "package:${context.packageName}".toUri()),
                    )
                }
                if (!awaitingExactAlarm[0]) viewModel.setJob(null)
            }
        }
    }

    fun onBell(seq: Int) {
        AnalyticsManager.logSelect(AnalyticsItem.READING_ROOM_ALARM_TOGGLE, type = AnalyticsContentType.TOGGLE, name = seq.toString())
        // 이미 켠 알림을 끄는 데는 권한이 필요 없다.
        if (seq in viewModel.state.value.subscribed) viewModel.toggleSubscription(seq) else request(ReadingRoomJob.Bell(seq))
    }

    LaunchedEffect(viewModel) {
        viewModel.start(fixture.takeIf { BuildConfig.DEBUG }, BuildConfig.DEBUG)
    }

    // 화면이 보이는 동안 15초마다 조용히 다시 불러온다. 다시 앞으로 오면(STARTED 진입) 즉시 한 번 부르고 다시 시작한다.
    LaunchedEffect(lifecycleOwner, viewModel) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.refresh(manual = false)
            while (true) {
                delay(ReadingRoomLogic.AUTO_REFRESH_MS)
                viewModel.refresh(manual = false)
            }
        }
    }

    // 목록이 처음 보인 뒤 한 번만: 좌석 목록 → 첫 행 벨 → 이용 종료 알림 카드.
    LaunchedEffect(viewModel) {
        if (viewModel.isFixture) return@LaunchedEffect
        viewModel.state.first { it.rooms.isNotEmpty() && it.sheet == null }
        delay(COACHMARK_DELAY_MS)
        val host = activity ?: return@LaunchedEffect
        showCoachmarkOnceFrom(host, lifecycleOwner, scope, repository, Coachmarks.READING_ROOM) {
            listOfNotNull(
                anchors.view(ReadingRoomAnchor.List)?.let { v ->
                    CoachmarkStep({ v }, R.string.coachmark_reading_room_status_title, R.string.coachmark_reading_room_status_desc)
                },
                anchors.view(ReadingRoomAnchor.Bell)?.let { v ->
                    CoachmarkStep({ v }, R.string.coachmark_reading_room_bell_title, R.string.coachmark_reading_room_bell_desc)
                },
                anchors.view(ReadingRoomAnchor.Alarm)?.let { v ->
                    CoachmarkStep({ v }, R.string.coachmark_reading_room_alarm_title, R.string.coachmark_reading_room_alarm_desc)
                },
            )
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        refreshNotificationState()
        if (!awaitingExactAlarm[0]) return@LifecycleEventEffect
        awaitingExactAlarm[0] = false
        val job = viewModel.state.value.job as? ReadingRoomJob.Alarm
        if (job != null && canScheduleExactAlarms()) viewModel.scheduleAlarm(job.hours) else viewModel.setJob(null)
    }

    val onAnchor = remember(anchors) { { anchor: ReadingRoomAnchor, bounds: Rect -> anchors.place(anchor, bounds) } }
    val actions = remember(viewModel, onBack, onAnchor) {
        ReadingRoomActions(
            onBack = onBack,
            onRefresh = {
                AnalyticsManager.logSelect(AnalyticsItem.READING_ROOM_REFRESH)
                viewModel.refresh(manual = true)
            },
            onOpenSettings = {
                openSettings(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
            },
            onRetry = { viewModel.refresh(manual = true) },
            onBell = ::onBell,
            onAlarm = { hours ->
                AnalyticsManager.logSelect(AnalyticsItem.READING_ROOM_ALARM_TOGGLE, type = AnalyticsContentType.TOGGLE, name = "${hours}hour")
                request(ReadingRoomJob.Alarm(hours))
            },
            onCancelAlarm = {
                AnalyticsManager.logSelect(AnalyticsItem.READING_ROOM_ALARM_TOGGLE, type = AnalyticsContentType.TOGGLE, name = "cancel")
                viewModel.cancelAlarm()
            },
            onSheetPrimary = ::onSheetPrimary,
            onSheetSecondary = { viewModel.dismissSheet() },
            onSheetDismiss = { viewModel.dismissSheet() },
            onMessageShown = viewModel::consumeMessage,
            onAnchor = onAnchor,
        )
    }
    // 디버그 픽스처가 열어 둔 시트도 분석 이벤트를 남기지 않도록 사용자가 연 시트만 기록한다 (request에서 기록).
    Box(Modifier.fillMaxSize()) {
        AnchorHost(anchors)
        ReadingRoomScreen(state, actions)
    }
}
