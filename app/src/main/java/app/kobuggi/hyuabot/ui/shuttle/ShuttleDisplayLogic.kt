package app.kobuggi.hyuabot.ui.shuttle

import app.kobuggi.hyuabot.service.time.CampusTime
import app.kobuggi.hyuabot.ui.shuttle.realtime.shuttleAlarmLocationStopId
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.math.ceil

// 셔틀 실시간 화면의 표시 규칙(iOS ShuttleDisplayLogic · ShuttleRealtimeTabVC를 옮김, 히어로는 DevShuttle2 · 3 규격).
// 글자는 만들지 않고 값만 돌려주며 `now`는 호출부가 서울 기준으로 넘긴다(테스트에서 고정 가능).

internal object ShuttleDisplayLogic {
    /** 버스 정원(남은 좌석 추정 = 정원 − 보는 사람). */
    const val PRESENCE_CAPACITY = 45

    /** 출발 순서 카드 행 수. */
    const val ORDER_ROW_LIMIT = 8

    /** 경유 줄이 한 번에 그리는 최대 칸 수. */
    const val STRIP_MAX = 4

    /** 히어로 최대 칸 수. */
    const val HERO_MAX = 3

    /** 서버 `holiday.type`이 운휴일 때의 값. */
    const val HOLIDAY_HALT = "halt"

    private const val SERVICE_DAY_START_HOUR = 4

    /** 정류장 경로 순서(노선도 열 · 경유 정렬 기준). */
    private val StopRank = listOf("dormitory_o", "shuttlecock_o", "station", "terminal", "jungang_stn", "shuttlecock_i", "dormitory_i")

    // ───────────────────────── 시간 ─────────────────────────

    /** 운행일 기준 초: 04:00 이전 시각은 +24시간(자정 넘은 막차가 23시대 뒤에 오게 한다). */
    fun serviceSeconds(time: LocalTime): Int =
        (if (time.hour < SERVICE_DAY_START_HOUR) time.hour + 24 else time.hour) * 3600 + time.minute * 60 + time.second

    /** 운행일 날짜: 04:00 이전은 전날로 본다. */
    fun serviceDate(now: LocalDateTime): LocalDate = now.minusHours(SERVICE_DAY_START_HOUR.toLong()).toLocalDate()

    fun isWeekend(now: LocalDateTime): Boolean = serviceDate(now).dayOfWeek.let { it == DayOfWeek.SATURDAY || it == DayOfWeek.SUNDAY }

    /** 남은 분: 초 단위 차이를 분으로 내림, 0 미만이면 0(iOS rowTimes). */
    fun remainingMinutes(tripSeconds: Int, nowSeconds: Int): Int = ((tripSeconds - nowSeconds) / 60).coerceAtLeast(0)

    /**
     * 다른 교통편 도착 한 건(iOS ShuttleRealtimeVC.buildBusAlternatives). 서버가 남은 분을 주면 그대로 쓰고, 없으면
     * 기점 출발 시각 [departure]에 기점 → 이 정류장 [travelMinutes]를 더한 도착 시각으로 남은 분을 구한다.
     * 도착 시각이 이미 지났거나 시각 정보가 없으면 null(행에서 뺀다).
     */
    fun altArrival(
        minutes: Int?,
        stopsBefore: Int?,
        isRealtime: Boolean,
        departure: LocalTime?,
        travelMinutes: Int,
        now: LocalDateTime,
    ): ShuttleAltArrival? {
        // 남은 분이 있으면 도착 시각은 화면이 지금 + 남은 분으로 그린다(기점 출발 시각을 도착으로 보이지 않게).
        if (minutes != null) return ShuttleAltArrival(minutes, stopsBefore, isRealtime, null)
        val arrival = departure?.let { now.toLocalDate().atTime(it).plusMinutes(travelMinutes.toLong()) } ?: return null
        if (arrival.isBefore(now)) return null
        return ShuttleAltArrival(Duration.between(now, arrival).toMinutes().toInt(), stopsBefore, isRealtime, arrival.toLocalTime())
    }

    /** 지난 편을 빼고 운행일 시각 순으로 정렬한다(iOS와 달리 04:00 규칙을 적용). */
    fun upcoming(trips: List<ShuttleTrip>, nowSeconds: Int): List<ShuttleTrip> =
        trips.filter { serviceSeconds(it.time) >= nowSeconds }.sortedBy { serviceSeconds(it.time) }

