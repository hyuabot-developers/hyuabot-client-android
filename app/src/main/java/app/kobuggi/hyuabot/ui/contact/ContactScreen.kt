package app.kobuggi.hyuabot.ui.contact

import android.os.Build
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogWindowProvider
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.ui.common.compose.LocalHyuabotColors
import app.kobuggi.hyuabot.ui.common.compose.ReportBarCollapsed
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class ContactActions(
    val onBack: () -> Unit,
    val onQuery: (String) -> Unit,
    val onDepartment: (String?) -> Unit,
    /** 검색어와 부서 필터를 모두 해제한다. */
    val onReset: () -> Unit,
    /** 행을 눌렀을 때(분석 기록). 전화 확인 창은 화면이 연다. */
    val onSelect: (ContactEntry) -> Unit,
    val onDial: (ContactEntry) -> Unit,
    val onCopy: (ContactEntry) -> Unit,
    val onShare: (ContactEntry) -> Unit,
    /** 처음 내려받기가 실패해 보여 줄 목록이 없을 때만 쓴다. */
    val onRetry: () -> Unit = {},
)

/** 연락처 화면이 쓰는 보드 수치 (dp). */
private object ContactDimens {
    val BarHeight = 64.dp
    val TitleHeight = 36.dp
    val Gutter = 20.dp
    val SearchHeight = 56.dp
    val ChipRow = 44.dp
    val ChipHeight = 32.dp
    val RowMin = 64.dp
    val Circle = 44.dp
    val Touch = 48.dp
    const val ToastMillis = 2400L
}

private val ChipStyle = TextStyle(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold)

@Composable
fun ContactScreen(state: ContactUiState, actions: ContactActions) {
    val scheme = MaterialTheme.colorScheme
    var dialEntry by remember { mutableStateOf<ContactEntry?>(null) }
    // 검색창 글자는 화면이 들고 있다. 바깥(ViewModel)으로는 알리기만 하고, 값을 되돌려 받아 덮어쓰지 않는다
    // (되돌려 받으면 빠르게 입력할 때 늦게 도착한 이전 값이 글자를 지우고 한글 조합 중 커서가 튄다).
    val searchText = rememberTextFieldState(state.query)
    val currentOnQuery by rememberUpdatedState(actions.onQuery)
    LaunchedEffect(searchText) {
        snapshotFlow { searchText.text.toString() }.collect { currentOnQuery(it) }
    }
    val resetFilters = {
        searchText.clearText()
        actions.onReset()
    }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val copiedMessage = stringResource(R.string.contact_phone_copied)
    val listState = rememberLazyListState()
    val titleHeight = with(LocalDensity.current) { ContactDimens.TitleHeight.roundToPx() }
    // 큰 제목이 바 밑으로 완전히 들어가면 접힌 바(surfaceContainer + 왼쪽 제목)로 바뀐다.
    val collapsed by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset >= titleHeight }
    }
    ReportBarCollapsed(collapsed)
    val copy: (ContactEntry) -> Unit = { entry ->
        actions.onCopy(entry)
        // Android 13+ 는 시스템이 클립보드 알림을 직접 보여 줘서 겹치지 않게 뺀다.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            scope.launch {
                val hide = launch {
                    delay(ContactDimens.ToastMillis)
                    snackbar.currentSnackbarData?.dismiss()
                }
                snackbar.showSnackbar(copiedMessage, duration = SnackbarDuration.Indefinite)
                hide.cancel()
            }
        }
    }
    val busy = state.sync is ContactSync.Checking || state.sync is ContactSync.Downloading
    val navigationBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Box(modifier = Modifier.fillMaxSize().background(scheme.surface)) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 40.dp + navigationBar),
        ) {
            item(key = "bar-space") { Box(Modifier.height(ContactDimens.BarHeight)) }
            item(key = "title") {
                Text(
                    stringResource(R.string.campus_contact_title),
                    style = MaterialTheme.typography.headlineLarge,
                    color = scheme.onSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = ContactDimens.Gutter)
                        .semantics { heading() },
                )
            }
            item(key = "search") { ContactSearchField(searchText, resetFilters) }
            item(key = "chips") { DepartmentChips(state, actions.onDepartment) }
            if (busy) item(key = "status") { StatusLine(state.sync) }
            when {
                state.sections.isNotEmpty() -> {
                    state.sections.forEachIndexed { sectionIndex, section ->
                        item(key = "dep-${section.department ?: ""}") {
                            SectionHeader(section, first = sectionIndex == 0)
                        }
                        itemsIndexed(section.rows, key = { _, row -> row.entry.id }) { index, row ->
                            ContactRowItem(
                                row = row,
                                department = section.department,
                                first = index == 0,
                                onClick = {
                                    actions.onSelect(row.entry)
                                    dialEntry = row.entry
                                },
                                onCall = {
                                    actions.onSelect(row.entry)
                                    dialEntry = row.entry
                                },
                                onCopy = { copy(row.entry) },
                                onShare = { actions.onShare(row.entry) },
                            )
                        }
                    }
                    if (!state.filtering && !busy) {
                        item(key = "footer") {
                            Text(
                                stringResource(R.string.contact_footer_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().padding(start = ContactDimens.Gutter, end = ContactDimens.Gutter, top = 24.dp),
                            )
                        }
                    }
                }
                busy && !state.hasEntries -> item(key = "skeleton") { ContactSkeleton() }
                state.filtering -> item(key = "empty") { ContactEmpty(state, resetFilters) }
                // 스펙은 오류 화면을 두지 않지만, 처음 실행이 오프라인이면 빈 화면에 갇히므로 다시 시도만 둔다.
                state.sync is ContactSync.Failed -> item(key = "failed") { ContactLoadFailed(actions.onRetry) }
            }
        }
        ContactTopBar(collapsed = collapsed, onBack = actions.onBack, modifier = Modifier.align(Alignment.TopStart))
        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 16.dp, end = 16.dp, bottom = 40.dp + navigationBar),
        ) { data ->
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = scheme.inverseSurface,
                contentColor = scheme.inverseOnSurface,
                shadowElevation = 3.dp,
                modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
            ) {
                Text(
                    data.visuals.message,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.heightIn(min = ContactDimens.Touch).padding(horizontal = 16.dp, vertical = 14.dp),
                )
            }
        }
        dialEntry?.let { entry ->
            ContactCallDialog(
                phone = entry.phone,
                onDismiss = { dialEntry = null },
                onConfirm = {
                    dialEntry = null
                    actions.onDial(entry)
                },
            )
        }
    }
}

