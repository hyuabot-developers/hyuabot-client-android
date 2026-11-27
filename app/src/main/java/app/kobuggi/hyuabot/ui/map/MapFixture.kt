package app.kobuggi.hyuabot.ui.map

import java.net.URLDecoder

/**
 * 디버그 전용 픽스처: 디자인 보드(Map · MapList · MapBuilding · MapNoGuide · MapSearch · MapEmpty · MapLoading · MapResult · MapSheet)의 상태를 재현한다.
 * `state=browse|list|building|noguide|search|empty|loading|result|sheet|searcherror|firstload` 와 `query=`(검색어) · `building=`(건물 이름).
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

    private fun base() = MapUiState(buildings = BUILDINGS, loadingBuildings = false)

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
        "loading" -> base().copy(mode = MapMode.Searching, listExpanded = true, query = query.ifBlank { "실습" }, search = MapSearchState.Loading)
        "searcherror" -> base().copy(mode = MapMode.Searching, listExpanded = true, query = query.ifBlank { "실습" }, search = MapSearchState.Failed)
        "result" -> result()
        "sheet" -> result().copy(guideOpen = true)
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
