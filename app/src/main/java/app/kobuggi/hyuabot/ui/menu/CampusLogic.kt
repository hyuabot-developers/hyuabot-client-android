package app.kobuggi.hyuabot.ui.menu

import app.kobuggi.hyuabot.ui.calendar.CalendarBadge
import app.kobuggi.hyuabot.ui.calendar.CalendarEvent
import app.kobuggi.hyuabot.ui.calendar.CalendarLayoutLogic
import app.kobuggi.hyuabot.ui.commuter.CommuterDirection
import app.kobuggi.hyuabot.ui.commuter.CommuterLogic
import app.kobuggi.hyuabot.ui.commuter.CommuterPhase
import app.kobuggi.hyuabot.ui.commuter.CommuterRoute
import app.kobuggi.hyuabot.ui.commuter.CommuterSelection
import app.kobuggi.hyuabot.ui.commuter.CommuterServiceContext
import app.kobuggi.hyuabot.ui.commuter.GeoPoint
import java.time.LocalDate

/** 일정 배지: 진행 중(시작일이 오늘이거나 지남) 또는 D-n. */
sealed interface CampusEventBadge {
    data object Ongoing : CampusEventBadge

    data class Days(val days: Int) : CampusEventBadge
}

data class CampusEvent(
    val id: Int,
    val title: String,
    val category: String,
    val start: LocalDate,
    val end: LocalDate,
    val badge: CampusEventBadge,
) {
    /** `분류 · M.dd` 또는 `분류 · M.dd – M.dd`. */
    val meta: String get() = CalendarLayoutLogic.metaText(category, start, end)
}

/** 통학버스 히어로: 가까운 정류장의 출발과 캠퍼스(또는 종점)의 도착. */
data class CampusCommuterHero(
    val routeName: String,
    val routeSummary: String,
    val running: Boolean,
    val departTime: String,
    val departStop: String,
    val arriveTime: String,
    val arriveStop: String,
    /** 하교 버스가 캠퍼스를 이미 떠났다. 히어로는 남기되 탈 수 없다고 보여 준다. */
    val departed: Boolean = false,
)

/** 히어로 자리에 그릴 내용. */
sealed interface CampusHero {
    data object Loading : CampusHero

    data object Failed : CampusHero

    data class Commuter(val hero: CampusCommuterHero) : CampusHero

    /** 첫 일정이 큰 글자, 나머지(최대 2건)는 접힌 행. */
    data class Events(val first: CampusEvent, val rest: List<CampusEvent>) : CampusHero

    data object None : CampusHero
}

enum class CommuterLoadState { Loading, Failed, Ready }

object CampusLogic {
    const val ERICA_CAMPUS_ID = 2
    const val EVENT_LIMIT = 3
    const val TWO_COLUMN_FONT_SCALE = 1.3f

    /** 서울 캠퍼스(1)만 통학버스가 없다. 저장 값이 없거나(0) 알 수 없으면 ERICA. */
    fun hasCommuter(campusID: Int): Boolean = campusID != 1

    /** 글꼴 배율이 1.3 이상이면 도구 4열을 2열로 바꾼다. */
    fun toolColumns(fontScale: Float): Int = if (fontScale >= TWO_COLUMN_FONT_SCALE) 2 else 4

    /** 오늘 이후(진행 중 포함) 일정을 시작일 오름차순 3건까지. */
    fun upcomingEvents(events: List<CalendarEvent>, today: LocalDate): List<CampusEvent> =
        CalendarLayoutLogic.panelEvents(events, null, today).take(EVENT_LIMIT).map { event ->
            CampusEvent(
                id = event.id,
                title = event.title,
                category = event.categoryName,
                start = event.start,
                end = event.end,
                badge = when (val badge = CalendarLayoutLogic.badge(event, today)) {
                    is CalendarBadge.Days -> CampusEventBadge.Days(badge.days)
                    else -> CampusEventBadge.Ongoing
                },
            )
        }

    /**
     * 위치로 고른 노선(위치 없음·시간 초과는 방향의 첫 노선)의 출발·도착.
     * 출발 정류장은 위치가 있으면 가장 가까운 승차 정류장, 없으면 노선의 첫 정류장이다.
     * 오늘 운행하지 않거나 양방향 모두 끝났으면 null이라서 학사일정 히어로로 바뀐다.
     */
    fun commuterHero(routes: List<CommuterRoute>, context: CommuterServiceContext): CampusCommuterHero? {
        var model = CommuterLogic.makeModel(routes, context, CommuterSelection())
        var summary = model.summary ?: return null
        if (summary.phase == CommuterPhase.Off) return null
        if (summary.phase == CommuterPhase.Finished) {
            // 자동 방향(정오 전 등교 · 후 하교)의 마지막 버스가 이미 끝났으면 반대 방향 노선으로 넘긴다(오전 9시에 등교 버스가 끝난 뒤 하교 버스 등).
            val other = if (model.selectedDirection == CommuterDirection.ToCampus) CommuterDirection.FromCampus else CommuterDirection.ToCampus
            val name = CommuterLogic.routeFor(routes, context, other) ?: return null
            model = CommuterLogic.makeModel(routes, context, CommuterSelection(routeName = name))
            summary = model.summary ?: return null
            if (summary.phase == CommuterPhase.Off || summary.phase == CommuterPhase.Finished) return null
        }
        val route = routes.firstOrNull { it.name == summary.routeName && it.direction == model.selectedDirection } ?: return null
        val first = route.stops.firstOrNull() ?: return null
        val last = route.stops.last()
        val depart = nearestBoarding(route, context.userLocation) ?: first
        return CampusCommuterHero(
            routeName = route.name,
            routeSummary = route.summary,
            running = summary.phase == CommuterPhase.Running,
            departed = summary.phase == CommuterPhase.Departed,
            departTime = depart.time ?: PLACEHOLDER,
            departStop = depart.name,
            arriveTime = last.time ?: PLACEHOLDER,
            arriveStop = last.name,
        )
    }

    private fun nearestBoarding(route: CommuterRoute, location: GeoPoint?) =
        location?.let { here ->
            route.stops
                .filter { !it.isCampus && it.hasCoordinate }
                .minByOrNull { CommuterLogic.meters(here, GeoPoint(it.latitude, it.longitude)) }
        }

    fun hero(
        hasCommuter: Boolean,
        commuterLoad: CommuterLoadState,
        commuter: CampusCommuterHero?,
        events: List<CampusEvent>,
    ): CampusHero {
        if (hasCommuter) {
            when (commuterLoad) {
                CommuterLoadState.Loading -> return CampusHero.Loading
                CommuterLoadState.Failed -> return CampusHero.Failed
                CommuterLoadState.Ready -> if (commuter != null) return CampusHero.Commuter(commuter)
            }
        }
        val first = events.firstOrNull() ?: return CampusHero.None
        return CampusHero.Events(first, events.drop(1))
    }

    /** 다가오는 일정 카드는 통학버스 히어로(불러오는 중·실패 포함)일 때만 보인다. */
    fun showsEventCard(hero: CampusHero, hasCommuter: Boolean, events: List<CampusEvent>): Boolean =
        hasCommuter && hero !is CampusHero.Events && events.isNotEmpty()

    const val PLACEHOLDER = "—"
}
