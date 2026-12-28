package app.kobuggi.hyuabot.ui.bus

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

// 버스 화면의 표시 규칙(iOS BusDisplayLogic · BusRecentDates · BusRealtimeData · BusRealtimeVC를 옮김).
// 문구는 만들지 않고 값만 돌려주며, 글자는 화면이 리소스로 적는다. 시각은 모두 서울 기준 값으로 받는다.

/** 서버가 주는 요일 구분. 공휴일은 일요일 시간표를 쓴다. */
enum class BusDayType(val api: String) { Weekdays("weekdays"), Saturday("saturday"), Sunday("sunday") }

/** 실시간 API가 주는 도착 한 편. */
data class BusLiveArrival(
    val isRealtime: Boolean,
    val stops: Int?,
    val seats: Int?,
    val minutes: Int?,
    val time: LocalTime?,
    val arrivalTime: LocalTime?,
    /** 목적지 정류장 ID → 걸리는 분. */
    val travelMinutes: Map<Int, Int> = emptyMap(),
)

/** 같은 요일 유형 날의 출발 기록 한 건. */
data class BusLogEntry(val date: LocalDate, val time: LocalTime)

/** (노선, 정류장) 하나의 응답. */
data class BusRouteFeed(
    /** 서버 노선 ID(route.seq). 도착 행을 눌러 버스 위치 시트를 열 때 쓴다. */
    val routeId: Int,
    val routeName: String,
    val arrivals: List<BusLiveArrival>,
    val logs: List<BusLogEntry>,
    /** 요일("weekdays" · "saturday" · "sunday") → 최소 배차 간격(분). */
    val dispatchIntervals: Map<String, Int> = emptyMap(),
)

sealed interface BusSeats {
    /** 좌석 정보가 없는 노선(−1) · 시간표 기준 행. 화면에 석을 쓰지 않는다. */
    data object Unknown : BusSeats

    /** 0석(실시간만). */
    data object Full : BusSeats

    data class Available(val count: Int) : BusSeats
}

/** 도착 행 한 줄. [stopsBefore]가 null이면 시간표 기준 행이다. */
data class BusArrivalRow(
    val route: String,
    /** 서버 노선 ID(route.seq). */
    val routeId: Int,
    val isRealtime: Boolean,
    val stopsBefore: Int?,
    val minutes: Int,
    val isSoon: Boolean,
    val seats: BusSeats,
    /** 설정이 켜져 있고 목적지가 있을 때만 값이 있다. */
    val destinationArrival: LocalTime?,
)

data class BusCardModel(val spec: BusSectionSpec, val rows: List<BusArrivalRow>)

data class BusHeroEntry(val stopId: Int, val row: BusArrivalRow)

enum class BusTimetableDay { Weekdays, Saturday, Sunday, Weekends }

data class BusTimetableItem(val route: String, val weekday: String, val time: LocalTime)

data class BusTimetableEntry(val route: String, val minutes: Int, val isFirst: Boolean, val isLast: Boolean) {
    val time: LocalTime get() = LocalTime.of((minutes / 60) % 24, minutes % 60)
}

sealed interface BusTimetableState {
    data object Past : BusTimetableState

    data class Next(val minutesUntil: Int) : BusTimetableState

    data object Upcoming : BusTimetableState
}

data class BusTimetableRow(val entry: BusTimetableEntry, val state: BusTimetableState)

/** 서버 노선 유형 코드(경기도 버스 노선 유형). 서버 이름은 한국어뿐이라 화면이 코드로 문구를 고른다. */
enum class BusRouteKind(val code: String) {
    ExpressSeat("11"),
    Seat("12"),
    General("13"),
    MetropolitanExpress("14"),
    Ttabok("15"),
    GyeonggiCircular("16"),
    Village("30"),
    ;

    companion object {
        /** 모르는 코드는 null. 화면은 이때 서버 이름을 그대로 쓴다. */
        fun fromCode(code: String): BusRouteKind? = entries.firstOrNull { it.code == code.trim() }
    }
}

