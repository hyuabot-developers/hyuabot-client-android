package app.kobuggi.hyuabot.ui.inquiry

import android.view.View
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.ui.common.compose.LocalHyuabotColors
import app.kobuggi.hyuabot.ui.map.MapViewLifecycle
import com.naver.maps.geometry.LatLng
import com.naver.maps.map.CameraUpdate
import com.naver.maps.map.MapView
import com.naver.maps.map.NaverMapOptions
import com.naver.maps.map.overlay.Marker
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/** 화면이 밖으로 알리는 동작. 내비게이션은 호스트가 정한다 (Screen 안에서는 NavController를 쓰지 않는다). */
class InquiryActions(
    val onBack: () -> Unit,
    val onSelectReply: (InquiryQuickReply) -> Unit,
    val onDraftChange: (String) -> Unit,
    val onSend: () -> Unit,
    val onResend: () -> Unit,
    val onRetryLoad: () -> Unit,
    /** '지도 보기': 앱 지도 화면에서 셔틀버스 사무실 한 곳만 보여 준다 (미리보기는 눌러도 이동하지 않는다). */
    val onOpenMap: () -> Unit,
    /** '시간표 보기': 셔틀 시간표 화면으로 이동. */
    val onOpenTimetable: () -> Unit,
    /** 전화 앱을 연다. 열 수 없으면 false를 돌려주고 화면이 스낵바로 알린다. */
    val onDial: (String) -> Boolean,
)

