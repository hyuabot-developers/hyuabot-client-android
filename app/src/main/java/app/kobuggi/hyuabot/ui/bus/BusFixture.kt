package app.kobuggi.hyuabot.ui.bus

import android.os.Bundle
import app.kobuggi.hyuabot.BuildConfig
import app.kobuggi.hyuabot.ui.bus.realtime.BusSeoulTargetStop
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** 디버그 전용 고정 화면. `hyuabot://debug/bus?state=seoul`처럼 부른다(iOS 디버그 픽스처를 옮김). */
internal object BusFixture {
    /** 시트 픽스처가 열어 둘 시트. */
    enum class Sheet { Settings, Stop, Log, Help, Approach }

    data class Realtime(
        val state: BusUiState,
        val layout: BusRealtimeLayout,
        val tab: BusTab,
        val sheet: Sheet? = null,
    )

    data class Timetable(
        val state: BusTimetableUiState,
        val stopId: Int,
        val routeNames: List<String>,
        val now: LocalDateTime,
    )

    /** 디버그 빌드에서 `busFixture` 인자(딥링크 쿼리)의 `state=` 값. 릴리스 빌드이거나 인자가 없으면 null. */
    fun stateName(arguments: Bundle?): String? =
        arguments?.getString("busFixture")?.takeIf { BuildConfig.DEBUG && it.isNotEmpty() }
            ?.substringAfter("state=")?.substringBefore("&")

    private val Gangnam = BusSeoulTargetStop.GANGNAM
    private val Today: LocalDate = LocalDate.now()

    /** 픽스처 노선 이름 → 서버 노선 ID. */
    private val routeIds = mapOf(
        "10-1" to BusRealtimeLayout.ROUTE_10_1, "3102" to BusRealtimeLayout.ROUTE_3102, "3100" to BusRealtimeLayout.ROUTE_3100,
        "3101" to BusRealtimeLayout.ROUTE_3101, "3100N" to BusRealtimeLayout.ROUTE_3100N, "7070" to BusRealtimeLayout.ROUTE_7070,
        "9090" to BusRealtimeLayout.ROUTE_9090, "50" to BusRealtimeLayout.ROUTE_50, "62" to BusRealtimeLayout.ROUTE_62,
        "80A" to BusRealtimeLayout.ROUTE_80A, "80B" to BusRealtimeLayout.ROUTE_80B, "4-1" to BusRealtimeLayout.ROUTE_4_1,
    )

    private fun arrival(route: String, minutes: Int, stops: Int?, seats: BusSeats, eta: LocalTime? = null, realtime: Boolean = true) =
        BusArrivalRow(
            route = route,
            routeId = routeIds.getValue(route),
            isRealtime = realtime,
            stopsBefore = stops,
            minutes = minutes,
            isSoon = realtime && ((stops ?: 99) <= 1 || minutes <= 1),
            seats = seats,
            destinationArrival = eta,
        )

    private fun at(hour: Int, minute: Int): LocalTime = LocalTime.of(hour, minute)

    private fun cardRows(spec: BusSectionSpec): List<BusArrivalRow> = when (spec.routeNames.first()) {
        "10-1" -> if (spec.stopId == 216000379) {
            listOf(
                arrival("10-1", 11, 7, BusSeats.Unknown, at(14, 25)),
                arrival("10-1", 24, 14, BusSeats.Unknown, at(14, 38)),
                arrival("10-1", 41, null, BusSeats.Unknown, at(14, 55), realtime = false),
            )
        } else {
            listOf(
                arrival("10-1", 22, 14, BusSeats.Unknown, at(14, 35)),
                arrival("10-1", 37, null, BusSeats.Unknown, at(14, 50), realtime = false),
            )
        }
        "3102" -> listOf(
            arrival("3102", 4, 2, BusSeats.Available(22), at(15, 5)),
            arrival("3102", 19, 9, BusSeats.Available(38), at(15, 20)),
            arrival("3102", 34, null, BusSeats.Unknown, at(15, 35), realtime = false),
        )
        "3100" -> listOf(
            arrival("3101", 10, 7, BusSeats.Available(41), at(15, 11)),
            arrival("3100", 16, 11, BusSeats.Available(9), at(15, 17)),
            arrival("3100N", 52, null, BusSeats.Unknown, at(15, 53), realtime = false),
        )
        "7070" -> listOf(
            arrival("7070", 6, 4, BusSeats.Available(14)),
            arrival("9090", 9, 6, BusSeats.Full),
            arrival("7070", 18, 11, BusSeats.Available(30)),
            arrival("9090", 25, 13, BusSeats.Available(2)),
            arrival("7070", 33, null, BusSeats.Unknown, realtime = false),
            arrival("7070", 48, null, BusSeats.Unknown, realtime = false),
            arrival("9090", 62, null, BusSeats.Unknown, realtime = false),
        )
        else -> listOf(arrival(spec.routeNames.first(), 8, 5, BusSeats.Unknown), arrival(spec.routeNames.first(), 21, 12, BusSeats.Unknown))
    }

