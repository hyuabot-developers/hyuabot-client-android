package app.kobuggi.hyuabot.ui.map

import android.content.ComponentCallbacks2
import android.content.res.Configuration
import android.graphics.PointF
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.kobuggi.hyuabot.service.translation.DynamicTextTranslator
import app.kobuggi.hyuabot.ui.commuter.GeoPoint
import com.naver.maps.geometry.LatLng
import com.naver.maps.map.CameraUpdate
import com.naver.maps.map.MapView
import com.naver.maps.map.NaverMap
import com.naver.maps.map.clustering.ClusterMarkerInfo
import com.naver.maps.map.clustering.Clusterer
import com.naver.maps.map.clustering.ClusteringKey
import com.naver.maps.map.clustering.LeafMarkerInfo
import com.naver.maps.map.overlay.Marker

/** 지도에 보이는 영역과 카메라. [CampusNaverMap]이 카메라가 멈출 때마다 알려 준다. */
data class MapViewport(val north: Double, val south: Double, val west: Double, val east: Double, val camera: CameraPosition)

private class BuildingClusterKey(val spec: MapMarkerSpec) : ClusteringKey {
    private val latLng = LatLng(spec.latitude, spec.longitude)
    override fun getPosition(): LatLng = latLng
}

/**
 * 네이버 지도를 Compose에 올린다 (AndroidView + MapView 생명주기 전달).
 * 핀은 [plan]대로 그린다: 묶음 대상은 Clusterer, 선택 핀은 묶음 밖의 마커 하나.
 * [topPaddingDp]·[bottomPaddingDp]는 앱 바와 시트가 가리는 만큼이라, 가려지지 않은 영역이 '지도에 보이는 영역'이 된다.
 */
@Composable
fun CampusNaverMap(
    plan: MapMarkerPlan,
    camera: CameraRequest?,
    userLocation: GeoPoint?,
    initialCamera: CameraPosition?,
    topPaddingDp: Float,
    bottomPaddingDp: Float,
    onMarkerClick: (String) -> Unit,
    onCameraIdle: (MapViewport) -> Unit,
    onCameraConsumed: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    val mapView = remember { MapView(context) }
    var naverMap by remember { mutableStateOf<NaverMap?>(null) }
    MapViewLifecycle(mapView)
    AndroidView(factory = { mapView }, modifier = modifier)

    val density = LocalDensity.current.density
    val resources = LocalResources.current
    val bitmaps = remember(dark) { MapMarkerBitmaps(context, dark) }
    var translationTick by remember { mutableIntStateOf(0) }
    val requestedTranslations = remember { mutableSetOf<String>() }
    val currentOnMarkerClick by rememberUpdatedState(onMarkerClick)
    val currentOnCameraIdle by rememberUpdatedState(onCameraIdle)

    LaunchedEffect(mapView) { mapView.getMapAsync { naverMap = it } }

    // 지도 설정: 회전·기울임 끔, 지도 위 글자(POI)는 숨기고, 다크 모드는 지도 야간 스타일을 따른다.
    DisposableEffect(naverMap, dark) {
        naverMap?.let { map ->
            map.uiSettings.apply {
                isRotateGesturesEnabled = false
                isTiltGesturesEnabled = false
                isZoomControlEnabled = false
                isCompassEnabled = false
                isScaleBarEnabled = false
                isLocationButtonEnabled = false
            }
            map.mapType = NaverMap.MapType.Basic
            map.isNightModeEnabled = dark
            map.symbolScale = 0f
        }
        onDispose { }
    }

    DisposableEffect(naverMap, topPaddingDp, bottomPaddingDp) {
        naverMap?.let { map ->
            map.setContentPadding(0, (topPaddingDp * density).toInt(), 0, (bottomPaddingDp * density).toInt())
            // 지도 로고는 시트 작은 단계 바로 위 8dp에 둔다. 로고 여백은 위의 콘텐츠 패딩 안쪽에서 재므로 시트 높이를 다시 더하지 않는다.
            map.uiSettings.setLogoMargin((12 * density).toInt(), 0, 0, (8 * density).toInt())
        }
        onDispose { }
    }

    DisposableEffect(naverMap) {
        val map = naverMap
        var listener: NaverMap.OnCameraIdleListener? = null
        var loadListener: NaverMap.OnLoadListener? = null
        var initialIdle: Runnable? = null
        if (map != null) {
            val start = initialCamera ?: MapLogic.recenterTarget(null)
            map.moveCamera(CameraUpdate.scrollAndZoomTo(LatLng(start.latitude, start.longitude), start.zoom))
            val idle = NaverMap.OnCameraIdleListener {
                val bounds = map.contentBounds
                val position = map.cameraPosition
                currentOnCameraIdle(
                    MapViewport(
                        north = bounds.northLatitude,
                        south = bounds.southLatitude,
                        west = bounds.westLongitude,
                        east = bounds.eastLongitude,
                        camera = CameraPosition(position.target.latitude, position.target.longitude, position.zoom),
                    ),
                )
            }
            map.addOnCameraIdleListener(idle)
            listener = idle
            // 처음 카메라가 이미 그 자리라면 idle 이벤트가 오지 않으므로, 지도가 다 올라온 뒤 한 번 직접 알린다.
            loadListener = NaverMap.OnLoadListener { idle.onCameraIdle() }.also { map.addOnLoadListener(it) }
            initialIdle = Runnable { idle.onCameraIdle() }.also { mapView.post(it) }
        }
        onDispose {
            listener?.let { map?.removeOnCameraIdleListener(it) }
            loadListener?.let { map?.removeOnLoadListener(it) }
            initialIdle?.let { mapView.removeCallbacks(it) }
        }
    }

    // 내 위치 파란 점. 위치를 한 번 얻은 뒤부터 보인다.
    DisposableEffect(naverMap, userLocation) {
        val overlay = naverMap?.locationOverlay
        if (overlay != null && userLocation != null) {
            overlay.position = LatLng(userLocation.latitude, userLocation.longitude)
            overlay.isVisible = true
        }
        onDispose { }
    }

    LaunchedEffect(camera?.id, naverMap) {
        val map = naverMap
        if (camera != null && map != null) {
            val target = LatLng(camera.latitude, camera.longitude)
            val zoom = camera.zoom
            map.moveCamera(if (zoom != null) CameraUpdate.scrollAndZoomTo(target, zoom) else CameraUpdate.scrollTo(target))
            onCameraConsumed(camera.id)
        }
    }

    // 핀 그리기. 건물 이름은 앱 언어로 번역한 것(캐시가 없으면 원문 먼저)을 쓰고, 번역이 도착하면 다시 그린다.
    DisposableEffect(naverMap, plan, dark, translationTick) {
        val map = naverMap
        fun labelOf(spec: MapMarkerSpec): String {
            if (requestedTranslations.add(spec.label)) {
                DynamicTextTranslator.translateText(resources, spec.label) {
                    bitmaps.clear()
                    translationTick += 1
                }
            }
            return DynamicTextTranslator.cachedOrOriginal(resources, spec.label)
        }

        fun style(marker: Marker, icon: MarkerIcon) {
            marker.icon = icon.image
            marker.width = Marker.SIZE_AUTO
            marker.height = Marker.SIZE_AUTO
            marker.anchor = PointF(0.5f, icon.anchorY)
            marker.captionText = ""
            marker.subCaptionText = ""
            marker.isHideCollidedSymbols = false
            marker.isHideCollidedCaptions = true
        }

        var clusterer: Clusterer<BuildingClusterKey>? = null
        var selectedMarker: Marker? = null
        if (map != null) {
            val built = Clusterer.Builder<BuildingClusterKey>()
                .leafMarkerUpdater { info: LeafMarkerInfo, marker: Marker ->
                    val spec = (info.key as BuildingClusterKey).spec
                    marker.position = info.position
                    style(marker, bitmaps.building(labelOf(spec), selected = false))
                    marker.setOnClickListener {
                        currentOnMarkerClick(spec.key)
                        true
                    }
                }
                .clusterMarkerUpdater { info: ClusterMarkerInfo, marker: Marker ->
                    marker.position = info.position
                    style(marker, bitmaps.cluster(info.size))
                    marker.setOnClickListener {
                        map.moveCamera(CameraUpdate.scrollAndZoomTo(info.position, MapLogic.nextClusterZoom(map.cameraPosition.zoom)))
                        true
                    }
                }
                .build()
            built.map = map
            built.addAll(plan.clustered.associate { BuildingClusterKey(it) to it })
            clusterer = built
            plan.selected?.let { spec ->
                selectedMarker = Marker().apply {
                    position = LatLng(spec.latitude, spec.longitude)
                    style(this, bitmaps.building(labelOf(spec), selected = true))
                    zIndex = 10
                    setOnClickListener { true }
                    this.map = map
                }
            }
        }
        onDispose {
            selectedMarker?.map = null
            clusterer?.clear()
            clusterer?.map = null
        }
    }
}

