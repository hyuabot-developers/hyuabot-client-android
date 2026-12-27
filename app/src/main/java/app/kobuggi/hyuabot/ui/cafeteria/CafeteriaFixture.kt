package app.kobuggi.hyuabot.ui.cafeteria

import app.kobuggi.hyuabot.service.cafeteria.CafeteriaMenuReportSnapshot
import app.kobuggi.hyuabot.service.cafeteria.CafeteriaMenuReportTarget
import app.kobuggi.hyuabot.service.cafeteria.CafeteriaReportKind
import app.kobuggi.hyuabot.service.cafeteria.CafeteriaReportKindState
import app.kobuggi.hyuabot.service.time.MealPeriod
import java.time.LocalDate

/**
 * 보드(Cafeteria, CafeteriaTomorrow, CafeteriaEmpty …)의 상태를 그대로 만드는 표본. 디버그 딥링크
 * `hyuabot://debug/cafeteria?state=…`로만 열리며, 네트워크가 필요 없다.
 */
object CafeteriaFixture {
    val today: LocalDate = LocalDate.of(2026, 11, 9)

    private const val NOON_50 = 12 * 60 + 50

    private fun menu(type: String, food: String, price: String) = CafeteriaMenuSource(type, food, price)

    private fun source(seq: Int, name: String, running: List<String?>, vararg menus: CafeteriaMenuSource) =
        CafeteriaSource(seq, name, 0.0, 0.0, running, menus.toList())

    /** 보드의 평일 시안 데이터(CafeteriaDebugFixture.standard). */
    val sources = listOf(
        source(
            11, "교직원식당", listOf(null, "11:30~13:30", null),
            menu("중식", "닭곰탕&소면사리, 언양식불고기, 도토리묵&양념장, 무생채, 배추김치, 잡곡밥, 그린샐러드", "6,500"),
            menu("중식", "만두카츠&소스, 쫄면야채무침, 우동국물, 단무지, 추가밥", "5,500"),
        ),
        source(
            12, "학생식당", listOf(null, "11:30~13:30", null),
            menu("중식", "우삼겹숙주덮밥, 알감자꼬치튀김, 단무지무침, 배추김치, 요구르트", "6,500"),
            menu("중식", "잔치국수, 김가루양념밥, 단무지무침, 배추김치", "4,500"),
            menu("조식", "[천원의 아침밥] 돼지고기고추장찌개, 쌀밥, 소고기잡채, 도시락김, 콩자반, 배추김치", "1,000"),
        ),
        source(
            13, "창의인재원식당", listOf("07:40~09:00", "11:30~13:20", "17:10~18:40"),
            menu("조식", "[천원의 아침밥] 소고기미역국, 쌀밥, 야채샐러드*드레싱, 깍두기, 시리얼*우유, 삶은계란*소금", "1,000"),
            menu("중식", "(뚝)불향숙주닭볶음탕, 쌀밥, 우동장국, 푸실리살사샐러드, 깍두기", "4,500"),
            menu("석식", "훈제오리감자볶음, 쌀밥, 유부장국, 부추양파무침, 쌈무", "4,500"),
            menu("중식", "돈카츠동, 쌀밥, 우동장국, 푸실리살사샐러드, 깍두기", "4,500"),
        ),
        source(
            15, "창업보육센터", listOf(null, "11:30~13:30", "17:00~18:30"),
            menu("석식", "겉절이비빔밥*달걀후라이, 치킨강정가라아게, 햄어묵볶음, 쌀밥, 땡초콩나물국, 배추김치, 양배추샐러드*드레싱", "6,500"),
            menu("중식", "정통고추장제육볶음, 삼색계란찜, 아삭콩나물무침, 시래기된장국, 잡곡밥, 배추김치, 양배추샐러드*드레싱", "6,500"),
        ),
    )

    private val withoutBreakfast = sources.map { it.copy(menus = it.menus.filter { menu -> menu.type != "조식" }) }

    /** 평일 12:50, 중식 (Cafeteria · CafeteriaDark · CafeteriaScrolled). */
    val default = CafeteriaUiState(today, today, MealPeriod.LUNCH, CafeteriaLoad.Ready(sources), NOON_50)

