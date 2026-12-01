package app.kobuggi.hyuabot.ui.shuttle

import app.kobuggi.hyuabot.ui.common.compose.isLargeFont
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.hilt.navigation.compose.hiltViewModel
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.ui.bus.BusSheet
import app.kobuggi.hyuabot.ui.bus.BusSheetCard
import app.kobuggi.hyuabot.ui.bus.BusSheetState
import app.kobuggi.hyuabot.ui.bus.BusErrorBlock
import app.kobuggi.hyuabot.ui.bus.clock
import app.kobuggi.hyuabot.ui.common.compose.HyuabotIcons
import app.kobuggi.hyuabot.ui.common.compose.LocalHyuabotColors
import app.kobuggi.hyuabot.ui.common.compose.rememberSkeletonPulse
import app.kobuggi.hyuabot.ui.common.compose.skeletonPulse
import app.kobuggi.hyuabot.service.time.CampusTime
import app.kobuggi.hyuabot.ui.map.MapViewLifecycle
import com.naver.maps.geometry.LatLng
import com.naver.maps.geometry.LatLngBounds
import com.naver.maps.map.CameraUpdate
import com.naver.maps.map.MapView
import com.naver.maps.map.NaverMapOptions
import com.naver.maps.map.overlay.Marker
import com.naver.maps.map.overlay.OverlayImage
import com.naver.maps.map.overlay.PolylineOverlay
import java.time.LocalDateTime

// 정류장 정보 · 정류장 위치(다른 교통편 ⓘ) 시트와 두 시트가 쓰는 정적 지도(DevShuttle4).

// ───────────────────────── 정류장 정보 ─────────────────────────

/**
 * 정류장 정보 시트(보드 ShuttleStopSheet): 지도 184 + 정류장 이름 + 방면별 첫차 · 막차(평일 · 주말).
 * 데이터는 시트 자신의 ViewModel이 `ShuttleStopDialogQuery`로 받는다.
 *
 * @param onTimetable 방면 카드 머리의 '시간표'를 눌렀다. 호스트가 시트를 닫고 시간표 화면으로 이동한다.
 */
@Composable
internal fun ShuttleStopSheet(
    spec: ShuttleStopSpec,
    onTimetable: (ShuttleDirection) -> Unit,
    onDismiss: () -> Unit,
) {
    val viewModel = hiltViewModel<ShuttleStopSheetViewModel>()
    LaunchedEffect(spec.stop) { viewModel.load(spec.stop) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val name = spec.stop.displayName()
    BusSheet(title = stringResource(R.string.shuttle_c_stop_title), onDismiss = onDismiss) {
        ShuttleMap(
            height = 184.dp,
            description = stringResource(R.string.shuttle_c_stop_map_a11y, name),
            stop = spec.stop,
            latitude = spec.latitude,
            longitude = spec.longitude,
            bus = null,
        )
        Text(
            name,
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, lineHeight = 26.sp),
            modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 16.dp).semantics { heading() },
        )
        ShuttleSectionHeader(stringResource(R.string.shuttle_c_stop_section), top = 6.dp)
        when (val current = state) {
            BusSheetState.Loading -> StopSkeleton()
            BusSheetState.Failed -> BusErrorBlock(
                stringResource(R.string.shuttle_c_stop_error),
                stringResource(R.string.shuttle_c_error_body),
                stringResource(R.string.shuttle_c_retry),
                { viewModel.load(spec.stop, force = true) },
            )
            is BusSheetState.Ready -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                current.value.directions.forEach { DirectionSpanCard(it) { onTimetable(it.direction) } }
            }
        }
    }
}

@Composable
private fun spanText(span: ShuttleSpan?): String =
    span?.let { "${it.first.clock()} – ${it.last.clock()}" } ?: stringResource(R.string.shuttle_c_stop_none)

@Composable
private fun DirectionSpanCard(spans: ShuttleDirectionSpans, onTimetable: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val title = stringResource(R.string.shuttle_c_direction_header, spans.direction.displayName())
    val weekday = spanText(spans.weekday)
    val weekend = spanText(spans.weekend)
    val description = stringResource(R.string.shuttle_c_stop_card_a11y, title, weekday, weekend)
    BusSheetCard(Modifier.semantics(mergeDescendants = true) { contentDescription = description }) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp)
                .clickable(role = Role.Button, onClick = onTimetable)
                .padding(start = 16.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(stringResource(R.string.shuttle_c_stop_timetable), style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold), color = scheme.primary)
            Icon(HyuabotIcons.ChevronRight, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(14.dp))
        }
        SpanRow(stringResource(R.string.shuttle_c_stop_weekday), spans.weekday, weekday)
        SpanRow(stringResource(R.string.shuttle_c_stop_weekend), spans.weekend, weekend)
    }
}

