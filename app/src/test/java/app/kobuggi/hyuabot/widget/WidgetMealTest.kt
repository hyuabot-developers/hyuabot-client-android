package app.kobuggi.hyuabot.widget

import app.kobuggi.hyuabot.service.time.MealPeriod
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetMealTest {
    @Test
    fun currentReturnsBreakfastBeforeTen() {
        assertEquals(WidgetMeal.BREAKFAST, WidgetMeal.current(LocalTime.of(0, 0)))
        assertEquals(WidgetMeal.BREAKFAST, WidgetMeal.current(LocalTime.of(9, 59)))
    }

    @Test
    fun currentReturnsLunchFromTenToBeforeFifteen() {
        assertEquals(WidgetMeal.LUNCH, WidgetMeal.current(LocalTime.of(10, 0)))
        assertEquals(WidgetMeal.LUNCH, WidgetMeal.current(LocalTime.of(14, 59)))
    }

    @Test
    fun currentReturnsDinnerFromFifteenToBeforeTwenty() {
        assertEquals(WidgetMeal.DINNER, WidgetMeal.current(LocalTime.of(15, 0)))
        assertEquals(WidgetMeal.DINNER, WidgetMeal.current(LocalTime.of(19, 59)))
    }

    @Test
    fun currentReturnsClosedFromTwenty() {
        assertEquals(WidgetMeal.CLOSED, WidgetMeal.current(LocalTime.of(20, 0)))
        assertEquals(WidgetMeal.CLOSED, WidgetMeal.current(LocalTime.of(23, 59)))
    }
    @Test
    fun mealPeriodsMatchWidgetEntries() {
        assertEquals(MealPeriod.BREAKFAST, WidgetMeal.BREAKFAST.mealPeriod)
        assertEquals(MealPeriod.LUNCH, WidgetMeal.LUNCH.mealPeriod)
        assertEquals(MealPeriod.DINNER, WidgetMeal.DINNER.mealPeriod)
        assertEquals(MealPeriod.BREAKFAST, WidgetMeal.CLOSED.mealPeriod)
        WidgetMeal.values().forEach { meal ->
            assertEquals(meal.mealPeriod.typeString, meal.typeString)
        }
    }

    @Test
    fun selectionShowsTodaysMealBeforeTwenty() {
        val selection = WidgetMeal.selection(seoul(2026, 3, 3, 12, 30))
        assertEquals(WidgetMealSelection(WidgetMeal.LUNCH, LocalDate.of(2026, 3, 3)), selection)
        assertFalse(selection.isNextDay)
    }

    @Test
    fun selectionShowsNextDaysBreakfastFromTwenty() {
        val selection = WidgetMeal.selection(seoul(2026, 3, 3, 20, 0))
        assertEquals(WidgetMeal.CLOSED, selection.meal)
        assertEquals(MealPeriod.BREAKFAST, selection.meal.mealPeriod)
        assertEquals(LocalDate.of(2026, 3, 4), selection.date)
        assertTrue(selection.isNextDay)
    }

    @Test
    fun selectionUsesSeoulTimeWhateverTheDeviceZone() {
        // 2026-03-03 11:30 UTC is 20:30 in Seoul.
        val utc = ZonedDateTime.of(2026, 3, 3, 11, 30, 0, 0, ZoneId.of("UTC"))
        assertEquals(WidgetMealSelection(WidgetMeal.CLOSED, LocalDate.of(2026, 3, 4)), WidgetMeal.selection(utc))
    }

    @Test
    fun nextBoundaryIsTheNextMealChangeInSeoul() {
        assertEquals(seoul(2026, 3, 3, 10, 0), WidgetMeal.nextBoundary(seoul(2026, 3, 3, 0, 0)))
        assertEquals(seoul(2026, 3, 3, 10, 0), WidgetMeal.nextBoundary(seoul(2026, 3, 3, 9, 59)))
        assertEquals(seoul(2026, 3, 3, 15, 0), WidgetMeal.nextBoundary(seoul(2026, 3, 3, 10, 0)))
        assertEquals(seoul(2026, 3, 3, 20, 0), WidgetMeal.nextBoundary(seoul(2026, 3, 3, 15, 0)))
        assertEquals(seoul(2026, 3, 4, 0, 0), WidgetMeal.nextBoundary(seoul(2026, 3, 3, 20, 0)))
        assertEquals(seoul(2026, 3, 4, 0, 0), WidgetMeal.nextBoundary(seoul(2026, 3, 3, 23, 59)))
    }

    private fun seoul(year: Int, month: Int, day: Int, hour: Int, minute: Int): ZonedDateTime =
        ZonedDateTime.of(year, month, day, hour, minute, 0, 0, ZoneId.of("Asia/Seoul"))
}