/** 운수사 행 데이터. 이름이 비면 행을 그리지 않으므로 null, 이름과 번호는 앞뒤 공백을 지운다. */
fun busRouteCompanyOf(name: String, telephone: String): BusRouteCompany? =
    name.trim().takeIf { it.isNotEmpty() }?.let { BusRouteCompany(it, telephone.trim()) }

/** 모르는 유형 코드일 때 대신 보여줄 서버 이름. 아는 코드(화면 문구 사용)나 빈 이름이면 null. */
fun busRouteTypeFallbackName(code: String, serverName: String): String? =
    if (BusRouteKind.fromCode(code) != null) null else serverName.trim().ifEmpty { null }

/** [hour]는 0~27. 24 이상은 자정 이후 블록이라 24로 나눈 나머지로 보여 준다. */
data class BusTimetableHourGroup(val hour: Int, val rows: List<BusTimetableRow>)

data class BusTimetableLayout(val groups: List<BusTimetableHourGroup>, val hiddenPastCount: Int)

data class BusDepartureLogRow(val time: String, val isPast: Boolean, val isNext: Boolean)

data class BusDepartureLogLayout(val columns: List<List<BusDepartureLogRow>>, val hiddenPastCount: Int)

object BusDisplayLogic {
    const val SERVICE_DAY_START_HOUR = 4
    const val SAME_VEHICLE_WINDOW_SECONDS = 15 * 60L
    const val DEFAULT_ROW_LIMIT = 3
    const val SUWON_ROW_LIMIT = 7
    const val HERO_COUNT = 2
    private const val ORIGIN_CONVENTION_STOP = 216000379
    private const val ORIGIN_GWANGMYEONG_STOP = 213000487
    private val intercityRoutes = setOf("3100", "3100N", "3101", "3102", "7070", "9090")

    fun rowLimit(tab: BusTab): Int = if (tab == BusTab.Suwon) SUWON_ROW_LIMIT else DEFAULT_ROW_LIMIT

    /** 광역 · 직행 노선(3100 · 3101 · 3102 · 7070 · 9090 계열)은 빨강 테마, 그 외 시내버스는 초록 테마. */
    fun isRedRoute(route: String): Boolean = route in intercityRoutes

    /** 시간표 시각이 노선의 기점(첫 정류장) 출발 시각인지. 기점이 아니면 'N분 후'를 말하지 않는다. */
    fun isOriginStop(stopId: Int, routeName: String): Boolean =
        (stopId == ORIGIN_CONVENTION_STOP && routeName == "3102") || stopId == ORIGIN_GWANGMYEONG_STOP

    // region 시각

    fun serviceMinutes(time: LocalTime): Int = time.hour * 60 + time.minute + if (time.hour < SERVICE_DAY_START_HOUR) 1440 else 0

    fun serviceSeconds(time: LocalTime): Int = time.toSecondOfDay() + if (time.hour < SERVICE_DAY_START_HOUR) 86_400 else 0

    /** 04:00 이전은 전날 운행일. */
    fun serviceDate(now: LocalDateTime): LocalDate =
        if (now.hour < SERVICE_DAY_START_HOUR) now.toLocalDate().minusDays(1) else now.toLocalDate()

    // endregion

    // region 요일 유형 · 기록 날짜

    fun dayType(date: LocalDate, holidays: Set<LocalDate> = emptySet()): BusDayType = when {
        date in holidays -> BusDayType.Sunday
        date.dayOfWeek.value == 6 -> BusDayType.Saturday
        date.dayOfWeek.value == 7 -> BusDayType.Sunday
        else -> BusDayType.Weekdays
    }

    fun recentDates(type: BusDayType, from: LocalDate, count: Int, holidays: Set<LocalDate> = emptySet()): List<LocalDate> {
        if (count <= 0) return emptyList()
        val result = mutableListOf<LocalDate>()
        for (offset in 0 until 35) {
            val date = from.minusDays(offset.toLong())
            if (dayType(date, holidays) == type) {
                result += date
                if (result.size == count) break
            }
        }
        return result
    }

