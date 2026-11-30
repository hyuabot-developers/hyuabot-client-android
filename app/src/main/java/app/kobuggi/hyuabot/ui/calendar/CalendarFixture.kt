package app.kobuggi.hyuabot.ui.calendar

import java.net.URLDecoder
import java.time.LocalDate
import java.time.YearMonth

/** 디버그 픽스처가 만든, 서버·DB 없이 화면 상태를 그대로 재현하는 값. */
data class CalendarFixtureData(
    val events: List<CalendarEvent>,
    val today: LocalDate,
    val month: YearMonth?,
    val selected: LocalDate?,
    val hidden: Set<Int>,
    val loading: Boolean,
    val error: Boolean,
)

/**
 * 디버그 전용 픽스처 (iOS 디버그 픽스처와 같은 역할). 디자인 보드(Calendar*)의 상태를 그대로 재현한다.
 * `hyuabot://debug/calendar?today=2026-11-24&month=2026-12&selected=2026-11-21&hidden=2,3&cats=1&loading=1&error=1&empty=1`
 * `cats=1`은 실데이터처럼 분류가 하나뿐인 경우, `empty=1`은 일정이 하나도 없는 경우다.
 */
object CalendarFixture {
    val CATEGORIES = listOf(1 to "학사", 2 to "수업", 3 to "등록·장학", 4 to "행사·휴일")

    private data class Row(val id: Int, val category: Int, val title: String, val start: String, val end: String)

    private val SAMPLE = listOf(
        Row(1, 4, "한글날", "2026-10-09", "2026-10-09"),
        Row(2, 2, "2학기 중간고사", "2026-10-19", "2026-10-23"),
        Row(3, 1, "수강 철회 기간", "2026-11-02", "2026-11-06"),
        Row(4, 2, "수업일수 2/3선", "2026-11-09", "2026-11-09"),
        Row(5, 3, "국가장학금 2차 신청", "2026-11-10", "2026-11-17"),
        Row(6, 2, "대학수학능력시험 휴강", "2026-11-19", "2026-11-19"),
        Row(7, 1, "2027-1학기 휴학·복학 신청", "2026-11-23", "2026-11-27"),
        Row(8, 1, "학위청구논문 제출 마감", "2026-11-24", "2026-11-24"),
        Row(9, 4, "교환학생 프로그램 설명회", "2026-11-24", "2026-11-24"),
        Row(10, 2, "2학기 강의평가", "2026-11-30", "2026-12-11"),
        Row(11, 3, "동계 계절학기 등록", "2026-12-07", "2026-12-09"),
        Row(12, 2, "2학기 기말고사", "2026-12-14", "2026-12-18"),
        Row(13, 1, "동계방학 시작", "2026-12-21", "2026-12-21"),
    )

    fun events(singleCategory: Boolean = false): List<CalendarEvent> = SAMPLE.map { row ->
        CalendarEvent(
            id = row.id,
            title = row.title,
            start = LocalDate.parse(row.start),
            end = LocalDate.parse(row.end),
            categoryID = if (singleCategory) 1 else row.category,
            categoryName = if (singleCategory) "전체" else CATEGORIES.first { it.first == row.category }.second,
        )
    }

    fun parse(query: String): CalendarFixtureData {
        val params = query.split("&").filter { it.contains("=") }
            .associate { it.substringBefore("=") to URLDecoder.decode(it.substringAfter("="), "UTF-8") }
        val today = params["today"]?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: LocalDate.of(2026, 11, 20)
        val month = params["month"]?.let { runCatching { YearMonth.parse(it) }.getOrNull() }
        val selected = params["selected"]?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val hidden = params["hidden"].orEmpty().split(",").mapNotNull { it.trim().toIntOrNull() }.toSet()
        val loading = params["loading"] == "1"
        val error = !loading && params["error"] == "1"
        val events = if (params["empty"] == "1" || error || loading) emptyList() else events(params["cats"] == "1")
        return CalendarFixtureData(events, today, month, selected, hidden, loading, error)
    }
}
