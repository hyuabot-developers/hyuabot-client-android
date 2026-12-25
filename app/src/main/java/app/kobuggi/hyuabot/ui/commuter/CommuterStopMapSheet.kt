package app.kobuggi.hyuabot.ui.commuter

import app.kobuggi.hyuabot.ui.common.compose.sheetHandleLabel
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.ui.common.compose.sheetTitle
import app.kobuggi.hyuabot.ui.map.MapMarkerBitmaps
import app.kobuggi.hyuabot.ui.map.MapViewLifecycle
import com.naver.maps.geometry.LatLng
import com.naver.maps.map.CameraUpdate
import com.naver.maps.map.MapView
import com.naver.maps.map.NaverMapOptions
import com.naver.maps.map.overlay.Marker

/**
 * 정류장 위치 시트: 앱에 내장된 네이버 지도에 그 정류장을 핀으로 보여 준다.
 * 지도는 위치만 보여 주므로 움직이지 않게 하고, 시트는 아래로 끌거나 바깥 · 뒤로로 닫는다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommuterStopMapSheet(stop: CommuterStop, onDismiss: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val dark = isSystemInDarkTheme()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = scheme.surfaceContainer,
        scrimColor = Color.Black.copy(alpha = if (dark) 0.48f else 0.2f),
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        dragHandle = {
            Box(
                Modifier
                    .sheetHandleLabel()
                    .padding(top = 16.dp, bottom = 12.dp)
                    .size(width = 32.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(scheme.outline),
            )
        },
    ) {
        Column(modifier = Modifier.navigationBarsPadding().padding(bottom = 20.dp)) {
            Box(modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 12.dp)) {
                Column(
                    modifier = Modifier.align(Alignment.CenterStart).padding(end = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        stop.name,
                        // 다른 시트 제목(BusSheetScaffold · 건물 안내 등)과 같은 sheetTitle(20/26) · 여백 20.
                        style = MaterialTheme.typography.sheetTitle,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() },
                    )
                    if (stop.detail.isNotEmpty()) {
                        Text(stop.detail, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                    }
                }
            }
            StopMap(stop, dark, Modifier.padding(horizontal = 20.dp))
        }
    }
}

@Composable
private fun StopMap(stop: CommuterStop, dark: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val description = stringResource(R.string.commuter_map_a11y, stop.name)
    val mapView = remember { MapView(context, NaverMapOptions().useTextureView(true)) }
    MapViewLifecycle(mapView)
    val fontScale = LocalConfiguration.current.fontScale
    val bitmaps = remember(dark) { MapMarkerBitmaps(context, dark) }
    val marker = remember { Marker() }
    DisposableEffect(marker) { onDispose { marker.map = null } }
    LaunchedEffect(mapView, stop, dark, fontScale) {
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
            val position = LatLng(stop.latitude, stop.longitude)
            naver.moveCamera(CameraUpdate.scrollAndZoomTo(position, 16.0))
            val icon = bitmaps.busStop(stop.name, maxLabelDp = 280f * fontScale.coerceAtLeast(1f))
            marker.position = position
            marker.icon = icon.image
            marker.width = Marker.SIZE_AUTO
            marker.height = Marker.SIZE_AUTO
            marker.anchor = android.graphics.PointF(0.5f, icon.anchorY)
            marker.isHideCollidedSymbols = true
            marker.map = naver
        }
    }
    AndroidView(
        factory = { mapView.apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS } },
        modifier = modifier
            .fillMaxWidth()
            .height(360.dp)
            .clip(RoundedCornerShape(16.dp))
            .semantics { contentDescription = description },
    )
}
