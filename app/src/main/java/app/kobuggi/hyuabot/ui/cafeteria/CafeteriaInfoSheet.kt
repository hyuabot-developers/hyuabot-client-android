package app.kobuggi.hyuabot.ui.cafeteria

import android.graphics.PointF
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.service.time.MealPeriod
import app.kobuggi.hyuabot.ui.common.compose.LocalHyuabotColors
import app.kobuggi.hyuabot.ui.common.compose.sectionHeaderStyle
import app.kobuggi.hyuabot.ui.map.MapMarkerBitmaps
import app.kobuggi.hyuabot.ui.map.MapViewLifecycle
import com.naver.maps.geometry.LatLng
import com.naver.maps.map.CameraUpdate
import com.naver.maps.map.MapView
import com.naver.maps.map.NaverMapOptions
import com.naver.maps.map.overlay.Marker
import kotlinx.coroutines.launch

private val SheetGutter = 24.dp
private val GroupGutter = 20.dp
private val RowMin = 48.dp

/** 시트 제목 · 섹션 머리의 왼쪽 여백: 묶음 카드 안쪽 글자선(20 + 12)에 맞춘다. */
private val HeaderInset = GroupGutter + 12.dp

/**
 * 식당 하나의 오늘 운영 시간(과 좌표가 있으면 위치)을 보여 주는 시트.
 *
 * @param source 오늘 기준 식당 값. 고른 날짜와 상관없이 항상 오늘 값이다.
 * @param nowMinutes 지금 시각(0시부터 지난 분). 운영 중 · 곧 마감 배지를 정한다.
 * @param onDismiss X · scrim · 아래로 끌기 · 뒤로가 모두 여기로 온다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CafeteriaInfoSheet(source: CafeteriaSource, nowMinutes: Int, onOpenMap: () -> Unit, onDismiss: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val name = stringResource(cafeteriaNameRes(source.seq))
    val paneTitle = stringResource(R.string.cafeteria_sheet_title_a11y, name)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = scheme.surfaceContainer,
        tonalElevation = 0.dp,
        dragHandle = { Box(Modifier.padding(top = 12.dp, bottom = 4.dp).size(width = 32.dp, height = 4.dp).clip(RoundedCornerShape(2.dp)).background(scheme.outline)) },
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(bottom = 10.dp)
                .semantics { this.paneTitle = paneTitle },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = HeaderInset, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    name,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                val close = stringResource(R.string.cafeteria_sheet_close)
                IconButton(
                    onClick = { scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() } },
                    modifier = Modifier.size(48.dp).semantics { contentDescription = close },
                ) {
                    Icon(CafeteriaIcons.Close, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(24.dp))
                }
            }
            SheetHeader(stringResource(R.string.cafeteria_sheet_hours), top = 8.dp)
            HoursGroup(source, nowMinutes)
            if (source.hasLocation) {
                SheetHeader(stringResource(R.string.cafeteria_sheet_location), top = 20.dp)
                LocationGroup(source, name, onOpenMap)
            }
        }
    }
}

@Composable
private fun SheetHeader(title: String, top: Dp) {
    Text(
        title,
        style = sectionHeaderStyle(),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = HeaderInset, end = SheetGutter, top = top, bottom = 6.dp).semantics { heading() },
    )
}

@Composable
private fun HoursGroup(source: CafeteriaSource, nowMinutes: Int) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier
            .padding(horizontal = GroupGutter)
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(LocalHyuabotColors.current.sheetCard),
    ) {
        MealPeriod.entries.forEachIndexed { index, meal ->
            if (index > 0) HorizontalDivider(Modifier.padding(start = 16.dp), thickness = 1.dp, color = scheme.outlineVariant)
            val running = source.runningTime(meal)
            val time = CafeteriaDisplayLogic.timeRangeText(running)
            // 운영 중 · 곧 마감일 때만 배지를 보여 준다.
            val status = CafeteriaDisplayLogic.cardStatus(running, nowMinutes)
                ?.takeIf { it == CafeteriaCardStatus.Open || it == CafeteriaCardStatus.ClosingSoon }
            val mealLabel = stringResource(meal.labelRes)
            val timeLabel = time ?: stringResource(R.string.cafeteria_sheet_closed)
            val rowSpoken = stringResource(R.string.cafeteria_sheet_row_a11y, mealLabel, timeLabel)
            val spoken = status?.let { rowSpoken + ", " + stringResource(statusLabelRes(it)) } ?: rowSpoken
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = RowMin)
                    .padding(horizontal = 16.dp)
                    .semantics(mergeDescendants = true) { contentDescription = spoken },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(mealLabel, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Normal), modifier = Modifier.weight(1f))
                status?.let { StatusBadge(it) }
                Text(
                    timeLabel,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Normal, fontFeatureSettings = TABULAR_NUMBERS),
                    color = if (time != null) scheme.onSurface else scheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun LocationGroup(source: CafeteriaSource, name: String, onOpenMap: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier
            .padding(horizontal = GroupGutter)
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(LocalHyuabotColors.current.sheetCard),
    ) {
        StaticMap(source, name)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = RowMin)
                .clickable(role = Role.Button, onClick = onOpenMap)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                stringResource(R.string.cafeteria_sheet_map_link),
                style = MaterialTheme.typography.titleSmall,
                color = scheme.primary,
                modifier = Modifier.weight(1f),
            )
            Icon(CafeteriaIcons.ChevronRight, contentDescription = null, tint = LocalHyuabotColors.current.iconTertiary, modifier = Modifier.size(14.dp))
        }
    }
}

/** 148 높이 정적 지도(네이버 지도 라이트 모드). 통학버스 정류장과 같은 원형 핀 + 이름. */
@Composable
private fun StaticMap(source: CafeteriaSource, name: String) {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    val mapView = remember { MapView(context, NaverMapOptions().liteModeEnabled(true).useTextureView(true)) }
    MapViewLifecycle(mapView)
    val bitmaps = remember(dark) { MapMarkerBitmaps(context, dark) }
    val marker = remember { Marker() }
    DisposableEffect(marker) { onDispose { marker.map = null } }
    LaunchedEffect(mapView, source.latitude, source.longitude, dark, name) {
        mapView.getMapAsync { naver ->
            naver.uiSettings.apply {
                setAllGesturesEnabled(false)
                isZoomControlEnabled = false
                isCompassEnabled = false
                isScaleBarEnabled = false
                isLocationButtonEnabled = false
            }
            naver.isNightModeEnabled = dark
            val position = LatLng(source.latitude, source.longitude)
            naver.moveCamera(CameraUpdate.scrollAndZoomTo(position, 15.5))
            val icon = bitmaps.restaurant(name, maxLabelDp = 280f * context.resources.configuration.fontScale.coerceAtLeast(1f))
            marker.position = position
            marker.icon = icon.image
            marker.width = Marker.SIZE_AUTO
            marker.height = Marker.SIZE_AUTO
            marker.anchor = PointF(0.5f, icon.anchorY)
            marker.isHideCollidedSymbols = true
            marker.map = naver
        }
    }
    AndroidView(
        factory = { mapView.apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS } },
        modifier = Modifier.fillMaxWidth().height(148.dp).clearAndSetSemantics { contentDescription = name },
    )
}
