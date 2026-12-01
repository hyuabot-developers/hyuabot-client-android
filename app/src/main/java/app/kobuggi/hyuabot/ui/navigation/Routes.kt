package app.kobuggi.hyuabot.ui.navigation

import kotlin.reflect.KClass
import kotlinx.serialization.Serializable

/**
 * Type-safe destinations of the single Compose [androidx.navigation.compose.NavHost].
 *
 * Tab graphs ([ShuttleGraph] … [CampusGraph]) hold their own back stack; push screens carry the
 * arguments that used to live in `nav_graph.xml`.
 */
@Serializable object ShuttleGraph

@Serializable object BusGraph

@Serializable object SubwayGraph

@Serializable object CafeteriaGraph

@Serializable object CampusGraph

@Serializable
data class ShuttleRoute(val stop: String = "", val to: String = "", val fixture: String = "")

@Serializable
/** [from]은 출발 정류장 ID(`dormitory_o` 등), [to]는 도착 방면 키(`STATION` · `TERMINAL` · `JUNGANG` · `CAMPUS`). */
data class ShuttleTimetableRoute(val from: String = "dormitory_o", val to: String = "STATION", val fixture: String = "")

@Serializable
data class BusRoute(val fixture: String = "")

@Serializable
data class BusTimetableRoute(
    val stopID: Int = 0,
    val firstRouteID: Int = 0,
    val secondRouteID: Int = 0,
    val thirdRouteID: Int = 0,
    val fixture: String = "",
)

@Serializable
data class SubwayRoute(val fixture: String = "")

@Serializable
data class SubwayTimetableRoute(val stationID: String = "K449", val heading: String = "up", val fixture: String = "")

@Serializable
data class CafeteriaRoute(val tab: String = "", val fixture: String = "")

@Serializable
data class CampusRoute(val fixture: String = "")

@Serializable
data class CommuterRoute(val fixture: String = "")

@Serializable
data class ReadingRoomRoute(val fixture: String = "")

@Serializable
data class MapRoute(
    val fixture: String = "",
    val focusOffice: Boolean = false,
    val focusName: String = "",
    val focusLat: Double = 0.0,
    val focusLng: Double = 0.0,
)

@Serializable
data class CalendarRoute(val fixture: String = "")

@Serializable object ContactRoute

@Serializable object SettingRoute

@Serializable object LicensesRoute

@Serializable
data class InquiryRoute(
    val entryScreen: String = "campus",
    val entryScreenName: String = "캠퍼스",
    val fixture: String = "",
)

/** 공지·웹뷰 시트(다이얼로그 목적지). [title]이 비면 기본 제목. */
@Serializable
data class NoticeRoute(val title: String = "", val url: String = "")

/** The five bottom-bar tabs, in bar order. */
enum class TopLevelTab(val graph: Any, val root: KClass<*>) {
    Shuttle(ShuttleGraph, ShuttleRoute::class),
    Bus(BusGraph, BusRoute::class),
    Subway(SubwayGraph, SubwayRoute::class),
    Cafeteria(CafeteriaGraph, CafeteriaRoute::class),
    Campus(CampusGraph, CampusRoute::class),
}
