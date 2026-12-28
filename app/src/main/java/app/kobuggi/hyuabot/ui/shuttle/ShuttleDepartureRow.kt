package app.kobuggi.hyuabot.ui.shuttle

import app.kobuggi.hyuabot.ui.common.compose.isLargeFont
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ButtonDefaults
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.service.time.CampusTime
import app.kobuggi.hyuabot.ui.bus.BusRowDivider
import app.kobuggi.hyuabot.ui.bus.clock
import app.kobuggi.hyuabot.ui.common.compose.HyuabotIcons
import app.kobuggi.hyuabot.ui.common.compose.LocalHyuabotColors
import app.kobuggi.hyuabot.ui.common.compose.animationsEnabled
import app.kobuggi.hyuabot.util.TransitRow
import java.time.LocalDateTime

// 방면 · 출발 순서 카드의 출발 행과 펼침 패널(갈아타기 · 알림 · 모든 정류장).

// ───────────────────────── 출발 행 ─────────────────────────

/**
 * 행 · 카드가 함께 쓰는 값. 화면이 설정 · 동작이 바뀔 때만 새로 만들어(remember) 같은 인스턴스를 넘기므로,
 * 데이터 갱신이 와도 이 값 때문에 카드 · 행이 다시 그려지지 않는다.
 * 갱신마다 바뀌는 갈아타기 원본과 좌표는 [transfer] · [locations]로 읽을 때 꺼낸다(펼친 패널 · 누른 순간만 읽는다).
 */
@Stable
internal class ShuttleRowEnv(
    val showDeparture: Boolean,
    val onToggle: (String) -> Unit,
    val transfer: () -> ShuttleTransferSource?,
    val locations: () -> Map<String, ShuttleLatLng>,
    /** 화면 상태 계산 횟수. 펼친 패널이 읽어 갈아타기 줄을 예전처럼 계산마다 다시 만든다. */
    val stateRuns: () -> Long?,
    val actions: ShuttleActions,
)

/** 행 · 카드가 정류장에 대해 아는 값(정류장 화면은 선택한 정류장, 즐겨찾기 카드는 그 카드의 정류장). */
@Immutable
internal data class ShuttleStopRef(val stop: ShuttleStop, val latitude: Double, val longitude: Double, val isWeekend: Boolean)

internal fun ShuttleStopModel.ref() = ShuttleStopRef(stop, latitude, longitude, isWeekend)