    /** 실시간 요청이 보내는 기록 날짜: 같은 요일 유형의 최근 [count]일과 그 다음 날(자정 이후 기록). */
    fun logRequestDates(now: LocalDateTime, holidays: Set<LocalDate> = emptySet(), count: Int = 4): List<LocalDate> {
        val today = now.toLocalDate()
        val ordered = mutableListOf<LocalDate>()
        if (now.hour >= SERVICE_DAY_START_HOUR) {
            for (date in recentDates(dayType(today, holidays), today, count, holidays)) {
                ordered += date
                ordered += date.plusDays(1)
            }
        } else {
            val previous = today.minusDays(1)
            val evening = recentDates(dayType(previous, holidays), previous, count, holidays)
            val todays = recentDates(dayType(today, holidays), today, count, holidays)
            for (index in 0 until maxOf(evening.size, todays.size)) {
                if (index < evening.size) ordered += evening[index].plusDays(1)
                if (index < todays.size) ordered += todays[index]
            }
        }
        return ordered.distinct()
    }

    /** 기록이 지금의 운행일과 같은 요일 유형인지. 04시 이전 기록은 전날 운행에 속한다. */
    fun isLogInCurrentServiceDayType(
        logDate: LocalDate,
        logHour: Int,
        now: LocalDateTime,
        holidays: Set<LocalDate> = emptySet(),
    ): Boolean {
        val today = now.toLocalDate()
        if (logHour >= SERVICE_DAY_START_HOUR) return dayType(logDate, holidays) == dayType(today, holidays)
        return dayType(logDate.minusDays(1), holidays) == dayType(serviceDate(now), holidays)
    }

    // endregion

    // region 도착 행

    fun estimatedArrival(arrival: BusLiveArrival, now: LocalDateTime): LocalTime? {
        arrival.arrivalTime?.let { return it }
        if (!arrival.isRealtime) return null
        return arrival.minutes?.let { now.plusMinutes(it.toLong()).toLocalTime() }
    }

    private fun secondaryArrival(
        primary: LocalTime?,
        arrival: BusLiveArrival,
        destinationStop: Int?,
        showSecondary: Boolean,
    ): LocalTime? {
        if (!showSecondary || destinationStop == null || primary == null) return null
        val travel = arrival.travelMinutes[destinationStop] ?: return null
        return primary.plusMinutes(travel.toLong())
    }

    private data class Item(
        val route: String,
        val routeId: Int,
        val arrival: BusLiveArrival,
        val scheduledTime: LocalTime?,
        val secondary: LocalTime?,
    )

    private data class LogCandidate(val log: BusLogEntry, val time: LocalDateTime, val serviceDate: LocalDateTime)

    /** 지금부터 도착까지 남은 분. 실시간 · 시간표 · 기록 모두 같은 방식으로 구해 노선이 섞여도 시간순이 된다. */
    private fun remainingMinutes(item: Item, now: LocalDateTime): Double? {
        val nowSeconds = serviceSeconds(now.toLocalTime())
        item.scheduledTime?.let { return (serviceSeconds(it) - nowSeconds) / 60.0 }
        if (item.arrival.isRealtime) return item.arrival.minutes?.toDouble()
        return item.arrival.arrivalTime?.let { (serviceSeconds(it) - nowSeconds) / 60.0 }
    }

    private fun comparator(now: LocalDateTime) = Comparator<Item> { lhs, rhs ->
        val left = remainingMinutes(lhs, now)
        val right = remainingMinutes(rhs, now)
        when {
            left != null && right != null -> left.compareTo(right)
            left != null -> -1
            right != null -> 1
            lhs.arrival.isRealtime == rhs.arrival.isRealtime -> 0
            lhs.arrival.isRealtime -> -1
            else -> 1
        }
    }

    private fun priority(item: Item): Int = when {
        item.scheduledTime != null -> 0
        item.arrival.isRealtime -> 2
        else -> 1
    }

    /** 노선 · 도착 분이 같은 행은 하나만 둔다. 실시간 > 시간표 > 기록 순으로 남긴다. */
    private fun uniqueItems(items: List<Item>, now: LocalDateTime): List<Item> {
        val result = mutableListOf<Item>()
        val indices = mutableMapOf<Pair<String, Int>, Int>()
        for (item in items) {
            val time = item.scheduledTime ?: item.arrival.arrivalTime
                ?: if (item.arrival.isRealtime) item.arrival.minutes?.let { now.plusMinutes(it.toLong()).toLocalTime() } else null
            if (time == null) {
                result += item
                continue
            }
            val key = item.route to serviceMinutes(time)
            val index = indices[key]
            if (index == null) {
                indices[key] = result.size
                result += item
            } else if (priority(item) > priority(result[index])) {
                result[index] = item
            }
        }
        return result
    }

