package app.kobuggi.hyuabot.ui.commuter

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommuterLogicTest {
    private fun stop(time: String?, name: String, lat: Double = 37.5, lng: Double = 127.0) = CommuterStop(time, name, "", lat, lng)

    private val to4 = CommuterRoute(
        "4", "천호",
        listOf(
            stop("06:35", "A", 37.5378, 127.1229), stop("06:39", "B"), stop("06:42", "C"), stop("06:46", "D", 37.5149, 127.0985),
            stop("06:49", "E"), stop("06:51", "F"), stop("07:12", "G"), stop("08:30", "ERICA 민주광장", 37.2991, 126.8348),
        ),
    )
    private val to5 = CommuterRoute("5", "정자", listOf(stop("07:15", "P", 37.3664, 127.1079), stop("08:30", "ERICA 민주광장", 37.2991, 126.8348)))
    private val from = CommuterRoute(
        "D", "수지",
        listOf(stop("17:40", "ERICA 본관 앞", 37.2984, 126.8336), stop(null, "상현", 0.0, 0.0), stop(null, "모란", 0.0, 0.0)),
    )
    private val routes = listOf(to4, to5, from)
    private val monday = LocalDate.of(2026, 11, 9)

    private fun ctx(now: Int, loc: GeoPoint? = null, period: String = "semester", holiday: String? = null, date: LocalDate = monday) =
        CommuterServiceContext(date, now, period, holidayType = holiday, userLocation = loc)

    private fun rowsOf(m: CommuterScreenModel) = m.rows.filterIsInstance<CommuterTimelineRow.Stop>().map { it.row }

    @Test
    fun directionFollowsTheClockAndLastStop() {
        assertEquals(CommuterDirection.ToCampus, CommuterLogic.autoDirection(719))
        assertEquals(CommuterDirection.FromCampus, CommuterLogic.autoDirection(720))
        assertEquals(CommuterDirection.FromCampus, from.direction)
        assertEquals(CommuterDirection.ToCampus, to4.direction)
    }

    @Test
    fun segmentsListEveryRouteWithOneSelected() {
        val m = CommuterLogic.makeModel(routes, ctx(6 * 60), CommuterSelection())
        assertEquals(listOf("4", "5", "D"), m.routes.map { it.name })
        assertEquals(listOf(true, false, false), m.routes.map { it.isSelected })
        assertEquals(CommuterDirection.FromCampus, m.routes.last().direction)
    }

    @Test
    fun nearestBoardingStopPicksRoute() {
        val m = CommuterLogic.makeModel(routes, ctx(6 * 60, GeoPoint(37.3664, 127.1079)), CommuterSelection())
        assertEquals("5", m.selectedRouteName)
        assertFalse(m.showsResetToNearest)
        assertEquals(CommuterHeroKind.Near, m.hero?.kind)
        val none = CommuterLogic.makeModel(routes, ctx(6 * 60), CommuterSelection())
        assertEquals("4", none.selectedRouteName)
        assertTrue(rowsOf(none).none { it.isNear })
        val campus = CommuterLogic.makeModel(routes, ctx(6 * 60, GeoPoint(37.2991, 126.8348)), CommuterSelection())
        assertTrue(rowsOf(campus).none { it.stop.isCampus && it.isNear })
    }

    @Test
    fun afternoonPicksTheFromCampusRoute() {
        val m = CommuterLogic.makeModel(routes, ctx(13 * 60), CommuterSelection())
        assertEquals("D", m.selectedRouteName)
        assertEquals(CommuterDirection.FromCampus, m.hero?.direction)
    }

    @Test
    fun manualSelectionShowsResetOnlyWhenDifferentFromAuto() {
        val loc = GeoPoint(37.3664, 127.1079)
        val same = CommuterLogic.makeModel(routes, ctx(360, loc), CommuterSelection("5"))
        assertFalse(same.showsResetToNearest)
        val diff = CommuterLogic.makeModel(routes, ctx(360, loc), CommuterSelection("4"))
        assertTrue(diff.showsResetToNearest)
        assertEquals("4", diff.selectedRouteName)
        // 노선을 고른 뒤의 내 근처는 고른 노선 안에서 가장 가까운 정류장이다(목적지 제외).
        val near = rowsOf(diff).filter { it.isNear }
        assertEquals(1, near.size)
        assertFalse(near.single().stop.isCampus)
        assertEquals(CommuterHeroKind.Near, diff.hero!!.kind)
        assertEquals(near.single().stop.name, diff.hero!!.stop.name)
        // 다른 방향 노선도 한 번에 고른다
        val other = CommuterLogic.makeModel(routes, ctx(360, loc), CommuterSelection("D"))
        assertEquals("D", other.selectedRouteName)
        assertTrue(other.showsResetToNearest)
    }

    @Test
    fun routeForUsesNearestThenFirstOfDirection() {
        assertEquals("5", CommuterLogic.routeFor(routes, ctx(360, GeoPoint(37.3664, 127.1079)), CommuterDirection.ToCampus))
        assertEquals("D", CommuterLogic.routeFor(routes, ctx(360), CommuterDirection.FromCampus))
    }

    @Test
    fun heroPicksNearThenNextBoardingThenFirst() {
        val near = CommuterLogic.makeModel(routes, ctx(6 * 60 + 38, GeoPoint(37.5149, 127.0985)), CommuterSelection()).hero!!
        assertEquals(CommuterHeroKind.Near, near.kind)
        assertEquals("D", near.stop.name)
        assertEquals(8, near.minutesLeft)
        assertEquals(CommuterPhase.Running, near.phase)
        assertEquals("ERICA 민주광장", near.terminal.name)
        // 위치 없음: 지금 이후 첫 승차 정류장
        val next = CommuterLogic.makeModel(routes, ctx(6 * 60 + 38), CommuterSelection()).hero!!
        assertEquals(CommuterHeroKind.Next, next.kind)
        assertEquals("B", next.stop.name)
        // 운행 전: 첫 정류장
        val first = CommuterLogic.makeModel(routes, ctx(6 * 60), CommuterSelection()).hero!!
        assertEquals(CommuterHeroKind.First, first.kind)
        assertEquals(CommuterPhase.BeforeRun, first.phase)
        assertEquals(35, first.minutesLeft)
        // 운행 종료: 남은 시간 없음
        val done = CommuterLogic.makeModel(routes, ctx(11 * 60), CommuterSelection()).hero!!
        assertEquals(CommuterPhase.Finished, done.phase)
        assertNull(done.minutesLeft)
    }

    @Test
    fun heroIsAbsentWhenNotRunning() {
        val weekend = CommuterLogic.makeModel(routes, ctx(8 * 60, date = LocalDate.of(2026, 11, 14)), CommuterSelection())
        assertFalse(weekend.running)
        assertNull(weekend.hero)
        assertTrue(rowsOf(weekend).none { it.hasBus })
        assertNull(CommuterLogic.makeModel(routes, ctx(480, holiday = "halt"), CommuterSelection()).hero)
        assertNull(CommuterLogic.makeModel(routes, ctx(480, holiday = "weekends"), CommuterSelection()).hero)
        assertNull(CommuterLogic.makeModel(routes, ctx(480, period = "vacation"), CommuterSelection()).hero)
        assertNull(CommuterLogic.makeModel(routes, ctx(480, period = "vacation_session"), CommuterSelection()).hero)
        assertNotNull(CommuterLogic.makeModel(routes, ctx(480), CommuterSelection()).hero)
    }

    @Test
    fun fromCampusHeroUsesTheFirstCampusStopAndUnknownTerminal() {
        val hero = CommuterLogic.makeModel(routes, ctx(13 * 60), CommuterSelection("D")).hero!!
        assertEquals(CommuterHeroKind.First, hero.kind)
        assertEquals("모란", hero.terminal.name)
        assertNull(hero.terminal.time)
        assertEquals(CommuterPhase.BeforeRun, hero.phase)
    }

    @Test
    fun foldAnchorUsesMinOfBusAndNearAndNeedsMoreThanTwo() {
        // 06:44: 구간 2(06:42~06:46), 가까운 곳 D(index 3) → anchor = min(3,3) = 3 → 2곳 접기
        val m = CommuterLogic.makeModel(routes, ctx(6 * 60 + 44, GeoPoint(37.5149, 127.0985)), CommuterSelection())
        assertEquals(CommuterTimelineRow.Fold(2, passed = true), m.rows.first())
        assertEquals(2, rowsOf(m).first().index)
        val open = CommuterLogic.makeModel(routes, ctx(6 * 60 + 44, GeoPoint(37.5149, 127.0985)), CommuterSelection(expanded = true))
        assertEquals(0, rowsOf(open).first().index)
        val early = CommuterLogic.makeModel(routes, ctx(6 * 60 + 36), CommuterSelection())
        assertEquals(0, rowsOf(early).first().index)
        // 버스가 없고 내 근처만 있으면 점선은 brand
        val nearOnly = CommuterLogic.makeModel(routes, ctx(6 * 60, GeoPoint(37.5149, 127.0985)), CommuterSelection())
        assertEquals(CommuterTimelineRow.Fold(2, passed = false), nearOnly.rows.first())
    }

    @Test
    fun busSitsOnCurrentSegmentAndRailsFollow() {
        val m = CommuterLogic.makeModel(routes, ctx(6 * 60 + 40), CommuterSelection())
        val rows = rowsOf(m)
        assertEquals(1, rows.single { it.hasBus }.index)
        assertEquals(CommuterRail.Split, rows[1].railBottom)
        assertEquals(CommuterRail.Done, rows[1].railTop)
        assertEquals(CommuterRail.Done, rows[0].railBottom)
        assertEquals(CommuterRail.Brand, rows[2].railTop)
        assertEquals(CommuterRail.Brand, rows[2].railBottom)
        assertEquals(CommuterDot.Passed, rows[0].dot)
        assertEquals(CommuterDot.Hollow, rows[2].dot)
        assertEquals(CommuterRail.Hidden, rows[0].railTop)
        assertEquals(CommuterRail.Hidden, rows.last().railBottom)
        assertEquals(CommuterTag.Departure, rows[0].tag)
        assertEquals(CommuterTag.Arrival, rows.last().tag)
        assertEquals(CommuterDot.Filled, rows.last().dot)
    }

    @Test
    fun nearRowGetsNearDotAndNoSeparatorAroundIt() {
        val m = CommuterLogic.makeModel(routes, ctx(6 * 60, GeoPoint(37.5149, 127.0985)), CommuterSelection(expanded = true))
        val rows = rowsOf(m)
        assertEquals(CommuterDot.Near, rows[3].dot)
        assertFalse(rows[0].hasSeparator)
        assertTrue(rows[1].hasSeparator)
        assertFalse(rows[3].hasSeparator)
        assertFalse(rows[4].hasSeparator) // 앞 행이 내 근처
        assertTrue(rows[5].hasSeparator)
    }

    @Test
    fun noGapRowsAreEmittedAnymore() {
        val m = CommuterLogic.makeModel(routes, ctx(6 * 60), CommuterSelection(expanded = true))
        assertEquals(to4.stops.size, m.rows.size)
        // 20분 이상 떨어진 정류장 뒤에도 레일은 끊기지 않는다
        assertEquals(CommuterRail.Brand, rowsOf(m)[5].railBottom)
    }

    @Test
    fun partialTimetableHasNoBus() {
        val m = CommuterLogic.makeModel(routes, ctx(18 * 60), CommuterSelection())
        assertEquals("D", m.selectedRouteName)
        assertTrue(rowsOf(m).none { it.hasBus })
        assertEquals(CommuterTag.Departure, rowsOf(m).first().tag)
    }

    @Test
    fun fromCampusRouteIsDepartedOnceItLeavesCampus() {
        val before = CommuterLogic.makeModel(routes, ctx(17 * 60 + 39), CommuterSelection("D"))
        assertEquals(CommuterPhase.BeforeRun, before.hero?.phase)
        assertEquals(1, before.hero?.minutesLeft)
        assertFalse(rowsOf(before).first().isPassed)
        val gone = CommuterLogic.makeModel(routes, ctx(17 * 60 + 40), CommuterSelection("D"))
        assertEquals(CommuterPhase.Departed, gone.hero?.phase)
        assertNull(gone.hero?.minutesLeft)
        // 캠퍼스 승차 정류장만 지나간 것으로 그리고, 시각을 모르는 뒤 정류장은 그대로 둔다.
        assertEquals(listOf(true, false, false), rowsOf(gone).map { it.isPassed })
        // 캠퍼스에 있어도 떠난 정류장은 '내 근처'로 강조하지 않는다.
        val here = CommuterLogic.makeModel(routes, ctx(17 * 60 + 40, GeoPoint(37.2984, 126.8336)), CommuterSelection("D"))
        assertEquals(CommuterHeroKind.Near, here.hero?.kind)
        assertTrue(rowsOf(here).none { it.isNear })
        assertTrue(rowsOf(here).first().isPassed)
        // '이미 출발'은 떠난 뒤 30분까지만 보이고, 그 뒤에는 운행 종료로 바뀐다(자정까지 남지 않는다).
        val window = CommuterLogic.makeModel(routes, ctx(17 * 60 + 40 + CommuterLogic.DEPARTED_WINDOW_MINUTES - 1), CommuterSelection("D"))
        assertEquals(CommuterPhase.Departed, window.hero?.phase)
        val ended = CommuterLogic.makeModel(routes, ctx(17 * 60 + 40 + CommuterLogic.DEPARTED_WINDOW_MINUTES), CommuterSelection("D"))
        assertEquals(CommuterPhase.Finished, ended.hero?.phase)
        val late = CommuterLogic.makeModel(routes, ctx(22 * 60), CommuterSelection("D"))
        assertEquals(CommuterPhase.Finished, late.hero?.phase)
    }

    @Test
    fun timedFromCampusRouteKeepsTheBusMarkerAfterDeparture() {
        val timed = CommuterRoute(
            "E", "수원",
            listOf(stop("17:40", "ERICA 본관 앞", 37.2984, 126.8336), stop("18:10", "수원역"), stop("18:30", "화서역")),
        )
        val m = CommuterLogic.makeModel(listOf(timed), ctx(18 * 60), CommuterSelection("E"))
        assertEquals(CommuterPhase.Departed, m.hero?.phase)
        assertEquals(listOf(true, false, false), rowsOf(m).map { it.hasBus })
        val done = CommuterLogic.makeModel(listOf(timed), ctx(18 * 60 + 30), CommuterSelection("E"))
        assertEquals(CommuterPhase.Finished, done.hero?.phase)
    }

    @Test
    fun partialToCampusTimetableFinishesAfterMargin() {
        val partialTo = CommuterRoute(
            "6", "광명",
            listOf(stop("07:00", "광명역", 37.41, 126.88), stop(null, "철산역", 0.0, 0.0), stop(null, "ERICA 민주광장", 37.2991, 126.8348)),
        )
        // 07:00 + 90분 = 08:30
        val before = CommuterLogic.makeModel(listOf(partialTo), ctx(8 * 60 + 29), CommuterSelection("6"))
        assertEquals(CommuterPhase.Running, before.hero?.phase)
        val after = CommuterLogic.makeModel(listOf(partialTo), ctx(8 * 60 + 30), CommuterSelection("6"))
        assertEquals(CommuterPhase.Finished, after.hero?.phase)
    }

    @Test
    fun timetableWithoutAnyTimeNeverFinishes() {
        val untimed = CommuterLogic.routes(
            listOf(
                CommuterLogic.CommuteInput(
                    "E", "수지", "Suji",
                    listOf(
                        CommuterLogic.EntryInput("a", 1, "00:00:00", "ERICA 본관", "", 37.29, 126.83),
                        CommuterLogic.EntryInput("b", 2, "00:00:00", null, null, null, null),
                    ),
                ),
            ),
            korean = true,
        )
        val model = CommuterLogic.makeModel(untimed, ctx(23 * 60), CommuterSelection("E"))
        assertEquals(CommuterPhase.Running, model.hero?.phase)
    }

    @Test
    fun midnightTimeIsUnknown() {
        val route = CommuterLogic.routes(
            listOf(
                CommuterLogic.CommuteInput(
                    "D", "수지", "Suji",
                    listOf(
                        CommuterLogic.EntryInput("b", 2, "00:00:00", null, null, null, null),
                        CommuterLogic.EntryInput("a", 1, "17:40:00", "ERICA 본관", "", 37.29, 126.83),
                    ),
                ),
            ),
            korean = true,
        ).single()
        assertEquals(listOf("ERICA 본관", "b"), route.stops.map { it.name })
        assertEquals(listOf<String?>("17:40", null), route.stops.map { it.time })
        assertFalse(route.stops[1].hasCoordinate)
    }

    @Test
    fun minutesParsing() {
        assertEquals(360, CommuterLogic.minutes("06:00:30"))
        assertNull(CommuterLogic.minutes("24:00"))
    }

    @Test
    fun fixtureDirectionPicksRouteAndRouteWins() {
        val from = CommuterFixture.parse("dir=from&now=17:00")
        assertEquals("D", from.selection.routeName)
        val route5 = CommuterFixture.parse("route=5")
        assertEquals("5", route5.selection.routeName)
        assertNull(CommuterFixture.parse("").selection.routeName)
    }
}
