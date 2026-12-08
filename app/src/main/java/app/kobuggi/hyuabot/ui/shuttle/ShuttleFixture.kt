package app.kobuggi.hyuabot.ui.shuttle

import android.os.Bundle
import app.kobuggi.hyuabot.BuildConfig
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.util.TransitRow
import app.kobuggi.hyuabot.util.TransitVehicleType
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * 디버그 전용 고정 화면. `hyuabot://debug/shuttle?fixture=expand`처럼 부른다.
 * 모든 이름이 같은 [ShuttleDisplayLogic]을 고정 `now`로 거치므로 실제 규칙 그대로 그려진다.
 * 다크 · 큰 글꼴은 기기 설정으로 본다(`cmd uimode night yes`, `settings put system font_scale 1.65`).
 */
internal object ShuttleFixture {
    /** 시트 픽스처가 열어 둘 시트. */
    enum class Sheet { Settings, Stop, Via, Alarm, AltStop, Help }

    class Realtime(
        val state: ShuttleUiState,
        val stop: ShuttleStop,
        val settings: ShuttleSettings,
        val locationMode: ShuttleLocationMode = ShuttleLocationMode.Nearest,
        val presence: ShuttlePresence? = null,
        val expandedKey: String? = null,
        val diagram: Set<ShuttleDirection> = emptySet(),
        val sheet: OpenSheet? = null,
    )

    /** 디버그 빌드에서 `shuttleFixture` 인자(딥링크 `fixture=` 값). 릴리스 빌드이거나 없으면 null. */
    fun name(arguments: Bundle?): String? = arguments?.getString("shuttleFixture")?.takeIf { BuildConfig.DEBUG && it.isNotEmpty() }

    private val Wednesday: LocalDateTime = LocalDateTime.of(2026, 11, 25, 14, 2)
    private val Saturday: LocalDateTime = LocalDateTime.of(2026, 11, 28, 14, 0)

    private val Locations = mapOf(
        "dormitory_o" to ShuttleLatLng(37.2955, 126.8365),
        "shuttlecock_o" to ShuttleLatLng(37.2977, 126.8350),
        "station" to ShuttleLatLng(37.3089, 126.8530),
        "terminal" to ShuttleLatLng(37.3153, 126.8403),
        "jungang_stn" to ShuttleLatLng(37.3153, 126.8392),
        "shuttlecock_i" to ShuttleLatLng(37.2975, 126.8352),
    )

    private val Notices = listOf(
        ShuttleNotice("12월 셔틀버스 운행 시간표가 변경됩니다", ""),
        ShuttleNotice("기말고사 기간 셔틀버스 증차 안내", ""),
    )

    // ───────────────────────── 시간표(주중 하루치) ─────────────────────────

    private class Run(val tag: String, val name: String, val start: LocalTime, val stops: List<Pair<String, Int>>)

    private fun runs(tag: String, name: String, from: Int, to: Int, every: Int, vararg stops: Pair<String, Int>) =
        (from..to step every).map { Run(tag, name, LocalTime.of(it / 60, it % 60), stops.toList()) }

    private fun hm(hour: Int, minute: Int = 0) = hour * 60 + minute

    private fun weekdayRuns(jungangUntil: Int = hm(22, 50), until: Int = hm(22, 50)): List<Run> =
        runs("DH", "10DH", hm(7), until, 12, "dormitory_o" to 0, "shuttlecock_o" to 2, "station" to 10) +
            runs("DY", "10DY", hm(7, 10), until, 30, "dormitory_o" to 0, "shuttlecock_o" to 2, "terminal" to 14) +
            runs("DJ", "10DJ", hm(7, 20), jungangUntil, 40, "dormitory_o" to 0, "shuttlecock_o" to 2, "station" to 10, "jungang_stn" to 25) +
            runs("C", "10C", hm(7, 5), until, 20, "dormitory_o" to 0, "shuttlecock_o" to 2, "station" to 10, "terminal" to 20, "shuttlecock_i" to 33, "dormitory_i" to 36) +
            runs("DH", "10D", hm(7), until, 15, "station" to 0, "shuttlecock_i" to 8, "dormitory_i" to 10) +
            runs("DH", "10S", hm(7, 7), until, 30, "station" to 0, "shuttlecock_i" to 8) +
            runs("DJ", "10D", hm(7, 12), jungangUntil, 40, "jungang_stn" to 0, "station" to 12, "shuttlecock_i" to 20, "dormitory_i" to 22) +
            runs("DY", "10D", hm(7, 9), until, 20, "terminal" to 0, "shuttlecock_i" to 12, "dormitory_i" to 14) +
            runs("DY", "10S", hm(7, 19), until, 40, "terminal" to 0, "shuttlecock_i" to 12)

