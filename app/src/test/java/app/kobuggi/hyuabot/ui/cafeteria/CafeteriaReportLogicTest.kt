package app.kobuggi.hyuabot.ui.cafeteria

import app.kobuggi.hyuabot.service.cafeteria.CafeteriaMenuReportSnapshot
import app.kobuggi.hyuabot.service.cafeteria.CafeteriaMenuReportTarget
import app.kobuggi.hyuabot.service.cafeteria.CafeteriaReportKind
import app.kobuggi.hyuabot.service.cafeteria.CafeteriaReportKindState
import app.kobuggi.hyuabot.service.time.MealPeriod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CafeteriaReportLogicTest {
    private val public = CafeteriaReportKindState(visible = true, confirmed = false, count = 3)
    private val confirmed = CafeteriaReportKindState(visible = true, confirmed = true, count = null)
    private val none = CafeteriaReportKindState.None

    private fun snapshot(soldOut: CafeteriaReportKindState = none, changed: CafeteriaReportKindState = none, mine: Set<CafeteriaReportKind> = emptySet()) =
        CafeteriaMenuReportSnapshot(soldOut, changed, mine)

    private val sources = listOf(
        CafeteriaSource(
            11, "교직원식당", 0.0, 0.0, listOf("07:30~09:00", "11:30~13:30", null),
            listOf(
                CafeteriaMenuSource("조식", "토스트, 우유", "3,000"),
                CafeteriaMenuSource("중식", "\"닭곰탕\" Chicken soup, 김치", "6,500"),
            ),
        ),
        CafeteriaSource(
            12, "학생식당", 0.0, 0.0, listOf(null, "11:30~14:00", "17:00~18:30"),
            listOf(CafeteriaMenuSource("중식/석식", "잔치국수, 단무지", "4,500")),
        ),
    )

    private val noon = 12 * 60

    @Test
    fun onlyPublicSoldOutReportsStrikeTheMenuThrough() {
        assertFalse(CafeteriaReportLogic.isSoldOut(null))
        assertFalse(CafeteriaReportLogic.isSoldOut(snapshot(mine = setOf(CafeteriaReportKind.SoldOut))))
        assertFalse(CafeteriaReportLogic.isSoldOut(snapshot(changed = public)))
        assertTrue(CafeteriaReportLogic.isSoldOut(snapshot(soldOut = public)))
        assertTrue(CafeteriaReportLogic.isSoldOut(snapshot(soldOut = confirmed)))
    }

    @Test
    fun badgesShowPublicAndConfirmedReportsAndOnlyMyPendingOnes() {
        assertEquals(emptyList<CafeteriaReportBadge>(), CafeteriaReportLogic.badges(null))
        assertEquals(emptyList<CafeteriaReportBadge>(), CafeteriaReportLogic.badges(snapshot()))
        assertEquals(
            listOf(
                CafeteriaReportBadge(CafeteriaReportKind.SoldOut, CafeteriaReportBadge.Style.Reported, 3),
                CafeteriaReportBadge(CafeteriaReportKind.Changed, CafeteriaReportBadge.Style.Confirmed, null),
            ),
            CafeteriaReportLogic.badges(snapshot(soldOut = public, changed = confirmed, mine = setOf(CafeteriaReportKind.SoldOut))),
        )
        assertEquals(
            listOf(CafeteriaReportBadge(CafeteriaReportKind.Changed, CafeteriaReportBadge.Style.Pending, null)),
            CafeteriaReportLogic.badges(snapshot(mine = setOf(CafeteriaReportKind.Changed))),
        )
    }

    @Test
    fun cardsKeyRowsByTheRawMenuAndOnlyOpenMealsTakeReports() {
        val target = CafeteriaMenuReportTarget(11, "중식", "\"닭곰탕\" Chicken soup, 김치")
        val reports = mapOf(target to snapshot(soldOut = public))
        val lunch = CafeteriaDisplayLogic.cards(sources, MealPeriod.LUNCH, showsStatus = true, nowMinutes = noon, korean = true, reports = reports, acceptsReports = true)
        val row = lunch.first().rows.single()
        assertEquals("닭곰탕", row.main)
        assertEquals(target, row.target)
        assertEquals(snapshot(soldOut = public), row.report)
        assertTrue(row.canReport)

        val breakfast = CafeteriaDisplayLogic.cards(sources, MealPeriod.BREAKFAST, showsStatus = true, nowMinutes = noon, korean = true, acceptsReports = true)
        assertFalse(breakfast.single().rows.single().canReport)

        val anotherDay = CafeteriaDisplayLogic.cards(sources, MealPeriod.LUNCH, showsStatus = false, nowMinutes = noon, korean = true)
        assertFalse(anotherDay.first().rows.single().canReport)
    }

    @Test
    fun groupsListEveryOpenMealOnceInMealThenCafeteriaOrder() {
        val groups = CafeteriaReportLogic.groups(sources, nowMinutes = noon, korean = true)
        assertEquals(listOf(11 to MealPeriod.LUNCH, 12 to MealPeriod.LUNCH), groups.map { it.cafeteriaId to it.meal })

        // 17:30: lunch is closed, and the row shared by lunch and dinner appears once, under dinner.
        val evening = CafeteriaReportLogic.groups(sources, nowMinutes = 17 * 60 + 30, korean = true)
        assertEquals(listOf(12 to MealPeriod.DINNER), evening.map { it.cafeteriaId to it.meal })
        assertEquals(1, evening.single().rows.size)
    }

    @Test
    fun availabilitySaysWhyNothingCanBeReported() {
        assertEquals(
            CafeteriaReportAvailability.NotToday,
            CafeteriaReportLogic.availability(sources, isToday = false, isLoaded = true, nowMinutes = noon, korean = true),
        )
        assertEquals(
            CafeteriaReportAvailability.NotLoaded,
            CafeteriaReportLogic.availability(emptyList(), isToday = true, isLoaded = false, nowMinutes = noon, korean = true),
        )
        assertEquals(
            CafeteriaReportAvailability.NoOpenMeal,
            CafeteriaReportLogic.availability(sources, isToday = true, isLoaded = true, nowMinutes = 15 * 60, korean = true),
        )
        val available = CafeteriaReportLogic.availability(sources, isToday = true, isLoaded = true, nowMinutes = noon, korean = true)
        assertTrue(available is CafeteriaReportAvailability.Available)
    }
}
