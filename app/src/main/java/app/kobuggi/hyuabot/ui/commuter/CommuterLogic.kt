package app.kobuggi.hyuabot.ui.commuter

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.cos
import kotlin.math.sqrt

/**
 * 통학버스 화면의 순수 로직. iOS CommuterBusLogic과 같은 규칙을 따르되, 다음 두 가지는 Android에만 있다.
 * - 하교 노선은 캠퍼스를 떠나면 더 탈 수 없으므로 [CommuterPhase.Departed]로 바꾸고,
 *   떠난 뒤 [CommuterLogic.DEPARTED_WINDOW_MINUTES]가 지나면 끝난 것으로 본다(자정까지 '이미 출발'로 남지 않게).
 * - 시각이 빠진 등교 노선은 마지막으로 알려진 시각에서 [CommuterLogic.PARTIAL_FINISH_MARGIN_MINUTES]가 지나면 끝난 것으로 본다.
 */
enum class CommuterDirection { ToCampus, FromCampus }

data class CommuterStop(
    /** HH:mm. 00:00(정해지지 않음)은 null. */
    val time: String?,
    val name: String,
    val detail: String,
    val latitude: Double,
    val longitude: Double,
) {
    val hasCoordinate: Boolean get() = latitude != 0.0
    val isCampus: Boolean get() = name.startsWith("ERICA")
}

data class CommuterRoute(val name: String, val summary: String, val stops: List<CommuterStop>) {
    val direction: CommuterDirection
        get() = if (stops.lastOrNull()?.isCampus == true) CommuterDirection.ToCampus else CommuterDirection.FromCampus
}

data class GeoPoint(val latitude: Double, val longitude: Double)

/** [periodEndDay]·[nextRunDay]는 캠퍼스 탭이 채우는 값이라 통학버스 화면은 쓰지 않는다. */
data class CommuterServiceContext(
    val date: LocalDate,
    val nowMinutes: Int,
    val periodType: String? = null,
    val periodEndDay: LocalDate? = null,
    val holidayType: String? = null,
    val nextRunDay: LocalDate? = null,
    val userLocation: GeoPoint? = null,
)

/** routeName이 null이면 자동(가까운 정류장). 노선 하나가 방향까지 정한다. */
data class CommuterSelection(
    val routeName: String? = null,
    val expanded: Boolean = false,
)

/** [Departed]: 하교 노선이 캠퍼스를 이미 떠나 더 탈 수 없다. */
enum class CommuterPhase { Off, BeforeRun, Finished, Running, Departed }

/** 노선 SegmentedButton 한 칸. */
data class CommuterRouteItem(val name: String, val summary: String, val direction: CommuterDirection, val isSelected: Boolean)

enum class CommuterHeroKind { Near, Next, First }

/** 히어로 카드: 내 근처(없으면 다음/첫) 승차 정류장의 출발과 종점 도착. [minutesLeft]가 null이면 남은 시간 대신 운행 상태를 보여 준다. */
data class CommuterHero(
    val kind: CommuterHeroKind,
    val routeName: String,
    val routeSummary: String,
    val direction: CommuterDirection,
    val phase: CommuterPhase,
    val minutesLeft: Int?,
    val stop: CommuterStop,
    val terminal: CommuterStop,
)

enum class CommuterRail { Hidden, Brand, Done, Split }
enum class CommuterDot { Near, Passed, Filled, Hollow }
enum class CommuterTag { Departure, Arrival }

data class CommuterStopRow(
    val index: Int,
    val stop: CommuterStop,
    val isNear: Boolean,
    val isPassed: Boolean,
    val tag: CommuterTag?,
    val dot: CommuterDot,
    val railTop: CommuterRail,
    /** [CommuterRail.Split]이면 위쪽은 지나온 색, 아래쪽은 남은 색 (버스 마커 기준). */
    val railBottom: CommuterRail,
    /** 현재 구간의 버스가 이 정류장과 다음 정류장 사이에 있다. */
    val hasBus: Boolean,
    /** 본문 위의 구분선: 앞 행이 일반 정류장이고 이 행도 내 근처가 아닐 때만. */
    val hasSeparator: Boolean,
)

sealed interface CommuterTimelineRow {
    /** 이전 정류장을 접은 행. 점선 레일은 버스가 이미 지나갔으면 [passed]. */
    data class Fold(val hiddenCount: Int, val passed: Boolean) : CommuterTimelineRow
    data class Stop(val row: CommuterStopRow) : CommuterTimelineRow
}

