package app.kobuggi.hyuabot.ui.calendar

import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.ui.common.compose.ReportBarCollapsed
import app.kobuggi.hyuabot.ui.common.compose.LocalHyuabotColors
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle as DateTextStyle
import java.util.Locale

/** 학사일정 화면의 동작. 이동은 람다로만 알리고 NavController는 부르지 않는다. */
data class CalendarActions(
    val onBack: () -> Unit,
    val onToday: () -> Unit,
    val onPreviousMonth: () -> Unit,
    val onNextMonth: () -> Unit,
    val onSelectDate: (LocalDate) -> Unit,
    val onClearSelection: () -> Unit,
    val onToggleCategory: (Int) -> Unit,
    val onRetry: () -> Unit,
)

/** 분류색 = 팔레트[id % 8]. 점·막대에만 쓰고 글자색으로는 쓰지 않는다 (iOS 시스템색과 같은 보드 값). */
object CalendarCategoryColors {
    private val light = listOf(0xFF007AFF, 0xFFFF9500, 0xFF34C759, 0xFFAF52DE, 0xFFFF3B30, 0xFF30B0C7, 0xFF5856D6, 0xFFA2845E).map { Color(it) }
    private val dark = listOf(0xFF0A84FF, 0xFFFF9F0A, 0xFF30D158, 0xFFBF5AF2, 0xFFFF453A, 0xFF40C8E0, 0xFF5E5CE6, 0xFFAC8E68).map { Color(it) }

    fun color(categoryID: Int, isDark: Boolean): Color =
        (if (isDark) dark else light)[CalendarLayoutLogic.colorIndex(categoryID)]
}

/** 큰 글꼴에서 그리드 숫자·막대 글자가 커지는 상한. 목록은 제한이 없다. */
private const val GRID_FONT_SCALE_CAP = 1.3f

private object CalendarDimens {
    val Gutter = 20.dp
    val Touch = 48.dp
    val DateColumn = 40.dp
    val RowGap = 12.dp
    val DayCircle = 32.dp
    val BarHeight = 15.dp
    val BarStep = 17.dp
    val BarTop = 38.dp
    val BarRow = 64.dp
}

private val TitleHeight = 36.dp

@Composable
fun CalendarScreen(state: CalendarUiState, actions: CalendarActions) {
    val showError = state.error != null && !state.isLoading && state.events.isEmpty()
    val showBars = !state.isLoading && !showError
    val visible = state.visibleEvents
    val categories = state.categories
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val rows = remember(visible, state.selected, state.today) { CalendarLayoutLogic.panelRows(visible, state.selected, state.today) }
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val titleHeightPx = with(density) { TitleHeight.roundToPx() }
    val scrolled by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0 } }
    ReportBarCollapsed(scrolled)
    val titleGone by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex >= 2 || (listState.firstVisibleItemIndex == 1 && listState.firstVisibleItemScrollOffset >= titleHeightPx)
        }
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.surface, contentWindowInsets = WindowInsets(0, 0, 0, 0)) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 40.dp + bottom),
            ) {
                item(key = "bar-space") { Spacer(Modifier.height(CalendarDimens.BarRow)) }
                item(key = "title") {
                    Text(
                        stringResource(R.string.campus_calendar_title),
                        style = MaterialTheme.typography.headlineLarge,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = CalendarDimens.Gutter)
                            .height(TitleHeight)
                            .semantics { heading() },
                    )
                }
                item(key = "month-header") { MonthHeader(state, actions) }
                item(key = "weekdays") { WeekdayRow(state.firstDayOfWeek) }
                item(key = "grid") { MonthGrid(state, visible, showBars, locale, actions.onSelectDate) }
                if (!showError && categories.size >= 2) {
                    item(key = "chips") {
                        if (state.isLoading) ChipSkeletons() else CategoryChips(categories, state.hidden, actions.onToggleCategory)
                    }
                }
                if (showError) {
                    item(key = "error") { ErrorBlock(actions.onRetry) }
                } else {
                    item(key = "list-header") { ListHeader(state, rows.size, locale, actions.onClearSelection) }
                    when {
                        state.isLoading -> item(key = "skeleton") { RowSkeletons() }
                        rows.isEmpty() -> item(key = "empty") {
                            EmptyBlock(state.selected != null, hiddenHint = state.hidden.isNotEmpty() && categories.size >= 2)
                        }
                        else -> items(rows, key = { "event-${it.event.id}" }) { row ->
                            PanelRowItem(row, state.today, divider = row != rows.first() && row.monthMarker == null, multiCategory = categories.size >= 2, locale = locale)
                        }
                    }
                }
            }
            CalendarTopBar(scrolled = scrolled, titleGone = titleGone, actions = actions)
        }
    }
}

