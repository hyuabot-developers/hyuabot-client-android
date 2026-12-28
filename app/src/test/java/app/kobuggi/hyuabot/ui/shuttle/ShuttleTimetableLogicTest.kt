package app.kobuggi.hyuabot.ui.shuttle

import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShuttleTimetableLogicTest {
    private fun item(hh: Int, mm: Int, weekday: Boolean = true, tag: String = "DH", name: String = "10DH", vararg stops: Pair<String, String>) =
        ShuttleTimetableItem(LocalTime.of(hh, mm), weekday, tag, name, stops.map { (stop, time) -> ShuttleVia(stop, LocalTime.parse(time)) })

    private fun seconds(hh: Int, mm: Int) = ShuttleDisplayLogic.serviceSeconds(LocalTime.of(hh, mm))

    private fun layout(items: List<ShuttleTimetableItem>, nowSeconds: Int?, expanded: Boolean = false) =
        ShuttleTimetableLogic.layout(ShuttleStop.DormitoryOut, ShuttleDirection.Station, items, nowSeconds, expanded)

    // ───────────────────────── 중복 제거 · 탭 ─────────────────────────

    @Test
    fun dedupeKeepsOneTripPerTimeAndDayType() {
        val items = listOf(
            item(9, 55, weekday = false),
            item(9, 55, weekday = false),
            item(9, 55, weekday = true),
            item(8, 10, weekday = false),
        )
        val deduped = ShuttleTimetableLogic.dedupe(items)
        assertEquals(3, deduped.size)
        assertEquals(2, ShuttleTimetableLogic.itemsOf(deduped, ShuttleDayTab.Weekend).size)
        assertEquals(1, ShuttleTimetableLogic.itemsOf(deduped, ShuttleDayTab.Weekday).size)
    }

    @Test
    fun dedupeSortsByServiceDayWithAfterMidnightLast() {
        val sorted = ShuttleTimetableLogic.dedupe(listOf(item(0, 30), item(23, 50), item(7, 0)))
        assertEquals(listOf(LocalTime.of(7, 0), LocalTime.of(23, 50), LocalTime.of(0, 30)), sorted.map { it.time })
    }

    @Test
    fun defaultTabIsWeekendOnSaturdaySundayAndHolidays() {
        val wednesday = LocalDate.of(2026, 11, 25)
        assertEquals(ShuttleDayTab.Weekday, ShuttleTimetableLogic.tabOf(wednesday, holiday = false))
        assertEquals(ShuttleDayTab.Weekend, ShuttleTimetableLogic.tabOf(wednesday, holiday = true))
        assertEquals(ShuttleDayTab.Weekend, ShuttleTimetableLogic.tabOf(LocalDate.of(2026, 11, 28), holiday = false))
        assertEquals(ShuttleDayTab.Weekend, ShuttleTimetableLogic.tabOf(LocalDate.of(2026, 11, 29), holiday = false))
    }

    // ───────────────────────── 배치 ─────────────────────────

    @Test
    fun layoutMarksPastNextAndUpcomingAndFoldsThePast() {
        val items = listOf(item(13, 0), item(13, 30), item(14, 10), item(15, 0))
        val result = layout(items, seconds(14, 2))
        assertEquals(2, result.hiddenPastCount)
        assertTrue(result.canFold)
        assertEquals(listOf(14, 15), result.groups.map { it.hour })
        val next = result.next!!
        assertEquals(ShuttleCellState.Next(8), next.state)
        assertEquals(LocalTime.of(14, 10), next.item.time)
        assertTrue(result.groups.first().hasNext)
        assertEquals(ShuttleCellState.Upcoming, result.groups.last().cells.single().state)
    }

    @Test
    fun expandedLayoutShowsPastCellsAsPast() {
        val items = listOf(item(13, 0), item(14, 10))
        val result = layout(items, seconds(14, 2), expanded = true)
        assertEquals(0, result.hiddenPastCount)
        assertTrue(result.canFold)
        assertEquals(ShuttleCellState.Past, result.groups.first().cells.single().state)
    }

    @Test
    fun layoutWithoutNowHasNoPastNoNextAndNoFold() {
        val result = layout(listOf(item(13, 0), item(14, 10)), nowSeconds = null)
        assertEquals(0, result.hiddenPastCount)
        assertFalse(result.canFold)
        assertNull(result.next)
        assertTrue(result.groups.flatMap { it.cells }.all { it.state == ShuttleCellState.Upcoming })
    }

    @Test
    fun whenEverythingIsPastNothingIsFolded() {
        val items = listOf(item(20, 0), item(21, 0), item(22, 50))
        val result = layout(items, seconds(23, 30))
        assertEquals(0, result.hiddenPastCount)
        assertNull(result.next)
        assertEquals(listOf(20, 21, 22), result.groups.map { it.hour })
        assertTrue(result.groups.last().cells.single().isLast)
    }

    @Test
    fun afterMidnightTripsFormTheirOwnHourBlockAfterTheEvening() {
        val items = listOf(item(23, 40), item(0, 20))
        val groups = layout(items, nowSeconds = null).groups
        assertEquals(listOf(23, 24), groups.map { it.hour })
        assertEquals(0, groups.last().displayHour)
        assertTrue(groups.last().afterMidnight)
    }

    @Test
    fun nextCellIsTheOneRunningInTheCurrentMinute() {
        // 14:10:30은 아직 14:10 분이라 지난 편이 아니고 '곧 출발'(0분)이다.
        val result = layout(listOf(item(14, 10), item(14, 40)), seconds(14, 10) + 30)
        assertEquals(ShuttleCellState.Next(0), result.next!!.state)
        assertEquals(0, result.hiddenPastCount)
    }

    @Test
    fun firstAndLastFlagsFollowTheFullTabNotTheFold() {
        val items = listOf(item(8, 0), item(9, 0), item(10, 0))
        val cells = layout(items, seconds(9, 30)).groups.flatMap { it.cells }
        assertEquals(1, cells.size)
        assertTrue(cells.single().isLast)
        assertFalse(cells.single().isFirst)
        assertEquals(LocalTime.of(8, 0), layout(items, seconds(9, 30)).first!!.time)
    }

    // ───────────────────────── 칸 노선 글자 ─────────────────────────

    private fun chip(stop: ShuttleStop, direction: ShuttleDirection, tag: String, name: String = "X") =
        ShuttleTimetableLogic.cellChip(stop, direction, tag, name)

    @Test
    fun outboundCellChipsFollowTheDirection() {
        val dorm = ShuttleStop.DormitoryOut
        assertEquals(ShuttleChip(ShuttleChipKind.Direct, ShuttleChipLabel.Direct), chip(dorm, ShuttleDirection.Station, "DH"))
        assertEquals(ShuttleChip(ShuttleChipKind.Terminal, ShuttleChipLabel.Direct), chip(dorm, ShuttleDirection.Terminal, "DY"))
        assertEquals(ShuttleChip(ShuttleChipKind.Circular, ShuttleChipLabel.Circular), chip(dorm, ShuttleDirection.Station, "C"))
        // 중앙역 방면이면 DJ가 아니어도 모두 '중앙역'.
        assertEquals(ShuttleChip(ShuttleChipKind.Jungang, ShuttleChipLabel.Jungang), chip(dorm, ShuttleDirection.Jungang, "DH"))
    }

    @Test
    fun stationDepartureChips() {
        val station = ShuttleStop.Station
        // 예술인 방면은 모두 순환.
        assertEquals(ShuttleChip(ShuttleChipKind.Circular, ShuttleChipLabel.Circular), chip(station, ShuttleDirection.Terminal, "DY"))
        assertEquals(ShuttleChip(ShuttleChipKind.Jungang, ShuttleChipLabel.Jungang), chip(station, ShuttleDirection.Jungang, "DJ"))
        // 캠퍼스 방면: 순환 / 중앙역(DJ) / 직행.
        assertEquals(ShuttleChip(ShuttleChipKind.Circular, ShuttleChipLabel.Circular), chip(station, ShuttleDirection.Campus, "C"))
        assertEquals(ShuttleChip(ShuttleChipKind.Jungang, ShuttleChipLabel.Jungang), chip(station, ShuttleDirection.Campus, "DJ"))
        // 직행은 셔틀콕(…S)인지 기숙사인지 칩으로 가른다.
        assertEquals(ShuttleChip(ShuttleChipKind.Direct, ShuttleChipLabel.Dormitory), chip(station, ShuttleDirection.Campus, "DH"))
        assertEquals(ShuttleChip(ShuttleChipKind.Direct, ShuttleChipLabel.Shuttlecock), chip(station, ShuttleDirection.Campus, "DH", "10S"))
    }

    @Test
    fun inboundChipsAreShuttlecockOrDormitory() {
        val shuttlecock = ShuttleChip(ShuttleChipKind.Terminal, ShuttleChipLabel.Shuttlecock)
        val dormitory = ShuttleChip(ShuttleChipKind.Fallback, ShuttleChipLabel.Dormitory)
        listOf(ShuttleStop.Terminal, ShuttleStop.JungangStation, ShuttleStop.ShuttlecockIn).forEach { stop ->
            assertEquals(shuttlecock, chip(stop, ShuttleDirection.Campus, "DY", "10S"))
            assertEquals(shuttlecock, chip(stop, ShuttleDirection.Campus, "CDS", "10CDS"))
            assertEquals(dormitory, chip(stop, ShuttleDirection.Campus, "DY", "10D"))
        }
    }

    // ───────────────────────── 도착 ─────────────────────────

    @Test
    fun arrivalIsTheEndStopOfTheDirectionOrTheTerminusForCampus() {
        val stops = arrayOf("dormitory_o" to "14:10:00", "station" to "14:25:00", "terminal" to "14:35:00")
        val toStation = item(14, 10, stops = stops)
        assertEquals(ShuttleVia("station", LocalTime.of(14, 25)), ShuttleTimetableLogic.arrival(ShuttleStop.DormitoryOut, ShuttleDirection.Station, toStation))
        // 방면 끝이 경유에 없으면 마지막 경유 정류장.
        assertEquals(ShuttleVia("terminal", LocalTime.of(14, 35)), ShuttleTimetableLogic.arrival(ShuttleStop.DormitoryOut, ShuttleDirection.Jungang, toStation))
        assertNull(ShuttleTimetableLogic.arrival(ShuttleStop.DormitoryOut, ShuttleDirection.Station, item(14, 10, stops = arrayOf("dormitory_o" to "14:10:00"))))
    }

    // ───────────────────────── 정류장 정보 시트 ─────────────────────────

    @Test
    fun sampleDatesAreTheFirstWeekdayAndFirstWeekendWithinAWeek() {
        // 2026-11-25는 수요일: 평일 = 오늘, 주말 = 토요일(11-28).
        assertEquals(LocalDate.of(2026, 11, 25) to LocalDate.of(2026, 11, 28), shuttleSampleDates(LocalDate.of(2026, 11, 25)))
        // 토요일에 열면 평일은 월요일, 주말은 오늘.
        assertEquals(LocalDate.of(2026, 11, 30) to LocalDate.of(2026, 11, 28), shuttleSampleDates(LocalDate.of(2026, 11, 28)))
    }

    @Test
    fun spanIsFirstAndLastInServiceDayOrder() {
        val span = shuttleSpanOf(listOf(LocalTime.of(0, 20), LocalTime.of(22, 55), LocalTime.of(7, 45)))!!
        assertEquals(LocalTime.of(7, 45), span.first)
        assertEquals(LocalTime.of(0, 20), span.last)
        assertNull(shuttleSpanOf(emptyList()))
    }

    @Test
    fun temporaryTripsKeepTheirMarkUnlessARegularTripLeavesAtTheSameTime() {
        val regular = item(18, 0, true, "DH", "DHDD")
        val duplicate = regular.copy(temporary = true)
        val extra = item(22, 15, true, "DH", "DHDD").copy(temporary = true)

        val items = ShuttleTimetableLogic.dedupe(listOf(regular, duplicate, extra))

        assertEquals(listOf(false, true), items.map { it.temporary })
        assertTrue(extra.toTrip().temporary)
    }
}