    private fun weekendRuns(): List<Run> =
        runs("C", "10C", hm(8), hm(21), 40, "dormitory_o" to 0, "shuttlecock_o" to 2, "station" to 10, "terminal" to 20, "shuttlecock_i" to 33, "dormitory_i" to 36) +
            runs("DH", "10D", hm(8, 10), hm(21), 60, "station" to 0, "shuttlecock_i" to 8, "dormitory_i" to 10)

    private fun feeds(runs: List<Run>): Map<ShuttleStop, ShuttleStopFeed> = ShuttleStop.entries.associateWith { stop ->
        val trips = runs.mapIndexedNotNull { seq, run ->
            val at = run.stops.indexOfFirst { it.first == stop.id }
            if (at < 0) return@mapIndexedNotNull null
            val times = run.stops.map { (id, offset) -> ShuttleVia(id, run.start.plusMinutes(offset.toLong())) }
            run to ShuttleTrip(seq + 1, run.tag, run.name, times[at].time, times)
        }.sortedBy { it.second.time }
        fun serves(run: Run, direction: ShuttleDirection): Boolean {
            val after = run.stops.dropWhile { it.first != stop.id }.drop(1).map { it.first }
            return if (direction == ShuttleDirection.Campus) "dormitory_i" in after else direction.endStopId in after
        }
        val location = Locations.getValue(stop.id)
        ShuttleStopFeed(
            stop = stop,
            latitude = location.latitude,
            longitude = location.longitude,
            order = trips.map { it.second },
            destinations = stop.directions.associateWith { direction -> trips.filter { serves(it.first, direction) }.map { it.second } },
        )
    }

    // ───────────────────────── 다른 교통편 · 갈아타기 ─────────────────────────

    private fun alt(slot: ShuttleAltSlot, badge: String, tone: ShuttleAltTone, label: ShuttleAltLabel, stop: String, minutes: Int?) = ShuttleAltRow(
        slot, badge, tone, label, stop, 37.3, 126.84,
        if (minutes == null) emptyList() else listOf(
            ShuttleAltArrival(minutes, 4, true, null),
            ShuttleAltArrival(minutes + 14, 11, true, null),
            ShuttleAltArrival(minutes + 31, null, false, LocalTime.of(14, 40)),
        ),
    )

    private val Alts: Map<ShuttleAltSlot, List<ShuttleAltRow>> = listOf(
        alt(ShuttleAltSlot.DormitoryStation, "10-1", ShuttleAltTone.General, ShuttleAltLabel.SangnoksuToward, "한양대컨벤션센터", 7),
        alt(ShuttleAltSlot.Dormitory80, "80A", ShuttleAltTone.Trunk, ShuttleAltLabel.TechnoPark, "한양대컨벤션센터", 12),
        alt(ShuttleAltSlot.ShuttlecockStation, "10-1", ShuttleAltTone.General, ShuttleAltLabel.SangnoksuToward, "한양대정문", 4),
        alt(ShuttleAltSlot.Shuttlecock62, "62", ShuttleAltTone.General, ShuttleAltLabel.Seonganil, "한양대정문", null),
        alt(ShuttleAltSlot.StationCampus, "4-1", ShuttleAltTone.General, ShuttleAltLabel.Dormitory, "한대앞역", 5),
        alt(ShuttleAltSlot.StationCampus, "10-1", ShuttleAltTone.General, ShuttleAltLabel.SangnoksuFrom, "한대앞역", 9),
        alt(ShuttleAltSlot.Terminal80, "80B", ShuttleAltTone.Trunk, ShuttleAltLabel.Dormitory, "예술인아파트", 6),
        alt(ShuttleAltSlot.Terminal62, "62", ShuttleAltTone.General, ShuttleAltLabel.Shuttlecock, "예술인아파트", 18),
        alt(ShuttleAltSlot.Jungang80, "N80B", ShuttleAltTone.Trunk, ShuttleAltLabel.Dormitory, "중앙역", 21),
        alt(ShuttleAltSlot.Jungang62, "62", ShuttleAltTone.General, ShuttleAltLabel.Shuttlecock, "중앙역", 3),
    ).groupBy { it.slot }