    /** 20시 이후: 내일 조식, 상태 배지 없음 (CafeteriaTomorrow). */
    val tomorrow = CafeteriaUiState(today.plusDays(1), today, MealPeriod.BREAKFAST, CafeteriaLoad.Ready(sources), 20 * 60 + 30)

    /** 제보 표본(iOS `reports`와 같다): 공개된 품절 3명 · 확인된 메뉴 변경 · 확인 대기 중인 내 품절 제보. */
    val reports = default.copy(
        reports = mapOf(
            target(0, 0) to CafeteriaMenuReportSnapshot(CafeteriaReportKindState(true, false, 3), CafeteriaReportKindState.None, emptySet()),
            target(0, 1) to CafeteriaMenuReportSnapshot(CafeteriaReportKindState.None, CafeteriaReportKindState(true, true, null), emptySet()),
            target(1, 0) to CafeteriaMenuReportSnapshot(CafeteriaReportKindState.None, CafeteriaReportKindState.None, setOf(CafeteriaReportKind.SoldOut)),
        ),
    )

    /** 사진 표본(iOS `photos`와 같다): 사진 있는 행 · 없는 행 · 받지 못하는 사진이 섞여 있다. */
    val photos: CafeteriaUiState = run {
        val portal = "https://life.hanyang.ac.kr/uploads/facilities/"
        val files = listOf("menu_1796608308_6b161134c4206.jpg", "menu_1796608314_6b16113a3e418.jpg", null, "missing.jpg")
        val withPhotos = sources.mapIndexed { offset, source ->
            source.copy(
                menus = source.menus.mapIndexed { index, menu ->
                    menu.copy(imageUrl = files[(offset * 2 + index) % files.size]?.let { portal + it })
                },
            )
        }
        default.copy(load = CafeteriaLoad.Ready(withPhotos))
    }

    private fun target(source: Int, menu: Int) = sources[source].let { CafeteriaMenuReportTarget(it.seq, it.menus[menu].type, it.menus[menu].food) }

    val loading = default.copy(load = CafeteriaLoad.Loading)

    val failed = default.copy(load = CafeteriaLoad.Failed)

    /** 08:30, 조식을 운영하는 식당 없음 (CafeteriaEmpty). */
    val emptyMeal = CafeteriaUiState(today, today, MealPeriod.BREAKFAST, CafeteriaLoad.Ready(withoutBreakfast), 8 * 60 + 30)

    /** 일요일: 어느 식사에도 메뉴 없음. */
    val emptyDay = default.copy(date = today.minusDays(1), load = CafeteriaLoad.Ready(emptyList()))

    /** 정보 시트(CafeteriaSheet)가 보여 주는 식당. 좌표 (0, 0)이라 위치 묶음은 숨는다. */
    const val SHEET_SEQ = 13

    /** 위치 묶음을 보려고 좌표를 넣은 표본. */
    val sheetWithLocation: List<CafeteriaSource> =
        sources.map { if (it.seq == SHEET_SEQ) it.copy(latitude = 37.2986, longitude = 126.8376) else it }

    fun byName(name: String): CafeteriaUiState? = when (name) {
        "default", "sheet", "sheetLocation" -> default
        "tomorrow" -> tomorrow
        "loading" -> loading
        "failed", "error" -> failed
        "emptyMeal" -> emptyMeal
        "emptyDay" -> emptyDay
        "reports", "reportSheet" -> reports
        "photos" -> photos
        else -> null
    }

    /** 이 상태에서 처음부터 열려 있어야 하는 정보 시트의 식당 seq. */
    fun sheetSeq(name: String): Int? = if (name == "sheet" || name == "sheetLocation") SHEET_SEQ else null

    /** 이 상태에서 처음부터 제보 시트를 열어 둔다. */
    fun opensReportSheet(name: String): Boolean = name == "reportSheet"

    fun sheetSources(name: String): List<CafeteriaSource> = if (name == "sheetLocation") sheetWithLocation else sources
}
