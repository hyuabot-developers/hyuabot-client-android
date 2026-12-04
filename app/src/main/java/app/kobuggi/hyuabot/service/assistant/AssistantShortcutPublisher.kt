package app.kobuggi.hyuabot.service.assistant

import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.core.net.toUri
import app.kobuggi.hyuabot.R

object AssistantShortcutPublisher {
    const val SHORTCUT_SHUTTLE_DORMITORY = "assistant_shuttle_dormitory"
    const val SHORTCUT_SHUTTLE_STATION = "assistant_shuttle_station"
    const val SHORTCUT_CAFETERIA_NOW = "assistant_cafeteria_now"
    const val STATIC_SHORTCUT_COUNT = 4
    private const val EXTRA_SHORTCUT_ID = "app.kobuggi.hyuabot.extra.SHORTCUT_ID"

    fun buildShortcuts(context: Context): List<ShortcutInfoCompat> = listOf(
        buildShortcut(
            context = context,
            id = SHORTCUT_SHUTTLE_DORMITORY,
            shortLabel = R.string.assistant_shortcut_shuttle_dormitory_short,
            longLabel = R.string.assistant_shortcut_shuttle_dormitory_long,
            icon = R.drawable.ic_widget_shuttle,
            uri = "hyuabot://shuttle?stop=dormitory_o",
        ),
        buildShortcut(
            context = context,
            id = SHORTCUT_SHUTTLE_STATION,
            shortLabel = R.string.assistant_shortcut_shuttle_station_short,
            longLabel = R.string.assistant_shortcut_shuttle_station_long,
            icon = R.drawable.ic_widget_shuttle,
            uri = "hyuabot://shuttle?stop=station",
        ),
        buildShortcut(
            context = context,
            id = SHORTCUT_CAFETERIA_NOW,
            shortLabel = R.string.assistant_shortcut_cafeteria_short,
            longLabel = R.string.assistant_shortcut_cafeteria_long,
            icon = R.drawable.ic_meal_lunch,
            uri = "hyuabot://cafeteria",
        ),
    )

    fun publish(context: Context) {
        runCatching {
            val room = (ShortcutManagerCompat.getMaxShortcutCountPerActivity(context) - STATIC_SHORTCUT_COUNT)
                .coerceAtLeast(0)
            ShortcutManagerCompat.setDynamicShortcuts(context, buildShortcuts(context).take(room))
        }
    }

    /** 바로가기로 열렸으면 런처에 사용 기록을 알려, 자주 쓰는 바로가기가 위에 오게 한다. */
    fun reportUsedIfShortcut(context: Context, intent: Intent?) {
        val id = intent?.getStringExtra(EXTRA_SHORTCUT_ID) ?: return
        runCatching { ShortcutManagerCompat.reportShortcutUsed(context, id) }
    }

    private fun buildShortcut(
        context: Context,
        id: String,
        shortLabel: Int,
        longLabel: Int,
        icon: Int,
        uri: String,
    ): ShortcutInfoCompat = ShortcutInfoCompat.Builder(context, id)
        .setShortLabel(context.getString(shortLabel))
        .setLongLabel(context.getString(longLabel))
        .setIcon(IconCompat.createWithResource(context, icon))
        .setIntent(
            Intent(Intent.ACTION_VIEW, uri.toUri())
                .setPackage(context.packageName)
                .putExtra(EXTRA_SHORTCUT_ID, id),
        )
        .build()
}
