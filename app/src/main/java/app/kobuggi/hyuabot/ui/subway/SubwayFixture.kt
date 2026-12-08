package app.kobuggi.hyuabot.ui.subway

import android.os.Bundle
import app.kobuggi.hyuabot.BuildConfig
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** 디버그 전용 고정 화면(iOS SubwayDebugFixture를 옮김). `hyuabot://debug/subway?state=late`처럼 부른다. */
internal object SubwayFixture {
    private val Today: LocalDate = LocalDate.now()

    /** 디버그 빌드에서 `subwayFixture` 인자(딥링크 쿼리)의 `state=` 값. 릴리스 빌드이거나 인자가 없으면 null. */
    fun stateName(arguments: Bundle?): String? =
        arguments?.getString("subwayFixture")?.takeIf { BuildConfig.DEBUG && it.isNotEmpty() }
            ?.substringAfter("state=")?.substringBefore("&")

    /** 실시간 화면: 상태 이름 → 화면 상태 · 시작 탭. 모르는 이름은 null(실제 데이터를 쓴다). */
    fun realtime(name: String): Pair<SubwayUiState, SubwayTab>? = when (name) {
        "default", "line4" -> SubwayUiState.Ready(model(late = false)) to SubwayTab.Line4
        "suin" -> SubwayUiState.Ready(model(late = false)) to SubwayTab.Suin
        "transfer" -> SubwayUiState.Ready(model(late = false)) to SubwayTab.Transfer
        "late" -> SubwayUiState.Ready(model(late = true)) to SubwayTab.Line4
        "lateTransfer" -> SubwayUiState.Ready(model(late = true)) to SubwayTab.Transfer
        "loading" -> SubwayUiState.Loading to SubwayTab.Line4
        "loadingTransfer" -> SubwayUiState.Loading to SubwayTab.Transfer
        "error" -> SubwayUiState.Failed to SubwayTab.Line4
        else -> null
    }

    fun timetable(name: String): SubwayTimetableUiState? {
        fun at(hour: Int, minute: Int) = LocalDateTime.of(Today, LocalTime.of(hour, minute))
        fun state(
            line: SubwayLine,
            heading: SubwayHeading,
            now: LocalDateTime,
            day: SubwayDayType? = null,
            load: SubwayTimetableLoad? = null,
            delayed: Boolean = false,
        ): SubwayTimetableUiState {
            val today = SubwayDayType.Weekdays
            val merged = SubwayDisplayLogic.isMerged(line, heading)
            fun list(type: SubwayDayType): List<SubwayDeparture> {
                val primary = departures(line, heading, type)
                val all = if (merged) SubwayDisplayLogic.merged(listOf(primary, departures(SubwayLine.Suin, SubwayHeading.Down, type))) else primary
                // 지연 고정 화면이 칸을 찾도록 열차번호를 "F<분>"으로 단다.
                return all.map { it.copy(trainNumber = "F${it.minutes}") }
            }
            // 지금 이후 4편: 17분 · 12분 늦음, 제시간, 시간대를 넘기는 40분 늦음.
            val nowMinutes = SubwayDisplayLogic.nowMinutes(now)
            val delays = if (!delayed) emptyMap() else list(today).filter { it.minutes >= nowMinutes }.take(4)
                .zip(listOf(17, 12, 0, 40)).associate { (departure, delay) -> "F${departure.minutes}" to delay }
            return SubwayTimetableUiState(
                line = line,
                heading = heading,
                now = now,
                today = today,
                day = day ?: today,
                load = load ?: SubwayTimetableLoad.Ready(list(SubwayDayType.Weekdays), list(SubwayDayType.Weekends)),
                delays = delays,
            )
        }
        return when (name) {
            "default" -> state(SubwayLine.Line4, SubwayHeading.Up, at(14, 2))
            "weekend" -> state(SubwayLine.Line4, SubwayHeading.Up, at(14, 2), day = SubwayDayType.Weekends)
            "oido" -> state(SubwayLine.Line4, SubwayHeading.Down, at(14, 2))
            "delay" -> state(SubwayLine.Line4, SubwayHeading.Down, at(14, 2), delayed = true)
            "delaySuin" -> state(SubwayLine.Suin, SubwayHeading.Down, at(14, 2), delayed = true)
            "last" -> state(SubwayLine.Suin, SubwayHeading.Down, at(23, 40))
            "loading" -> state(SubwayLine.Line4, SubwayHeading.Up, at(14, 2), load = SubwayTimetableLoad.Loading)
            "error" -> state(SubwayLine.Line4, SubwayHeading.Up, at(14, 2), load = SubwayTimetableLoad.Failed)
            else -> null
        }
    }

    private fun arrival(
        terminal: String,
        minutes: Int,
        realtime: Boolean,
        status: Int? = null,
        location: String? = null,
        isLast: Boolean = false,
        delay: Int? = null,
    ) =
        SubwayArrival(
            terminalId = "",
            terminalName = terminal,
            originId = null,
            minutes = minutes,
            isRealtime = realtime,
            isLast = isLast,
            status = status,
            location = location,
            delayMinutes = delay,
        )

