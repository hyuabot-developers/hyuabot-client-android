package app.kobuggi.hyuabot.ui.shuttle

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

// 셔틀 시간표 화면이 쓰는 값과 규칙(DevShuttle5 · iOS ShuttleTimetableVC). Context · R 없이 만들어 단위 테스트에서 그대로 쓴다.

/** 시간표 기간 선택. [api]는 서버 period 값이고, 자동 · 날짜는 그 날짜의 기간을 서버가 알려 준다. */
internal enum class ShuttlePeriodChoice(val api: String?) {
    Auto(null),
    Semester("semester"),
    VacationSession("vacation_session"),
    Vacation("vacation"),
    Date(null),
}

/** 한 경로의 시간표 조건. [date]는 [period]가 Date일 때만 쓴다. */
internal data class ShuttleTimetableQuery(
    val stop: ShuttleStop,
    val direction: ShuttleDirection,
    val period: ShuttlePeriodChoice = ShuttlePeriodChoice.Auto,
    val date: LocalDate? = null,
)

internal enum class ShuttleDayTab { Weekday, Weekend }

/** 서버가 준 한 편. [weekday]는 서버가 붙인 평일(true) · 주말(false) 구분이다. */
internal data class ShuttleTimetableItem(
    val time: LocalTime,
    val weekday: Boolean,
    val routeTag: String,
    val routeName: String,
    val stops: List<ShuttleVia>,
    val temporary: Boolean = false,
) {
    fun toTrip(): ShuttleTrip = ShuttleTrip(0, routeTag, routeName, time, stops, temporary)
}

/** 칸의 시각 상태: 지난 편 · 다음 편(오늘 탭의 지금 이후 첫 편) · 그 밖. */
internal sealed interface ShuttleCellState {
    data object Past : ShuttleCellState

    data class Next(val minutesUntil: Int) : ShuttleCellState

    data object Upcoming : ShuttleCellState
}

internal data class ShuttleTimetableCell(
    val item: ShuttleTimetableItem,
    val chip: ShuttleChip,
    val state: ShuttleCellState,
    val isFirst: Boolean,
    val isLast: Boolean,
)

/** 시 블록 하나. [hour]는 운행일 기준 시(04시 이전은 24 이상)라 자정 넘은 편이 23시대 뒤에 온다. */
internal data class ShuttleHourGroup(val hour: Int, val cells: List<ShuttleTimetableCell>) {
    val displayHour: Int get() = hour % 24
    val afterMidnight: Boolean get() = hour >= 24
    val hasNext: Boolean get() = cells.any { it.state is ShuttleCellState.Next }
}

/**
 * 시간표 격자 배치. [hiddenPastCount]는 접혀서 가려진 지난 편 수, [pastCount]는 지난 편 전체 수.
 * [next]는 오늘 탭에서 지금 이후 첫 편(없으면 null).
 */
internal data class ShuttleTimetableLayout(
    val groups: List<ShuttleHourGroup>,
    val hiddenPastCount: Int,
    /** 접기 버튼을 보일지: 오늘 탭에서 지난 편이 있고 편이 둘 이상일 때. */
    val canFold: Boolean,
    val next: ShuttleTimetableCell?,
    val first: ShuttleTimetableItem?,
    val last: ShuttleTimetableItem?,
)

internal object ShuttleTimetableLogic {
    /**
     * 같은 날 종류(평일 · 주말)의 같은 시각은 한 편으로 합치고 운행일 시각 순으로 정렬한다.
     * 서버는 주말 order에 같은 시각을 두 번씩 주므로(41건 → 27편) 클라이언트에서 줄인다. iOS는 이 처리가 없다.
     */
    fun dedupe(items: List<ShuttleTimetableItem>): List<ShuttleTimetableItem> =
        items.distinctBy { it.weekday to it.time }.sortedBy { ShuttleDisplayLogic.serviceSeconds(it.time) }

    fun itemsOf(items: List<ShuttleTimetableItem>, tab: ShuttleDayTab): List<ShuttleTimetableItem> =
        items.filter { it.weekday == (tab == ShuttleDayTab.Weekday) }