    /** 한대앞 방면은 전철, 예술인 방면은 50번으로 답한다(실제 규칙은 buildShuttleConnectionRows). */
    private val Transfer = ShuttleTransferSource { context, row ->
        when (row.direction) {
            ShuttleDirection.Station -> listOf(
                TransitRow(
                    name = context.getString(R.string.subway_line4),
                    colorRes = R.color.subway_line4,
                    detail = "",
                    vehicleType = TransitVehicleType.SUBWAY,
                    compactTitle = "",
                    compactTrailing = "",
                    shortName = context.getString(R.string.shuttle_c_badge_line4),
                    waitMinutes = 3,
                    connectorTitle = context.getString(
                        R.string.shuttle_c_transfer_alight,
                        context.getString(R.string.home_transfer_subway_connector),
                    ),
                    connectorTravelMinutes = 5,
                ),
            )
            ShuttleDirection.Terminal -> listOf(
                TransitRow(
                    name = context.getString(R.string.home_transfer_bus50_badge),
                    colorRes = R.color.green_bus,
                    detail = "",
                    vehicleType = TransitVehicleType.BUS,
                    compactTitle = context.getString(R.string.home_transfer_bus50_badge),
                    compactTrailing = "",
                    shortName = context.getString(R.string.shuttle_c_badge_bus50),
                    waitMinutes = 6,
                    isRealtime = false,
                    connectorTitle = context.getString(
                        R.string.shuttle_c_transfer_alight,
                        context.getString(R.string.home_transfer_bus50_connector),
                    ),
                ),
            )
            else -> emptyList()
        }
    }

    // ───────────────────────── 화면 ─────────────────────────

    private fun ready(
        feed: ShuttleStopFeed,
        settings: ShuttleSettings,
        now: LocalDateTime,
        alarmRow: Boolean = false,
        stale: Boolean = false,
        halted: Boolean = false,
    ): ShuttleUiState.Ready {
        var alarmSeq = -1
        if (alarmRow) {
            val probe = ShuttleDisplayLogic.build(feed, settings, Alts, now, halted)
            alarmSeq = (probe.content as? ShuttleContent.Directions)?.cards
                ?.firstOrNull { it.rows.size > 1 }?.rows?.get(1)?.trip?.seq ?: -1
        }
        val model = ShuttleDisplayLogic.build(feed, settings, Alts, now, halted) { _, trip -> trip.seq == alarmSeq }
        return ShuttleUiState.Ready(model, Notices, Locations, if (settings.orderMode) null else Transfer, stale)
    }

    private fun firstRows(state: ShuttleUiState): List<ShuttleRow> = when (val content = (state as? ShuttleUiState.Ready)?.model?.content) {
        is ShuttleContent.Directions -> content.cards.flatMap { it.rows }
        is ShuttleContent.Order -> content.card.rows
        else -> emptyList()
    }

    /** 평일 시간표로 [now] 시각의 화면 상태(재구성 측정 테스트가 시각만 바꿔 다시 만든다). */
    fun weekdayReady(
        stop: ShuttleStop,
        now: LocalDateTime,
        settings: ShuttleSettings = ShuttleSettings(),
        favorites: List<ShuttleFavorite>? = null,
    ): ShuttleUiState.Ready {
        val feeds = feeds(weekdayRuns())
        val ready = ready(feeds.getValue(stop), settings, now)
        return if (favorites == null) ready else ready.copy(favorites = ShuttleDisplayLogic.favoriteCards(feeds, favorites, settings, Alts, now))
    }

