package app.kobuggi.hyuabot.ui.map

import java.net.URLDecoder

/**
 * 디버그 전용 픽스처: 디자인 보드(Map · MapList · MapBuilding · MapNoGuide · MapSearch · MapEmpty · MapLoading · MapResult · MapSheet)의 상태를 재현한다.
 * `state=browse|list|building|noguide|search|empty|loading|result|sheet|searcherror|firstload` 와 `query=`(검색어) · `building=`(건물 이름).
 * 건물 목록([CATALOG])이 있는 상태: `noinfo`(강의실도 안내도 없는 건물) · `rooms`(건물에서 연 강의실 보기) · `roomsresult`(강의실 결과에서 연 강의실 보기)
 * · `recents`(빈 검색어의 최근 검색) · `local`(기기 안 검색, `query=`). `loading` · `searcherror` · `firstload`는 건물 목록을 받지 못한 상태다.
 */
object MapFixture {
    private const val GUIDE = "https://www.hanyang.ac.kr"

    val BUILDINGS = listOf(
        MapBuilding("제1과학기술관", 37.2968, 126.8342, GUIDE),
        MapBuilding("제1공학관", 37.2976, 126.8362, GUIDE),
        MapBuilding("본관", 37.2972, 126.8357, GUIDE),
        MapBuilding("제2공학관", 37.2979, 126.8351, GUIDE),
        MapBuilding("제3공학관", 37.2961, 126.8365, GUIDE),
        MapBuilding("학술정보관", 37.2958, 126.8349, GUIDE),
        MapBuilding("학생복지관", 37.2952, 126.8355, GUIDE),
        MapBuilding("컨퍼런스홀", 37.2950, 126.8372, null),
        MapBuilding("언론정보관", 37.2944, 126.8340, GUIDE),
        MapBuilding("디자인관", 37.2943, 126.8366, GUIDE),
    )

    val ROOMS = listOf(
        RoomItem("컴퓨터실습실", "304", "제3공학관", 37.2961, 126.8365, GUIDE),
        RoomItem("세미나실", "210", "제3공학관", 37.2961, 126.8365, GUIDE),
        RoomItem("강의실", "401", "제3공학관", 37.2961, 126.8365, GUIDE),
        RoomItem("설계실습실", "305", "제1공학관", 37.2976, 126.8362, GUIDE),
        RoomItem("그룹스터디룸", "201", "학술정보관", 37.2958, 126.8349, GUIDE),
    )

    /** 강의실도 안내 페이지도 없는 건물(지도에 보이는 건물 목록에는 없다). */
    private val NO_INFO = MapBuilding("대운동장본부석", 37.2939, 126.8361, null)

    private val THIRD_ROOMS = ROOMS.filter { it.building == "제3공학관" }.map { CatalogRoom(it.name, it.number) } +
        listOf("B01-1" to "산업경영공학 학생회실", "B02" to "설비운영실", "M01" to "기계실", "01~22" to "창고").map { CatalogRoom(it.second, it.first) } +
        (1..6).flatMap { floor -> (1..12).map { CatalogRoom("강의실", (floor * 100 + it).toString()) } }
            .filterNot { it.number in setOf("304", "210", "401") }

    /** 건물 목록: 보이는 건물 + [NO_INFO]. 제3공학관은 층 칩 · 긴 목록을 볼 수 있게 강의실이 많다. */
    val CATALOG: List<CatalogBuilding> = (BUILDINGS + NO_INFO).mapIndexed { index, building ->
        val rooms = when (building.name) {
            "제3공학관" -> THIRD_ROOMS
            // 안내 페이지가 없는 건물: 강의실은 있어 '강의실 보기'만 켜진다.
            "컨퍼런스홀" -> listOf(CatalogRoom("글로벌다문화연구원", "M01"))
            else -> ROOMS.filter { it.building == building.name }.map { CatalogRoom(it.name, it.number) }
        }
        CatalogBuilding((index + 1).toString(), building.name, building.latitude, building.longitude, building.url, rooms)
    }

    private val RECENTS = listOf(MapRecent("5", "304"), MapRecent("6"), MapRecent("2", "305"), MapRecent("999", "101"))

    private fun base() = MapUiState(buildings = BUILDINGS, loadingBuildings = false, catalog = CATALOG)

    private fun building(name: String): MapBuilding = BUILDINGS.first { it.name == name }

    fun state(kind: String, query: String = "", buildingName: String = "제3공학관"): MapUiState = when (kind) {
        "list" -> base().copy(listExpanded = true)
        "building" -> base().copy(mode = MapMode.Building, selected = building(buildingName))
        "noguide" -> base().copy(mode = MapMode.Building, selected = building("컨퍼런스홀"))
        "search" -> searching(query.ifBlank { "실습" })
        "empty" -> base().copy(
            mode = MapMode.Searching,
            listExpanded = true,
            query = query.ifBlank { "대강당" },
            search = MapSearchState.Done(MapSearchResults(emptyList(), emptyList())),
        )
        "loading" -> base().copy(
            mode = MapMode.Searching,
            listExpanded = true,
            query = query.ifBlank { "실습" },
            search = MapSearchState.Loading,
            catalog = null,
        )
        "searcherror" -> base().copy(
            mode = MapMode.Searching,
            listExpanded = true,
            query = query.ifBlank { "실습" },
            search = MapSearchState.Failed,
            catalog = null,
        )
        "result" -> result()
        "sheet" -> result().copy(guideOpen = true)
        "noinfo" -> base().copy(mode = MapMode.Building, selected = NO_INFO)
        "rooms" -> base().copy(mode = MapMode.Building, selected = building(buildingName), roomsOpen = true)
        "roomsresult" -> result().copy(roomsOpen = true)
        "recents" -> base().copy(mode = MapMode.Searching, listExpanded = true, recents = RECENTS)
        "local" -> query.ifBlank { "30" }.let {
            base().copy(mode = MapMode.Searching, listExpanded = true, query = it, search = MapSearchState.Done(MapCatalogLogic.search(it, CATALOG)))
        }
        "firstload" -> MapUiState()
        else -> base()
    }

    private fun searching(query: String): MapUiState {
        val rooms = ROOMS.filter { "${it.building} ${it.name} ${it.number}호".contains(query) }
        val results = MapLogic.searchResults(query, BUILDINGS.filter { it.name.contains(query) }, rooms)
        return base().copy(mode = MapMode.Searching, listExpanded = true, query = query, search = MapSearchState.Done(results))
    }

    private fun result(): MapUiState {
        val room = ROOMS.first()
        return base().copy(
            mode = MapMode.Result,
            result = room,
            selected = MapBuilding(room.building, room.latitude, room.longitude, room.url),
            query = room.number,
        )
    }

    fun parse(query: String): MapUiState {
        val params = query.split("&").filter { it.contains("=") }
            .associate { it.substringBefore("=") to URLDecoder.decode(it.substringAfter("="), "UTF-8") }
        return state(params["state"].orEmpty(), params["query"].orEmpty(), params["building"] ?: "제3공학관")
    }
}