// ───────────────────────── 앱 바 · 월 머리 ─────────────────────────

/**
 * 앱 바 줄 64: 뒤로 48(왼쪽 4) · 오른쪽 '오늘'(보이는 알약 오른쪽 끝이 여백 20). 큰 제목이 스크롤로 사라지면
 * 22/28 B 제목이 뒤로 옆(간격 4)에 나타나고 칠은 surfaceContainer 단색이다. 맨 위에서는 화면 배경과 같다.
 */
@Composable
private fun CalendarTopBar(scrolled: Boolean, titleGone: Boolean, actions: CalendarActions) {
    val scheme = MaterialTheme.colorScheme
    val container by animateColorAsState(if (scrolled) scheme.surfaceContainer else scheme.surface, label = "barContainer")
    val titleAlpha by animateFloatAsState(if (titleGone) 1f else 0f, label = "barTitle")
    Row(
        modifier = Modifier
            .semantics { isTraversalGroup = true; traversalIndex = -1f }
            .fillMaxWidth()
            .background(container)
            .height(CalendarDimens.BarRow)
            .padding(start = 4.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = actions.onBack, modifier = Modifier.size(CalendarDimens.Touch)) {
            Icon(CalendarIcons.Back, contentDescription = stringResource(R.string.calendar_back), tint = scheme.onSurface, modifier = Modifier.size(24.dp))
        }
        Box(Modifier.weight(1f).padding(start = 4.dp)) {
            Text(
                stringResource(R.string.campus_calendar_title),
                style = MaterialTheme.typography.titleLarge,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.alpha(titleAlpha).then(if (titleGone) Modifier.semantics { heading() } else Modifier.clearAndSetSemantics {}),
            )
        }
        TodayButton(actions.onToday)
    }
}

/** '오늘' 토널 알약: 보이는 32 · 좌우 14 · r16, 터치 48(좌우 8 패딩). */
@Composable
private fun TodayButton(onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val description = stringResource(R.string.calendar_today_a11y)
    Box(
        modifier = Modifier
            .heightIn(min = CalendarDimens.Touch)
            .clip(RoundedCornerShape(24.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description }
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier.height(32.dp).clip(RoundedCornerShape(16.dp)).background(scheme.primaryContainer).padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                stringResource(R.string.calendar_today),
                style = MaterialTheme.typography.labelLarge.copy(lineHeight = 18.sp),
                color = scheme.onPrimaryContainer,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** 월 머리 44: 달 이름은 바뀔 때 읽히고, ‹ › 버튼은 묶음 오른쪽 끝이 화면 여백 선에 오도록 −14 당긴다. */
@Composable
private fun MonthHeader(state: CalendarUiState, actions: CalendarActions) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 0.dp, start = CalendarDimens.Gutter, end = 6.dp)
            .heightIn(min = 44.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.month_header, state.month.year, state.month.monthValue),
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp, lineHeight = 22.sp, fontFeatureSettings = "tnum"),
            modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
        )
        MonthButton(CalendarIcons.ChevronLeft, stringResource(R.string.calendar_previous_month), state.canGoPrevious, actions.onPreviousMonth)
        MonthButton(CalendarIcons.ChevronRight, stringResource(R.string.calendar_next_month), state.canGoNext, actions.onNextMonth)
    }
}

