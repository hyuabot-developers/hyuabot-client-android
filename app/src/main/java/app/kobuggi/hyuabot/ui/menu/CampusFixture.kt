package app.kobuggi.hyuabot.ui.menu

import java.time.LocalDate

/** 보드(Campus, CampusSeoul, CampusFull …)의 상태를 그대로 만드는 표본. 미리보기·UI 테스트용이라 네트워크가 필요 없다. */
object CampusFixture {
    val today: LocalDate = LocalDate.of(2026, 11, 20)

    val events = listOf(
        CampusEvent(1, "2학기 수강 정정 기간", "학사", LocalDate.of(2026, 11, 20), LocalDate.of(2026, 11, 22), CampusEventBadge.Ongoing),
        CampusEvent(2, "기말고사 수강 신청", "수강", LocalDate.of(2026, 11, 23), LocalDate.of(2026, 11, 27), CampusEventBadge.Days(3)),
        CampusEvent(3, "교환학생 프로그램 설명회", "국제", LocalDate.of(2026, 11, 24), LocalDate.of(2026, 11, 24), CampusEventBadge.Days(4)),
    )

    private val bus = CampusCommuterHero(
        routeName = "4",
        routeSummary = "천호/잠실/성남/수내",
        running = true,
        departTime = "06:46",
        departStop = "잠실5단지A 528동",
        arriveTime = "08:30",
        arriveStop = "ERICA 민주광장",
    )

    /** ERICA, 통학버스 운행 중 + 다가오는 일정 카드 3행 (CampusCommuter · CampusFull). */
    val commuter = CampusUiState(
        campusID = CampusLogic.ERICA_CAMPUS_ID,
        hero = CampusHero.Commuter(bus),
        events = events,
        showsEventCard = true,
    )

    /** 서울 캠퍼스: 학사일정 히어로, 일정 카드 숨김 (CampusSeoul). */
    val seoul = CampusUiState(campusID = 1, hero = CampusHero.Events(events[0], events.drop(1)), events = events)

    /** 하교 버스가 캠퍼스를 떠난 뒤: 히어로는 남고 출발 시각에 취소선. */
    val departed = commuter.copy(
        hero = CampusHero.Commuter(
            bus.copy(
                routeName = "D",
                running = false,
                departed = true,
                departTime = "17:40",
                departStop = "ERICA 민주광장",
                arriveTime = "19:00",
                arriveStop = "잠실5단지A 528동",
            ),
        ),
    )

    val loading = commuter.copy(hero = CampusHero.Loading)

    val failed = commuter.copy(hero = CampusHero.Failed)

    /** 오늘 운행하지 않는 ERICA: 통학버스 없음 → 학사일정 히어로. */
    val commuterOff = CampusUiState(hero = CampusHero.Events(events[0], events.drop(1)), events = events)

    fun byName(name: String): CampusUiState? = when (name) {
        "commuter" -> commuter
        "departed" -> departed
        "seoul" -> seoul
        "loading" -> loading
        "failed" -> failed
        "commuterOff" -> commuterOff
        else -> null
    }
}
