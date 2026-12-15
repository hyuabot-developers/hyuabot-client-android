package app.kobuggi.hyuabot.ui.subway

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubwayLogicTest {
    private fun arrival(
        terminalId: String = "K409",
        name: String = "당고개",
        minutes: Int = 5,
        realtime: Boolean = true,
        status: Int? = null,
        location: String? = null,
        origin: String? = null,
        last: Boolean = false,
        train: String? = null,
    ) = SubwayArrival(terminalId, name, origin, minutes, realtime, last, status, location, trainNumber = train)

    @Test
    fun `soon needs a live train that is departing or within a minute`() {
        assertTrue(SubwayDisplayLogic.isSoon(arrival(minutes = 1)))
        assertTrue(SubwayDisplayLogic.isSoon(arrival(minutes = 9, status = 3)))
        assertFalse(SubwayDisplayLogic.isSoon(arrival(minutes = 2, status = 1)))
        assertFalse(SubwayDisplayLogic.isSoon(arrival(minutes = 0, realtime = false)))
    }

    @Test
    fun `position text rejects missing values and maps statuses`() {
        assertNull(SubwayDisplayLogic.position(null, 1))
        assertNull(SubwayDisplayLogic.position("", 1))
        assertNull(SubwayDisplayLogic.position("중앙", null))
        assertNull(SubwayDisplayLogic.position("중앙", 9))
        assertEquals(SubwayPositionKind.Entering, SubwayDisplayLogic.position("중앙", 0)?.kind)
        assertEquals(SubwayPositionKind.Arrived, SubwayDisplayLogic.position("중앙", 1)?.kind)
        assertEquals(SubwayPositionKind.Departed, SubwayDisplayLogic.position("중앙", 2)?.kind)
        assertEquals(SubwayPositionKind.Departed, SubwayDisplayLogic.position("중앙", 3)?.kind)
    }

    @Test
    fun `scheduled rows never show a position`() {
        val row = SubwayDisplayLogic.arrivalRow(arrival(realtime = false, status = 1, location = "중앙"))
        assertNull(row.position)
        assertFalse(row.isRealtime)
    }

    @Test
    fun `direction rows keep server order and cap at four`() {
        val rows = SubwayDisplayLogic.directionRows((1..6).map { arrival(minutes = 30 - it) })
        assertEquals(listOf(29, 28, 27, 26), rows.map { it.minutes })
    }

    @Test
    fun `service day before four am belongs to the previous day`() {
        // 2026-11-30 is a Monday.
        val monday = LocalDate.of(2026, 11, 30)
        assertEquals(SubwayDayType.Weekdays, SubwayDayType.serviceDay(LocalDateTime.of(monday, LocalTime.of(10, 0))))
        // Saturday 02:00 is still Friday's timetable; Monday 02:00 is Sunday's.
        assertEquals(SubwayDayType.Weekdays, SubwayDayType.serviceDay(LocalDateTime.of(monday.plusDays(5), LocalTime.of(2, 0))))
        assertEquals(SubwayDayType.Weekends, SubwayDayType.serviceDay(LocalDateTime.of(monday, LocalTime.of(2, 0))))
        assertEquals(SubwayDayType.Weekends, SubwayDayType.of(monday.plusDays(5)))
    }

    @Test
    fun `departures sort by service minutes and mark first and last`() {
        val list = SubwayDisplayLogic.departures(
            listOf(LocalTime.of(0, 10) to "c", LocalTime.of(5, 0) to "a", LocalTime.of(23, 30) to "b"),
            SubwayLine.Line4,
        )
        assertEquals(listOf("a", "b", "c"), list.map { it.terminalName })
        assertEquals(24 * 60 + 10, list.last().minutes)
        assertTrue(list.first().isFirst)
        assertTrue(list.last().isLast)
        assertFalse(list[1].isFirst || list[1].isLast)
    }

    @Test
    fun `merged timetable marks only the overall first and last`() {
        val line4 = SubwayDisplayLogic.departures(listOf(LocalTime.of(6, 0) to "x", LocalTime.of(9, 0) to "y"), SubwayLine.Line4)
        val suin = SubwayDisplayLogic.departures(listOf(LocalTime.of(5, 0) to "p", LocalTime.of(10, 0) to "q"), SubwayLine.Suin)
        val merged = SubwayDisplayLogic.merged(listOf(line4, suin))
        assertEquals(listOf("p", "x", "y", "q"), merged.map { it.terminalName })
        assertEquals(listOf(true, false, false, false), merged.map { it.isFirst })
        assertEquals(listOf(false, false, false, true), merged.map { it.isLast })
    }

    private fun day(vararg times: Pair<Int, Int>) = SubwayDisplayLogic.departures(
        times.map { LocalTime.of(it.first, it.second) to "t" },
        SubwayLine.Line4,
    )

    @Test
    fun `layout hides past trains before the next one and groups by hour`() {
        val list = day(13 to 40, 14 to 5, 14 to 20, 15 to 0)
        val now = SubwayDisplayLogic.nowMinutes(LocalDateTime.of(2026, 11, 30, 14, 2))
        val folded = SubwayDisplayLogic.timetableLayout(list, now, expanded = false)
        assertEquals(1, folded.hiddenPastCount)
        assertEquals(listOf(14, 15), folded.blocks.map { it.hour })
        assertTrue(folded.blocks[0].cells[0].isNext)
        assertEquals(3, folded.blocks[0].cells[0].minutesUntil)

        val expanded = SubwayDisplayLogic.timetableLayout(list, now, expanded = true)
        assertEquals(0, expanded.hiddenPastCount)
        assertTrue(expanded.blocks[0].cells[0].isPast)
    }

    @Test
    fun `layout on another day has no next train and hides nothing`() {
        val layout = SubwayDisplayLogic.timetableLayout(day(13 to 40, 14 to 5), nowMinutes = null, expanded = false)
        assertEquals(0, layout.hiddenPastCount)
        assertTrue(layout.blocks.flatMap { it.cells }.none { it.isNext || it.isPast })
    }

    @Test
    fun `layout with no train left hides all but the last and has no next`() {
        val list = day(21 to 0, 22 to 0, 23 to 0)
        val now = SubwayDisplayLogic.nowMinutes(LocalDateTime.of(2026, 11, 30, 23, 40))
        val layout = SubwayDisplayLogic.timetableLayout(list, now, expanded = false)
        assertEquals(2, layout.hiddenPastCount)
        assertEquals(1, layout.blocks.flatMap { it.cells }.size)
        assertTrue(layout.blocks.flatMap { it.cells }.none { it.isNext })
    }

    @Test
    fun `after midnight trains land in blocks of 24 and later`() {
        val layout = SubwayDisplayLogic.timetableLayout(day(23 to 50, 0 to 6), nowMinutes = null, expanded = false)
        assertEquals(listOf(23, 24), layout.blocks.map { it.hour })
        assertTrue(SubwayDisplayLogic.isAfterMidnight(24))
        assertEquals(6, layout.blocks[1].cells[0].minute)
        assertEquals(0, layout.blocks[1].cells[0].hour % 24)
    }

    // ───────────────────────── 환승 ─────────────────────────

    @Test
    fun `to hanyang uses live direct trains and the first line 4 departure at oido`() {
        val oido = listOf(
            arrival("K251", "한대앞", 10),
            arrival("K258", "오이도", 6),
            arrival("K255", "고색", 7),
            arrival("K258", "오이도", 5, realtime = false),
        )
        val line4 = listOf(4, 7, 8).map { arrival("K409", "당고개", it) }
        val routes = SubwayTransferLogic.toHanyang(oido, line4)
        // 버퍼 0분: 6분 도착 → 7분 출발 4호선.
        assertEquals(listOf(6, 10), routes.map { it.first.minutes })
        assertEquals(7, routes[0].second?.minutes)
        assertEquals(1, routes[0].waitMinutes)
        assertNull(routes[1].second)
    }

    @Test
    fun `to hanyang allows a same minute transfer at oido`() {
        val routes = SubwayTransferLogic.toHanyang(listOf(arrival("K258", "오이도", 6)), listOf(arrival("K409", "당고개", 6)))
        assertEquals(0, routes.single().waitMinutes)
    }

    @Test
    fun `to hanyang drops an oido train without a line 4 departure`() {
        val routes = SubwayTransferLogic.toHanyang(listOf(arrival("K258", "오이도", 6)), listOf(arrival("K409", "당고개", 5)))
        assertTrue(routes.isEmpty())
    }

    @Test
    fun `to hanyang drops a transfer that a scheduled direct train beats`() {
        val oido = listOf(
            arrival("K258", "오이도", 3),
            arrival("K209", "왕십리", 10, realtime = false),
        )
        val routes = SubwayTransferLogic.toHanyang(oido, listOf(arrival("K409", "당고개", 12)))
        assertTrue(routes.isEmpty())
    }

    @Test
    fun `to hanyang does not count trains starting at oido as direct`() {
        val oido = listOf(
            arrival("K258", "오이도", 3),
            arrival("K209", "왕십리", 5, realtime = false, origin = "K258"),
        )
        val routes = SubwayTransferLogic.toHanyang(oido, listOf(arrival("K409", "당고개", 8)))
        assertEquals(listOf(3), routes.map { it.first.minutes })
        assertEquals(8, routes.single().second?.minutes)
    }

    @Test
    fun `to hanyang keeps only the latest take for one line 4 departure`() {
        val oido = listOf(arrival("K258", "오이도", 2), arrival("K258", "오이도", 5))
        val routes = SubwayTransferLogic.toHanyang(oido, listOf(arrival("K409", "당고개", 9)))
        assertEquals(listOf(5), routes.map { it.first.minutes })
        assertEquals(4, routes.single().waitMinutes)
    }

    @Test
    fun `to hanyang drops a transfer when a direct train is at oido in the same minute`() {
        val oido = listOf(arrival("K258", "오이도", 6), arrival("K209", "왕십리", 6))
        val routes = SubwayTransferLogic.toHanyang(oido, listOf(arrival("K409", "당고개", 9)))
        assertEquals(listOf(6), routes.map { it.first.minutes })
        assertNull(routes.single().second)
    }

    @Test
    fun `to hanyang shows the train position only on the first leg`() {
        val routes = SubwayTransferLogic.toHanyang(listOf(arrival("K251", "한대앞", 3, status = 2, location = "달월")), emptyList())
        assertEquals(SubwayPositionKind.Departed, routes.single().first.position?.kind)
    }

    @Test
    fun `to incheon pairs an oido departure after the ride and waits from the oido arrival`() {
        val line4Down = listOf(arrival("K456", "오이도", 1), arrival("K456", "오이도", 13))
        val suinDown = listOf(arrival("K272", "인천", 9))
        val oidoDown = listOf(arrival("K272", "인천", 25, origin = "K258"), arrival("K272", "인천", 40, origin = "K258"))
        val routes = SubwayTransferLogic.toIncheon(line4Down, suinDown, oidoDown)
        // 1분 열차: 오이도 20분 도착 → 25분 출발(다음 직통 9분은 오이도 28분). 13분 열차: 32분 도착 → 40분 출발.
        assertEquals(listOf(1, 9, 13), routes.map { it.first.minutes })
        assertEquals(5, routes[0].waitMinutes)
        assertEquals(8, routes[2].waitMinutes)
        assertNull(routes[1].second)
        assertEquals(SubwayRouteLine.Line4, routes[0].first.line)
        assertEquals(SubwayRouteLine.Suin, routes[0].second?.line)
    }

    @Test
    fun `to incheon drops a transfer that leaves oido after the next direct train`() {
        val routes = SubwayTransferLogic.toIncheon(
            campusLine4Down = listOf(arrival("K456", "오이도", 1)),
            campusSuinDown = listOf(arrival("K272", "인천", 9)),
            oidoSuinDown = listOf(arrival("K272", "인천", 28, origin = "K258")),
        )
        assertEquals(listOf(9), routes.map { it.first.minutes })
    }

    @Test
    fun `to incheon compares with scheduled direct trains but lists only live ones`() {
        val routes = SubwayTransferLogic.toIncheon(
            campusLine4Down = listOf(arrival("K456", "오이도", 1)),
            campusSuinDown = listOf(arrival("K272", "인천", 9, realtime = false)),
            oidoSuinDown = listOf(arrival("K272", "인천", 30, origin = "K258")),
        )
        assertTrue(routes.isEmpty())
    }

    @Test
    fun `to incheon uses a live oido train even without an origin`() {
        val routes = SubwayTransferLogic.toIncheon(
            campusLine4Down = listOf(arrival("K456", "오이도", 1)),
            campusSuinDown = emptyList(),
            oidoSuinDown = listOf(arrival("K258", "오이도", 21), arrival("K272", "인천", 22)),
        )
        assertEquals(22, routes.single().second?.minutes)
        assertEquals(2, routes.single().waitMinutes)
    }

    @Test
    fun `to incheon skips the direct train itself as the second leg`() {
        val routes = SubwayTransferLogic.toIncheon(
            campusLine4Down = listOf(arrival("K456", "오이도", 1)),
            campusSuinDown = listOf(arrival("K272", "인천", 3, train = "6001")),
            oidoSuinDown = listOf(arrival("K272", "인천", 21, train = "6001"), arrival("K272", "인천", 24, origin = "K258")),
        )
        // 3분 직통은 오이도 22분이라 24분 출발 환승이 더 늦어 버린다. 직통 열차 자체(시각이 21분으로 잡혀도)는 둘째 열차로 쓰지 않는다.
        assertEquals(listOf(3), routes.map { it.first.minutes })
    }

    @Test
    fun `to incheon never pairs a scheduled through train as the second leg`() {
        val routes = SubwayTransferLogic.toIncheon(
            campusLine4Down = listOf(arrival("K456", "오이도", 1)),
            campusSuinDown = listOf(arrival("K272", "인천", 3)),
            oidoSuinDown = listOf(arrival("K272", "인천", 20, realtime = false, origin = "K210")),
        )
        assertEquals(listOf(3), routes.map { it.first.minutes })
    }

    @Test
    fun `to incheon keeps only the latest line 4 train for one oido departure`() {
        val routes = SubwayTransferLogic.toIncheon(
            campusLine4Down = listOf(arrival("K456", "오이도", 1), arrival("K456", "오이도", 5)),
            campusSuinDown = emptyList(),
            oidoSuinDown = listOf(arrival("K272", "인천", 30, origin = "K258")),
        )
        assertEquals(listOf(5), routes.map { it.first.minutes })
        assertEquals(6, routes.single().waitMinutes)
    }

    @Test
    fun `transfer routes are capped at four`() {
        val oido = (1..6).map { arrival("K251", "한대앞", it) }
        assertEquals(4, SubwayTransferLogic.toHanyang(oido, emptyList()).size)
    }

    @Test
    fun `route line comes from the terminal station prefix`() {
        assertEquals(SubwayRouteLine.Line4, SubwayRouteLine.from("K409"))
        assertEquals(SubwayRouteLine.Suin, SubwayRouteLine.from("K272"))
        assertEquals(SubwayRouteLine.Suin, SubwayRouteLine.from("S16"))
    }

    private fun numbered(vararg items: Pair<Int, String>) = SubwayDisplayLogic.departuresWithTrainNumbers(
        items.map { SubwayTimetableInput(LocalTime.of(it.first / 60, it.first % 60), "오이도", it.second) },
        SubwayLine.Line4,
    )

    @Test
    fun `delayed train moves to its expected time and hour`() {
        val list = numbered(13 * 60 + 50 to "A", 13 * 60 + 55 to "B", 14 * 60 + 10 to "C")
        val layout = SubwayDisplayLogic.timetableLayout(list, 13 * 60 + 40, expanded = true, delays = mapOf("A" to 25))
        val cells = layout.blocks.flatMap { it.cells }
        assertEquals(listOf(55, 10, 15), cells.map { it.minute })
        assertEquals(listOf(13, 14, 14), layout.blocks.flatMap { b -> b.cells.map { b.hour } })
        val moved = cells.last()
        assertEquals(25, moved.delay?.minutes)
        assertEquals(13, moved.delay?.scheduledHour)
        assertTrue(cells.first().isNext)
    }

    @Test
    fun `delay follows threshold and applies only to today`() {
        val list = numbered(14 * 60 to "A")
        assertNull(SubwayDisplayLogic.timetableLayout(list, 13 * 60, true, mapOf("A" to 0)).blocks[0].cells[0].delay)
        assertNull(SubwayDisplayLogic.timetableLayout(list, 13 * 60, true, mapOf("A" to -3)).blocks[0].cells[0].delay)
        assertNull(SubwayDisplayLogic.timetableLayout(list, null, true, mapOf("A" to 5)).blocks[0].cells[0].delay)
        assertEquals(1, SubwayDisplayLogic.timetableLayout(list, 13 * 60, true, mapOf("A" to 1)).blocks[0].cells[0].delay?.minutes)
    }

    @Test
    fun `late train is not past until its expected time`() {
        val list = numbered(14 * 60 to "A", 14 * 60 + 5 to "B")
        val layout = SubwayDisplayLogic.timetableLayout(list, 14 * 60 + 3, expanded = false, delays = mapOf("A" to 10))
        assertEquals(0, layout.hiddenPastCount)
        assertTrue(layout.blocks[0].cells[0].isNext)
    }

    @Test
    fun `merged arrivals sort by minutes with realtime then line4 first`() {
        val line4 = listOf(arrival(minutes = 5), arrival(minutes = 9, realtime = false))
        val suin = listOf(arrival(minutes = 5), arrival(minutes = 9))
        val merged = SubwayDisplayLogic.mergedArrivals(line4, suin)
        assertEquals(listOf(SubwayLine.Line4, SubwayLine.Suin, SubwayLine.Suin, SubwayLine.Line4), merged.map { it.line })
    }

    @Test
    fun `row delay only for realtime trains at or over the threshold`() {
        assertEquals(3, SubwayDisplayLogic.arrivalRow(arrival().copy(delayMinutes = 3)).delayMinutes)
        assertNull(SubwayDisplayLogic.arrivalRow(arrival().copy(delayMinutes = 0)).delayMinutes)
        assertNull(SubwayDisplayLogic.arrivalRow(arrival().copy(delayMinutes = -2)).delayMinutes)
        assertNull(SubwayDisplayLogic.arrivalRow(arrival(realtime = false).copy(delayMinutes = 5)).delayMinutes)
    }
}
