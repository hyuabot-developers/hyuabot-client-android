package app.kobuggi.hyuabot.ui.shuttle

import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.Manifest.permission.POST_NOTIFICATIONS
import android.app.AlertDialog
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.ui.common.compose.bodyMediumLarge
import app.kobuggi.hyuabot.service.alarm.ShuttleAlarmService
import app.kobuggi.hyuabot.service.time.CampusTime
import app.kobuggi.hyuabot.ui.MainActivity
import app.kobuggi.hyuabot.ui.bus.BusSheet
import app.kobuggi.hyuabot.ui.bus.BusSheetCard
import app.kobuggi.hyuabot.ui.bus.clock
import app.kobuggi.hyuabot.ui.common.applyGodoTypography
import app.kobuggi.hyuabot.ui.common.applyPermissionDialogButtonColors
import app.kobuggi.hyuabot.ui.common.compose.HyuabotIcons
import app.kobuggi.hyuabot.ui.common.compose.LocalHyuabotColors
import app.kobuggi.hyuabot.ui.shuttle.realtime.buildShuttleAlarmCheckpointStopIds
import app.kobuggi.hyuabot.ui.shuttle.realtime.buildShuttleAlarmCheckpointTimes
import app.kobuggi.hyuabot.ui.shuttle.realtime.buildShuttleAlarmDestinationStopIds
import app.kobuggi.hyuabot.ui.shuttle.realtime.buildShuttleAlarmDestinationTimes
import java.time.Instant
import kotlin.math.ceil
import kotlinx.coroutines.delay

// 차량별 시간표 · 셔틀 알림 시트(DevShuttle4).

// ───────────────────────── 차량별 시간표 ─────────────────────────

/**
 * 차량별 시간표 시트(보드 ShuttleVia): 한 편의 경유 정류장 전체와 탑승~하차 구간.
 * 실시간 화면과 시간표 화면 어디서 열어도 같은 모양이고, 알림 버튼은 `spec.alarm`이 있을 때만 보인다.
 *
 * @param onAlarm `spec.alarm`이 있을 때만 보이는 [이 셔틀 알림 받기]. 호스트가 알림 시트로 바꿔 연다.
 */
@Composable
internal fun ShuttleViaSheet(
    spec: ShuttleViaSpec,
    onAlarm: (ShuttleAlarmSpec) -> Unit,
    onDismiss: () -> Unit,
) {
    val boarding = spec.stops.indexOfFirst { it.stop == spec.boardingStopId }.coerceAtLeast(0)
    val destinationAt = spec.destinationStopId?.let { id -> spec.stops.indexOfLast { it.stop == id } } ?: -1
    val alighting = if (destinationAt > boarding) destinationAt else spec.stops.lastIndex
    val names = spec.stops.map { shuttleStopName(it.stop) }
    BusSheet(title = stringResource(R.string.shuttle_c_via_title), onDismiss = onDismiss) {
        BusSheetCard {
            Column(Modifier.padding(vertical = 6.dp)) {
                spec.stops.forEachIndexed { index, via ->
                    ViaRow(spec, names[index], via, index, boarding, alighting)
                }
            }
        }
        spec.alarm?.let { alarm ->
            ShuttleTonalButton(
                stringResource(R.string.shuttle_c_via_alarm),
                { onAlarm(alarm) },
                Modifier.fillMaxWidth().padding(top = 16.dp),
                icon = HyuabotIcons.Notifications,
            )
        }
    }
}

