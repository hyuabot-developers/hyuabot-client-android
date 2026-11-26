package app.kobuggi.hyuabot.ui

import android.Manifest.permission.ACCESS_BACKGROUND_LOCATION
import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.app.AlertDialog
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.DialogInterface
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.edit
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavHostController
import androidx.navigation.Navigation
import androidx.navigation.compose.rememberNavController
import app.kobuggi.hyuabot.BuildConfig
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.service.InquiryPush
import app.kobuggi.hyuabot.service.InquiryService
import app.kobuggi.hyuabot.service.alarm.ShuttleServiceNoticeScheduler
import app.kobuggi.hyuabot.service.preferences.StartScreen
import app.kobuggi.hyuabot.ui.bus.realtime.BusQuickSettingsDialog
import app.kobuggi.hyuabot.ui.bus.realtime.BusSeoulTargetStop
import app.kobuggi.hyuabot.ui.common.applyGodoTypography
import app.kobuggi.hyuabot.ui.common.applyPermissionDialogButtonColors
import app.kobuggi.hyuabot.ui.common.compose.HyuabotTheme
import app.kobuggi.hyuabot.ui.home.HomeQuickSettingsDialog
import app.kobuggi.hyuabot.ui.home.HomeSubwayTransferDestination
import app.kobuggi.hyuabot.ui.map.BuildingWebViewSheet
import app.kobuggi.hyuabot.ui.navigation.AppNavigator
import app.kobuggi.hyuabot.ui.navigation.HyuabotApp
import app.kobuggi.hyuabot.ui.navigation.InquiryRoute
import app.kobuggi.hyuabot.ui.navigation.StatusBarStyle
import app.kobuggi.hyuabot.ui.navigation.TopLevelTab
import app.kobuggi.hyuabot.ui.navigation.analyticsScreen
import app.kobuggi.hyuabot.ui.setting.BirthdaySheet
import app.kobuggi.hyuabot.ui.shuttle.realtime.ShuttleAlternativeDisplayMode
import app.kobuggi.hyuabot.ui.shuttle.realtime.ShuttleQuickSettingsDialog
import app.kobuggi.hyuabot.ui.shuttle.via.ShuttleViaSheetDialog
import app.kobuggi.hyuabot.util.AnalyticsItem
import app.kobuggi.hyuabot.util.AnalyticsManager
import app.kobuggi.hyuabot.util.AnalyticsScreen
import app.kobuggi.hyuabot.util.AnalyticsScreenDispatcher
import app.kobuggi.hyuabot.util.InAppReviewManager
import app.kobuggi.hyuabot.widget.ShuttleWidgetProvider
import app.kobuggi.hyuabot.widget.refreshHyuabotWidgets
import dagger.hilt.android.AndroidEntryPoint
import java.time.ZoneId
import java.time.ZonedDateTime
import javax.inject.Inject
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

@AndroidEntryPoint
class MainActivity : AppCompatActivity(), DialogInterface.OnDismissListener {
    private val viewModel by viewModels<MainViewModel>()

    /** Set once the Compose [androidx.navigation.compose.NavHost] exists; navigation requests wait for it. */
    private var navController: NavHostController? = null

    /** An intent that arrived before the NavHost existed; replayed once it does. */
    private var pendingIntent: Intent? = null
    private val analyticsScreenDispatcher = AnalyticsScreenDispatcher {
        AnalyticsManager.logScreen(it, it.id)
    }
    private val locationDisclosurePreferences by lazy {
        getSharedPreferences(LOCATION_DISCLOSURE_PREFERENCES, MODE_PRIVATE)
    }
    private var pendingBackgroundLocationRequest = false
    private var backgroundLocationSettingsOpened = false
    private var backgroundLocationDisclosureDeferredThisSession = false
    private var backgroundLocationDisclosureDialog: AlertDialog? = null
    private var foregroundLocationPermissionAction: (() -> Unit)? = null
    private var foregroundLocationDisclosureShown = false

    private fun logLocationFlow(message: String) {
        if (BuildConfig.DEBUG) Log.d("LocationFlow", message)
    }

