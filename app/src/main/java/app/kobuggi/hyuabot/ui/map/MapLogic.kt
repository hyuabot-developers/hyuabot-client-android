package app.kobuggi.hyuabot.ui.map

/** 지도에 보이는 건물. 서버 응답(MapPageQuery)에서 필요한 값만 옮긴다. */
data class MapBuilding(
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val url: String? = null,
    /** 건물이 아닌 핀(문의하기의 사무실). 건물 목록에서 찾지 않고 '강의실 보기'도 두지 않는다. */
    val standalone: Boolean = false,
)

/** 지도 화면 모드. 안내 시트는 모드가 아니라 위에 겹치는 시트라 상태의 `guideOpen`으로 따로 둔다. 목록의 큰 단계는 시트 단계(`listExpanded`)다. */
enum class MapMode { Browse, Building, Searching, Result }

/** 지도 카메라 이동 요청. [id]가 바뀔 때만 한 번 실행한다. [zoom]이 null이면 줌은 그대로 두고 중심만 옮긴다. */
data class CameraRequest(val id: Long, val latitude: Double, val longitude: Double, val zoom: Double?)

/** 마지막으로 본 카메라. 화면을 다시 만들 때(회전 등) 같은 자리에서 시작한다. */
data class CameraPosition(val latitude: Double, val longitude: Double, val zoom: Double)

/** 지도에 그릴 핀 하나. [key]는 건물 이름이다. [label]은 핀 아래 이름 (결과 핀은 '제3공학관 304호'). */
data class MapMarkerSpec(
    val key: String,
    val latitude: Double,
    val longitude: Double,
    val label: String,
    val selected: Boolean,
)

/** [clustered]는 묶어도 되는 핀, [selected]는 묶지 않고 항상 보이는 핀(결과 모드에서는 이 핀 하나뿐). */
data class MapMarkerPlan(val clustered: List<MapMarkerSpec>, val selected: MapMarkerSpec?)

/**
 * 검색 결과. 건물 칸은 이름이 검색어를 포함하는 건물, 강의실 칸은 찾은 강의실이다.
 * [roomCount]는 찾은 강의실 수로, 기기 안 검색이 [rooms]를 앞의 일부만 돌려줄 때 그보다 크다.
 */
data class MapSearchResults(val buildings: List<MapBuilding>, val rooms: List<RoomItem>, val roomCount: Int = rooms.size) {
    val isEmpty: Boolean get() = buildings.isEmpty() && rooms.isEmpty()
}

/** 지도 화면의 순수 계산. Android에 기대지 않아 단위 테스트로 검증한다. */
object MapLogic {
    const val CAMPUS_LATITUDE = 37.29753535479288
    const val CAMPUS_LONGITUDE = 126.83544659517665

    /** iOS 거리값(캠퍼스 중심 4000m · 강의실 2000m)을 네이버 줌 레벨로 근사한 값. 두 값은 한 단계(2배) 차이다. */
    const val CAMPUS_ZOOM = 16.0
    const val RESULT_ZOOM = 17.0
    const val MAX_CLUSTER_ZOOM = 18.0
    const val SEARCH_DEBOUNCE_MS = 300L
    const val CLUSTER_ZOOM_STEP = 1.5

    /** 시트 높이: 작은 단계(핸들 44 + 검색 줄 64 + 목록 머리·2줄 = 260)와 큰 단계가 앱 바 아래에 남기는 간격. */
    const val COLLAPSED_SHEET_DP = 260
    const val EXPANDED_TOP_GAP_DP = 8

    /** iOS MapRegionLogic.isUsable: 좌표가 유효하고 영역이 뒤집히지 않았으며 1도 미만일 때만 건물을 조회한다. */
    fun isRegionUsable(north: Double, south: Double, west: Double, east: Double): Boolean =
        north in -90.0..90.0 && south in -90.0..90.0 && west in -180.0..180.0 && east in -180.0..180.0 &&
            north > south && east > west && north - south < 1 && east - west < 1

    fun isSearchVisible(keyword: String): Boolean = keyword.isNotBlank()

