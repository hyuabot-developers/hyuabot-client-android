package app.kobuggi.hyuabot.ui.bus.alternative

import app.kobuggi.hyuabot.ui.bus.BusLocationGroup
import app.kobuggi.hyuabot.ui.bus.BusTab
import app.kobuggi.hyuabot.ui.bus.realtime.BusSeoulTargetStop
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private typealias Snapshot = BusAlternativeSnapshot
private typealias Bus = BusAlternativeSnapshot.BusDeparture
private typealias Train = BusAlternativeSnapshot.SubwayDeparture
private typealias Trip = BusAlternativeSnapshot.ShuttleTrip

class BusAlternativeRouteTest {
    private fun resolve(group: BusLocationGroup?, tab: BusTab) =
        BusAlternativeScenario.resolve(group, tab, BusSeoulTargetStop.GANGNAM)

    private fun modes(option: BusAlternativeOption) = option.legs.map { it.mode }

    private val bus101 = BusAlternativeMode.Bus("10-1")

    // ───────── 시나리오 ─────────

    @Test
    fun `scenario follows group and tab`() {
        assertEquals(BusAlternativeScenario.SangnoksuToCampus, resolve(BusLocationGroup.SangnoksuHandae, BusTab.City))
        assertEquals(
            BusAlternativeScenario.CampusToSeoul(CampusOrigin.Shuttlecock, BusSeoulTargetStop.GANGNAM),
            resolve(BusLocationGroup.Campus, BusTab.Seoul),
        )
        assertEquals(BusAlternativeScenario.CampusToSeoul(CampusOrigin.Shuttlecock, BusSeoulTargetStop.GANGNAM), resolve(null, BusTab.Seoul))
        assertEquals(
            BusAlternativeScenario.CampusToSeoul(CampusOrigin.Dormitory, BusSeoulTargetStop.GANGNAM),
            resolve(BusLocationGroup.Dormitory, BusTab.Seoul),
        )
        assertEquals(BusAlternativeScenario.CampusToSuwon(CampusOrigin.Dormitory), resolve(BusLocationGroup.Dormitory, BusTab.Suwon))
        assertEquals(
            BusAlternativeScenario.CampusToSeoul(CampusOrigin.Kitech, BusSeoulTargetStop.GANGNAM),
            resolve(BusLocationGroup.Kitech, BusTab.Seoul),
        )
        assertEquals(BusAlternativeScenario.CampusToSuwon(CampusOrigin.Kitech), resolve(BusLocationGroup.Kitech, BusTab.Suwon))
        assertEquals(BusAlternativeScenario.SeoulToCampus(BusSeoulTargetStop.GYODAE), resolve(BusLocationGroup.Gyodae, BusTab.Seoul))
        assertEquals(BusAlternativeScenario.SuwonToCampus, resolve(BusLocationGroup.SuwonStation, BusTab.Suwon))
    }

    @Test
    fun `no scenario off route`() {
        assertNull(resolve(BusLocationGroup.SangnoksuHandae, BusTab.Seoul))
        assertNull(resolve(BusLocationGroup.Campus, BusTab.City))
        assertNull(resolve(BusLocationGroup.Yangjae, BusTab.Seoul))
        assertNull(resolve(BusLocationGroup.SuwonStation, BusTab.City))
        // 양재는 2호선이 아니라 사당 환승이 안 된다.
        assertNull(BusAlternativeScenario.resolve(BusLocationGroup.Campus, BusTab.Seoul, BusSeoulTargetStop.YANGJAE))
    }

    // ───────── 종착역 ─────────

    @Test
    fun `terminal reach`() {
        assertTrue(BusAlternativeRoute.reaches("K409", "K433", "up"))
        assertFalse(BusAlternativeRoute.reaches("K443", "K433", "up"))
        assertTrue(BusAlternativeRoute.reaches("K456", "K449", "down"))
        assertFalse(BusAlternativeRoute.reaches("K443", "K449", "down"))
        assertFalse(BusAlternativeRoute.reaches("K246", "K251", "down"))
        assertTrue(BusAlternativeRoute.reaches(null, "K251", "down"))
    }

    // ───────── 잇기 ─────────

