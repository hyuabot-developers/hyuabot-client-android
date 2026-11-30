package app.kobuggi.hyuabot.ui.subway

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

// 전철 화면의 표시 규칙(iOS SubwayDisplayLogic · SubwayHanyangTransfer를 옮김). 문구는 만들지 않고 값만 돌려주며, 글자는 화면이 리소스로 적는다.

enum class SubwayLine { Line4, Suin }

enum class SubwayHeading(val api: String) { Up("up"), Down("down") }

/** 서버가 주는 요일 구분. 00~04시 열차는 전날 시간표에 속한다(운행일). */
enum class SubwayDayType(val api: String) {
    Weekdays("weekdays"),
    Weekends("weekends"),
    ;

    companion object {
        fun of(date: LocalDate): SubwayDayType =
            if (date.dayOfWeek.value >= 6) Weekends else Weekdays

        fun serviceDay(now: LocalDateTime): SubwayDayType =
            of(if (now.hour < SERVICE_DAY_START_HOUR) now.toLocalDate().minusDays(1) else now.toLocalDate())
    }
}

/** 도착 정보 한 편. 실시간 도착과 시간표 기준 도착을 같은 모양으로 담는다. */
data class SubwayArrival(
    val terminalId: String,
    val terminalName: String,
    val originId: String?,
    val minutes: Int,
    val isRealtime: Boolean,
    val isLast: Boolean,
    val status: Int?,
    val location: String?,
)

enum class SubwayPositionKind { Entering, Arrived, Departed }

/** 열차 위치 부제('중앙 출발'). 위치와 상태가 모두 있을 때만 만든다. */
data class SubwayPosition(val kind: SubwayPositionKind, val location: String)

/** 방면 카드의 한 행 또는 히어로 한 칸. */
data class SubwayArrivalRow(
    val destination: String,
    val minutes: Int,
    val isSoon: Boolean,
    val isRealtime: Boolean,
    val isLast: Boolean,
    val position: SubwayPosition?,
)

enum class SubwayRouteLine {
    Line4,
    Suin,
    ;

    companion object {
        fun from(stationId: String): SubwayRouteLine = if (stationId.startsWith("K4")) Line4 else Suin
    }
}

data class SubwayTransferLeg(
    val line: SubwayRouteLine,
    val terminalName: String,
    val minutes: Int,
    val position: SubwayPosition? = null,
)

/** 빠른 환승 경로 한 줄. [second]가 없으면 갈아타지 않는 직통이다. */
data class SubwayTransferRoute(
    val first: SubwayTransferLeg,
    val waitMinutes: Int?,
    val second: SubwayTransferLeg?,
)

object SubwayDisplayLogic {
    /** 한대앞 4호선 · 수인분당선 역 ID. */
    const val LINE4_STATION_ID = "K449"
    const val SUIN_STATION_ID = "K251"

    const val MAX_ROWS_PER_DIRECTION = 4
    const val MAX_TRANSFER_ROUTES = 4

    fun position(location: String?, status: Int?): SubwayPosition? {
        if (location.isNullOrEmpty() || status == null) return null
        val kind = when (status) {
            0 -> SubwayPositionKind.Entering
            1 -> SubwayPositionKind.Arrived
            2, 3 -> SubwayPositionKind.Departed
            else -> return null
        }
        return SubwayPosition(kind, location)
    }

    fun isSoon(arrival: SubwayArrival): Boolean = arrival.isRealtime && (arrival.status == 3 || arrival.minutes <= 1)

    fun arrivalRow(arrival: SubwayArrival): SubwayArrivalRow = SubwayArrivalRow(
        destination = arrival.terminalName,
        minutes = arrival.minutes,
        isSoon = isSoon(arrival),
        isRealtime = arrival.isRealtime,
        isLast = arrival.isLast,
        position = if (arrival.isRealtime) position(arrival.location, arrival.status) else null,
    )

    /** 방면별로 서버 순서 그대로 최대 4편. 정렬 · 병합은 하지 않는다. */
    fun directionRows(arrivals: List<SubwayArrival>): List<SubwayArrivalRow> =
        arrivals.take(MAX_ROWS_PER_DIRECTION).map(::arrivalRow)

    /** 운행일 시([SubwayTimetableCell.hour] · [SubwayHourBlock.hour])가 자정을 넘긴 시각(24시 이상)인지. */
    fun isAfterMidnight(hour: Int): Boolean = hour >= 24

    // ───────────────────────── 시간표 ─────────────────────────

    /** 시각을 운행일 분으로 바꾼다(초는 버린다). 04시 이전은 전날 24~27시로 본다. */
    fun sortableMinutes(time: LocalTime): Int = (if (time.hour < SERVICE_DAY_START_HOUR) time.hour + 24 else time.hour) * 60 + time.minute

