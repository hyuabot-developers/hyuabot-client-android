package app.kobuggi.hyuabot.ui.bus

import android.content.Intent
import android.content.ActivityNotFoundException
import android.view.View
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.key
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.ui.common.compose.HyuabotIcons
import app.kobuggi.hyuabot.ui.common.compose.bodyMediumLarge
import app.kobuggi.hyuabot.ui.common.compose.NoticeSheet
import app.kobuggi.hyuabot.ui.common.compose.LocalHyuabotColors
import app.kobuggi.hyuabot.ui.common.compose.rememberSkeletonPulse
import app.kobuggi.hyuabot.ui.common.compose.sectionHeaderStyle
import app.kobuggi.hyuabot.ui.common.compose.skeletonPulse
import app.kobuggi.hyuabot.ui.bus.realtime.BusSeoulTargetStop
import app.kobuggi.hyuabot.ui.contact.ContactDirectory
import app.kobuggi.hyuabot.ui.map.MapViewLifecycle
import com.naver.maps.geometry.LatLng
import com.naver.maps.map.CameraUpdate
import com.naver.maps.map.MapView
import com.naver.maps.map.NaverMapOptions
import app.kobuggi.hyuabot.ui.map.MapMarkerBitmaps
import com.naver.maps.map.overlay.Marker
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle

// ───────────────────────── 설정 시트 ─────────────────────────