    @Test
    fun `campus to seoul chains shuttle, line 4 and line 2`() {
        val snapshot = Snapshot(
            shuttle = mapOf(
                "shuttlecock_o" to listOf(
                    Trip(mapOf("shuttlecock_o" to 2, "terminal" to 12)),
                    Trip(mapOf("shuttlecock_o" to 5, "station" to 15, "shuttlecock_i" to 25)),
                ),
            ),
            // 16은 셔틀(15 + 3)보다 이르고, 20은 금정행, 22가 처음 되는 열차.
            subway = mapOf(
                "K449_up" to listOf(Train(16, "K409", true), Train(20, "K443", true), Train(22, "K409", true)),
            ),
            stationMinutes = mapOf("K449" to 18, "K433" to 61),
        )
        val options = BusAlternativeRoute.options(
            BusAlternativeScenario.CampusToSeoul(CampusOrigin.Shuttlecock, BusSeoulTargetStop.GANGNAM), snapshot,
        )
        assertEquals(1, options.size)
        val legs = options[0].legs
        assertEquals(listOf(BusAlternativeMode.Shuttle, BusAlternativeMode.Line4, BusAlternativeMode.Line2), legs.map { it.mode })
        assertEquals(5, legs[0].depart)
        assertEquals(22, legs[1].depart)
        assertEquals(22 + 43, legs[1].arrive)
        // 환승 4 + 대기 3, 강남까지 8분.
        assertEquals(65 + 4 + 3, legs[2].depart)
        assertEquals(80, options[0].arrive)
        assertTrue(options[0].isEstimated)
        assertEquals(BusAlternativePlace.Seoul(BusSeoulTargetStop.GANGNAM), options[0].destination)
    }

    @Test
    fun `options sorted by arrival with direct bus included`() {
        val snapshot = Snapshot(
            bus = mapOf(
                "216000061_216000379" to listOf(Bus(10, true, mapOf(121000974 to 70))),
                "216000068_216000379" to listOf(Bus(3, true, mapOf(216000138 to 12))),
            ),
            subway = mapOf("K448_up" to listOf(Train(20, "K409", false))),
        )
        val options = BusAlternativeRoute.options(
            BusAlternativeScenario.CampusToSeoul(CampusOrigin.Shuttlecock, BusSeoulTargetStop.GANGNAM), snapshot,
        )
        assertEquals(
            listOf(listOf(bus101, BusAlternativeMode.Line4, BusAlternativeMode.Line2), listOf(BusAlternativeMode.Bus("3102"))),
            options.map(::modes),
        )
        // 10-1 3분 → 상록수 15, 4호선 20 → 사당 61, 2호선 61+4+3 → 76.
        assertEquals(76, options[0].arrive)
        assertEquals(80, options[1].arrive)
    }

    @Test
    fun `express bus picks soonest arrival across routes`() {
        val snapshot = Snapshot(
            bus = mapOf(
                "216000104_202000106" to listOf(Bus(8, true, mapOf(216000141 to 26))),
                "200000015_202000106" to listOf(Bus(5, true, mapOf(216000141 to 30))),
            ),
        )
        val options = BusAlternativeRoute.options(BusAlternativeScenario.SuwonToCampus, snapshot)
        assertEquals(1, options.size)
        assertEquals(listOf(BusAlternativeMode.Bus("7070"), BusAlternativeMode.Walk), modes(options[0]))
        assertEquals(8 + 26 + 12, options[0].arrive)
    }

    @Test
    fun `suwon to campus transfers to 10-1 at the entrance`() {
        val snapshot = Snapshot(
            bus = mapOf(
                "216000104_202000106" to listOf(Bus(8, true, mapOf(216000141 to 26))),
                // 34 + 건너기 2: 30분 버스는 놓치고 40분 버스를 탄다.
                "216000068_216000070" to listOf(Bus(30, true, emptyMap()), Bus(40, false, emptyMap())),
            ),
        )
        val options = BusAlternativeRoute.options(BusAlternativeScenario.SuwonToCampus, snapshot)
        // 10-1은 45분 도착, 걷기(8 + 26 + 12)보다 1분 빠르다.
        assertEquals(
            listOf(listOf(BusAlternativeMode.Bus("7070"), bus101), listOf(BusAlternativeMode.Bus("7070"), BusAlternativeMode.Walk)),
            options.map(::modes),
        )
        assertEquals(BusAlternativePlace.Convention, options[0].destination)
        assertEquals(BusAlternativePlace.HanyangEntrance, options[0].legs[1].from)
        assertEquals(40 + 5, options[0].arrive)
    }