    /** 안내 페이지 주소. 비었으면 null(버튼 비활성), 스킴이 없으면 https를 붙인다. */
    fun guideUrl(url: String?): String? {
        val trimmed = url?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) trimmed else "https://$trimmed"
    }

    /** '304호 컴퓨터실습실'. 이름에 이미 호수가 들어 있으면 호수만 쓴다 (iOS cardTitle). [numberText]는 '304호'. */
    fun roomTitle(numberText: String, number: String, name: String): String {
        val trimmed = name.trim()
        if (trimmed.isEmpty() || trimmed.contains(numberText) || trimmed.contains(number)) return numberText
        return "$numberText $trimmed"
    }

    /** 결과 핀 이름: '제3공학관 304호'. */
    fun resultLabel(building: String, numberText: String): String = "${building.trim()} $numberText".trim()

    /** 검색어를 포함하는 건물 (대소문자 무시, 앞뒤 공백 무시). */
    fun matchBuildings(keyword: String, buildings: List<MapBuilding>): List<MapBuilding> {
        val key = keyword.trim()
        if (key.isEmpty()) return emptyList()
        return buildings.filter { it.name.contains(key, ignoreCase = true) }
    }

    /** 검색 응답(건물과 그 안의 강의실)을 화면용 결과로 바꾼다. 같은 건물이 둘 나와도 한 번만 보인다. */
    fun searchResults(keyword: String, found: List<MapBuilding>, rooms: List<RoomItem>): MapSearchResults =
        MapSearchResults(matchBuildings(keyword, found.distinctBy { it.name }), rooms)

    /**
     * 핀 계획. 결과 모드면 선택 핀 하나뿐이고, 아니면 보이는 건물 모두를 묶음 대상으로 두되 선택한 건물은 묶음에서 빼
     * 항상 보이게 한다(영역 밖으로 나가도 유지).
     */
    fun markerPlan(
        buildings: List<MapBuilding>,
        selected: MapBuilding?,
        result: RoomItem?,
        numberText: (String) -> String,
    ): MapMarkerPlan {
        if (result != null) {
            val pin = MapMarkerSpec(
                key = result.building,
                latitude = result.latitude,
                longitude = result.longitude,
                label = resultLabel(result.building, numberText(result.number)),
                selected = true,
            )
            return MapMarkerPlan(emptyList(), pin)
        }
        val clustered = buildings.filter { it.name != selected?.name }.map { it.toSpec(selected = false) }
        return MapMarkerPlan(clustered, selected?.toSpec(selected = true))
    }

    private fun MapBuilding.toSpec(selected: Boolean) =
        MapMarkerSpec(key = name, latitude = latitude, longitude = longitude, label = name, selected = selected)

    /** 묶음 핀 숫자. 99를 넘으면 '99+'. */
    fun clusterLabel(size: Int): String = if (size > 99) "99+" else size.toString()

    /** 묶음을 눌렀을 때 확대할 줌. */
    fun nextClusterZoom(current: Double): Double = (current + CLUSTER_ZOOM_STEP).coerceAtMost(MAX_CLUSTER_ZOOM)

    /** 중심 버튼이 가는 곳: 결과 모드면 강의실, 아니면 캠퍼스 중심. */
    fun recenterTarget(result: RoomItem?): CameraPosition =
        if (result != null) {
            CameraPosition(result.latitude, result.longitude, RESULT_ZOOM)
        } else {
            CameraPosition(CAMPUS_LATITUDE, CAMPUS_LONGITUDE, CAMPUS_ZOOM)
        }

    /** 시트 큰 단계의 높이(dp). 화면 높이에서 앱 바 + 간격을 뺀다. 작은 화면에서도 작은 단계보다는 크다. */
    fun expandedSheetHeight(screenHeightDp: Float, appBarDp: Float): Float =
        (screenHeightDp - appBarDp - EXPANDED_TOP_GAP_DP).coerceAtLeast(COLLAPSED_SHEET_DP.toFloat() + 1f)
}

/** 마지막 요청만 반영하는 문. 요청을 시작할 때 [begin]으로 번호를 받고, 응답이 왔을 때 [isCurrent]가 true인 것만 쓴다 (iOS MapRequestGate). */
class RequestGate {
    private var current = 0

    fun begin(): Int {
        current += 1
        return current
    }

    fun invalidate() {
        current += 1
    }

    fun isCurrent(token: Int): Boolean = token == current
}