    // ───────────────────────── 칩 ─────────────────────────

    /**
     * 노선 칩(iOS routeChipKind + DevShuttle3). [direction]이 null이면 출발 순서 모드(목적지 이름 칩).
     * 방면별: DH 직행(direct) · DY 직행(terminal 색) · C/CDS 순환 · DJ는 중앙역 방면 또는 한대앞→캠퍼스에서만 중앙역, 나머지는 직행.
     * 캠퍼스로 돌아오는 정류장은 노선 이름 끝 S = 셔틀콕(terminal 색) · D = 기숙사(fallback).
     */
    fun chip(stop: ShuttleStop, direction: ShuttleDirection?, tag: String, routeName: String): ShuttleChip {
        if (stop.isInbound) {
            return when {
                routeName.endsWith("S") && direction == null && stop == ShuttleStop.ShuttlecockIn ->
                    ShuttleChip(ShuttleChipKind.Circular, ShuttleChipLabel.ShuttlecockFinish)
                routeName.endsWith("S") -> ShuttleChip(ShuttleChipKind.Terminal, ShuttleChipLabel.Shuttlecock)
                else -> ShuttleChip(ShuttleChipKind.Fallback, ShuttleChipLabel.Dormitory)
            }
        }
        if (direction == null) {
            return when (tag) {
                "DH" -> if (stop == ShuttleStop.Station) {
                    ShuttleChip(
                        ShuttleChipKind.Direct,
                        if (routeName.endsWith("S")) ShuttleChipLabel.Shuttlecock else ShuttleChipLabel.Dormitory,
                    )
                } else {
                    ShuttleChip(ShuttleChipKind.Direct, ShuttleChipLabel.Station)
                }
                "DY" -> ShuttleChip(ShuttleChipKind.Terminal, ShuttleChipLabel.Terminal)
                "DJ" -> ShuttleChip(ShuttleChipKind.Jungang, ShuttleChipLabel.Jungang)
                "CDS" -> ShuttleChip(ShuttleChipKind.Circular, ShuttleChipLabel.ShuttlecockFinish)
                "C" -> ShuttleChip(ShuttleChipKind.Circular, ShuttleChipLabel.Circular)
                else -> ShuttleChip(ShuttleChipKind.Fallback, ShuttleChipLabel.Direct)
            }
        }
        return when {
            tag == "C" || tag == "CDS" -> ShuttleChip(ShuttleChipKind.Circular, ShuttleChipLabel.Circular)
            direction == ShuttleDirection.Jungang -> ShuttleChip(ShuttleChipKind.Jungang, ShuttleChipLabel.Jungang)
            direction == ShuttleDirection.Campus && stop == ShuttleStop.Station && tag == "DJ" ->
                ShuttleChip(ShuttleChipKind.Jungang, ShuttleChipLabel.Jungang)
            direction == ShuttleDirection.Campus && stop == ShuttleStop.Station && (tag == "DH" || tag == "DY") ->
                ShuttleChip(
                    ShuttleChipKind.Direct,
                    if (routeName.endsWith("S")) ShuttleChipLabel.Shuttlecock else ShuttleChipLabel.Dormitory,
                )
            tag == "DY" -> ShuttleChip(ShuttleChipKind.Terminal, ShuttleChipLabel.Direct)
            tag == "DH" || tag == "DJ" -> ShuttleChip(ShuttleChipKind.Direct, ShuttleChipLabel.Direct)
            else -> ShuttleChip(ShuttleChipKind.Fallback, ShuttleChipLabel.Direct)
        }
    }

    // ───────────────────────── 경유 · 노선도 ─────────────────────────

    /** 탑승 정류장부터 방면 끝까지의 경유 정류장(끝 포함). 캠퍼스 방면과 출발 순서는 마지막 정류장까지. */
    fun viaStops(stop: ShuttleStop, direction: ShuttleDirection?, trip: ShuttleTrip): List<ShuttleVia> {
        val boarding = trip.stops.indexOfFirst { it.stop == stop.id }.coerceAtLeast(0)
        val fromBoarding = trip.stops.drop(boarding)
        val endId = direction?.endStopId ?: return fromBoarding
        val end = fromBoarding.indexOfFirst { it.stop == endId }
        return if (end >= 0) fromBoarding.take(end + 1) else fromBoarding
    }