/** 출발 행 + 펼침 패널. 위에 x16부터 구분선. */
@Composable
internal fun ShuttleDepartureRow(row: ShuttleRow, env: ShuttleRowEnv, expanded: Boolean) {
    BusRowDivider()
    ShuttleDepartureLine(row, env, expanded)
    val enter = if (animationsEnabled()) expandVertically(tween(200)) + fadeIn(tween(200)) else EnterTransition.None
    val exit = if (animationsEnabled()) shrinkVertically(tween(200)) + fadeOut(tween(200)) else ExitTransition.None
    AnimatedVisibility(visible = expanded, enter = enter, exit = exit) { ShuttleExpandedPanel(row, env) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShuttleDepartureLine(row: ShuttleRow, env: ShuttleRowEnv, expanded: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val accent = LocalHyuabotColors.current.accentText
    val clock = row.trip.time.clock()
    val last = lastRunFlagColors()
    val warn = warnFlagColors()
    val alarmText = stringResource(R.string.shuttle_c_flag_alarm_on)
    val lastText = stringResource(R.string.shuttle_c_flag_last)
    val temporaryText = stringResource(R.string.shuttle_c_flag_temporary)
    val checkText = stringResource(R.string.shuttle_c_flag_boarding_check)
    val soonText = stringResource(R.string.shuttle_c_soon)
    // 1분이 남았어도 남은 시간을 숫자로 보여 주고(강조색은 유지), 1분도 안 남았을 때만 '곧 출발'로 쓴다.
    val afterText = if (row.minutes == 0) soonText else stringResource(R.string.shuttle_c_after_minutes, row.minutes)
    val directionPrefix = row.direction?.let { stringResource(R.string.shuttle_c_direction_header, it.displayName()) + " " }.orEmpty()
    val flags = listOfNotNull(
        temporaryText.takeIf { row.trip.temporary },
        alarmText.takeIf { row.isAlarmOn },
        lastText.takeIf { row.isLast },
        checkText.takeIf { row.needsBoardingCheck },
    )
    var showBoardingInfo by remember { mutableStateOf(false) }
    val hint = stringResource(if (expanded) R.string.shuttle_c_hint_collapse else R.string.shuttle_c_hint_expand)
    val description = (
        directionPrefix + stringResource(R.string.shuttle_c_item_a11y, "", row.chip.label.text(), clock, afterText).trim() +
            flags.joinToString("") { ", $it" } + ", $hint"
        ).trim()
    val state = stringResource(if (expanded) R.string.shuttle_c_state_expanded else R.string.shuttle_c_state_collapsed)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(role = Role.Button) { env.onToggle(row.key) }
            .padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = description
                stateDescription = state
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        FlowRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ShuttleChipView(row.chip)
            if (row.trip.temporary) ShuttleFlag(temporaryText, scheme.surfaceContainerHighest, scheme.onSurfaceVariant)
            if (row.isAlarmOn) ShuttleFlag(alarmText, LocalHyuabotColors.current.brandTint, scheme.primary)
            if (row.isLast) ShuttleFlag(lastText, last.fill, last.text, HyuabotIcons.Error)
            if (row.needsBoardingCheck) {
                Icon(
                    HyuabotIcons.Warning,
                    contentDescription = checkText,
                    tint = warn.text,
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClickLabel = checkText) { showBoardingInfo = true }
                        .padding(3.dp),
                )
            }
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            val bigColor = if (row.isSoon) accent else scheme.onSurface
            val bigStyle = shuttleRowValueStyle()
            when {
                env.showDeparture -> Text(clock, style = bigStyle, color = bigColor, maxLines = 1, textAlign = TextAlign.End, modifier = Modifier.widthIn(min = 52.dp))
                row.minutes == 0 -> Text(soonText, style = bigStyle, color = bigColor, maxLines = 1, textAlign = TextAlign.End)
                else -> Text(
                    stringResource(R.string.shuttle_c_minutes_value, row.minutes),
                    style = bigStyle,
                    color = bigColor,
                    maxLines = 1,
                    textAlign = TextAlign.End,
                    modifier = Modifier.widthIn(min = 52.dp),
                )
            }
            Text(
                if (env.showDeparture) afterText else stringResource(R.string.shuttle_c_departs_at, clock),
                style = tnum(typography.bodySmall),
                color = scheme.onSurfaceVariant,
                maxLines = if (isLargeFont()) 2 else 1,
                textAlign = TextAlign.End,
            )
        }
        ShuttleExpandIndicator(expanded)
    }
    if (showBoardingInfo) {
        AlertDialog(
            onDismissRequest = { showBoardingInfo = false },
            icon = { Icon(HyuabotIcons.Warning, contentDescription = null, tint = warn.text, modifier = Modifier.size(24.dp)) },
            title = { Text(checkText) },
            text = { Text(stringResource(R.string.shuttle_c_boarding_check_body)) },
            confirmButton = { TextButton(onClick = { showBoardingInfo = false }) { Text(stringResource(R.string.shuttle_c_tt_date_ok)) } },
        )
    }
}

@Composable
private fun ShuttleExpandIndicator(expanded: Boolean) {
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = if (animationsEnabled()) tween(200) else snap(),
        label = "shuttleExpand",
    )
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .size(28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            HyuabotIcons.ExpandMore,
            contentDescription = null,
            tint = if (expanded) scheme.primary else scheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp).rotate(rotation),
        )
    }
}

// ───────────────────────── 펼침 패널 ─────────────────────────

