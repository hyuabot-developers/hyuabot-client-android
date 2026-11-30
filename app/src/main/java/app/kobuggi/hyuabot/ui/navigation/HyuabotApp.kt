package app.kobuggi.hyuabot.ui.navigation

import android.os.Bundle
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.compose.AndroidFragment
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.navigation
import androidx.navigation.navDeepLink
import androidx.navigation.toRoute
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.ui.bus.realtime.BusRealtimeFragment
import app.kobuggi.hyuabot.ui.bus.timetable.BusTimetableFragment
import app.kobuggi.hyuabot.ui.cafeteria.CafeteriaFragment
import app.kobuggi.hyuabot.ui.calendar.CalendarFragment
import app.kobuggi.hyuabot.ui.common.compose.HyuabotIcons
import app.kobuggi.hyuabot.ui.common.compose.StatusBarTint
import app.kobuggi.hyuabot.ui.commuter.CommuterFragment
import app.kobuggi.hyuabot.ui.contact.ContactFragment
import app.kobuggi.hyuabot.ui.inquiry.InquiryChatFragment
import app.kobuggi.hyuabot.ui.map.MapFragment
import app.kobuggi.hyuabot.ui.menu.MenuFragment
import app.kobuggi.hyuabot.ui.readingRoom.ReadingRoomFragment
import app.kobuggi.hyuabot.ui.setting.LicensesFragment
import app.kobuggi.hyuabot.ui.setting.SettingFragment
import app.kobuggi.hyuabot.ui.shuttle.realtime.ShuttleRealtimeFragment
import app.kobuggi.hyuabot.ui.shuttle.timetable.ShuttleTimetableFragment
import app.kobuggi.hyuabot.ui.subway.realtime.SubwayRealtimeFragment
import app.kobuggi.hyuabot.ui.subway.timetable.SubwayTimetableFragment
import app.kobuggi.hyuabot.util.AnalyticsContentType
import app.kobuggi.hyuabot.util.AnalyticsItem
import app.kobuggi.hyuabot.util.AnalyticsManager
import app.kobuggi.hyuabot.util.AnalyticsScreen

/** Which colour sits behind the status bar; the activity flips the system icon brightness to match. */
enum class StatusBarStyle { Brand, Surface, Transparent }

internal fun NavDestination?.statusBarStyle(): StatusBarStyle = when {
    this == null -> StatusBarStyle.Brand
    hasRoute(MapRoute::class) -> StatusBarStyle.Transparent
    // Every Compose screen under the Campus tab (and Inquiry) draws on the surface colour; the
    // View-based transit tabs keep the brand strip.
    hierarchy.any { it.hasRoute(CampusGraph::class) || it.hasRoute(SubwayGraph::class) || it.hasRoute(BusGraph::class) } || hasRoute(InquiryRoute::class) -> StatusBarStyle.Surface
    else -> StatusBarStyle.Brand
}

/** The tab a destination belongs to, or null for screens outside the tab graphs. */
internal fun NavDestination?.topLevelTab(): TopLevelTab? =
    this?.hierarchy?.firstNotNullOfOrNull { node -> TopLevelTab.entries.firstOrNull { node.hasRoute(it.graph::class) } }

private fun NavDestination?.isTabRoot(): Boolean =
    this != null && TopLevelTab.entries.any { hasRoute(it.root) }

