package app.kobuggi.hyuabot.ui.navigation

import android.os.Bundle
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.FragmentActivity
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDirections
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.ui.bus.realtime.BusDepartureDialog
import app.kobuggi.hyuabot.ui.bus.realtime.BusHelpDialog
import app.kobuggi.hyuabot.ui.bus.realtime.BusStopInfoFragment
import app.kobuggi.hyuabot.ui.bus.timetable.BusRouteDialog
import app.kobuggi.hyuabot.ui.notice.NoticeWebviewFragment
import app.kobuggi.hyuabot.ui.shuttle.realtime.ShuttleHelpDialog
import app.kobuggi.hyuabot.ui.shuttle.realtime.ShuttleStopDialog
import app.kobuggi.hyuabot.ui.shuttle.realtime.ShuttleTimetableDialog
import app.kobuggi.hyuabot.ui.shuttle.timetable.ShuttleTimetableFilterDialog
import app.kobuggi.hyuabot.util.AnalyticsScreen
import kotlin.reflect.KClass

/**
 * Bridge between the Safe Args `Directions` that the still-View-based tabs call
 * (`findNavController().safeNavigate(direction)`) and the Compose [NavHostController].
 *
 * `nav_graph.xml` is no longer inflated; it only remains as the argument schema that Safe Args
 * generates `*Args` / `*Directions` classes from for those Fragments. Every action id is resolved
 * to a destination id here and then to a type-safe route (or a dialog fragment).
 */
object AppNavigator {
    private var controller: NavHostController? = null
    private var activity: FragmentActivity? = null

    /** Dialog fragments that were shown through the bridge; used for analytics and duplicate taps. */
    private var onDialogShown: ((AnalyticsScreen) -> Unit)? = null
    private var onDialogGone: (() -> Unit)? = null

    /** Re-attached from onResume too, so the foreground activity always owns the bridge (singleTop duplicates). */
    fun attach(
        activity: FragmentActivity,
        controller: NavHostController,
        onDialogShown: (AnalyticsScreen) -> Unit,
        onDialogGone: () -> Unit,
    ) {
        this.activity = activity
        this.controller = controller
        this.onDialogShown = onDialogShown
        this.onDialogGone = onDialogGone
    }

    fun dismissDialogs(activity: FragmentActivity) {
        activity.supportFragmentManager.fragments
            .filter { it.tag?.startsWith(DIALOG_TAG_PREFIX) == true }
            .forEach { (it as? DialogFragment)?.dismissAllowingStateLoss() }
    }

    fun detach(activity: FragmentActivity) {
        if (this.activity === activity) {
            this.activity = null
            controller = null
            onDialogShown = null
            onDialogGone = null
        }
    }

    fun navigate(direction: NavDirections): Boolean {
        val destination = ACTION_DESTINATIONS[direction.actionId] ?: return false
        if (!isFromCurrentScreen(direction.actionId)) return true
        return navigate(destination, direction.arguments)
    }

    /** [destinationId] is an `R.id.*Fragment` id of the retired nav graph. */
    fun navigate(destinationId: Int, args: Bundle, from: KClass<*>? = null): Boolean {
        val dialog = DIALOGS[destinationId]
        if (dialog != null) return showDialog(destinationId, dialog, args)
        val route = routeFor(destinationId, args) ?: return false
        val nav = controller ?: return false
        // [from]: ignore a tap that arrives after the screen it came from is no longer on top (two quick taps on different rows).
        if (from != null && nav.currentBackStackEntry?.destination?.hasRoute(from) != true) return true
        if (route.isTabRoot()) {
            // Switch tabs like the bottom bar does, so a (debug) link doesn't stack a second copy of the tab graph.
            nav.navigate(route) {
                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
            }
        } else if (nav.currentBackStackEntry?.destination?.hasRoute(route::class) != true) {
            nav.navigate(route) { launchSingleTop = true }
        }
        return true
    }

