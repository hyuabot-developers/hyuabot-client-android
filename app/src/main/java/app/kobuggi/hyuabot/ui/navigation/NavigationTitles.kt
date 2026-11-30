package app.kobuggi.hyuabot.ui.navigation

import android.content.Context
import app.kobuggi.hyuabot.R

/** Titles of the pushed timetable screens (ported from the old toolbar logic in MainActivity). */
internal fun shuttleTimetableTitle(context: Context, route: ShuttleTimetableRoute): String {
    val stop = when (route.stopID) {
        R.string.shuttle_tab_dormitory_out,
        R.string.shuttle_tab_shuttlecock_out,
        R.string.shuttle_tab_station,
        R.string.shuttle_tab_terminal,
        R.string.shuttle_tab_jungang_station,
        R.string.shuttle_tab_shuttlecock_in,
        -> context.getString(route.stopID)
        else -> null
    }
    val destination = when (route.destinationID) {
        R.string.shuttle_header_bound_for_station -> context.getString(R.string.shuttle_tab_station)
        R.string.shuttle_header_bound_for_dormitory -> context.getString(R.string.shuttle_tab_dormitory_out)
        R.string.shuttle_header_bound_for_terminal -> context.getString(R.string.shuttle_tab_terminal)
        R.string.shuttle_header_bound_for_jungang_station -> context.getString(R.string.shuttle_tab_jungang_station)
        else -> null
    }
    return if (stop != null && destination != null) {
        context.getString(R.string.timetable_route_title, stop, destination)
    } else {
        context.getString(R.string.home_movement_timetable)
    }
}