/** 보드의 24 격자 선 아이콘. 같은 경로·선 두께를 그대로 쓴다. */
private fun lineIcon(name: String, strokeWidth: Float, vararg paths: String): ImageVector =
    ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        paths.forEach { path ->
            addPath(
                pathData = addPathNodes(path),
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = strokeWidth,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()

private object InquiryIcons {
    val Back = lineIcon("Back", 2f, "M19 12H5", "m12 19-7-7 7-7")
    val ChatBubble = lineIcon("ChatBubble", 2.25f, "M7.9 20A9 9 0 1 0 4 16.1L2 22Z")
    val Bolt = lineIcon(
        "Bolt", 2f,
        "M4 14a1 1 0 0 1-.78-1.63l9.9-10.2a.5.5 0 0 1 .86.46l-1.92 6.02A1 1 0 0 0 13 10h7a1 1 0 0 1 .78 1.63l-9.9 10.2a.5.5 0 0 1-.86-.46l1.92-6.02A1 1 0 0 0 11 14z",
    )
    val Bag = lineIcon("Bag", 1.75f, "M6 2 3 6v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2V6l-3-4Z", "M3 6h18", "M16 10a4 4 0 0 1-8 0")
    val Clock = lineIcon("Clock", 1.75f, "M2 12a10 10 0 1 0 20 0a10 10 0 1 0-20 0", "M12 6v6l4 2")
    val Pin = lineIcon(
        "Pin", 1.75f,
        "M20 10c0 4.993-5.539 10.193-7.399 11.799a1 1 0 0 1-1.202 0C9.539 20.193 4 14.993 4 10a8 8 0 0 1 16 0",
        "M9 10a3 3 0 1 0 6 0a3 3 0 1 0-6 0",
    )
    val Phone = lineIcon(
        "Phone", 1.75f,
        "M22 16.92v3a2 2 0 0 1-2.18 2 19.79 19.79 0 0 1-8.63-3.07 19.5 19.5 0 0 1-6-6 19.79 19.79 0 0 1-3.07-8.67A2 2 0 0 1 4.11 2h3a2 2 0 0 1 2 1.72 12.84 12.84 0 0 0 .7 2.81 2 2 0 0 1-.45 2.11L8.09 9.91a16 16 0 0 0 6 6l1.27-1.27a2 2 0 0 1 2.11-.45 12.84 12.84 0 0 0 2.81.7A2 2 0 0 1 22 16.92z",
    )
    val Calendar = lineIcon("Calendar", 1.75f, "M5 4h14a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2Z", "M16 2v4", "M8 2v4", "M3 10h18")
    val WifiOff = lineIcon(
        "WifiOff", 1.75f,
        "M12 20h.01", "M8.5 16.43a5 5 0 0 1 7 0", "M5 12.86a10 10 0 0 1 5.17-2.69", "M19 12.86a10 10 0 0 0-2.01-1.52",
        "M2 8.82a15 15 0 0 1 4.18-2.65", "M22 8.82a15 15 0 0 0-11.29-3.76", "m2 2 20 20",
    )
    val ArrowUp = lineIcon("ArrowUp", 2.5f, "m5 12 7-7 7 7", "M12 19V5")
    val Resend = lineIcon(
        "Resend", 2.5f,
        "M3 12a9 9 0 0 1 9-9 9.75 9.75 0 0 1 6.74 2.74L21 8", "M21 3v5h-5", "M21 12a9 9 0 0 1-9 9 9.75 9.75 0 0 1-6.74-2.74L3 16", "M8 16H3v5",
    )
}

private fun TextStyle.sized(size: Int, line: Int, bold: Boolean = false, spacing: Float = 0f) = copy(
    fontSize = size.sp,
    lineHeight = line.sp,
    fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
    letterSpacing = spacing.sp,
)

private val OwnShape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomEnd = 6.dp, bottomStart = 18.dp)
private val OtherShape = RoundedCornerShape(topStart = 6.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 18.dp)

@Composable
private fun InquiryQuickReply.title(): String = stringResource(
    when (this) {
        InquiryQuickReply.LostItem -> R.string.inquiry_quick_lost_title
        InquiryQuickReply.Timetable -> R.string.inquiry_quick_timetable_title
    },
)

@Composable
private fun InquiryQuickReply.description(): String = stringResource(
    when (this) {
        InquiryQuickReply.LostItem -> R.string.inquiry_quick_lost_desc
        InquiryQuickReply.Timetable -> R.string.inquiry_quick_timetable_desc
    },
)

@Composable
private fun InquiryQuickReply.chip(): String = stringResource(
    when (this) {
        InquiryQuickReply.LostItem -> R.string.inquiry_chip_lost
        InquiryQuickReply.Timetable -> R.string.inquiry_chip_timetable
    },
)

private fun InquiryQuickReply.icon(): ImageVector = when (this) {
    InquiryQuickReply.LostItem -> InquiryIcons.Bag
    InquiryQuickReply.Timetable -> InquiryIcons.Clock
}

private const val LAST_ITEM_SCROLL_PX = 100_000f

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InquiryScreen(state: InquiryUiState, actions: InquiryActions, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val zone = remember { ZoneId.systemDefault() }
    val entries = remember(state.messages, state.pending, state.justSentId) {
        InquiryLogic.entries(state.messages, state.pending, state.justSentId, zone)
    }
    val items = remember(entries, state.selected, state.loadFailed, state.loading) {
        InquiryLogic.items(entries, state.selected, state.loadFailed, zone, state.loading)
    }
    val listState = rememberLazyListState()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val phoneUnavailable = stringResource(R.string.inquiry_phone_unavailable)
    val dial: (String) -> Unit = { phone ->
        if (!actions.onDial(phone)) scope.launch { snackbar.showSnackbar(phoneUnavailable) }
    }
    val density = LocalDensity.current
    val imeInsets = WindowInsets.ime
    val hasItems by rememberUpdatedState(items.isNotEmpty())

    // 진입 · 빠른 응답 선택 · 전송 · 새 운영자 메시지 때, 입력을 시작해 키보드가 열릴 때 마지막으로 스크롤한다.
    LaunchedEffect(items.size, items.lastOrNull()?.key, state.pending?.state, state.selected) {
        if (items.isNotEmpty()) {
            listState.animateScrollToItem(items.lastIndex)
            // 마지막 항목(답변 카드)이 화면보다 크거나 칩 줄이 생겨 보이는 영역이 줄어도 끝까지 내려 아래가 잘리지 않게 한다.
            listState.scrollBy(LAST_ITEM_SCROLL_PX)
        }
    }

    // 키보드가 커지는 동안(열릴 때) 마지막 메시지가 키보드에 가리지 않게 끝으로 내린다.
    // 닫을 때나, 위로 올려 옛 대화를 보던 중(마지막 항목이 안 보임)에는 건드리지 않는다.
    LaunchedEffect(Unit) {
        var previous = 0
        snapshotFlow { imeInsets.getBottom(density) }.collect { bottom ->
            val growing = bottom > previous
            previous = bottom
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index == info.totalItemsCount - 1
            if (growing && hasItems && lastVisible) {
                try {
                    listState.scrollBy(LAST_ITEM_SCROLL_PX)
                } catch (e: CancellationException) {
                    // 사용자가 끌고 있거나 다른 스크롤이 먼저 잡았다: 수집을 끝내지 않고 다음 변화를 기다린다.
                    currentCoroutineContext().ensureActive()
                }
            }
        }
    }

    Scaffold(
        modifier = modifier,
        containerColor = scheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = { InquiryTopBar(state.entryScreenName, actions.onBack) },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            Composer(
                state = state,
                showChips = InquiryLogic.showChips(entries.isNotEmpty(), state.selected),
                onSelectReply = actions.onSelectReply,
                onDraftChange = actions.onDraftChange,
                onSend = actions.onSend,
            )
        },
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.Bottom,
        ) {
            itemsIndexed(items, key = { _, item -> item.key }) { index, item ->
                when (item) {
                    InquiryItem.Welcome -> WelcomeBlock()
                    InquiryItem.LoadError -> LoadErrorBlock(actions.onRetryLoad)
                    InquiryItem.QuickReplyHeader -> QuickReplyHeader()
                    is InquiryItem.QuickReplyRow -> QuickReplyRow(item.reply, item.isFirst) { actions.onSelectReply(item.reply) }
                    is InquiryItem.Conversation -> ConversationRow(item.row, index == 0, state.liveMessageId, actions.onResend)
                    is InquiryItem.Question -> QuestionBubble(item.reply)
                    is InquiryItem.AnswerLabel -> AnswerLabel()
                    is InquiryItem.Answer -> AnswerCard(item.reply, actions.onOpenMap, actions.onOpenTimetable, dial)
                }
            }
        }
    }
}

