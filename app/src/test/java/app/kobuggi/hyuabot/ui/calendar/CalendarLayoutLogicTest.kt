package app.kobuggi.hyuabot.ui.calendar

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalendarLayoutLogicTest {
    private val month = YearMonth.of(2026, 11)
    private val week = List(7) { LocalDate.of(2026, 11, 22).plusDays(it.toLong()) }

    private fun d(text: String) = LocalDate.parse(text)

    private fun event(id: Int, start: String, end: String, category: Int = 1, name: String = "학사") =
        CalendarEvent(id, "일정$id", d(start), d(end), category, name)

    @Test
    fun monthWeeksStartOnFirstDayAndCoverMonth() {
        val sunday = CalendarLayoutLogic.monthWeeks(month, DayOfWeek.SUNDAY)
        assertEquals(5, sunday.size)
        assertEquals(d("2026-11-01"), sunday.first().first())
        assertEquals(d("2026-12-05"), sunday.last().last())
        val monday = CalendarLayoutLogic.monthWeeks(month, DayOfWeek.MONDAY)
        assertEquals(d("2026-10-26"), monday.first().first())
        assertEquals(6, monday.size)
        assertEquals(4, CalendarLayoutLogic.monthWeeks(YearMonth.of(2026, 2), DayOfWeek.SUNDAY).size)
    }

    @Test
    fun weekLayoutSingleEvent() {
        val layout = CalendarLayoutLogic.weekLayout(week, month, listOf(event(1, "2026-11-24", "2026-11-26")))
        assertEquals(
            listOf(CalendarBarSegment(1, 1, 0, 2, 4, roundStart = true, roundEnd = true, dimmed = false)),
            layout.bars,
        )
        assertEquals(1, layout.rows)
    }

    @Test
    fun weekLayoutEmptyWeekHasOneRowAndWrongSizeIsEmpty() {
        assertEquals(CalendarWeekLayout(emptyList(), 1), CalendarLayoutLogic.weekLayout(week, month, emptyList()))
        assertEquals(CalendarWeekLayout(emptyList(), 1), CalendarLayoutLogic.weekLayout(week.take(3), month, listOf(event(1, "2026-11-22", "2026-11-23"))))
    }

    @Test
    fun weekLayoutContinuesAcrossWeeks() {
        val layout = CalendarLayoutLogic.weekLayout(week, month, listOf(event(1, "2026-11-20", "2026-11-30")))
        val bar = layout.bars.single()
        assertEquals(0, bar.startCol)
        assertEquals(6, bar.endCol)
        assertFalse(bar.roundStart)
        assertFalse(bar.roundEnd)
        val previous = CalendarLayoutLogic.weekLayout(week, month, listOf(event(1, "2026-11-20", "2026-11-23"))).bars.single()
        assertFalse(previous.roundStart)
        assertTrue(previous.roundEnd)
        assertEquals(1, previous.endCol)
    }

    @Test
    fun weekLayoutOrdersByStartThenLongerFirstThenId() {
        val layout = CalendarLayoutLogic.weekLayout(
            week,
            month,
            listOf(event(3, "2026-11-23", "2026-11-23"), event(2, "2026-11-23", "2026-11-25"), event(1, "2026-11-23", "2026-11-25")),
        )
        assertEquals(listOf(1, 2, 3), layout.bars.sortedBy { it.slot }.map { it.eventID })
        assertEquals(3, layout.rows)
    }

    @Test
    fun weekLayoutDropsRowsBeyondThree() {
        val events = listOf(
            event(1, "2026-11-22", "2026-11-23"),
            event(2, "2026-11-24", "2026-11-25"),
            event(3, "2026-11-22", "2026-11-28"),
            event(4, "2026-11-22", "2026-11-28"),
            event(5, "2026-11-22", "2026-11-28"),
        )
        val layout = CalendarLayoutLogic.weekLayout(week, month, events)
        // 4번째 이후 줄(slot 3)은 그리지 않는다.
        assertTrue(layout.bars.all { it.slot < 3 })
        assertEquals(3, layout.rows)
        assertEquals(listOf(3, 4, 5), layout.bars.sortedBy { it.slot }.map { it.eventID })
    }

    @Test
    fun weekLayoutDimsOnlyWhenBothEndsAreOutsideMonth() {
        val days = List(7) { LocalDate.of(2026, 10, 25).plusDays(it.toLong()) }
        val outside = CalendarLayoutLogic.weekLayout(days, month, listOf(event(1, "2026-10-26", "2026-10-27"))).bars.single()
        assertTrue(outside.dimmed)
        val mixed = CalendarLayoutLogic.weekLayout(days, month, listOf(event(1, "2026-10-30", "2026-10-31"))).bars.single()
        assertTrue(mixed.dimmed)
        val edge = List(7) { LocalDate.of(2026, 10, 28).plusDays(it.toLong()) }
        val crossing = CalendarLayoutLogic.weekLayout(edge, month, listOf(event(1, "2026-10-30", "2026-11-02"))).bars.single()
        assertFalse(crossing.dimmed)
    }

    @Test
    fun weekHeightFollowsRows() {
        assertEquals(58, CalendarLayoutLogic.weekHeightDp(1))
        assertEquals(75, CalendarLayoutLogic.weekHeightDp(2))
        assertEquals(92, CalendarLayoutLogic.weekHeightDp(3))
    }

    @Test
    fun eventsOnAndMonthHasEvents() {
        val events = listOf(event(2, "2026-11-24", "2026-11-26"), event(1, "2026-11-24", "2026-11-24"), event(3, "2026-12-01", "2026-12-02"))
        assertEquals(listOf(1, 2), CalendarLayoutLogic.eventsOn(d("2026-11-24"), events).map { it.id })
        assertTrue(CalendarLayoutLogic.eventsOn(d("2026-11-30"), events).isEmpty())
        assertTrue(CalendarLayoutLogic.monthHasEvents(month, events))
        assertFalse(CalendarLayoutLogic.monthHasEvents(YearMonth.of(2026, 9), events))
        assertTrue(CalendarLayoutLogic.monthHasEvents(YearMonth.of(2026, 10), listOf(event(9, "2026-10-31", "2026-11-01"))))
    }

    @Test
    fun monthRangeAndClamp() {
        assertNull(CalendarLayoutLogic.monthRange(emptyList()))
        val range = CalendarLayoutLogic.monthRange(listOf(event(1, "2026-09-01", "2026-09-02"), event(2, "2026-12-30", "2027-01-03")))!!
        assertEquals(YearMonth.of(2026, 9), range.start)
        assertEquals(YearMonth.of(2027, 1), range.endInclusive)
        assertEquals(YearMonth.of(2026, 9), CalendarLayoutLogic.clampMonth(YearMonth.of(2026, 3), range))
        assertEquals(YearMonth.of(2027, 1), CalendarLayoutLogic.clampMonth(YearMonth.of(2028, 3), range))
        assertEquals(month, CalendarLayoutLogic.clampMonth(month, range))
        assertEquals(month, CalendarLayoutLogic.clampMonth(month, null))
    }

    @Test
    fun panelEventsForSelectedDayAndUpcoming() {
        val events = listOf(event(3, "2026-11-03", "2026-11-05"), event(1, "2026-11-01", "2026-11-04")) +
            listOf(
                event(4, "2026-11-06", "2026-11-10"), event(5, "2026-11-07", "2026-11-11"), event(6, "2026-11-08", "2026-11-12"),
                event(7, "2026-11-09", "2026-11-13"), event(8, "2026-11-10", "2026-11-14"),
            )
        assertEquals(listOf(1, 3), CalendarLayoutLogic.panelEvents(events, d("2026-11-03"), d("2026-11-01")).map { it.id })
        val upcoming = CalendarLayoutLogic.panelEvents(events, null, d("2026-11-01"))
        assertEquals(CalendarLayoutLogic.UPCOMING_LIMIT, upcoming.size)
        assertEquals(listOf(1, 3, 4, 5, 6), upcoming.map { it.id })
        // 지난 일정은 선택 없을 때 제외된다.
        assertEquals(listOf(4, 5, 6, 7, 8), CalendarLayoutLogic.panelEvents(events, null, d("2026-11-06")).map { it.id })
    }

    @Test
    fun badgeAndDateColumn() {
        val today = d("2026-11-20")
        val ongoing = event(1, "2026-11-18", "2026-11-22")
        val soon = event(2, "2026-11-23", "2026-11-25")
        val past = event(3, "2026-11-01", "2026-11-02")
        assertEquals(CalendarBadge.Ongoing, CalendarLayoutLogic.badge(ongoing, today))
        assertEquals(CalendarBadge.Days(3), CalendarLayoutLogic.badge(soon, today))
        assertEquals(CalendarBadge.Days(40), CalendarLayoutLogic.badge(event(4, "2026-12-30", "2026-12-31"), today))
        assertEquals(CalendarBadge.None, CalendarLayoutLogic.badge(past, today))
        assertEquals(today, CalendarLayoutLogic.dateColumn(ongoing, null, today))
        assertEquals(d("2026-11-23"), CalendarLayoutLogic.dateColumn(soon, null, today))
        assertEquals(d("2026-11-21"), CalendarLayoutLogic.dateColumn(soon, d("2026-11-21"), today))
    }

    @Test
    fun panelRowsGroupDatesMarkMonthsAndFlagPast() {
        val today = d("2026-11-20")
        val events = listOf(
            event(1, "2026-11-23", "2026-11-25"),
            event(2, "2026-11-23", "2026-11-23"),
            event(3, "2026-12-02", "2026-12-03"),
            event(4, "2026-11-10", "2026-11-21"),
        )
        val rows = CalendarLayoutLogic.panelRows(events, null, today)
        assertEquals(listOf(4, 1, 2, 3), rows.map { it.event.id })
        assertEquals(listOf(true, true, false, true), rows.map { it.showDate })
        assertEquals(listOf(null, null, null, YearMonth.of(2026, 12)), rows.map { it.monthMarker })
        assertTrue(rows.none { it.past })
        val selected = CalendarLayoutLogic.panelRows(events, d("2026-11-12"), today)
        assertEquals(listOf(4), selected.map { it.event.id })
        assertTrue(selected.single().past.not())
        val pastSelected = CalendarLayoutLogic.panelRows(events, d("2026-11-10"), d("2026-11-30"))
        assertTrue(pastSelected.single().past)
        assertNull(pastSelected.single().monthMarker)
    }

    @Test
    fun categoryItemsSortAndDeduplicate() {
        val events = listOf(
            event(1, "2026-11-01", "2026-11-01", 3, "셋"),
            event(2, "2026-11-01", "2026-11-01", 1, "하나"),
            event(3, "2026-11-01", "2026-11-01", 3, "중복"),
        )
        assertEquals(listOf(CalendarCategoryItem(1, "하나"), CalendarCategoryItem(3, "셋")), CalendarLayoutLogic.categoryItems(events))
    }

    @Test
    fun toggledHiddenKeepsLastVisible() {
        assertEquals(setOf(1), CalendarLayoutLogic.toggledHidden(emptySet(), 1, listOf(1, 2)))
        assertEquals(emptySet<Int>(), CalendarLayoutLogic.toggledHidden(setOf(1), 1, listOf(1, 2)))
        assertEquals(setOf(1), CalendarLayoutLogic.toggledHidden(setOf(1), 2, listOf(1, 2)))
        assertEquals(emptySet<Int>(), CalendarLayoutLogic.toggledHidden(emptySet(), 1, listOf(1)))
    }

    @Test
    fun visibleEventsFiltersHiddenCategories() {
        val events = listOf(event(1, "2026-11-01", "2026-11-01", 1), event(2, "2026-11-01", "2026-11-01", 2))
        assertEquals(events, CalendarLayoutLogic.visibleEvents(events, emptySet()))
        assertEquals(listOf(2), CalendarLayoutLogic.visibleEvents(events, setOf(1)).map { it.id })
    }

    @Test
    fun metaText() {
        assertEquals("학사 · 11.24", CalendarLayoutLogic.metaText("학사", d("2026-11-24"), d("2026-11-24")))
        assertEquals("학사 · 11.23 – 11.27", CalendarLayoutLogic.metaText("학사", d("2026-11-23"), d("2026-11-27")))
        assertEquals("12.01", CalendarLayoutLogic.metaText("", d("2026-12-01"), d("2026-12-01")))
    }

    @Test
    fun colorIndexWrapsAndParseDateReadsFirstTenChars() {
        assertEquals(0, CalendarLayoutLogic.colorIndex(8))
        assertEquals(1, CalendarLayoutLogic.colorIndex(1))
        assertEquals(7, CalendarLayoutLogic.colorIndex(-1))
        assertEquals(d("2026-11-24"), CalendarLayoutLogic.parseDate("2026-11-24 00:00:00"))
        assertEquals(CalendarLayoutLogic.ZONE.id, "Asia/Seoul")
        assertEquals(CalendarLayoutLogic.ZONE, java.time.ZoneId.of("Asia/Seoul"))
        assertTrue(CalendarLayoutLogic.today().year >= 2026)
    }
}
