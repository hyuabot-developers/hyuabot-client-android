package app.kobuggi.hyuabot.ui.setting

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.annotation.RequiresApi
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.kobuggi.hyuabot.BuildConfig
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.service.preferences.UserPreferencesRepository
import app.kobuggi.hyuabot.ui.common.coachmark.CoachmarkEntryPoint
import app.kobuggi.hyuabot.ui.common.coachmark.Coachmarks
import app.kobuggi.hyuabot.ui.common.openCustomTab
import app.kobuggi.hyuabot.util.AnalyticsContentType
import app.kobuggi.hyuabot.util.AnalyticsItem
import app.kobuggi.hyuabot.util.AnalyticsManager
import app.kobuggi.hyuabot.util.CrashlyticsManager
import app.kobuggi.hyuabot.widget.refreshHyuabotWidgets
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val SNACKBAR_MILLIS = 2400L

@Composable
fun SettingDestination(
    onBack: () -> Unit,
    onOpenLicenses: () -> Unit,
    viewModel: SettingViewModel = hiltViewModel(),
    userPreferencesRepository: UserPreferencesRepository = settingPreferencesRepository(),
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val campusID by viewModel.campusID.collectAsStateWithLifecycle()
    val theme by viewModel.theme.collectAsStateWithLifecycle()
    val startScreen by viewModel.startScreen.collectAsStateWithLifecycle()
    val analytics by viewModel.analyticsConsent.collectAsStateWithLifecycle()
    val languageCode = currentLanguageCode(context)
    var showSheet by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val systemLanguage = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    val resetSnack = stringResource(R.string.coachmark_reset_complete)
    val latestOnBack by rememberUpdatedState(onBack)
    val latestOnOpenLicenses by rememberUpdatedState(onOpenLicenses)

    val state = SettingState(
        campusID = campusID,
        theme = theme,
        startScreen = startScreen,
        languageName = stringResource(AppLanguage.entries.firstOrNull { it.code == languageCode }?.localized ?: R.string.language_korean),
        analytics = analytics,
        versionName = BuildConfig.VERSION_NAME,
        systemLanguageSettings = systemLanguage,
    )
    val actions = SettingActions(
        onBack = { latestOnBack() },
        onCampus = { id ->
            if (id != campusID) {
                log("campus")
                AnalyticsManager.logSelect(AnalyticsItem.SETTING_SELECT_CAMPUS, type = AnalyticsContentType.MENU, name = if (id == 1) "seoul" else "erica")
                viewModel.setCampusID(id)
                refreshHyuabotWidgets(context)
                val name = resources.getString(if (id == 1) R.string.campus_seoul else R.string.campus_erica)
                scope.launch { snackbar.showBrief(resources.getString(R.string.setting_campus_changed_format, name)) }
            }
        },
        onTheme = { value ->
            AnalyticsManager.logSelect(AnalyticsItem.SETTING_SELECT_THEME, type = AnalyticsContentType.MENU, name = value ?: "system")
            viewModel.setTheme(value)
        },
        onStartScreen = { viewModel.setStartScreen(it) },
        onLanguage = {
            log("language")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) openSystemLanguageSettings(context) else showSheet = true
        },
        onAnalytics = { enabled ->
            viewModel.setAnalyticsConsent(enabled)
            AnalyticsManager.setCollectionEnabled(enabled)
            CrashlyticsManager.setCollectionEnabled(enabled)
        },
        onPrivacy = { log("privacy_policy"); context.openCustomTab(resources.getString(R.string.privacy_policy_url)) },
        onHelp = { log("help"); context.openCustomTab(helpUrl(context)) },
        onResetCoachmarks = {
            scope.launch {
                Coachmarks.USER_VISIBLE_KEYS.forEach { userPreferencesRepository.resetCoachmark(it) }
                snackbar.showBrief(resetSnack)
            }
        },
        onLicenses = { log("open_source_licenses"); latestOnOpenLicenses() },
        onVersionLongPress = {
            scope.launch {
                userPreferencesRepository.resetCoachmark(Coachmarks.SHUTTLE_REALTIME_UPDATES)
                Toast.makeText(context, R.string.coachmark_shuttle_realtime_updates_reset, Toast.LENGTH_SHORT).show()
            }
        },
    )
    Box {
        SettingScreen(state, actions)
        SnackbarHost(
            snackbar,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 40.dp),
        )
        if (showSheet) {
            LanguageSheet(
                currentCode = languageCode,
                onSelect = { language ->
                    AnalyticsManager.logSelect(AnalyticsItem.SETTING_SELECT_LANGUAGE, type = AnalyticsContentType.MENU, name = language.analyticsName)
                    showSheet = false
                    applyLanguage(context, viewModel, language)
                },
                onDismiss = { showSheet = false },
            )
        }
    }
}

@Composable
private fun settingPreferencesRepository(): UserPreferencesRepository {
    val context = LocalContext.current
    return remember(context) {
        EntryPointAccessors.fromApplication(context.applicationContext, CoachmarkEntryPoint::class.java).userPreferencesRepository()
    }
}

private fun log(name: String) =
    AnalyticsManager.logSelect(AnalyticsItem.SETTING_SELECT_ROW, type = AnalyticsContentType.LIST_ITEM, name = name)

private fun currentLanguageCode(context: Context): String =
    AppCompatDelegate.getApplicationLocales()[0]?.language ?: context.resources.configuration.locales[0].language

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun applyLanguage(context: Context, viewModel: SettingViewModel, language: AppLanguage) {
    val host = context.findActivity()
    viewModel.clearLocalizedCaches {
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(language.tag))
        refreshHyuabotWidgets(context)
        host?.recreate()
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun openSystemLanguageSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_LOCALE_SETTINGS, Uri.fromParts("package", context.packageName, null))
    runCatching { context.startActivity(intent) }
}

private fun helpUrl(context: Context): String {
    val docsLocalePath = when (currentLanguageCode(context)) {
        "en" -> "en/"
        "ja" -> "ja/"
        "zh" -> "zh-Hans/"
        else -> ""
    }
    return "${context.getString(R.string.docs_site_base_url)}/$docsLocalePath" + "docs/android"
}

/** 보드의 2.4초 토스트: Short(약 4초)보다 짧게 보였다가 사라진다. */
private suspend fun SnackbarHostState.showBrief(message: String) = coroutineScope {
    currentSnackbarData?.dismiss()
    val shown = launch { showSnackbar(message, duration = SnackbarDuration.Indefinite) }
    delay(SNACKBAR_MILLIS)
    shown.cancel()
}
