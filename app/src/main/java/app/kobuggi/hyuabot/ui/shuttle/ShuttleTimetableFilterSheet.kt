package app.kobuggi.hyuabot.ui.shuttle

import app.kobuggi.hyuabot.ui.common.compose.isLargeFont
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalLocale
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.ui.common.compose.bodyMediumLarge
import app.kobuggi.hyuabot.service.time.CampusTime
import app.kobuggi.hyuabot.ui.bus.BusSheet
import app.kobuggi.hyuabot.ui.bus.BusSheetCard
import app.kobuggi.hyuabot.ui.common.compose.hyuabotFilterChipColors
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

// 시간표 조건 시트(보드 ShuttleTimetableFilter, DevShuttle5): 출발 3×2 · 도착 · 기간 · 날짜.

/** 도착 이름. 도착이 캠퍼스면 '기숙사'로 보인다(DevShuttle5 경로 제목 규칙). */
@Composable
internal fun ShuttleDirection.arrivalName(): String =
    if (this == ShuttleDirection.Campus) stringResource(R.string.shuttle_tab_dormitory_out) else displayName()

/** 경로 제목: '기숙사 → 한대앞'. */
@Composable
internal fun shuttleRouteTitle(stop: ShuttleStop, direction: ShuttleDirection): String =
    stringResource(R.string.shuttle_c_tt_route, stop.departureName(), direction.arrivalName())

/** 출발 이름. 셔틀콕 건너편(캠퍼스로 가는 셔틀콕 정류장)도 '셔틀콕'으로 보인다. */
@Composable
internal fun ShuttleStop.departureName(): String =
    if (this == ShuttleStop.ShuttlecockIn) ShuttleStop.ShuttlecockOut.displayName() else displayName()

/** 시간표 조건의 출발 칸: 정류장 여섯 개 전부(셔틀콕 건너편 포함). */
private val DepartureChoices = ShuttleStop.entries

@Composable
internal fun ShuttlePeriodChoice.label(): String = stringResource(
    when (this) {
        ShuttlePeriodChoice.Auto, ShuttlePeriodChoice.Semester -> R.string.shuttle_period_semester
        ShuttlePeriodChoice.VacationSession -> R.string.shuttle_period_vacation_session
        ShuttlePeriodChoice.Vacation -> R.string.shuttle_period_vacation
        ShuttlePeriodChoice.Date -> R.string.shuttle_c_tt_period_date
    },
)

private val PeriodChoices = listOf(
    ShuttlePeriodChoice.Semester,
    ShuttlePeriodChoice.VacationSession,
    ShuttlePeriodChoice.Vacation,
    ShuttlePeriodChoice.Date,
)

/** 서버 기간 값을 세그먼트 칸으로. 모르는 값이면 학기 중. */
internal fun shuttlePeriodChoiceOf(type: String?): ShuttlePeriodChoice =
    PeriodChoices.firstOrNull { it.api == type } ?: ShuttlePeriodChoice.Semester

/**
 * 시간표 조건 시트. 기간을 건드리지 않고 [시간표 보기]를 누르면 자동(오늘의 기간) 그대로 적용한다.
 *
 * @param currentPeriodType 지금 보여 주는 기간의 서버 값(자동일 때 어느 칸을 선택해 둘지).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ShuttleTimetableFilterSheet(
    query: ShuttleTimetableQuery,
    currentPeriodType: String?,
    onApply: (ShuttleTimetableQuery) -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var stop by remember { mutableStateOf(query.stop) }
    var direction by remember { mutableStateOf(query.direction) }
    var pickedPeriod by remember { mutableStateOf<ShuttlePeriodChoice?>(null) }
    val today = remember { ShuttleDisplayLogic.serviceDate(CampusTime.now().toLocalDateTime()) }
    var date by remember { mutableStateOf(query.date ?: today) }
    var picking by remember { mutableStateOf(false) }
    val shown = pickedPeriod ?: if (query.period == ShuttlePeriodChoice.Auto) shuttlePeriodChoiceOf(currentPeriodType) else query.period
    val large = isLargeFont()
    val route = shuttleRouteTitle(stop, direction)
    val shownStop = stop
    BusSheet(title = stringResource(R.string.shuttle_c_tt_filter_title), onDismiss = onDismiss) {
        // 머리글은 칩 묶음(간격 8) 밖에 둔다: 안에 두면 머리글 아래만 8이 더 벌어진다.
        ShuttleSectionHeader(stringResource(R.string.shuttle_c_tt_filter_from), first = true)
        Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 44.dp) {
                val columns = if (large) 2 else 3
                DepartureChoices.chunked(columns).forEach { line ->
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        line.forEach { option ->
                            val selected = option == shownStop
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    stop = option
                                    if (direction !in option.directions) direction = option.directions.first()
                                },
                                label = {
                                    Text(
                                        option.displayName(),
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.fillMaxWidth(),
                                        textAlign = TextAlign.Center,
                                    )
                                },
                                modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = 44.dp),
                                shape = RoundedCornerShape(8.dp),
                                colors = hyuabotFilterChipColors(),
                                border = null,
                            )
                        }
                        // 마지막 줄도 칸 너비가 같도록 빈 칸으로 채운다(6개면 3+3, 큰 글씨 2열이면 2+2+2).
                        repeat(columns - line.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        ShuttleSectionHeader(stringResource(R.string.shuttle_c_tt_filter_to), top = 20.dp)
        ShuttleSheetSegments(
            items = shownStop.directions,
            selected = direction,
            onSelect = { direction = it },
            labelOf = { it.arrivalName() },
            groupLabel = stringResource(R.string.shuttle_c_tt_filter_to),
        )
        ShuttleSectionHeader(stringResource(R.string.shuttle_c_tt_filter_period), top = 20.dp)
        ShuttleSheetSegments(
            items = PeriodChoices,
            selected = shown,
            onSelect = { pickedPeriod = it },
            labelOf = { it.label() },
            groupLabel = stringResource(R.string.shuttle_c_tt_filter_period),
            itemPadding = 0.dp,
        )
        val dateEnabled = shown == ShuttlePeriodChoice.Date
        BusSheetCard(Modifier.padding(top = 12.dp).alpha(if (dateEnabled) 1f else 0.45f)) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 16.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    stringResource(R.string.shuttle_c_tt_period_date),
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(scheme.surfaceContainer)
                        .clickable(enabled = dateEnabled, role = Role.Button) { picking = true }
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(date.format(DateTimeFormatter.ofPattern("yyyy.MM.dd", LocalLocale.current.platformLocale)), style = MaterialTheme.typography.bodyMediumLarge)
                }
            }
        }
        Button(
            onClick = {
                onApply(
                    ShuttleTimetableQuery(
                        stop = stop,
                        direction = direction,
                        period = pickedPeriod ?: query.period,
                        date = date.takeIf { (pickedPeriod ?: query.period) == ShuttlePeriodChoice.Date },
                    ),
                )
                onDismiss()
            },
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp).heightIn(min = 50.dp),
            shape = RoundedCornerShape(25.dp),
            colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary),
        ) {
            Text(
                stringResource(R.string.shuttle_c_tt_filter_apply, route),
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                maxLines = 2,
            )
        }
    }
    if (picking) {
        val state = rememberDatePickerState(initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { date = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                        picking = false
                    },
                ) { Text(stringResource(R.string.shuttle_c_tt_date_ok)) }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text(stringResource(R.string.shuttle_c_tt_date_cancel)) } },
        ) { DatePicker(state = state) }
    }
}