    /** 지금 시각의 운행일 분. 시간표의 지난 열차 · 다음 열차를 가를 때 쓴다. */
    fun nowMinutes(now: LocalDateTime): Int = sortableMinutes(now.toLocalTime())

    /** 한 노선의 시간표 행을 시각순(같으면 서버 순서)으로 놓고 첫차 · 막차 표시를 붙인다. */
    fun departures(items: List<Pair<LocalTime, String>>, line: SubwayLine): List<SubwayDeparture> {
        val sorted = items.mapIndexed { index, item -> Triple(sortableMinutes(item.first), index, item.second) }
            .sortedWith(compareBy({ it.first }, { it.second }))
        return sorted.mapIndexed { index, item ->
            SubwayDeparture(item.first, item.third, line, isFirst = index == 0, isLast = index == sorted.lastIndex)
        }
    }

    /** 여러 노선의 열차를 시각순으로 합친다(4호선 하행 + 수인분당선 하행). */
    fun merged(lists: List<List<SubwayDeparture>>): List<SubwayDeparture> {
        val sorted = lists.flatten().withIndex().sortedWith(compareBy({ it.value.minutes }, { it.index })).map { it.value }
        return sorted.mapIndexed { index, departure -> departure.copy(isFirst = index == 0, isLast = index == sorted.lastIndex) }
    }

    /**
     * 시간표를 시 블록으로 나눈다. [nowMinutes]가 있으면(오늘 요일) 다음 열차를 정하고, 접혀 있을 때 그 앞의 지난 열차를 숨긴다.
     * 숨기는 수 = 다음 열차의 index(남은 열차가 없으면 count − 1).
     */
    fun timetableLayout(departures: List<SubwayDeparture>, nowMinutes: Int?, expanded: Boolean): SubwayTimetableLayout {
        val next = nowMinutes?.let { now -> departures.indexOfFirst { it.minutes >= now }.takeIf { it >= 0 } }
        val hidden = if (nowMinutes != null && !expanded) maxOf(0, next ?: (departures.size - 1)) else 0
        val blocks = mutableListOf<SubwayHourBlock>()
        departures.forEachIndexed { index, departure ->
            if (index < hidden) return@forEachIndexed
            val isNext = index == next
            val hour = departure.minutes / 60
            val cell = SubwayTimetableCell(
                hour = hour,
                minute = departure.minutes % 60,
                destination = departure.terminalName,
                line = departure.line,
                isPast = nowMinutes != null && departure.minutes < nowMinutes,
                isNext = isNext,
                minutesUntil = if (isNext) nowMinutes?.let { maxOf(0, departure.minutes - it) } else null,
                isFirst = departure.isFirst,
                isLast = departure.isLast,
            )
            val last = blocks.lastOrNull()
            if (last != null && last.hour == hour) {
                blocks[blocks.lastIndex] = last.copy(cells = last.cells + cell)
            } else {
                blocks += SubwayHourBlock(hour, listOf(cell))
            }
        }
        return SubwayTimetableLayout(hidden, blocks)
    }

    /** 노선의 한대앞 역 ID. 실시간 · 시간표를 이 역 기준으로 불러온다. */
    fun timetableStation(line: SubwayLine): String = if (line == SubwayLine.Line4) LINE4_STATION_ID else SUIN_STATION_ID

    /** 4호선 하행(안산 · 오이도 방면) 시간표는 수인분당선 하행과 합쳐 보인다. */
    fun isMerged(line: SubwayLine, heading: SubwayHeading): Boolean = line == SubwayLine.Line4 && heading == SubwayHeading.Down
}

/** 시간표에 나열되는 열차 한 편. [minutes]는 운행일 분(00~04시는 24시 이후). */
data class SubwayDeparture(
    val minutes: Int,
    val terminalName: String,
    val line: SubwayLine,
    val isFirst: Boolean,
    val isLast: Boolean,
)

data class SubwayTimetableCell(
    /** 운행일 시(24 이상은 자정 이후). 표시할 때는 24로 나눈 나머지를 쓴다. */
    val hour: Int,
    val minute: Int,
    val destination: String,
    val line: SubwayLine,
    val isPast: Boolean,
    val isNext: Boolean,
    /** 다음 열차까지 남은 분. 다음 열차가 아니면 null. */
    val minutesUntil: Int?,
    val isFirst: Boolean,
    val isLast: Boolean,
)

data class SubwayHourBlock(val hour: Int, val cells: List<SubwayTimetableCell>)

data class SubwayTimetableLayout(val hiddenPastCount: Int, val blocks: List<SubwayHourBlock>)

/** 이 시각(시) 전의 열차는 전날 운행일에 속한다. */
internal const val SERVICE_DAY_START_HOUR = 4
