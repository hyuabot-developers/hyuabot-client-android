package app.kobuggi.hyuabot.ui.bus.alternative

import app.kobuggi.hyuabot.ui.bus.BusLocationGroup
import app.kobuggi.hyuabot.ui.bus.BusTab
import app.kobuggi.hyuabot.ui.bus.realtime.BusSeoulTargetStop

/*
 * 캠퍼스와 상록수 · 서울(서초 · 교대 · 강남) · 수원역 사이의 여러 구간 대체 경로(셔틀 · 버스 · 전철 · 도보).
 * 순수 로직: 모든 시각은 지금부터의 분(iOS BusAlternativeRoute).
 */

/** 경로가 출발 · 환승 · 도착하는 곳. */
sealed interface BusAlternativePlace {
    data object Shuttlecock : BusAlternativePlace
    data object Dormitory : BusAlternativePlace
    data object Kitech : BusAlternativePlace
    data object Convention : BusAlternativePlace
    data object Handae : BusAlternativePlace
    data object Sangnoksu : BusAlternativePlace
    data object Sadang : BusAlternativePlace
    data object HanyangEntrance : BusAlternativePlace
    data object SuwonStation : BusAlternativePlace
    data class Seoul(val stop: BusSeoulTargetStop) : BusAlternativePlace
}

/** 캠퍼스 쪽 출발지. 생기원은 버스를 자기 정류장에서, 셔틀은 기숙사에서 탄다. */
enum class CampusOrigin(
    /** 셔틀을 타는 곳. */
    val place: BusAlternativePlace,
    val shuttleStop: String,
    /** 버스 화면이 이미 보여 주는 10-1 · 3102 정류장. */
    val busStop: Int,
    /** 10-1 · 3102를 타는 곳: 셔틀콕은 컨벤션센터 정류장. */
    val busPlace: BusAlternativePlace,
    /** 한양대입구(216000070) 7070 · 9090 정류장까지 걷는 시간. */
    val walkToEntranceMinutes: Int,
    /** 10-1로 한양대입구까지. 백엔드에 그 정류장 소요 시간이 없어 추정값이다. */
    val busToEntranceMinutes: Int,
) {
    Shuttlecock(BusAlternativePlace.Shuttlecock, "shuttlecock_o", 216000379, BusAlternativePlace.Convention, 12, 4),
    Dormitory(BusAlternativePlace.Dormitory, "dormitory_o", 216000383, BusAlternativePlace.Dormitory, 15, 7),
    Kitech(BusAlternativePlace.Dormitory, "dormitory_o", 216000381, BusAlternativePlace.Kitech, 13, 6),
    ;

    /** 한양대입구까지 걷기는 사용자가 있는 곳에서 시작한다. */
    val walkPlace: BusAlternativePlace get() = if (this == Kitech) BusAlternativePlace.Kitech else place

    companion object {
        fun of(group: BusLocationGroup?): CampusOrigin = when (group) {
            BusLocationGroup.Dormitory -> Dormitory
            BusLocationGroup.Kitech -> Kitech
            else -> Shuttlecock
        }
    }
}

sealed interface BusAlternativeScenario {
    /** 상록수 · 한대앞 → 셔틀콕 · 컨벤션센터. */
    data object SangnoksuToCampus : BusAlternativeScenario

    /** 캠퍼스 → 서초 · 교대 · 강남. */
    data class CampusToSeoul(val origin: CampusOrigin, val target: BusSeoulTargetStop) : BusAlternativeScenario

    /** 캠퍼스 → 수원역. */
    data class CampusToSuwon(val origin: CampusOrigin) : BusAlternativeScenario

    /** 서초 · 교대 · 강남 → 캠퍼스. */
    data class SeoulToCampus(val stop: BusSeoulTargetStop) : BusAlternativeScenario

    /** 수원역 → 캠퍼스. */
    data object SuwonToCampus : BusAlternativeScenario

