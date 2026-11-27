package app.kobuggi.hyuabot.ui.commuter

import java.time.LocalDate

/**
 * 디버그 전용 픽스처 (iOS CommuterDebugFixture와 같은 역할). 시각·위치·기간을 고정해 디자인 보드의 상태를 그대로 재현한다.
 * `hyuabot://debug/commuter?now=06:38&lat=..&lng=..&period=semester&holiday=none&loading=first&error=1&dir=to&route=4&expanded=1&sheet=3`
 * dir=는 그 방향의 내 근처(없으면 첫) 노선을 고르고, route=는 노선을 직접 고른다.
 */
data class CommuterFixture(
    val date: LocalDate,
    val nowMinutes: Int,
    val periodType: String,
    val holidayType: String?,
    val location: GeoPoint?,
    val loading: String,
    val error: Boolean,
    val selection: CommuterSelection,
    val sheetIndex: Int?,
) {
    val routes: List<CommuterRoute> get() = SAMPLE_ROUTES

    val context: CommuterServiceContext
        get() = CommuterServiceContext(date, nowMinutes, periodType, holidayType = holidayType, userLocation = location)

    companion object {
        fun parse(query: String?): CommuterFixture {
            val params = query.orEmpty().split("&").filter { it.contains("=") }
                .associate { it.substringBefore("=") to java.net.URLDecoder.decode(it.substringAfter("="), "UTF-8") }
            val lat = params["lat"]?.toDoubleOrNull()
            val lng = params["lng"]?.toDoubleOrNull()
            val noLocation = params["locate"] == "0"
            val direction = when (params["dir"]) {
                "to" -> CommuterDirection.ToCampus
                "from" -> CommuterDirection.FromCampus
                else -> null
            }
            val date = params["date"]?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: LocalDate.of(2026, 11, 9)
            val now = params["now"]?.let { CommuterLogic.minutes(it) } ?: (6 * 60 + 38)
            val period = params["period"] ?: "semester"
            val holiday = params["holiday"]?.takeIf { it != "none" }
            val location = if (noLocation) null else GeoPoint(lat ?: 37.5162, lng ?: 127.0998)
            val route = params["route"]?.takeIf { it.isNotEmpty() }
                ?: direction?.let { CommuterLogic.routeFor(SAMPLE_ROUTES, CommuterServiceContext(date, now, period, holidayType = holiday, userLocation = location), it) }
            return CommuterFixture(
                date = date,
                nowMinutes = now,
                periodType = period,
                holidayType = holiday,
                location = location,
                loading = params["loading"] ?: "none",
                error = params["error"] == "1",
                selection = CommuterSelection(route, params["expanded"] == "1"),
                sheetIndex = params["sheet"]?.toIntOrNull(),
            )
        }

        private fun s(time: String, name: String, detail: String, lat: Double, lng: Double) =
            CommuterStop(if (time == "00:00") null else time, name, detail, lat, lng)

        /** 디자인 보드(2026-11-07 backend)의 표본 노선. */
        val SAMPLE_ROUTES: List<CommuterRoute> = listOf(
            CommuterRoute(
                "4", "천호/잠실/성남/수내",
                listOf(
                    s("06:35", "천호역 9번출구 광성교회", "", 37.5378, 127.1229), s("06:39", "풍납사거리 KEB하나은행", "쌍용APT 입구", 37.5276, 127.1186),
                    s("06:42", "잠실4동 우체국", "잠실초등학교 옆", 37.52, 127.1123), s("06:46", "잠실5단지A 528동", "잠실역 6번출구", 37.5149, 127.0985),
                    s("06:49", "잠실123한의원", "석촌역 8번출구", 37.5068, 127.1054), s("06:51", "석촌동 동화빌딩 횡단보도 앞", "석촌역 5번출구", 37.5035, 127.1083),
                    s("06:53", "농협송파가락지점", "송파역 4번출구 · 일신여상 건너편", 37.5003, 127.1113), s("06:56", "가락몰 2관", "가락시장역 2번출구", 37.4941, 127.117),
                    s("06:57", "문정역 3번 출구", "", 37.4861, 127.1221), s("07:02", "장지역 3번 출구", "", 37.4784, 127.126),
                    s("07:12", "태평역 5번출구 횡단보도", "", 37.4393, 127.1276), s("07:17", "모란시티 GS25 앞", "", 37.4297, 127.1292),
                    s("07:22", "야탑역 KEB하나은행", "야탑역 3번출구", 37.4112, 127.1285), s("07:27", "이매역 (07-197)", "이매역 9번출구 · 이매촌진흥A 808동", 37.3968, 127.1281),
                    s("07:30", "서현역 AK백화점 (07-169)", "서현역 2번출구 · 육교 아래", 37.3844, 127.1243),
                    s("07:33", "수내역 롯데백화점 (07-100)", "수내역 1·2번출구 · 육교 아래", 37.3778, 127.1151), s("08:30", "ERICA 민주광장", "", 37.2991, 126.8348),
                ),
            ),
            CommuterRoute(
                "5", "정자/죽전/수지/광교",
                listOf(
                    s("07:15", "정자역 4번출구", "", 37.3664, 127.1079), s("07:18", "미금역 청솔마을 2001아울렛 (07-331)", "미금역 8번출구", 37.3508, 127.1086),
                    s("07:21", "오리역 택시정류장", "오리역 4번출구", 37.3393, 127.1087), s("07:23", "죽전초중고교 대현초교 (29-219)", "LG베스트샵 죽전본점 건너편", 37.3322, 127.1087),
                    s("07:24", "죽전사거리 타이어365", "죽전역 1번출구 · 신세계백화점 건너편", 37.3261, 127.1081), s("07:28", "수지구청 (47-091)", "수지우체국 옆", 37.3209, 127.0967),
                    s("07:29", "용인시평생학습관 (29-097)", "수지도서관 앞", 37.3196, 127.0948), s("07:31", "풍덕고교사거리 (29-760)", "현대성우A 813동", 37.3171, 127.0906),
                    s("07:34", "현대홈타운 (47-954)", "망현1육교 위", 37.3099, 127.0831), s("07:36", "메르세데스벤츠코리아 용인수지센터", "상현프라자 건너편", 37.3039, 127.0754),
                    s("07:40", "광교마을 린병원 (47-767)", "광교경남아너스빌APT 건너편", 37.2996, 127.0662), s("07:47", "수원광교박물관 (04-057)", "광교사거리", 37.2951, 127.0513),
                    s("08:30", "ERICA 민주광장", "", 37.2991, 126.8348),
                ),
            ),
            CommuterRoute(
                "D", "수지/죽전/정자/야탑",
                listOf(
                    s("17:40", "ERICA 본관 앞 사거리", "", 37.2984, 126.8336), s("00:00", "상현프라자", "", 0.0, 0.0), s("00:00", "상현마을 현대홈타운", "망현1육교", 0.0, 0.0),
                    s("00:00", "풍덕고교 사거리", "", 0.0, 0.0), s("00:00", "수지구청 사거리", "", 0.0, 0.0), s("00:00", "죽전사거리", "죽전역", 0.0, 0.0),
                    s("00:00", "오리역", "", 0.0, 0.0), s("00:00", "미금역", "", 0.0, 0.0), s("00:00", "정자역", "", 0.0, 0.0), s("00:00", "수내역", "", 0.0, 0.0),
                    s("00:00", "서현역", "", 0.0, 0.0), s("00:00", "이매역", "", 0.0, 0.0), s("00:00", "야탑역", "", 0.0, 0.0), s("00:00", "모란역", "", 0.0, 0.0),
                ),
            ),
        )
    }
}
