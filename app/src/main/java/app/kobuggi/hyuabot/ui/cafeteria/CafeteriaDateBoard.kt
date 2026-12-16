package app.kobuggi.hyuabot.ui.cafeteria

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DatePickerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.ui.common.compose.HyuabotIcons
import app.kobuggi.hyuabot.ui.common.compose.LocalHyuabotColors
import app.kobuggi.hyuabot.ui.common.compose.animatorDurationScale
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as DateTextStyle
import java.util.Locale

/** 이만큼 넘게 가로로 끌면 이전 · 다음 주로 넘긴다. */
private val WeekSwipeThreshold = 50.dp

/** 주가 바뀔 때 요일 줄이 미끄러지는 거리. */
private val WeekSlideDistance = 48.dp

/** 줄 높이 44 · 터치 48인 이전·다음 주 버튼 줄. */
private val BoardRowHeight = 44.dp

/** 요일 셀 흐린 글자(선택 · 오늘이 아닌 날). */
private val DimWhite = Color.White.copy(alpha = 0.78f)

/**
 * 진한 브랜드색 날짜 보드: 월 표시(누르면 날짜 선택 창) · 이전 · 다음 주 버튼 · 월요일부터 7일.
 * 요일 줄은 가로로 끌어서도 주를 넘긴다.
 *
 * @param fullDate 고른 날짜의 전체 표기. TalkBack 문장에 쓴다.
 * @param onBounds 코치마크가 가리킬 보드 위치.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CafeteriaDateBoard(
    date: LocalDate,
    today: LocalDate,
    fullDate: String,
    onPickDate: (LocalDate) -> Unit,
    onMoveWeek: (Int) -> Unit,
    onBounds: (Rect) -> Unit,
) {
    val colors = LocalHyuabotColors.current
    val locale = currentLocale()
    val monthLabel = rememberDateText(date, R.string.cafeteria_month_pattern)
    var picking by rememberSaveable { mutableStateOf(false) }
    val week = remember(date, today) { CafeteriaDisplayLogic.weekDays(date, today) }
    val range = remember(week, locale) {
        val format = DateTimeFormatter.ofPattern(monthDayPattern(locale), locale)
        week.first().date.format(format) to week.last().date.format(format)
    }
    val weekLabel = stringResource(R.string.cafeteria_week_a11y, range.first, range.second)
    val density = LocalDensity.current
    val swipePx = with(density) { WeekSwipeThreshold.toPx() }
    val slidePx = with(density) { WeekSlideDistance.roundToPx() }
    val reduceMotion = animatorDurationScale() == 0f

    Column(
        modifier = Modifier
            .padding(start = CafeteriaGutter, end = CafeteriaGutter, top = 16.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(colors.brandDeep)
            .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 10.dp)
            .onGloballyPositioned { onBounds(it.boundsInRoot()) },
    ) {
        Row(
            Modifier.fillMaxWidth().height(BoardRowHeight),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MonthButton(monthLabel, stringResource(R.string.cafeteria_date_pick_a11y, fullDate)) { picking = true }
            Spacer(Modifier.weight(1f))
            Row(Modifier.offset(x = 8.dp)) {
                WeekButton(HyuabotIcons.ChevronLeft, stringResource(R.string.cafeteria_prev_week)) { onMoveWeek(-1) }
                WeekButton(HyuabotIcons.ChevronRight, stringResource(R.string.cafeteria_next_week)) { onMoveWeek(1) }
            }
        }
        var drag by remember { mutableFloatStateOf(0f) }
        AnimatedContent(
            targetState = week,
            transitionSpec = {
                val direction = if (targetState.first().date >= initialState.first().date) 1 else -1
                if (reduceMotion) {
                    fadeIn() togetherWith fadeOut()
                } else {
                    (slideInHorizontally { direction * slidePx } + fadeIn()) togetherWith (slideOutHorizontally { -direction * slidePx } + fadeOut())
                }
            },
            // 같은 주 안에서 날짜만 바꾸거나 자정에 '오늘'이 옮겨 갈 때는 줄 전체가 미끄러지지 않게, 주(월요일)가 바뀔 때만 넘긴다.
            contentKey = { it.first().date },
            modifier = Modifier
                .padding(top = 4.dp)
                .pointerInput(swipePx, onMoveWeek) {
                    detectHorizontalDragGestures(
                        onDragStart = { drag = 0f },
                        onDragEnd = {
                            if (drag <= -swipePx) onMoveWeek(1) else if (drag >= swipePx) onMoveWeek(-1)
                            drag = 0f
                        },
                        onDragCancel = { drag = 0f },
                    ) { _, amount -> drag += amount }
                }
                .semantics { contentDescription = weekLabel },
            label = "cafeteriaWeek",
        ) { days ->
            Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                days.forEach { day -> DayCell(day, locale, Modifier.weight(1f)) { onPickDate(day.date) } }
            }
        }
    }

    if (picking) {
        DatePickerPopup(date, onPick = onPickDate, onDismiss = { picking = false })
    }
}

/** 'yyyy년 M월 ⌄' — 누르면 날짜 선택 창. */
@Composable
private fun MonthButton(label: String, description: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .heightIn(min = BoardRowHeight)
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description }
            .padding(start = 4.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = TABULAR_NUMBERS),
            color = Color.White,
            maxLines = 1,
        )
        Icon(HyuabotIcons.ExpandMore, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DatePickerPopup(date: LocalDate, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    // 위 날짜 줄(월요일 시작)과 같게 달력도 월요일부터 그린다. 글자는 앱 언어 그대로 두고 주 시작 요일만 바꾼다.
    val base = LocalLocale.current.platformLocale
    val mondayFirst = remember(base) { Locale.Builder().setLocale(base).setUnicodeLocaleKeyword("fw", "mon").build() }
    val pickerState = remember(mondayFirst) {
        DatePickerState(
            locale = mondayFirst,
            initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
    }
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                pickerState.selectedDateMillis?.let { millis ->
                    // DatePicker는 UTC 자정 기준 밀리초를 돌려준다. 서울 시간대로 바꾸면 하루 어긋난다.
                    onPick(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate())
                }
                onDismiss()
            }) { Text(stringResource(android.R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } },
    ) {
        DatePicker(state = pickerState, title = { Text(stringResource(R.string.cafeteria_date_title), Modifier.padding(start = 24.dp, top = 16.dp)) })
    }
}

