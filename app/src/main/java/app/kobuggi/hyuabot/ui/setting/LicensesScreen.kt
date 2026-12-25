package app.kobuggi.hyuabot.ui.setting

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.ui.common.compose.HyuabotIcons
import app.kobuggi.hyuabot.ui.common.compose.bodyMediumLarge
import androidx.compose.ui.res.colorResource
import app.kobuggi.hyuabot.ui.common.compose.sectionHeaderStyle
import app.kobuggi.hyuabot.ui.common.compose.LocalHyuabotColors
import app.kobuggi.hyuabot.ui.common.compose.SectionHeading
import app.kobuggi.hyuabot.ui.common.compose.SettingsScaffold
import app.kobuggi.hyuabot.ui.common.openCustomTab

private const val STACK_FONT_SCALE = 1.3f

@Composable
fun LicensesScreen(
    libraries: List<LibraryLicense>,
    query: String,
    onQuery: (String) -> Unit,
    listState: LazyListState,
    onBack: () -> Unit,
    onOpen: (LibraryLicense) -> Unit,
) {
    val groups = remember(libraries, query) { groupLicenses(libraries, query) }
    val twoLines = LocalDensity.current.fontScale >= STACK_FONT_SCALE
    val otherGroup = stringResource(R.string.licenses_group_other)
    SettingsScaffold(
        title = stringResource(R.string.open_source_licenses),
        onBack = onBack,
        backDescription = stringResource(R.string.licenses_back_to_settings),
    ) { inner ->
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize().padding(inner)) {
            item(key = "search") { LicenseSearchField(query, onQuery) }
            item(key = "intro") {
                Text(
                    pluralStringResource(R.plurals.licenses_intro, libraries.size, libraries.size),
                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp),
                )
            }
            if (groups.isEmpty()) {
                item(key = "empty") { NoResults(query.trim(), onClear = { onQuery("") }) }
            }
            groups.forEach { group ->
                val groupName = if (group.kind == LicenseKind.Terms) otherGroup else group.kind.title
                item(key = "header-${group.kind.name}") { LicenseGroupHeader(groupName, group.libraries.size) }
                items(group.libraries, key = { it.name }) { library ->
                    LicenseRow(library, groupName, first = library == group.libraries.first(), twoLines = twoLines, onClick = { onOpen(library) })
                }
            }
            item(key = "end") { Spacer(Modifier.imePadding().navigationBarsPadding().height(40.dp)) }
        }
    }
}

/** 검색 막대 모양의 인라인 필터: 56 · r28 · surfaceContainerHigh · 돋보기 24 + 12 + 입력 16. */
@Composable
private fun LicenseSearchField(query: String, onQuery: (String) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    val placeholder = stringResource(R.string.licenses_search)
    Row(
        modifier = Modifier
            .padding(start = 20.dp, end = 20.dp, top = 16.dp)
            .fillMaxWidth()
            .height(56.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(scheme.surfaceContainerHigh)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(HyuabotIcons.Search, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(24.dp))
        BasicTextField(
            value = query,
            onValueChange = onQuery,
            modifier = Modifier.weight(1f).semantics { contentDescription = placeholder },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface),
            cursorBrush = SolidColor(scheme.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant, maxLines = 1)
                    }
                    inner()
                }
            },
        )
    }
}

@Composable
private fun LicenseGroupHeader(name: String, count: Int) {
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    val bold = sectionHeaderStyle()
    Column(modifier = Modifier.padding(top = 16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(name, style = bold, color = secondary, modifier = Modifier.weight(1f).semantics { heading() })
            Text(
                stringResource(R.string.licenses_group_count, count),
                style = bold.copy(fontFeatureSettings = "tnum", letterSpacing = 0.em),
                color = secondary,
            )
        }
        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** 행: 최소 56 · 위아래 8 · 앞뒤 20 · 이름 16/20 B + 버전 13/18. 구분선은 글자와 같게 앞뒤 20을 띄운다(문의·통학버스 목록과 같음). */
@Composable
private fun LicenseRow(library: LibraryLicense, groupName: String, first: Boolean, twoLines: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val description = stringResource(R.string.licenses_row_description, library.name, library.version, groupName)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = description },
    ) {
        if (!first) HorizontalDivider(modifier = Modifier.padding(horizontal = 20.dp), thickness = 1.dp, color = scheme.outlineVariant)
        Column(
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        ) {
            Text(
                library.name,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                maxLines = if (twoLines) 2 else 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "v${library.version}",
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** 검색 결과 없음: 위 72 · 좌우 40 · 돋보기 48(1.5) · 제목 17/22 B · 설명 15/20 · '검색어 지우기'. */
@Composable
private fun NoResults(query: String, onClear: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 40.dp, end = 40.dp, top = 72.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            HyuabotIcons.Search,
            contentDescription = null,
            tint = LocalHyuabotColors.current.iconTertiary,
            modifier = Modifier.size(48.dp).clearAndSetSemantics {},
        )
        Text(
            stringResource(R.string.licenses_no_results),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp),
        )
        Text(
            stringResource(R.string.licenses_no_results_query, query),
            style = MaterialTheme.typography.bodyMediumLarge,
            color = scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        OutlinedButton(
            onClick = onClear,
            modifier = Modifier.padding(top = 4.dp).heightIn(min = 40.dp),
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, scheme.outline),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 24.dp),
        ) {
            Text(stringResource(R.string.licenses_clear_query), style = MaterialTheme.typography.labelLarge, color = scheme.primary)
        }
    }
}

@Composable
fun LicenseDetailScreen(library: LibraryLicense, onBack: () -> Unit) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val text = remember(library) { LicenseCatalog.text(library) }
    val source = remember(library) { displaySource(library.url) }
    SettingsScaffold(
        title = library.name,
        onBack = onBack,
        backDescription = stringResource(R.string.licenses_back),
    ) { inner ->
        Column(modifier = Modifier.fillMaxSize().padding(inner).verticalScroll(rememberScrollState())) {
            if (source != null) {
                val description = stringResource(R.string.licenses_source_description, source, library.version)
                Column(modifier = Modifier.padding(top = 16.dp)) {
                    HorizontalDivider(thickness = 1.dp, color = scheme.outlineVariant)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .clickable(role = Role.Button, onClick = { context.openCustomTab(library.url) })
                            .semantics(mergeDescendants = true) { contentDescription = description }
                            .padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        IconTile(HyuabotIcons.Link)
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                source,
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                stringResource(R.string.licenses_source_subtitle, library.version, library.kind.title),
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = scheme.onSurfaceVariant,
                            )
                        }
                        ExternalMark()
                    }
                    HorizontalDivider(thickness = 1.dp, color = scheme.outlineVariant)
                }
            }
            if (text != null) {
                // 라이선스 종류는 보이는 제목 대신 소스 행 부제에 보인다.
                SectionHeading(stringResource(R.string.licenses_full_text_header, library.kind.title))
                val body = colorResource(R.color.md_license_text)
                Box(
                    modifier = Modifier
                        .padding(start = 20.dp, end = 20.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(scheme.surfaceContainerLow)
                        .padding(16.dp),
                ) {
                    SelectionContainer {
                        Text(text, style = MaterialTheme.typography.bodySmall.copy(lineHeight = 20.sp), color = body)
                    }
                }
            }
            Spacer(Modifier.navigationBarsPadding().height(40.dp))
        }
    }
}