/** 상태 표시줄 아래 바 (높이 64 · 왼쪽 4 · 오른쪽 20). 위에서는 bg, 접히면 surfaceContainer + 왼쪽 22/28 제목. */
@Composable
private fun ContactTopBar(collapsed: Boolean, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val background by animateColorAsState(if (collapsed) scheme.surfaceContainer else scheme.surface, tween(150), label = "barColor")
    Row(
        modifier = modifier
            .semantics { isTraversalGroup = true; traversalIndex = -1f }
            .fillMaxWidth()
            .background(background)
            .height(ContactDimens.BarHeight)
            .padding(start = 4.dp, end = ContactDimens.Gutter),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(ContactDimens.Touch)) {
            Icon(ContactIcons.Back, contentDescription = stringResource(R.string.contact_back), tint = scheme.onSurface, modifier = Modifier.size(24.dp))
        }
        if (collapsed) {
            Text(
                stringResource(R.string.campus_contact_title),
                style = MaterialTheme.typography.titleLarge,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
        }
    }
}

/** SearchBar 모양 입력 (높이 56 · r28 · 왼쪽 16 / 오른쪽 4 · 아이콘 24 + 간격 12 · 위 16 · 좌우 20). */
@Composable
private fun ContactSearchField(text: TextFieldState, onReset: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    val label = stringResource(R.string.contact_search_label)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = ContactDimens.Gutter, end = ContactDimens.Gutter, top = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .height(ContactDimens.SearchHeight)
                .clip(RoundedCornerShape(28.dp))
                .background(scheme.surfaceContainerHigh)
                .padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(ContactIcons.Search, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(24.dp))
            BasicTextField(
                state = text,
                modifier = Modifier.weight(1f).semantics { contentDescription = label },
                lineLimits = TextFieldLineLimits.SingleLine,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface),
                cursorBrush = SolidColor(scheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                onKeyboardAction = KeyboardActionHandler { focus.clearFocus() },
                decorator = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (text.text.isEmpty()) {
                            Text(
                                stringResource(R.string.contact_search_guide),
                                style = MaterialTheme.typography.bodyLarge,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        inner()
                    }
                },
            )
            if (text.text.isNotEmpty()) {
                IconButton(onClick = { text.clearText() }, modifier = Modifier.size(ContactDimens.Touch)) {
                    Icon(
                        ContactIcons.Close,
                        contentDescription = stringResource(R.string.contact_search_clear),
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
        if (text.text.isNotEmpty()) {
            // 보이는 높이 44, 터치 48 (minimumInteractiveComponentSize).
            Text(
                stringResource(R.string.contact_search_cancel),
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                color = scheme.primary,
                maxLines = 1,
                modifier = Modifier
                    .clickable(role = Role.Button, onClick = onReset)
                    .minimumInteractiveComponentSize(),
            )
        }
    }
}

private const val ALL_KEY = "\u0000all"

/** 부서 칩 줄 (줄 44 · 칩 32 · r8 · 좌우 16 · 간격 8 · 위 8 · 좌우 20). 선택 칩은 체크 없이 색만 바뀐다. */
@Composable
private fun DepartmentChips(state: ContactUiState, onDepartment: (String?) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val groupLabel = stringResource(R.string.contact_filter_group)
    val items: List<String?> = listOf(null) + state.departments
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides ContactDimens.ChipRow) {
        LazyRow(
            modifier = Modifier
                .padding(top = 8.dp)
                .height(ContactDimens.ChipRow)
                .semantics { contentDescription = groupLabel },
            contentPadding = PaddingValues(horizontal = ContactDimens.Gutter),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(items, key = { it ?: ALL_KEY }) { department ->
                val selected = department == state.department
                val label = when (department) {
                    null -> stringResource(R.string.contact_filter_all)
                    ContactDirectory.OTHER -> stringResource(R.string.contact_department_other)
                    else -> department
                }
                FilterChip(
                    selected = selected,
                    onClick = { onDepartment(department) },
                    label = { Text(label, style = ChipStyle, maxLines = 1) },
                    modifier = Modifier.heightIn(min = ContactDimens.ChipHeight),
                    shape = RoundedCornerShape(8.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = Color.Transparent,
                        labelColor = scheme.onSurfaceVariant,
                        selectedContainerColor = scheme.primaryContainer,
                        selectedLabelColor = scheme.onPrimaryContainer,
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = scheme.outline,
                        selectedBorderColor = scheme.primaryContainer,
                        borderWidth = 1.dp,
                        selectedBorderWidth = 1.dp,
                    ),
                )
            }
        }
    }
}

/** 칩 아래 상태 줄 (위 8 · 최소 44 · 좌우 20 · 스피너 18 선 2.5 + 간격 10 · 15/20). */
@Composable
private fun StatusLine(sync: ContactSync) {
    val scheme = MaterialTheme.colorScheme
    val text = when (sync) {
        is ContactSync.Downloading -> stringResource(R.string.contact_status_downloading, sync.version)
        else -> stringResource(R.string.contact_status_checking)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .heightIn(min = 44.dp)
            .padding(horizontal = ContactDimens.Gutter)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.5.dp, color = scheme.primary)
        Text(text, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp), color = scheme.onSurfaceVariant)
    }
}