    private fun screenModel(layout: BusRealtimeLayout, late: Boolean = false, notices: Boolean = true): BusScreenModel {
        val tabs = BusTab.entries.associateWith { tab ->
            val cards = layout.sections(tab).map { spec ->
                val rows = if (late) emptyList() else cardRows(spec).take(BusDisplayLogic.rowLimit(tab))
                BusCardModel(spec, rows)
            }
            BusTabModel(cards, BusDisplayLogic.heroEntries(cards))
        }
        val list = if (notices) {
            listOf(
                BusNotice("한양대 ERICA 앞 정류장 임시 이전 안내", ""),
                BusNotice("3102번 노선 일부 시간대 증차 운행", ""),
                BusNotice("설 연휴 기간 운행 시간 변경 안내", ""),
            )
        } else {
            emptyList()
        }
        return BusScreenModel(tabs, list)
    }

    fun realtime(name: String): Realtime? {
        val base = BusRealtimeLayout.forGroup(null, Gangnam)
        fun ready(layout: BusRealtimeLayout, tab: BusTab, late: Boolean = false, sheet: Sheet? = null) =
            Realtime(BusUiState.Ready(screenModel(layout, late)), layout, tab, sheet)
        return when (name) {
            "default", "city" -> ready(base, BusTab.City)
            "seoul" -> ready(base, BusTab.Seoul)
            "suwon" -> ready(base, BusTab.Suwon)
            "campus" -> BusRealtimeLayout.forGroup(BusLocationGroup.Campus, Gangnam).let { ready(it, it.defaultTab) }
            "artist" -> BusRealtimeLayout.forGroup(BusLocationGroup.Artist, Gangnam).let { ready(it, it.defaultTab) }
            "gangnam" -> BusRealtimeLayout.forGroup(BusLocationGroup.Gangnam, Gangnam).let { ready(it, it.defaultTab) }
            "late" -> ready(base, BusTab.City, late = true)
            "loading" -> Realtime(BusUiState.Loading, base, BusTab.City)
            "error" -> Realtime(BusUiState.Failed, base, BusTab.City)
            "settings" -> ready(base, BusTab.City, sheet = Sheet.Settings)
            "stop" -> ready(base, BusTab.Seoul, sheet = Sheet.Stop)
            "log" -> ready(base, BusTab.Seoul, sheet = Sheet.Log)
            "help" -> ready(base, BusTab.City, sheet = Sheet.Help)
            "approach" -> ready(base, BusTab.Seoul, sheet = Sheet.Approach)
            else -> null
        }
    }

    fun stopSheet(): BusSheetState<BusStopSheetModel> = BusSheetState.Ready(
        BusStopSheetModel(
            stopName = "한양대정문",
            latitude = 37.3007667,
            longitude = 126.8372333,
            routes = listOf(
                BusRouteRunning(
                    "3100",
                    BusRunningEntry(at(5, 10), at(23, 30), "강남역우리은행"),
                    BusRunningEntry(at(6, 40), at(0, 40), "새솔고"),
                    typeCode = "11",
                    typeName = "직행좌석형시내버스",
                    company = BusRouteCompany("경원여객", "031-492-2260"),
                ),
                BusRouteRunning(
                    "3101",
                    BusRunningEntry(at(5, 20), at(23, 10), "강남역우리은행"),
                    BusRunningEntry(at(6, 20), at(23, 50), "새솔고"),
                    typeCode = "11",
                    typeName = "직행좌석형시내버스",
                    company = BusRouteCompany("경원여객", "031-492-2260"),
                ),
                BusRouteRunning(
                    "3100N",
                    BusRunningEntry(at(0, 5), at(0, 45), "강남역"),
                    BusRunningEntry(at(0, 5), at(0, 45), "새솔고"),
                    typeCode = "11",
                    typeName = "직행좌석형시내버스",
                    company = BusRouteCompany("경원여객", ""),
                ),
            ),
        ),
    )

