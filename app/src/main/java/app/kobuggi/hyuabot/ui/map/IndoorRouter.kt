package app.kobuggi.hyuabot.ui.map

import java.util.PriorityQueue
import kotlin.math.hypot

/** One end of a route: a building and, optionally, a room number in it. */
data class RoutePlace(val building: String, val room: String? = null)

/** A latitude/longitude point of an outdoor leg. */
data class RoutePoint(val latitude: Double, val longitude: Double)

/** A pixel point of an indoor leg, in the floor's own pixel space. */
data class FloorPoint(val x: Int, val y: Int)

/** How a leg is left for the next one. */
enum class LegExit { Stairs, Elevator, Door }

sealed interface RouteLeg {
    /** Length walked on this leg in metres. Stairs and elevators between legs are not included. */
    val metres: Double

    /** A walk on one floor of one building. [exit] is how the floor is left, null on the last leg. */
    data class Indoor(
        val building: String,
        val floor: Int,
        val points: List<FloorPoint>,
        override val metres: Double,
        val exit: LegExit? = null,
    ) : RouteLeg

    /** A walk outdoors. The first and last points are the exit, or the pin, of the buildings at each end. */
    data class Outdoor(val points: List<RoutePoint>, override val metres: Double) : RouteLeg
}

/**
 * [metres] is the total length, stairs and elevators included.
 * [fromPin] and [toPin] tell that an end is the building's pin and not a room: a building without drawings, a room that is
 * not on the drawings, a room that cannot reach the outdoor paths when there was no way, or no room asked for.
 */
data class IndoorRouteResult(val metres: Double, val legs: List<RouteLeg>, val fromPin: Boolean, val toPin: Boolean)

/**
 * Room-to-room routes over the bundled data. A port of the reference router (`route.py`), which the apps must agree with:
 * - the graph holds the nodes of the two buildings and the outdoor path nodes, never the inside of another building;
 * - an indoor edge costs its pixel length times the floor's metres per pixel (0.1 when missing);
 * - a link costs [STAIRS_M] or [ELEVATOR_M] for each floor crossed;
 * - an exit joins its outdoor path node at the listed metres;
 * - a building without drawings, or a room that is not on them, starts from the building's pin;
 * - the shortest path is found with Dijkstra;
 * - when there is no way, each end that is a room and cannot reach any outdoor path node is replaced by its building's
 *   pin and the route is looked for once more; there is no result when there is still no way.
 *
 * [loadBuilding] returns the drawings of a building, or null when they cannot be read.
 */
class IndoorRouter(private val campus: IndoorCampus, private val loadBuilding: (String) -> IndoorBuilding?) {
    private val buildings = campus.buildings.associateBy { it.id }

    private sealed interface Node {
        data class Path(val index: Int) : Node
        data class Room(val building: String, val floor: Int, val node: Int) : Node
        data class Pin(val building: String) : Node
    }

    private enum class EdgeKind { Walk, Stairs, Elevator, Attach }

    private class Edge(val to: Node, val metres: Double, val kind: EdgeKind)

    private class Graph {
        val edges = HashMap<Node, MutableList<Edge>>()
        val drawings = HashMap<String, IndoorBuilding?>()

        fun link(a: Node, b: Node, metres: Double, kind: EdgeKind) {
            edges.getOrPut(a) { mutableListOf() } += Edge(b, metres, kind)
            edges.getOrPut(b) { mutableListOf() } += Edge(a, metres, kind)
        }
    }

    /** The route between two places, or null when a building is unknown or there is no way. */
    fun route(from: RoutePlace, to: RoutePlace): IndoorRouteResult? {
        if (from.building !in buildings || to.building !in buildings) return null
        val graph = Graph()
        campus.paths.edges.forEach { edge ->
            if (edge.size >= 3) graph.link(Node.Path(edge[0].toInt()), Node.Path(edge[1].toInt()), edge[2], EdgeKind.Walk)
        }
        val source = place(graph, from)
        val target = place(graph, to)
        shortest(graph, source, target)?.let { return it }
        // No way: a room that is cut off from the outdoor paths is routed from its building's pin instead, once.
        val source2 = if (source is Node.Pin || reachesOutdoors(graph, source)) source else Node.Pin(from.building)
        val target2 = if (target is Node.Pin || reachesOutdoors(graph, target)) target else Node.Pin(to.building)
        if (source2 == source && target2 == target) return null
        return shortest(graph, source2, target2)
    }