    companion object {
        /** 사당 환승이 되는 2호선 정류장. */
        val line2Stops = setOf(BusSeoulTargetStop.SEOCHO, BusSeoulTargetStop.GYODAE, BusSeoulTargetStop.GANGNAM)

        private val campusGroups = setOf(null, BusLocationGroup.Campus, BusLocationGroup.Dormitory, BusLocationGroup.Kitech)

        /** 버스 화면의 위치 그룹 · 탭에 맞는 카드. 대체 경로가 없으면 null. */
        fun resolve(group: BusLocationGroup?, tab: BusTab, seoulTarget: BusSeoulTargetStop): BusAlternativeScenario? = when {
            group == BusLocationGroup.SangnoksuHandae && tab == BusTab.City -> SangnoksuToCampus
            group in campusGroups && tab == BusTab.Seoul ->
                if (seoulTarget in line2Stops) CampusToSeoul(CampusOrigin.of(group), seoulTarget) else null
            group in campusGroups && tab == BusTab.Suwon -> CampusToSuwon(CampusOrigin.of(group))
            group == BusLocationGroup.Seocho && tab == BusTab.Seoul -> SeoulToCampus(BusSeoulTargetStop.SEOCHO)
            group == BusLocationGroup.Gyodae && tab == BusTab.Seoul -> SeoulToCampus(BusSeoulTargetStop.GYODAE)
            group == BusLocationGroup.Gangnam && tab == BusTab.Seoul -> SeoulToCampus(BusSeoulTargetStop.GANGNAM)
            group == BusLocationGroup.SuwonStation && tab == BusTab.Suwon -> SuwonToCampus
            else -> null
        }
    }
}

// ───────────────────────── 요청 ─────────────────────────

data class BusAlternativeRequest(
    val shuttleStops: List<String>,
    val subwayKeys: List<SubwayKey>,
    val bus: List<BusKey>,
) {
    data class SubwayKey(val station: String, val direction: String)

    data class BusKey(val route: Int, val stop: Int, val destinations: List<Int>)
}

// ───────────────────────── 받은 값(응답을 옮긴 것) ─────────────────────────

data class BusAlternativeSnapshot(
    /** 조회한 셔틀 정류장별 운행. */
    val shuttle: Map<String, List<ShuttleTrip>> = emptyMap(),
    /** "K449_up" → 출발. */
    val subway: Map<String, List<SubwayDeparture>> = emptyMap(),
    /** 역 ID → 노선 누적 분(API의 `minutes`). */
    val stationMinutes: Map<String, Int> = emptyMap(),
    /** "노선_정류장" → 출발. */
    val bus: Map<String, List<BusDeparture>> = emptyMap(),
) {
    /** 정류장 이름 → 지금부터 그 정류장까지의 분. */
    data class ShuttleTrip(val stops: Map<String, Int>)

    data class SubwayDeparture(val minutes: Int, val terminalId: String?, val isRealtime: Boolean)

    /** [travel]: 목적지 정류장 → 타는 시간(분). */
    data class BusDeparture(val minutes: Int, val isRealtime: Boolean, val travel: Map<Int, Int>)

    companion object {
        fun subwayKey(station: String, direction: String) = "${station}_$direction"

        fun busKey(route: Int, stop: Int) = "${route}_$stop"
    }
}

// ───────────────────────── 결과 ─────────────────────────

sealed interface BusAlternativeMode {
    data object Shuttle : BusAlternativeMode
    data class Bus(val name: String) : BusAlternativeMode
    data object Line4 : BusAlternativeMode
    data object SuinBundang : BusAlternativeMode
    data object Line2 : BusAlternativeMode
    data object Walk : BusAlternativeMode
}

data class BusAlternativeLeg(
    val mode: BusAlternativeMode,
    val from: BusAlternativePlace,
    val depart: Int,
    val arrive: Int,
    val isRealtime: Boolean,
    /** 시간표 · 실시간이 아닌 추정(고정 소요 · 대기). */
    val isEstimated: Boolean,
)

data class BusAlternativeOption(val legs: List<BusAlternativeLeg>, val destination: BusAlternativePlace) {
    val depart: Int get() = legs.firstOrNull()?.depart ?: 0
    val arrive: Int get() = legs.lastOrNull()?.arrive ?: 0
    val isEstimated: Boolean get() = legs.any { it.isEstimated }
}

// ───────────────────────── 계획 ─────────────────────────

object BusAlternativeRoute {
    const val ROUTE_10_1 = 216000068
    const val ROUTE_3102 = 216000061
    const val ROUTE_7070 = 216000104
    const val ROUTE_9090 = 200000015

