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

internal fun busTimetableTitle(context: Context, route: BusTimetableRoute): String {
    val routeName = when (route.firstRouteID) {
        216000068 -> "10-1"
        216000061 -> "3102"
        216000096 -> "3100/3101"
        216000075 -> "50"
        else -> null
    }
    val stop = when (route.stopID) {
        216000379 -> R.string.bus_stop_convention
        216000381 -> R.string.bus_stop_cluster
        216000383 -> R.string.bus_stop_dormitory
        216000138 -> R.string.bus_stop_sangnoksu_station
        216000719 -> R.string.bus_stop_main_gate
        216000759 -> R.string.bus_stop_terminal
        213000487 -> R.string.bus_stop_gwangmyeong_station
        else -> null
    }
    return if (routeName != null && stop != null) {
        context.getString(R.string.bus_header_format, routeName, context.getString(stop))
    } else {
        context.getString(R.string.home_movement_timetable)
    }
}

internal fun subwayTimetableTitle(context: Context, route: SubwayTimetableRoute): String {
    val title = when (route.stationID to route.heading) {
        "K449" to "up" -> R.string.subway_timetable_title_line4_up
        "K449" to "down" -> R.string.subway_timetable_title_line4_down
        "K251" to "up" -> R.string.subway_timetable_title_suin_up
        "K251" to "down" -> R.string.subway_timetable_title_suin_down
        else -> null
    }
    return title?.let(context::getString) ?: context.getString(R.string.home_movement_timetable)
}