/** 설정 시트(내용 높이): '표시' 스위치 · 서울 방면 목적지 · '지원' 행. */
@Composable
internal fun BusSettingsSheet(
    showSecondaryEta: Boolean,
    seoulTarget: BusSeoulTargetStop,
    onShowSecondaryEta: (Boolean) -> Unit,
    onSeoulTarget: (BusSeoulTargetStop) -> Unit,
    onHelp: () -> Unit,
    onInquiry: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    BusSheet(stringResource(R.string.bus_settings_title), onDismiss) {
        SheetSectionHeader(stringResource(R.string.bus_settings_section_display), first = true)
        BusSheetCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 64.dp)
                    .clickable(role = Role.Switch) { onShowSecondaryEta(!showSecondaryEta) }
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .semantics(mergeDescendants = true) {
                        toggleableState = if (showSecondaryEta) ToggleableState.On else ToggleableState.Off
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SheetRowText(
                    stringResource(R.string.bus_settings_eta_title),
                    stringResource(R.string.bus_settings_eta_body),
                    Modifier.weight(1f),
                )
                Switch(
                    checked = showSecondaryEta,
                    onCheckedChange = null,
                    thumbContent = if (showSecondaryEta) {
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
            HorizontalDivider(Modifier.padding(start = 16.dp), color = scheme.outlineVariant)
            SeoulTargetRow(showSecondaryEta, seoulTarget, onSeoulTarget)
        }
        SheetSectionHeader(stringResource(R.string.bus_settings_section_support))
        BusSheetCard {
            SupportRow(HyuabotIcons.Help, stringResource(R.string.bus_settings_help), onHelp)
            HorizontalDivider(Modifier.padding(start = 56.dp), color = scheme.outlineVariant)
            SupportRow(HyuabotIcons.ChatBubble, stringResource(R.string.bus_settings_inquiry), onInquiry)
        }
    }
}

@Composable
private fun SheetSectionHeader(text: String, first: Boolean = false) {
    Text(
        text,
        style = sectionHeaderStyle(),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .padding(top = if (first) 0.dp else 20.dp, start = 4.dp, bottom = 8.dp)
            .semantics { heading() },
    )
}

@Composable
private fun SheetRowText(title: String, body: String, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold))
        Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SeoulTargetRow(enabled: Boolean, target: BusSeoulTargetStop, onSelect: (BusSeoulTargetStop) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    var expanded by remember { mutableStateOf(false) }
    val targetName = stringResource(target.titleRes)
    val description = stringResource(R.string.bus_settings_seoul_a11y, targetName)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SheetRowText(
            stringResource(R.string.bus_settings_seoul_title),
            stringResource(R.string.bus_settings_seoul_body),
            Modifier.weight(1f),
        )
        Box {
            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(enabled = enabled, role = Role.Button) { expanded = true }
                    .padding(horizontal = 8.dp)
                    .semantics { contentDescription = description },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(targetName, style = MaterialTheme.typography.titleSmall, color = scheme.primary, maxLines = 1)
                Icon(HyuabotIcons.UnfoldMore, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(14.dp))
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                BusSeoulTargetStop.entries.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(stringResource(option.titleRes), style = MaterialTheme.typography.bodyLarge) },
                        leadingIcon = {
                            if (option == target) Icon(HyuabotIcons.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                        onClick = {
                            expanded = false
                            onSelect(option)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SupportRow(icon: ImageVector, title: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 12.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(32.dp).clip(RoundedCornerShape(9.dp)).background(LocalHyuabotColors.current.brandTint),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        }
        Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
    }
}

// ───────────────────────── 도움말 시트 ─────────────────────────

/** 도움말 시트: 기존 도움말 네 항목을 묶음 카드로. */
@Composable
internal fun BusHelpSheet(onDismiss: () -> Unit) {
    val sections = listOf(
        R.string.bus_help_realtime_title to R.string.bus_help_realtime_content,
        R.string.bus_help_stop_title to R.string.bus_help_stop_content,
        R.string.bus_help_timetable_title to R.string.bus_help_timetable_content,
        R.string.bus_help_departure_title to R.string.bus_help_departure_content,
    )
    BusSheet(stringResource(R.string.bus_help_title), onDismiss) {
        sections.forEachIndexed { index, (title, body) ->
            // 카드 사이만 12: 마지막 카드 아래는 시트의 아래 여백만 남긴다.
            BusSheetCard(Modifier.padding(bottom = if (index == sections.lastIndex) 0.dp else 12.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(title), style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
                    Text(stringResource(body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

// ───────────────────────── 공지 시트 ─────────────────────────

/** 공지 시트: 공용 [NoticeSheet]에 기본 제목('공지')을 붙인 것. */
@Composable
internal fun BusNoticeSheet(url: String, onDismiss: () -> Unit) {
    NoticeSheet(stringResource(R.string.menu_notice), url, onDismiss)
}

// ───────────────────────── 정류장 정보 시트 ─────────────────────────

/** 정류장 정보 시트: 지도 184 · 정류장 이름 · 노선별 첫차 · 막차. */
@Composable
internal fun BusStopSheet(
    spec: BusSectionSpec,
    state: BusSheetState<BusStopSheetModel>,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) {
    val name = busStopName(spec.stopId)
    BusSheet(stringResource(R.string.bus_stop_info_title), onDismiss) {
        when (state) {
            BusSheetState.Loading -> SheetSkeleton()
            BusSheetState.Failed -> SheetError(stringResource(R.string.bus_stop_load_error), onRetry)
            is BusSheetState.Ready -> {
                val model = state.value
                StopMap(model.latitude, model.longitude, name.ifEmpty { model.stopName })
                Spacer(Modifier.height(16.dp))
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    model.routes.forEach { RouteRunningCard(it) }
                }
            }
        }
    }
}

private val TimeRange = DateTimeFormatter.ofPattern("HH:mm")

@Composable
private fun RouteRunningCard(route: BusRouteRunning) {
    val scheme = MaterialTheme.colorScheme
    val directions = listOf(route.up, route.down).filter { it.first != it.last || it.terminalName.isNotEmpty() }
    val typeLabel = busRouteTypeLabel(route.typeCode, route.typeName)
    val summary = (
        listOfNotNull(typeLabel) + directions.map {
            stringResource(R.string.bus_stop_route_a11y_entry, it.terminalName, it.first.format(TimeRange), it.last.format(TimeRange))
        }
        ).joinToString(", ")
    val description = stringResource(R.string.bus_stop_route_a11y, route.routeName, summary)
    BusSheetCard {
        Column(Modifier.semantics(mergeDescendants = true) { contentDescription = description }) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BusRouteBadge(route.routeName)
                if (typeLabel != null) {
                    Text(
                        typeLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (directions.isEmpty()) {
                HorizontalDivider(Modifier.padding(start = 16.dp), color = scheme.outlineVariant)
                Text(
                    stringResource(R.string.bus_stop_no_timetable),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }
            directions.forEach { entry ->
                HorizontalDivider(Modifier.padding(start = 16.dp), color = scheme.outlineVariant)
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        stringResource(R.string.bus_direction, entry.terminalName),
                        style = MaterialTheme.typography.bodyMediumLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        "${entry.first.format(TimeRange)} – ${entry.last.format(TimeRange)}",
                        style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = BUS_TNUM),
                        maxLines = 1,
                    )
                }
            }
        }
        route.company?.let { company ->
            HorizontalDivider(Modifier.padding(start = 16.dp), color = scheme.outlineVariant)
            RouteOperatorRow(company)
        }
    }
}

/** 노선 유형 코드 → 화면 문구. 모르는 코드는 서버 이름, 그것도 없으면 null. */
@Composable
private fun busRouteTypeLabel(code: String, serverName: String): String? {
    val res = when (BusRouteKind.fromCode(code)) {
        BusRouteKind.ExpressSeat -> R.string.bus_route_type_express_seat
        BusRouteKind.Seat -> R.string.bus_route_type_seat
        BusRouteKind.General -> R.string.bus_route_type_general
        BusRouteKind.MetropolitanExpress -> R.string.bus_route_type_metropolitan_express
        BusRouteKind.Ttabok -> R.string.bus_route_type_ttabok
        BusRouteKind.GyeonggiCircular -> R.string.bus_route_type_gyeonggi_circular
        BusRouteKind.Village -> R.string.bus_route_type_village
        null -> null
    }
    return if (res != null) stringResource(res) else busRouteTypeFallbackName(code, serverName)
}

/** 운수사 행: 이름 + 전화번호. 번호가 있으면 행 전체를 눌러 전화 앱(ACTION_DIAL)을 연다. */
@Composable
private fun RouteOperatorRow(company: BusRouteCompany) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val dialNumber = ContactDirectory.dialNumber(company.telephone)
    val callDescription = stringResource(R.string.bus_stop_operator_call_a11y, company.name, company.telephone)
    val operatorDescription = stringResource(R.string.bus_stop_operator_a11y, company.name)
    val unavailableMessage = stringResource(R.string.inquiry_phone_unavailable)
    val rowModifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).let { base ->
        if (dialNumber.isEmpty()) {
            base.semantics(mergeDescendants = true) { contentDescription = operatorDescription }
        } else {
            base
                .clickable(role = Role.Button) {
                    try {
                        context.startActivity(Intent(Intent.ACTION_DIAL, "tel:$dialNumber".toUri()))
                    } catch (_: ActivityNotFoundException) {
                        // 전화 앱이 없는 태블릿 등
                        Toast.makeText(context, unavailableMessage, Toast.LENGTH_SHORT).show()
                    }
                }
                .semantics { contentDescription = callDescription }
        }
    }
    Row(
        modifier = rowModifier.padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            company.name,
            style = MaterialTheme.typography.bodyMediumLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (dialNumber.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(HyuabotIcons.Call, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(16.dp))
                Text(
                    company.telephone,
                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = BUS_TNUM),
                    color = scheme.primary,
                    maxLines = 1,
                )
            }
        }
    }
}

/** 제스처를 끈 정적 지도 + 정류장 마커(통학버스 정류장 시트와 같은 마커). */
@Composable
private fun StopMap(latitude: Double, longitude: Double, name: String) {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    val description = stringResource(R.string.bus_stop_map_a11y, name)
    val mapView = remember { MapView(context, NaverMapOptions().useTextureView(true)) }
    MapViewLifecycle(mapView)
    val fontScale = LocalConfiguration.current.fontScale
    val bitmaps = remember(dark) { MapMarkerBitmaps(context, dark) }
    LaunchedEffect(mapView, latitude, longitude, dark, name, fontScale) {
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
            val position = LatLng(latitude, longitude)
            naver.moveCamera(CameraUpdate.scrollAndZoomTo(position, MAP_ZOOM))
            val icon = bitmaps.busStop(name, maxLabelDp = 280f * fontScale.coerceAtLeast(1f))
            Marker().apply {
                this.position = position
                this.icon = icon.image
                width = Marker.SIZE_AUTO
                height = Marker.SIZE_AUTO
                anchor = android.graphics.PointF(0.5f, icon.anchorY)
                isHideCollidedSymbols = true
                map = naver
            }
        }
    }
    Box(
        Modifier
            .fillMaxWidth()
            .height(184.dp)
            .clip(RoundedCornerShape(BusCardRadius))
            .semantics { contentDescription = description },
    ) {
        AndroidView(
            factory = { mapView.apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS } },
            modifier = Modifier.matchParentSize(),
        )
    }
}

private const val MAP_ZOOM = 15.0

// ───────────────────────── 출발 기록 시트 ─────────────────────────

/** 출발 기록 시트: 노선 배지 + 정류장 · 접기 · 7 · 2 · 1일 전 3열. */
@Composable
internal fun BusDepartureLogSheet(
    spec: BusSectionSpec,
    state: BusSheetState<BusDepartureLogModel>,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    BusSheet(stringResource(R.string.bus_log_sheet_title), onDismiss) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                spec.routeNames.forEach { BusRouteBadge(it) }
            }
            Text(
                busStopName(spec.stopId),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        when (state) {
            BusSheetState.Loading -> SheetSkeleton()
            BusSheetState.Failed -> SheetError(stringResource(R.string.bus_log_load_error), onRetry)
            is BusSheetState.Ready -> {
                val nowMinutes = BusDisplayLogic.serviceMinutes(LocalTime.now())
                val layout = BusDisplayLogic.departureLogs(state.value.columns, nowMinutes, expanded)
                val canFold = layout.hiddenPastCount > 0 || expanded
                if (canFold) {
                    BusFoldButton(
                        text = if (expanded) {
                            stringResource(R.string.bus_log_fold_hide)
                        } else {
                            stringResource(R.string.bus_log_fold_show, layout.hiddenPastCount)
                        },
                        expanded = expanded,
                        color = MaterialTheme.colorScheme.primary,
                        onClick = { expanded = !expanded },
                        modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp),
                    )
                }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.value.dates.forEachIndexed { index, date ->
                        LogColumn(date, layout.columns.getOrElse(index) { emptyList() }, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

private val DateHeader = DateTimeFormatter.ofPattern("MM/dd")

@Composable
private fun LogColumn(date: LocalDate, rows: List<BusDepartureLogRow>, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val weekday = date.dayOfWeek.getDisplayName(TextStyle.FULL, LocalLocale.current.platformLocale)
    val description = stringResource(R.string.bus_log_column_a11y, date.format(DateHeader), weekday)
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(LocalHyuabotColors.current.sheetCard)
            .padding(bottom = 6.dp)
            .semantics { contentDescription = description },
    ) {
        Column(
            Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(date.format(DateHeader), style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = BUS_TNUM))
            Text(weekday, style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
        }
        if (rows.isEmpty()) {
            Text(
                stringResource(R.string.bus_log_empty),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().heightIn(min = 36.dp).padding(vertical = 8.dp),
            )
        }
        rows.forEach { row ->
            val next = stringResource(R.string.bus_log_next_a11y, row.time)
            Box(
                modifier = Modifier
                    .padding(horizontal = 6.dp)
                    .fillMaxWidth()
                    .heightIn(min = 36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .then(if (row.isNext) Modifier.background(LocalHyuabotColors.current.brandTint) else Modifier)
                    .then(if (row.isNext) Modifier.semantics { contentDescription = next } else Modifier),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    row.time,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        fontFeatureSettings = BUS_TNUM,
                        fontWeight = if (row.isPast) FontWeight.Normal else FontWeight.Bold,
                    ),
                    color = when {
                        row.isNext -> scheme.primary
                        row.isPast -> scheme.onSurfaceVariant
                        else -> scheme.onSurface
                    },
                )
            }
        }
    }
}

// ───────────────────────── 버스 위치 시트 ─────────────────────────

/** 버스 위치 시트(제목 · 닫기 없이 내용 높이): 노선 배지 + 정류장, 먼 정류장(위) → 이 정류장(아래) 타임라인. */
@Composable
internal fun BusApproachSheet(
    routeName: String,
    stopId: Int,
    state: BusSheetState<BusApproachSheetModel>,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val ready = (state as? BusSheetState.Ready)?.value
    val stopName = busStopName(stopId).ifEmpty { ready?.stopName.orEmpty() }
    val timeline = ready?.let { model -> remember(model, stopName) { BusApproachLogic.timeline(model.stations, stopName) } }
    BusSheet(title = null, onDismiss) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BusRouteBadge(routeName)
            Text(
                stopName,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        when {
            state is BusSheetState.Failed -> SheetError(stringResource(R.string.bus_approach_load_error), onRetry)
            timeline == null -> SheetSkeleton()
            else -> {
                Spacer(Modifier.height(12.dp))
                BusSheetCard {
                    if (!timeline.hasVehicles) {
                        Text(
                            stringResource(R.string.bus_approach_no_vehicles),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(horizontal = 16.dp, vertical = 12.dp),
                        )
                        // 접힌 묶음 위에는 구분선을 긋지 않는다.
                        if (timeline.rows.firstOrNull()?.isCollapsed != true) {
                            HorizontalDivider(Modifier.padding(start = 16.dp), color = LocalHyuabotColors.current.sheetCardDivider)
                        }
                    }
                    timeline.rows.forEachIndexed { index, row ->
                        key(row.key) {
                            // 접힌 묶음은 위아래 모두 구분선이 없다: 자기 위 선과 바로 아래 줄의 위 선을 생략한다.
                            val divider = index > 0 && !row.isCollapsed && !timeline.rows[index - 1].isCollapsed
                            ApproachRow(row, routeName, divider = divider, first = index == 0, last = index == timeline.rows.lastIndex)
                        }
                    }
                }
            }
        }
    }
}

/** 타임라인 왼쪽 칸 너비 · 글자와의 간격. 행 사이 구분선은 글자 시작(16 + 24 + 12)부터 긋는다. */
private val ApproachGutter = 24.dp
private val ApproachGap = 12.dp

/**
 * 한 줄(최소 44, 접힌 묶음은 32): 선 · 점(버스면 버스 표시) · 정류장 이름 · 오른쪽 'N전 · 22석'.
 * 접힌 묶음은 선 위 '⋮'만 둔다. 음성은 한 항목으로 읽는다.
 */
@Composable
private fun ApproachRow(row: BusApproachRow, routeName: String, divider: Boolean, first: Boolean, last: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val dividerColor = LocalHyuabotColors.current.sheetCardDivider
    val description = approachRowA11y(row)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (row.isCollapsed) 32.dp else 44.dp)
            .height(IntrinsicSize.Min)
            .drawBehind {
                if (divider) {
                    val start = (16.dp + ApproachGutter + ApproachGap).toPx()
                    drawLine(dividerColor, Offset(start, 0f), Offset(size.width, 0f), strokeWidth = 1.dp.toPx())
                }
            }
            .padding(horizontal = 16.dp)
            .clearAndSetSemantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ApproachGap),
    ) {
        ApproachMarker(row, routeName, first, last)
        if (row.isCollapsed) return@Row
        Text(
            row.name,
            style = MaterialTheme.typography.bodyMediumLarge.let { if (row.isCurrent) it.copy(fontWeight = FontWeight.Bold) else it },
            color = if (row.passThrough) scheme.onSurfaceVariant else scheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(vertical = 10.dp),
        )
        val trailing = approachTrailing(row)
        if (trailing.isNotEmpty()) {
            Text(
                trailing,
                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = BUS_TNUM),
                color = scheme.onSurface,
                maxLines = 1,
            )
        }
    }
}

