package app.kobuggi.hyuabot.ui.bus

import app.kobuggi.hyuabot.ui.common.compose.HyuabotIcons
import app.kobuggi.hyuabot.ui.common.compose.isLargeFont
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import app.kobuggi.hyuabot.ui.common.compose.animationsEnabled
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import app.kobuggi.hyuabot.service.translation.DynamicTextTranslator
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.ui.common.compose.CardEmptyLine
import app.kobuggi.hyuabot.ui.common.compose.HeroWordText
import app.kobuggi.hyuabot.ui.common.compose.bodyMediumLarge
import app.kobuggi.hyuabot.ui.common.compose.LocalHyuabotColors
import app.kobuggi.hyuabot.ui.common.compose.rememberSkeletonPulse
import app.kobuggi.hyuabot.ui.common.compose.skeletonPulse
import java.time.LocalTime
import java.time.format.DateTimeFormatter

private val ClockFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

internal fun LocalTime.clock(): String = format(ClockFormat)

/** 카드 머리 정류장 이름. 리소스가 없는 정류장은 빈 글자. */
@Composable
internal fun busStopName(stopId: Int): String = BusStopNames.stopNameRes(stopId)?.let { stringResource(it) }.orEmpty()

/** 히어로 칸 · 방면 문구용 짧은 이름. */
@Composable
internal fun busShortName(stopId: Int): String {
    val res = if (stopId == 216000379) R.string.home_bus_stop_convention_short else BusStopNames.destinationNameRes(stopId)
    return res?.let { stringResource(it) }.orEmpty()
}

/** 방면 문구용 이름: 목적지 정류장이 있으면 그 짧은 이름, 없으면 정류장별 기본 방면(캠퍼스 · 안산). */
@Composable
internal fun busDirectionName(spec: BusSectionSpec): String {
    spec.destinationStopId?.let { return busShortName(it) }
    return BusStopNames.defaultDirectionRes(spec.stopId)?.let { stringResource(it) }.orEmpty()
}

internal val BusSectionSpec.theme: BusTheme
    get() = busThemeOf(routeNames.first())

/** 행 아래 줄: '7전 · 38석 · 상록수역 14:56 도착'. 0석만 굵은 destructive. 시간표 기준 행은 목적지 도착 시각만. */
@Composable
private fun rowSubtitle(row: BusArrivalRow, destinationName: String): AnnotatedString {
    val parts = mutableListOf<AnnotatedString>()
    row.stopsBefore?.let { parts += AnnotatedString(stringResource(R.string.bus_stops_before, it)) }
    when (val seats = row.seats) {
        is BusSeats.Available -> parts += AnnotatedString(stringResource(R.string.bus_seats, seats.count))
        BusSeats.Full -> parts += buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)) {
                append(stringResource(R.string.bus_seats, 0))
            }
        }
        BusSeats.Unknown -> Unit
    }
    row.destinationArrival?.let {
        val text = if (destinationName.isNotEmpty()) {
            stringResource(R.string.bus_destination_arrive_time, destinationName, it.clock())
        } else {
            stringResource(R.string.bus_arrive_time, it.clock())
        }
        parts += AnnotatedString(text)
    }
    return buildAnnotatedString {
        parts.forEachIndexed { index, part ->
            if (index > 0) append(" · ")
            append(part)
        }
    }
}

/** 음성: '3101번 10분, 7정류장 전, 잔여 41석, 강남역 15:11 도착' · 시간표 기준 행은 끝에 ', 시간표 기준'. */
@Composable
internal fun busRowA11y(row: BusArrivalRow, destinationName: String): String {
    val parts = mutableListOf<String>()
    parts += if (row.isSoon) {
        stringResource(R.string.bus_row_a11y_soon, row.route)
    } else {
        stringResource(R.string.bus_row_a11y_minutes, row.route, row.minutes)
    }
    row.stopsBefore?.let { parts += pluralStringResource(R.plurals.bus_stops_before_a11y, it, it) }
    when (val seats = row.seats) {
        is BusSeats.Available -> parts += stringResource(R.string.bus_seats_a11y, seats.count)
        BusSeats.Full -> parts += stringResource(R.string.bus_seats_a11y, 0)
        BusSeats.Unknown -> Unit
    }
    row.destinationArrival?.let { parts += stringResource(R.string.bus_row_a11y_destination, destinationName, it.clock()) }
    if (row.stopsBefore == null) parts += stringResource(R.string.bus_a11y_timetable_based)
    return parts.joinToString(", ")
}

// ───────────────────────── 히어로 ─────────────────────────