@Composable
private fun ViaRow(spec: ShuttleViaSpec, name: String, via: ShuttleVia, index: Int, boarding: Int, alighting: Int) {
    val scheme = MaterialTheme.colorScheme
    val route = spec.chip.kind.color()
    val routeInk = spec.chip.kind.inkColor()
    val rail = scheme.outlineVariant
    val outside = LocalHyuabotColors.current.iconTertiary
    val card = LocalHyuabotColors.current.sheetCard
    val last = spec.stops.lastIndex
    val isBoarding = index == boarding
    val isAlighting = index == alighting && alighting > boarding
    val isEnd = isBoarding || isAlighting
    val passed = index < boarding
    val inSegment = { i: Int -> i in boarding..alighting }
    val offset = if (index > boarding) {
        (ShuttleDisplayLogic.serviceSeconds(via.time) - ShuttleDisplayLogic.serviceSeconds(spec.stops[boarding].time)) / 60
    } else {
        null
    }
    val description = buildString {
        append(stringResource(R.string.shuttle_c_via_item_a11y, via.time.clock(), name))
        if (isBoarding) append(stringResource(R.string.shuttle_c_via_a11y_board))
        if (isAlighting) append(stringResource(R.string.shuttle_c_via_a11y_alight))
        if (passed) append(stringResource(R.string.shuttle_c_via_a11y_passed))
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .drawBehind {
                val x = 24.dp.toPx()
                val mid = size.height / 2
                val width = 2.dp.toPx()
                if (index > 0) drawLine(if (inSegment(index - 1) && inSegment(index)) routeInk else rail, Offset(x, 0f), Offset(x, mid), width)
                if (index < last) drawLine(if (inSegment(index) && inSegment(index + 1)) routeInk else rail, Offset(x, mid), Offset(x, size.height), width)
                val color = if (inSegment(index)) routeInk else outside
                val center = Offset(x, mid)
                if (isEnd) {
                    drawCircle(card, radius = 7.dp.toPx(), center = center)
                    drawCircle(color, radius = 7.dp.toPx() - 1.5.dp.toPx(), center = center, style = Stroke(3.dp.toPx()))
                } else {
                    drawCircle(color, radius = 4.dp.toPx(), center = center)
                }
            }
            .padding(horizontal = 16.dp)
            .semantics(mergeDescendants = true) { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Spacer(Modifier.width(16.dp))
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                name,
                style = MaterialTheme.typography.bodyMediumLarge.copy(fontWeight = if (isEnd) FontWeight.Bold else FontWeight.Normal),
                color = if (passed) scheme.onSurfaceVariant else scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (isBoarding) ShuttleFlag(stringResource(R.string.shuttle_c_via_board), route, Color.White)
            if (isAlighting) ShuttleFlag(stringResource(R.string.shuttle_c_via_alight), rail, scheme.onSurface)
        }
        if (offset != null) {
            Text(stringResource(R.string.shuttle_c_via_offset, offset), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1)
        }
        Text(
            via.time.clock(),
            style = tnum(MaterialTheme.typography.bodyLarge).copy(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = if (isEnd) FontWeight.Bold else FontWeight.Normal),
            color = if (passed) scheme.onSurfaceVariant else scheme.onSurface,
            textAlign = TextAlign.End,
            maxLines = 1,
            softWrap = false,
            // 큰 글씨에서 "14:05"가 잘리지 않게 최소 너비만 둔다.
            modifier = Modifier.widthIn(min = 48.dp),
        )
    }
}

// ───────────────────────── 셔틀 알림 ─────────────────────────

private data class AlarmDestination(val id: String, val name: String, val location: ShuttleLatLng, val timeMillis: Long)

/**
 * 셔틀 알림 시트(보드 ShuttleAlarm): 승차 · 하차 알림 스위치와 하차 정류장 · 공유.
 * 알림은 기존 `ShuttleAlarmService`로 시작 · 취소하고 권한 흐름도 기존 ShuttleAlarmDialogFragment와 같다
 * (위치 안내 → 위치 권한 → 알림 안내 → 알림 권한). 서비스는 알림을 하나만 두므로 두 스위치는 함께 켜지지 않는다.
 *
 * @param onAlarmChanged 알림을 켜거나 껐다. 호스트가 행의 '알림 켜짐' 플래그를 다시 계산한다.
 */
