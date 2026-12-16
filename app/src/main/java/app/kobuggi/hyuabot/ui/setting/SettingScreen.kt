package app.kobuggi.hyuabot.ui.setting

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.service.preferences.StartScreen
import app.kobuggi.hyuabot.ui.common.compose.HyuabotIcons
import app.kobuggi.hyuabot.ui.common.compose.LocalHyuabotColors
import app.kobuggi.hyuabot.ui.common.compose.SectionHeading
import app.kobuggi.hyuabot.ui.common.compose.SettingsScaffold

data class SettingState(
    val campusID: Int,
    val theme: String?,
    val startScreen: String,
    val languageName: String,
    val analytics: Boolean,
    val versionName: String,
    /** Android 13+ 는 시스템 앱 언어 화면으로 보낸다. */
    val systemLanguageSettings: Boolean,
)

data class SettingActions(
    val onBack: () -> Unit,
    val onCampus: (Int) -> Unit,
    val onTheme: (String?) -> Unit,
    val onStartScreen: (String) -> Unit,
    val onLanguage: () -> Unit,
    val onAnalytics: (Boolean) -> Unit,
    val onPrivacy: () -> Unit,
    val onHelp: () -> Unit,
    val onResetCoachmarks: () -> Unit,
    val onLicenses: () -> Unit,
    val onVersionLongPress: () -> Unit,
)

/** 글꼴 배율이 이 값 이상이면 캠퍼스 카드를 한 열로 쌓는다. */
private const val STACK_FONT_SCALE = 1.3f

@Composable
fun SettingScreen(state: SettingState, actions: SettingActions) {
    var themeDialog by rememberSaveable { mutableStateOf(false) }
    SettingsScaffold(
        title = stringResource(R.string.setting_title),
        onBack = actions.onBack,
        backDescription = stringResource(R.string.setting_back_to_campus),
    ) { inner ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
                .verticalScroll(rememberScrollState()),
        ) {
            SectionHeading(stringResource(R.string.setting_campus_label))
            CampusChoices(state.campusID, actions.onCampus)

            SectionHeading(stringResource(R.string.setting_section_display))
            SettingsCard {
                ThemeRow(state.theme, onClick = { themeDialog = true })
                StartScreenRow(state.startScreen, actions.onStartScreen)
                LanguageRow(state.languageName, state.systemLanguageSettings, actions.onLanguage)
            }

            SectionHeading(stringResource(R.string.setting_section_privacy))
            SettingsCard {
                AnalyticsRow(state.analytics, actions.onAnalytics)
                LinkRow(HyuabotIcons.VerifiedUser, stringResource(R.string.privacy_policy), actions.onPrivacy)
            }

            SectionHeading(stringResource(R.string.setting_section_help))
            SettingsCard {
                LinkRow(HyuabotIcons.Help, stringResource(R.string.help), actions.onHelp, first = true)
                ResetCoachmarkRow(actions.onResetCoachmarks)
                SettingRow(
                    icon = HyuabotIcons.Description,
                    first = false,
                    modifier = Modifier.clickable(role = Role.Button, onClick = actions.onLicenses),
                ) { RowTitle(stringResource(R.string.open_source_licenses)) }
            }

            AppInfoFooter(state.versionName, actions.onVersionLongPress)
        }
    }
    if (themeDialog) {
        ThemeDialog(
            current = state.theme,
            onSelect = { themeDialog = false; actions.onTheme(it) },
            onDismiss = { themeDialog = false },
        )
    }
}

@Composable
private fun RowScope.RowTitle(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
}