private fun monthDayPattern(locale: Locale): String = when (locale.language) {
    "ko" -> "M월 d일"
    "ja", "zh" -> "M月d日"
    else -> "MMM d"
}

/** 이전·다음 주 버튼: 터치 48, 보이는 줄 44 안에 들어가도록 위아래로 넘친다. */
@Composable
private fun WeekButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(Modifier.size(CafeteriaTouch, BoardRowHeight), contentAlignment = Alignment.Center) {
        IconButton(onClick = onClick, modifier = Modifier.requiredSize(CafeteriaTouch).semantics { contentDescription = label }) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
        }
    }
}

/** 요일 + 날짜 원. 고른 날은 흰 원, 오늘은 흰 테두리. TalkBack은 '11월 9일 월요일, 오늘'처럼 한 번에 읽는다. */
@Composable
private fun DayCell(day: CafeteriaWeekDay, locale: Locale, modifier: Modifier, onClick: () -> Unit) {
    val colors = LocalHyuabotColors.current
    val emphasized = day.isSelected || day.isToday
    val weekdayName = remember(day.date, locale) { day.date.dayOfWeek.getDisplayName(DateTextStyle.SHORT, locale) }
    val spoken = rememberDateText(day.date)
    val description = if (day.isToday) stringResource(R.string.cafeteria_day_today_a11y, spoken) else spoken
    Column(
        modifier = modifier
            .heightIn(min = 70.dp)
            .clip(RoundedCornerShape(12.dp))
            .selectable(selected = day.isSelected, role = Role.RadioButton, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        Text(
            weekdayName,
            style = MaterialTheme.typography.labelMedium,
            color = if (emphasized) Color.White else DimWhite,
            maxLines = 1,
            modifier = Modifier.clearAndSetSemantics {},
        )
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .then(
                    when {
                        day.isSelected -> Modifier.background(Color.White)
                        day.isToday -> Modifier.border(BorderStroke(1.5.dp, Color.White), CircleShape)
                        else -> Modifier
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                day.date.dayOfMonth.toString(),
                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = TABULAR_NUMBERS),
                color = when {
                    day.isSelected -> colors.brandDeep
                    day.isToday -> Color.White
                    else -> DimWhite
                },
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
    }
}