@Composable
private fun MonthButton(icon: ImageVector, description: String, enabled: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.requiredSize(CalendarDimens.Touch)) {
        Icon(
            icon,
            contentDescription = description,
            tint = MaterialTheme.colorScheme.primary.copy(alpha = if (enabled) 1f else 0.35f),
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun WeekdayRow(firstDayOfWeek: DayOfWeek) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = CalendarDimens.Gutter)
            .height(24.dp)
            .clearAndSetSemantics {},
    ) {
        repeat(7) { index ->
            Text(
                weekdayShort(firstDayOfWeek.plus(index.toLong())),
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp, lineHeight = 24.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun weekdayShort(day: DayOfWeek): String = stringResource(
    when (day) {
        DayOfWeek.SUNDAY -> R.string.sunday
        DayOfWeek.MONDAY -> R.string.monday
        DayOfWeek.TUESDAY -> R.string.tuesday
        DayOfWeek.WEDNESDAY -> R.string.wednesday
        DayOfWeek.THURSDAY -> R.string.thursday
        DayOfWeek.FRIDAY -> R.string.friday
        DayOfWeek.SATURDAY -> R.string.saturday
    },
)

// ───────────────────────── 월 그리드 ─────────────────────────

/** 시스템 '애니메이터 지속 시간 배율'. 0이면 움직임을 끈다 (접근성 > 애니메이션 제거). */
@Composable
private fun animatorScale(): Float {
    val context = LocalContext.current
    return remember { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) }
}

/** 달이 바뀌면 220ms 동안 좌우 24dp 이동 + 페이드로 전환한다. */
@Composable
private fun MonthGrid(state: CalendarUiState, visible: List<CalendarEvent>, showBars: Boolean, locale: Locale, onSelectDate: (LocalDate) -> Unit) {
    val density = LocalDensity.current
    val scale = animatorScale()
    val duration = (220 * scale).toInt()
    val shift = with(density) { 24.dp.roundToPx() }
    CompositionLocalProvider(LocalDensity provides Density(density.density, minOf(density.fontScale, GRID_FONT_SCALE_CAP))) {
        AnimatedContent(
            targetState = state.month,
            transitionSpec = {
                val direction = if (targetState > initialState) 1 else -1
                (slideInHorizontally(tween(duration)) { direction * shift } + fadeIn(tween(duration))) togetherWith
                    (slideOutHorizontally(tween(duration)) { -direction * shift } + fadeOut(tween(duration)))
            },
            label = "month",
        ) { month ->
            val weeks = remember(month, state.firstDayOfWeek) { CalendarLayoutLogic.monthWeeks(month, state.firstDayOfWeek) }
            val singleCategory = state.categories.size < 2
            Column(Modifier.fillMaxWidth().padding(horizontal = CalendarDimens.Gutter)) {
                weeks.forEach { days ->
                    val layout = remember(days, month, visible, showBars) {
                        if (showBars) CalendarLayoutLogic.weekLayout(days, month, visible) else CalendarWeekLayout(emptyList(), 1)
                    }
                    WeekRow(days, month, layout, state, visible, singleCategory, locale, onSelectDate)
                }
            }
        }
    }
}

@Composable
private fun WeekRow(
    days: List<LocalDate>,
    month: YearMonth,
    layout: CalendarWeekLayout,
    state: CalendarUiState,
    visible: List<CalendarEvent>,
    singleCategory: Boolean,
    locale: Locale,
    onSelectDate: (LocalDate) -> Unit,
) {
    val isDark = isSystemInDarkTheme()
    BoxWithConstraints(Modifier.fillMaxWidth().height(CalendarLayoutLogic.weekHeightDp(layout.rows).dp)) {
        val column = maxWidth / 7
        Row(Modifier.fillMaxSize()) {
            days.forEach { day ->
                DayCell(
                    day = day,
                    inMonth = YearMonth.from(day) == month,
                    isToday = day == state.today,
                    isSelected = day == state.selected,
                    description = cellDescription(day, state.today, visible, locale),
                    onClick = { onSelectDate(day) },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        }
        val scheme = MaterialTheme.colorScheme
        layout.bars.forEach { bar ->
            val base = if (singleCategory) scheme.primary else CalendarCategoryColors.color(bar.categoryID, isDark)
            val alpha = when {
                bar.dimmed -> if (isDark) 0x24 / 255f else 0x14 / 255f
                else -> if (isDark) 0x4D / 255f else 0x33 / 255f
            }
            val left = if (bar.roundStart) 2.dp else 0.dp
            val right = if (bar.roundEnd) 2.dp else 0.dp
            val radiusStart = if (bar.roundStart) 3.dp else 0.dp
            val radiusEnd = if (bar.roundEnd) 3.dp else 0.dp
            val title = visible.firstOrNull { it.id == bar.eventID }?.title.orEmpty()
            Box(
                modifier = Modifier
                    .offset(x = column * bar.startCol + left, y = CalendarDimens.BarTop + CalendarDimens.BarStep * bar.slot)
                    .width(column * (bar.endCol - bar.startCol + 1) - left - right)
                    .heightIn(min = CalendarDimens.BarHeight)
                    .clip(RoundedCornerShape(topStart = radiusStart, topEnd = radiusEnd, bottomEnd = radiusEnd, bottomStart = radiusStart))
                    .background(base.copy(alpha = alpha))
                    .padding(horizontal = 4.dp)
                    .clearAndSetSemantics {},
            ) {
                Text(
                    title,
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp, lineHeight = 15.sp),
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** 날짜 칸 전체가 버튼이다 (칸 폭 약 50 · 높이 58 이상). 3줄을 넘는 일정은 이 설명으로만 전달된다. */
@Composable
private fun DayCell(
    day: LocalDate,
    inMonth: Boolean,
    isToday: Boolean,
    isSelected: Boolean,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val tint = LocalHyuabotColors.current.brandTint
    val (fill, text, weight) = when {
        isToday -> Triple(scheme.primary, scheme.onPrimary, FontWeight.Bold)
        isSelected -> Triple(tint, scheme.primary, FontWeight.Bold)
        else -> Triple(Color.Transparent, if (inMonth) scheme.onSurface else scheme.onSurfaceVariant, FontWeight.Normal)
    }
    val background = scheme.surface
    val primary = scheme.primary
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {
                contentDescription = description
                selected = isSelected
            },
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(
            modifier = Modifier
                .padding(top = 3.dp)
                .size(CalendarDimens.DayCircle)
                .drawBehind {
                    // 오늘 + 선택: 원 바깥으로 배경색 2 간격 + 1.5 선 (원과 겹치지 않는다).
                    if (isToday && isSelected) {
                        val radius = size.minDimension / 2f
                        drawCircle(background, radius = radius + 1.dp.toPx(), style = Stroke(width = 2.dp.toPx()), center = center)
                        drawCircle(primary, radius = radius + 2.75.dp.toPx(), style = Stroke(width = 1.5.dp.toPx()), center = center)
                    }
                }
                .background(fill, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                day.dayOfMonth.toString(),
                style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 20.sp, fontWeight = weight, fontFeatureSettings = "tnum"),
                color = text,
            )
        }
    }
}

@Composable
private fun dayTitle(day: LocalDate, locale: Locale): String =
    stringResource(R.string.calendar_day_title, day.monthValue, day.dayOfMonth, day.dayOfWeek.getDisplayName(DateTextStyle.FULL_STANDALONE, locale))

@Composable
private fun cellDescription(day: LocalDate, today: LocalDate, visible: List<CalendarEvent>, locale: Locale): String {
    val title = dayTitle(day, locale)
    val date = if (day == today) stringResource(R.string.calendar_cell_today, title) else title
    val events = CalendarLayoutLogic.eventsOn(day, visible)
    return if (events.isEmpty()) {
        stringResource(R.string.calendar_cell_none, date)
    } else {
        stringResource(R.string.calendar_cell_events, date, events.size, events.joinToString(", ") { it.title })
    }
}

// ───────────────────────── 분류 칩 ─────────────────────────

/**
 * 칩 줄 44 · 칩 32(heightIn min) · 간격 8 · r8 · 좌 10 우 12 · 점 8 + 간격 6 · 14/18 B.
 * 켜짐 = primaryContainer 칠·테두리, 꺼짐 = 투명 + 1px outline. 터치 48(minimumInteractiveComponentSize).
 */
@Composable
private fun CategoryChips(categories: List<CalendarCategoryItem>, hidden: Set<Int>, onToggle: (Int) -> Unit) {
    val dark = isSystemInDarkTheme()
    val allIDs = remember(categories) { categories.map { it.id } }
    LazyRow(
        modifier = Modifier.fillMaxWidth().padding(top = 0.dp).heightIn(min = 44.dp),
        contentPadding = PaddingValues(horizontal = CalendarDimens.Gutter),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(categories, key = { it.id }) { category ->
            val on = category.id !in hidden
            val locked = on && allIDs.none { it != category.id && it !in hidden }
            val description = when {
                locked -> stringResource(R.string.calendar_chip_last, category.name)
                on -> stringResource(R.string.calendar_chip_shown, category.name)
                else -> stringResource(R.string.calendar_chip_hidden, category.name)
            }
            CategoryChip(category.name, CalendarCategoryColors.color(category.id, dark), on, description) { onToggle(category.id) }
        }
    }
}

@Composable
private fun CategoryChip(name: String, dot: Color, on: Boolean, description: String, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(8.dp)
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 32.dp)
            .clip(shape)
            .background(if (on) scheme.primaryContainer else Color.Transparent)
            .border(1.dp, if (on) scheme.primaryContainer else scheme.outline, shape)
            .toggleable(value = on, role = Role.Checkbox, onValueChange = { onClick() })
            .semantics { contentDescription = description }
            .padding(start = 10.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(8.dp).background(dot, CircleShape))
        Text(
            name,
            style = MaterialTheme.typography.labelLarge.copy(lineHeight = 18.sp),
            color = if (on) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

// ───────────────────────── 목록 ─────────────────────────

@Composable
private fun ListHeader(state: CalendarUiState, count: Int, locale: Locale, onClear: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val selected = state.selected
    val countText = stringResource(R.string.calendar_count, count)
    val title = when {
        selected == null -> stringResource(R.string.calendar_upcoming_header)
        count > 0 && !state.isLoading -> stringResource(R.string.calendar_day_title_count, dayTitle(selected, locale), countText)
        else -> dayTitle(selected, locale)
    }
    val small = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.26.sp, fontFeatureSettings = "tnum")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = CalendarDimens.Gutter, end = CalendarDimens.Gutter - if (selected != null) 12.dp else 0.dp, top = 12.dp, bottom = 6.dp)
            .heightIn(min = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = small, color = scheme.onSurfaceVariant, modifier = Modifier.weight(1f).semantics { heading() })
        if (selected != null) {
            Box(
                modifier = Modifier
                    .requiredHeight(44.dp)
                    .minimumInteractiveComponentSize()
                    .clickable(role = Role.Button, onClick = onClear)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(stringResource(R.string.calendar_clear_selection), style = small.copy(letterSpacing = 0.sp), color = scheme.primary)
            }
        } else if (!state.isLoading && count > 0) {
            Text(countText, style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"), color = scheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun PanelRowItem(row: CalendarPanelRow, today: LocalDate, divider: Boolean, multiCategory: Boolean, locale: Locale) {
    val scheme = MaterialTheme.colorScheme
    val dark = isSystemInDarkTheme()
    val event = row.event
    val meta = CalendarLayoutLogic.metaText(if (multiCategory) event.categoryName else "", event.start, event.end)
    val badgeText = when (val badge = row.badge) {
        CalendarBadge.None -> null
        CalendarBadge.Ongoing -> stringResource(R.string.calendar_event_ongoing)
        is CalendarBadge.Days -> stringResource(R.string.calendar_badge_dday, badge.days)
    }
    val description = listOfNotNull(
        dayTitle(row.dateColumn, locale),
        event.title,
        meta,
        badgeText ?: if (row.past) stringResource(R.string.calendar_past) else null,
    ).joinToString(", ")
    val isToday = row.dateColumn == today
    Column {
        row.monthMarker?.let { month ->
            Text(
                month.month.getDisplayName(DateTextStyle.FULL_STANDALONE, locale),
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                color = scheme.primary,
                modifier = Modifier.fillMaxWidth().padding(start = CalendarDimens.Gutter, end = CalendarDimens.Gutter, top = 12.dp, bottom = 4.dp).semantics { heading() },
            )
        }
        if (divider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = CalendarDimens.Gutter + CalendarDimens.DateColumn + CalendarDimens.RowGap),
                thickness = 1.dp,
                color = scheme.outlineVariant,
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) { contentDescription = description }
                .heightIn(min = 56.dp)
                .padding(horizontal = CalendarDimens.Gutter, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(CalendarDimens.RowGap),
        ) {
            Column(Modifier.width(CalendarDimens.DateColumn)) {
                if (row.showDate) {
                    val accent = if (isToday) scheme.primary else null
                    Text(
                        row.dateColumn.dayOfMonth.toString(),
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 20.sp, lineHeight = 24.sp, fontFeatureSettings = "tnum"),
                        color = accent ?: scheme.onSurface,
                    )
                    Text(
                        weekdayShort(row.dateColumn.dayOfWeek),
                        style = MaterialTheme.typography.labelMedium,
                        color = accent ?: scheme.onSurfaceVariant,
                    )
                }
            }
            Column(Modifier.weight(1f)) {
                val largeText = LocalDensity.current.fontScale >= 1.3f
                Text(
                    event.title,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold, lineHeight = 20.sp),
                    color = if (row.past) scheme.onSurfaceVariant else scheme.onSurface,
                    maxLines = if (largeText) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (multiCategory) {
                        Box(
                            Modifier
                                .size(6.dp)
                                .alpha(if (row.past) 0.5f else 1f)
                                .background(CalendarCategoryColors.color(event.categoryID, dark), CircleShape),
                        )
                    }
                    Text(
                        meta,
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (badgeText != null) Badge(badgeText)
        }
    }
}

@Composable
private fun Badge(text: String) {
    val scheme = MaterialTheme.colorScheme
    val tint = LocalHyuabotColors.current.brandTint
    Box(
        modifier = Modifier.heightIn(min = 22.dp).clip(RoundedCornerShape(11.dp)).background(tint).padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp, lineHeight = 22.sp, fontFeatureSettings = "tnum"), color = scheme.primary, maxLines = 1)
    }
}

// ───────────────────────── 빈 상태 · 오류 ─────────────────────────

@Composable
private fun emptyTitleStyle(): TextStyle = MaterialTheme.typography.titleMedium

@Composable
private fun EmptyBlock(selectedDay: Boolean, hiddenHint: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val title = stringResource(if (selectedDay) R.string.calendar_empty_day_title else R.string.calendar_empty_upcoming_title)
    val description = stringResource(
        when {
            selectedDay -> R.string.calendar_empty_day_desc
            hiddenHint -> R.string.calendar_empty_hidden_desc
            else -> R.string.calendar_empty_upcoming_desc
        },
    )
    Column(
        modifier = Modifier.fillMaxWidth().padding(start = CalendarDimens.Gutter, end = CalendarDimens.Gutter, top = 32.dp, bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(CalendarIcons.CalendarEmpty, contentDescription = null, tint = LocalHyuabotColors.current.iconTertiary, modifier = Modifier.size(48.dp))
        Text(title, style = emptyTitleStyle(), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp))
        Text(
            description,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
            color = scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Composable
private fun ErrorBlock(onRetry: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier.fillMaxWidth().padding(start = 32.dp, end = 32.dp, top = 84.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(CalendarIcons.WifiOff, contentDescription = null, tint = LocalHyuabotColors.current.iconTertiary, modifier = Modifier.size(48.dp))
        Text(stringResource(R.string.calendar_error_title), style = emptyTitleStyle(), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 16.dp))
        Text(
            stringResource(R.string.calendar_error_desc),
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
            color = scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 4.dp),
        )
        OutlinedButton(
            onClick = onRetry,
            modifier = Modifier.padding(top = 20.dp).heightIn(min = 40.dp),
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, scheme.outline),
            contentPadding = PaddingValues(horizontal = 24.dp),
        ) {
            Text(stringResource(R.string.calendar_retry), style = MaterialTheme.typography.labelLarge, color = scheme.primary)
        }
    }
}

// ───────────────────────── 로딩 스켈레톤 ─────────────────────────

/** 반짝임 1.4s (alpha 1↔0.55). 시스템 애니메이션 배율이 0이면 멈춘다. */
@Composable
private fun shimmerAlpha(): Float {
    if (animatorScale() == 0f) return 1f
    val transition = rememberInfiniteTransition(label = "shimmer")
    val alpha by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.55f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "shimmerAlpha",
    )
    return alpha
}

@Composable
private fun SkeletonBox(modifier: Modifier, radius: Dp, alpha: Float) {
    Box(modifier.alpha(alpha).clip(RoundedCornerShape(radius)).background(MaterialTheme.colorScheme.outlineVariant))
}

@Composable
private fun ChipSkeletons() {
    val alpha = shimmerAlpha()
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp, start = CalendarDimens.Gutter).heightIn(min = 44.dp).clearAndSetSemantics {},
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf(64, 64, 88, 88).forEach { width -> SkeletonBox(Modifier.size(width.dp, 32.dp), 16.dp, alpha) }
    }
}

@Composable
private fun RowSkeletons() {
    val alpha = shimmerAlpha()
    val label = stringResource(R.string.commuter_loading_a11y)
    Column(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = label }) {
        listOf(0.72f, 0.56f, 0.64f).forEachIndexed { index, titleFraction ->
            if (index > 0) {
                HorizontalDivider(
                    modifier = Modifier.padding(start = CalendarDimens.Gutter + CalendarDimens.DateColumn + CalendarDimens.RowGap),
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = CalendarDimens.Gutter, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(CalendarDimens.RowGap),
            ) {
                Column(Modifier.width(CalendarDimens.DateColumn)) {
                    SkeletonBox(Modifier.size(24.dp, 18.dp), 6.dp, alpha)
                    Spacer(Modifier.height(6.dp))
                    SkeletonBox(Modifier.size(14.dp, 12.dp), 6.dp, alpha)
                }
                Column(Modifier.weight(1f)) {
                    SkeletonBox(Modifier.fillMaxWidth(titleFraction).height(16.dp), 6.dp, alpha)
                    Spacer(Modifier.height(8.dp))
                    SkeletonBox(Modifier.fillMaxWidth(0.4f).height(12.dp), 6.dp, alpha)
                }
                SkeletonBox(Modifier.size(40.dp, 22.dp), 11.dp, alpha)
            }
        }
    }
}
