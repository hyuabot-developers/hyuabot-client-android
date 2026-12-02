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
import app.kobuggi.hyuabot.service.time.CampusTime
import app.kobuggi.hyuabot.ui.MainActivity
import app.kobuggi.hyuabot.util.localizedContext
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import java.time.ZoneId
import java.time.ZonedDateTime

abstract class ShuttleWidgetProvider : AppWidgetProvider() {
    protected abstract val size: ShuttleWidgetSize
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
        if (intent.action == ACTION_REFRESH) {
            val appWidgetManager = AppWidgetManager.getInstance(context)
            val ids = appWidgetManager.getAppWidgetIds(ComponentName(context, javaClass))
            updateWidgets(context, appWidgetManager, ids)
        }
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        WidgetRefreshAlarm.cancel(context, javaClass, ACTION_REFRESH)
    }

    private fun updateWidgets(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val pendingResult = goAsync()
        scope.launch {
            try {
                withTimeout(WIDGET_TIMEOUT_MS) {
                    val appContext = context.applicationContext
                    val localizedAppContext = localizedContext(appContext)
                    val data = loadData(appContext, localizedAppContext)
                    val now = ZonedDateTime.now(ZoneId.of("Asia/Seoul"))
                    appWidgetIds.forEach {
                        appWidgetManager.updateAppWidget(it, buildWidget(appContext, now, data))
                    }
                    // updatePeriodMillis cannot go below 30 minutes: redraw right after the next shown departure.
                    ShuttleWidgetSupport.nextRefreshAt(data.groups, now.toLocalDateTime())?.let { next ->
                        WidgetRefreshAlarm.schedule(appContext, this@ShuttleWidgetProvider.javaClass, ACTION_REFRESH, next.atZone(now.zone).toInstant().toEpochMilli())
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
        now: ZonedDateTime,
        data: ShuttleWidgetData,
    ): RemoteViews = when (size) {
        ShuttleWidgetSize.SMALL -> buildCompactWidget(context, data)
        ShuttleWidgetSize.MEDIUM, ShuttleWidgetSize.LARGE -> buildListWidget(context, now, data)
    }

    private fun buildListWidget(
        context: Context,
        now: ZonedDateTime,
        data: ShuttleWidgetData,
    ): RemoteViews {
        val textContext = localizedContext(context)
        val views = RemoteViews(context.packageName, R.layout.widget_shuttle)
        views.setTextViewText(R.id.widget_shuttle_date, now.format(ShuttleWidgetSupport.UPDATED_AT_FORMAT))
        applyHeader(textContext, views, data)

        if (data.groups.isEmpty()) {
            views.setViewVisibility(R.id.widget_shuttle_list, View.GONE)
            views.setViewVisibility(R.id.widget_shuttle_empty, View.VISIBLE)
        } else {
            views.setViewVisibility(R.id.widget_shuttle_empty, View.GONE)
            views.setViewVisibility(R.id.widget_shuttle_list, View.VISIBLE)
            views.removeAllViews(R.id.widget_shuttle_list)
            data.groups.forEach { group ->
                views.addView(
                    R.id.widget_shuttle_list,
                    buildItemView(context, group, maxTimes = maxListTimes())
                )
            }
        }

        val launchIntent = launchIntent(context, data.stopCode)
        views.setOnClickPendingIntent(R.id.widget_shuttle_root, openAppIntent(context, launchIntent))
        views.setOnClickPendingIntent(R.id.widget_shuttle_title, openAppIntent(context, launchIntent))
        views.setOnClickPendingIntent(R.id.widget_shuttle_list, openAppIntent(context, launchIntent))
        views.setOnClickPendingIntent(R.id.widget_shuttle_refresh, refreshIntent(context))
        return views
    }

    private fun buildCompactWidget(
        context: Context,
        data: ShuttleWidgetData,
    ): RemoteViews {
        val textContext = localizedContext(context)
        val views = RemoteViews(context.packageName, R.layout.widget_shuttle_small)
        applyHeader(textContext, views, data)

        views.removeAllViews(R.id.widget_shuttle_small_container)
        val compact = data.groups.take(MAX_COMPACT_GROUPS)
        if (compact.isEmpty()) {
            views.setViewVisibility(R.id.widget_shuttle_empty, View.VISIBLE)
            views.setViewVisibility(R.id.widget_shuttle_small_container, View.GONE)
        } else {
            views.setViewVisibility(R.id.widget_shuttle_empty, View.GONE)
            views.setViewVisibility(R.id.widget_shuttle_small_container, View.VISIBLE)
            compact.forEach { group ->
                views.addView(
                    R.id.widget_shuttle_small_container,
                    buildItemView(context, group, maxTimes = MAX_COMPACT_TIMES)
                )
            }
        }

        val launchIntent = launchIntent(context, data.stopCode)
        views.setOnClickPendingIntent(R.id.widget_shuttle_root, openAppIntent(context, launchIntent))
        views.setOnClickPendingIntent(R.id.widget_shuttle_refresh, refreshIntent(context))
        return views
    }

    private fun applyHeader(context: Context, views: RemoteViews, data: ShuttleWidgetData) {
        views.setTextViewText(R.id.widget_shuttle_title, context.getString(R.string.shuttle_bus))
        views.setTextViewText(
            R.id.widget_shuttle_stop,
            data.stopName?.let { "· $it" } ?: ""
        )
        views.setTextViewText(
            R.id.widget_shuttle_empty,
            context.getString(
                when (data.error) {
                    ShuttleError.NO_PERMISSION -> R.string.widget_shuttle_permission_required
                    ShuttleError.NO_LOCATION -> R.string.widget_shuttle_no_location
                    else -> R.string.widget_shuttle_no_data
                }
            )
        )
    }

    private fun buildItemView(
        context: Context,
        group: ShuttleGroup,
        maxTimes: Int = Int.MAX_VALUE,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_shuttle_item)
        views.setTextViewText(R.id.widget_shuttle_destination, group.destination)
        views.setTextViewText(R.id.widget_shuttle_times, group.times.take(maxTimes).joinToString("  "))
        return views
    }

    private fun maxListTimes(): Int = when (size) {
        ShuttleWidgetSize.SMALL -> MAX_COMPACT_TIMES
        ShuttleWidgetSize.MEDIUM -> MAX_MEDIUM_TIMES
        ShuttleWidgetSize.LARGE -> MAX_LARGE_TIMES
    }

    private fun launchIntent(context: Context, stopCode: String?): Intent {
        val uri = if (stopCode != null) "hyuabot://shuttle?stop=$stopCode" else "hyuabot://shuttle"
        return Intent(
            Intent.ACTION_VIEW,
            uri.toUri(),
            context,
            MainActivity::class.java
        ).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_REQUEST_BACKGROUND_LOCATION, true)
        }
    }

    private fun openAppIntent(context: Context, launchIntent: Intent): PendingIntent =
        PendingIntent.getActivity(
            context,
            0,
            launchIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    private fun refreshIntent(context: Context): PendingIntent = WidgetRefreshAlarm.pendingIntent(context, javaClass, ACTION_REFRESH)

    private suspend fun loadData(context: Context, textContext: Context): ShuttleWidgetData {
        if (!ShuttleWidgetSupport.hasLocationPermission(context)) {
            return ShuttleWidgetData(ShuttleError.NO_PERMISSION, null, null, emptyList())
        }
        val location = ShuttleWidgetSupport.getLocation(context)
            ?: return ShuttleWidgetData(ShuttleError.NO_LOCATION, null, null, emptyList())

        val entryPoint = EntryPointAccessors.fromApplication(
            context,
            ShuttleWidgetEntryPoint::class.java
        )
        return try {
            val now = CampusTime.now().toLocalTime()
            val stops = entryPoint.shuttleRepository().fetchDepartures(now).getOrNull()
            if (stops.isNullOrEmpty()) {
                return ShuttleWidgetData(ShuttleError.NO_DATA, null, null, emptyList())
            }
            val nearest = stops.minByOrNull { ShuttleWidgetSupport.distanceTo(it, location) }
                ?: return ShuttleWidgetData(ShuttleError.NO_DATA, null, null, emptyList())

            var groups = ShuttleWidgetSupport.makeGroups(textContext, nearest.name, nearest.timetable, now)
            var stopName = ShuttleWidgetSupport.stopDisplayName(textContext, nearest.name)
            if (nearest.name == "shuttlecock_o" || nearest.name == "shuttlecock_i") {
                val companion = if (nearest.name == "shuttlecock_o") "shuttlecock_i" else "shuttlecock_o"
                stops.firstOrNull { it.name == companion }?.let {
                    groups = groups + ShuttleWidgetSupport.makeGroups(textContext, it.name, it.timetable, now)
                }
                stopName = textContext.getString(R.string.shuttle_tab_shuttlecock_out)
            }

            if (groups.isEmpty()) {
                ShuttleWidgetData(ShuttleError.NO_DATA, stopName, nearest.name, emptyList())
            } else {
                ShuttleWidgetData(ShuttleError.NONE, stopName, nearest.name, groups)
            }
        } catch (_: Exception) {
            ShuttleWidgetData(ShuttleError.NO_DATA, null, null, emptyList())
        }
    }

    companion object {
        const val ACTION_REFRESH = "app.kobuggi.hyuabot.widget.ACTION_REFRESH_SHUTTLE"
        private const val WIDGET_TIMEOUT_MS = 8_000L
        private const val MAX_COMPACT_GROUPS = 2
        private const val MAX_COMPACT_TIMES = 2
        private const val MAX_MEDIUM_TIMES = 3
        private const val MAX_LARGE_TIMES = 4

        val providerClasses: List<Class<out AppWidgetProvider>> = listOf(
            ShuttleWidgetSmallProvider::class.java,
            ShuttleWidgetMediumProvider::class.java,
            ShuttleWidgetLargeProvider::class.java,
            ShuttleTransferWidgetProvider::class.java,
        )
    }
}

enum class ShuttleWidgetSize { SMALL, MEDIUM, LARGE }

class ShuttleWidgetSmallProvider : ShuttleWidgetProvider() {
    override val size = ShuttleWidgetSize.SMALL
}

class ShuttleWidgetMediumProvider : ShuttleWidgetProvider() {
    override val size = ShuttleWidgetSize.MEDIUM
}

class ShuttleWidgetLargeProvider : ShuttleWidgetProvider() {
    override val size = ShuttleWidgetSize.LARGE
}

internal data class ShuttleWidgetData(
    val error: ShuttleError,
    val stopName: String?,
    val stopCode: String?,
    val groups: List<ShuttleGroup>,
)