    const val SANGNOKSU_STOP = 216000138
    const val CONVENTION_INBOUND = 216000378
    const val ENTRANCE_OUTBOUND = 216000070
    const val ENTRANCE_INBOUND = 216000141
    const val SUWON_STATION_OUTBOUND = 202000208
    const val SUWON_STATION_INBOUND = 202000106

    const val HANDAE_LINE4 = "K449"
    const val SANGNOKSU_LINE4 = "K448"
    const val SADANG_LINE4 = "K433"
    const val HANDAE_SUIN = "K251"
    const val SUWON_SUIN = "K245"

    /** 응답에 누적 분이 없을 때 쓰는 station.csv 값. */
    val fallbackStationMinutes = mapOf(
        HANDAE_LINE4 to 18, SANGNOKSU_LINE4 to 20, SADANG_LINE4 to 61, HANDAE_SUIN to 48, SUWON_SUIN to 71,
    )

    /** 환승 걷기(분). */
    const val SHUTTLE_SUBWAY_TRANSFER = 3
    const val BUS_SUBWAY_TRANSFER = 4
    const val LINE4_LINE2_TRANSFER = 4

    /** 한양대입구(캠퍼스 방면)에서 셔틀콕까지 걷기. */
    const val ENTRANCE_TO_CAMPUS_WALK = 12

    /** 한양대입구에서 7070 · 9090 내린 곳 → 10-1 정류장 건너기. */
    const val ENTRANCE_BUS_TRANSFER = 2

    /** 10-1 한양대입구(216000070) → 컨벤션센터. 백엔드에 소요 시간이 없어 실시간 위치로 잡은 추정값. */
    const val ENTRANCE_TO_CONVENTION_BUS_MINUTES = 5

    /** 2호선 평균 대기(몇 분 간격). 데이터가 없다. */
    const val LINE2_WAIT = 3

    private val express = listOf(ROUTE_7070 to "7070", ROUTE_9090 to "9090")

    fun line2RideMinutes(stop: BusSeoulTargetStop): Int = when (stop) {
        BusSeoulTargetStop.SEOCHO -> 4
        BusSeoulTargetStop.GYODAE -> 6
        else -> 8
    }

    fun request(scenario: BusAlternativeScenario): BusAlternativeRequest {
        val subway = BusAlternativeRequest::SubwayKey
        val bus = BusAlternativeRequest::BusKey
        return when (scenario) {
            BusAlternativeScenario.SangnoksuToCampus -> BusAlternativeRequest(
                shuttleStops = listOf("station"),
                subwayKeys = emptyList(),
                bus = listOf(bus(ROUTE_10_1, SANGNOKSU_STOP, listOf(CONVENTION_INBOUND))),
            )
            is BusAlternativeScenario.CampusToSeoul -> BusAlternativeRequest(
                shuttleStops = listOf(scenario.origin.shuttleStop),
                subwayKeys = listOf(subway(HANDAE_LINE4, "up"), subway(SANGNOKSU_LINE4, "up")),
                bus = listOf(
                    bus(ROUTE_10_1, scenario.origin.busStop, listOf(SANGNOKSU_STOP)),
                    bus(ROUTE_3102, scenario.origin.busStop, listOf(scenario.target.stopID)),
                ),
            )
            is BusAlternativeScenario.CampusToSuwon -> BusAlternativeRequest(
                shuttleStops = listOf(scenario.origin.shuttleStop),
                subwayKeys = listOf(subway(HANDAE_SUIN, "up")),
                bus = listOf(
                    bus(ROUTE_10_1, scenario.origin.busStop, emptyList()),
                    bus(ROUTE_7070, ENTRANCE_OUTBOUND, listOf(SUWON_STATION_OUTBOUND)),
                    bus(ROUTE_9090, ENTRANCE_OUTBOUND, listOf(SUWON_STATION_OUTBOUND)),
                ),
            )
            is BusAlternativeScenario.SeoulToCampus -> BusAlternativeRequest(
                shuttleStops = listOf("station"),
                subwayKeys = listOf(subway(SADANG_LINE4, "down")),
                bus = listOf(
                    bus(ROUTE_3102, scenario.stop.stopID, listOf(CONVENTION_INBOUND)),
                    bus(ROUTE_10_1, SANGNOKSU_STOP, listOf(CONVENTION_INBOUND)),
                ),
            )
            BusAlternativeScenario.SuwonToCampus -> BusAlternativeRequest(
                shuttleStops = listOf("station"),
                subwayKeys = listOf(subway(SUWON_SUIN, "down")),
                bus = listOf(
                    bus(ROUTE_7070, SUWON_STATION_INBOUND, listOf(ENTRANCE_INBOUND)),
                    bus(ROUTE_9090, SUWON_STATION_INBOUND, listOf(ENTRANCE_INBOUND)),
                    bus(ROUTE_10_1, ENTRANCE_OUTBOUND, emptyList()),
                ),
            )
        }
    }

