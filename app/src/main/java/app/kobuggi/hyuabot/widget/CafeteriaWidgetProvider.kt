package app.kobuggi.hyuabot.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import androidx.core.net.toUri
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.service.cafeteria.CafeteriaCatalog
import app.kobuggi.hyuabot.service.cafeteria.CafeteriaMenuSelector
import app.kobuggi.hyuabot.service.time.CampusTime
import app.kobuggi.hyuabot.service.translation.DynamicTextTranslator
import app.kobuggi.hyuabot.ui.MainActivity
import app.kobuggi.hyuabot.util.localizedContext
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val ACTION_REFRESH_CAFETERIA = "app.kobuggi.hyuabot.widget.ACTION_REFRESH_CAFETERIA"
private const val CAFETERIA_WIDGET_TIMEOUT_MS = 8_000L
private const val MAX_CAFETERIA_ITEMS = 2
private const val MAX_MENU_ROWS = 2

class CafeteriaWidgetProvider : AppWidgetProvider() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        updateWidgets(context, appWidgetManager, appWidgetIds)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH_CAFETERIA) {
            val appWidgetManager = AppWidgetManager.getInstance(context)
            val ids = appWidgetManager.getAppWidgetIds(
                ComponentName(context, CafeteriaWidgetProvider::class.java)
            )
            updateWidgets(context, appWidgetManager, ids)
        }
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        WidgetRefreshAlarm.cancel(context, CafeteriaWidgetProvider::class.java, ACTION_REFRESH_CAFETERIA)
    }

    private fun updateWidgets(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val pendingResult = goAsync()
        scope.launch {
            try {
                withTimeout(CAFETERIA_WIDGET_TIMEOUT_MS) {
                    val appContext = context.applicationContext
                    val textContext = localizedContext(appContext)
                    val now = CampusTime.now()
                    val selection = WidgetMeal.selection(now)
                    // Redraw when the shown meal changes (10:00, 15:00, 20:00, 00:00) instead of up to 30 minutes later.
                    WidgetRefreshAlarm.schedule(
                        appContext,
                        CafeteriaWidgetProvider::class.java,
                        ACTION_REFRESH_CAFETERIA,
                        WidgetMeal.nextBoundary(now).toInstant().toEpochMilli(),
                    )
                    val items = loadItems(appContext, textContext, selection.meal, selection.date)
                    appWidgetIds.forEach {
                        appWidgetManager.updateAppWidget(it, buildWidget(appContext, selection, now, items))
                    }
                }
            } catch (_: TimeoutCancellationException) {
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun buildWidget(
        context: Context,
        selection: WidgetMealSelection,
        now: ZonedDateTime,
        items: List<CafeteriaWidgetItem>,
    ): RemoteViews {
        val meal = selection.meal
        val textContext = localizedContext(context)
        val views = RemoteViews(context.packageName, R.layout.widget_cafeteria)
        views.setImageViewResource(R.id.widget_meal_icon, meal.iconRes)
        val title = if (selection.isNextDay) {
            textContext.getString(R.string.home_meal_tomorrow_format, textContext.getString(R.string.cafeteria_tab_breakfast))
        } else {
            textContext.getString(meal.titleRes)
        }
        views.setTextViewText(R.id.widget_meal_title, title)
        views.setTextViewText(
            R.id.widget_date,
            now.format(DateTimeFormatter.ofPattern("M/d HH:mm"))
        )

        if (items.isEmpty()) {
            views.setViewVisibility(R.id.widget_cafeteria_list, View.GONE)
            views.setViewVisibility(R.id.widget_empty, View.VISIBLE)
        } else {
            views.setViewVisibility(R.id.widget_empty, View.GONE)
            views.setViewVisibility(R.id.widget_cafeteria_list, View.VISIBLE)
            views.removeAllViews(R.id.widget_cafeteria_list)
            items.take(MAX_CAFETERIA_ITEMS).forEach { item ->
                views.addView(
                    R.id.widget_cafeteria_list,
                    buildItemView(context, textContext, item)
                )
            }
        }

        val launchIntent = Intent(
            Intent.ACTION_VIEW,
            "hyuabot://cafeteria?tab=${meal.tab}".toUri(),
            context,
            MainActivity::class.java
        ).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openAppIntent = PendingIntent.getActivity(
            context,
            0,
            launchIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        views.setOnClickPendingIntent(R.id.widget_root, openAppIntent)
        views.setOnClickPendingIntent(
            R.id.widget_meal_title,
            openAppIntent
        )

        views.setOnClickPendingIntent(
            R.id.widget_refresh,
            WidgetRefreshAlarm.pendingIntent(context, CafeteriaWidgetProvider::class.java, ACTION_REFRESH_CAFETERIA),
        )
        return views
    }

    private fun buildItemView(context: Context, textContext: Context, item: CafeteriaWidgetItem): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_cafeteria_item)
        views.setTextViewText(R.id.widget_item_name, item.name)
        if (item.runningTime.isNullOrBlank()) {
            views.setViewVisibility(R.id.widget_item_running_time, View.GONE)
        } else {
            views.setViewVisibility(R.id.widget_item_running_time, View.VISIBLE)
            views.setTextViewText(
                R.id.widget_item_running_time,
                textContext.getString(R.string.cafeteria_running_time_format, item.runningTime)
            )
        }

        views.removeAllViews(R.id.widget_menu_container)
        item.menus.take(MAX_MENU_ROWS).forEach { menu ->
            val row = RemoteViews(context.packageName, R.layout.widget_cafeteria_menu_row)
            row.setTextViewText(R.id.widget_menu_food, menu.food)
            if (menu.price.isBlank()) {
                row.setViewVisibility(R.id.widget_menu_price, View.GONE)
            } else {
                row.setViewVisibility(R.id.widget_menu_price, View.VISIBLE)
                row.setTextViewText(
                    R.id.widget_menu_price,
                    textContext.getString(R.string.cafeteria_price_format, menu.price)
                )
            }
            views.addView(R.id.widget_menu_container, row)
        }
        return views
    }

    private suspend fun loadItems(
        context: Context,
        textContext: Context,
        meal: WidgetMeal,
        date: java.time.LocalDate,
    ): List<CafeteriaWidgetItem> {
        val entryPoint = EntryPointAccessors.fromApplication(
            context,
            CafeteriaWidgetEntryPoint::class.java
        )
        val campusID = entryPoint.userPreferencesRepository().campusID.first()
        return try {
            val cafeteria = entryPoint.cafeteriaRepository().fetchCafeterias(date, campusID).getOrNull()
                ?: return emptyList()
            CafeteriaMenuSelector.servingCafeterias(cafeteria, meal.mealPeriod)
                .sortedBy { it.seq }
                .mapNotNull { c ->
                    val menus = CafeteriaMenuSelector.menusFor(c, meal.mealPeriod)
                    if (menus.isEmpty()) return@mapNotNull null
                    val runningTime = CafeteriaMenuSelector.runningTimeFor(c, meal.mealPeriod)
                    CafeteriaWidgetItem(
                        name = cafeteriaName(textContext, c.seq),
                        runningTime = runningTime,
                        menus = menus.map { CafeteriaWidgetMenu(localizedFood(textContext, it.food), formatPrice(it.price)) },
                    )
                }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun formatPrice(price: String): String = price.removeSuffix("원").trim()

    private suspend fun localizedFood(context: Context, food: String): String {
        val cleaned = food.replace("\"", "").trim()
        val appLanguage = context.resources.configuration.locales[0]?.language ?: Locale.KOREAN.language
        if (!appLanguage.startsWith(Locale.KOREAN.language)) {
            return DynamicTextTranslator.translateForResources(context.resources, cleaned)
        }

        val koreanTokens = cleaned
            .split(Regex("\\s+"))
            .filter { token -> token.any(::isHangul) }
            .joinToString(" ")

        return koreanTokens.ifBlank { cleaned }
    }

    private fun isHangul(char: Char): Boolean {
        return char in '\u1100'..'\u11FF' ||
            char in '\u3130'..'\u318F' ||
            char in '\uAC00'..'\uD7A3'
    }

    private fun cafeteriaName(context: Context, seq: Int): String = context.getString(CafeteriaCatalog.nameRes(seq))
}

data class CafeteriaWidgetMenu(val food: String, val price: String)

data class CafeteriaWidgetItem(
    val name: String,
    val runningTime: String?,
    val menus: List<CafeteriaWidgetMenu>,
)