    /** Whether any outdoor path node can be reached from [start]. */
    private fun reachesOutdoors(graph: Graph, start: Node): Boolean {
        val seen = hashSetOf(start)
        val todo = ArrayDeque(listOf(start))
        while (todo.isNotEmpty()) {
            val node = todo.removeLast()
            if (node is Node.Path) return true
            graph.edges[node]?.forEach { if (seen.add(it.to)) todo += it.to }
        }
        return false
    }

    private fun shortest(graph: Graph, source: Node, target: Node): IndoorRouteResult? {
        val distance = HashMap<Node, Double>()
        val previous = HashMap<Node, Pair<Node, Edge>>()
        val queue = PriorityQueue<Pair<Double, Node>>(compareBy { it.first })
        distance[source] = 0.0
        queue += 0.0 to source
        while (queue.isNotEmpty()) {
            val (metres, node) = queue.poll() ?: break
            if (node == target) break
            if (metres > (distance[node] ?: Double.POSITIVE_INFINITY)) continue
            if (node is Node.Pin && node != source) continue // a pin is an end of a route, never a way through
            graph.edges[node]?.forEach { edge ->
                val next = metres + edge.metres
                if (next < (distance[edge.to] ?: Double.POSITIVE_INFINITY)) {
                    distance[edge.to] = next
                    previous[edge.to] = node to edge
                    queue += next to edge.to
                }
            }
        }
        val total = distance[target] ?: return null

        // The path from the source: each step is the node reached and the edge that reached it.
        val steps = ArrayList<Pair<Node, Edge?>>()
        var cursor = target
        while (cursor != source) {
            val (before, edge) = previous[cursor] ?: return null
            steps += cursor to edge
            cursor = before
        }
        steps += source to null
        steps.reverse()
        return IndoorRouteResult(total, legs(graph, steps), fromPin = source is Node.Pin, toPin = target is Node.Pin)
    }

    /** Adds the building of [place] to the graph and returns the node of its room, or of the building's pin. */
    private fun place(graph: Graph, place: RoutePlace): Node {
        val drawing = load(graph, place.building)
        if (drawing != null && place.room != null) {
            drawing.floors.forEach { floor ->
                floor.nodes.forEachIndexed { index, node ->
                    val rooms = node.space?.let { floor.spaces.getOrNull(it) }?.rooms
                    if (rooms != null && rooms.any { it.number == place.room }) return Node.Room(place.building, floor.index, index)
                }
            }
        }
        return Node.Pin(place.building)
    }

    private fun load(graph: Graph, id: String): IndoorBuilding? {
        if (id in graph.drawings) return graph.drawings[id]
        val info = buildings.getValue(id)
        val drawing = if (info.indoor) loadBuilding(id) else null
        if (drawing != null) {
            drawing.floors.forEach { floor ->
                val scale = scaleOf(floor)
                floor.edges.forEach { edge ->
                    val a = floor.nodes.getOrNull(edge.getOrElse(0) { -1 })
                    val b = floor.nodes.getOrNull(edge.getOrElse(1) { -1 })
                    if (a != null && b != null) {
                        val metres = scale * hypot((a.x - b.x).toDouble(), (a.y - b.y).toDouble())
                        graph.link(Node.Room(id, floor.index, edge[0]), Node.Room(id, floor.index, edge[1]), metres, EdgeKind.Walk)
                    }
                }
            }
            drawing.links.forEach { link ->
                if (link.from.size < 2 || link.to.size < 2) return@forEach
                val stairs = link.kind == IndoorKind.STAIRS
                graph.link(
                    Node.Room(id, link.from[0], link.from[1]),
                    Node.Room(id, link.to[0], link.to[1]),
                    (if (stairs) STAIRS_M else ELEVATOR_M) * link.floors,
                    if (stairs) EdgeKind.Stairs else EdgeKind.Elevator,
                )
            }
            info.exits.forEach { graph.link(Node.Room(id, it.floor, it.node), Node.Path(it.path), it.metres, EdgeKind.Attach) }
        }
        info.pin?.let { pin ->
            graph.link(Node.Pin(id), Node.Path(pin.path), pin.metres, EdgeKind.Attach)
            // "The building" is reached at whichever of its doors is nearest.
            info.exits.filter { it.path != pin.path }.distinctBy { it.path }
                .forEach { graph.link(Node.Pin(id), Node.Path(it.path), it.metres, EdgeKind.Attach) }
        }
        graph.drawings[id] = drawing
        return drawing
    }