// region 앱 바

/** 작은 TopAppBar: 줄 64 · 왼쪽 4 · 오른쪽 16 · 뒤로 48 + 간격 4 + 제목 22/28 B 한 줄. 처음부터 접힌 모양이라 스크롤 변화가 없다. */
@Composable
private fun InquiryTopBar(entryScreenName: String, onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().height(64.dp).padding(start = 4.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
            Icon(InquiryIcons.Back, contentDescription = stringResource(R.string.inquiry_back_to, entryScreenName), modifier = Modifier.size(24.dp))
        }
        Text(
            stringResource(R.string.inquiry_title),
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
    }
}

// endregion

// region 환영 · 빠른 응답

@Composable
private fun BotAvatar(icon: ImageVector, iconSize: Int) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier.size(22.dp).clip(CircleShape).background(LocalHyuabotColors.current.brandTint),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(iconSize.dp))
    }
}

@Composable
private fun WelcomeBlock() {
    val scheme = MaterialTheme.colorScheme
    val body = MaterialTheme.typography.bodyLarge
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 64.dp)
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.padding(start = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            BotAvatar(InquiryIcons.ChatBubble, 13)
            Text(
                stringResource(R.string.inquiry_welcome_sender),
                style = body.sized(12, 16, bold = true),
                color = scheme.onSurfaceVariant,
            )
        }
        Column(
            modifier = Modifier.clip(OtherShape).background(scheme.surfaceContainerLow).padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(stringResource(R.string.inquiry_welcome_title), style = body.sized(16, 22, bold = true))
            Text(stringResource(R.string.inquiry_welcome_body), style = body.sized(15, 22))
        }
    }
}

/** 불러오지 못했을 때: 위 72 · 좌우 32 가운데, 아이콘 48 → 16 → 제목 → 4 → 설명 → 20 → 다시 시도. 아래 빠른 응답은 계속 동작한다. */
@Composable
private fun LoadErrorBlock(onRetry: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val body = MaterialTheme.typography.bodyLarge
    Column(
        modifier = Modifier.fillMaxWidth().padding(start = 32.dp, end = 32.dp, top = 72.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(InquiryIcons.WifiOff, contentDescription = null, tint = LocalHyuabotColors.current.iconTertiary, modifier = Modifier.size(48.dp))
        Text(
            stringResource(R.string.inquiry_load_failed_title),
            style = body.sized(17, 22, bold = true),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 16.dp).semantics { heading() },
        )
        Text(
            stringResource(R.string.inquiry_load_failed_desc),
            style = body.sized(15, 20),
            color = scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 4.dp),
        )
        OutlinedPill(
            label = stringResource(R.string.inquiry_retry),
            onClick = onRetry,
            modifier = Modifier.padding(top = 20.dp),
        )
    }
}

