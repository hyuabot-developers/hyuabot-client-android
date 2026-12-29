package app.kobuggi.hyuabot.ui.map

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * Indoor map data, format version 1 (see FORMAT.md of the floorplan-georef project).
 * Coordinates are integer pixels in each floor's own space: the origin is the top left and y grows downwards.
 */

/** `buildings/<id>.json`: the shapes and the walking graph of one building. */
@Serializable
data class IndoorBuilding(
    val version: Int = 1,
    val id: String,
    val name: String,
    val floors: List<IndoorFloor> = emptyList(),
    val links: List<IndoorLink> = emptyList(),
)

@Serializable
data class IndoorFloor(
    /** 0, 1, 2 … from the lowest floor. Links and campus.json refer to floors by this value. */
    val index: Int,
    val name: String,
    /** Short label for the floor chip: B1, 1F, 2F, M1, 3F+ … */
    val short: String,
    /** Sort value. Null when unknown. */
    val level: Double? = null,
    val width: Int,
    val height: Int,
    @SerialName("metres_per_pixel") val metresPerPixel: Double? = null,
    val geo: IndoorGeo? = null,
    val corridors: List<List<List<Int>>> = emptyList(),
    val spaces: List<IndoorSpace> = emptyList(),
    val nodes: List<IndoorNode> = emptyList(),
    /** Pairs of indices into [nodes]. */
    val edges: List<List<Int>> = emptyList(),
)

/** Pixel to latitude/longitude: `lat = a*x + b*y + c`. */
@Serializable
data class IndoorGeo(val lat: List<Double>, val lon: List<Double>, val position: String? = null)

@Serializable
data class IndoorSpace(
    /** room | toilet | stairs | elevator | cell (a space without a name). */
    val kind: String,
    /** May be empty: a room whose position is known but whose shape is not. */
    val polygon: List<List<Int>> = emptyList(),
    val rooms: List<IndoorRoom> = emptyList(),
)

/** One room number in a space. [x], [y] is where the number is written. */
@Serializable
data class IndoorRoom(val number: String, val name: String = "", val x: Int, val y: Int)

@Serializable
data class IndoorNode(
    val x: Int,
    val y: Int,
    /** room | toilet | stairs | elevator | door | exit | passage | path. */
    val kind: String,
    /** Index into the floor's spaces, for room, toilet, stairs and elevator nodes. */
    val space: Int? = null,
)

/** A stairway or an elevator between two floors. [from] and [to] are `[floor index, node index]`. */
@Serializable
data class IndoorLink(val kind: String, val from: List<Int>, val to: List<Int>, val floors: Int = 1)

/** `campus.json`: the building list, the outdoor paths and where each building's exits meet them. */
@Serializable
data class IndoorCampus(
    val version: Int = 1,
    /** Must be shown wherever an outdoor route is shown (ODbL). */
    val attribution: String = "",
    val buildings: List<CampusBuilding> = emptyList(),
    val paths: CampusPaths = CampusPaths(),
)

@Serializable
data class CampusBuilding(
    val id: String,
    val name: String,
    /** Whether `buildings/<id>.json` exists. */
    val indoor: Boolean = false,
    val floors: List<CampusFloor> = emptyList(),
    val exits: List<CampusExit> = emptyList(),
    val pin: CampusPin? = null,
)

@Serializable
data class CampusFloor(val index: Int, val name: String, val short: String)

/** The exit node [node] of floor [floor] joins `paths.nodes[path]` at [metres]. */
@Serializable
data class CampusExit(val floor: Int, val node: Int, val lat: Double, val lon: Double, val path: Int, val metres: Double)

@Serializable
data class CampusPin(val lat: Double, val lon: Double, val path: Int, val metres: Double)

/** [nodes] are `[lat, lon]`, [edges] are `[a, b, metres]`. */
@Serializable
data class CampusPaths(val nodes: List<List<Double>> = emptyList(), val edges: List<List<Double>> = emptyList())

object IndoorKind {
    const val ROOM = "room"
    const val TOILET = "toilet"
    const val STAIRS = "stairs"
    const val ELEVATOR = "elevator"
    const val CELL = "cell"
}