    private fun showDialog(destinationId: Int, factory: () -> DialogFragment, args: Bundle): Boolean {
        val host = activity ?: return false
        val fm = host.supportFragmentManager
        val tag = "$DIALOG_TAG_PREFIX$destinationId"
        // One sheet at a time: show() commits asynchronously, so a second tap would stack another one.
        if (fm.isStateSaved || fm.fragments.any { it.tag?.startsWith(DIALOG_TAG_PREFIX) == true }) return true
        val dialog = factory().apply { arguments = args }
        dialog.lifecycle.addObserver(object : androidx.lifecycle.DefaultLifecycleObserver {
            override fun onDestroy(owner: androidx.lifecycle.LifecycleOwner) {
                if (activity?.isChangingConfigurations != true) onDialogGone?.invoke()
            }
        })
        dialog.showNow(fm, tag)
        ANALYTICS_SCREENS[destinationId]?.let { onDialogShown?.invoke(it) }
        return true
    }

    /**
     * Safe Args actions are named `action_<source>_to_<target>`; ignore a tap that arrives after the
     * source screen is no longer on top (double tap, tap during a transition).
     */
    private fun isFromCurrentScreen(actionId: Int): Boolean {
        val host = activity ?: return false
        val source = runCatching { host.resources.getResourceEntryName(actionId) }.getOrNull()
            ?.removePrefix("action_")?.substringBefore("_to_") ?: return true
        val sourceRoute = SOURCE_ROUTES[source] ?: return true
        val entry = controller?.currentBackStackEntry ?: return false
        return entry.destination.hasRoute(sourceRoute)
    }

    private val SOURCE_ROUTES = mapOf(
        "shuttleRealtimeFragment" to ShuttleRoute::class,
        "shuttleTimetableFragment" to ShuttleTimetableRoute::class,
        "busRealtimeFragment" to BusRoute::class,
        "busTimetableFragment" to BusTimetableRoute::class,
        "subwayRealtimeFragment" to SubwayRoute::class,
        "settingFragment" to SettingRoute::class,
        "menuFragment" to CampusRoute::class,
    )

    private const val DIALOG_TAG_PREFIX = "nav-dialog-"

    private fun Any.isTabRoot() = TopLevelTab.entries.any { it.root == this::class }

    private fun routeFor(destinationId: Int, args: Bundle): Any? = when (destinationId) {
        R.id.shuttleRealtimeFragment -> ShuttleRoute(args.getString("stop").orEmpty(), args.getString("to").orEmpty())
        R.id.shuttleTimetableFragment -> ShuttleTimetableRoute(args.getInt("stopID", 1), args.getInt("destinationID", 1))
        R.id.busRealtimeFragment -> BusRoute
        R.id.busTimetableFragment -> BusTimetableRoute(
            args.getInt("stopID", 0), args.getInt("firstRouteID", 0),
            args.getInt("secondRouteID", 0), args.getInt("thirdRouteID", 0),
        )
        R.id.subwayRealtimeFragment -> SubwayRoute(args.getString("subwayFixture").orEmpty())
        R.id.subwayTimetableFragment -> SubwayTimetableRoute(
            args.getString("stationID") ?: "K449", args.getString("heading") ?: "up",
            args.getString("subwayFixture").orEmpty(),
        )
        R.id.cafeteriaFragment -> CafeteriaRoute(args.getString("tab").orEmpty(), args.getString("cafeteriaFixture").orEmpty())
        R.id.menuFragment -> CampusRoute(args.getString("campusFixture").orEmpty())
        R.id.commuterFragment -> CommuterRoute(args.getString("commuterFixture").orEmpty())
        R.id.readingRoomFragment -> ReadingRoomRoute(args.getString("readingRoomFixture").orEmpty())
        R.id.mapFragment -> MapRoute(
            args.getString("mapFixture").orEmpty(),
            args.getBoolean("mapFocusOffice"),
            args.getString("mapFocusName").orEmpty(),
            args.getDouble("mapFocusLat"),
            args.getDouble("mapFocusLng"),
        )
        R.id.calendarFragment -> CalendarRoute(args.getString("calendarFixture").orEmpty())
        R.id.contactFragment -> ContactRoute
        R.id.settingFragment -> SettingRoute
        R.id.licensesFragment -> LicensesRoute
        R.id.inquiryChatFragment -> InquiryRoute(
            args.getString("entryScreen") ?: "campus", args.getString("entryScreenName") ?: "캠퍼스",
            args.getString("inquiryFixture").orEmpty(),
        )
        else -> null
    }