    @Test
    fun `campus to suwon estimates the 10-1 ride to the entrance`() {
        val snapshot = Snapshot(
            bus = mapOf(
                "216000068_216000383" to listOf(Bus(4, true, emptyMap())),
                "216000104_216000070" to listOf(Bus(10, true, mapOf(202000208 to 32)), Bus(30, true, mapOf(202000208 to 32))),
            ),
        )
        val options = BusAlternativeRoute.options(BusAlternativeScenario.CampusToSuwon(CampusOrigin.Dormitory), snapshot)
        // 걷기(15)도 10-1(4 + 7 = 11)도 10분 버스를 놓쳐 둘 다 30분 버스를 탄다.
        assertEquals(2, options.size)
        assertTrue(options.all { it.arrive == 62 })
        assertEquals(setOf(BusAlternativeMode.Walk, bus101), options.map { it.legs[0].mode }.toSet())
    }

    @Test
    fun `kitech boards the bus at its own stop and the shuttle at the dormitory`() {
        val request = BusAlternativeRoute.request(BusAlternativeScenario.CampusToSuwon(CampusOrigin.Kitech))
        assertEquals(listOf("dormitory_o"), request.shuttleStops)
        assertTrue(request.bus.any { it.stop == 216000381 })
        assertFalse(request.bus.any { it.stop == 216000383 })
    }

    @Test
    fun `shuttle picks the earliest arrival, not the earliest departure`() {
        val snapshot = Snapshot(
            shuttle = mapOf(
                "station" to listOf(Trip(mapOf("station" to 3, "shuttlecock_i" to 25)), Trip(mapOf("station" to 5, "shuttlecock_i" to 15))),
            ),
        )
        val shuttle = BusAlternativeRoute.options(BusAlternativeScenario.SangnoksuToCampus, snapshot)
            .first { it.destination == BusAlternativePlace.Shuttlecock }
        assertEquals(5, shuttle.depart)
        assertEquals(15, shuttle.arrive)
    }

    @Test
    fun `missing leg drops the option`() {
        val subway = mapOf("K245_down" to listOf(Train(5, "K272", false)))
        // 열차가 한대앞에 닿은 뒤(5 + 23 + 3 = 31) 셔틀이 없다.
        val early = Snapshot(subway = subway, shuttle = mapOf("station" to listOf(Trip(mapOf("station" to 20, "shuttlecock_i" to 30)))))
        assertTrue(BusAlternativeRoute.options(BusAlternativeScenario.SuwonToCampus, early).isEmpty())
        val later = early.copy(
            shuttle = mapOf("station" to early.shuttle.getValue("station") + Trip(mapOf("station" to 35, "shuttlecock_i" to 45))),
        )
        assertEquals(45, BusAlternativeRoute.options(BusAlternativeScenario.SuwonToCampus, later).first().arrive)
    }

    // ───────── 시각 ─────────

    @Test
    fun `minutes from now`() {
        fun at(hour: Int, minute: Int) = LocalTime.of(hour, minute)
        assertEquals(15, BusAlternativeRouteLoader.minutesFromNow(at(10, 15), 600))
        assertNull(BusAlternativeRouteLoader.minutesFromNow(at(9, 59), 600))
        // 자정을 넘기면 다음 날로.
        assertEquals(20, BusAlternativeRouteLoader.minutesFromNow(at(0, 10), 23 * 60 + 50))
        // 자정 직후: 자정 전 시각은 지났다.
        assertNull(BusAlternativeRouteLoader.minutesFromNow(at(23, 58), 5))
        // 기점 출발이 지났어도 이 정류장에 아직 안 왔으면 센다.
        assertEquals(10, BusAlternativeRouteLoader.minutesFromNow(at(9, 55), 600, offset = 15))
    }
}