@Composable
private fun SpanRow(label: String, span: ShuttleSpan?, text: String) {
    val scheme = MaterialTheme.colorScheme
    ShuttleRowDivider()
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp), modifier = Modifier.weight(1f))
        Text(
            text,
            style = if (span != null) {
                tnum(MaterialTheme.typography.titleSmall)
            } else {
                MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp)
            },
            color = if (span != null) scheme.onSurface else scheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun StopSkeleton() {
    val pulse = rememberSkeletonPulse(durationMillis = 1_600)
    Column(Modifier.skeletonPulse(pulse), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        repeat(3) {
            Box(Modifier.fillMaxWidth().height(132.dp).clip(RoundedCornerShape(ShuttleCardRadius)).background(MaterialTheme.colorScheme.outlineVariant))
        }
    }
}

// ───────────────────────── 정류장 위치(다른 교통편 ⓘ) ─────────────────────────

/**
 * 정류장 위치 시트(보드 ShuttleAlt, 다른 교통편 ⓘ): 셔틀 정류장과 버스 정류장 지도 + 도착 예정 목록.
 *
 * @param onOpenBus [버스 탭에서 자세히 보기]. 호스트가 시트를 닫고 버스 탭으로 이동한다.
 */
@Composable
internal fun ShuttleAltStopSheet(
    spec: ShuttleAltStopSpec,
    onOpenBus: () -> Unit,
    onDismiss: () -> Unit,
) {
    val row = spec.row
    val scheme = MaterialTheme.colorScheme
    val now = remember { CampusTime.now().toLocalDateTime() }
    BusSheet(title = stringResource(R.string.shuttle_c_alt_stop_title), onDismiss = onDismiss) {
        ShuttleMap(
            height = 240.dp,
            description = stringResource(R.string.shuttle_c_alt_map_a11y, row.busStopName),
            stop = spec.shuttleStop,
            latitude = spec.shuttleLatitude,
            longitude = spec.shuttleLongitude,
            bus = row,
        )
        Column(
            modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                row.busStopName,
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, lineHeight = 26.sp),
                maxLines = if (isLargeFont()) 2 else 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                row.label.text(),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        BusSheetCard(Modifier.padding(top = 4.dp)) {
            val arrivals = row.arrivals.filter { it.minutes != null || it.time != null }
            if (arrivals.isEmpty()) {
                Column(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.Center) {
                    Text(stringResource(R.string.shuttle_c_alt_empty_title), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Normal))
                    Text(stringResource(R.string.shuttle_c_alt_empty_body), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                }
            }
            arrivals.forEachIndexed { index, arrival ->
                if (index > 0) ShuttleRowDivider()
                ArrivalRow(arrival, now)
            }
        }
        ShuttleTonalButton(stringResource(R.string.shuttle_c_alt_open_bus), onOpenBus, Modifier.fillMaxWidth().padding(top = 16.dp))
    }
}

@Composable
private fun ArrivalRow(arrival: ShuttleAltArrival, now: LocalDateTime) {
    val scheme = MaterialTheme.colorScheme
    val clock = (arrival.time ?: arrival.minutes?.let { now.toLocalTime().plusMinutes(it.toLong()) })?.clock().orEmpty()
    val detail = listOfNotNull(
        arrival.stopsBefore?.let { stringResource(R.string.shuttle_c_alt_stops_before, it) },
        stringResource(if (arrival.isRealtime) R.string.shuttle_c_alt_realtime else R.string.shuttle_c_alt_record),
    ).joinToString(" · ")
    val minutes = arrival.minutes?.let { stringResource(R.string.shuttle_c_minutes_value, it) }.orEmpty()
    val title = stringResource(R.string.shuttle_c_alt_arrive, clock)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .semantics(mergeDescendants = true) { contentDescription = "$title, $detail, $minutes" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                title,
                style = tnum(MaterialTheme.typography.titleMedium).copy(fontWeight = if (arrival.isRealtime) FontWeight.Bold else FontWeight.Normal),
                color = if (arrival.isRealtime) scheme.onSurface else scheme.onSurfaceVariant,
            )
            Text(detail, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
        Text(
            minutes,
            style = tnum(MaterialTheme.typography.headlineSmall).copy(fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold),
            color = scheme.onSurface,
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.widthIn(min = 52.dp),
        )
    }
}