/** 왼쪽 칸: 위아래 선(맨 위 행은 아래 절반, 맨 아래 행은 위 절반만) + 가운데 표시. */
@Composable
private fun ApproachMarker(row: BusApproachRow, routeName: String, first: Boolean, last: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val lineColor = LocalHyuabotColors.current.sheetCardRail
    val cardColor = LocalHyuabotColors.current.sheetCard
    Box(
        modifier = Modifier
            .width(ApproachGutter)
            .fillMaxHeight()
            .drawBehind {
                val x = size.width / 2
                val stroke = 2.dp.toPx()
                if (!first) drawLine(lineColor, Offset(x, 0f), Offset(x, size.height / 2), strokeWidth = stroke)
                if (!last) drawLine(lineColor, Offset(x, size.height / 2), Offset(x, size.height), strokeWidth = stroke)
            },
        contentAlignment = Alignment.Center,
    ) {
        when {
            row.isCollapsed -> Text(
                "⋮",
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold, lineHeight = 16.sp),
                color = scheme.outline,
                textAlign = TextAlign.Center,
                modifier = Modifier.background(cardColor),
            )
            row.vehicles.isNotEmpty() -> Box(
                Modifier.size(22.dp).clip(CircleShape).background(busBadgeBackground(routeName)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(HyuabotIcons.DirectionsBus, contentDescription = null, tint = BusBadgeInk, modifier = Modifier.size(13.dp))
            }
            row.isCurrent -> Box(
                Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(scheme.primary)
                    .padding(3.dp)
                    .clip(CircleShape)
                    .background(cardColor),
            )
            // 서지 않는 정류장은 더 옅은 점 (outline 60%: 다크 카드에서도 보이게).
            row.passThrough -> Box(Modifier.size(8.dp).clip(CircleShape).background(scheme.outline.copy(alpha = 0.6f)))
            else -> Box(Modifier.size(8.dp).clip(CircleShape).background(scheme.outline))
        }
    }
}