    /** 경유 줄 칸: [STRIP_MAX]칸을 넘으면 탑승 · 다음 · 끝 앞 · 끝 네 칸만. */
    fun stripStops(via: List<ShuttleVia>): List<ShuttleVia> =
        if (via.size <= STRIP_MAX) via else listOf(via[0], via[1], via[via.size - 2], via.last())

    /** 그 방면의 하루치(지난 편 포함) 노선 종류별로 한 줄씩. 같은 칩 · 같은 경유는 한 줄이다. */
    fun matrix(stop: ShuttleStop, direction: ShuttleDirection, trips: List<ShuttleTrip>): ShuttleMatrix? {
        val rows = trips.sortedBy { serviceSeconds(it.time) }
            .map { trip ->
                ShuttleMatrixRow(
                    chip(stop, direction, trip.routeTag, trip.routeName),
                    viaStops(stop, direction, trip).map { it.stop }.sortedBy { rank(it) },
                )
            }
            .distinct()
        if (rows.isEmpty()) return null
        return ShuttleMatrix(rows.flatMap { it.stops }.distinct().sortedBy { rank(it) }, rows)
    }

    private fun rank(stopId: String): Int = StopRank.indexOf(stopId).let { if (it < 0) StopRank.size else it }

    // ───────────────────────── 다른 교통편 ─────────────────────────

    /** 카드에 붙는 다른 교통편 자리. 셔틀콕 건너편은 없다. */
    fun altSlots(stop: ShuttleStop, direction: ShuttleDirection): List<ShuttleAltSlot> = when (stop) {
        ShuttleStop.DormitoryOut -> listOf(if (direction == ShuttleDirection.Station) ShuttleAltSlot.DormitoryStation else ShuttleAltSlot.Dormitory80)
        ShuttleStop.ShuttlecockOut -> listOf(if (direction == ShuttleDirection.Station) ShuttleAltSlot.ShuttlecockStation else ShuttleAltSlot.Shuttlecock62)
        ShuttleStop.Station -> if (direction == ShuttleDirection.Campus) listOf(ShuttleAltSlot.StationCampus) else emptyList()
        ShuttleStop.Terminal -> listOf(ShuttleAltSlot.Terminal80, ShuttleAltSlot.Terminal62)
        ShuttleStop.JungangStation -> listOf(ShuttleAltSlot.Jungang80, ShuttleAltSlot.Jungang62)
        ShuttleStop.ShuttlecockIn -> emptyList()
    }

    private fun altRows(stop: ShuttleStop, direction: ShuttleDirection, alts: Map<ShuttleAltSlot, List<ShuttleAltRow>>, enabled: Boolean) =
        if (enabled) altSlots(stop, direction).flatMap { alts[it].orEmpty() } else emptyList()

    /** 정류장 전체가 끝났거나 운휴일 때 보여 주는 다른 교통편: 그 정류장 노선 전부(같은 자리는 한 번만). */
    private fun allAltRows(stop: ShuttleStop, alts: Map<ShuttleAltSlot, List<ShuttleAltRow>>, enabled: Boolean) =
        if (enabled) stop.directions.flatMap { altSlots(stop, it) }.distinct().flatMap { alts[it].orEmpty() } else emptyList()

    // ───────────────────────── 줄 · 카드 · 정류장 ─────────────────────────

    /** 이 정류장이 종점인 편은 탈 수 없으니 뺀다(셔틀콕 건너편에서 끝나는 셔틀콕행 등). */
    private fun boardable(stop: ShuttleStop, trips: List<ShuttleTrip>): List<ShuttleTrip> =
        trips.filterNot { trip -> trip.stops.size > 1 && trip.stops.last().stop == stop.id }

    private fun statusOf(all: List<ShuttleTrip>, upcoming: List<ShuttleTrip>) = when {
        all.isEmpty() -> ShuttleDirectionStatus.NoService
        upcoming.isEmpty() -> ShuttleDirectionStatus.Ended
        else -> ShuttleDirectionStatus.Running
    }

