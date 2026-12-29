package app.kobuggi.hyuabot.ui.map

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The indoor map of one building. [selected] is the highlighted room; [focus] changes when the view should move to it. */
data class IndoorViewerState(
    val building: IndoorBuilding,
    val floor: Int,
    val selected: RoomSpot? = null,
    val focus: Int = 0,
)

enum class RouteSide { From, To }

sealed interface RouteOutcome {
    /** An end is still missing. */
    data object Idle : RouteOutcome
    data object Loading : RouteOutcome

    /** There is no way between the two places. */
    data object None : RouteOutcome

    /** [result] is the route between the two buildings: a room at an end counts as its building. */
    data class Found(val result: IndoorRouteResult) : RouteOutcome
}

/** The route screen. [picking] is the end being chosen (the picker is open). */
data class DirectionsState(
    val from: RouteEnd? = null,
    val to: RouteEnd? = null,
    val picking: RouteSide? = null,
    val query: String = "",
    val outcome: RouteOutcome = RouteOutcome.Idle,
)

data class IndoorUiState(
    /** The bundled building list and outdoor paths. Null until read, or when the files cannot be read. */
    val campus: IndoorCampus? = null,
    val campusLoaded: Boolean = false,
    /** The server's buildings and rooms, for the place picker. Null until received. */
    val catalog: List<CatalogBuilding>? = null,
    val viewer: IndoorViewerState? = null,
    val directions: DirectionsState? = null,
)

/** Something that happened once, for analytics: told when it happens, not again when the screen is drawn again. */
sealed interface IndoorEvent {
    /** The indoor map was opened on the building [id], or moved to it from another building. */
    data class IndoorShown(val id: String) : IndoorEvent

    /** The route screen was opened. */
    data object RouteShown : IndoorEvent

    /** A walk was found to the building [destination], from another building. */
    data class RouteFound(val destination: String) : IndoorEvent
}