    private val ACTION_DESTINATIONS = mapOf(
        R.id.action_shuttleRealtimeFragment_to_shuttleStopDialogFragment to R.id.shuttleStopDialogFragment,
        R.id.action_shuttleRealtimeFragment_to_shuttleTimetableFragment to R.id.shuttleTimetableFragment,
        R.id.action_shuttleRealtimeFragment_to_shuttleHelpDialogFragment to R.id.shuttleHelpDialogFragment,
        R.id.action_shuttleRealtimeFragment_to_noticeWebViewFragment to R.id.noticeWebViewFragment,
        R.id.action_shuttleRealtimeFragment_to_inquiryChatFragment to R.id.inquiryChatFragment,
        R.id.action_shuttleTimetableFragment_to_shuttleTimetableFilterDialogFragment to R.id.shuttleTimetableFilterDialogFragment,
        R.id.action_busRealtimeFragment_to_busHelpDialogFragment to R.id.busHelpDialogFragment,
        R.id.action_busRealtimeFragment_to_busTimetableFragment to R.id.busTimetableFragment,
        R.id.action_busRealtimeFragment_to_busDepartureLogDialogFragment to R.id.busDepartureLogDialogFragment,
        R.id.action_busRealtimeFragment_to_noticeWebViewFragment to R.id.noticeWebViewFragment,
        R.id.action_busRealtimeFragment_to_busStopInfoFragment to R.id.busStopInfoFragment,
        R.id.action_busRealtimeFragment_to_inquiryChatFragment to R.id.inquiryChatFragment,
        R.id.action_busTimetableFragment_to_busRouteInfoDialogFragment to R.id.busRouteInfoDialogFragment,
        R.id.action_subwayRealtimeFragment_to_subwayTimetableFragment to R.id.subwayTimetableFragment,
        R.id.action_settingFragment_to_noticeWebViewFragment to R.id.noticeWebViewFragment,
        R.id.action_menuFragment_to_commuterFragment to R.id.commuterFragment,
        R.id.action_menuFragment_to_readingRoomFragment to R.id.readingRoomFragment,
        R.id.action_menuFragment_to_contactFragment to R.id.contactFragment,
        R.id.action_menuFragment_to_calendarFragment to R.id.calendarFragment,
        R.id.action_menuFragment_to_settingFragment to R.id.settingFragment,
        R.id.action_menuFragment_to_mapFragment to R.id.mapFragment,
        R.id.action_menuFragment_to_noticeWebViewFragment to R.id.noticeWebViewFragment,
        R.id.action_menuFragment_to_inquiryChatFragment to R.id.inquiryChatFragment,
    )

    private val DIALOGS: Map<Int, () -> DialogFragment> = mapOf(
        R.id.shuttleStopDialogFragment to { ShuttleStopDialog() },
        R.id.shuttleHelpDialogFragment to { ShuttleHelpDialog() },
        R.id.shuttleTimetableDialogFragment to { ShuttleTimetableDialog() },
        R.id.shuttleTimetableFilterDialogFragment to { ShuttleTimetableFilterDialog() },
        R.id.busHelpDialogFragment to { BusHelpDialog() },
        R.id.busStopInfoFragment to { BusStopInfoFragment() },
        R.id.busDepartureLogDialogFragment to { BusDepartureDialog() },
        R.id.busRouteInfoDialogFragment to { BusRouteDialog() },
        R.id.noticeWebViewFragment to { NoticeWebviewFragment() },
    )

    private val ANALYTICS_SCREENS = mapOf(
        R.id.shuttleStopDialogFragment to AnalyticsScreen.SHUTTLE_STOP_INFO,
        R.id.shuttleHelpDialogFragment to AnalyticsScreen.SHUTTLE_HELP,
        R.id.shuttleTimetableDialogFragment to AnalyticsScreen.SHUTTLE_STOP_TIMETABLE,
        R.id.shuttleTimetableFilterDialogFragment to AnalyticsScreen.SHUTTLE_TIMETABLE_FILTER,
        R.id.busHelpDialogFragment to AnalyticsScreen.BUS_HELP,
        R.id.busStopInfoFragment to AnalyticsScreen.BUS_STOP_INFO,
        R.id.busDepartureLogDialogFragment to AnalyticsScreen.BUS_DEPARTURE_LOG,
        R.id.busRouteInfoDialogFragment to AnalyticsScreen.BUS_ROUTE_INFO,
        R.id.noticeWebViewFragment to AnalyticsScreen.WEB_VIEW,
    )
}