/** 서울 · ERICA 카드 2장 (한 줄 라디오 그룹). 글꼴이 크면 한 열. */
@Composable
private fun CampusChoices(campusID: Int, onCampus: (Int) -> Unit) {
    val stacked = LocalDensity.current.fontScale >= STACK_FONT_SCALE
    val seoul: @Composable (Modifier) -> Unit = { m ->
        CampusChoiceCard(stringResource(R.string.campus_seoul), selected = campusID == 1, onClick = { onCampus(1) }, modifier = m)
    }
    val erica: @Composable (Modifier) -> Unit = { m ->
        CampusChoiceCard(stringResource(R.string.campus_erica), selected = campusID == 2, onClick = { onCampus(2) }, modifier = m)
    }
    if (stacked) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth().selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            seoul(Modifier.fillMaxWidth())
            erica(Modifier.fillMaxWidth())
        }
    } else {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth().height(IntrinsicSize.Max).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            seoul(Modifier.weight(1f).fillMaxHeight())
            erica(Modifier.weight(1f).fillMaxHeight())
        }
    }
}

/** 캠퍼스 카드: r16 · 패딩 16 · 최소 104. 선택 = brandTint + 안쪽 2 brand 테두리. */
@Composable
private fun CampusChoiceCard(name: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    // 선택 여부는 RadioButton 역할이 읽어 주므로 미선택 카드는 이름만 둔다('선택, 선택 안 됨'처럼 겹쳐 읽히지 않게).
    val description = if (selected) stringResource(R.string.setting_campus_selected_description, name) else name
    Column(
        modifier = modifier
            .heightIn(min = 104.dp)
            .clip(shape)
            .background(if (selected) LocalHyuabotColors.current.brandTint else scheme.surfaceContainerLow)
            .then(if (selected) Modifier.border(2.dp, scheme.primary, shape) else Modifier)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = description }
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Icon(HyuabotIcons.School, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(24.dp))
            RadioMark(selected)
        }
        Spacer(Modifier.height(12.dp))
        Text(name, style = MaterialTheme.typography.titleMedium)
    }
}

private val themeOptions = listOf<Pair<String?, Int>>(
    null to R.string.theme_system,
    "light" to R.string.theme_light,
    "dark" to R.string.theme_dark,
)