    private fun rows(
        stop: ShuttleStop,
        direction: ShuttleDirection?,
        upcoming: List<ShuttleTrip>,
        limit: Int,
        now: LocalDateTime,
        isAlarmOn: (ShuttleStop, ShuttleTrip) -> Boolean,
    ): List<ShuttleRow> {
        val nowSeconds = serviceSeconds(now.toLocalTime())
        // 막차는 화면에 줄인 행이 아니라 그 카드에 남은 전체 목록의 마지막 편이다.
        val last = upcoming.lastOrNull()
        return upcoming.take(limit).map { trip ->
            val minutes = remainingMinutes(serviceSeconds(trip.time), nowSeconds)
            ShuttleRow(
                stop = stop,
                direction = direction,
                trip = trip,
                chip = chip(stop, direction, trip.routeTag, trip.routeName),
                minutes = minutes,
                isSoon = minutes <= 1,
                isLast = trip == last,
                needsBoardingCheck = stop == ShuttleStop.ShuttlecockOut && trip.routeTag == "DY",
                isAlarmOn = isAlarmOn(stop, trip),
                departureMillis = departureMillis(trip.time, now),
            )
        }
    }

    /**
     * 방면 카드 하나. 정류장 화면과 즐겨찾기 탭이 같은 함수로 만들어 카드가 똑같다.
     * [halted]면(운휴) 편이 있어도 출발 행 없이 '운행 없음'으로 둔다.
     */
    private fun directionCard(
        feed: ShuttleStopFeed,
        direction: ShuttleDirection,
        settings: ShuttleSettings,
        alts: Map<ShuttleAltSlot, List<ShuttleAltRow>>,
        now: LocalDateTime,
        halted: Boolean,
        isAlarmOn: (ShuttleStop, ShuttleTrip) -> Boolean,
    ): ShuttleDirectionCard {
        val stop = feed.stop
        val nowSeconds = serviceSeconds(now.toLocalTime())
        val trips = boardable(stop, feed.destinations[direction].orEmpty())
        val upcoming = upcoming(trips, nowSeconds)
        val status = if (halted) ShuttleDirectionStatus.NoService else statusOf(trips, upcoming)
        return ShuttleDirectionCard(
            direction = direction,
            status = status,
            rows = if (halted) emptyList() else rows(stop, direction, upcoming, direction.rowLimit(stop), now, isAlarmOn),
            matrix = matrix(stop, direction, trips),
            alts = altRows(stop, direction, alts, settings.showAlt),
        )
    }

    /**
     * 선택한 정류장의 화면 모델.
     * 전체 끝(Late) = 도는 방면이 없고 끝난 방면이 있음, 운휴(Halt) = 서버의 `holiday.type == "halt"`(주말에도 적용).
     * 둘 다 공지 · 히어로 · 방면 카드를 숨기고 다른 교통편만 둔다.
     */
    fun build(
        feed: ShuttleStopFeed,
        settings: ShuttleSettings,
        alts: Map<ShuttleAltSlot, List<ShuttleAltRow>>,
        now: LocalDateTime,
        halted: Boolean = false,
        isAlarmOn: (ShuttleStop, ShuttleTrip) -> Boolean = { _, _ -> false },
    ): ShuttleStopModel {
        val stop = feed.stop
        val nowSeconds = serviceSeconds(now.toLocalTime())
        val weekend = isWeekend(now)
        val cards = stop.directions.map { directionCard(feed, it, settings, alts, now, halted = false, isAlarmOn) }
        val late = cards.none { it.status == ShuttleDirectionStatus.Running } &&
            cards.any { it.status == ShuttleDirectionStatus.Ended }
        val model = { hero: List<ShuttleHeroCell>, content: ShuttleContent ->
            ShuttleStopModel(stop, feed.latitude, feed.longitude, hero, content, weekend)
        }
        if (late || halted) {
            return model(emptyList(), ShuttleContent.OtherTransitOnly(halted, allAltRows(stop, alts, settings.showAlt)))
        }
        if (settings.orderMode) {
            val order = boardable(stop, feed.order)
            val upcomingOrder = upcoming(order, nowSeconds)
            val orderRows = rows(stop, null, upcomingOrder, ORDER_ROW_LIMIT, now, isAlarmOn)
            val card = ShuttleOrderCard(statusOf(order, upcomingOrder), orderRows, orderLinks(stop))
            val hero = orderRows.firstOrNull()?.let { listOf(ShuttleHeroCell(null, it)) }.orEmpty()
            return model(hero, ShuttleContent.Order(card))
        }
        val hero = cards.filter { it.status == ShuttleDirectionStatus.Running }
            .take(HERO_MAX)
            .map { ShuttleHeroCell(it.direction, it.rows.first()) }
        return model(hero, ShuttleContent.Directions(cards))
    }