    private fun arrivalRow(item: Item, now: LocalDateTime): BusArrivalRow? {
        val scheduledSource = item.scheduledTime ?: if (!item.arrival.isRealtime) item.arrival.arrivalTime else null
        val arrival = item.arrival
        if (scheduledSource != null) {
            val scheduled = (serviceSeconds(scheduledSource) - serviceSeconds(now.toLocalTime())) / 60
            return BusArrivalRow(
                route = item.route,
                routeId = item.routeId,
                isRealtime = false,
                stopsBefore = null,
                minutes = maxOf(0, scheduled),
                isSoon = false,
                seats = BusSeats.Unknown,
                destinationArrival = item.secondary,
            )
        }
        val stops = arrival.stops
        val seats = arrival.seats
        val minutes = arrival.minutes
        if (!arrival.isRealtime || stops == null || seats == null || minutes == null) return null
        return BusArrivalRow(
            route = item.route,
            routeId = item.routeId,
            isRealtime = true,
            stopsBefore = stops,
            minutes = minutes,
            isSoon = stops <= 1 || minutes <= 1,
            seats = when {
                seats < 0 -> BusSeats.Unknown
                seats == 0 -> BusSeats.Full
                else -> BusSeats.Available(seats)
            },
            destinationArrival = item.secondary,
        )
    }

    /** 15분 안에 겹치는 시각은 같은 차로 보고 하나만 둔다. */
    internal fun <T> mergedByWindow(items: List<T>, time: (T) -> LocalDateTime): List<T> {
        val result = mutableListOf<T>()
        var clusterStart: LocalDateTime? = null
        for (item in items.sortedBy(time)) {
            val itemTime = time(item)
            val start = clusterStart
            if (start != null && java.time.Duration.between(start, itemTime).seconds < SAME_VEHICLE_WINDOW_SECONDS) continue
            clusterStart = itemTime
            result += item
        }
        return result
    }

    /** 기록 시각이 앞으로 올 시각이면 그 시각, 04시 이전이면 내일 시각. 이미 지난 낮 시각은 null. */
    internal fun realtimeServiceDate(time: LocalTime, now: LocalDateTime): LocalDateTime? {
        val serviceDate = now.toLocalDate().atTime(time.hour, time.minute)
        if (serviceDate.isAfter(now)) return serviceDate
        if (time.hour >= SERVICE_DAY_START_HOUR) return null
        return serviceDate.plusDays(1)
    }

    internal fun realtimeDispatchMinutes(
        intervals: Map<String, Int>,
        logDerivedMinutes: Int?,
        now: LocalDateTime,
        holidays: Set<LocalDate>,
    ): Int = intervals[dayType(serviceDate(now), holidays).api] ?: logDerivedMinutes ?: 0

