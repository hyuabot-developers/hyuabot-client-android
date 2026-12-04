package app.kobuggi.hyuabot.ui.menu

import app.kobuggi.hyuabot.ui.calendar.CalendarEvent
import app.kobuggi.hyuabot.ui.commuter.CommuterRoute
import app.kobuggi.hyuabot.ui.commuter.CommuterServiceContext
import app.kobuggi.hyuabot.ui.commuter.CommuterStop
import app.kobuggi.hyuabot.ui.commuter.GeoPoint
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CampusLogicTest {
    private fun stop(time: String?, name: String, lat: Double = 37.5, lng: Double = 127.0) = CommuterStop(time, name, "", lat, lng)

    private val to4 = CommuterRoute(
        "4", "천호/잠실/성남/수내",
        listOf(
            stop("06:35", "천호역", 37.5378, 127.1229), stop("06:46", "잠실5단지A 528동", 37.5149, 127.0985),
            stop("07:12", "수내역", 37.3781, 127.1143), stop("08:30", "ERICA 민주광장", 37.2991, 126.8348),
        ),
    )
    private val to5 = CommuterRoute("5", "정자", listOf(stop("07:15", "정자역", 37.3664, 127.1079), stop("08:30", "ERICA 민주광장", 37.2991, 126.8348)))
    private val from = CommuterRoute("D", "수지", listOf(stop("17:40", "ERICA 본관 앞", 37.2984, 126.8336), stop("18:30", "상현", 37.29, 127.07)))
    private val routes = listOf(to4, to5, from)
    private val monday = LocalDate.of(2026, 11, 9)
    private val jamsil = GeoPoint(37.5149, 127.0985)

    private fun ctx(now: Int, loc: GeoPoint? = null, period: String = "semester", holiday: String? = null, date: LocalDate = monday) =
        CommuterServiceContext(date, now, period, LocalDate.of(2026, 12, 21), holiday, null, loc)

    private fun event(id: Int, start: String, end: String = start, category: String = "학사") =
        CalendarEvent(id, "일정$id", LocalDate.parse(start), LocalDate.parse(end), 1, category)

    @Test
    fun campusWithoutCommuterIsSeoulOnly() {
        assertTrue(CampusLogic.hasCommuter(2))
        assertTrue(CampusLogic.hasCommuter(0))
        assertFalse(CampusLogic.hasCommuter(1))
    }

    @Test
    fun toolColumnsDropToTwoFromFontScale13() {
        assertEquals(4, CampusLogic.toolColumns(1.0f))
        assertEquals(4, CampusLogic.toolColumns(1.29f))
        assertEquals(2, CampusLogic.toolColumns(1.3f))
        assertEquals(2, CampusLogic.toolColumns(2.0f))
    }

    @Test
    fun heroShowsNearestBoardingStopOfTheClosestRoute() {
        val hero = CampusLogic.commuterHero(routes, ctx(6 * 60 + 40, jamsil))!!
        assertEquals("4", hero.routeName)
        assertEquals("천호/잠실/성남/수내", hero.routeSummary)
        assertTrue(hero.running)
        assertEquals("06:46", hero.departTime)
        assertEquals("잠실5단지A 528동", hero.departStop)
        assertEquals("08:30", hero.arriveTime)
        assertEquals("ERICA 민주광장", hero.arriveStop)
    }

    @Test
    fun heroFallsBackToFirstRouteFirstStopWithoutLocation() {
        val hero = CampusLogic.commuterHero(routes, ctx(6 * 60 + 20))!!
        assertEquals("4", hero.routeName)
        assertEquals("06:35", hero.departTime)
        assertEquals("천호역", hero.departStop)
    }

    @Test
    fun heroBeforeRunIsNotRunning() {
        val hero = CampusLogic.commuterHero(routes, ctx(5 * 60))!!
        assertFalse(hero.running)
    }

    @Test
    fun heroAfterNoonUsesTheFromCampusRoute() {
        val hero = CampusLogic.commuterHero(routes, ctx(17 * 60 + 30))!!
        assertEquals("D", hero.routeName)
        assertEquals("ERICA 본관 앞", hero.departStop)
        assertEquals("상현", hero.arriveStop)
    }

    @Test
    fun heroIsNullWhenTheBusIsOffOrFinished() {
        assertNull(CampusLogic.commuterHero(routes, ctx(6 * 60, date = LocalDate.of(2026, 11, 14))))
        assertNull(CampusLogic.commuterHero(routes, ctx(6 * 60, period = "vacation")))
        assertNull(CampusLogic.commuterHero(routes, ctx(6 * 60, holiday = "halt")))
        assertNull(CampusLogic.commuterHero(routes, ctx(20 * 60)))
        assertNull(CampusLogic.commuterHero(emptyList(), ctx(6 * 60)))
    }

    @Test
    fun heroKeepsTheFromCampusBusAsDepartedOnceItLeaves() {
        val before = CampusLogic.commuterHero(routes, ctx(17 * 60 + 39))
        assertEquals("D", before?.routeName)
        assertEquals(false, before?.departed)
        // 17:40에 캠퍼스를 떠나도 히어로는 남기고 '이미 출발'로 표시한다.
        val gone = CampusLogic.commuterHero(routes, ctx(17 * 60 + 40))
        assertEquals("D", gone?.routeName)
        assertEquals(true, gone?.departed)
        assertEquals(false, gone?.running)
    }

    @Test
    fun heroFallsToTheOtherDirectionWhenTheAutoDirectionIsFinished() {
        val hero = CampusLogic.commuterHero(routes, ctx(9 * 60))
        assertEquals("D", hero?.routeName)
    }

    @Test
    fun upcomingKeepsOngoingAndFutureEventsInStartOrderUpToThree() {
        val today = LocalDate.of(2026, 11, 20)
        val events = listOf(
            event(1, "2026-11-01"),
            event(2, "2026-11-15", "2026-11-22"),
            event(3, "2026-12-01"),
            event(4, "2026-11-23"),
            event(5, "2026-11-24"),
            event(6, "2026-11-20"),
        )
        val upcoming = CampusLogic.upcomingEvents(events, today)
        assertEquals(listOf(2, 6, 4), upcoming.map { it.id })
        assertEquals(CampusEventBadge.Ongoing, upcoming[0].badge)
        assertEquals(CampusEventBadge.Ongoing, upcoming[1].badge)
        assertEquals(CampusEventBadge.Days(3), upcoming[2].badge)
    }

    @Test
    fun upcomingMetaShowsCategoryAndRange() {
        val today = LocalDate.of(2026, 11, 20)
        val single = CampusLogic.upcomingEvents(listOf(event(1, "2026-11-23")), today).single()
        assertEquals("학사 · 11.23", single.meta)
        val range = CampusLogic.upcomingEvents(listOf(event(2, "2026-11-23", "2026-11-27")), today).single()
        assertEquals("학사 · 11.23 – 11.27", range.meta)
    }

    @Test
    fun heroResolutionFollowsCampusAndCommuterState() {
        val bus = CampusCommuterHero("4", "천호", true, "06:46", "A", "08:30", "ERICA")
        val first = CampusLogic.upcomingEvents(listOf(event(1, "2026-11-23"), event(2, "2026-11-24")), LocalDate.of(2026, 11, 20))
        assertEquals(CampusHero.Commuter(bus), CampusLogic.hero(true, CommuterLoadState.Ready, bus, first))
        assertEquals(CampusHero.Loading, CampusLogic.hero(true, CommuterLoadState.Loading, null, first))
        assertEquals(CampusHero.Failed, CampusLogic.hero(true, CommuterLoadState.Failed, null, first))
        val events = CampusLogic.hero(true, CommuterLoadState.Ready, null, first) as CampusHero.Events
        assertEquals(1, events.first.id)
        assertEquals(listOf(2), events.rest.map { it.id })
        assertTrue(CampusLogic.hero(false, CommuterLoadState.Loading, bus, first) is CampusHero.Events)
        assertEquals(CampusHero.None, CampusLogic.hero(false, CommuterLoadState.Ready, null, emptyList()))
    }

    @Test
    fun eventCardOnlyBelowCommuterStates() {
        val bus = CampusHero.Commuter(CampusCommuterHero("4", "천호", true, "06:46", "A", "08:30", "ERICA"))
        val events = CampusLogic.upcomingEvents(listOf(event(1, "2026-11-23")), LocalDate.of(2026, 11, 20))
        assertTrue(CampusLogic.showsEventCard(bus, true, events))
        assertTrue(CampusLogic.showsEventCard(CampusHero.Loading, true, events))
        assertTrue(CampusLogic.showsEventCard(CampusHero.Failed, true, events))
        assertFalse(CampusLogic.showsEventCard(CampusHero.Events(events[0], emptyList()), true, events))
        assertFalse(CampusLogic.showsEventCard(bus, false, events))
        assertFalse(CampusLogic.showsEventCard(bus, true, emptyList()))
    }
}