/** MapView는 Fragment처럼 생명주기 호출을 직접 받아야 한다: 생성·시작·재개·일시정지·정지·소멸과 메모리 부족을 전달한다. */
@Composable
internal fun MapViewLifecycle(mapView: MapView) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val context = LocalContext.current
    DisposableEffect(lifecycle, mapView) {
        var created = false
        var started = false
        var resumed = false
        var destroyed = false
        fun pause() {
            if (resumed) {
                resumed = false
                mapView.onPause()
            }
        }
        fun stop() {
            pause()
            if (started) {
                started = false
                mapView.onStop()
            }
        }
        fun destroy() {
            stop()
            if (created && !destroyed) {
                destroyed = true
                runCatching { mapView.onDestroy() }
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_CREATE -> if (!created) {
                    created = true
                    mapView.onCreate(null)
                }
                Lifecycle.Event.ON_START -> if (created && !started) {
                    started = true
                    mapView.onStart()
                }
                Lifecycle.Event.ON_RESUME -> if (started && !resumed) {
                    resumed = true
                    mapView.onResume()
                }
                Lifecycle.Event.ON_PAUSE -> pause()
                Lifecycle.Event.ON_STOP -> stop()
                Lifecycle.Event.ON_DESTROY -> destroy()
                else -> Unit
            }
        }
        val callbacks = object : ComponentCallbacks2 {
            override fun onConfigurationChanged(newConfig: Configuration) = Unit

            @Deprecated("Deprecated in Java")
            override fun onLowMemory() {
                if (created && !destroyed) mapView.onLowMemory()
            }

            override fun onTrimMemory(level: Int) = Unit
        }
        lifecycle.addObserver(observer)
        context.registerComponentCallbacks(callbacks)
        onDispose {
            lifecycle.removeObserver(observer)
            context.unregisterComponentCallbacks(callbacks)
            destroy()
        }
    }
}