@Composable
internal fun ShuttleAlarmSheet(
    spec: ShuttleAlarmSpec,
    onAlarmChanged: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val names = spec.routeStops.map { it.first }.distinct().associateWith { shuttleStopName(it) }
    val nameOf = { id: String -> names[id] ?: id }
    val boardingName = nameOf(spec.boardingStopId)
    val destinations = remember(spec) {
        val ids = buildShuttleAlarmDestinationStopIds(spec.routeStops, spec.boardingStopId)
        val times = buildShuttleAlarmDestinationTimes(spec.routeStops, spec.boardingStopId, spec.departureTimeMillis)
        ids.zip(times.toList()).mapNotNull { (id, time) -> spec.locations[id]?.let { AlarmDestination(id, nameOf(id), it, time) } }
    }
    var selectedId by rememberSaveable(spec.alarmKey) {
        mutableStateOf(destinations.firstOrNull { it.id == spec.defaultDestinationId }?.id ?: destinations.firstOrNull()?.id)
    }
    val selectedIndex = destinations.indexOfFirst { it.id == selectedId }.coerceAtLeast(0)

    var boardingOn by remember { mutableStateOf(ShuttleAlarmService.isBoardingAlarmActive(spec.alarmKey)) }
    var alightingOn by remember { mutableStateOf(ShuttleAlarmService.isAlightingAlarmActive(spec.alarmKey)) }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000)
            nowMillis = System.currentTimeMillis()
        }
    }
    val minutes = ceil((spec.departureTimeMillis - nowMillis) / 60_000.0).toInt().coerceAtLeast(0)

    // 서비스는 intent를 비동기로 처리하므로, 켜고 끈 직후가 아니라 잠시 뒤와 시트를 닫을 때 호스트가 행의 플래그를 다시 계산한다.
    LaunchedEffect(boardingOn, alightingOn) {
        delay(400)
        onAlarmChanged()
    }
    DisposableEffect(Unit) { onDispose { onAlarmChanged() } }

    var denied by remember { mutableStateOf(false) }
    var blocked by remember { mutableStateOf(notificationsBlocked(context, denied = false)) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, denied) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) blocked = notificationsBlocked(context, denied)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(denied) { blocked = notificationsBlocked(context, denied) }

    var pendingStart by remember { mutableStateOf<(() -> Unit)?>(null) }
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val action = pendingStart
        pendingStart = null
        if (granted) {
            action?.invoke()
        } else {
            denied = true
            Toast.makeText(context, R.string.shuttle_alarm_no_permission, Toast.LENGTH_SHORT).show()
        }
    }
    fun withNotificationPermission(action: () -> Unit) {
        val activity = context.findActivity()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED ||
            activity == null
        ) {
            action()
            return
        }
        pendingStart = action
        AlertDialog.Builder(activity)
            .setTitle(R.string.notification_permission_disclosure_title)
            .setMessage(R.string.shuttle_notification_permission_disclosure_message)
            .setPositiveButton(R.string.notification_permission_disclosure_allow) { dialog, _ ->
                dialog.dismiss()
                notificationLauncher.launch(POST_NOTIFICATIONS)
            }
            .setNegativeButton(R.string.notification_permission_disclosure_later) { _, _ -> pendingStart = null }
            .show()
            .applyGodoTypography()
    }
    var pendingLocation by remember { mutableStateOf<(() -> Unit)?>(null) }
    val locationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val action = pendingLocation
        pendingLocation = null
        if (action != null && result.values.any { it }) withNotificationPermission(action)
    }
    fun withPermissions(action: () -> Unit) {
        val hasLocation = ContextCompat.checkSelfPermission(context, ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (hasLocation) {
            withNotificationPermission(action)
            return
        }
        val activity = context.findActivity() ?: return
        if ((activity as? MainActivity)?.canShowForegroundLocationDisclosure() == false) return
        pendingLocation = action
        AlertDialog.Builder(activity)
            .setTitle(R.string.location_permission_disclosure_title)
            .setMessage(R.string.shuttle_alarm_location_disclosure_message)
            .setPositiveButton(R.string.location_permission_disclosure_allow) { dialog, _ ->
                dialog.dismiss()
                locationLauncher.launch(arrayOf(ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION))
            }
            .setNegativeButton(R.string.location_permission_disclosure_later) { dialog, _ ->
                dialog.dismiss()
                pendingLocation = null
                (activity as? MainActivity)?.deferForegroundLocationDisclosure()
            }
            .show()
            .applyGodoTypography()
            .applyPermissionDialogButtonColors()
    }

    fun cancelAlarm() {
        context.cancelAlarmService(Intent(context, ShuttleAlarmService::class.java).apply {
            action = ShuttleAlarmService.ACTION_CANCEL
            putExtra(ShuttleAlarmService.EXTRA_ALARM_KEY, spec.alarmKey)
        })
        boardingOn = false
        alightingOn = false
    }

    fun startBoarding() {
        val location = spec.boardingStopLocation ?: ShuttleLatLng(0.0, 0.0)
        val checkpointIds = buildShuttleAlarmCheckpointStopIds(spec.routeStops, spec.boardingStopId)
        context.startAlarmService(Intent(context, ShuttleAlarmService::class.java).apply {
            action = ShuttleAlarmService.ACTION_START_BOARDING
            putExtra(ShuttleAlarmService.EXTRA_STOP_NAME, boardingName)
            putExtra(ShuttleAlarmService.EXTRA_STOP_LAT, location.latitude)
            putExtra(ShuttleAlarmService.EXTRA_STOP_LNG, location.longitude)
            putExtra(ShuttleAlarmService.EXTRA_MINUTES, minutes)
            putExtra(ShuttleAlarmService.EXTRA_DEPARTURE_TIME_MILLIS, spec.departureTimeMillis)
            putExtra(ShuttleAlarmService.EXTRA_ALARM_KEY, spec.alarmKey)
            // 알림 보조 문구('… 도착')용: 선택한 하차 정류장의 도착 시각(없으면 서비스가 생략).
            destinations.getOrNull(selectedIndex)?.let {
                putExtra(ShuttleAlarmService.EXTRA_DEST_ARRIVAL_TIME_MILLIS, it.timeMillis)
            }
            putExtra(ShuttleAlarmService.EXTRA_CHECKPOINT_NAMES, checkpointIds.map(nameOf).toTypedArray())
            putExtra(
                ShuttleAlarmService.EXTRA_CHECKPOINT_TIMES_MILLIS,
                buildShuttleAlarmCheckpointTimes(spec.routeStops, spec.boardingStopId, spec.departureTimeMillis),
            )
        })
        boardingOn = true
        alightingOn = false
    }

    fun startAlighting(destination: AlarmDestination, index: Int) {
        context.startAlarmService(Intent(context, ShuttleAlarmService::class.java).apply {
            action = ShuttleAlarmService.ACTION_START_ALIGHTING
            putExtra(ShuttleAlarmService.EXTRA_DEST_STOP_NAME, destination.name)
            putExtra(ShuttleAlarmService.EXTRA_DEST_STOP_LAT, destination.location.latitude)
            putExtra(ShuttleAlarmService.EXTRA_DEST_STOP_LNG, destination.location.longitude)
            putExtra(ShuttleAlarmService.EXTRA_DEST_ARRIVAL_TIME_MILLIS, destination.timeMillis)
            putExtra(ShuttleAlarmService.EXTRA_MINUTES, minutes)
            putExtra(ShuttleAlarmService.EXTRA_ALARM_KEY, spec.alarmKey)
            putExtra(ShuttleAlarmService.EXTRA_CHECKPOINT_NAMES, (listOf(boardingName) + destinations.take(index + 1).map { it.name }).toTypedArray())
            putExtra(
                ShuttleAlarmService.EXTRA_CHECKPOINT_TIMES_MILLIS,
                longArrayOf(spec.departureTimeMillis) + destinations.take(index + 1).map { it.timeMillis },
            )
        })
        boardingOn = false
        alightingOn = true
    }

    BusSheet(title = stringResource(R.string.shuttle_c_alarm_title), onDismiss = onDismiss) {
        if (blocked) PermissionBanner(onOpenSettings = { context.startActivity(notificationSettingsIntent(context)) })
        BusSheetCard {
            ShuttleSwitchRow(
                title = stringResource(R.string.shuttle_c_al_boarding),
                body = stringResource(R.string.shuttle_c_al_boarding_body),
                checked = boardingOn,
                enabled = !blocked,
                onChange = { on -> if (on) withPermissions(::startBoarding) else cancelAlarm() },
            )
            if (destinations.isNotEmpty()) {
                ShuttleRowDivider()
                ShuttleSwitchRow(
                    title = stringResource(R.string.shuttle_c_al_alight),
                    body = stringResource(R.string.shuttle_c_al_alight_body),
                    checked = alightingOn,
                    enabled = !blocked,
                    onChange = { on ->
                        if (on) withPermissions { startAlighting(destinations[selectedIndex], selectedIndex) } else cancelAlarm()
                    },
                )
            }
        }
        if (destinations.isNotEmpty()) {
            BusSheetCard(Modifier.padding(top = 12.dp).selectableGroup()) {
                destinations.forEachIndexed { index, destination ->
                    if (index > 0) ShuttleRowDivider()
                    // 하차 정류장은 하차 알림을 켰을 때만 고를 수 있다. 꺼져 있으면 흐리게 두어 위 스위치에 딸린 설정임을 보여 준다.
                    DestinationRow(destination, destination.id == destinations[selectedIndex].id, enabled = alightingOn && !blocked) {
                        selectedId = destination.id
                        if (alightingOn) startAlighting(destination, index)
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionBanner(onOpenSettings: () -> Unit) {
    val colors = warnFlagColors()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(colors.fill)
            .heightIn(min = 52.dp)
            .padding(start = 14.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(HyuabotIcons.NotificationsOff, contentDescription = null, tint = colors.text, modifier = Modifier.size(18.dp))
        Text(
            stringResource(R.string.shuttle_c_al_denied),
            style = MaterialTheme.typography.titleSmall,
            color = colors.text,
            modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
        )
        Box(
            modifier = Modifier
                .heightIn(min = 44.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(MaterialTheme.colorScheme.background)
                .clickable(role = Role.Button, onClick = onOpenSettings)
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(stringResource(R.string.shuttle_c_al_open_settings), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
    }
}

/** M3 비활성 내용 불투명도. */
private const val DISABLED_ALPHA = 0.38f

/** 라디오 행: 최소 52 · 패딩 0/16 · 이름 16/20(선택 B) + 시각 15/20. */
@Composable
private fun DestinationRow(destination: AlarmDestination, selected: Boolean, enabled: Boolean, onSelect: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val time = Instant.ofEpochMilli(destination.timeMillis).atZone(CampusTime.ZONE).toLocalTime().clock()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onSelect)
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            .padding(horizontal = 16.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
            colors = RadioButtonDefaults.colors(selectedColor = scheme.primary, unselectedColor = scheme.outline),
        )
        Text(
            destination.name,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal),
            color = if (selected) scheme.primary else scheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(time, style = tnum(MaterialTheme.typography.bodyLarge).copy(fontSize = 15.sp), color = scheme.onSurfaceVariant, maxLines = 1)
    }
}

/**
 * 알림이 막혀 있는지: 알림 권한을 받았는데 앱 알림이 꺼졌거나(Android 12 이하는 앱 알림이 꺼짐),
 * 이번에 알림 권한을 거부한 경우. 13 이상은 처음 요청하기 전에도 앱 알림이 꺼져 있어서 [denied] 없이는 막힌 것으로 보지 않는다.
 */
private fun notificationsBlocked(context: Context, denied: Boolean): Boolean {
    val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    return if (granted) !NotificationManagerCompat.from(context).areNotificationsEnabled() else denied
}

private fun notificationSettingsIntent(context: Context): Intent =
    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)

private fun Context.startAlarmService(intent: Intent) {
    ContextCompat.startForegroundService(this, intent)
}

/**
 * 알림 끄기는 일반 startService로 보낸다. startForegroundService로 보내면 서비스가 startForeground를 다시 부르지 않고
 * 멈추기 때문에 시스템이 ForegroundServiceDidNotStartInTimeException으로 앱을 죽인다.
 * 시트가 떠 있는 동안에만 부르므로 앱은 포그라운드다. 그래도 시작이 막히면 조용히 넘어간다.
 */
private fun Context.cancelAlarmService(intent: Intent) {
    runCatching { startService(intent) }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