/** 히어로: 탭 안 가장 빠른 두 편. 2편이면 2칸(큰 글꼴은 세로), 1편이면 전폭. */
@Composable
internal fun BusHero(hero: List<BusHeroEntry>, cards: List<BusCardModel>, modifier: Modifier = Modifier) {
    val first = hero.firstOrNull() ?: return
    val theme = busThemeOf(first.row.route)
    val colors = theme.colors()
    val items = hero.take(2)
    val sentences = items.map { entry ->
        // 화면에 보이는 것만 읽는다: 도착 시각과 만석 문구는 히어로에 없다.
        val shown = entry.row.copy(destinationArrival = null, seats = entry.row.seats.takeIf { it is BusSeats.Available } ?: BusSeats.Unknown)
        busStopName(entry.stopId) + " " + busRowA11y(shown, "")
    }
    val description = stringResource(R.string.bus_hero_a11y, sentences.joinToString(". "))
    Column(
        modifier = modifier
            .padding(start = BusGutter, end = BusGutter, top = BusSectionGap)
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(colors.hero)
            .padding(20.dp)
            .clearAndSetSemantics { contentDescription = description },
    ) {
        if (isLargeFont() && items.size == 2) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                HeroCell(items[0], Modifier.fillMaxWidth())
                Box(Modifier.fillMaxWidth().height(1.dp).background(colors.heroDivider))
                HeroCell(items[1], Modifier.fillMaxWidth())
            }
        } else {
            Row(Modifier.height(IntrinsicSize.Min).fillMaxWidth()) {
                HeroCell(items[0], Modifier.weight(1f).then(if (items.size == 2) Modifier.padding(end = 16.dp) else Modifier))
                if (items.size == 2) {
                    Box(Modifier.width(1.dp).fillMaxHeight().background(colors.heroDivider))
                    HeroCell(items[1], Modifier.weight(1f).padding(start = 16.dp))
                }
            }
        }
    }
}