data class CommuterScreenModel(
    val routes: List<CommuterRouteItem>,
    val showsResetToNearest: Boolean,
    val autoRouteName: String?,
    val selectedRouteName: String?,
    /** 평일 학기 중 운행일이면 true. false면 히어로·버스 마커 없이 노선도만 보여 준다. */
    val running: Boolean,
    val hero: CommuterHero?,
    val rows: List<CommuterTimelineRow>,
) {
    /** 캠퍼스 탭 히어로용: 운행일이 아니면 null. */
    val summary: CommuterRouteSummary? get() = hero?.let { CommuterRouteSummary(it.routeName, it.phase) }
    val selectedDirection: CommuterDirection
        get() = routes.firstOrNull { it.isSelected }?.direction ?: CommuterDirection.ToCampus
}

data class CommuterRouteSummary(val routeName: String, val phase: CommuterPhase)

object CommuterLogic {
    val ZONE: ZoneId = ZoneId.of("Asia/Seoul")
    const val NOON_MINUTES = 720

    /** 시각이 빠진 등교 노선은 마지막으로 알려진 시각에서 이만큼 지나면 운행이 끝난 것으로 본다. */
    const val PARTIAL_FINISH_MARGIN_MINUTES = 90

    /** 하교 노선이 캠퍼스를 떠난 뒤 '이미 출발'로 보여 주는 시간. 이후에는 운행 종료로 바꾼다. */
    const val DEPARTED_WINDOW_MINUTES = 30

    fun minutes(hhmm: String): Int? {
        val parts = hhmm.split(":")
        if (parts.size != 2 && parts.size != 3) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        if (parts.size == 3 && parts[2].toIntOrNull()?.let { it in 0..59 } != true) return null
        return h * 60 + m
    }

    fun meters(from: GeoPoint, to: GeoPoint): Double {
        val r = Math.PI / 180
        val x = (to.longitude - from.longitude) * r * cos((from.latitude + to.latitude) / 2 * r)
        val y = (to.latitude - from.latitude) * r
        return sqrt(x * x + y * y) * 6_371_000
    }

    /** 서버의 기간 경계(DateTime)는 UTC 기준 날짜로 읽는다. */
    fun periodBoundaryDay(instant: java.time.ZonedDateTime): LocalDate = instant.withZoneSameInstant(java.time.ZoneOffset.UTC).toLocalDate()

    private fun isWeekend(date: LocalDate) = date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY

    fun routes(
        commute: List<CommuteInput>,
        korean: Boolean,
    ): List<CommuterRoute> = commute.mapNotNull { route ->
        val stops = route.timetable.sortedBy { it.order }.map { entry ->
            val raw = entry.time.take(5)
            CommuterStop(
                time = if (raw == "00:00") null else raw,
                name = entry.stopName ?: entry.name,
                detail = entry.stopDescription.orEmpty(),
                latitude = entry.latitude ?: 0.0,
                longitude = entry.longitude ?: 0.0,
            )
        }
        if (stops.isEmpty()) null else CommuterRoute(route.name, if (korean) route.korean else route.english, stops)
    }

    /** 쿼리 결과에서 필요한 값만 옮긴 입력. 생성된 Apollo 타입과 로직을 분리한다. */
    data class CommuteInput(val name: String, val korean: String, val english: String, val timetable: List<EntryInput>)
    data class EntryInput(
        val name: String,
        val order: Int,
        val time: String,
        val stopName: String?,
        val stopDescription: String?,
        val latitude: Double?,
        val longitude: Double?,
    )

    private data class Nearest(val routeName: String, val index: Int, val meters: Double)

    /** 한 노선 안에서 가장 가까운 승차 정류장. 등교 노선은 목적지(마지막 정류장·캠퍼스)를 뺀다. */
    private fun nearestIn(route: CommuterRoute, context: CommuterServiceContext): Nearest? {
        val location = context.userLocation ?: return null
        var near: Nearest? = null
        route.stops.forEachIndexed { index, stop ->
            val destination = route.direction == CommuterDirection.ToCampus && index == route.stops.lastIndex
            if (!destination && isBoarding(route, stop) && stop.hasCoordinate) {
                val d = meters(location, GeoPoint(stop.latitude, stop.longitude))
                if (near == null || d < near!!.meters) near = Nearest(route.name, index, d)
            }
        }
        return near
    }

