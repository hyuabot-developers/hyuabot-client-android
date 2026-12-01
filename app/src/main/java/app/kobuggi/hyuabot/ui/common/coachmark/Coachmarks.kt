package app.kobuggi.hyuabot.ui.common.coachmark

import android.content.Context
import app.kobuggi.hyuabot.service.preferences.UserPreferencesRepository

object Coachmarks {
    const val SHUTTLE = "shuttle"
    const val SHUTTLE_REALTIME_UPDATES = "shuttle_realtime_updates"
    const val SHUTTLE_TIMETABLE = "shuttle_timetable"
    const val SHUTTLE_BUS_ALTERNATIVE = "shuttle_bus_alternative"
    const val BUS = "bus"
    const val SUBWAY = "subway"
    const val CAFETERIA = "cafeteria"
    const val MENU = "menu"
    const val READING_ROOM = "reading_room"
    const val MAP = "map"
    const val SETTING = "setting"

    val USER_VISIBLE_KEYS = setOf(
        SHUTTLE,
        SHUTTLE_REALTIME_UPDATES,
        SHUTTLE_TIMETABLE,
        SHUTTLE_BUS_ALTERNATIVE,
        BUS,
        SUBWAY,
        CAFETERIA,
        MENU,
        READING_ROOM,
        MAP,
    )
}

suspend fun Context.ensureCoachmarkEligibility(repository: UserPreferencesRepository) {
    val packageInfo = packageManager.getPackageInfo(packageName, 0)
    val isFreshInstall = packageInfo.firstInstallTime == packageInfo.lastUpdateTime
    repository.syncCoachmarkEligibility(isFreshInstall, Coachmarks.USER_VISIBLE_KEYS)
}