    /** 버스 위치 픽스처가 열 노선: 카드 첫 실시간 행의 노선(없으면 카드 첫 노선). */
    fun approachTarget(spec: BusSectionSpec): Pair<Int, String> =
        cardRows(spec).firstNotNullOfOrNull { row -> BusApproachLogic.routeIdFor(row)?.let { it to row.route } }
            ?: (spec.routeIds.first() to spec.routeNames.first())

    /**
     * 가까운 순 10개: 인덱스 2(3전, 22석) · 8(9전, 두 대 → '9전 · 2대')에 버스. 창은 10개(인덱스 0–9)이고,
     * 버스 양옆 1('(미정차)', 회색) · 3 · 7 · 9는 남고 4–6만 '⋮' 한 줄로 접힌다. '한양대입구'가 두 번(0 · 2) 나온다.
     */
    fun approachSheet(): BusSheetState<BusApproachSheetModel> {
        val names = listOf(
            "한양대입구", "경기테크노파크(미정차)", "한양대입구", "해양중학교", "푸르지오6차후문",
            "한국해양과학기술원", "협성연립삼거리(경유)", "안산갈대습지", "그랑시티자이2차건너편", "그랑시티자이1차건너편",
        )
        val vehicles = mapOf(
            2 to listOf(BusApproachVehicle(BusSeats.Available(22))),
            8 to listOf(BusApproachVehicle(BusSeats.Unknown), BusApproachVehicle(BusSeats.Available(31))),
        )
        val stations = names.mapIndexed { index, name ->
            BusApproachStation(sequence = 40 - index, name = name, vehicles = vehicles[index].orEmpty())
        }
        return BusSheetState.Ready(BusApproachSheetModel("한양대ERICA컨벤션센터", stations))
    }

    fun logSheet(): BusSheetState<BusDepartureLogModel> {
        val dates = BusDisplayLogic.logColumnDates(Today)
        fun times(vararg hm: Pair<Int, Int>) = hm.map { at(it.first, it.second) }
        return BusSheetState.Ready(
            BusDepartureLogModel(
                dates,
                listOf(
                    times(8 to 12, 9 to 5, 10 to 40, 12 to 20, 14 to 10, 15 to 45, 18 to 30),
                    emptyList(),
                    times(8 to 5, 9 to 18, 11 to 2, 13 to 25, 14 to 52, 16 to 8, 19 to 40),
                ),
            ),
        )
    }

    private fun gen(from: Int, to: Int, step: Int, route: String, weekday: String): List<BusTimetableItem> =
        (from..to step step).map { BusTimetableItem(route, weekday, LocalTime.of((it / 60) % 24, it % 60)) }

    fun timetable(name: String): Timetable? {
        fun ready(items: List<BusTimetableItem>) = BusTimetableUiState.Ready(BusTimetableModel(items))
        val now = LocalDateTime.of(Today, at(14, 2))
        fun uniform(route: String, from: Int, to: Int, step: Int) =
            listOf("weekdays", "saturday", "sunday").flatMap { gen(from, to, step, route, it) }
        return when (name) {
            "default" -> Timetable(ready(uniform("10-1", 330, 1410, 22)), 216000379, listOf("10-1"), now)
            "saturday" -> Timetable(ready(uniform("3102", 310, 1440, 35)), 216000379, listOf("3102"), now)
            "merged" -> Timetable(
                ready(uniform("3100", 340, 1400, 40) + uniform("3101", 360, 1380, 45) + gen(1425, 1485, 60, "3100N", "weekdays")),
                216000719,
                listOf("3100", "3101", "3100N"),
                now,
            )
            "empty" -> Timetable(ready(emptyList()), 216000070, listOf("9090"), now)
            "late" -> Timetable(
                ready(uniform("10-1", 330, 1410, 22)),
                216000379,
                listOf("10-1"),
                LocalDateTime.of(Today, at(23, 50)),
            )
            "loading" -> Timetable(BusTimetableUiState.Loading, 216000379, listOf("10-1"), now)
            "error" -> Timetable(BusTimetableUiState.Failed, 216000379, listOf("10-1"), now)
            else -> null
        }
    }
}