    fun realtime(name: String): Realtime? {
        val weekday = feeds(weekdayRuns())
        val settings = ShuttleSettings()
        fun screen(
            stop: ShuttleStop,
            now: LocalDateTime = Wednesday,
            runsFeed: Map<ShuttleStop, ShuttleStopFeed> = weekday,
            settings: ShuttleSettings = ShuttleSettings(),
            alarmRow: Boolean = false,
            halted: Boolean = false,
        ) = Realtime(ready(runsFeed.getValue(stop), settings, now, alarmRow, halted = halted), stop, settings, presence = ShuttlePresence(23))

        fun Realtime.expand(index: Int = 0): Realtime = Realtime(
            state, stop, this.settings, locationMode, presence, firstRows(state).getOrNull(index)?.key, diagram, sheet,
        )

        fun Realtime.sheet(sheet: Sheet): Realtime {
            val row = firstRows(state).first()
            val model = (state as ShuttleUiState.Ready).model
            val alarm = ShuttleDisplayLogic.alarmSpec(row, Locations, Wednesday)
            val open = when (sheet) {
                Sheet.Settings -> OpenSheet.Settings
                Sheet.Help -> OpenSheet.Help
                Sheet.Stop -> OpenSheet.Stop(ShuttleStopSpec(stop, model.latitude, model.longitude))
                Sheet.Via -> OpenSheet.Via(ShuttleDisplayLogic.viaSpec(row, alarm))
                Sheet.Alarm -> OpenSheet.Alarm(requireNotNull(alarm))
                Sheet.AltStop -> OpenSheet.AltStop(ShuttleAltStopSpec(stop, model.latitude, model.longitude, Alts.getValue(ShuttleAltSlot.DormitoryStation).first()))
            }
            return Realtime(state, stop, this.settings, locationMode, presence, expandedKey, diagram, open)
        }
        return when (name) {
            "default" -> screen(ShuttleStop.DormitoryOut)
            "expand" -> screen(ShuttleStop.DormitoryOut).expand()
            "diagram" -> screen(ShuttleStop.Station).let {
                Realtime(it.state, it.stop, it.settings, it.locationMode, it.presence, diagram = setOf(ShuttleDirection.Campus))
            }
            "shuttlecock" -> screen(ShuttleStop.ShuttlecockOut, LocalDateTime.of(2026, 11, 25, 15, 40)).let {
                Realtime(it.state, it.stop, it.settings, ShuttleLocationMode.Manual, ShuttlePresence(41), it.expandedKeyOf(ShuttleDirection.Terminal))
            }
            "time" -> screen(ShuttleStop.DormitoryOut, settings = settings.copy(orderMode = true, showDeparture = true))
            "station" -> screen(ShuttleStop.Station)
            "stationexpand" -> screen(ShuttleStop.Station, alarmRow = true).expand(1)
            "inbound" -> screen(ShuttleStop.ShuttlecockIn)
            "evening" -> screen(
                ShuttleStop.DormitoryOut,
                LocalDateTime.of(2026, 11, 25, 18, 30),
                feeds(weekdayRuns(jungangUntil = hm(18, 0))),
                alarmRow = true,
            )
            "late" -> screen(ShuttleStop.DormitoryOut, LocalDateTime.of(2026, 11, 25, 23, 10))
            // 14:05 첫 행까지 1분 남음(숫자) · 1분 미만(곧 출발).
            "one" -> screen(ShuttleStop.DormitoryOut, LocalDateTime.of(2026, 11, 25, 14, 4))
            "soon" -> screen(ShuttleStop.DormitoryOut, LocalDateTime.of(2026, 11, 25, 14, 4, 30))
            "lateoff" -> screen(ShuttleStop.DormitoryOut, LocalDateTime.of(2026, 11, 25, 23, 10), settings = settings.copy(showAlt = false))
            "halt" -> screen(ShuttleStop.DormitoryOut, runsFeed = feeds(emptyList()), halted = true)
            "weekend" -> screen(ShuttleStop.DormitoryOut, Saturday, feeds(weekendRuns()))
            "stale" -> Realtime(ready(weekday.getValue(ShuttleStop.DormitoryOut), settings, Wednesday, stale = true), ShuttleStop.DormitoryOut, settings)
            "loading" -> Realtime(ShuttleUiState.Loading, ShuttleStop.DormitoryOut, settings, presence = null)
            "error" -> Realtime(ShuttleUiState.Failed, ShuttleStop.DormitoryOut, settings, presence = null)
            "settings" -> screen(ShuttleStop.DormitoryOut).sheet(Sheet.Settings)
            "stop" -> screen(ShuttleStop.DormitoryOut).sheet(Sheet.Stop)
            "via" -> screen(ShuttleStop.DormitoryOut).sheet(Sheet.Via)
            "alarm" -> screen(ShuttleStop.DormitoryOut).sheet(Sheet.Alarm)
            "alt" -> screen(ShuttleStop.DormitoryOut).sheet(Sheet.AltStop)
            "help" -> screen(ShuttleStop.DormitoryOut).sheet(Sheet.Help)
            else -> null
        }
    }