/** 섹션 머리: 13/18 굵게 자간 0.02em · 오른쪽 'n개' (첫 섹션 위 20, 이후 28 · 좌우 20 · 아래 8). */
@Composable
private fun SectionHeader(section: ContactSection, first: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.bodySmall
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = ContactDimens.Gutter, end = ContactDimens.Gutter, top = if (first) 20.dp else 28.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            section.department ?: stringResource(R.string.contact_department_other),
            style = style.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.26.sp),
            color = scheme.onSurfaceVariant,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        Text(
            pluralStringResource(R.plurals.contact_count, section.rows.size, section.rows.size),
            style = style.copy(fontFeatureSettings = "tnum"),
            color = scheme.onSurfaceVariant,
        )
    }
}

/** 업무명 + 번호 두 줄 (16/20 굵게 · 15/20 · 간격 2). 검색 일치 구간은 brand 글자 + brandTint 바탕. */
@Composable
private fun ContactTexts(row: ContactRow, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val brandTint = LocalHyuabotColors.current.brandTint
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            highlighted(row.entry.title, row.titleMatch, brandTint, scheme.primary),
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
            color = scheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            highlighted(row.entry.phone, row.phoneMatch, brandTint, scheme.primary),
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, fontFeatureSettings = "tnum"),
            color = scheme.onSurfaceVariant,
        )
    }
}

