package app.kobuggi.hyuabot.ui.calendar

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** 화면이 쓰는 학사일정 한 건. 날짜는 Asia/Seoul 기준 날짜(시각은 버린다). */
data class CalendarEvent(
    val id: Int,
    val title: String,
    val start: LocalDate,
    val end: LocalDate,
    val categoryID: Int,
    val categoryName: String,
)

data class CalendarCategoryItem(val id: Int, val name: String)

/** 한 주에서 그리는 막대 조각 하나. 열(0~6)은 주 시작 요일부터 센다. */
data class CalendarBarSegment(
    val eventID: Int,
    val categoryID: Int,
    val slot: Int,
    val startCol: Int,
    val endCol: Int,
    /** 실제 시작 칸이면 true. false면 이전 주에서 이어지는 쪽이라 평평하다. */
    val roundStart: Boolean,
    /** 실제 끝 칸이면 true. false면 다음 주로 이어지는 쪽이라 평평하다. */
    val roundEnd: Boolean,
    /** 조각의 시작·끝 칸이 모두 이번 달 밖이면 true (칠만 옅게). */
    val dimmed: Boolean,
)

data class CalendarWeekLayout(
    val bars: List<CalendarBarSegment>,
    /** 막대 줄 수 1~3 (일정이 없는 주도 1줄분). */
    val rows: Int,
)

sealed interface CalendarBadge {
    data object None : CalendarBadge
    data object Ongoing : CalendarBadge
    data class Days(val days: Int) : CalendarBadge
}

/** 목록 한 행. [dateColumn]은 날짜 열에 쓰는 날짜이고, 같은 날짜가 이어지면 첫 행만 [showDate]다. */
data class CalendarPanelRow(
    val event: CalendarEvent,
    val dateColumn: LocalDate,
    val showDate: Boolean,
    /** 달이 바뀌는 첫 행 위에 놓는 달 표시 줄. 없으면 null. */
    val monthMarker: YearMonth?,
    val badge: CalendarBadge,
    val past: Boolean,
)

/** 월 그리드·막대 배치·목록 규칙. 안드로이드 의존 없는 순수 로직이다 (iOS CalendarLayoutLogic 참고). */
object CalendarLayoutLogic {
    const val MAX_BAR_ROWS = 3
    const val UPCOMING_LIMIT = 5
    const val CATEGORY_COLOR_COUNT = 8
    val ZONE: ZoneId = ZoneId.of("Asia/Seoul")

    fun today(): LocalDate = LocalDate.now(ZONE)

    /** "yyyy-MM-dd HH:mm:ss" 같은 문자열 앞 10자리를 날짜로 읽는다. */
    fun parseDate(value: String): LocalDate = LocalDate.parse(value.take(10))

    /** 분류 id로 고르는 색 칸 (0~7). */
    fun colorIndex(categoryID: Int): Int = Math.floorMod(categoryID, CATEGORY_COLOR_COUNT)

    /** 월 그리드의 주 목록. 첫 주는 [firstDayOfWeek]부터 시작해 달의 1일을, 마지막 주는 말일을 포함한다. */
    fun monthWeeks(month: YearMonth, firstDayOfWeek: DayOfWeek): List<List<LocalDate>> {
        val first = month.atDay(1)
        val offset = Math.floorMod(first.dayOfWeek.value - firstDayOfWeek.value, 7)
        val start = first.minusDays(offset.toLong())
        val weekCount = (offset + month.lengthOfMonth() + 6) / 7
        return List(weekCount) { week -> List(7) { day -> start.plusDays((week * 7 + day).toLong()) } }
    }

    /**
     * 한 주의 막대 배치. 그 주에 걸친 일정을 시작일순(같으면 긴 일정 먼저, 그다음 id순)으로 정렬해
     * 위 줄(slot 0)부터 비어 있는 줄에 넣는다. 3줄까지만 그리고 '+N'은 없다.
     */
    fun weekLayout(weekDays: List<LocalDate>, month: YearMonth, events: List<CalendarEvent>): CalendarWeekLayout {
        if (weekDays.size != 7) return CalendarWeekLayout(emptyList(), 1)
        val weekStart = weekDays.first()
        val weekEnd = weekDays.last()
        val sorted = events
            .filter { it.start <= weekEnd && it.end >= weekStart }
            .sortedWith(compareBy<CalendarEvent> { it.start }.thenByDescending { it.end }.thenBy { it.id })
        val occupancy = mutableListOf<BooleanArray>()
        val bars = mutableListOf<CalendarBarSegment>()
        for (event in sorted) {
            val startCol = ChronoUnit.DAYS.between(weekStart, maxOf(event.start, weekStart)).toInt()
            val endCol = ChronoUnit.DAYS.between(weekStart, minOf(event.end, weekEnd)).toInt()
            if (startCol > endCol) continue
            var slot = 0
            while (slot < occupancy.size && (startCol..endCol).any { occupancy[slot][it] }) slot++
            if (slot == occupancy.size) occupancy.add(BooleanArray(7))
            for (col in startCol..endCol) occupancy[slot][col] = true
            if (slot >= MAX_BAR_ROWS) continue
            bars += CalendarBarSegment(
                eventID = event.id,
                categoryID = event.categoryID,
                slot = slot,
                startCol = startCol,
                endCol = endCol,
                roundStart = event.start == weekDays[startCol],
                roundEnd = event.end == weekDays[endCol],
                dimmed = YearMonth.from(weekDays[startCol]) != month && YearMonth.from(weekDays[endCol]) != month,
            )
        }
        val rows = ((bars.maxOfOrNull { it.slot } ?: 0) + 1).coerceIn(1, MAX_BAR_ROWS)
        return CalendarWeekLayout(bars, rows)
    }