    /** 그 날짜가 쓰는 탭: 토 · 일 · 공휴일이면 주말(iOS 기본 탭 규칙). */
    fun tabOf(date: LocalDate, holiday: Boolean): ShuttleDayTab =
        if (holiday || date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY) ShuttleDayTab.Weekend else ShuttleDayTab.Weekday

    /**
     * 칸 노선 글자(iOS ShuttleTimetableCellView + DevShuttle5).
     * 한대앞 → 예술인은 모두 순환, 캠퍼스로 오는 정류장은 이름 끝 S · CDS면 셔틀콕(terminal 색), 그 밖에는 기숙사(fallback 색).
     * 나머지는 실시간 방면 카드 규칙 그대로다.
     */
    fun cellChip(stop: ShuttleStop, direction: ShuttleDirection, tag: String, routeName: String): ShuttleChip = when {
        stop == ShuttleStop.Station && direction == ShuttleDirection.Terminal ->
            ShuttleChip(ShuttleChipKind.Circular, ShuttleChipLabel.Circular)
        stop.isInbound ->
            if (tag == "CDS" || routeName.endsWith("S")) {
                ShuttleChip(ShuttleChipKind.Terminal, ShuttleChipLabel.Shuttlecock)
            } else {
                ShuttleChip(ShuttleChipKind.Fallback, ShuttleChipLabel.Dormitory)
            }
        else -> ShuttleDisplayLogic.chip(stop, direction, tag, routeName)
    }

    /** 도착 정류장(방면 끝, 캠퍼스는 종착)의 경유 줄. 없으면 null. */
    fun arrival(stop: ShuttleStop, direction: ShuttleDirection, item: ShuttleTimetableItem): ShuttleVia? =
        ShuttleDisplayLogic.viaStops(stop, direction, item.toTrip()).lastOrNull()?.takeIf { it.stop != stop.id }

    /**
     * 한 탭의 격자 배치.
     * @param items 그 탭의 편(중복 제거 · 정렬 끝남).
     * @param nowSeconds 오늘 탭일 때 지금의 운행일 초. 오늘 탭이 아니면 null(모두 Upcoming, 접기 없음).
     * @param expanded 지난 편 접기를 펼쳤는지.
     */
    fun layout(
        stop: ShuttleStop,
        direction: ShuttleDirection,
        items: List<ShuttleTimetableItem>,
        nowSeconds: Int?,
        expanded: Boolean,
    ): ShuttleTimetableLayout {
        val nowMinutes = nowSeconds?.div(60)
        val minutes = items.map { ShuttleDisplayLogic.serviceSeconds(it.time) / 60 }
        val pastCount = if (nowMinutes == null) 0 else minutes.count { it < nowMinutes }
        val nextIndex = if (nowMinutes != null && pastCount < items.size) pastCount else -1
        val cells = items.mapIndexed { index, item ->
            val state = when {
                nowMinutes == null -> ShuttleCellState.Upcoming
                index < pastCount -> ShuttleCellState.Past
                index == nextIndex -> ShuttleCellState.Next((minutes[index] - nowMinutes).coerceAtLeast(0))
                else -> ShuttleCellState.Upcoming
            }
            ShuttleTimetableCell(item, cellChip(stop, direction, item.routeTag, item.routeName), state, index == 0, index == items.lastIndex)
        }
        // 숨기는 수 = 지난 편 수. 접기는 오늘 탭에서만 있고, 전부 지났으면 접지 않는다(iOS foldsPastRows).
        val hidden = if (nowMinutes == null || expanded || pastCount >= items.size) 0 else pastCount
        val groups = cells.drop(hidden)
            .groupBy { ShuttleDisplayLogic.serviceSeconds(it.item.time) / 3600 }
            .map { (hour, hourCells) -> ShuttleHourGroup(hour, hourCells) }
        return ShuttleTimetableLayout(groups, hidden, nowMinutes != null && pastCount in 1 until items.size, cells.getOrNull(nextIndex), items.firstOrNull(), items.lastOrNull())
    }
}