    /** 그 방향의 전체 노선에서 가장 가까운 승차 정류장. 처음 열 때의 자동 노선을 고른다. */
    private fun nearestStop(routes: List<CommuterRoute>, context: CommuterServiceContext, direction: CommuterDirection): Nearest? =
        routes.filter { it.direction == direction }.mapNotNull { nearestIn(it, context) }.minByOrNull { it.meters }

    fun autoDirection(nowMinutes: Int) = if (nowMinutes < NOON_MINUTES) CommuterDirection.ToCampus else CommuterDirection.FromCampus

    /** 그 방향에서 내 근처 승차 정류장이 있는 노선, 위치가 없으면 그 방향의 첫 노선 (디버그 픽스처 dir=). */
    fun routeFor(routes: List<CommuterRoute>, context: CommuterServiceContext, direction: CommuterDirection): String? =
        nearestStop(routes, context, direction)?.routeName ?: routes.firstOrNull { it.direction == direction }?.name

    fun makeModel(routes: List<CommuterRoute>, context: CommuterServiceContext, selection: CommuterSelection): CommuterScreenModel {
        val weekend = isWeekend(context.date) || context.holidayType == "weekends"
        val semester = context.periodType == "semester"
        val running = semester && !weekend && context.holidayType != "halt"
        val autoDirection = autoDirection(context.nowMinutes)
        val near = nearestStop(routes, context, autoDirection)
        val autoRoute = near?.routeName ?: routes.firstOrNull { it.direction == autoDirection }?.name
        val current = routes.firstOrNull { it.name == (selection.routeName ?: autoRoute) }
            ?: routes.firstOrNull { it.name == autoRoute }
            ?: routes.firstOrNull()
        val reset = selection.routeName != null && current?.name != autoRoute
        val items = routes.map { CommuterRouteItem(it.name, it.summary, it.direction, it.name == current?.name) }
        if (current == null || current.stops.isEmpty()) {
            return CommuterScreenModel(items, reset, autoRoute, null, running, null, emptyList())
        }
        // 처음 열 때는 전체 노선에서 가장 가까운 정류장, 노선을 고른 뒤에는 그 노선 안에서 가장 가까운 정류장이다.
        val nearHere = nearestIn(current, context)
        val (hero, rows) = timeline(current, context, selection, running, nearHere)
        return CommuterScreenModel(items, reset, autoRoute, current.name, running, hero, rows)
    }

    private fun currentSegment(stops: List<CommuterStop>, phase: CommuterPhase, partial: Boolean, now: Int): Int {
        if ((phase != CommuterPhase.Running && phase != CommuterPhase.Departed) || partial) return -1
        for (i in 0 until stops.lastIndex) {
            val a = minutes(stops[i].time.orEmpty()) ?: 0
            val b = minutes(stops[i + 1].time.orEmpty()) ?: 0
            if (now in a until b) return i
        }
        return -1
    }

    private fun isBoarding(route: CommuterRoute, stop: CommuterStop) =
        if (route.direction == CommuterDirection.ToCampus) !stop.isCampus else stop.isCampus

    private fun timeline(
        current: CommuterRoute,
        context: CommuterServiceContext,
        selection: CommuterSelection,
        running: Boolean,
        nearHere: Nearest?,
    ): Pair<CommuterHero?, List<CommuterTimelineRow>> {
        val stops = current.stops
        val last = stops.lastIndex
        val partial = stops.any { it.time == null }
        val firstMinutes = minutes(stops[0].time.orEmpty()) ?: 0
        val lastMinutes = minutes(stops[last].time.orEmpty())
        val fromCampus = current.direction == CommuterDirection.FromCampus
        // 하교: 캠퍼스 승차 정류장 중 마지막 출발 시각. 시각이 없으면 떠난 시점을 알 수 없다.
        val leaves = if (fromCampus) boardingDeparture(current) else null
        // 등교: 시각이 하나도 없으면 끝난 시점을 알 수 없으므로 '운행 중'으로 둔다.
        val lastKnown = if (partial && !fromCampus) lastKnownMinutes(stops) else null
        val phase = when {
            !running -> CommuterPhase.Off
            context.nowMinutes < firstMinutes -> CommuterPhase.BeforeRun
            !partial && context.nowMinutes >= (lastMinutes ?: 0) -> CommuterPhase.Finished
            leaves != null && context.nowMinutes >= leaves + DEPARTED_WINDOW_MINUTES -> CommuterPhase.Finished
            leaves != null && context.nowMinutes >= leaves -> CommuterPhase.Departed
            lastKnown != null && context.nowMinutes >= lastKnown + PARTIAL_FINISH_MARGIN_MINUTES -> CommuterPhase.Finished
            else -> CommuterPhase.Running
        }
        val segment = currentSegment(stops, phase, partial, context.nowMinutes)
        val hero = if (running) hero(current, phase, context.nowMinutes, nearHere?.index) else null
        return hero to timelineRows(current, phase, segment, nearHere?.index, selection.expanded)
    }