/** The indoor map and the route screen, which the map tab shows over itself. Everything is computed from bundled files. */
@HiltViewModel
class IndoorViewModel @Inject constructor(
    private val repository: IndoorRepository,
    catalogStore: MapBuildingCatalog,
) : ViewModel() {
    private val _state = MutableStateFlow(IndoorUiState())
    val state: StateFlow<IndoorUiState> = _state.asStateFlow()

    private val _events = Channel<IndoorEvent>(Channel.BUFFERED)

    /** Each event is delivered once, also when nothing was collecting at the moment (the screen was being rebuilt). */
    val events: Flow<IndoorEvent> = _events.receiveAsFlow()

    private var routeJob: Job? = null
    private var openJob: Job? = null

    /** The two ends as they were when the route screen was closed: they are there again when it is opened next. */
    private var keptFrom: RouteEnd? = null
    private var keptTo: RouteEnd? = null

    init {
        viewModelScope.launch {
            val campus = repository.campus()
            _state.update { it.copy(campus = campus, campusLoaded = true) }
        }
        viewModelScope.launch {
            catalogStore.buildings.collect { catalog -> _state.update { it.copy(catalog = catalog) } }
        }
    }

    // ───────────── indoor map ─────────────

    /**
     * Opens the indoor map of a building of the map's catalog. With [roomNumber] it opens on that room, and does nothing
     * when the room is not on the drawings. Nothing happens for a building without drawings.
     * [onOpened] gets the building's id when the map does open.
     */
    fun openBuilding(building: CatalogBuilding, roomNumber: String? = null, onOpened: (String) -> Unit = {}) {
        openJob?.cancel()
        openJob = viewModelScope.launch {
            val info = IndoorLogic.campusBuilding(building, repository.campus())?.takeIf { it.indoor } ?: return@launch
            val drawing = repository.building(info.id) ?: return@launch
            val spot = roomNumber?.let { IndoorLogic.findRoom(drawing, it) }
            if (roomNumber != null && spot == null) return@launch
            val floor = spot?.floor ?: IndoorLogic.initialFloor(drawing) ?: return@launch
            val before = _state.value.viewer?.building?.id
            _state.update { it.copy(viewer = IndoorViewerState(drawing, floor, spot, focus = (it.viewer?.focus ?: 0) + 1)) }
            if (before != drawing.id) _events.trySend(IndoorEvent.IndoorShown(drawing.id))
            onOpened(drawing.id)
        }
    }

    fun closeViewer() {
        openJob?.cancel()
        _state.update { it.copy(viewer = null) }
    }

    fun selectFloor(floor: Int) {
        _state.update { state ->
            val viewer = state.viewer ?: return@update state
            if (viewer.floor == floor || viewer.building.floors.none { it.index == floor }) return@update state
            state.copy(viewer = viewer.copy(floor = floor, selected = null))
        }
    }

    /** A tap on the drawing: a room, or null for a tap on nothing. */
    fun selectRoom(spot: RoomSpot?) {
        _state.update { state -> state.viewer?.let { state.copy(viewer = it.copy(selected = spot)) } ?: state }
    }

    // ───────────── route ─────────────

    /**
     * Opens the route screen. Ends that are given are filled in; the others keep what was chosen before, also from
     * before the screen was last closed: a start chosen first is still there when a destination is chosen next.
     */
    fun openDirections(from: RouteEnd? = null, to: RouteEnd? = null) {
        // A building that is still being opened must not come up over the route screen.
        openJob?.cancel()
        val wasOpen = _state.value.directions != null
        _state.update { state ->
            val before = state.directions ?: DirectionsState(from = keptFrom, to = keptTo)
            state.copy(directions = before.copy(from = from ?: before.from, to = to ?: before.to, picking = null, query = ""))
        }
        if (!wasOpen) _events.trySend(IndoorEvent.RouteShown)
        findRoute()
    }

    /**
     * Opens the route screen with a building, or a room, of the map's catalog as the destination. The destination is
     * filled in once the bundled building list has been read, which it may not have been yet.
     */
    fun openDirectionsTo(building: CatalogBuilding?, roomNumber: String?) {
        openDirections()
        if (building == null) return
        viewModelScope.launch {
            val campus = repository.campus() ?: return@launch
            val known = IndoorLogic.routeCatalog(listOf(building), campus).firstOrNull { it.name == building.name }
                ?: return@launch
            val end = IndoorLogic.routeEnd(known, known.rooms.firstOrNull { it.number == roomNumber })
            // The screen may have been closed meanwhile.
            if (_state.value.directions != null) openDirections(to = end)
        }
    }

    /** The room selected on the indoor map becomes one end of the route. */
    fun routeWithSelectedRoom(side: RouteSide) {
        val viewer = _state.value.viewer ?: return
        val end = IndoorLogic.routeEnd(viewer.building, viewer.selected?.room ?: return)
        if (side == RouteSide.From) openDirections(from = end) else openDirections(to = end)
    }

    /** Closes the route screen. The two ends are kept for the next time it is opened. */
    fun closeDirections() {
        routeJob?.cancel()
        _state.value.directions?.let {
            keptFrom = it.from
            keptTo = it.to
        }
        _state.update { it.copy(directions = null) }
    }

    fun pick(side: RouteSide?) {
        _state.update { state -> state.directions?.let { state.copy(directions = it.copy(picking = side, query = "")) } ?: state }
    }

    fun setQuery(text: String) {
        _state.update { state -> state.directions?.let { state.copy(directions = it.copy(query = text)) } ?: state }
    }

    /** The picker's choice for the end being picked. */
    fun choose(end: RouteEnd) {
        _state.update { state ->
            val directions = state.directions ?: return@update state
            val next = when (directions.picking) {
                RouteSide.From -> directions.copy(from = end)
                RouteSide.To -> directions.copy(to = end)
                null -> directions
            }
            state.copy(directions = next.copy(picking = null, query = ""))
        }
        findRoute()
    }

    fun swap() {
        _state.update { state -> state.directions?.let { state.copy(directions = it.copy(from = it.to, to = it.from)) } ?: state }
        findRoute()
    }

    private fun findRoute() {
        routeJob?.cancel()
        val directions = _state.value.directions ?: return
        val from = directions.from
        val to = directions.to
        if (from == null || to == null) {
            setOutcome(RouteOutcome.Idle)
            return
        }
        setOutcome(RouteOutcome.Loading)
        routeJob = viewModelScope.launch {
            // Only the walk outdoors is shown: a room is routed as its building.
            val result = repository.walk(from.place, to.place)
            val outcome = if (result == null) RouteOutcome.None else RouteOutcome.Found(result)
            // The ends may have changed while the route was being found.
            var shown = false
            _state.update { state ->
                val current = state.directions
                shown = current != null && current.from == from && current.to == to
                if (current != null && shown) state.copy(directions = current.copy(outcome = outcome)) else state
            }
            if (shown && result != null && result.legs.isNotEmpty() && from.place.building != to.place.building) {
                _events.trySend(IndoorEvent.RouteFound(to.place.building))
            }
        }
    }

    private fun setOutcome(outcome: RouteOutcome) {
        _state.update { state -> state.directions?.let { state.copy(directions = it.copy(outcome = outcome)) } ?: state }
    }
}
