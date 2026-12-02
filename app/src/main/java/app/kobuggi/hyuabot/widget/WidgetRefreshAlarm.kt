package app.kobuggi.hyuabot.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent

/**
 * One pending refresh per widget provider, for content that goes stale sooner than `updatePeriodMillis`
 * (which cannot go below 30 minutes). The alarm is inexact and non-wakeup: it fires when the device is next awake,
 * which is when the home screen can be seen, so it does not wake the device just to redraw a widget.
 */
internal object WidgetRefreshAlarm {
    fun schedule(context: Context, provider: Class<out AppWidgetProvider>, action: String, triggerAtMillis: Long) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        // Re-setting the same PendingIntent replaces the previous alarm, so refreshes never stack up.
        alarmManager.set(AlarmManager.RTC, triggerAtMillis, pendingIntent(context, provider, action))
    }

    fun cancel(context: Context, provider: Class<out AppWidgetProvider>, action: String) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        alarmManager.cancel(pendingIntent(context, provider, action))
    }

    /** The same broadcast the widget's refresh button sends. */
    fun pendingIntent(context: Context, provider: Class<out AppWidgetProvider>, action: String): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, provider).apply { this.action = action },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
}