/** 장식용 전화 원 (44 · brandTint · brand 아이콘 20). */
@Composable
private fun PhoneCircle() {
    Box(
        modifier = Modifier
            .size(ContactDimens.Circle)
            .clip(CircleShape)
            .background(LocalHyuabotColors.current.brandTint)
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Icon(ContactIcons.Phone, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
    }
}

/**
 * 연락처 행: 최소 64 · 세로 8 · 같은 섹션의 위 행과 1dp 구분선(x 20~370).
 * 눌림 영역은 바깥으로 8 넓힌 r10 (최소 48 · 패딩 4/8). 탭 = 전화 확인, 길게 = Material 3 DropdownMenu(전화 · 번호 복사 · 공유).
 */
@Composable
private fun ContactRowItem(
    row: ContactRow,
    department: String?,
    first: Boolean,
    onClick: () -> Unit,
    onCall: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val entry = row.entry
    val haptic = LocalHapticFeedback.current
    var menuOpen by remember { mutableStateOf(false) }
    val description = stringResource(
        R.string.contact_row_description,
        department ?: stringResource(R.string.contact_department_other),
        entry.title,
        entry.phone,
    )
    val callLabel = stringResource(R.string.contact_action_call)
    val longLabel = stringResource(R.string.contact_long_click_label)
    val copyLabel = stringResource(R.string.contact_accessibility_copy)
    val shareLabel = stringResource(R.string.contact_action_share)
    Column(modifier = Modifier.fillMaxWidth().heightIn(min = ContactDimens.RowMin)) {
        if (!first) {
            Box(Modifier.fillMaxWidth().padding(horizontal = ContactDimens.Gutter).height(1.dp).background(scheme.outlineVariant))
        }
        Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = ContactDimens.Touch)
                    .clip(RoundedCornerShape(10.dp))
                    .combinedClickable(
                        onClickLabel = callLabel,
                        onLongClickLabel = longLabel,
                        onClick = onClick,
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            menuOpen = true
                        },
                    )
                    .semantics(mergeDescendants = true) {
                        contentDescription = description
                        customActions = listOf(
                            CustomAccessibilityAction(copyLabel) { onCopy(); true },
                            CustomAccessibilityAction(shareLabel) { onShare(); true },
                        )
                    }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ContactTexts(row, Modifier.weight(1f))
                PhoneCircle()
            }
            // 길게 누르기 메뉴: Material 3 기본 DropdownMenu (행에 붙고, 항목 = 전화 · 번호 복사 · 공유).
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.contact_action_call)) },
                    leadingIcon = { Icon(ContactIcons.Phone, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    onClick = {
                        menuOpen = false
                        onCall()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.contact_action_copy_phone)) },
                    leadingIcon = { Icon(ContactIcons.Copy, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    onClick = {
                        menuOpen = false
                        onCopy()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.contact_action_share)) },
                    leadingIcon = { Icon(ContactIcons.Share, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    onClick = {
                        menuOpen = false
                        onShare()
                    },
                )
            }
        }
    }
}

private fun highlighted(text: String, range: IntRange?, background: Color, foreground: Color): AnnotatedString =
    buildAnnotatedString {
        if (range == null) {
            append(text)
        } else {
            append(text.substring(0, range.first))
            withStyle(SpanStyle(background = background, color = foreground)) { append(text.substring(range.first, range.last + 1)) }
            append(text.substring(range.last + 1))
        }
    }

/** 결과 없음: 위 56 · 아이콘 48(선 1.5) · 12 · 제목 17/22 · 4 · 설명 15/20 · 16 · 윤곽 버튼 40. */
@Composable
private fun ContactLoadFailed(onRetry: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier.fillMaxWidth().padding(start = ContactDimens.Gutter, end = ContactDimens.Gutter, top = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            stringResource(R.string.contact_load_failed),
            style = MaterialTheme.typography.titleMedium,
            color = scheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        Text(
            stringResource(R.string.commuter_error_message),
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
            color = scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 4.dp),
        )
        OutlinedButton(onClick = onRetry, modifier = Modifier.padding(top = 16.dp)) {
            Text(stringResource(R.string.commuter_retry))
        }
    }
}