/** 펼침 패널: 경유 줄 → 갈아타기(있을 때) → 버튼 둘. 한 번에 하나만 펼쳐진다. */
@Composable
private fun ShuttleExpandedPanel(row: ShuttleRow, env: ShuttleRowEnv) {
    val context = LocalContext.current
    val transfer = env.transfer()
    // 갈아타기 줄은 계산할 때의 시계로 대기 시간을 정한다: 예전처럼 화면 상태를 계산할 때마다(틱 · 폴링) 다시 만든다.
    val run = env.stateRuns()
    val transferRows = remember(row, transfer, run) {
        if (row.stop.isCampusOut) transfer?.rows(context, row).orEmpty() else emptyList()
    }
    // 알림 · 경유 시트의 출발 시각은 행이 가진 값(행을 만든 틱 기준)이다.
    val hasAlarm = remember(row) { row.trip.stops.any { it.stop == row.stop.id } }
    val alarmNow = { ShuttleDisplayLogic.alarmSpec(row, env.locations(), CampusTime.now().toLocalDateTime()) }
    val clock = row.trip.time.clock()
    Column(
        modifier = Modifier
            .padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
            .fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (transferRows.isNotEmpty()) ShuttleTransferBox(transferRows)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (hasAlarm) {
                ShuttleExpandButton(
                    label = stringResource(if (row.isAlarmOn) R.string.shuttle_c_alarm_on else R.string.shuttle_c_alarm),
                    description = stringResource(if (row.isAlarmOn) R.string.shuttle_c_alarm_on_a11y else R.string.shuttle_c_alarm_a11y, clock),
                    icon = if (row.isAlarmOn) HyuabotIcons.NotificationsFilled else HyuabotIcons.Notifications,
                    onClick = { alarmNow()?.let(env.actions.onAlarm) },
                    modifier = Modifier.weight(1f),
                )
            }
            ShuttleExpandButton(
                label = stringResource(R.string.shuttle_c_all_stops),
                description = stringResource(R.string.shuttle_c_all_stops_a11y, clock),
                icon = HyuabotIcons.FormatListBulleted,
                onClick = { env.actions.onVia(ShuttleDisplayLogic.viaSpec(row, alarmNow())) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun ShuttleExpandButton(label: String, description: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier) {
    FilledTonalButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 44.dp).semantics { contentDescription = description },
        shape = RoundedCornerShape(22.dp),
        contentPadding = PaddingValues(horizontal = 8.dp),
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.titleSmall, maxLines = 2, textAlign = TextAlign.Center)
    }
}

/**
 * 갈아타기(iOS와 같은 배치): 회색 패널 안에 제목 줄('한대앞 하차 · 이동 5분') → 1dp 선 → 48dp 행(배지 · 행선 · 대기).
 * 행 사이에는 1dp 구분선. 제목 · 대기 글자는 기존 갈아타기 계산([TransitRow])이 만든 값을 그대로 쓴다.
 */
@Composable
private fun ShuttleTransferBox(rows: List<TransitRow>) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(scheme.background),
    ) {
        rows.forEachIndexed { index, row ->
            val connector = row.connectorTitle
            if (index > 0 && connector != null && row.connectorTravelMinutes != null) {
                // 중간 환승(초지 · 오이도): 두 배지를 점선으로 잇고 옆에 작게 적는다.
                val lineColor = scheme.outline
                Row(Modifier.fillMaxWidth().height(22.dp).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.width(19.dp))
                    Canvas(Modifier.width(2.dp).fillMaxHeight()) {
                        drawLine(
                            color = lineColor,
                            start = Offset(size.width / 2, 0f),
                            end = Offset(size.width / 2, size.height),
                            strokeWidth = 1.5.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx())),
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(R.string.shuttle_c_transfer_middle, connector, row.connectorTravelMinutes),
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else if (connector != null) {
                val walk = row.connectorTravelMinutes?.takeIf { index == 0 }?.let { stringResource(R.string.shuttle_c_transfer_walk, it) }
                val title = if (index > 0) stringResource(R.string.shuttle_connection_transfer_format, connector) else connector
                val bold = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold).toSpanStyle()
                val sub = MaterialTheme.typography.labelMedium.copy(color = scheme.onSurfaceVariant).toSpanStyle()
                Text(
                    buildAnnotatedString {
                        withStyle(bold.copy(color = scheme.onSurface)) { append(title) }
                        if (walk != null) withStyle(sub) { append(" · $walk") }
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 34.dp).wrapContentHeight(Alignment.CenterVertically).padding(horizontal = 12.dp),
                )
                HorizontalDivider(thickness = 1.dp, color = scheme.outlineVariant)
            } else if (index > 0) {
                HorizontalDivider(thickness = 1.dp, color = scheme.outlineVariant)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // 배지색은 버스 · 전철 노선색, 글자는 그 바탕에서 읽히는 흑 · 백.
                val badge = colorResource(row.colorRes)
                Box(
                    Modifier.size(width = 40.dp, height = 24.dp).clip(RoundedCornerShape(12.dp)).background(badge),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        row.shortName ?: row.name,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (badge.luminance() > 0.4f) Color(0xFF0B0F14) else Color.White,
                        maxLines = 1,
                    )
                }
                Text(
                    row.compactTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    row.waitMinutes?.let { stringResource(if (it > 0) R.string.shuttle_c_transfer_wait else R.string.shuttle_c_transfer_wait_now, it) } ?: row.compactTrailing,
                    style = tnum(MaterialTheme.typography.titleSmall),
                    color = if (row.isRealtime) scheme.onSurface else scheme.onSurfaceVariant,
                    maxLines = 2,
                    textAlign = TextAlign.End,
                )
            }
        }
    }
}