/**
 * 제스처를 끈 정적 지도. 셔틀 정류장 마커(40dp 원 + 버스 글리프 + 링 4)를 가운데 두고, [bus]가 있으면
 * 버스 정류장 배지 마커와 걷는 길 점선을 더해 두 곳이 다 보이게 맞춘다.
 */
@Composable
private fun ShuttleMap(height: Dp, description: String, stop: ShuttleStop, latitude: Double, longitude: Double, bus: ShuttleAltRow?) {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    val brand = LocalHyuabotColors.current.brandDeep.toArgb()
    val ring = MaterialTheme.colorScheme.surfaceContainer.toArgb()
    val toneColor = bus?.tone?.color()?.toArgb() ?: 0
    val shuttleName = stop.displayName()
    val shuttleCaption = stringResource(R.string.bus_alternative_shuttle_stop)
    val busCaption = stringResource(R.string.bus_alternative_bus_stop)
    val mapView = remember { MapView(context, NaverMapOptions().useTextureView(true)) }
    MapViewLifecycle(mapView)
    LaunchedEffect(mapView, stop, latitude, longitude, bus, dark, brand, ring, toneColor) {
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
            val density = context.resources.displayMetrics.density
            val shuttle = LatLng(latitude, longitude)
            if (bus != null) {
                PolylineOverlay().apply {
                    coords = listOf(shuttle, LatLng(bus.busLatitude, bus.busLongitude))
                    color = brand
                    width = (4 * density).toInt()
                    capType = PolylineOverlay.LineCap.Round
                    setPattern((1 * density).toInt().coerceAtLeast(1), (9 * density).toInt())
                    map = naver
                }
                Marker().apply {
                    position = LatLng(bus.busLatitude, bus.busLongitude)
                    icon = markerImage(context, toneColor, ring, glyph = R.drawable.ic_bus)
                    captionText = bus.busStopName
                    subCaptionText = busCaption
                    map = naver
                }
            }
            Marker().apply {
                position = shuttle
                icon = markerImage(context, brand, ring, glyph = R.drawable.ic_shuttle_bus)
                captionText = shuttleName
                subCaptionText = shuttleCaption
                map = naver
            }
            // 시트 안 지도는 처음에 크기가 0일 수 있어, 크기가 잡힌 뒤(post · 로드 완료) 한 번만 카메라를 맞춘다.
            var framed = false
            fun frame() {
                if (framed) return
                framed = true
                if (bus == null) {
                    naver.moveCamera(CameraUpdate.scrollAndZoomTo(shuttle, STOP_MAP_ZOOM))
                } else {
                    val points = listOf(shuttle, LatLng(bus.busLatitude, bus.busLongitude))
                    naver.moveCamera(CameraUpdate.fitBounds(LatLngBounds.from(points), (64 * density).toInt()))
                }
            }
            mapView.post { frame() }
            naver.addOnLoadListener { frame() }
        }
    }
    Box(
        Modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(ShuttleCardRadius))
            .semantics { contentDescription = description },
    ) {
        AndroidView(
            factory = { mapView.apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS } },
            modifier = Modifier.matchParentSize(),
        )
    }
}

private const val STOP_MAP_ZOOM = 15.0

/** 지도 마커: 40dp 원 + 흰 [glyph](셔틀 · 버스), 둘레에 4dp 링. */
private fun markerImage(context: Context, fill: Int, ring: Int, glyph: Int): OverlayImage {
    val density = context.resources.displayMetrics.density
    val size = 40 * density
    val ringWidth = 4 * density
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val bitmap: Bitmap = createBitmap(size.toInt(), size.toInt())
    val canvas = Canvas(bitmap)
    paint.color = ring
    canvas.drawRoundRect(RectF(0f, 0f, size, size), size / 2, size / 2, paint)
    paint.color = fill
    canvas.drawRoundRect(RectF(ringWidth, ringWidth, size - ringWidth, size - ringWidth), size / 2, size / 2, paint)
    ContextCompat.getDrawable(context, glyph)?.mutate()?.let { drawable ->
        drawable.setTint(AndroidColor.WHITE)
        val inset = (size - 20 * density) / 2
        drawable.setBounds(inset.toInt(), inset.toInt(), (size - inset).toInt(), (size - inset).toInt())
        drawable.draw(canvas)
    }
    return OverlayImage.fromBitmap(bitmap)
}