    /**
     * Where an exit node or a pin lies on the map: an outdoor leg starts and ends there. A pin lies at the path node
     * [near] it on the route: the door of its building that was taken.
     */
    private fun outdoorPoint(node: Node, near: Node?): RoutePoint? = when (node) {
        is Node.Pin -> (near as? Node.Path)?.let { campus.paths.nodes.getOrNull(it.index) }
            ?.takeIf { it.size >= 2 }?.let { RoutePoint(it[0], it[1]) }
        is Node.Room -> buildings[node.building]?.exits
            ?.firstOrNull { it.floor == node.floor && it.node == node.node }
            ?.let { RoutePoint(it.lat, it.lon) }
        is Node.Path -> null
    }

    private fun legs(graph: Graph, steps: List<Pair<Node, Edge?>>): List<RouteLeg> {
        class Draft(val building: String?, val floor: Int) {
            val pixels = ArrayList<FloorPoint>()
            val points = ArrayList<RoutePoint>()
            var metres = 0.0
            var exit: LegExit? = null
        }

        val drafts = ArrayList<Draft>()
        steps.forEachIndexed { index, (node, edge) ->
            val before = steps.getOrNull(index - 1)?.first
            val last = drafts.lastOrNull()
            when (node) {
                is Node.Path -> {
                    val leg = if (last != null && last.building == null) {
                        last
                    } else {
                        // Leaving a building, or a pin: the leg starts at the exit's, or the pin's, place on the map.
                        if (last != null && before is Node.Room) last.exit = LegExit.Door
                        Draft(null, 0).also { draft ->
                            drafts += draft
                            before?.let { outdoorPoint(it, node) }?.let { draft.points += it }
                        }
                    }
                    leg.metres += edge?.metres ?: 0.0
                    campus.paths.nodes.getOrNull(node.index)?.takeIf { it.size >= 2 }?.let { leg.points += RoutePoint(it[0], it[1]) }
                }
                is Node.Pin -> if (last != null && last.building == null && before is Node.Path) {
                    last.metres += edge?.metres ?: 0.0
                    outdoorPoint(node, before)?.let { last.points += it }
                }
                is Node.Room -> {
                    if (last != null && last.building == null && before is Node.Path) {
                        last.metres += edge?.metres ?: 0.0
                        outdoorPoint(node, before)?.let { last.points += it }
                    }
                    val leg = if (last != null && last.building == node.building && last.floor == node.floor) {
                        if (edge?.kind == EdgeKind.Walk) last.metres += edge.metres
                        last
                    } else {
                        when (edge?.kind) {
                            EdgeKind.Stairs -> last?.exit = LegExit.Stairs
                            EdgeKind.Elevator -> last?.exit = LegExit.Elevator
                            else -> Unit
                        }
                        Draft(node.building, node.floor).also { drafts += it }
                    }
                    val drawn = graph.drawings[node.building]?.floors?.firstOrNull { it.index == node.floor }?.nodes?.getOrNull(node.node)
                    if (drawn != null) leg.pixels += FloorPoint(drawn.x, drawn.y)
                }
            }
        }
        return drafts.map { draft ->
            if (draft.building == null) {
                RouteLeg.Outdoor(draft.points, draft.metres)
            } else {
                RouteLeg.Indoor(draft.building, draft.floor, draft.pixels, draft.metres, draft.exit)
            }
        }
    }

    companion object {
        const val STAIRS_M = 15.0
        const val ELEVATOR_M = 25.0
        const val DEFAULT_METRES_PER_PIXEL = 0.1

        /** Metres per pixel of a floor: [DEFAULT_METRES_PER_PIXEL] when missing or zero. */
        fun scaleOf(floor: IndoorFloor): Double = floor.metresPerPixel?.takeIf { it != 0.0 } ?: DEFAULT_METRES_PER_PIXEL
    }
}