@Composable
private fun QuickReplyHeader() {
    Text(
        stringResource(R.string.inquiry_quick_reply_header),
        style = MaterialTheme.typography.bodyLarge.sized(13, 18, bold = true, spacing = 0.26f),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 28.dp, bottom = 8.dp).semantics { heading() },
    )
}

@Composable
private fun QuickReplyRow(reply: InquiryQuickReply, isFirst: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val body = MaterialTheme.typography.bodyLarge
    Column(Modifier.fillMaxWidth()) {
        if (!isFirst) {
            HorizontalDivider(modifier = Modifier.padding(start = 64.dp, end = 20.dp), thickness = 1.dp, color = scheme.outlineVariant)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier.size(32.dp).clip(RoundedCornerShape(9.dp)).background(LocalHyuabotColors.current.brandTint),
                contentAlignment = Alignment.Center,
            ) {
                Icon(reply.icon(), contentDescription = null, tint = scheme.primary, modifier = Modifier.size(18.dp))
            }
            Column(modifier = Modifier.weight(1f).padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(reply.title(), style = body.sized(16, 20, bold = true), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    reply.description(),
                    style = body.sized(13, 18),
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

// endregion

// region 대화

@Composable
private fun ConversationRow(row: InquiryRow, isFirst: Boolean, liveMessageId: Long?, onResend: () -> Unit) {
    when (row) {
        is InquiryRow.DateLine -> DateLine(row.date, if (isFirst) 0 else InquiryLogic.GAP_DATE)
        is InquiryRow.SystemLine -> SystemLine(row.entry.body, row.topGap)
        is InquiryRow.Bubble -> MessageBubble(row, live = row.entry.id == liveMessageId, onResend = onResend)
    }
}

@Composable
private fun DateLine(date: LocalDate, topGap: Int) {
    val locale = currentLocale()
    val today = remember { LocalDate.now() }
    Text(
        InquiryLogic.formatDate(date, today, locale, stringResource(R.string.inquiry_today)),
        style = MaterialTheme.typography.bodyLarge.sized(12, 16, bold = true),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = topGap.dp, start = 20.dp, end = 20.dp),
    )
}

@Composable
private fun SystemLine(body: String, topGap: Int) {
    Box(Modifier.fillMaxWidth().padding(top = topGap.dp, start = 20.dp, end = 20.dp), contentAlignment = Alignment.Center) {
        Text(
            body,
            style = MaterialTheme.typography.bodyLarge.sized(12, 16).copy(lineBreak = LineBreak.Paragraph),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 280.dp),
        )
    }
}

@Composable
private fun currentLocale(): Locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()

@Composable
private fun MessageBubble(row: InquiryRow.Bubble, live: Boolean, onResend: () -> Unit) {
    val entry = row.entry
    val scheme = MaterialTheme.colorScheme
    val body = MaterialTheme.typography.bodyLarge
    val own = entry.sender == InquirySender.Me
    val failed = entry.sendState == InquirySendState.Failed
    val sending = entry.sendState == InquirySendState.Sending
    val locale = currentLocale()
    val justNow = stringResource(R.string.inquiry_just_now)
    val timeText = if (entry.justSent) justNow else entry.createdAt?.let { InquiryLogic.formatTime(it, locale) }
    val readLabel = stringResource(R.string.inquiry_read)
    val showRead = own && entry.read && entry.sendState == InquirySendState.Sent
    val sendingLabel = stringResource(R.string.inquiry_sending)
    val failedLabel = stringResource(R.string.inquiry_send_failed)
    val who = stringResource(if (own) R.string.inquiry_sender_me else R.string.inquiry_sender_admin)
    val description = buildList {
        add("$who: ${entry.body}")
        timeText?.let { add(it) }
        if (sending) add(sendingLabel)
        if (failed) add(failedLabel)
        if (showRead) add(readLabel)
    }.joinToString(", ")

    // 말풍선 묶음은 하나의 노드로 읽힌다: 말풍선에 설명을 달고 메타는 접근성에서 뺀다.
    val bubble: @Composable () -> Unit = {
        Text(
            entry.body,
            style = body.sized(15, 22),
            color = if (own) scheme.onPrimary else scheme.onSurface,
            modifier = Modifier
                .alpha(if (sending) 0.7f else 1f)
                .clip(if (own) OwnShape else OtherShape)
                .background(if (own) scheme.primary else scheme.surfaceContainerLow)
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .semantics {
                    contentDescription = description
                    if (live) liveRegion = LiveRegionMode.Polite
                },
        )
    }
    val meta: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .padding(top = 4.dp, start = if (own && (sending || failed)) 0.dp else 4.dp, end = 4.dp)
                .clearAndSetSemantics {},
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (sending || failed) 4.dp else 6.dp),
        ) {
            val metaStyle = body.sized(12, 16).copy(fontFeatureSettings = "tnum")
            when {
                sending -> {
                    CircularProgressIndicator(
                        modifier = Modifier.size(12.dp),
                        strokeWidth = 1.5.dp,
                        color = scheme.onSurfaceVariant,
                    )
                    Text(sendingLabel, style = metaStyle, color = scheme.onSurfaceVariant)
                }
                failed -> Text(failedLabel, style = metaStyle.copy(fontWeight = FontWeight.Bold), color = scheme.error)
                else -> {
                    if (showRead) Text(readLabel, style = metaStyle.copy(fontWeight = FontWeight.Bold), color = scheme.primary)
                    if (timeText != null) Text(timeText, style = metaStyle, color = scheme.onSurfaceVariant)
                }
            }
        }
    }

    if (own) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(start = if (failed) 20.dp else 64.dp, end = 20.dp, top = row.topGap.dp),
            horizontalAlignment = Alignment.End,
        ) {
            // 말풍선 줄: 다시 보내기 아이콘(16 · 히트 48 · 말풍선 쪽 여백 -8)과 말풍선은 세로 가운데 정렬, 메타는 그 아래.
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (failed) {
                    IconButton(
                        onClick = onResend,
                        modifier = Modifier.size(48.dp).layout { measurable, constraints ->
                            val placeable = measurable.measure(constraints)
                            val overlap = 8.dp.roundToPx()
                            layout(placeable.width - overlap, placeable.height) { placeable.place(0, 0) }
                        },
                    ) {
                        Icon(
                            InquiryIcons.Resend,
                            contentDescription = stringResource(R.string.inquiry_resend),
                            tint = scheme.error,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                Box(Modifier.weight(1f, fill = false)) { bubble() }
            }
            meta()
        }
    } else {
        Column(
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 64.dp, top = row.topGap.dp),
            horizontalAlignment = Alignment.Start,
        ) {
            if (row.showSender) {
                Text(
                    who,
                    style = body.sized(12, 16, bold = true),
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, bottom = 4.dp).clearAndSetSemantics {},
                )
            }
            bubble()
            meta()
        }
    }
}

