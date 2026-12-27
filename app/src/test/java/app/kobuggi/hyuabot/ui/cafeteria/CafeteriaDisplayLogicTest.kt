package app.kobuggi.hyuabot.ui.cafeteria

import app.kobuggi.hyuabot.service.time.MealPeriod
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CafeteriaDisplayLogicTest {
    private fun menu(type: String, food: String, price: String = "") = CafeteriaMenuSource(type, food, price)

    private fun source(seq: Int, vararg menus: CafeteriaMenuSource, running: List<String?> = listOf(null, "11:30~13:30", null)) =
        CafeteriaSource(seq, "식당 $seq", 0.0, 0.0, running, menus.toList())

    @Test
    fun menuRowParsesTagMainSidesAndKoreanFood() {
        val row = CafeteriaDisplayLogic.menuRow("[천원의 아침밥] 고추참치김밥/과채데이, 쌀밥, 야채샐러드*드레싱", "", korean = true)
        assertEquals("천원의 아침밥", row.tag)
        assertEquals("고추참치김밥/과채데이", row.main)
        assertEquals("쌀밥${SIDE_SEPARATOR}야채샐러드*드레싱", row.sides)

        val otherTag = CafeteriaDisplayLogic.menuRow("[특식] 돈까스, 쌀밥", "", korean = true)
        assertNull(otherTag.tag)
        assertEquals("돈까스", otherTag.main)

        val food = "닭곰탕&소면사리 Chicken Gomtang & Thin Noodles, 언양식불고기"
        val korean = CafeteriaDisplayLogic.menuRow(food, "", korean = true)
        assertEquals("닭곰탕&소면사리", korean.main)
        assertEquals("언양식불고기", korean.sides)
        assertNull(korean.tag)

        val english = CafeteriaDisplayLogic.menuRow(food, "", korean = false)
        assertEquals("닭곰탕&소면사리 Chicken Gomtang & Thin Noodles", english.main)
        assertEquals("언양식불고기", english.sides)
    }

    @Test
    fun menuRowStripsAngleAndParenthesisPrefixesWithoutTagging() {
        assertEquals("불고기", CafeteriaDisplayLogic.menuRow("<특식> 불고기, 쌀밥", "", true).main)
        assertNull(CafeteriaDisplayLogic.menuRow("<특식> 불고기, 쌀밥", "", true).tag)
        assertEquals("불고기", CafeteriaDisplayLogic.menuRow("A) 불고기", "", true).main)
        assertNull(CafeteriaDisplayLogic.menuRow("불고기", "", true).sides)
    }

    @Test
    fun menuRowSpokenJoinsTagMainSidesAndPrice() {
        val row = CafeteriaDisplayLogic.menuRow("[천원의 아침밥] 소고기미역국, 쌀밥, 깍두기", "1,000", true)
        assertEquals("천원의 아침밥, 소고기미역국, 쌀밥, 깍두기, 1,000원", row.spoken())
    }

    @Test
    fun priceTextTrimsAndFormatsPrice() {
        assertEquals("6,500원", CafeteriaDisplayLogic.priceText("6,500"))
        assertEquals("6,500원", CafeteriaDisplayLogic.priceText(" 6,500원 "))
        assertEquals("6,500원", CafeteriaDisplayLogic.priceText("\"6,500\""))
        assertNull(CafeteriaDisplayLogic.priceText(""))
    }

    @Test
    fun timeRangeTextFormatsRangeAndRejectsUnknownTimes() {
        assertEquals("07:40–09:00", CafeteriaDisplayLogic.timeRangeText("07:40~09:00"))
        assertEquals("07:40–09:00", CafeteriaDisplayLogic.timeRangeText("07:40 ~ 09:00"))
        assertNull(CafeteriaDisplayLogic.timeRangeText(null))
        assertNull(CafeteriaDisplayLogic.timeRangeText("운영시간 미정"))
        assertNull(CafeteriaDisplayLogic.timeRangeText("13:00~11:00"))
    }

    @Test
    fun cardStatusThresholds() {
        val cases = listOf(
            (11 * 60 + 29) to CafeteriaCardStatus.BeforeOpen,
            (11 * 60 + 30) to CafeteriaCardStatus.Open,
            (12 * 60 + 59) to CafeteriaCardStatus.Open,
            (13 * 60) to CafeteriaCardStatus.ClosingSoon,
            (13 * 60 + 30) to CafeteriaCardStatus.ClosingSoon,
            (13 * 60 + 31) to CafeteriaCardStatus.Closed,
        )
        cases.forEach { (minutes, expected) -> assertEquals(expected, CafeteriaDisplayLogic.cardStatus("11:30~13:30", minutes)) }
        assertNull(CafeteriaDisplayLogic.cardStatus(null, 12 * 60))
    }

    @Test
    fun sourcesCountsAndCardsAreMealSpecificAndSorted() {
        val sources = listOf(
            source(13, menu("조식", "아침"), menu("중식", "점심 13"), menu("석식", "저녁")),
            source(11, menu("중식", "점심 11"), menu("조식", "아침 11")),
            source(12, menu("중식", "점심 12"), menu("조식", "아침 12")),
        )
        assertEquals(listOf(11, 12, 13), CafeteriaDisplayLogic.sources(sources, MealPeriod.LUNCH).map { it.seq })
        assertEquals(
            mapOf(MealPeriod.BREAKFAST to 3, MealPeriod.LUNCH to 3, MealPeriod.DINNER to 1),
            CafeteriaDisplayLogic.counts(sources),
        )
        val cards = CafeteriaDisplayLogic.cards(sources, MealPeriod.LUNCH, showsStatus = false, nowMinutes = 12 * 60, korean = true)
        assertTrue(cards.all { it.status == null })
        assertTrue(cards.all { it.rows.size == 1 && it.rows[0].main.startsWith("점심") })
    }

    @Test
    fun cardsShowStatusOnlyWhenAsked() {
        val sources = listOf(source(11, menu("중식", "점심")))
        val shown = CafeteriaDisplayLogic.cards(sources, MealPeriod.LUNCH, showsStatus = true, nowMinutes = 12 * 60, korean = true)
        assertEquals(CafeteriaCardStatus.Open, shown.single().status)
        assertEquals("11:30–13:30", shown.single().timeText)
    }

    @Test
    fun emptyStateUsesNearestAvailableMealAsAlternative() {
        assertEquals(
            CafeteriaEmptyState.NoMenusForMeal(MealPeriod.BREAKFAST),
            CafeteriaDisplayLogic.emptyState(MealPeriod.LUNCH, mapOf(MealPeriod.LUNCH to 0, MealPeriod.BREAKFAST to 2)),
        )
        assertEquals(CafeteriaEmptyState.NoMenusForDay, CafeteriaDisplayLogic.emptyState(MealPeriod.LUNCH, emptyMap()))
        assertNull(CafeteriaDisplayLogic.emptyState(MealPeriod.LUNCH, mapOf(MealPeriod.LUNCH to 1)))
        assertEquals(
            CafeteriaEmptyState.NoMenusForMeal(MealPeriod.LUNCH),
            CafeteriaDisplayLogic.emptyState(
                MealPeriod.DINNER,
                mapOf(MealPeriod.LUNCH to 1, MealPeriod.BREAKFAST to 1, MealPeriod.DINNER to 0),
            ),
        )
    }

    @Test
    fun weekDaysStartMondayAndMarkTodayAndSelection() {
        val days = CafeteriaDisplayLogic.weekDays(LocalDate.of(2026, 11, 11), LocalDate.of(2026, 11, 9))
        assertEquals((9..15).toList(), days.map { it.date.dayOfMonth })
        assertEquals(listOf(9), days.filter { it.isToday }.map { it.date.dayOfMonth })
        assertEquals(listOf(11), days.filter { it.isSelected }.map { it.date.dayOfMonth })

        val sunday = CafeteriaDisplayLogic.weekDays(LocalDate.of(2026, 11, 15), LocalDate.of(2026, 11, 9))
        assertEquals((9..15).toList(), sunday.map { it.date.dayOfMonth })
    }

    @Test
    fun shareTextIncludesCafeteriaNameFirstWordAndPrice() {
        val date = LocalDate.of(2026, 11, 11)
        assertNull(CafeteriaDisplayLogic.shareText(emptyList(), MealPeriod.LUNCH, date, "중식") { "식당 $it" })
        val sources = listOf(
            source(13, menu("중식", "김치찌개 쌀밥, 깍두기", "6,500"), menu("중식", "김치찌개 다른 반찬", "5,500"), menu("조식", "아침")),
        )
        val text = CafeteriaDisplayLogic.shareText(sources, MealPeriod.LUNCH, date, "중식") { "식당 $it" }
        assertEquals("2026.11.11 중식\n\n식당 13\n김치찌개 (6,500원)", text)
    }

    @Test
    fun hasLocationIsFalseOnlyAtOrigin() {
        assertFalse(CafeteriaSource(1, "a", 0.0, 0.0, emptyList(), emptyList()).hasLocation)
        assertTrue(CafeteriaSource(1, "a", 37.3, 126.8, emptyList(), emptyList()).hasLocation)
    }

    @Test
    fun priceUsesInjectedFormat() {
        assertEquals("₩ 5,000", CafeteriaDisplayLogic.priceText("5,000원") { "₩ $it" })
        assertEquals(null, CafeteriaDisplayLogic.priceText("") { "₩ $it" })
    }

    @Test
    fun defaultMealSkipsMealsWithoutMenus() {
        val b = MealPeriod.BREAKFAST
        val l = MealPeriod.LUNCH
        val d = MealPeriod.DINNER
        assertEquals(b, CafeteriaDisplayLogic.defaultMeal(b, mapOf(b to 1, l to 2, d to 0)))
        // 조식이 없으면 다음 식사 중 메뉴가 있는 첫 식사.
        assertEquals(l, CafeteriaDisplayLogic.defaultMeal(b, mapOf(b to 0, l to 2, d to 1)))
        assertEquals(d, CafeteriaDisplayLogic.defaultMeal(b, mapOf(b to 0, l to 0, d to 1)))
        // 뒤에 없으면 앞 식사 중 가장 가까운 것.
        assertEquals(l, CafeteriaDisplayLogic.defaultMeal(d, mapOf(b to 1, l to 2, d to 0)))
        // 하루 종일 없으면 그대로(빈 상태가 다른 날을 안내한다).
        assertEquals(b, CafeteriaDisplayLogic.defaultMeal(b, emptyMap()))
    }

    @Test
    fun rowsCarryTheirOwnSecurePhoto() {
        val photo = "https://life.hanyang.ac.kr/uploads/facilities/menu_1.jpg"
        val menus = listOf(photo, null, "", "http://life.hanyang.ac.kr/a.jpg", "/uploads/a.jpg", "https://")
            .mapIndexed { index, url -> CafeteriaMenuSource("중식", "메뉴$index", "4,500", url) }
        val source = CafeteriaSource(15, "", 0.0, 0.0, listOf(null, null, null), menus)
        val rows = CafeteriaDisplayLogic.cards(listOf(source), MealPeriod.LUNCH, showsStatus = false, nowMinutes = 0, korean = true).single().rows
        assertEquals(listOf(photo, null, null, null, null, null), rows.map { it.photoUrl })
    }
}
