package app.kobuggi.hyuabot.ui.map

/** 건물 목록(MapBuildingCatalogQuery)의 강의실 하나. 검색용 소문자 값은 한 번만 만들어 둔다. */
data class CatalogRoom(val name: String, val number: String) {
    val nameKey: String = name.lowercase()
    val numberKey: String = number.trim().lowercase()
}

/** 건물 목록의 건물 하나. [key]는 서버 seq이고, seq가 비었으면 이름이다. */
data class CatalogBuilding(
    val key: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val url: String?,
    val rooms: List<CatalogRoom>,
) {
    val nameKey: String = name.lowercase()

    /** 공백을 뺀 이름('ERICA 컨벤션센터' → 'erica컨벤션센터'). */
    val compactKey: String = nameKey.filterNot { it.isWhitespace() }

    fun toBuilding(): MapBuilding = MapBuilding(name, latitude, longitude, url)

    fun toItem(room: CatalogRoom): RoomItem = RoomItem(room.name, room.number, name, latitude, longitude, url)
}

/** 한 층과 그 층의 강의실(호수 순). [floor]는 정렬 값이다: 지하 -1 · 1~9층 · M층 100 · 기타 1000. */
data class MapFloorRooms(val floor: Int, val rooms: List<CatalogRoom>)

/** 최근 검색 하나. [building]은 건물 키, [room]은 호수(건물이면 null). 강의실 seq는 서버가 다시 읽을 때마다 바뀌어 쓰지 않는다. */
data class MapRecent(val building: String, val room: String? = null)

/** 건물 목록에서 찾은 최근 검색. 화면에 그릴 때 만든다. */
sealed interface MapRecentItem {
    data class Building(val building: MapBuilding) : MapRecentItem
    data class Room(val room: RoomItem) : MapRecentItem
}

/** 선택 블록에 보일 것. [roomsVisible]이 false면 오늘과 같은 모양('건물 안내 보기' 하나)이다. */
data class MapSelectionInfo(
    val guideUrl: String? = null,
    val roomsVisible: Boolean = false,
    val roomsEnabled: Boolean = false,
    /** 강의실도 안내 페이지도 없는 건물: 버튼 대신 '등록된 내부 정보가 없습니다'. */
    val noInfo: Boolean = false,
)

/** 건물 목록으로 하는 순수 계산: 층 나누기 · 기기 안 검색 · 최근 검색 (iOS와 같은 규칙). */
object MapCatalogLogic {
    const val FLOOR_BASEMENT = -1
    const val FLOOR_MEZZANINE = 100
    const val FLOOR_OTHER = 1000
    const val ROOM_LIMIT = 200
    const val RECENT_LIMIT = 10

    /** 건물 목록을 다시 받는 간격(24시간). */
    const val CATALOG_TTL_MS = 24L * 60 * 60 * 1000

    private const val RANK_EXACT = 0
    private const val RANK_PREFIX = 1
    private const val RANK_NAME = 2
    private const val RANK_NONE = 3
    private const val RECENT_FIELD = '\t'
    private const val RECENT_ENTRY = '\n'

    private val LEVEL = Regex("^([0-9])[0-9][0-9]([^0-9].*)?$")
    private val SPACES = Regex("\\s+")

    /** 건물 키: seq가 있으면 seq, 없으면 이름. */
    fun buildingKey(seq: String?, name: String): String = seq?.trim().orEmpty().ifEmpty { name }

    // ───────────── 층 ─────────────

    /** 호수로 층을 정한다: 'B01' 지하 · '301-1' 3층 · 'M01' M층 · 그 밖('01~22')은 기타. */
    fun floor(number: String): Int {
        val trimmed = number.trim()
        if (trimmed.startsWith("b", ignoreCase = true)) return FLOOR_BASEMENT
        val level = LEVEL.matchEntire(trimmed)?.groupValues?.get(1)?.toInt()
        if (level != null && level > 0) return level
        if (trimmed.length > 1 && trimmed[0].equals('m', ignoreCase = true) && trimmed[1] in '0'..'9') return FLOOR_MEZZANINE
        return FLOOR_OTHER
    }

    /** 강의실이 있는 층만, 층 순서대로. 층 안에서는 호수 순이다. 호수와 이름이 모두 같은 강의실은 하나만 둔다(목록의 키가 겹치지 않게). */
    fun floors(building: CatalogBuilding): List<MapFloorRooms> =
        building.rooms.distinct().groupBy { floor(it.number) }
            .map { (floor, rooms) -> MapFloorRooms(floor, rooms.sortedWith { a, b -> compareNumbers(a.number, b.number) }) }
            .sortedBy { it.floor }