@Composable
private fun ThemeRow(theme: String?, onClick: () -> Unit) {
    val current = stringResource(themeOptions.firstOrNull { it.first == theme }?.second ?: R.string.theme_system)
    val title = stringResource(R.string.theme_settings)
    SettingRow(
        icon = HyuabotIcons.Contrast,
        first = true,
        tall = true,
        modifier = Modifier
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {
                contentDescription = "$title, $current"
                stateDescription = current
            },
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(current, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** 테마 대화상자: 폭 = 화면 − 40·2 · r28 · popup · 고르면 바로 적용하고 닫힘. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ThemeDialog(current: String?, onSelect: (String?) -> Unit, onDismiss: () -> Unit) {
    BasicAlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.padding(horizontal = 40.dp).widthIn(max = 560.dp).fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = LocalHyuabotColors.current.popup,
            tonalElevation = 0.dp,
            shadowElevation = 6.dp,
        ) {
            Column(modifier = Modifier.padding(vertical = 24.dp)) {
                Text(
                    stringResource(R.string.theme_settings),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 16.dp),
                )
                Column(modifier = Modifier.selectableGroup()) {
                    themeOptions.forEach { (value, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .selectable(selected = value == current, role = Role.RadioButton, onClick = { onSelect(value) })
                                .padding(horizontal = 24.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            RadioMark(value == current)
                            Text(
                                stringResource(label),
                                style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 24.sp),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 8.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.heightIn(min = 40.dp),
                        shape = RoundedCornerShape(20.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                    ) {
                        Text(stringResource(R.string.setting_cancel), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

private val startScreenOptions = listOf(
    StartScreen.SHUTTLE to R.string.shuttle_bus,
    StartScreen.BUS to R.string.tabbar_bus,
    StartScreen.SUBWAY to R.string.subway,
    StartScreen.CAFETERIA to R.string.cafeteria,
)

/** 첫 화면 행 + 행에 붙는 메뉴(폭 200 · r4 · 오른쪽 16 · 아래 12). */
@Composable
private fun StartScreenRow(current: String, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    var rowWidth by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val scheme = MaterialTheme.colorScheme
    val currentLabel = stringResource(startScreenOptions.firstOrNull { it.first == current }?.second ?: R.string.shuttle_bus)
    val title = stringResource(R.string.setting_start_screen)
    Box(modifier = Modifier.onSizeChanged { rowWidth = it.width }) {
        SettingRow(
            icon = HyuabotIcons.Home,
            first = false,
            modifier = Modifier
                .clickable(role = Role.Button, onClick = { expanded = true })
                .semantics(mergeDescendants = true) {
                    contentDescription = "$title, $currentLabel"
                    stateDescription = currentLabel
                },
        ) {
            RowTitle(title)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(currentLabel, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant)
                Icon(HyuabotIcons.ArrowDropDown, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.widthIn(min = 200.dp, max = 200.dp),
            offset = DpOffset(x = with(density) { rowWidth.toDp() } - 16.dp - 200.dp, y = 12.dp),
            shape = RoundedCornerShape(4.dp),
            containerColor = LocalHyuabotColors.current.popup,
            tonalElevation = 0.dp,
            shadowElevation = 3.dp,
        ) {
            Column(Modifier.selectableGroup()) {
                startScreenOptions.forEach { (key, label) ->
                    val selected = key == current
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .selectable(selected = selected, role = Role.RadioButton, onClick = { expanded = false; onSelect(key) })
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                            if (selected) Icon(HyuabotIcons.Check, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(20.dp))
                        }
                        Text(stringResource(label), style = MaterialTheme.typography.bodyLarge, color = scheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun LanguageRow(languageName: String, system: Boolean, onClick: () -> Unit) {
    val title = stringResource(R.string.language_settings)
    val hint = stringResource(R.string.setting_open_in_system)
    SettingRow(
        icon = HyuabotIcons.Language,
        first = false,
        modifier = Modifier
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = if (system) "$title, $languageName, $hint" else "$title, $languageName" },
    ) {
        RowTitle(title)
        Text(languageName, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (system) ExternalMark()
    }
}

@Composable
private fun AnalyticsRow(checked: Boolean, onChange: (Boolean) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    SettingRow(
        icon = HyuabotIcons.BarChart,
        first = true,
        tall = true,
        modifier = Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(R.string.analytics_settings), style = MaterialTheme.typography.bodyLarge)
            Text(stringResource(R.string.setting_analytics_summary), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            thumbContent = if (checked) {
                { Icon(HyuabotIcons.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
            } else {
                null
            },
            colors = SwitchDefaults.colors(
                checkedTrackColor = scheme.primary,
                checkedThumbColor = scheme.onPrimary,
                checkedIconColor = scheme.primary,
                checkedBorderColor = scheme.primary,
                uncheckedTrackColor = scheme.surfaceContainerHighest,
                uncheckedThumbColor = scheme.outline,
                uncheckedBorderColor = scheme.outline,
            ),
        )
    }
}

@Composable
private fun LinkRow(icon: ImageVector, title: String, onClick: () -> Unit, first: Boolean = false) {
    val hint = stringResource(R.string.setting_open_in_browser)
    SettingRow(
        icon = icon,
        first = first,
        modifier = Modifier
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = "$title, $hint" },
    ) {
        RowTitle(title)
        ExternalMark()
    }
}

@Composable
private fun ResetCoachmarkRow(onClick: () -> Unit) {
    SettingRow(
        icon = HyuabotIcons.StarShine,
        first = false,
        modifier = Modifier.clickable(role = Role.Button, onClick = onClick),
    ) {
        RowTitle(stringResource(R.string.coachmark_reset_settings))
        Text(
            stringResource(R.string.setting_coachmark_reset_action),
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppInfoFooter(version: String, onLongPress: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 20.dp, end = 20.dp, top = 32.dp, bottom = 40.dp)
            .combinedClickable(onClick = {}, onLongClick = onLongPress),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleSmall)
        Text(
            stringResource(R.string.setting_version_format, version),
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            stringResource(R.string.setting_developer_footer),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
