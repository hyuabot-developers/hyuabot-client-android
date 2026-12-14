package app.kobuggi.hyuabot.ui.bus

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BusDisplayLogicTest {
    // 2026-11-30은 월요일.
    private val now = LocalDateTime.of(2026, 11, 30, 14, 0)
    private val spec = BusSectionSpec(1, listOf(10), listOf("A"), destinationStopId = 99)
    private val multiSpec = BusSectionSpec(1, listOf(10, 11), listOf("A", "B"))

    private fun live(
        minutes: Int?,
        stops: Int? = 5,
        seats: Int? = -1,
        realtime: Boolean = true,
        arrivalTime: LocalTime? = null,
        travel: Map<Int, Int> = emptyMap(),
    ) = BusLiveArrival(realtime, stops, seats, minutes, null, arrivalTime, travel)

    private fun rows(
        feed: BusRouteFeed,
        showSecondary: Boolean = true,
        limit: Int = 3,
        holidays: Set<LocalDate> = emptySet(),
        at: LocalDateTime = now,
    ) = BusDisplayLogic.cardRows(spec, listOf(feed), showSecondary, at, holidays, limit)

    @Test
    fun `realtime row reports soon seats and stops`() {
        val feed = BusRouteFeed(10, "A", listOf(live(1, stops = 4, seats = 0), live(9, stops = 1, seats = 12), live(10, seats = -1)), emptyList())
        val result = rows(feed)
        assertTrue(result[0].isSoon)
        assertEquals(BusSeats.Full, result[0].seats)
        assertTrue(result[1].isSoon)
        assertEquals(BusSeats.Available(12), result[1].seats)
        assertFalse(result[2].isSoon)
        assertEquals(BusSeats.Unknown, result[2].seats)
        assertEquals(5, result[2].stopsBefore)
    }

    @Test
    fun `realtime arrival missing stops or seats is dropped`() {
        val feed = BusRouteFeed(10, "A", listOf(live(5, stops = null), live(6, seats = null), live(7)), emptyList())
        assertEquals(listOf(7), rows(feed).map { it.minutes })
    }

    @Test
    fun `timetable arrival becomes a scheduled row with clamped minutes`() {
        val feed = BusRouteFeed(
            10,
            "A",
            listOf(live(null, stops = null, seats = null, realtime = false, arrivalTime = LocalTime.of(14, 25))),
            emptyList(),
        )
        val row = rows(feed).single()
        assertFalse(row.isRealtime)
        assertNull(row.stopsBefore)
        assertEquals(25, row.minutes)
        assertEquals(BusSeats.Unknown, row.seats)
        val past = BusRouteFeed(10, "A", listOf(live(null, null, null, false, LocalTime.of(13, 50))), emptyList())
        assertEquals(0, rows(past).single().minutes)
    }

    @Test
    fun `source priority is realtime then timetable then logs with dedupe`() {
        val arrivals = listOf(
            live(10),
            live(null, null, null, false, LocalTime.of(14, 40)),
            // 실시간과 같은 분의 시간표 행은 실시간만 남는다.
            live(null, null, null, false, LocalTime.of(14, 10)),
        )
        val logs = listOf(
            BusLogEntry(LocalDate.of(2026, 11, 27), LocalTime.of(14, 10)),
            BusLogEntry(LocalDate.of(2026, 11, 27), LocalTime.of(16, 0)),
            BusLogEntry(LocalDate.of(2026, 11, 27), LocalTime.of(13, 0)),
        )
        val result = rows(BusRouteFeed(10, "A", arrivals, logs), limit = 7)
        assertEquals(listOf(10, 40, 120), result.map { it.minutes })
        assertTrue(result[0].isRealtime)
        assertFalse(result[1].isRealtime)
    }

    @Test
    fun `log rows keep at least the dispatch gap from the previous bus`() {
        val arrivals = listOf(live(10))
        val logs = listOf(LocalTime.of(14, 10), LocalTime.of(14, 15), LocalTime.of(14, 20)).map { BusLogEntry(LocalDate.of(2026, 11, 27), it) }
        // 14:10(실시간과 같음) · 14:15 → 5분 차이라 제외 · 14:20 → 10분이라 제외
        val result = rows(BusRouteFeed(10, "A", arrivals, logs, mapOf("weekdays" to 20)), limit = 7)
        assertEquals(listOf(10), result.map { it.minutes })
        val far = logs + BusLogEntry(LocalDate.of(2026, 11, 27), LocalTime.of(14, 45))
        assertEquals(listOf(10, 45), rows(BusRouteFeed(10, "A", arrivals, far, mapOf("weekdays" to 20)), limit = 7).map { it.minutes })
    }

    @Test
    fun `logs from another day type are ignored`() {
        val logs = listOf(BusLogEntry(LocalDate.of(2026, 11, 28), LocalTime.of(15, 0)))
        assertTrue(rows(BusRouteFeed(10, "A", listOf(live(10)), logs), limit = 7).size == 1)
        val sameType = listOf(BusLogEntry(LocalDate.of(2026, 11, 26), LocalTime.of(15, 0)))
        assertEquals(2, rows(BusRouteFeed(10, "A", listOf(live(10)), sameType), limit = 7).size)
    }

    @Test
    fun `holiday makes a weekday log count as sunday`() {
        val monday = LocalDate.of(2026, 11, 30)
        val sundayLog = BusLogEntry(LocalDate.of(2026, 11, 29), LocalTime.of(15, 0))
        assertEquals(1, rows(BusRouteFeed(10, "A", listOf(live(10)), listOf(sundayLog)), limit = 7).size)
        assertEquals(2, rows(BusRouteFeed(10, "A", listOf(live(10)), listOf(sundayLog)), limit = 7, holidays = setOf(monday)).size)
    }

    @Test
    fun `post midnight log rolls to tomorrow`() {
        val late = LocalDateTime.of(2026, 11, 30, 23, 0)
        val logs = listOf(BusLogEntry(LocalDate.of(2026, 11, 26), LocalTime.of(0, 30)))
        val feed = BusRouteFeed(10, "A", listOf(live(10)), logs)
        val result = rows(feed, limit = 7, at = late)
        assertEquals(2, result.size)
        // 00:30은 04시 이전이라 같은 서비스 시간축에서 24:30 → 90분 뒤.
        assertEquals(90, result[1].minutes)
    }

    @Test
    fun `destination arrival uses travel minutes only when enabled`() {
        val feed = BusRouteFeed(10, "A", listOf(live(10, travel = mapOf(99 to 30))), emptyList())
        assertEquals(LocalTime.of(14, 40), rows(feed).single().destinationArrival)
        assertNull(rows(feed, showSecondary = false).single().destinationArrival)
        val none = BusRouteFeed(10, "A", listOf(live(10, travel = mapOf(5 to 30))), emptyList())
        assertNull(rows(none).single().destinationArrival)
    }

    @Test
    fun `multi route cards merge chronologically and dedupe by route minute`() {
        val a = BusRouteFeed(10, "A", listOf(live(12), live(5)), emptyList())
        val b = BusRouteFeed(11, "B", listOf(live(8), live(8)), emptyList())
        val result = BusDisplayLogic.cardRows(multiSpec, listOf(a, b), true, now, emptySet(), 7)
        assertEquals(listOf("A" to 5, "B" to 8, "A" to 12), result.map { it.route to it.minutes })
    }

    @Test
    fun `hero takes the earliest row of each section`() {
        fun row(route: String, minutes: Int) = BusArrivalRow(route, 10, true, 3, minutes, false, BusSeats.Unknown, null)
        val cards = listOf(
            BusCardModel(BusSectionSpec(1, listOf(10), listOf("A")), listOf(row("A", 3), row("A", 6))),
            BusCardModel(BusSectionSpec(2, listOf(10), listOf("A")), listOf(row("A", 4))),
            BusCardModel(BusSectionSpec(2, listOf(11), listOf("B")), listOf(row("B", 5))),
        )
        val hero = BusDisplayLogic.heroEntries(cards)
        assertEquals(listOf(1 to 3, 2 to 4), hero.map { it.stopId to it.row.minutes })
        assertTrue(BusDisplayLogic.heroEntries(listOf(BusCardModel(spec, emptyList()))).isEmpty())
    }

    @Test
    fun `row limit and red routes`() {
        assertEquals(7, BusDisplayLogic.rowLimit(BusTab.Suwon))
        assertEquals(3, BusDisplayLogic.rowLimit(BusTab.City))
        assertTrue(BusDisplayLogic.isRedRoute("3102"))
        assertFalse(BusDisplayLogic.isRedRoute("10-1"))
        assertTrue(BusDisplayLogic.isOriginStop(216000379, "3102"))
        assertFalse(BusDisplayLogic.isOriginStop(216000379, "10-1"))
        assertTrue(BusDisplayLogic.isOriginStop(213000487, "50"))
    }

    // region 시간표

    private fun item(route: String, weekday: String, hour: Int, minute: Int) =
        BusTimetableItem(route, weekday, LocalTime.of(hour, minute))

    @Test
    fun `day tabs merge weekends only when every route is identical`() {
        val same = listOf("weekdays", "saturday", "sunday").map { item("A", it, 9, 0) }
        assertEquals(listOf(BusTimetableDay.Weekdays, BusTimetableDay.Weekends), BusDisplayLogic.dayTabs(same))
        val different = same + item("A", "weekdays", 10, 0)
        assertEquals(3, BusDisplayLogic.dayTabs(different).size)
        assertEquals(3, BusDisplayLogic.dayTabs(emptyList()).size)
    }

    @Test
    fun `today tab follows the 04 00 service day and holidays`() {
        val tabs3 = listOf(BusTimetableDay.Weekdays, BusTimetableDay.Saturday, BusTimetableDay.Sunday)
        val tabs2 = listOf(BusTimetableDay.Weekdays, BusTimetableDay.Weekends)
        val sunday1am = LocalDateTime.of(2026, 11, 29, 1, 0)
        assertEquals(BusTimetableDay.Saturday, BusDisplayLogic.today(sunday1am, tabs3))
        assertEquals(BusTimetableDay.Weekends, BusDisplayLogic.today(sunday1am, tabs2))
        assertEquals(BusTimetableDay.Sunday, BusDisplayLogic.today(LocalDateTime.of(2026, 11, 29, 5, 0), tabs3))
        assertEquals(BusTimetableDay.Weekdays, BusDisplayLogic.today(now, tabs3))
        assertEquals(BusTimetableDay.Sunday, BusDisplayLogic.today(now, tabs3, setOf(LocalDate.of(2026, 11, 30))))
    }

    @Test
    fun `entries sort by service minutes and drop post midnight`() {
        val items = listOf(item("B", "weekdays", 9, 0), item("A", "weekdays", 9, 0), item("A", "weekdays", 0, 45), item("A", "weekdays", 23, 45), item("A", "saturday", 8, 0))
        val entries = BusDisplayLogic.entries(items, BusTimetableDay.Weekdays, null)
        assertEquals(listOf("A", "B", "A"), entries.map { it.route })
        assertEquals(listOf(540, 540, 1425), entries.map { it.minutes })
        assertTrue(entries.first().isFirst && entries.last().isLast)
        assertEquals(LocalTime.of(23, 45), entries.last().time)
        assertEquals(1, BusDisplayLogic.entries(items, BusTimetableDay.Weekdays, "B").size)
        assertEquals(1, BusDisplayLogic.entries(items, BusTimetableDay.Weekends, null).size)
    }

    @Test
    fun `layout folds past rows keeping one and groups hours`() {
        val entries = listOf(8 * 60, 9 * 60, 9 * 60 + 30, 14 * 60 + 10, 14 * 60 + 40, 24 * 60 + 45).mapIndexed { index, minutes ->
            BusTimetableEntry("A", minutes, index == 0, index == 5)
        }
        val folded = BusDisplayLogic.layout(entries, isToday = true, nowMinutes = 14 * 60, expanded = false)
        assertEquals(2, folded.hiddenPastCount)
        assertEquals(listOf(9, 14, 24), folded.groups.map { it.hour })
        assertEquals(BusTimetableState.Past, folded.groups[0].rows[0].state)
        assertEquals(BusTimetableState.Next(10), folded.groups[1].rows[0].state)
        assertEquals(BusTimetableState.Upcoming, folded.groups[1].rows[1].state)
        val expanded = BusDisplayLogic.layout(entries, isToday = true, nowMinutes = 14 * 60, expanded = true)
        assertEquals(0, expanded.hiddenPastCount)
        assertEquals(8, expanded.groups.first().hour)
        val other = BusDisplayLogic.layout(entries, isToday = false, nowMinutes = 14 * 60, expanded = false)
        assertEquals(0, other.hiddenPastCount)
        assertTrue(other.groups.flatMap { it.rows }.all { it.state == BusTimetableState.Upcoming })
    }

    @Test
    fun `layout with no next bus hides all but the last entry`() {
        val entries = listOf(600, 700, 800).mapIndexed { i, m -> BusTimetableEntry("A", m, i == 0, i == 2) }
        val layout = BusDisplayLogic.layout(entries, isToday = true, nowMinutes = 23 * 60, expanded = false)
        assertEquals(2, layout.hiddenPastCount)
        assertEquals(1, layout.groups.flatMap { it.rows }.size)
    }

    // endregion

    // region 출발 기록

    @Test
    fun `departure log folds records older than an hour and marks the next one`() {
        val times = listOf(LocalTime.of(8, 0), LocalTime.of(12, 30), LocalTime.of(13, 30), LocalTime.of(14, 10), LocalTime.of(0, 20))
        val layout = BusDisplayLogic.departureLogs(listOf(times, emptyList(), listOf(LocalTime.of(5, 0))), 14 * 60, expanded = false)
        assertEquals(3, layout.hiddenPastCount)
        assertEquals(listOf("13:30", "14:10", "00:20"), layout.columns[0].map { it.time })
        assertEquals(listOf(true, false, false), layout.columns[0].map { it.isPast })
        assertEquals(listOf(false, true, false), layout.columns[0].map { it.isNext })
        assertTrue(layout.columns[1].isEmpty())
        val all = BusDisplayLogic.departureLogs(listOf(times), 14 * 60, expanded = true)
        assertEquals(0, all.hiddenPastCount)
        assertEquals(5, all.columns[0].size)
    }

    @Test
    fun `log column dates are 7 2 and 1 days ago`() {
        assertEquals(
            listOf(LocalDate.of(2026, 11, 23), LocalDate.of(2026, 11, 28), LocalDate.of(2026, 11, 29)),
            BusDisplayLogic.logColumnDates(LocalDate.of(2026, 11, 30)),
        )
    }

    // endregion

    // region 기록 날짜

    @Test
    fun `log request dates pair each day with the next after 04 00`() {
        val dates = BusDisplayLogic.logRequestDates(now, count = 2)
        assertEquals(
            listOf(LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 1), LocalDate.of(2026, 11, 27), LocalDate.of(2026, 11, 28)),
            dates,
        )
    }

    @Test
    fun `log request dates before 04 00 use the previous service day and dedupe`() {
        val dates = BusDisplayLogic.logRequestDates(LocalDateTime.of(2026, 11, 30, 2, 0), count = 2)
        assertEquals(dates.distinct(), dates)
        assertTrue(LocalDate.of(2026, 11, 30) in dates)
        assertTrue(LocalDate.of(2026, 11, 28) !in dates || dates.size == 4)
    }

    @Test
    fun `recent dates skip other day types and honour holidays`() {
        val friday = LocalDate.of(2026, 11, 27)
        assertEquals(
            listOf(LocalDate.of(2026, 11, 28), LocalDate.of(2026, 11, 21)),
            BusDisplayLogic.recentDates(BusDayType.Saturday, friday.plusDays(1), 2),
        )
        assertEquals(
            listOf(LocalDate.of(2026, 11, 27)),
            BusDisplayLogic.recentDates(BusDayType.Sunday, friday, 1, setOf(friday)),
        )
        assertTrue(BusDisplayLogic.recentDates(BusDayType.Weekdays, friday, 0).isEmpty())
    }

    @Test
    fun `estimated arrival prefers arrival time then realtime minutes`() {
        assertEquals(LocalTime.of(9, 0), BusDisplayLogic.estimatedArrival(live(3, arrivalTime = LocalTime.of(9, 0)), now))
        assertEquals(LocalTime.of(14, 3), BusDisplayLogic.estimatedArrival(live(3), now))
        assertNull(BusDisplayLogic.estimatedArrival(live(3, realtime = false), now))
    }

    // endregion

    @Test
    fun routeKindMapsKnownCodesAndRejectsUnknown() {
        assertEquals(BusRouteKind.ExpressSeat, BusRouteKind.fromCode("11"))
        assertEquals(BusRouteKind.Seat, BusRouteKind.fromCode("12"))
        assertEquals(BusRouteKind.General, BusRouteKind.fromCode("13"))
        assertEquals(BusRouteKind.MetropolitanExpress, BusRouteKind.fromCode("14"))
        assertEquals(BusRouteKind.Ttabok, BusRouteKind.fromCode("15"))
        assertEquals(BusRouteKind.GyeonggiCircular, BusRouteKind.fromCode("16"))
        assertEquals(BusRouteKind.Village, BusRouteKind.fromCode(" 30 "))
        assertNull(BusRouteKind.fromCode("99"))
        assertNull(BusRouteKind.fromCode(""))
    }

    @Test
    fun routeCompanyTrimsAndDropsBlankNames() {
        assertEquals(BusRouteCompany("경원여객", "031-492-2260"), busRouteCompanyOf(" 경원여객 ", " 031-492-2260 "))
        assertEquals(BusRouteCompany("경원여객", ""), busRouteCompanyOf("경원여객", "   "))
        assertNull(busRouteCompanyOf("  ", "031-492-2260"))
        assertNull(busRouteCompanyOf("", ""))
    }

    @Test
    fun routeTypeFallsBackToServerNameOnlyForUnknownCodes() {
        assertNull(busRouteTypeFallbackName("11", "직행좌석형시내버스"))
        assertEquals("좌석형시외버스", busRouteTypeFallbackName("42", " 좌석형시외버스 "))
        assertNull(busRouteTypeFallbackName("42", "  "))
        assertNull(busRouteTypeFallbackName("", ""))
    }
}
