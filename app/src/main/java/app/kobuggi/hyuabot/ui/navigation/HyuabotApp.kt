package app.kobuggi.hyuabot.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavBackStackEntry
import app.kobuggi.hyuabot.ui.bus.realtime.BusRealtimeDestination
import app.kobuggi.hyuabot.ui.bus.timetable.BusTimetableDestination
import app.kobuggi.hyuabot.ui.cafeteria.CafeteriaDestination
import app.kobuggi.hyuabot.ui.calendar.CalendarDestination
import app.kobuggi.hyuabot.ui.commuter.CommuterDestination
import app.kobuggi.hyuabot.ui.contact.ContactDestination
import app.kobuggi.hyuabot.ui.inquiry.InquiryDestination
import app.kobuggi.hyuabot.ui.map.MapDestination
import app.kobuggi.hyuabot.ui.menu.MenuDestination
import app.kobuggi.hyuabot.ui.readingRoom.ReadingRoomDestination
import app.kobuggi.hyuabot.ui.setting.LicensesDestination
import app.kobuggi.hyuabot.ui.setting.SettingDestination
import app.kobuggi.hyuabot.ui.shuttle.realtime.ShuttleRealtimeDestination
import app.kobuggi.hyuabot.ui.shuttle.timetable.ShuttleTimetableDestination
import app.kobuggi.hyuabot.ui.subway.realtime.SubwayRealtimeDestination
import app.kobuggi.hyuabot.ui.subway.timetable.SubwayTimetableDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.navigation
import androidx.navigation.navDeepLink
import androidx.navigation.toRoute
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.ui.common.compose.StatusBarTint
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
    hierarchy.any { it.hasRoute(CampusGraph::class) || it.hasRoute(SubwayGraph::class) || it.hasRoute(BusGraph::class) } || hasRoute(InquiryRoute::class) || hasRoute(ShuttleTimetableRoute::class) -> StatusBarStyle.Surface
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

/** Push [route] only while [entry] is the resumed top screen, so a double tap or a tap during a transition navigates once. */
private fun NavHostController.go(entry: NavBackStackEntry, route: Any) {
    if (entry.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) navigate(route) { launchSingleTop = true }
}