    private fun Realtime.expandedKeyOf(direction: ShuttleDirection): String? =
        ((state as? ShuttleUiState.Ready)?.model?.content as? ShuttleContent.Directions)
            ?.cards?.firstOrNull { it.direction == direction }?.rows?.firstOrNull()?.key

    // ───────────────────────── 시간표 ─────────────────────────

    /** 시간표 화면 고정 값. [now]는 화면의 지금 시각이고, 시계는 갱신하지 않는다. */
    class Timetable(
        val state: ShuttleTimetableUiState,
        val query: ShuttleTimetableQuery,
        val now: LocalDateTime,
        val tab: ShuttleDayTab? = null,
        val sheet: ShuttleTimetableSheet? = null,
    )

    private fun timetableItems(stop: ShuttleStop, direction: ShuttleDirection): List<ShuttleTimetableItem> {
        fun of(runs: List<Run>, weekday: Boolean) = feeds(runs).getValue(stop).destinations[direction].orEmpty()
            .map { ShuttleTimetableItem(it.time, weekday, it.routeTag, it.routeName, it.stops) }
        return ShuttleTimetableLogic.dedupe(of(weekdayRuns(), weekday = true) + of(weekendRuns(), weekday = false))
    }

    /** `hyuabot://debug/shuttle-timetable?fixture=…`: default · campus · weekend · last · via · filter · noservice · noperiod · loading · error. */
    fun timetable(name: String): Timetable? {
        val dormitory = ShuttleStop.DormitoryOut
        val toStation = ShuttleDirection.Station
        val query = ShuttleTimetableQuery(dormitory, toStation)
        val wednesdayDay = LocalDate.of(2026, 11, 25)
        fun ready(query: ShuttleTimetableQuery, day: LocalDate = wednesdayDay, holiday: Boolean = false, type: String = "semester") =
            ShuttleTimetableUiState.Ready(timetableItems(query.stop, query.direction), type, day, showDate = true, holiday = holiday)

        fun nextCell(query: ShuttleTimetableQuery, now: LocalDateTime): ShuttleTimetableCell {
            val state = ready(query)
            val items = ShuttleTimetableLogic.itemsOf(state.items, ShuttleDayTab.Weekday)
            return requireNotNull(
                ShuttleTimetableLogic.layout(query.stop, query.direction, items, ShuttleDisplayLogic.serviceSeconds(now.toLocalTime()), expanded = false).next,
            )
        }
        return when (name) {
            "default" -> Timetable(ready(query), query, Wednesday)
            "campus" -> ShuttleTimetableQuery(ShuttleStop.Station, ShuttleDirection.Campus).let { Timetable(ready(it), it, Wednesday) }
            "weekend" -> Timetable(ready(query), query, Wednesday, tab = ShuttleDayTab.Weekend)
            "last" -> LocalDateTime.of(2026, 11, 25, 22, 45).let { Timetable(ready(query), query, it) }
            "via" -> Timetable(ready(query), query, Wednesday, sheet = ShuttleTimetableSheet.Via(nextCell(query, Wednesday)))
            "filter" -> ShuttleTimetableQuery(dormitory, toStation, ShuttlePeriodChoice.Date, LocalDate.of(2026, 12, 25)).let {
                Timetable(ready(it, LocalDate.of(2026, 12, 25), holiday = true, type = "vacation"), it, Wednesday, sheet = ShuttleTimetableSheet.Filter)
            }
            "noservice" -> ShuttleTimetableQuery(dormitory, ShuttleDirection.Jungang).let { Timetable(ready(it), it, Wednesday, tab = ShuttleDayTab.Weekend) }
            "noperiod" -> ShuttleTimetableQuery(dormitory, toStation, ShuttlePeriodChoice.Date, LocalDate.of(2027, 2, 27)).let {
                Timetable(ShuttleTimetableUiState.NoPeriod(LocalDate.of(2027, 2, 27)), it, Wednesday)
            }
            "loading" -> Timetable(ShuttleTimetableUiState.Loading, query, Wednesday)
            "error" -> Timetable(ShuttleTimetableUiState.Failed, query, Wednesday)
            else -> null
        }
    }
}