    /** 지금 할 수 있는 경로, 빨리 도착하는 순. */
    fun options(scenario: BusAlternativeScenario, snapshot: BusAlternativeSnapshot): List<BusAlternativeOption> {
        val planner = BusAlternativePlanner(snapshot)
        val candidates = when (scenario) {
            BusAlternativeScenario.SangnoksuToCampus -> sangnoksuToCampus(planner)
            is BusAlternativeScenario.CampusToSeoul -> campusToSeoul(planner, scenario.origin, scenario.target)
            is BusAlternativeScenario.CampusToSuwon -> campusToSuwon(planner, scenario.origin)
            is BusAlternativeScenario.SeoulToCampus -> seoulToCampus(planner, scenario.stop)
            BusAlternativeScenario.SuwonToCampus -> suwonToCampus(planner)
        }
        return candidates.filterNotNull().sortedWith(compareBy({ it.arrive }, { it.depart }))
    }

    private fun sangnoksuToCampus(p: BusAlternativePlanner) = listOf(
        p.chain(BusAlternativePlace.Convention) {
            leg { p.bus(listOf(ROUTE_10_1 to "10-1"), SANGNOKSU_STOP, BusAlternativePlace.Sangnoksu, CONVENTION_INBOUND, earliest = 0) }
        },
        p.chain(BusAlternativePlace.Shuttlecock) {
            leg { p.shuttle("station", "station", "shuttlecock_i", BusAlternativePlace.Handae, earliest = 0) }
        },
    )

    private fun campusToSeoul(p: BusAlternativePlanner, origin: CampusOrigin, target: BusSeoulTargetStop) = listOf(
        p.chain(BusAlternativePlace.Seoul(target)) {
            leg { p.shuttle(origin.shuttleStop, origin.shuttleStop, "station", origin.place, earliest = 0) }
            leg { p.subway(BusAlternativeMode.Line4, HANDAE_LINE4, "up", SADANG_LINE4, BusAlternativePlace.Handae, it + SHUTTLE_SUBWAY_TRANSFER) }
            leg { p.line2(BusAlternativePlace.Sadang, target, it + LINE4_LINE2_TRANSFER) }
        },
        p.chain(BusAlternativePlace.Seoul(target)) {
            leg { p.bus(listOf(ROUTE_10_1 to "10-1"), origin.busStop, origin.busPlace, SANGNOKSU_STOP, earliest = 0) }
            leg {
                p.subway(BusAlternativeMode.Line4, SANGNOKSU_LINE4, "up", SADANG_LINE4, BusAlternativePlace.Sangnoksu, it + BUS_SUBWAY_TRANSFER)
            }
            leg { p.line2(BusAlternativePlace.Sadang, target, it + LINE4_LINE2_TRANSFER) }
        },
        p.chain(BusAlternativePlace.Seoul(target)) {
            leg { p.bus(listOf(ROUTE_3102 to "3102"), origin.busStop, origin.busPlace, target.stopID, earliest = 0) }
        },
    )

    private fun campusToSuwon(p: BusAlternativePlanner, origin: CampusOrigin) = listOf(
        p.chain(BusAlternativePlace.SuwonStation) {
            leg { p.shuttle(origin.shuttleStop, origin.shuttleStop, "station", origin.place, earliest = 0) }
            leg {
                p.subway(BusAlternativeMode.SuinBundang, HANDAE_SUIN, "up", SUWON_SUIN, BusAlternativePlace.Handae, it + SHUTTLE_SUBWAY_TRANSFER)
            }
        },
        p.chain(BusAlternativePlace.SuwonStation) {
            leg { p.walk(origin.walkPlace, origin.walkToEntranceMinutes, earliest = 0) }
            leg { p.bus(express, ENTRANCE_OUTBOUND, BusAlternativePlace.HanyangEntrance, SUWON_STATION_OUTBOUND, earliest = it) }
        },
        p.chain(BusAlternativePlace.SuwonStation) {
            leg {
                p.bus(
                    listOf(ROUTE_10_1 to "10-1"), origin.busStop, origin.busPlace, null,
                    estimatedRide = origin.busToEntranceMinutes, earliest = 0,
                )
            }
            leg { p.bus(express, ENTRANCE_OUTBOUND, BusAlternativePlace.HanyangEntrance, SUWON_STATION_OUTBOUND, earliest = it) }
        },
    )

