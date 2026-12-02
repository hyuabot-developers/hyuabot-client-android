package app.kobuggi.hyuabot.widget

import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.service.time.CampusTime
import app.kobuggi.hyuabot.service.time.MealPeriod
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

enum class WidgetMeal(
    val typeString: String,
    val titleRes: Int,
    val iconRes: Int,
    val tab: String,
    val mealPeriod: MealPeriod,
) {
    BREAKFAST("조식", R.string.cafeteria_tab_breakfast, R.drawable.ic_meal_breakfast, "breakfast", MealPeriod.BREAKFAST),
    LUNCH("중식", R.string.cafeteria_tab_lunch, R.drawable.ic_meal_lunch, "lunch", MealPeriod.LUNCH),
    DINNER("석식", R.string.cafeteria_tab_dinner, R.drawable.ic_meal_dinner, "dinner", MealPeriod.DINNER),
    CLOSED("조식", R.string.widget_meal_closed, R.drawable.ic_meal_closed, "breakfast", MealPeriod.BREAKFAST);

    companion object {
        /** Hours (Asia/Seoul) at which the shown meal changes: breakfast, lunch, dinner, next-day breakfast. */
        private val BOUNDARY_HOURS = listOf(0, 10, 15, MealPeriod.NEXT_DAY_FROM_HOUR)

        fun current(time: LocalTime): WidgetMeal =
            if (time.hour >= MealPeriod.NEXT_DAY_FROM_HOUR) CLOSED else when (MealPeriod.current(time)) {
                MealPeriod.BREAKFAST -> BREAKFAST
                MealPeriod.LUNCH -> LUNCH
                MealPeriod.DINNER -> DINNER
            }

        /**
         * The meal and menu date the widget shows. From 20:00 (Seoul) today's meals are over, so it shows the next
         * day's breakfast, the same rule as the cafeteria screen ([MealPeriod.screenDefault]).
         */
        fun selection(now: ZonedDateTime): WidgetMealSelection {
            val seoul = now.withZoneSameInstant(CampusTime.ZONE)
            return WidgetMealSelection(current(seoul.toLocalTime()), MealPeriod.screenDefault(seoul).date)
        }

        /** The next meal boundary (00:00, 10:00, 15:00 or 20:00 Seoul) strictly after [now]. */
        fun nextBoundary(now: ZonedDateTime): ZonedDateTime {
            val seoul = now.withZoneSameInstant(CampusTime.ZONE)
            val today = seoul.toLocalDate()
            return (BOUNDARY_HOURS.map { today.atTime(it, 0) } + today.plusDays(1).atStartOfDay())
                .map { it.atZone(CampusTime.ZONE) }
                .first { it.isAfter(seoul) }
        }
    }
}

data class WidgetMealSelection(val meal: WidgetMeal, val date: LocalDate) {
    /** After 20:00 the widget shows tomorrow's breakfast. */
    val isNextDay: Boolean get() = meal == WidgetMeal.CLOSED
}