    private fun arrivalItems(
        feed: BusRouteFeed,
        destinationStop: Int?,
        showSecondary: Boolean,
        now: LocalDateTime,
        holidays: Set<LocalDate>,
    ): List<Item> {
        val today = now.toLocalDate()
        val comparator = comparator(now)
        val liveItems = feed.arrivals.map { arrival ->
            Item(feed.routeName, feed.routeId, arrival, null, secondaryArrival(estimatedArrival(arrival, now), arrival, destinationStop, showSecondary))
        }.sortedWith(comparator)
        val parsedLogs = feed.logs.filter { isLogInCurrentServiceDayType(it.date, it.time.hour, now, holidays) }
        val logDerivedDispatch = parsedLogs.groupBy { it.date }.values.mapNotNull { entries ->
            val times = mergedByWindow(entries.map { today.atTime(it.time) }) { it }
            times.zipWithNext { current, next -> java.time.Duration.between(current, next).seconds }.filter { it > 0 }.minOrNull()
        }.minOrNull()?.let { (it / 60).toInt() }
        val dispatchMinutes = realtimeDispatchMinutes(feed.dispatchIntervals, logDerivedDispatch, now, holidays)
        val liveTimes = feed.arrivals.mapNotNull { estimatedArrival(it, now)?.let(today::atTime) }
        var lastShown: LocalDateTime? = liveTimes.maxOrNull()
        val seen = liveTimes.toMutableSet()
        val gapSeconds = maxOf(dispatchMinutes * 60L, SAME_VEHICLE_WINDOW_SECONDS)
        val candidates = parsedLogs.mapNotNull { log ->
            val serviceDate = realtimeServiceDate(log.time, now) ?: return@mapNotNull null
            if (!serviceDate.isAfter(now)) null else LogCandidate(log, today.atTime(log.time), serviceDate)
        }
        val selected = mutableListOf<LogCandidate>()
        for (candidate in candidates.sortedBy { it.serviceDate }) {
            val last = lastShown
            if (last != null && java.time.Duration.between(last, candidate.serviceDate).seconds < gapSeconds) continue
            selected += candidate
            lastShown = candidate.serviceDate
        }
        val logItems = selected.mapNotNull { candidate ->
            if (!seen.add(candidate.time)) return@mapNotNull null
            val time = candidate.log.time
            // 기록 한 건은 실시간 행이 없어도 유효하다. 같은 시각 도착이나 목적지 소요 시간이 있는 도착을 틀로만 빌린다.
            val template = feed.arrivals.firstOrNull { it.time == time || it.arrivalTime == time }
                ?: destinationStop?.let { stop -> feed.arrivals.firstOrNull { stop in it.travelMinutes } }
                ?: feed.arrivals.firstOrNull()
                ?: return@mapNotNull null
            Item(feed.routeName, feed.routeId, template, time, secondaryArrival(time, template, destinationStop, showSecondary)) to candidate.serviceDate
        }.sortedBy { it.second }.map { it.first }
        return uniqueItems(liveItems + logItems, now)
    }

    /** 카드 한 장의 도착 행. 노선이 둘 이상이면 시간순으로 섞고, [limit]개까지 돌려준다. */
    fun cardRows(
        spec: BusSectionSpec,
        feeds: List<BusRouteFeed>,
        showSecondary: Boolean,
        now: LocalDateTime,
        holidays: Set<LocalDate>,
        limit: Int,
    ): List<BusArrivalRow> {
        var items = feeds.flatMap { arrivalItems(it, spec.destinationStopId, showSecondary, now, holidays) }
        if (spec.routeIds.size > 1) items = uniqueItems(items, now).sortedWith(comparator(now))
        return items.mapNotNull { arrivalRow(it, now) }.take(limit)
    }

    /** 히어로: 카드(섹션)마다 가장 빠른 한 편씩 빠른 순으로 [HERO_COUNT]개. 섹션이 하나면 이번 · 다음 버스. */
    fun heroEntries(cards: List<BusCardModel>): List<BusHeroEntry> {
        cards.singleOrNull()?.let { card ->
            return card.rows.sortedBy { it.minutes }.take(HERO_COUNT).map { BusHeroEntry(card.spec.stopId, it) }
        }
        return cards.mapNotNull { card -> card.rows.minByOrNull { it.minutes }?.let { BusHeroEntry(card.spec.stopId, it) } }
            .sortedBy { it.row.minutes }
            .take(HERO_COUNT)
    }

    // endregion

    // region 시간표

    fun dayTabs(items: List<BusTimetableItem>): List<BusTimetableDay> {
        if (items.isEmpty()) return listOf(BusTimetableDay.Weekdays, BusTimetableDay.Saturday, BusTimetableDay.Sunday)
        val merged = items.map { it.route }.toSet().all { route ->
            fun minutesOf(weekday: String) = items.filter { it.route == route && it.weekday == weekday }.map { serviceMinutes(it.time) }.sorted()
            val saturday = minutesOf("saturday")
            minutesOf("weekdays") == saturday && saturday == minutesOf("sunday")
        }
        return if (merged) listOf(BusTimetableDay.Weekdays, BusTimetableDay.Weekends) else {
            listOf(BusTimetableDay.Weekdays, BusTimetableDay.Saturday, BusTimetableDay.Sunday)
        }
    }

