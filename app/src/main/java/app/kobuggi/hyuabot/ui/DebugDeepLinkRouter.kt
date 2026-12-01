package app.kobuggi.hyuabot.ui

import android.content.Intent
import android.net.Uri
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import app.kobuggi.hyuabot.BuildConfig
import app.kobuggi.hyuabot.ui.navigation.BusRoute
import app.kobuggi.hyuabot.ui.navigation.BusTimetableRoute
import app.kobuggi.hyuabot.ui.navigation.CafeteriaRoute
import app.kobuggi.hyuabot.ui.navigation.CalendarRoute
import app.kobuggi.hyuabot.ui.navigation.CampusRoute
import app.kobuggi.hyuabot.ui.navigation.CommuterRoute
import app.kobuggi.hyuabot.ui.navigation.ContactRoute
import app.kobuggi.hyuabot.ui.navigation.InquiryRoute
import app.kobuggi.hyuabot.ui.navigation.LicensesRoute
import app.kobuggi.hyuabot.ui.navigation.MapRoute
import app.kobuggi.hyuabot.ui.navigation.ReadingRoomRoute
import app.kobuggi.hyuabot.ui.navigation.SettingRoute
import app.kobuggi.hyuabot.ui.navigation.ShuttleRoute
import app.kobuggi.hyuabot.ui.navigation.ShuttleTimetableRoute
import app.kobuggi.hyuabot.ui.navigation.SubwayRoute
import app.kobuggi.hyuabot.ui.navigation.SubwayTimetableRoute
import app.kobuggi.hyuabot.ui.navigation.TopLevelTab

/** Debug-only `hyuabot://debug/<screen>?...` links that open a screen directly (optionally with a fixture state). */
internal object DebugDeepLinkRouter {
    private const val DEBUG_HOST = "debug"

    fun uriFrom(intent: Intent?): Uri? {
        val uri = intent?.data ?: return null
        if (!BuildConfig.DEBUG || intent.action != Intent.ACTION_VIEW) return null
        if (uri.scheme != "hyuabot" || uri.host != DEBUG_HOST) return null
        return uri
    }

    /** Navigates to the screen named by the first path segment. False when it is not a screen route. */
    fun navigate(uri: Uri, controller: NavHostController): Boolean {
        val route = routeFor(uri) ?: return false
        if (TopLevelTab.entries.any { it.root == route::class }) {
            // Switch tabs like the bottom bar does, so a debug link doesn't stack a second copy of the tab graph.
            controller.navigate(route) {
                popUpTo(controller.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
            }
        } else {
            controller.navigate(route) { launchSingleTop = true }
        }
        return true
    }

    private fun routeFor(uri: Uri): Any? {
        val fixture = uri.encodedQuery.orEmpty()
        return when (uri.pathSegments.firstOrNull()?.lowercase()) {
            "home", "shuttle", "shuttle-realtime" -> ShuttleRoute(
                uri.getQueryParameter("stop").orEmpty(), uri.getQueryParameter("to").orEmpty(), uri.getQueryParameter("fixture").orEmpty(),
            )
            "shuttle-timetable" -> ShuttleTimetableRoute(
                uri.getQueryParameter("from")?.ifEmpty { null } ?: "dormitory_o",
                uri.getQueryParameter("to")?.ifEmpty { null } ?: "STATION",
                uri.getQueryParameter("fixture").orEmpty(),
            )
            "bus", "bus-realtime" -> BusRoute(fixture)
            "bus-timetable" -> BusTimetableRoute(
                uri.intParameter("stopID", 1), uri.intParameter("firstRouteID", 0),
                uri.intParameter("secondRouteID", 0), uri.intParameter("thirdRouteID", 0), fixture,
            )
            "subway", "subway-realtime" -> SubwayRoute(fixture)
            "subway-timetable" -> SubwayTimetableRoute(
                uri.getQueryParameter("stationID") ?: "K449", uri.getQueryParameter("heading") ?: "up", fixture,
            )
            "cafeteria" -> CafeteriaRoute(uri.getQueryParameter("tab").orEmpty(), fixture)
            "campus" -> CampusRoute(fixture)
            "commuter", "commuter-bus" -> CommuterRoute(fixture)
            "reading-room" -> ReadingRoomRoute(fixture)
            "map" -> MapRoute(fixture)
            "calendar" -> CalendarRoute(fixture)
            "contact" -> ContactRoute
            "setting" -> SettingRoute
            "licenses" -> LicensesRoute
            "inquiry" -> InquiryRoute(
                uri.getQueryParameter("entryScreen") ?: "debug", uri.getQueryParameter("entryScreenName") ?: "Debug", fixture,
            )
            else -> null
        }
    }

    private fun Uri.intParameter(name: String, default: Int): Int = getQueryParameter(name)?.toIntOrNull() ?: default
}