internal fun NavDestination.analyticsScreen(): AnalyticsScreen? = when {
    hasRoute(ShuttleRoute::class) -> AnalyticsScreen.SHUTTLE_REALTIME
    hasRoute(ShuttleTimetableRoute::class) -> AnalyticsScreen.SHUTTLE_TIMETABLE
    hasRoute(BusRoute::class) -> AnalyticsScreen.BUS_REALTIME
    hasRoute(BusTimetableRoute::class) -> AnalyticsScreen.BUS_TIMETABLE
    hasRoute(SubwayRoute::class) -> AnalyticsScreen.SUBWAY_REALTIME
    hasRoute(SubwayTimetableRoute::class) -> AnalyticsScreen.SUBWAY_TIMETABLE
    hasRoute(CafeteriaRoute::class) -> AnalyticsScreen.CAFETERIA
    hasRoute(CampusRoute::class) -> AnalyticsScreen.CAMPUS
    hasRoute(CommuterRoute::class) -> AnalyticsScreen.COMMUTER_BUS
    hasRoute(ReadingRoomRoute::class) -> AnalyticsScreen.READING_ROOM
    hasRoute(MapRoute::class) -> AnalyticsScreen.MAP
    hasRoute(CalendarRoute::class) -> AnalyticsScreen.CALENDAR
    hasRoute(ContactRoute::class) -> AnalyticsScreen.CONTACT
    hasRoute(SettingRoute::class) -> AnalyticsScreen.SETTING
    else -> null
}

private fun analyticsTab(tab: TopLevelTab) = when (tab) {
    TopLevelTab.Shuttle -> AnalyticsItem.TAB_SHUTTLE
    TopLevelTab.Bus -> AnalyticsItem.TAB_BUS
    TopLevelTab.Subway -> AnalyticsItem.TAB_SUBWAY
    TopLevelTab.Cafeteria -> AnalyticsItem.TAB_CAFETERIA
    TopLevelTab.Campus -> AnalyticsItem.TAB_CAMPUS
}

/** Tab switch: each tab keeps its own back stack (save/restore state), as in the NavBar board. */
fun NavHostController.navigateToTab(tab: TopLevelTab) {
    navigate(tab.graph) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

private const val HTTPS = "https://hyuabot.app"
private const val APP = "hyuabot://"

@Composable
private inline fun <reified F : Fragment> LegacyFragment(arguments: Bundle = Bundle()) {
    AndroidFragment<F>(arguments = arguments, modifier = Modifier.fillMaxSize())
}

/**
 * Root of the app: one [NavHost] with a nested graph per tab and a [HyuabotNavigationBar] that is shown
 * on tab roots only (push screens get their own back arrow and no bottom bar).
 */
@Composable
fun HyuabotApp(
    navController: NavHostController,
    onDestinationChanged: (NavDestination, StatusBarStyle) -> Unit,
    startGraph: Any = ShuttleGraph,
) {
    val entry by navController.currentBackStackEntryAsState()
    val destination = entry?.destination
    val style = destination.statusBarStyle()
    LaunchedEffect(destination) {
        destination?.let { onDestinationChanged(it, style) }
    }

    val background = colorResource(R.color.background)
    val statusColor = when (style) {
        StatusBarStyle.Brand -> colorResource(R.color.hanyang_blue)
        StatusBarStyle.Surface ->
            if (StatusBarTint.collapsed) colorResource(R.color.md_surface_container) else colorResource(R.color.md_surface)
        StatusBarStyle.Transparent -> Color.Transparent
    }
    val showBar = destination.isTabRoot()
    val timetableTitle = timetableTitle(destination, entry)

    Column(
        Modifier
            .fillMaxSize()
            .background(background)
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)),
    ) {
        // The map draws edge to edge under the status bar and owns its insets.
        if (style != StatusBarStyle.Transparent) {
            Box(Modifier.fillMaxWidth().background(statusColor).statusBarsPadding())
        }
        if (timetableTitle != null) {
            PushTopBar(
                title = timetableTitle,
                // A second tap before the screen has left must not pop the tab root as well.
                onBack = { if (navController.currentBackStackEntry?.id == entry?.id) navController.popBackStack() },
            )
        }
        Box(
            Modifier
                .weight(1f)
                .then(if (showBar) Modifier else Modifier.windowInsetsPadding(WindowInsets.navigationBars)),
        ) {
            HyuabotNavHost(navController, startGraph)
        }
        if (showBar) {
            HyuabotNavigationBar(
                selected = destination.topLevelTab(),
                onSelect = {
                    AnalyticsManager.logSelect(analyticsTab(it), AnalyticsContentType.TAB)
                    navController.navigateToTab(it)
                },
                onReselect = {
                    AnalyticsManager.logSelect(analyticsTab(it), AnalyticsContentType.TAB)
                    navController.popBackStack(it.root, inclusive = false)
                    TabReselect.emit(it)
                },
            )
        }
    }
}