// endregion

// region 빠른 응답 답변

@Composable
private fun QuestionBubble(reply: InquiryQuickReply) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 64.dp, end = 20.dp, top = 16.dp),
        horizontalArrangement = Arrangement.End,
    ) {
        Text(
            reply.title(),
            style = MaterialTheme.typography.bodyLarge.sized(15, 22),
            color = scheme.onPrimary,
            modifier = Modifier.clip(OwnShape).background(scheme.primary).padding(horizontal = 14.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun AnswerLabel() {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        BotAvatar(InquiryIcons.Bolt, 13)
        Text(
            stringResource(R.string.inquiry_quick_reply_sender),
            style = MaterialTheme.typography.bodyLarge.sized(12, 16, bold = true),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun AnswerCard(
    reply: InquiryQuickReply,
    onOpenMap: () -> Unit,
    onOpenTimetable: () -> Unit,
    onDial: (String) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val body = MaterialTheme.typography.bodyLarge
    val lost = reply == InquiryQuickReply.LostItem
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 6.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(scheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = if (lost) 12.dp else 0.dp).semantics(mergeDescendants = true) {},
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                stringResource(if (lost) R.string.inquiry_lost_card_title else R.string.inquiry_timetable_card_title),
                style = body.sized(17, 22, bold = true),
            )
            if (lost) {
                Text(
                    stringResource(R.string.inquiry_shuttle_lost_detail),
                    style = body.sized(15, 22),
                    color = scheme.onSurfaceVariant,
                )
            } else {
                TimetableNote()
            }
        }
        if (lost) {
            MapPreview(Modifier.padding(horizontal = 16.dp))
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp)) {
                InfoRow(stringResource(R.string.inquiry_info_location_label), stringResource(R.string.inquiry_info_location_value))
                HorizontalDivider(thickness = 1.dp, color = scheme.outlineVariant)
                InfoRow(stringResource(R.string.inquiry_info_phone_label), InquiryLogic.LOST_PHONE_DISPLAY, tabular = true)
            }
        } else {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp)) {
                InfoRow(stringResource(R.string.inquiry_info_phone_label), InquiryLogic.TIMETABLE_PHONE_DISPLAY, tabular = true)
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (lost) {
                Pill(stringResource(R.string.inquiry_shuttle_lost_map), InquiryIcons.Pin, tonal = true, onClick = onOpenMap, modifier = Modifier.weight(1f))
                Pill(
                    stringResource(R.string.inquiry_shuttle_lost_call),
                    InquiryIcons.Phone,
                    tonal = false,
                    onClick = { onDial(InquiryLogic.LOST_PHONE_DIAL) },
                    modifier = Modifier.weight(1f),
                )
            } else {
                Pill(stringResource(R.string.inquiry_timetable_view), InquiryIcons.Calendar, tonal = true, onClick = onOpenTimetable, modifier = Modifier.weight(1f))
                Pill(
                    stringResource(R.string.inquiry_call_school),
                    InquiryIcons.Phone,
                    tonal = false,
                    onClick = { onDial(InquiryLogic.TIMETABLE_PHONE_DIAL) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** '시간표와 다르게 운행됐다면 **학교 셔틀버스 사무실**로 문의해 주세요.' 카드 제목 아래 설명 자리에 놓는다. */
@Composable
private fun TimetableNote() {
    val emphasis = stringResource(R.string.inquiry_timetable_callout_emphasis)
    val template = stringResource(R.string.inquiry_timetable_callout, "\u0000")
    val text: AnnotatedString = remember(template, emphasis) {
        buildAnnotatedString {
            val index = template.indexOf('\u0000')
            if (index < 0) {
                append(template)
            } else {
                append(template.substring(0, index))
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(emphasis) }
                append(template.substring(index + 1))
            }
        }
    }
    Text(text, style = MaterialTheme.typography.bodyLarge.sized(15, 22), color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun InfoRow(label: String, value: String, tabular: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    val body = MaterialTheme.typography.bodyLarge.sized(15, 20)
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(label, style = body, color = scheme.onSurfaceVariant)
        Text(
            value,
            style = if (tabular) body.copy(fontFeatureSettings = "tnum") else body,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
    }
}

/** 지도 미리보기: 높이 120 r12. 셔틀버스 사무실 위치를 실제 네이버 지도로 보여 준다 (제스처 없음, 마커 하나, 눌러도 이동하지 않는다). */
@Composable
private fun MapPreview(modifier: Modifier = Modifier) {
    val dark = isSystemInDarkTheme()
    val description = stringResource(R.string.inquiry_map_preview_desc)
    val officeName = stringResource(R.string.inquiry_shuttle_lost_office)
    val context = LocalContext.current
    val density = context.resources.displayMetrics.density
    // TextureView라야 둥근 모서리 clip과 목록 스크롤 중 겹침이 제대로 먹는다.
    val mapView = remember { MapView(context, NaverMapOptions().useTextureView(true)) }
    MapViewLifecycle(mapView)
    val office = remember { LatLng(InquiryLogic.OFFICE_LATITUDE, InquiryLogic.OFFICE_LONGITUDE) }
    val marker = remember { Marker() }
    DisposableEffect(marker) { onDispose { marker.map = null } }
    LaunchedEffect(mapView, dark, officeName) {
        mapView.getMapAsync { naver ->
            naver.uiSettings.apply {
                isScrollGesturesEnabled = false
                isZoomGesturesEnabled = false
                isRotateGesturesEnabled = false
                isTiltGesturesEnabled = false
                isStopGesturesEnabled = false
                isZoomControlEnabled = false
                isCompassEnabled = false
                isScaleBarEnabled = false
                isLocationButtonEnabled = false
            }
            naver.isNightModeEnabled = dark
            naver.symbolScale = 0f
            naver.moveCamera(CameraUpdate.scrollAndZoomTo(office, 15.5))
            marker.position = office
            marker.captionText = officeName
            marker.captionTextSize = 11f
            marker.width = (20 * density).toInt()
            marker.height = (26 * density).toInt()
            marker.map = naver
        }
    }
    AndroidView(
        factory = {
            // 지도 안의 노드는 접근성에서 숨기고, 아래 설명 하나만 읽게 한다.
            mapView.apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS }
        },
        modifier = modifier
            .fillMaxWidth()
            .height(120.dp)
            .clip(RoundedCornerShape(12.dp))
            .clearAndSetSemantics { contentDescription = description },
    )
}

/** 둥근 버튼: 보이는 높이 44, 터치 48. 왼쪽은 tonal(primaryContainer), 오른쪽은 primary. */
@Composable
private fun Pill(label: String, icon: ImageVector, tonal: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(24.dp))
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(if (tonal) scheme.primaryContainer else scheme.primary)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            val color = if (tonal) scheme.onPrimaryContainer else scheme.onPrimary
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.bodyLarge.sized(15, 20, bold = true), color = color, maxLines = 2)
        }
    }
}

/** 외곽선 버튼: 높이 40 r20 · 좌우 24 · 1px outline · 14/20 B primary. 터치 48. */
@Composable
private fun OutlinedPill(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(24.dp))
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .heightIn(min = 40.dp)
                .border(BorderStroke(1.dp, scheme.outline), RoundedCornerShape(20.dp))
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(label, style = MaterialTheme.typography.bodyLarge.sized(14, 20, bold = true), color = scheme.primary)
        }
    }
}