@Composable
private fun HeroCell(entry: BusHeroEntry, modifier: Modifier = Modifier) {
    val row = entry.row
    val theme = busThemeOf(row.route)
    val colors = theme.colors()
    val typography = MaterialTheme.typography
    val bigColor = if (row.isRealtime) colors.onHero else colors.heroFaint
    val seats = (row.seats as? BusSeats.Available)?.let { stringResource(R.string.bus_seats, it.count) }
    val stops = row.stopsBefore?.let { stringResource(R.string.bus_stops_before, it) }
    val second = when {
        stops != null && seats != null -> "$stops · $seats"
        stops != null -> stops
        seats != null -> seats
        else -> ""
    }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            busShortName(entry.stopId).ifEmpty { busStopName(entry.stopId) },
            style = typography.bodySmall.copy(fontWeight = FontWeight.Bold),
            color = colors.heroSub,
            maxLines = if (isLargeFont()) 2 else 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (row.isSoon) {
            HeroWordText(stringResource(R.string.bus_soon_arrival), bigColor)
        } else {
            Row(Modifier.heightIn(min = 48.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    row.minutes.toString(),
                    style = typography.headlineMedium.copy(
                        fontSize = 40.sp,
                        lineHeight = 48.sp,
                        letterSpacing = (-0.5).sp,
                        fontFeatureSettings = BUS_TNUM,
                    ),
                    color = bigColor,
                    maxLines = 1,
                    modifier = Modifier.alignByBaseline(),
                )
                Text(
                    stringResource(R.string.bus_minutes_unit),
                    style = typography.titleLarge.copy(fontSize = 20.sp, lineHeight = 24.sp),
                    color = bigColor,
                    maxLines = 1,
                    modifier = Modifier.alignByBaseline(),
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            BusHeroBadge(row.route, theme)
            if (second.isNotEmpty()) {
                Text(
                    second,
                    style = typography.titleSmall.copy(fontFeatureSettings = BUS_TNUM),
                    color = colors.onHero,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** 히어로 스켈레톤: 높이 136 · r20. */
@Composable
internal fun BusHeroSkeleton() {
    val pulse = rememberSkeletonPulse(durationMillis = 1_600)
    Box(
        modifier = Modifier
            .padding(start = BusGutter, end = BusGutter, top = 16.dp)
            .fillMaxWidth()
            .height(136.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.outlineVariant)
            .skeletonPulse(pulse),
    )
}

// ───────────────────────── 공지 ─────────────────────────

/**
 * 공지 넘김 상태. 화면 단위로 두어(목록 항목이 화면 밖으로 나가도) 예전처럼 계속 5초마다 넘어간다.
 * 화면은 [index]를 읽지 않고 공지 행만 읽으므로, 넘길 때 공지 행만 다시 그린다.
 */
@Stable
internal class NoticeRotation(private val state: MutableIntState) {
    val index: Int get() = state.intValue

    fun next(count: Int) {
        state.intValue = (state.intValue + 1) % count.coerceAtLeast(1)
    }
}

/** 화면에서 한 번 부른다. 공지가 둘 이상이면 5초마다 다음 공지로 넘긴다. 애니메이션을 끄면(배율 0) 멈추고 누를 때만 넘어간다. */
@Composable
internal fun rememberNoticeRotation(count: Int, intervalMillis: Long = NOTICE_ROTATION_MILLIS): NoticeRotation {
    val state = rememberSaveable { mutableIntStateOf(0) }
    val animated = animationsEnabled()
    // 넘김(자동 · 누름)마다 타이머를 다시 잰다. 값은 snapshotFlow로 읽어 화면이 다시 그려지지 않는다.
    LaunchedEffect(count, animated) {
        if (count > 1 && animated) {
            snapshotFlow { state.intValue }.collectLatest { current ->
                // 예전처럼 다음 넘김은 프레임이 그려진 뒤에 잰다(백그라운드에서는 프레임이 없어 멈춘다).
                withFrameNanos { }
                delay(intervalMillis)
                state.intValue = (current + 1) % count
            }
        }
    }
    return remember(state) { NoticeRotation(state) }
}

/** [BusNoticeRow]에 [rotation]의 현재 공지를 넘긴다. */
@Composable
internal fun RotatingNoticeRow(
    notices: List<BusNotice>,
    rotation: NoticeRotation,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
    @androidx.annotation.StringRes descriptionRes: Int = R.string.bus_notice_a11y,
) {
    BusNoticeRow(
        notices = notices,
        index = rotation.index,
        onNext = { rotation.next(notices.size) },
        onOpen = onOpen,
        modifier = modifier,
        descriptionRes = descriptionRes,
    )
}

internal const val NOTICE_ROTATION_MILLIS = 5_000L

/** 공지 행: 최소 52 · r16 · 왼쪽 타일 32 · 제목 1줄 · 'n/N'. 누르면 다음 공지. */
@Composable
internal fun BusNoticeRow(
    notices: List<BusNotice>,
    index: Int,
    onNext: () -> Unit,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
    /** 접근성 설명 문자열(n/N · 제목). 셔틀 탭도 이 행을 쓴다. */
    @androidx.annotation.StringRes descriptionRes: Int = R.string.bus_notice_a11y,
) {
    if (notices.isEmpty()) return
    val scheme = MaterialTheme.colorScheme
    val current = index.coerceIn(0, notices.lastIndex)
    val resources = androidx.compose.ui.platform.LocalResources.current
    val rawTitle = notices[current].title
    val title by androidx.compose.runtime.produceState(
        initialValue = DynamicTextTranslator.cachedOrOriginal(resources, rawTitle),
        rawTitle,
    ) { value = DynamicTextTranslator.translateForResources(resources, rawTitle) }
    val description = stringResource(descriptionRes, current + 1, notices.size, title)
    Row(
        modifier = modifier
            .padding(start = BusGutter, end = BusGutter, top = 12.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(BusCardRadius))
            .background(scheme.surfaceContainerLow)
            .clickable(role = Role.Button) { notices[current].url.takeIf { it.isNotEmpty() }?.let(onOpen) ?: onNext() }
            .heightIn(min = 52.dp)
            .padding(start = 10.dp, end = 16.dp)
            .semantics(mergeDescendants = true) { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(32.dp).clip(RoundedCornerShape(9.dp)).background(LocalHyuabotColors.current.brandTint),
            contentAlignment = Alignment.Center,
        ) {
            Icon(HyuabotIcons.Campaign, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(18.dp))
        }
        // 제목(번역이 늦게 오면 번역문)이 바뀔 때마다 앞뒤 글자를 겹쳐 바꾼다.
        Crossfade(targetState = title, modifier = Modifier.weight(1f), label = "notice") { text ->
            Text(
                text,
                style = MaterialTheme.typography.bodyMediumLarge,
                color = scheme.onSurface,
                maxLines = if (isLargeFont()) 2 else 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (notices.size > 1) {
            Text(
                stringResource(R.string.bus_notice_count, current + 1, notices.size),
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = BUS_TNUM),
                color = scheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

// ───────────────────────── 정류장 카드 ─────────────────────────

/** 정류장 카드 바깥: r16 · 카드색 · clip. */
@Composable
internal fun BusCard(description: String, modifier: Modifier = Modifier, topGap: androidx.compose.ui.unit.Dp = 16.dp, content: @Composable () -> Unit) {
    Column(
        modifier = modifier
            .padding(start = BusGutter, end = BusGutter, top = topGap)
            .fillMaxWidth()
            .clip(RoundedCornerShape(BusCardRadius))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .semantics { contentDescription = description },
    ) { content() }
}

@Composable
internal fun busCardDescription(spec: BusSectionSpec): String =
    stringResource(R.string.bus_card_a11y, spec.routeNames.joinToString("·"), busStopName(spec.stopId))

/** 카드 머리: 정류장(굵게) + '%s 방면' · info 버튼. 최소 56 · 패딩 8/4/8/16. */
@Composable
internal fun BusCardHeader(spec: BusSectionSpec, onInfo: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val stop = busStopName(spec.stopId)
    val destination = busDirectionName(spec)
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                stop,
                style = MaterialTheme.typography.titleMedium,
                color = scheme.onSurface,
                maxLines = if (isLargeFont()) 2 else 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
            if (destination.isNotEmpty()) {
                Text(
                    stringResource(R.string.bus_direction, destination),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = if (isLargeFont()) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        IconButton(onClick = onInfo) {
            Icon(
                HyuabotIcons.Info,
                contentDescription = stringResource(R.string.bus_stop_info_a11y, stop),
                tint = scheme.primary,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
internal fun BusRowDivider() {
    HorizontalDivider(Modifier.padding(start = 16.dp), thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
}

/**
 * 도착 행: 최소 64 · 패딩 10/16 · 배지 + 오른쪽 분 · 아래 줄. 위에 x16부터 구분선.
 * [onClick]이 있으면(실시간 행) 행 전체를 눌러 버스 위치 시트를 열고 끝에 작은 chevron을 둔다.
 * [chevronSlot]이면 누를 수 없는 행도 chevron 자리를 비워 같은 카드의 분 열을 맞춘다.
 */
@Composable
internal fun BusArrivalRowItem(
    row: BusArrivalRow,
    destinationName: String,
    onClick: (() -> Unit)? = null,
    chevronSlot: Boolean = onClick != null,
) {
    val scheme = MaterialTheme.colorScheme
    val description = busRowA11y(row, destinationName)
    val clickLabel = stringResource(R.string.bus_approach_open_a11y)
    BusRowDivider()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .then(if (onClick != null) Modifier.clickable(onClickLabel = clickLabel, role = Role.Button, onClick = onClick) else Modifier)
            .padding(start = 16.dp, end = if (chevronSlot) 10.dp else 16.dp, top = 10.dp, bottom = 10.dp)
            .semantics(mergeDescendants = true) { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BusRouteNumber(row.route)
        Spacer(Modifier.weight(1f))
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (row.isSoon) {
                Text(
                    stringResource(R.string.bus_soon_arrival),
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold),
                    color = LocalHyuabotColors.current.accentText,
                    maxLines = 1,
                    textAlign = TextAlign.End,
                )
            } else {
                Text(
                    stringResource(R.string.bus_minutes_value, row.minutes),
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 20.sp,
                        lineHeight = 24.sp,
                        fontWeight = if (row.isRealtime) FontWeight.Bold else FontWeight.Normal,
                        fontFeatureSettings = BUS_TNUM,
                    ),
                    color = if (row.isRealtime) scheme.onSurface else scheme.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Modifier.widthIn(min = 52.dp),
                    textAlign = TextAlign.End,
                )
            }
            val subtitle = rowSubtitle(row, destinationName)
            if (subtitle.isNotEmpty()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = BUS_TNUM),
                    color = scheme.onSurfaceVariant,
                    maxLines = if (isLargeFont()) 2 else 1,
                )
            }
        }
        if (onClick != null) {
            Icon(
                HyuabotIcons.ChevronRight,
                contentDescription = null,
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp),
            )
        } else if (chevronSlot) {
            Spacer(Modifier.size(14.dp))
        }
    }
}

/** 빈 행: 위 구분선 + 전철과 같은 [CardEmptyLine](첫차 안내는 히어로 자리 카드가 맡는다). */
@Composable
internal fun BusEmptyRow() {
    BusRowDivider()
    CardEmptyLine(stringResource(R.string.bus_empty_title))
}

/** 카드 바닥: 위 선 + '전체 시간표' · '출발 기록' 2등분. 보이는 44 · 터치 48. */
@Composable
internal fun BusCardFooter(spec: BusSectionSpec, onTimetable: () -> Unit, onLog: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val stop = busStopName(spec.stopId)
    HorizontalDivider(thickness = 1.dp, color = scheme.outlineVariant)
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
        FooterButton(
            label = stringResource(R.string.bus_card_timetable),
            description = stringResource(R.string.bus_card_timetable_a11y, stop),
            onClick = onTimetable,
            modifier = Modifier.weight(1f),
        )
        Box(Modifier.width(1.dp).height(20.dp).background(scheme.outlineVariant))
        FooterButton(
            label = stringResource(R.string.bus_card_log),
            description = stringResource(R.string.bus_card_log_a11y, stop),
            onClick = onLog,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun FooterButton(
    label: String,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier.heightIn(min = 44.dp), contentAlignment = Alignment.Center) {
        Row(
            modifier = Modifier
                .requiredHeight(48.dp)
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 8.dp)
                .semantics { contentDescription = description },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        ) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
        }
    }
}