/**
 * 오른쪽 글자: 버스가 한 대면 도착 행과 같은 'N전 · 22석'(0석은 굵은 destructive), 두 대 이상이면 좌석 없이 'N전 · 2대'
 * (어느 버스의 좌석인지 모호하다), 그 밖(이 정류장 포함)은 없음.
 */
@Composable
private fun approachTrailing(row: BusApproachRow): AnnotatedString {
    val stops = row.stopsBefore ?: return AnnotatedString("")
    if (row.vehicles.isEmpty()) return AnnotatedString("")
    if (row.vehicles.size >= 2) {
        return AnnotatedString(
            stringResource(R.string.bus_stops_before, stops) + " · " + stringResource(R.string.bus_approach_vehicle_count, row.vehicles.size),
        )
    }
    val full = SpanStyle(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
    val seatText = row.vehicles.map { it.seats }.filter { it != BusSeats.Unknown }.map { seats ->
        when (seats) {
            is BusSeats.Available -> AnnotatedString(stringResource(R.string.bus_seats, seats.count))
            else -> buildAnnotatedString { withStyle(full) { append(stringResource(R.string.bus_seats, 0)) } }
        }
    }
    return buildAnnotatedString {
        append(stringResource(R.string.bus_stops_before, stops))
        seatText.forEach {
            append(" · ")
            append(it)
        }
    }
}

/** 음성: '해양중학교, 버스, 잔여 67석, 4정류장 전' · '해양중학교, 버스 2대, 4정류장 전' · '한양대ERICA, 이 정류장' · '정류장 5개 생략'. */
@Composable
private fun approachRowA11y(row: BusApproachRow): String {
    if (row.isCollapsed) return stringResource(R.string.bus_approach_collapsed_a11y, row.collapsedCount)
    val stops = row.stopsBefore ?: return stringResource(R.string.bus_approach_current_a11y, row.name)
    val parts = mutableListOf(row.name)
    if (row.vehicles.size >= 2) {
        parts += stringResource(R.string.bus_approach_vehicle_count_a11y, row.vehicles.size)
        parts += pluralStringResource(R.plurals.bus_stops_before_a11y, stops, stops)
        return parts.joinToString(", ")
    }
    row.vehicles.forEach { vehicle ->
        parts += stringResource(R.string.bus_approach_bus_a11y)
        when (val seats = vehicle.seats) {
            is BusSeats.Available -> parts += stringResource(R.string.bus_seats_a11y, seats.count)
            BusSeats.Full -> parts += stringResource(R.string.bus_seats_a11y, 0)
            BusSeats.Unknown -> Unit
        }
    }
    parts += pluralStringResource(R.plurals.bus_stops_before_a11y, stops, stops)
    return parts.joinToString(", ")
}

// ───────────────────────── 시트 로딩 · 오류 ─────────────────────────

@Composable
private fun SheetSkeleton() {
    val pulse = rememberSkeletonPulse(durationMillis = 1_600)
    Column(Modifier.padding(top = 12.dp).skeletonPulse(pulse), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        repeat(3) {
            Box(
                Modifier.fillMaxWidth().height(88.dp).clip(RoundedCornerShape(BusCardRadius)).background(MaterialTheme.colorScheme.outlineVariant),
            )
        }
    }
}

@Composable
private fun SheetError(title: String, onRetry: () -> Unit) {
    BusErrorBlock(title, stringResource(R.string.bus_error_body), stringResource(R.string.bus_retry), onRetry, Modifier)
}