    private val foregroundLocationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (permissions.values.any { it }) {
            resetLocationDisclosureDeclineCount(FOREGROUND_LOCATION_DISCLOSURE_DECLINE_COUNT)
            foregroundLocationPermissionAction?.invoke()
            foregroundLocationPermissionAction = null
            logLocationFlow("foreground granted; pending=$pendingBackgroundLocationRequest widget=${hasShuttleWidget()}")
            if (pendingBackgroundLocationRequest || hasShuttleWidget()) {
                pendingBackgroundLocationRequest = true
                maybeRequestBackgroundLocation()
            }
        } else {
            foregroundLocationPermissionAction = null
            pendingBackgroundLocationRequest = false
        }
    }

    @Inject
    lateinit var inAppReviewManager: InAppReviewManager

    @Inject
    lateinit var shuttleServiceNoticeScheduler: ShuttleServiceNoticeScheduler

    @Inject
    lateinit var inquiryService: InquiryService

    private var startTab: TopLevelTab = TopLevelTab.Shuttle
    private var lastDestinationRoute: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        backgroundLocationSettingsOpened =
            savedInstanceState?.getBoolean(BACKGROUND_LOCATION_SETTINGS_OPENED_STATE) == true
        initializeLocationDisclosureSession()
        applyStatusBarStyle(StatusBarStyle.Brand)
        // 설정의 '첫 화면'을 NavHost 시작 목적지로 쓴다. 시작한 뒤에 옮기면 셔틀 화면이 먼저 그려졌다가 바뀐다.
        // 화면을 다시 만들 때(회전 · 테마 · 언어 · 프로세스 복원)는 처음 정한 탭을 그대로 쓴다: 복원되는 백스택의
        // 시작 그래프와 NavHost의 시작 목적지가 달라지면 하단 탭의 popUpTo가 듣지 않아 탭이 쌓이기 때문이다.
        lastDestinationRoute = savedInstanceState?.getString(LAST_DESTINATION_STATE)
        startTab = savedInstanceState?.getString(START_TAB_STATE)
            ?.let { name -> TopLevelTab.entries.firstOrNull { it.name == name } }
            ?: if (savedInstanceState == null) configuredStartTab() else TopLevelTab.Shuttle
        setContent {
            HyuabotTheme {
                val controller = rememberNavController()
                // Hosted legacy Fragments are committed during this first composition and look the controller up
                // in onCreate/onViewCreated, so it has to be reachable before HyuabotApp composes them.
                remember(controller) {
                    Navigation.setViewNavController(window.decorView, controller)
                    attachNavigator(controller)
                    controller
                }
                HyuabotApp(
                    navController = controller,
                    startGraph = startTab.graph,
                    onDestinationChanged = { destination, style ->
                        applyStatusBarStyle(style)
                        // Sheets restored after a recreation belong to the same screen: close them only when the
                        // destination really changed, not on the first emission after the restore.
                        val route = destination.route
                        if (route != lastDestinationRoute) AppNavigator.dismissDialogs(this@MainActivity)
                        lastDestinationRoute = route
                        destination.analyticsScreen()?.let(analyticsScreenDispatcher::onDestinationChanged)
                    },
                )
                LaunchedEffect(controller) { onNavControllerReady(controller, savedInstanceState == null) }
                birthdayYear?.let { year ->
                    BirthdaySheet(
                        year = year,
                        onDismiss = ::dismissBirthdaySheet,
                    )
                }
            }
        }
        viewModel.theme.observe(this) {
            when (it) {
                "light" -> { AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO) }
                "dark" -> { AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES) }
                else -> { AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM) }
            }
        }
        syncAppLanguage()
        suggestLanguageIfNeeded()
        openBirthDayDialog()
        requestInAppReview()
        syncShuttleServiceNotices()
        lifecycleScope.launch { inquiryService.syncPushToken() }
        pendingBackgroundLocationRequest =
            intent.getBooleanExtra(EXTRA_REQUEST_BACKGROUND_LOCATION, false) ||
                hasShuttleWidget()
        logLocationFlow("onCreate; pending=$pendingBackgroundLocationRequest widget=${hasShuttleWidget()} foreground=${hasLocationPermission()} background=${hasBackgroundLocationPermission()}")
    }

    override fun onDestroy() {
        AppNavigator.detach(this)
        navController = null
        super.onDestroy()
    }

    /**
     * The Compose NavHost applies a `hyuabot://` / `https://hyuabot.app` deep link from the launch intent
     * itself when its graph is set. Notification and debug intents are handled here. The configured
     * first tab is the NavHost start destination (see [configuredStartTab]).
     */
    private fun onNavControllerReady(controller: NavHostController, coldStart: Boolean) {
        if (navController === controller) return
        navController = controller
        // Hosted legacy Fragments resolve findNavController() by walking up to this view.
        Navigation.setViewNavController(window.decorView, controller)
        attachNavigator(controller)
        pendingIntent?.let { pending ->
            pendingIntent = null
            if (!handleInquiryNotificationIntent(pending) && !handleDebugDeepLinkOnce(pending)) controller.handleDeepLink(pending)
        }
        // Debug links are consumed once per intent (an Activity recreation, e.g. a night-mode switch, keeps the intent).
        (coldStart && handleInquiryNotificationIntent(intent)) || handleDebugDeepLinkOnce(intent)
    }

    private fun attachNavigator(controller: NavHostController) {
        AppNavigator.attach(
            activity = this,
            controller = controller,
            onDialogShown = { analyticsScreenDispatcher.onDestinationChanged(it) },
            onDialogGone = {
                // Back on the screen under the sheet: log it again, as the old dialog destination pop did.
                controller.currentBackStackEntry?.destination?.analyticsScreen()
                    ?.let(analyticsScreenDispatcher::onDestinationChanged)
            },
        )
    }

    /** 설정의 '첫 화면'에 해당하는 탭. 읽지 못하면(느리거나 실패) 셔틀. DataStore 한 번 읽는 짧은 시간만 막는다. */
    private fun configuredStartTab(): TopLevelTab = runCatching {
        runBlocking { withTimeoutOrNull(START_SCREEN_READ_TIMEOUT_MS) { viewModel.startScreen() } }
    }.getOrNull().let { screen ->
        when (screen) {
            StartScreen.BUS -> TopLevelTab.Bus
            StartScreen.SUBWAY -> TopLevelTab.Subway
            StartScreen.CAFETERIA -> TopLevelTab.Cafeteria
            else -> TopLevelTab.Shuttle
        }
    }

    /** Status bar icon brightness follows the colour behind it (see StatusBarStyle). */
    private fun applyStatusBarStyle(style: StatusBarStyle) {
        enableEdgeToEdge(
            statusBarStyle = when (style) {
                StatusBarStyle.Brand -> SystemBarStyle.dark(Color.TRANSPARENT)
                StatusBarStyle.Surface, StatusBarStyle.Transparent -> SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT)
            },
        )
    }

    override fun onPostResume() {
        super.onPostResume()
        analyticsScreenDispatcher.onResumed()
    }

    override fun onPause() {
        analyticsScreenDispatcher.onPaused()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        navController?.let(::attachNavigator)
        logLocationFlow("onResume; settingsOpened=$backgroundLocationSettingsOpened pending=$pendingBackgroundLocationRequest foreground=${hasLocationPermission()} background=${hasBackgroundLocationPermission()} deferred=$backgroundLocationDisclosureDeferredThisSession")
        if (backgroundLocationSettingsOpened) {
            backgroundLocationDisclosureDialog?.dismiss()
            backgroundLocationDisclosureDialog = null
            backgroundLocationSettingsOpened = false
            if (ActivityCompat.checkSelfPermission(this, ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                resetLocationDisclosureDeclineCount(BACKGROUND_LOCATION_DISCLOSURE_DECLINE_COUNT)
                refreshHyuabotWidgets(this)
            }
            return
        }
        handlePendingBackgroundLocationRequest()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean(BACKGROUND_LOCATION_SETTINGS_OPENED_STATE, backgroundLocationSettingsOpened)
        outState.putString(START_TAB_STATE, startTab.name)
        outState.putString(LAST_DESTINATION_STATE, lastDestinationRoute)
        super.onSaveInstanceState(outState)
    }

    private fun handlePendingBackgroundLocationRequest() {
        logLocationFlow("handlePending; pending=$pendingBackgroundLocationRequest foreground=${hasLocationPermission()} background=${hasBackgroundLocationPermission()} widget=${hasShuttleWidget()}")
        if (!pendingBackgroundLocationRequest) return
        if (hasLocationPermission()) {
            maybeRequestBackgroundLocation()
        } else {
            showForegroundLocationDisclosure()
        }
    }

    private fun syncAppLanguage() {
        val language = AppCompatDelegate.getApplicationLocales()[0]?.language
            ?: resources.configuration.locales[0].language
        val prefs = getSharedPreferences("pref", MODE_PRIVATE)
        val applied = prefs.getString(APPLIED_LANGUAGE_KEY, null)
        prefs.edit { putString(APPLIED_LANGUAGE_KEY, language) }
        if (applied != null && applied != language) {
            viewModel.clearLocalizedCaches { refreshHyuabotWidgets(this) }
        }
    }

    private fun suggestLanguageIfNeeded() {
        val prefs = getSharedPreferences("pref", MODE_PRIVATE)
        if (prefs.getBoolean("languageSuggestionShown", false)) return
        prefs.edit { putBoolean("languageSuggestionShown", true) }

        val systemLang = resources.configuration.locales[0].language
        if (systemLang != "ja" && systemLang != "zh") return

        val appLocales = AppCompatDelegate.getApplicationLocales()
        val appLang = appLocales.get(0)?.language

        if (appLang == "en") {
            val targetTag = if (systemLang == "ja") "ja-JP" else "zh-CN"
            val targetLangName = getString(if (systemLang == "ja") R.string.language_japanese else R.string.language_chinese)
            AlertDialog.Builder(this)
                .setTitle(getString(R.string.language_suggestion_title))
                .setMessage(getString(R.string.language_suggestion_message, targetLangName))
                .setPositiveButton(targetLangName) { _, _ ->
                    AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(targetTag))
                }
                .setNegativeButton(getString(R.string.language_suggestion_keep_english), null)
                .show()
                .applyGodoTypography()
        } else if (appLang != "ja" && appLang != "zh") {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
        }
    }

    private fun requestInAppReview() {
        lifecycleScope.launch {
            inAppReviewManager.maybeRequestReview(this@MainActivity)
        }
    }

    private fun syncShuttleServiceNotices() {
        lifecycleScope.launch {
            shuttleServiceNoticeScheduler.sync()
        }
    }

    private fun hasLocationPermission(): Boolean {
        return ActivityCompat.checkSelfPermission(this, ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ActivityCompat.checkSelfPermission(this, ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }

    private fun hasBackgroundLocationPermission(): Boolean {
        return ActivityCompat.checkSelfPermission(this, ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED
    }

    private fun hasShuttleWidget(): Boolean {
        val appWidgetManager = AppWidgetManager.getInstance(this)
        return ShuttleWidgetProvider.providerClasses.any { provider ->
            appWidgetManager.getAppWidgetIds(ComponentName(this, provider)).isNotEmpty()
        }
    }

    private fun maybeRequestBackgroundLocation() {
        if (backgroundLocationDisclosureDialog?.isShowing == true) {
            logLocationFlow("maybeBackground skipped; disclosure already showing")
            return
        }
        logLocationFlow("maybeBackground; pending=$pendingBackgroundLocationRequest background=${hasBackgroundLocationPermission()} widget=${hasShuttleWidget()} deferred=$backgroundLocationDisclosureDeferredThisSession")
        if (ActivityCompat.checkSelfPermission(this, ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            resetLocationDisclosureDeclineCount(BACKGROUND_LOCATION_DISCLOSURE_DECLINE_COUNT)
            return
        }
        if (!hasShuttleWidget()) {
            pendingBackgroundLocationRequest = false
            return
        }
        if (backgroundLocationDisclosureDeferredThisSession) {
            pendingBackgroundLocationRequest = false
            return
        }
        backgroundLocationDisclosureDialog = AlertDialog.Builder(this)
            .setTitle(getString(R.string.widget_shuttle_background_location_title))
            .setMessage(getString(R.string.widget_shuttle_background_location_message))
            .setPositiveButton(getString(R.string.widget_shuttle_background_location_allow)) { dialog, _ ->
                backgroundLocationDisclosureDialog?.dismiss()
                backgroundLocationDisclosureDialog = null
                pendingBackgroundLocationRequest = false
                backgroundLocationDisclosureDeferredThisSession = true
                logLocationFlow("background disclosure accepted; opening settings")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    backgroundLocationSettingsOpened = true
                    startActivity(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:$packageName"),
                        ),
                    )
                } else {
                    ActivityCompat.requestPermissions(
                        this,
                        arrayOf(ACCESS_BACKGROUND_LOCATION),
                        BACKGROUND_LOCATION_PERMISSION_REQUEST_CODE,
                    )
                }
            }
            .setNegativeButton(getString(R.string.widget_shuttle_background_location_later)) { dialog, _ ->
                dialog.dismiss()
                backgroundLocationDisclosureDialog = null
                pendingBackgroundLocationRequest = false
                backgroundLocationDisclosureDeferredThisSession = true
            }
            .show()
            .applyGodoTypography()
            .applyPermissionDialogButtonColors()
    }

    private fun showForegroundLocationDisclosure() {
        if (
            foregroundLocationDisclosureShown ||
            isFinishing ||
            isDestroyed ||
            !canShowForegroundLocationDisclosure()
        ) {
            pendingBackgroundLocationRequest = false
            return
        }
        foregroundLocationDisclosureShown = true
        AlertDialog.Builder(this)
            .setTitle(R.string.location_permission_disclosure_title)
            .setMessage(R.string.location_permission_disclosure_message)
            .setPositiveButton(R.string.location_permission_disclosure_allow) { dialog, _ ->
                dialog.dismiss()
                foregroundLocationPermissionLauncher.launch(
                    arrayOf(ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION)
                )
            }
            .setNegativeButton(R.string.location_permission_disclosure_later) { dialog, _ ->
                dialog.dismiss()
                pendingBackgroundLocationRequest = false
                deferForegroundLocationDisclosure()
            }
            .show()
            .applyGodoTypography()
            .applyPermissionDialogButtonColors()
    }

    fun requestForegroundLocationPermission(onGranted: () -> Unit) {
        if (hasLocationPermission()) {
            onGranted()
            return
        }
        foregroundLocationPermissionAction = onGranted
        showForegroundLocationDisclosure()
    }

    private fun recordLocationDisclosureDecline(key: String) {
        val count = locationDisclosurePreferences.getInt(key, 0)
        locationDisclosurePreferences.edit().putInt(key, count + 1).apply()
    }

    fun canShowForegroundLocationDisclosure(): Boolean {
        return !locationDisclosurePreferences.getBoolean(
            FOREGROUND_LOCATION_DISCLOSURE_DEFERRED,
            false,
        ) &&
            locationDisclosurePreferences.getInt(
                FOREGROUND_LOCATION_DISCLOSURE_DECLINE_COUNT,
                0,
            ) < MAX_LOCATION_DISCLOSURE_DECLINES
    }

    fun deferForegroundLocationDisclosure() {
        locationDisclosurePreferences.edit()
            .putBoolean(FOREGROUND_LOCATION_DISCLOSURE_DEFERRED, true)
            .apply()
        recordLocationDisclosureDecline(FOREGROUND_LOCATION_DISCLOSURE_DECLINE_COUNT)
    }

    private fun initializeLocationDisclosureSession() {
        if (locationDisclosureSessionInitialized) return
        locationDisclosurePreferences.edit()
            .remove(FOREGROUND_LOCATION_DISCLOSURE_DEFERRED)
            .remove(BACKGROUND_LOCATION_DISCLOSURE_DECLINE_COUNT)
            .apply()
        locationDisclosureSessionInitialized = true
    }

    private fun resetLocationDisclosureDeclineCount(key: String) {
        locationDisclosurePreferences.edit().putInt(key, 0).apply()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_REQUEST_BACKGROUND_LOCATION, false)) {
            pendingBackgroundLocationRequest = true
        }
        val controller = navController
        if (controller != null) {
            handleInquiryNotificationIntent(intent) || handleDebugDeepLink(intent) || controller.handleDeepLink(intent)
        } else {
            pendingIntent = intent
        }
        window.decorView.post(::handlePendingBackgroundLocationRequest)
    }

    private fun handleDebugDeepLinkOnce(intent: Intent): Boolean {
        if (intent.getBooleanExtra(EXTRA_DEBUG_LINK_HANDLED, false)) return false
        val handled = handleDebugDeepLink(intent)
        if (handled) intent.putExtra(EXTRA_DEBUG_LINK_HANDLED, true)
        return handled
    }

    private fun handleDebugDeepLink(intent: Intent): Boolean {
        val uri = DebugDeepLinkRouter.uriFrom(intent) ?: return false
        if (DebugDeepLinkRouter.navigate(uri)) return true

        val route = uri.pathSegments.firstOrNull()?.lowercase() ?: return true
        when (route) {
            "home-quick-settings" -> HomeQuickSettingsDialog.newInstance(
                showPresenceStatus = true,
                showBus50Transfer = true,
                showSubwayTransfer = true,
                subwayTransferDestination = HomeSubwayTransferDestination.SEOUL,
                showSeoulBusStop = true,
                seoulBusStop = BusSeoulTargetStop.GANGNAM,
            ).show(supportFragmentManager, "debug-home-quick-settings")

            "bus-quick-settings" -> BusQuickSettingsDialog.newInstance(
                showSecondaryEta = true,
                seoulTarget = BusSeoulTargetStop.GANGNAM,
            ).show(supportFragmentManager, "debug-bus-quick-settings")

            "shuttle-quick-settings" -> ShuttleQuickSettingsDialog.newInstance(
                showByDestination = true,
                showDepartureTime = false,
                showPresenceStatus = true,
                showBusTransfer = true,
                showSubwayTransfer = true,
                subwayDestination = HomeSubwayTransferDestination.SEOUL,
                alternativeMode = ShuttleAlternativeDisplayMode.AUTOMATIC,
            ).show(supportFragmentManager, "debug-shuttle-quick-settings")

            "shuttle-via" -> ShuttleViaSheetDialog().show(
                supportFragmentManager,
                "debug-shuttle-via",
            )

            "building-webview" -> BuildingWebViewSheet.newInstance(
                title = uri.getQueryParameter("title") ?: "Debug WebView",
                url = uri.getQueryParameter("url") ?: "https://hyuabot.app",
            ).show(supportFragmentManager, "debug-building-webview")

            else -> Unit
        }
        return true
    }

    private fun handleInquiryNotificationIntent(intent: Intent): Boolean {
        val open = InquiryPush.isInquiryLaunch(
            intent.getBooleanExtra(InquiryPush.EXTRA_OPEN_INQUIRY, false),
            intent.getStringExtra(InquiryPush.DATA_TYPE_KEY)
        )
        if (!open) return false
        intent.removeExtra(InquiryPush.EXTRA_OPEN_INQUIRY)
        intent.removeExtra(InquiryPush.DATA_TYPE_KEY)
        val controller = navController ?: return true
        // Reuse an Inquiry screen that is already on the back stack instead of stacking another.
        if (!controller.popBackStack<InquiryRoute>(inclusive = false)) {
            controller.navigate(InquiryRoute())
        }
        NotificationManagerCompat.from(this).cancel(InquiryPush.NOTIFICATION_ID)
        return true
    }


    override fun onDismiss(dialogInterface: DialogInterface?) {
        recreate()
    }

    /** Year to show the birthday sheet for; null = hidden. Compose reads it, so setting it shows the sheet. */
    private var birthdayYear by mutableStateOf<Int?>(null)

    private fun openBirthDayDialog() {
        val pref = getSharedPreferences("pref", MODE_PRIVATE)
        val lastOpenedYear = pref.getInt("birthDayOpened", 0)
        val now = ZonedDateTime.now(ZoneId.of("Asia/Seoul"))

        if (now.monthValue == 12 && now.dayOfMonth == 12 && lastOpenedYear != now.year) {
            birthdayYear = now.year
            AnalyticsManager.logScreen(AnalyticsScreen.BIRTHDAY)
        }
    }

    private fun dismissBirthdaySheet(doNotShowAgain: Boolean) {
        val year = birthdayYear ?: return
        if (doNotShowAgain) {
            AnalyticsManager.logSelect(AnalyticsItem.BIRTHDAY_DO_NOT_SHOW)
            getSharedPreferences("pref", MODE_PRIVATE).edit { putInt("birthDayOpened", year) }
        }
        AnalyticsManager.logSelect(AnalyticsItem.BIRTHDAY_DISMISS)
        birthdayYear = null
    }

    companion object {
        private const val APPLIED_LANGUAGE_KEY = "appliedLanguage"
        const val EXTRA_REQUEST_BACKGROUND_LOCATION = "request_background_location"
        private const val EXTRA_DEBUG_LINK_HANDLED = "debug_link_handled"
        private const val START_SCREEN_READ_TIMEOUT_MS = 500L
        private const val START_TAB_STATE = "start_tab"
        private const val LAST_DESTINATION_STATE = "last_destination"
        private const val BACKGROUND_LOCATION_SETTINGS_OPENED_STATE =
            "background_location_settings_opened"
        const val LOCATION_DISCLOSURE_PREFERENCES = "location_disclosure"
        const val FOREGROUND_LOCATION_DISCLOSURE_DECLINE_COUNT = "foreground_decline_count"
        const val FOREGROUND_LOCATION_DISCLOSURE_DEFERRED = "foreground_deferred"
        const val BACKGROUND_LOCATION_DISCLOSURE_DECLINE_COUNT = "background_decline_count"
        const val MAX_LOCATION_DISCLOSURE_DECLINES = 3
        private var locationDisclosureSessionInitialized = false
        private const val BACKGROUND_LOCATION_PERMISSION_REQUEST_CODE = 2
    }
}