    /** 강의실 보기를 열 때의 층: 고른 강의실이 있으면 그 층, 없으면 1층, 1층이 없으면 첫 층. */
    fun initialFloor(floors: List<MapFloorRooms>, roomNumber: String?): Int {
        val wanted = roomNumber?.let { floor(it) }
        return when {
            wanted != null && floors.any { it.floor == wanted } -> wanted
            floors.any { it.floor == 1 } -> 1
            else -> floors.firstOrNull()?.floor ?: FLOOR_OTHER
        }
    }

    /** 호수 순서: 앞쪽 숫자를 수로 견주고('101' < '1001'), 같으면 나머지를 글자로 견준다('101' < '101-1' < '102'). */
    fun compareNumbers(a: String, b: String): Int {
        val left = a.trim()
        val right = b.trim()
        val leftDigits = left.takeWhile { it in '0'..'9' }
        val rightDigits = right.takeWhile { it in '0'..'9' }
        // 숫자로 시작하지 않는 호수('B01' · 'M01')는 숫자로 시작하는 호수 앞에 둔다.
        if (leftDigits.isEmpty() != rightDigits.isEmpty()) return if (leftDigits.isEmpty()) -1 else 1
        val leftValue = leftDigits.trimStart('0')
        val rightValue = rightDigits.trimStart('0')
        if (leftValue.length != rightValue.length) return leftValue.length.compareTo(rightValue.length)
        val byValue = leftValue.compareTo(rightValue)
        if (byValue != 0) return byValue
        val byRest = left.substring(leftDigits.length).compareTo(right.substring(rightDigits.length))
        return if (byRest != 0) byRest else left.compareTo(right)
    }

    // ───────────── 검색 ─────────────

    /** 검색어 정리: 앞뒤 공백을 떼고 소문자로 바꾸고 가운데 공백은 하나로 줄인다. */
    fun normalize(keyword: String): String = keyword.trim().lowercase().replace(SPACES, " ")

    /**
     * 기기 안 검색. 건물은 이름에 검색어가 들어 있는 건물(공백을 뺀 값으로도 견준다), 강의실은 이름 · 호수 · '건물 + 강의실'로 찾는다.
     * 강의실은 호수가 똑같은 것 → 호수가 검색어로 시작하는 것 → 이름이 맞는 것 순서이고, 같은 묶음 안에서는 건물 목록 순서 · 호수 순이다.
     * 강의실은 [ROOM_LIMIT]개까지만 돌려주고 실제 개수는 [MapSearchResults.roomCount]에 둔다.
     */
    fun search(keyword: String, catalog: List<CatalogBuilding>): MapSearchResults {
        val key = normalize(keyword)
        if (key.isEmpty()) return MapSearchResults(emptyList(), emptyList())
        val compact = key.replace(" ", "")
        val buildings = catalog.filter { it.nameKey.contains(key) || it.compactKey.contains(compact) }
            .distinctBy { it.name }
            .map { it.toBuilding() }

        // '제5공학관 301': 마지막 공백 앞은 건물, 뒤는 강의실.
        val split = key.lastIndexOf(' ')
        val splitBuilding = if (split > 0) key.substring(0, split).replace(" ", "") else ""
        val splitRoom = if (split > 0) key.substring(split + 1) else ""

        val matches = mutableListOf<RoomMatch>()
        catalog.forEachIndexed { index, building ->
            val parts = mutableListOf(key)
            if (splitBuilding.isNotEmpty() && building.compactKey.contains(splitBuilding)) parts += splitRoom
            // '제5공학관301': 건물 이름으로 시작하면 나머지가 강의실.
            if (building.compactKey.isNotEmpty() && compact.length > building.compactKey.length && compact.startsWith(building.compactKey)) {
                parts += compact.substring(building.compactKey.length)
            }
            building.rooms.forEach { room ->
                val rank = parts.minOf { roomRank(room, it) }
                if (rank != RANK_NONE) matches += RoomMatch(rank, index, building, room)
            }
        }
        val rooms = matches
            .sortedWith(compareBy<RoomMatch> { it.rank }.thenBy { it.index }.thenComparator { a, b -> compareNumbers(a.room.number, b.room.number) })
            .map { it.building.toItem(it.room) }
            .distinctBy { Triple(it.building, it.number, it.name) }
        return MapSearchResults(buildings, rooms.take(ROOM_LIMIT), rooms.size)
    }

    private class RoomMatch(val rank: Int, val index: Int, val building: CatalogBuilding, val room: CatalogRoom)