    private fun boardingDeparture(route: CommuterRoute): Int? = lastKnownMinutes(route.stops.filter { isBoarding(route, it) })

    private fun lastKnownMinutes(stops: List<CommuterStop>): Int? =
        stops.mapNotNull { stop -> stop.time?.let { minutes(it) } }.maxOrNull()

    /** 히어로 정류장: 내 근처 → 지금 이후 첫 승차 정류장(운행 전·중) → 첫 정류장. */
    private fun hero(current: CommuterRoute, phase: CommuterPhase, now: Int, nearIndex: Int?): CommuterHero {
        val stops = current.stops
        var index: Int
        val kind: CommuterHeroKind
        if (nearIndex != null) {
            index = nearIndex
            kind = CommuterHeroKind.Near
        } else {
            index = if (phase == CommuterPhase.Running || phase == CommuterPhase.BeforeRun) {
                stops.indices.firstOrNull { i ->
                    val m = minutes(stops[i].time.orEmpty())
                    m != null && isBoarding(current, stops[i]) && m >= now
                } ?: -1
            } else {
                -1
            }
            if (index < 0) index = 0
            kind = if (index == 0) CommuterHeroKind.First else CommuterHeroKind.Next
        }
        val stop = stops[index]
        val at = minutes(stop.time.orEmpty())
        val left = if (at != null && at - now >= 0 && phase != CommuterPhase.Finished && phase != CommuterPhase.Departed) at - now else null
        return CommuterHero(kind, current.name, current.summary, current.direction, phase, left, stop, stops.last())
    }

    private fun timelineRows(
        current: CommuterRoute,
        phase: CommuterPhase,
        segment: Int,
        nearIndex: Int?,
        expanded: Boolean,
    ): List<CommuterTimelineRow> {
        val stops = current.stops
        val direction = current.direction
        val last = stops.lastIndex
        var anchor = nearIndex ?: segment
        if (segment >= 0 && nearIndex != null) anchor = minOf(segment + 1, nearIndex)
        val foldTo = if (!expanded && anchor > 2) anchor - 1 else 0
        val rows = mutableListOf<CommuterTimelineRow>()
        if (foldTo > 0) rows += CommuterTimelineRow.Fold(foldTo, passed = segment >= 0)
        var previousIsPlain = false
        for (index in foldTo..last) {
            val stop = stops[index]
            val campus = stop.isCampus
            // 하교 버스가 떠났으면 시각을 모르는 구간이라도 캠퍼스 승차 정류장은 지나간 것으로 그린다.
            val departedHere = phase == CommuterPhase.Departed && isBoarding(current, stop)
            val passed = phase == CommuterPhase.Finished || departedHere || (segment >= 0 && index <= segment)
            // 떠난 정류장은 내 근처여도 강조하지 않고 지나간 정류장처럼 흐리게 그린다(더 탈 수 없다).
            val isNear = nearIndex == index && !departedHere
            val dot = when {
                isNear -> CommuterDot.Near
                passed -> CommuterDot.Passed
                campus || index == 0 -> CommuterDot.Filled
                else -> CommuterDot.Hollow
            }
            val tag = when {
                campus -> if (direction == CommuterDirection.ToCampus) CommuterTag.Arrival else CommuterTag.Departure
                index == 0 -> CommuterTag.Departure
                else -> null
            }
            val hasBus = index == segment
            val traveledBottom = phase == CommuterPhase.Finished || (segment >= 0 && index < segment)
            val top = when {
                index == 0 -> CommuterRail.Hidden
                passed -> CommuterRail.Done
                else -> CommuterRail.Brand
            }
            val bottom = when {
                index == last -> CommuterRail.Hidden
                hasBus -> CommuterRail.Split
                traveledBottom -> CommuterRail.Done
                else -> CommuterRail.Brand
            }
            rows += CommuterTimelineRow.Stop(
                CommuterStopRow(index, stop, isNear, passed, tag, dot, top, bottom, hasBus, hasSeparator = previousIsPlain && !isNear),
            )
            previousIsPlain = !isNear
        }
        return rows
    }
}