@Composable
private fun ContactEmpty(state: ContactUiState, onReset: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val subject = state.query.trim().ifEmpty {
        state.department?.takeIf { it != ContactDirectory.OTHER } ?: stringResource(R.string.contact_department_other)
    }
    Column(
        modifier = Modifier.fillMaxWidth().padding(start = ContactDimens.Gutter, end = ContactDimens.Gutter, top = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            ContactIcons.SearchLarge,
            contentDescription = null,
            tint = LocalHyuabotColors.current.iconTertiary,
            modifier = Modifier.size(48.dp),
        )
        Text(
            stringResource(R.string.contact_empty_title, subject),
            style = MaterialTheme.typography.titleMedium,
            color = scheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 12.dp).semantics { liveRegion = LiveRegionMode.Polite },
        )
        Text(
            stringResource(R.string.contact_empty_description),
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
            color = scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 4.dp),
        )
        OutlinedButton(
            onClick = onReset,
            modifier = Modifier.padding(top = 16.dp).height(40.dp),
            shape = RoundedCornerShape(20.dp),
            contentPadding = PaddingValues(horizontal = 24.dp),
            border = BorderStroke(1.dp, scheme.outline),
        ) {
            Text(stringResource(R.string.contact_search_clear), style = MaterialTheme.typography.labelLarge, color = scheme.primary)
        }
    }
}

/** 처음 받는 중: 머리 막대 72×14 + 6행(번호 14 · 폭 72·54·80·62·68·50%), 투명도 1 → .55 반복 1.4s. */
@Composable
private fun ContactSkeleton() {
    val bar = MaterialTheme.colorScheme.outlineVariant
    val context = LocalContext.current
    val animated = remember(context) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    }
    val pulse by rememberInfiniteTransition(label = "skeleton").animateFloat(
        initialValue = 1f,
        targetValue = 0.55f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "skeletonAlpha",
    )
    val widths = listOf(0.72f, 0.54f, 0.8f, 0.62f, 0.68f, 0.5f)
    Column(
        modifier = Modifier
            .padding(top = 16.dp)
            .alpha(if (animated) pulse else 1f)
            .clearAndSetSemantics {},
    ) {
        Box(
            Modifier
                .padding(start = ContactDimens.Gutter, end = ContactDimens.Gutter, bottom = 8.dp)
                .width(72.dp)
                .height(14.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(bar),
        )
        widths.forEachIndexed { index, fraction ->
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = ContactDimens.Gutter).heightIn(min = ContactDimens.RowMin)) {
                if (index > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(bar))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.fillMaxWidth(fraction).height(16.dp).clip(RoundedCornerShape(6.dp)).background(bar))
                        Box(Modifier.fillMaxWidth(0.38f).height(14.dp).clip(RoundedCornerShape(6.dp)).background(bar))
                    }
                    Box(Modifier.size(ContactDimens.Circle).clip(CircleShape).background(bar))
                }
            }
        }
    }
}

/** 다이얼로그 뒤 어둠 정도를 보드 값으로 맞춘다. */
@Composable
private fun DialogDim(amount: Float) {
    val view = LocalView.current
    SideEffect {
        (view.parent as? DialogWindowProvider)?.window?.setDimAmount(amount)
    }
}

/** 전화 확인 (폭 280 · r28 · 패딩 24/24/20 · 번호 17/22 굵게 · 버튼 40 r20 · 스크림 .2). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ContactCallDialog(phone: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    BasicAlertDialog(onDismissRequest = onDismiss) {
        DialogDim(0.2f)
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = scheme.surfaceContainerHigh,
            modifier = Modifier.width(280.dp),
        ) {
            // 버튼 터치 영역이 40 → 48로 커지는 만큼 위아래 여백에서 4씩 덜어 낸다.
            Column(modifier = Modifier.padding(start = 24.dp, top = 24.dp, end = 24.dp, bottom = 16.dp)) {
                Text(
                    phone,
                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                    color = scheme.onSurface,
                    textAlign = TextAlign.Start,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp).offset(x = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DialogButton(stringResource(R.string.contact_search_cancel), onDismiss)
                    DialogButton(stringResource(R.string.contact_action_call), onConfirm)
                }
            }
        }
    }
}

@Composable
private fun DialogButton(label: String, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.height(40.dp),
        shape = RoundedCornerShape(20.dp),
        contentPadding = PaddingValues(horizontal = 12.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
}