    /** 강의실이 검색어 조각([part])에 맞는 정도. 호수 검색어('301' · '301호' · 'b01')면 호수의 앞부분과 견주고, 아니면 이름에 들어 있는지 본다. */
    private fun roomRank(room: CatalogRoom, part: String): Int {
        if (part.isEmpty()) return RANK_NONE
        val number = numberQuery(part)
        if (number != null) {
            if (room.numberKey == number) return RANK_EXACT
            if (room.numberKey.startsWith(number)) return RANK_PREFIX
        }
        return if (room.nameKey.contains(part)) RANK_NAME else RANK_NONE
    }

    /** 끝의 '호' 하나를 떼고 숫자 · B · M · '-' · '~'만 남으면 호수 검색어다. */
    private fun numberQuery(part: String): String? =
        part.removeSuffix("호").takeIf { text -> text.isNotEmpty() && text.all { it in '0'..'9' || it in "bm-~" } }

    // ───────────── 선택 블록 ─────────────

    /** 고른 건물을 건물 목록에서 찾는다(지도 핀에는 seq가 없어 이름으로 찾는다). 건물이 아닌 핀은 찾지 않는다. */
    fun find(selected: MapBuilding?, catalog: List<CatalogBuilding>?): CatalogBuilding? {
        if (selected == null || selected.standalone) return null
        return catalog?.firstOrNull { it.name == selected.name }
    }

    /**
     * 선택 블록의 버튼. 안내 주소는 건물 목록의 값을 먼저 쓰고 없으면 핀의 값을 쓴다.
     * '강의실 보기'는 건물 목록을 받았고 강의실이 있을 때만 켜지고, 목록을 받지 못했으면 꺼진 채로 보인다.
     * 건물 목록에 없는 핀(문의하기의 사무실)은 오늘과 같다.
     */
    fun selectionInfo(selected: MapBuilding?, catalog: List<CatalogBuilding>?): MapSelectionInfo {
        if (selected == null) return MapSelectionInfo()
        val building = find(selected, catalog)
        val guideUrl = MapLogic.guideUrl(building?.url) ?: MapLogic.guideUrl(selected.url)
        val hasRooms = building?.rooms?.isNotEmpty() == true
        return MapSelectionInfo(
            guideUrl = guideUrl,
            roomsVisible = !selected.standalone && (catalog == null || building != null),
            roomsEnabled = hasRooms,
            noInfo = building != null && !hasRooms && guideUrl == null,
        )
    }

    // ───────────── 최근 검색 ─────────────

    /** 맨 앞에 넣고, 같은 항목은 하나만 남기고, [RECENT_LIMIT]개까지만 둔다. */
    fun addRecent(recents: List<MapRecent>, recent: MapRecent): List<MapRecent> =
        (listOf(recent) + recents.filter { it != recent }).take(RECENT_LIMIT)

    /** 건물 이름으로 최근 검색 항목을 만든다. 건물 목록에 없으면 null(기록하지 않는다). */
    fun recentOf(buildingName: String, roomNumber: String?, catalog: List<CatalogBuilding>?): MapRecent? {
        val building = catalog?.firstOrNull { it.name == buildingName } ?: return null
        return MapRecent(building.key, roomNumber)
    }

    /** 저장한 최근 검색을 건물 목록에서 찾는다. 이제 없는 건물 · 강의실은 조용히 뺀다. */
    fun resolveRecents(recents: List<MapRecent>, catalog: List<CatalogBuilding>?): List<MapRecentItem> {
        if (catalog == null) return emptyList()
        return recents.mapNotNull { recent ->
            val building = catalog.firstOrNull { it.key == recent.building } ?: return@mapNotNull null
            if (recent.room == null) {
                MapRecentItem.Building(building.toBuilding())
            } else {
                building.rooms.firstOrNull { it.number == recent.room }?.let { MapRecentItem.Room(building.toItem(it)) }
            }
        }
    }

    /** 설정 저장소에 넣는 글자: 한 줄에 하나, '건물 키[탭]호수'. */
    fun encodeRecents(recents: List<MapRecent>): String = recents.take(RECENT_LIMIT).joinToString(RECENT_ENTRY.toString()) { recent ->
        val building = clean(recent.building)
        if (recent.room == null) building else "$building$RECENT_FIELD${clean(recent.room)}"
    }

    fun decodeRecents(text: String): List<MapRecent> = text.split(RECENT_ENTRY)
        .mapNotNull { line ->
            val building = line.substringBefore(RECENT_FIELD)
            if (building.isEmpty()) return@mapNotNull null
            MapRecent(building, if (line.contains(RECENT_FIELD)) line.substringAfter(RECENT_FIELD) else null)
        }
        .distinct()
        .take(RECENT_LIMIT)

    private fun clean(text: String): String = text.replace(RECENT_FIELD, ' ').replace(RECENT_ENTRY, ' ')
}