// endregion

// region 하단 바

/** 칩 줄(있으면) + 입력 줄. surfaceContainer 단색, 구분선 없음. 제스처 인셋과 키보드를 따라 올라간다. */
@Composable
private fun Composer(
    state: InquiryUiState,
    showChips: Boolean,
    onSelectReply: (InquiryQuickReply) -> Unit,
    onDraftChange: (String) -> Unit,
    onSend: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(scheme.surfaceContainer)
            .navigationBarsPadding()
            .imePadding(),
    ) {
        if (showChips) {
            LazyRow(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp).height(44.dp),
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items(InquiryQuickReply.entries, key = { it.name }) { reply ->
                    val selected = state.selected == reply
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectReply(reply) },
                        label = {
                            Text(
                                reply.chip(),
                                style = MaterialTheme.typography.bodyLarge.sized(14, 18, bold = true),
                            )
                        },
                        shape = RoundedCornerShape(8.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = Color.Transparent,
                            labelColor = scheme.onSurfaceVariant,
                            selectedContainerColor = scheme.primaryContainer,
                            selectedLabelColor = scheme.onPrimaryContainer,
                        ),
                        border = if (selected) null else BorderStroke(1.dp, scheme.outline),
                    )
                }
            }
        }
        InputRow(state.draft, state.canSend, onDraftChange, onSend)
    }
}

