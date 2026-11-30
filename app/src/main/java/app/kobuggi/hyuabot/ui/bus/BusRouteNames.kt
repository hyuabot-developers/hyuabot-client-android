package app.kobuggi.hyuabot.ui.bus

import app.kobuggi.hyuabot.ui.bus.realtime.BusSeoulTargetStop

/** 시간표 화면이 받은 (정류장, 노선 ID)로 노선 이름을 찾는다. 시간표가 빈 노선(9090)도 이름을 보여 주기 위해서다. */
internal fun busRouteNamesFor(stopId: Int, routeIds: List<Int>): List<String> {
    val layouts = (listOf<BusLocationGroup?>(null) + BusLocationGroup.entries).map { BusRealtimeLayout.forGroup(it, BusSeoulTargetStop.GANGNAM) }
    val spec = layouts.flatMap { it.allSections }.firstOrNull { it.stopId == stopId && it.routeIds == routeIds }
        ?: layouts.flatMap { it.allSections }.firstOrNull { it.stopId == stopId && it.routeIds.any { id -> id in routeIds } }
    return spec?.routeNames.orEmpty()
}