    /**
     * 즐겨찾기 탭 카드. 정류장 화면과 같은 방면 카드를 쓰되 정류장 단위 규칙(Late · 출발 순서 · 히어로)은 쓰지 않는다:
     * 끝난 방면은 카드마다 '오늘 운행이 끝났어요', 운휴는 '운행 없음'이고, 출발 순서 모드여도 방면 카드다.
     * 응답에 없는 정류장의 즐겨찾기는 건너뛴다.
     */
    fun favoriteCards(
        feeds: Map<ShuttleStop, ShuttleStopFeed>,
        favorites: List<ShuttleFavorite>,
        settings: ShuttleSettings,
        alts: Map<ShuttleAltSlot, List<ShuttleAltRow>>,
        now: LocalDateTime,
        halted: Boolean = false,
        isAlarmOn: (ShuttleStop, ShuttleTrip) -> Boolean = { _, _ -> false },
    ): List<ShuttleFavoriteCard> {
        val nowSeconds = serviceSeconds(now.toLocalTime())
        val weekend = isWeekend(now)
        return favorites.mapNotNull { favorite ->
            val feed = feeds[favorite.stop] ?: return@mapNotNull null
            val card = directionCard(feed, favorite.direction, settings, alts, now, halted, isAlarmOn)
            val model = ShuttleStopModel(
                favorite.stop, feed.latitude, feed.longitude, emptyList(), ShuttleContent.Directions(listOf(card)), weekend,
            )
            ShuttleFavoriteCard(favorite, model, card)
        }
    }

    /** 출발 순서 모드 바닥 링크: 방면별 시간표(한대앞 출발은 기숙사 방면부터). */
    fun orderLinks(stop: ShuttleStop): List<ShuttleDirection> = stop.directions

    // ───────────────────────── 알림 ─────────────────────────

    /**
     * 편의 출발 시각(epoch ms). 오늘 그 시각이고, 이미 지났으면 다음 날이다(자정 넘은 편).
     * 행을 만든 틱의 시계로 정하므로, 화면에 남은 행은 누른 순간 시계가 출발을 몇 초 넘었어도 오늘 편이다.
     * 보이는 동안(출발 시각 ≥ 틱 시각) 값이 바뀌지 않아 행이 틱마다 새로 그려지지 않는다.
     */
    private fun departureMillis(time: LocalTime, now: LocalDateTime): Long {
        val zoned = now.atZone(CampusTime.ZONE)
        var departure = zoned.toLocalDate().atTime(time).atZone(CampusTime.ZONE)
        if (departure.isBefore(zoned)) departure = departure.plusDays(1)
        return departure.toInstant().toEpochMilli()
    }

    /** 알림 시트에 넘길 값. 승차 정류장이 경유에 없으면 null. 출발 시각은 행이 가진 [ShuttleRow.departureMillis]. */
    fun alarmSpec(row: ShuttleRow, locations: Map<String, ShuttleLatLng>, now: LocalDateTime): ShuttleAlarmSpec? {
        val trip = row.trip
        if (trip.stops.none { it.stop == row.stop.id }) return null
        val millis = row.departureMillis
        val nowMillis = now.atZone(CampusTime.ZONE).toInstant().toEpochMilli()
        val minutes = ceil((millis - nowMillis) / 60_000.0).toInt().coerceAtLeast(0)
        val stopLocations = trip.stops.mapNotNull { via ->
            locations[shuttleAlarmLocationStopId(via.stop)]?.let { via.stop to it }
        }.toMap()
        return ShuttleAlarmSpec(
            boardingStopId = row.stop.id,
            boardingStopLocation = stopLocations[row.stop.id],
            chip = row.chip,
            trip = trip,
            alarmKey = "${row.stop.id}|${trip.seq}",
            departureTimeMillis = millis,
            minutes = minutes,
            routeStops = trip.stops.map { it.stop to it.time },
            locations = stopLocations,
            defaultDestinationId = row.direction?.endStopId ?: trip.stops.lastOrNull()?.stop,
        )
    }

    /** 차량별 시간표 시트에 넘길 값. 알림은 실시간 화면에서 열 때만 붙인다. */
    fun viaSpec(row: ShuttleRow, alarm: ShuttleAlarmSpec?): ShuttleViaSpec {
        val via = row.trip.stops
        val end = row.direction?.endStopId ?: via.lastOrNull()?.stop
        return ShuttleViaSpec(row.chip, row.stop.id, end, via, alarm)
    }
}