@Composable
private fun InputRow(draft: String, canSend: Boolean, onDraftChange: (String) -> Unit, onSend: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val textStyle = MaterialTheme.typography.bodyLarge.sized(16, 22).copy(color = scheme.onSurface)
    val label = stringResource(R.string.inquiry_input_label)
    val sendLabel = stringResource(R.string.inquiry_send)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(start = 20.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 2.dp)
                .heightIn(min = 40.dp, max = 128.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(scheme.surfaceContainerHigh)
                .padding(horizontal = 16.dp, vertical = 9.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            BasicTextField(
                value = draft,
                onValueChange = onDraftChange,
                textStyle = textStyle,
                maxLines = InquiryLogic.MAX_INPUT_LINES,
                cursorBrush = SolidColor(scheme.primary),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (draft.isEmpty()) {
                            Text(
                                stringResource(R.string.inquiry_input_hint),
                                style = textStyle,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        inner()
                    }
                },
            )
        }
        // 보이는 원 36 · 터치 48, 바깥 여백 -2 (줄에서는 44만 차지한다).
        Box(modifier = Modifier.size(44.dp), contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .requiredSize(48.dp)
                    .clip(CircleShape)
                    .clickable(enabled = canSend, role = Role.Button, onClickLabel = sendLabel, onClick = onSend)
                    .semantics { contentDescription = sendLabel },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier.size(36.dp).clip(CircleShape).background(if (canSend) scheme.primary else scheme.outlineVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        InquiryIcons.ArrowUp,
                        contentDescription = null,
                        tint = if (canSend) scheme.onPrimary else LocalHyuabotColors.current.iconTertiary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

// endregion