@Composable
private fun timetableTitle(destination: NavDestination?, backStackEntry: NavBackStackEntry?): String? {
    val context = LocalContext.current
    if (backStackEntry == null) return null
    return when {
        destination == null -> null
        destination.hasRoute(ShuttleTimetableRoute::class) ->
            shuttleTimetableTitle(context, backStackEntry.toRoute())
        else -> null
    }
}

@Composable
private fun PushTopBar(title: String, onBack: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(colorResource(R.color.hanyang_blue))
            .height(56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(HyuabotIcons.Back, contentDescription = stringResource(R.string.setting_back), tint = Color.White)
        }
        Text(
            text = title,
            color = Color.White,
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, lineHeight = 28.sp),
            modifier = Modifier.semantics { heading() },
        )
    }
}

@Composable
private fun HyuabotNavHost(navController: NavHostController, startGraph: Any) {
    NavHost(
        navController = navController,
        startDestination = startGraph,
        enterTransition = { androidx.compose.animation.EnterTransition.None },
        exitTransition = { androidx.compose.animation.ExitTransition.None },
        popEnterTransition = { androidx.compose.animation.EnterTransition.None },
        popExitTransition = { androidx.compose.animation.ExitTransition.None },
    ) {
        navigation<ShuttleGraph>(startDestination = ShuttleRoute()) {
            composable<ShuttleRoute>(
                deepLinks = listOf("${APP}home", "${APP}shuttle", "$HTTPS/home", "$HTTPS/shuttle").map {
                    navDeepLink<ShuttleRoute>(basePath = it)
                },
            ) { entry ->
                val route = entry.toRoute<ShuttleRoute>()
                LegacyFragment<ShuttleRealtimeFragment>(bundleOf("stop" to route.stop, "to" to route.to))
            }
            composable<ShuttleTimetableRoute> { entry ->
                val route = entry.toRoute<ShuttleTimetableRoute>()
                LegacyFragment<ShuttleTimetableFragment>(
                    bundleOf("stopID" to route.stopID, "destinationID" to route.destinationID),
                )
            }
        }
        navigation<BusGraph>(startDestination = BusRoute()) {
            composable<BusRoute>(
                deepLinks = listOf("${APP}bus", "$HTTPS/bus").map { navDeepLink<BusRoute>(basePath = it) },
            ) { entry ->
                LegacyFragment<BusRealtimeFragment>(bundleOf("busFixture" to entry.toRoute<BusRoute>().fixture))
            }
            composable<BusTimetableRoute> { entry ->
                val route = entry.toRoute<BusTimetableRoute>()
                LegacyFragment<BusTimetableFragment>(
                    bundleOf(
                        "stopID" to route.stopID,
                        "firstRouteID" to route.firstRouteID,
                        "secondRouteID" to route.secondRouteID,
                        "thirdRouteID" to route.thirdRouteID,
                        "busFixture" to route.fixture,
                    ),
                )
            }
        }
        navigation<SubwayGraph>(startDestination = SubwayRoute()) {
            composable<SubwayRoute>(
                deepLinks = listOf("${APP}subway", "$HTTPS/subway").map { navDeepLink<SubwayRoute>(basePath = it) },
            ) { entry ->
                LegacyFragment<SubwayRealtimeFragment>(bundleOf("subwayFixture" to entry.toRoute<SubwayRoute>().fixture))
            }
            composable<SubwayTimetableRoute> { entry ->
                val route = entry.toRoute<SubwayTimetableRoute>()
                LegacyFragment<SubwayTimetableFragment>(
                    bundleOf("stationID" to route.stationID, "heading" to route.heading, "subwayFixture" to route.fixture),
                )
            }
        }
        navigation<CafeteriaGraph>(startDestination = CafeteriaRoute()) {
            composable<CafeteriaRoute>(
                deepLinks = listOf("${APP}cafeteria", "$HTTPS/cafeteria").map { navDeepLink<CafeteriaRoute>(basePath = it) },
            ) { entry ->
                val route = entry.toRoute<CafeteriaRoute>()
                LegacyFragment<CafeteriaFragment>(bundleOf("tab" to route.tab, "cafeteriaFixture" to route.fixture))
            }
        }
        navigation<CampusGraph>(startDestination = CampusRoute()) {
            composable<CampusRoute>(
                deepLinks = listOf("${APP}campus", "$HTTPS/campus").map { navDeepLink<CampusRoute>(basePath = it) },
            ) { entry ->
                LegacyFragment<MenuFragment>(bundleOf("campusFixture" to entry.toRoute<CampusRoute>().fixture))
            }
            composable<CommuterRoute>(
                deepLinks = listOf("${APP}commuter", "$HTTPS/commuter").map { navDeepLink<CommuterRoute>(basePath = it) },
            ) { entry ->
                LegacyFragment<CommuterFragment>(bundleOf("commuterFixture" to entry.toRoute<CommuterRoute>().fixture))
            }
            composable<ReadingRoomRoute>(
                deepLinks = listOf("${APP}reading-room", "$HTTPS/reading-room").map { navDeepLink<ReadingRoomRoute>(basePath = it) },
            ) { entry ->
                LegacyFragment<ReadingRoomFragment>(bundleOf("readingRoomFixture" to entry.toRoute<ReadingRoomRoute>().fixture))
            }
            composable<MapRoute>(
                deepLinks = listOf("${APP}map", "$HTTPS/map").map { navDeepLink<MapRoute>(basePath = it) },
            ) { entry ->
                val route = entry.toRoute<MapRoute>()
                LegacyFragment<MapFragment>(
                    bundleOf(
                        "mapFixture" to route.fixture,
                        "mapFocusOffice" to route.focusOffice,
                        "mapFocusName" to route.focusName,
                        "mapFocusLat" to route.focusLat,
                        "mapFocusLng" to route.focusLng,
                    ),
                )
            }
            composable<CalendarRoute>(
                deepLinks = listOf("${APP}calendar", "$HTTPS/calendar").map { navDeepLink<CalendarRoute>(basePath = it) },
            ) { entry ->
                LegacyFragment<CalendarFragment>(bundleOf("calendarFixture" to entry.toRoute<CalendarRoute>().fixture))
            }
            composable<ContactRoute>(
                deepLinks = listOf("${APP}contact", "$HTTPS/contact").map { navDeepLink<ContactRoute>(basePath = it) },
            ) { LegacyFragment<ContactFragment>() }
            composable<SettingRoute>(
                deepLinks = listOf("${APP}setting", "$HTTPS/setting").map { navDeepLink<SettingRoute>(basePath = it) },
            ) { LegacyFragment<SettingFragment>() }
            composable<LicensesRoute> { LegacyFragment<LicensesFragment>() }
        }
        composable<InquiryRoute>(
            deepLinks = listOf("${APP}inquiry", "$HTTPS/inquiry").map { navDeepLink<InquiryRoute>(basePath = it) },
        ) { entry ->
            val route = entry.toRoute<InquiryRoute>()
            LegacyFragment<InquiryChatFragment>(
                bundleOf(
                    "entryScreen" to route.entryScreen,
                    "entryScreenName" to route.entryScreenName,
                    "inquiryFixture" to route.fixture,
                ),
            )
        }
    }
}