    private fun model(late: Boolean): SubwayScreenModel {
        fun rows(vararg items: SubwayArrival) = SubwayDisplayLogic.directionRows(items.toList())
        val now = LocalDateTime.of(Today, if (late) LocalTime.of(0, 41) else LocalTime.of(14, 2))
        if (late) {
            return SubwayScreenModel(
                line4Up = emptyList(),
                line4Down = rows(arrival("안산", 6, true, 1, "반월", isLast = true, delay = 9)),
                suinUp = emptyList(),
                suinDown = emptyList(),
                toIncheon = emptyList(),
                toHanyang = emptyList(),
                loadedAt = now,
            )
        }
        return SubwayScreenModel(
            line4Up = rows(
                arrival("당고개", 2, true, 2, "중앙", isLast = true, delay = 17),
                arrival("진접", 7, true, 1, "고잔"),
                arrival("당고개", 12, true, 0, "초지", delay = 12),
                arrival("사당", 19, false),
            ),
            line4Down = rows(
                arrival("오이도", 1, true, 3, "상록수"),
                arrival("안산", 6, true, 1, "반월", delay = 9),
                arrival("오이도", 13, true, 2, "수리산", delay = 2),
                arrival("오이도", 22, false),
            ),
            suinUp = rows(arrival("왕십리", 4, true, 2, "중앙"), arrival("고색", 15, true, 1, "초지"), arrival("왕십리", 27, false)),
            suinDown = rows(arrival("인천", 9, true, 2, "야목"), arrival("오이도", 24, false), arrival("인천", 38, false)),
            toIncheon = listOf(
                SubwayTransferRoute(
                    first = SubwayTransferLeg(SubwayRouteLine.Line4, "오이도", 1),
                    waitMinutes = 4,
                    second = SubwayTransferLeg(SubwayRouteLine.Suin, "인천", 19),
                ),
                SubwayTransferRoute(SubwayTransferLeg(SubwayRouteLine.Suin, "인천", 9), null, null),
            ),
            toHanyang = listOf(
                SubwayTransferRoute(
                    first = SubwayTransferLeg(SubwayRouteLine.Suin, "왕십리", 28, SubwayDisplayLogic.position("달월", 2)),
                    waitMinutes = 3,
                    second = SubwayTransferLeg(SubwayRouteLine.Line4, "당고개", 31),
                ),
                SubwayTransferRoute(SubwayTransferLeg(SubwayRouteLine.Suin, "왕십리", 34, SubwayDisplayLogic.position("인천논현", 1)), null, null),
            ),
            loadedAt = now,
        )
    }

    /** iOS 고정 화면과 같은 배차 간격으로 하루치 시간표를 만든다. */
    private fun departures(line: SubwayLine, heading: SubwayHeading, day: SubwayDayType): List<SubwayDeparture> {
        val destinations: List<String>
        val first: Int
        val last: Int
        val lastDestination: String
        when (line to heading) {
            SubwayLine.Line4 to SubwayHeading.Up -> {
                destinations = listOf("당고개", "진접", "당고개", "사당"); first = 5 * 60 + 14; last = 0 * 60 + 6; lastDestination = "당고개"
            }
            SubwayLine.Line4 to SubwayHeading.Down -> {
                destinations = listOf("오이도", "안산"); first = 5 * 60 + 31; last = 0 * 60 + 52; lastDestination = "안산"
            }
            SubwayLine.Suin to SubwayHeading.Up -> {
                destinations = listOf("왕십리", "고색", "왕십리"); first = 5 * 60 + 22; last = 23 * 60 + 51; lastDestination = "왕십리"
            }
            else -> {
                destinations = listOf("인천", "오이도", "인천"); first = 5 * 60 + 40; last = 23 * 60 + 58; lastDestination = "인천"
            }
        }
        val rawLast = if (last < 4 * 60) last + 24 * 60 else last
        val items = mutableListOf<Pair<LocalTime, String>>()
        var minutes = first
        var index = 0
        while (minutes < rawLast) {
            items += LocalTime.of((minutes / 60) % 24, minutes % 60) to destinations[index % destinations.size]
            minutes += headway(line, (minutes / 60) % 24, day) + (index % 3) - 1
            index++
        }
        items += LocalTime.of((rawLast / 60) % 24, rawLast % 60) to lastDestination
        return SubwayDisplayLogic.departures(items, line)
    }

    private fun headway(line: SubwayLine, hour: Int, day: SubwayDayType): Int {
        val base = if (line == SubwayLine.Suin) {
            if (hour < 7 || hour >= 22) 20 else if (hour == 7 || hour == 8 || hour == 18) 12 else 16
        } else {
            when {
                hour < 6 || hour >= 23 -> 14
                hour == 7 || hour == 8 || hour == 18 -> 6
                hour == 6 || hour == 17 || hour == 19 -> 8
                else -> 10
            }
        }
        val weekendAddition = if (day == SubwayDayType.Weekends) (if (line == SubwayLine.Suin) 4 else 3) else 0
        return base + weekendAddition
    }
}