    /** 오늘 탭. 04시 이전은 전날로 보고, 공휴일은 일요일 탭이다. */
    fun today(now: LocalDateTime, tabs: List<BusTimetableDay>, holidays: Set<LocalDate> = emptySet()): BusTimetableDay =
        when (dayType(serviceDate(now), holidays)) {
            BusDayType.Saturday -> if (BusTimetableDay.Weekends in tabs) BusTimetableDay.Weekends else BusTimetableDay.Saturday
            BusDayType.Sunday -> if (BusTimetableDay.Weekends in tabs) BusTimetableDay.Weekends else BusTimetableDay.Sunday
            BusDayType.Weekdays -> BusTimetableDay.Weekdays
        }

    fun entries(items: List<BusTimetableItem>, day: BusTimetableDay, routeFilter: String?): List<BusTimetableEntry> {
        val source = when (day) {
            BusTimetableDay.Weekdays -> "weekdays"
            BusTimetableDay.Saturday, BusTimetableDay.Weekends -> "saturday"
            BusTimetableDay.Sunday -> "sunday"
        }
        val sorted = items.filter { it.weekday == source && (routeFilter == null || it.route == routeFilter) }
            .map { it.route to serviceMinutes(it.time) }
            // 자정 이후(다음 날 00:00~03:59) 편은 시간표에 싣지 않는다.
            .filter { it.second < 1440 }
            .sortedWith(compareBy({ it.second }, { it.first }))
        return sorted.mapIndexed { index, (route, minutes) ->
            BusTimetableEntry(route, minutes, isFirst = index == 0, isLast = index == sorted.lastIndex)
        }
    }

    /** 오늘 탭이면 다음 버스 앞의 지난 칸을 하나만 남기고 접는다. */
    fun layout(entries: List<BusTimetableEntry>, isToday: Boolean, nowMinutes: Int, expanded: Boolean): BusTimetableLayout {
        val nextIndex = if (isToday) entries.indexOfFirst { it.minutes >= nowMinutes }.takeIf { it >= 0 } else null
        val hidden = if (isToday && !expanded) maxOf(0, (nextIndex ?: entries.size) - 1) else 0
        val groups = mutableListOf<BusTimetableHourGroup>()
        for (index in hidden until entries.size) {
            val entry = entries[index]
            val state = when {
                index == nextIndex -> BusTimetableState.Next(entry.minutes - nowMinutes)
                isToday && entry.minutes < nowMinutes -> BusTimetableState.Past
                else -> BusTimetableState.Upcoming
            }
            val row = BusTimetableRow(entry, state)
            val hour = entry.minutes / 60
            val last = groups.lastOrNull()
            if (last != null && last.hour == hour) {
                groups[groups.lastIndex] = last.copy(rows = last.rows + row)
            } else {
                groups += BusTimetableHourGroup(hour, listOf(row))
            }
        }
        return BusTimetableLayout(groups, hidden)
    }

    // endregion

    // region 출발 기록

    /** 출발 기록 시트가 보여 주는 날짜: 7 · 2 · 1일 전. */
    fun logColumnDates(today: LocalDate): List<LocalDate> = listOf(7L, 2L, 1L).map { today.minusDays(it) }

    fun departureLogs(columns: List<List<LocalTime>>, nowMinutes: Int, expanded: Boolean): BusDepartureLogLayout {
        var hiddenCount = 0
        val rows = columns.map { times ->
            val minutes = times.map { serviceMinutes(it) }.sorted()
            val next = minutes.indexOfFirst { it >= nowMinutes }.takeIf { it >= 0 }
            if (!expanded) hiddenCount += minutes.count { it < nowMinutes - 60 }
            minutes.mapIndexedNotNull { index, minute ->
                if (!expanded && minute < nowMinutes - 60) {
                    null
                } else {
                    BusDepartureLogRow(
                        time = "%02d:%02d".format((minute / 60) % 24, minute % 60),
                        isPast = minute < nowMinutes,
                        isNext = index == next,
                    )
                }
            }
        }
        return BusDepartureLogLayout(rows, hiddenCount)
    }

    // endregion
}