    /** 주 행 높이(dp): 날짜 38 + 막대 줄 수 × 17 + 3. */
    fun weekHeightDp(rows: Int): Int = 38 + rows * 17 + 3

    fun eventsOn(day: LocalDate, events: List<CalendarEvent>): List<CalendarEvent> =
        events.filter { day in it.start..it.end }.sortedWith(compareBy<CalendarEvent> { it.start }.thenBy { it.id })

    fun monthHasEvents(month: YearMonth, events: List<CalendarEvent>): Boolean =
        events.any { YearMonth.from(it.start) <= month && YearMonth.from(it.end) >= month }

    /** 이동할 수 있는 달 범위: 일정이 있는 첫 달 ~ 마지막 달. 일정이 없으면 null. */
    fun monthRange(events: List<CalendarEvent>): ClosedRange<YearMonth>? {
        if (events.isEmpty()) return null
        return YearMonth.from(events.minOf { it.start })..YearMonth.from(events.maxOf { it.end })
    }

    fun clampMonth(month: YearMonth, range: ClosedRange<YearMonth>?): YearMonth =
        if (range == null) month else month.coerceIn(range.start, range.endInclusive)

    /** 목록에 보일 일정 (선택일이 있으면 그날에 걸친 일정, 없으면 종료일 ≥ 오늘인 일정 5건). 시작순 → id순. */
    fun panelEvents(events: List<CalendarEvent>, selected: LocalDate?, today: LocalDate): List<CalendarEvent> {
        val order = compareBy<CalendarEvent> { it.start }.thenBy { it.id }
        return if (selected != null) {
            events.filter { selected in it.start..it.end }.sortedWith(order)
        } else {
            events.filter { it.end >= today }.sortedWith(order).take(UPCOMING_LIMIT)
        }
    }

    fun badge(event: CalendarEvent, today: LocalDate): CalendarBadge = when {
        today in event.start..event.end -> CalendarBadge.Ongoing
        event.start > today -> CalendarBadge.Days(ChronoUnit.DAYS.between(today, event.start).toInt())
        else -> CalendarBadge.None
    }

    /** 날짜 열에 쓰는 날짜: 선택일이 있으면 선택일, 없으면 진행 중이면 오늘 · 아니면 시작일. */
    fun dateColumn(event: CalendarEvent, selected: LocalDate?, today: LocalDate): LocalDate = when {
        selected != null -> selected
        today in event.start..event.end -> today
        else -> event.start
    }

    fun panelRows(events: List<CalendarEvent>, selected: LocalDate?, today: LocalDate): List<CalendarPanelRow> {
        var previousDate: LocalDate? = null
        return panelEvents(events, selected, today).map { event ->
            val date = dateColumn(event, selected, today)
            val marker = previousDate
                ?.takeIf { selected == null && YearMonth.from(it) != YearMonth.from(date) }
                ?.let { YearMonth.from(date) }
            val row = CalendarPanelRow(
                event = event,
                dateColumn = date,
                showDate = date != previousDate,
                monthMarker = marker,
                badge = badge(event, today),
                past = event.end < today,
            )
            previousDate = date
            row
        }
    }

    /** 분류 id 오름차순, 같은 id는 처음 나온 이름만. */
    fun categoryItems(events: List<CalendarEvent>): List<CalendarCategoryItem> {
        val names = linkedMapOf<Int, String>()
        for (event in events) names.putIfAbsent(event.categoryID, event.categoryName)
        return names.keys.sorted().map { CalendarCategoryItem(it, names.getValue(it)) }
    }

    /** 칩을 눌렀을 때의 숨김 집합. 마지막으로 보이는 분류는 숨길 수 없다. */
    fun toggledHidden(hidden: Set<Int>, toggling: Int, allIDs: List<Int>): Set<Int> {
        if (toggling in hidden) return hidden - toggling
        if (allIDs.none { it != toggling && it !in hidden }) return hidden
        return hidden + toggling
    }

    fun visibleEvents(events: List<CalendarEvent>, hidden: Set<Int>): List<CalendarEvent> =
        if (hidden.isEmpty()) events else events.filter { it.categoryID !in hidden }

    /** `분류 · M.dd` 또는 `분류 · M.dd – M.dd`. 분류 이름이 비었으면 날짜만. */
    fun metaText(categoryName: String, start: LocalDate, end: LocalDate): String {
        val startText = "${start.monthValue}.${"%02d".format(start.dayOfMonth)}"
        val endText = "${end.monthValue}.${"%02d".format(end.dayOfMonth)}"
        val date = if (start == end) startText else "$startText – $endText"
        return if (categoryName.isEmpty()) date else "$categoryName · $date"
    }
}