/** Pop only while [entry] is the resumed top screen, so quick repeated back taps cannot pop past it. */
private fun NavHostController.back(entry: NavBackStackEntry) {
    if (entry.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) popBackStack()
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
                ShuttleRealtimeDestination(
                    stop = route.stop,
                    to = route.to,
                    fixture = route.fixture,
                    onOpenTimetable = { navController.go(entry, it) },
                    onOpenInquiry = { navController.go(entry, it) },
                    onOpenBus = { navController.go(entry, it) },
                )
            }
            composable<ShuttleTimetableRoute> { entry ->
                val route = entry.toRoute<ShuttleTimetableRoute>()
                ShuttleTimetableDestination(
                    from = route.from,
                    to = route.to,
                    fixture = route.fixture,
                    onBack = { navController.back(entry) },
                )
            }
        }
        navigation<BusGraph>(startDestination = BusRoute()) {
            composable<BusRoute>(
                deepLinks = listOf("${APP}bus", "$HTTPS/bus").map { navDeepLink<BusRoute>(basePath = it) },
            ) { entry ->
                BusRealtimeDestination(
                    fixtureName = entry.toRoute<BusRoute>().fixture,
                    onOpenTimetable = { navController.go(entry, it) },
                    onOpenInquiry = { navController.go(entry, it) },
                )
            }
            composable<BusTimetableRoute> { entry ->
                val route = entry.toRoute<BusTimetableRoute>()
                BusTimetableDestination(
                    stopId = route.stopID,
                    firstRouteId = route.firstRouteID,
                    secondRouteId = route.secondRouteID,
                    thirdRouteId = route.thirdRouteID,
                    fixtureName = route.fixture,
                    onBack = { navController.back(entry) },
                )
            }
        }
        navigation<SubwayGraph>(startDestination = SubwayRoute()) {
            composable<SubwayRoute>(
                deepLinks = listOf("${APP}subway", "$HTTPS/subway").map { navDeepLink<SubwayRoute>(basePath = it) },
            ) { entry ->
                SubwayRealtimeDestination(
                    fixtureName = entry.toRoute<SubwayRoute>().fixture,
                    onOpenTimetable = { navController.go(entry, it) },
                )
            }
            composable<SubwayTimetableRoute> { entry ->
                val route = entry.toRoute<SubwayTimetableRoute>()
                SubwayTimetableDestination(
                    stationId = route.stationID,
                    heading = route.heading,
                    fixtureName = route.fixture,
                    onBack = { navController.back(entry) },
                )
            }
        }
        navigation<CafeteriaGraph>(startDestination = CafeteriaRoute()) {
            composable<CafeteriaRoute>(
                deepLinks = listOf("${APP}cafeteria", "$HTTPS/cafeteria").map { navDeepLink<CafeteriaRoute>(basePath = it) },
            ) { entry ->
                val route = entry.toRoute<CafeteriaRoute>()
                CafeteriaDestination(
                    tab = route.tab,
                    fixture = route.fixture,
                    onOpenMap = { navController.go(entry, it) },
                )
            }
        }
        navigation<CampusGraph>(startDestination = CampusRoute()) {
            composable<CampusRoute>(
                deepLinks = listOf("${APP}campus", "$HTTPS/campus").map { navDeepLink<CampusRoute>(basePath = it) },
            ) { entry ->
                MenuDestination(
                    fixture = entry.toRoute<CampusRoute>().fixture,
                    onOpenCommuter = { navController.go(entry, CommuterRoute()) },
                    onOpenMap = { navController.go(entry, it) },
                    onOpenReadingRoom = { navController.go(entry, ReadingRoomRoute()) },
                    onOpenCalendar = { navController.go(entry, CalendarRoute()) },
                    onOpenContact = { navController.go(entry, ContactRoute) },
                    onOpenSetting = { navController.go(entry, SettingRoute) },
                    onOpenInquiry = { navController.go(entry, it) },
                )
            }
            composable<CommuterRoute>(
                deepLinks = listOf("${APP}commuter", "$HTTPS/commuter").map { navDeepLink<CommuterRoute>(basePath = it) },
            ) { entry ->
                CommuterDestination(onBack = { navController.back(entry) }, fixture = entry.toRoute<CommuterRoute>().fixture)
            }
            composable<ReadingRoomRoute>(
                deepLinks = listOf("${APP}reading-room", "$HTTPS/reading-room").map { navDeepLink<ReadingRoomRoute>(basePath = it) },
            ) { entry ->
                ReadingRoomDestination(onBack = { navController.back(entry) }, fixture = entry.toRoute<ReadingRoomRoute>().fixture)
            }
            composable<MapRoute>(
                deepLinks = listOf("${APP}map", "$HTTPS/map").map { navDeepLink<MapRoute>(basePath = it) },
            ) { entry ->
                val route = entry.toRoute<MapRoute>()
                MapDestination(
                    onBack = { navController.back(entry) },
                    fixture = route.fixture,
                    focusOffice = route.focusOffice,
                    focusName = route.focusName,
                    focusLat = route.focusLat,
                    focusLng = route.focusLng,
                )
            }
            composable<CalendarRoute>(
                deepLinks = listOf("${APP}calendar", "$HTTPS/calendar").map { navDeepLink<CalendarRoute>(basePath = it) },
            ) { entry ->
                CalendarDestination(fixture = entry.toRoute<CalendarRoute>().fixture, onBack = { navController.back(entry) })
            }
            composable<ContactRoute>(
                deepLinks = listOf("${APP}contact", "$HTTPS/contact").map { navDeepLink<ContactRoute>(basePath = it) },
            ) { entry -> ContactDestination(onBack = { navController.back(entry) }) }
            composable<SettingRoute>(
                deepLinks = listOf("${APP}setting", "$HTTPS/setting").map { navDeepLink<SettingRoute>(basePath = it) },
            ) { entry ->
                SettingDestination(
                    onBack = { navController.back(entry) },
                    onOpenLicenses = { navController.go(entry, LicensesRoute) },
                )
            }
            composable<LicensesRoute> { entry -> LicensesDestination(onBack = { navController.back(entry) }) }
        }
        composable<InquiryRoute>(
            deepLinks = listOf("${APP}inquiry", "$HTTPS/inquiry").map { navDeepLink<InquiryRoute>(basePath = it) },
        ) { entry ->
            val route = entry.toRoute<InquiryRoute>()
            InquiryDestination(
                onBack = { navController.back(entry) },
                onOpenMap = { navController.go(entry, it) },
                onOpenTimetable = { navController.go(entry, it) },
                entryScreen = route.entryScreen,
                entryScreenName = route.entryScreenName,
                fixture = route.fixture,
            )
        }
    }
}