    private fun seoulToCampus(p: BusAlternativePlanner, stop: BusSeoulTargetStop) = listOf(
        p.chain(BusAlternativePlace.Shuttlecock) {
            leg { p.line2(BusAlternativePlace.Seoul(stop), stop, earliest = 0) }
            leg { p.subway(BusAlternativeMode.Line4, SADANG_LINE4, "down", HANDAE_LINE4, BusAlternativePlace.Sadang, it + LINE4_LINE2_TRANSFER) }
            leg { p.shuttle("station", "station", "shuttlecock_i", BusAlternativePlace.Handae, it + SHUTTLE_SUBWAY_TRANSFER) }
        },
        p.chain(BusAlternativePlace.Convention) {
            leg { p.line2(BusAlternativePlace.Seoul(stop), stop, earliest = 0) }
            leg {
                p.subway(BusAlternativeMode.Line4, SADANG_LINE4, "down", SANGNOKSU_LINE4, BusAlternativePlace.Sadang, it + LINE4_LINE2_TRANSFER)
            }
            leg {
                p.bus(listOf(ROUTE_10_1 to "10-1"), SANGNOKSU_STOP, BusAlternativePlace.Sangnoksu, CONVENTION_INBOUND, it + BUS_SUBWAY_TRANSFER)
            }
        },
        p.chain(BusAlternativePlace.Convention) {
            leg { p.bus(listOf(ROUTE_3102 to "3102"), stop.stopID, BusAlternativePlace.Seoul(stop), CONVENTION_INBOUND, earliest = 0) }
        },
    )

    private fun suwonToCampus(p: BusAlternativePlanner) = listOf(
        p.chain(BusAlternativePlace.Shuttlecock) {
            leg { p.subway(BusAlternativeMode.SuinBundang, SUWON_SUIN, "down", HANDAE_SUIN, BusAlternativePlace.SuwonStation, earliest = 0) }
            leg { p.shuttle("station", "station", "shuttlecock_i", BusAlternativePlace.Handae, it + SHUTTLE_SUBWAY_TRANSFER) }
        },
        p.chain(BusAlternativePlace.Shuttlecock) {
            leg { p.bus(express, SUWON_STATION_INBOUND, BusAlternativePlace.SuwonStation, ENTRANCE_INBOUND, earliest = 0) }
            leg { p.walk(BusAlternativePlace.HanyangEntrance, ENTRANCE_TO_CAMPUS_WALK, earliest = it) }
        },
        p.chain(BusAlternativePlace.Convention) {
            leg { p.bus(express, SUWON_STATION_INBOUND, BusAlternativePlace.SuwonStation, ENTRANCE_INBOUND, earliest = 0) }
            leg {
                p.bus(
                    listOf(ROUTE_10_1 to "10-1"), ENTRANCE_OUTBOUND, BusAlternativePlace.HanyangEntrance, null,
                    estimatedRide = ENTRANCE_TO_CONVENTION_BUS_MINUTES, earliest = it + ENTRANCE_BUS_TRANSFER,
                )
            }
        },
    )

    /** [terminalId]에서 끝나는 열차가 [target]을 지나는지(역 번호는 오이도 · 인천 쪽으로 커진다). */
    fun reaches(terminalId: String?, target: String, direction: String): Boolean {
        val terminal = terminalId?.let(::stationNumber) ?: return true
        val goal = stationNumber(target) ?: return true
        return if (direction == "up") terminal <= goal else terminal >= goal
    }

    private fun stationNumber(id: String): Int? = if (id.length == 4 && id.startsWith("K")) id.drop(1).toIntOrNull() else null
}
