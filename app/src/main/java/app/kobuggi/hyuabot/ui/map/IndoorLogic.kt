package app.kobuggi.hyuabot.ui.map

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.min

/** A room found on the drawings: the floor's index, the space's index on that floor and the room itself. */
data class RoomSpot(val floor: Int, val space: Int, val room: IndoorRoom)

/** A floor's label for the screen, read from its short name. */
sealed interface FloorLabel {
    /** `B1`, `B2`. */
    data class Basement(val level: Int) : FloorLabel

    /** `1F`, `2F`. */
    data class Level(val level: Int) : FloorLabel

    /** Anything else (`M3`, `3F+`) is shown as written. */
    data class Raw(val text: String) : FloorLabel
}

/** What the route screen draws on the outdoor map. */
sealed interface RouteMap {
    /**
     * A walk between two buildings: [line] runs from the door it leaves by to the door it arrives at, and is [metres]
     * long. The start and end markers stand at [start] and [end], the two ends of the line.
     */
    data class Walk(val line: List<RoutePoint>, val metres: Double) : RouteMap {
        val start: RoutePoint get() = line.first()
        val end: RoutePoint get() = line.last()
    }

    /** Both ends are in one building: there is nothing to walk outdoors. [door] is the building's door, null when unknown. */
    data class Same(val door: RoutePoint?) : RouteMap
}

/** One end of a route as the screen shows it. [roomNumber] is null when the end is the building itself. */
data class RouteEnd(val place: RoutePlace, val buildingName: String, val roomNumber: String? = null, val roomName: String? = null)

/** What is written on a room of a floor drawing: [lines] from top to bottom, at [scale] times the normal font size. */
data class RoomLabel(val lines: List<String>, val scale: Float)

/** The room left around a room's label point, in pixels: the label's box is twice as wide and as high, around the point. */
data class LabelRoom(val halfWidth: Float, val halfHeight: Float)

/** How a floor is placed in a view: `screen = pixel * scale + offset`. */
data class FloorFit(val scale: Float, val offsetX: Float, val offsetY: Float)

/** Pure calculations for the indoor map and the route screens. No Android, so they are unit tested. */
object IndoorLogic {
    /** Walking speed for the rough time: 4 km/h. */
    const val WALK_METRES_PER_MINUTE = 4000.0 / 60.0

    /** Zoom limits of the floor view, as multiples of the scale at which the floor fits the view. */
    const val MIN_ZOOM = 1f
    const val MAX_ZOOM = 12f

    private val BASEMENT = Regex("^B([0-9]+)$")
    private val LEVEL = Regex("^([0-9]+)F$")

    /**
     * The indoor data's id of a building of the server's catalog. The id is the server's `seq`, which is the catalog key.
     * A building whose key is its name (no seq) is matched by name.
     */
    fun campusBuilding(building: CatalogBuilding, campus: IndoorCampus?): CampusBuilding? {
        if (campus == null) return null
        return campus.buildings.firstOrNull { it.id == building.key } ?: campus.buildings.firstOrNull { it.name == building.name }
    }

    /** Floors in the order of the floor chips: by level, floors of unknown level last, then by index. */
    fun sortedFloors(building: IndoorBuilding): List<IndoorFloor> =
        building.floors.sortedWith(compareBy<IndoorFloor> { it.level ?: Double.MAX_VALUE }.thenBy { it.index })

    /** The floor shown first: the ground floor (level 1) when there is one, else the lowest floor at or above it, else the first. */
    fun initialFloor(building: IndoorBuilding): Int? {
        val floors = sortedFloors(building)
        val ground = floors.firstOrNull { it.level == 1.0 } ?: floors.firstOrNull { (it.level ?: -1.0) >= 1.0 } ?: floors.firstOrNull()
        return ground?.index
    }

    /**
     * Finds a room by its number: the first match in floor order, then space order. Numbers are compared as written.
     * Null when the room is not on the drawings.
     */
    fun findRoom(building: IndoorBuilding, number: String): RoomSpot? {
        building.floors.forEach { floor ->
            floor.spaces.forEachIndexed { index, space ->
                space.rooms.firstOrNull { it.number == number }?.let { return RoomSpot(floor.index, index, it) }
            }
        }
        return null
    }

    /**
     * The places a route can start or end at, in the shape the map's own search works on. Buildings of the server's catalog
     * that the indoor data knows keep their rooms and take the indoor data's id as their key; buildings only the indoor data
     * knows follow without rooms. Without a catalog (not loaded yet, or offline) only the indoor data's buildings are listed.
     */
    fun routeCatalog(catalog: List<CatalogBuilding>?, campus: IndoorCampus): List<CatalogBuilding> {
        val routable = campus.buildings.filter { it.indoor || it.pin != null }
        val known = catalog.orEmpty().mapNotNull { building ->
            val match = campusBuilding(building, campus)?.takeIf { it in routable } ?: return@mapNotNull null
            building.copy(key = match.id)
        }.distinctBy { it.key }
        val keys = known.map { it.key }.toSet()
        val rest = routable.filter { it.id !in keys }.map { building ->
            CatalogBuilding(building.id, building.name, building.pin?.lat ?: 0.0, building.pin?.lon ?: 0.0, null, emptyList())
        }
        return known + rest
    }

    /** A route end for a building of [routeCatalog], and a room of it when [room] is given. */
    fun routeEnd(building: CatalogBuilding, room: CatalogRoom? = null): RouteEnd =
        RouteEnd(RoutePlace(building.key, room?.number), building.name, room?.number, room?.name)

    /** A route end for a room picked on the drawings. */
    fun routeEnd(building: IndoorBuilding, room: IndoorRoom): RouteEnd =
        RouteEnd(RoutePlace(building.id, room.number), building.name, room.number, room.name)

    fun floorLabel(short: String): FloorLabel {
        val text = short.trim()
        BASEMENT.matchEntire(text)?.let { return FloorLabel.Basement(it.groupValues[1].toInt()) }
        LEVEL.matchEntire(text)?.let { return FloorLabel.Level(it.groupValues[1].toInt()) }
        return FloorLabel.Raw(text)
    }

    /** Rough walking time in whole minutes, at least one. */
    fun walkMinutes(metres: Double): Int = ceil(metres / WALK_METRES_PER_MINUTE).toInt().coerceAtLeast(1)

    /** The place a route is found for: the building. A room counts as its building: only the walk outdoors is shown. */
    fun routePlace(place: RoutePlace): RoutePlace = RoutePlace(place.building)

    /** A building's door on the map: its pin, which lies at its main door, or its first exit. Null without either. */
    fun door(building: CampusBuilding?): RoutePoint? =
        building?.pin?.let { RoutePoint(it.lat, it.lon) }
            ?: building?.exits?.firstOrNull()?.let { RoutePoint(it.lat, it.lon) }

    /**
     * What the route screen draws for the route [result] between [from] and [to]: the walk outdoors, or the building's
     * door when both ends are in one building or the route has no walk outdoors.
     */
    fun routeMap(from: RoutePlace, to: RoutePlace, result: IndoorRouteResult, campus: IndoorCampus): RouteMap {
        val walk = result.legs.filterIsInstance<RouteLeg.Outdoor>().firstOrNull { it.points.isNotEmpty() }
        return if (walk == null || from.building == to.building) {
            RouteMap.Same(door(campus.buildings.firstOrNull { it.id == from.building }))
        } else {
            RouteMap.Walk(walk.points, walk.metres)
        }
    }

    /** The largest width and the largest height among a building's floors, in floor pixels. (0, 0) without floors. */
    fun extent(building: IndoorBuilding): FloorPoint =
        FloorPoint(building.floors.maxOfOrNull { it.width } ?: 0, building.floors.maxOfOrNull { it.height } ?: 0)

    /**
     * Whether a building whose floors are at most [width] x [height] is drawn a quarter turn clockwise in a view of
     * [viewWidth] x [viewHeight]: when that makes it at least [TURN_GAIN] times as large. It is decided for the whole
     * building, so that its floors do not flip from one to the next.
     */
    fun isTurned(width: Int, height: Int, viewWidth: Float, viewHeight: Float): Boolean {
        if (width <= 0 || height <= 0 || viewWidth <= 0f || viewHeight <= 0f) return false
        val plain = min(viewWidth / width, viewHeight / height)
        val turned = min(viewWidth / height, viewHeight / width)
        return turned >= TURN_GAIN * plain
    }

    /** A point of a floor [height] pixels high after a quarter turn clockwise: the drawing's left end is at the top. */
    fun turn(point: FloorPoint, height: Int): FloorPoint = FloorPoint(height - point.y, point.x)

    /** A line on a floor [height] pixels high (a route), turned with the floor. */
    fun turned(points: List<FloorPoint>, height: Int): List<FloorPoint> = points.map { turn(it, height) }

    /**
     * A copy of a floor turned a quarter turn clockwise, to draw it: its size, corridors, spaces, room label points and
     * nodes. Indices stay as they are, so a space or a room of the copy is the one at the same place of the floor.
     * The copy has no place on the earth: [IndoorFloor.geo] belongs to the floor as it was drawn.
     */
    fun turned(floor: IndoorFloor): IndoorFloor {
        fun ring(points: List<List<Int>>) = points.map { listOf(floor.height - it[1], it[0]) }
        return floor.copy(
            width = floor.height,
            height = floor.width,
            geo = null,
            corridors = floor.corridors.map(::ring),
            spaces = floor.spaces.map { space ->
                val rooms = space.rooms.map { it.copy(x = floor.height - it.y, y = it.x) }
                space.copy(polygon = ring(space.polygon), rooms = rooms)
            },
            nodes = floor.nodes.map { it.copy(x = floor.height - it.y, y = it.x) },
        )
    }

    /**
     * The room [spot] of the floor [from] on [to], a turned copy of it or the floor it was turned from. Null when it is
     * not a room of [from].
     */
    fun sameRoom(spot: RoomSpot, from: IndoorFloor, to: IndoorFloor): RoomSpot? {
        if (spot.floor != from.index) return null
        val index = from.spaces.getOrNull(spot.space)?.rooms?.indexOf(spot.room)?.takeIf { it >= 0 } ?: return null
        val room = to.spaces.getOrNull(spot.space)?.rooms?.getOrNull(index) ?: return null
        return RoomSpot(to.index, spot.space, room)
    }

    /** Places a floor of [width] x [height] pixels in the middle of a view, as large as fits inside [padding]. */
    fun fit(width: Int, height: Int, viewWidth: Float, viewHeight: Float, padding: Float): FloorFit {
        val roomX = (viewWidth - 2 * padding).coerceAtLeast(1f)
        val roomY = (viewHeight - 2 * padding).coerceAtLeast(1f)
        val scale = min(roomX / width.coerceAtLeast(1), roomY / height.coerceAtLeast(1))
        return FloorFit(scale, (viewWidth - width * scale) / 2f, (viewHeight - height * scale) / 2f)
    }

    /**
     * Zooms by [zoom] around the screen point ([focusX], [focusY]) and moves by ([panX], [panY]). The scale stays between
     * [MIN_ZOOM] and [MAX_ZOOM] times [base], and the floor always lies under the middle of the view: every part of it,
     * its ends too, can be brought into sight at any zoom, and it cannot be moved out of sight.
     */
    @Suppress("LongParameterList")
    fun transform(
        current: FloorFit,
        base: FloorFit,
        zoom: Float,
        focusX: Float,
        focusY: Float,
        panX: Float,
        panY: Float,
        width: Int,
        height: Int,
        viewWidth: Float,
        viewHeight: Float,
    ): FloorFit {
        val scale = (current.scale * zoom).coerceIn(base.scale * MIN_ZOOM, base.scale * MAX_ZOOM)
        val factor = scale / current.scale
        val x = focusX - (focusX - current.offsetX) * factor + panX
        val y = focusY - (focusY - current.offsetY) * factor + panY
        // The view's middle never leaves the floor.
        val middleX = viewWidth / 2f
        val middleY = viewHeight / 2f
        val shownX = x.coerceIn(middleX - width * scale, middleX)
        val shownY = y.coerceIn(middleY - height * scale, middleY)
        return FloorFit(scale, shownX, shownY)
    }

    /**
     * The view after its size has changed from [oldWidth] x [oldHeight] (the room panel below the drawing grew or
     * shrank): the scale and the place of the drawing on screen stay as the user left them. Only when [point] (the
     * selected room's label point) was in sight and the smaller view would hide it is the drawing moved, by as little
     * as shows the point [padding] inside the view. The limits of [transform] hold.
     */
    @Suppress("LongParameterList")
    fun resized(
        current: FloorFit,
        base: FloorFit,
        point: FloorPoint?,
        width: Int,
        height: Int,
        oldWidth: Float,
        oldHeight: Float,
        viewWidth: Float,
        viewHeight: Float,
        padding: Float,
    ): FloorFit {
        fun shift(at: Float, old: Float, size: Float): Float =
            if (size < old && at in 0f..old && at > size - padding) size - padding - at else 0f
        val moveX = point?.let { shift(it.x * current.scale + current.offsetX, oldWidth, viewWidth) } ?: 0f
        val moveY = point?.let { shift(it.y * current.scale + current.offsetY, oldHeight, viewHeight) } ?: 0f
        return transform(current, base, 1f, 0f, 0f, moveX, moveY, width, height, viewWidth, viewHeight)
    }

    /**
     * Two opposite corners of the box around everything drawn on a floor. A drawing often fills only a part of its
     * picture, so the view starts on this box and not on the whole picture. Empty when the floor has nothing drawn.
     */
    fun contentBox(floor: IndoorFloor): List<FloorPoint> {
        val points = floor.corridors.flatten() + floor.spaces.flatMap { it.polygon } +
            floor.spaces.flatMap { space -> space.rooms.map { listOf(it.x, it.y) } }
        if (points.isEmpty()) return emptyList()
        return listOf(FloorPoint(points.minOf { it[0] }, points.minOf { it[1] }), FloorPoint(points.maxOf { it[0] }, points.maxOf { it[1] }))
    }

    /** A view that shows the pixel box of [points] in the middle, no closer than [maxZoom] times the fitted scale. */
    fun focus(points: List<FloorPoint>, base: FloorFit, viewWidth: Float, viewHeight: Float, padding: Float, maxZoom: Float): FloorFit {
        if (points.isEmpty()) return base
        val left = points.minOf { it.x }
        val right = points.maxOf { it.x }
        val top = points.minOf { it.y }
        val bottom = points.maxOf { it.y }
        val fitted = fit((right - left).coerceAtLeast(1), (bottom - top).coerceAtLeast(1), viewWidth, viewHeight, padding).scale
        val scale = fitted.coerceIn(base.scale, base.scale * maxZoom)
        return FloorFit(scale, viewWidth / 2f - (left + right) / 2f * scale, viewHeight / 2f - (top + bottom) / 2f * scale)
    }

    /**
     * The room at pixel ([x], [y]). A space whose shape holds the point wins: of its rooms, the one whose number is written
     * closest. Rooms without a shape, and near misses, are found by their number's place within [radius] pixels.
     */
    fun roomAt(floor: IndoorFloor, x: Float, y: Float, radius: Float): RoomSpot? {
        var nearest: RoomSpot? = null
        var nearestDistance = Float.MAX_VALUE
        floor.spaces.forEachIndexed { index, space ->
            if (space.rooms.isEmpty()) return@forEachIndexed
            val inside = contains(space.polygon, x, y)
            space.rooms.forEach { room ->
                val distance = hypot(room.x - x, room.y - y)
                // A room whose shape holds the point is always nearer than one found by its number alone.
                val rank = if (inside) distance - INSIDE_BONUS else distance
                if ((inside || distance <= radius) && rank < nearestDistance) {
                    nearest = RoomSpot(floor.index, index, room)
                    nearestDistance = rank
                }
            }
        }
        return nearest
    }

    /** Whether the polygon holds the point (even-odd rule). */
    fun contains(polygon: List<List<Int>>, x: Float, y: Float): Boolean {
        if (polygon.size < 3) return false
        var inside = false
        var j = polygon.size - 1
        for (i in polygon.indices) {
            val xi = polygon[i][0].toFloat()
            val yi = polygon[i][1].toFloat()
            val xj = polygon[j][0].toFloat()
            val yj = polygon[j][1].toFloat()
            if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) inside = !inside
            j = i
        }
        return inside
    }

    /**
     * The room around the label point [at] of a room in a space of shape [polygon]. To each side it reaches to the nearest
     * edge of the shape that the horizontal (for the width) or the vertical (for the height) line through the point
     * crosses, and the smaller of the two sides counts. A side without a crossing (the point is outside the shape)
     * reaches to the box around the shape, or nowhere when the point is beyond that too.
     *
     * [others] are the label points of the other rooms of the same space. Half the way to each of them is the limit: of
     * the width when it lies more to the side (or as much to the side as above or below), else of the height.
     * Nothing is left around the point of a room without a shape.
     */
    fun labelRoom(polygon: List<List<Int>>, at: FloorPoint, others: List<FloorPoint> = emptyList()): LabelRoom {
        if (polygon.size < 3) return LabelRoom(0f, 0f)
        val x = at.x.toFloat()
        val y = at.y.toFloat()
        var left = Float.NaN
        var right = Float.NaN
        var top = Float.NaN
        var bottom = Float.NaN
        var j = polygon.size - 1
        for (i in polygon.indices) {
            val xi = polygon[i][0].toFloat()
            val yi = polygon[i][1].toFloat()
            val xj = polygon[j][0].toFloat()
            val yj = polygon[j][1].toFloat()
            if ((yi > y) != (yj > y)) {
                val cross = xi + (y - yi) * (xj - xi) / (yj - yi)
                if (cross <= x && !(x - cross >= left)) left = x - cross
                if (cross >= x && !(cross - x >= right)) right = cross - x
            }
            if ((xi > x) != (xj > x)) {
                val cross = yi + (x - xi) * (yj - yi) / (xj - xi)
                if (cross <= y && !(y - cross >= top)) top = y - cross
                if (cross >= y && !(cross - y >= bottom)) bottom = cross - y
            }
            j = i
        }
        if (left.isNaN()) left = (x - polygon.minOf { it[0] }).coerceAtLeast(0f)
        if (right.isNaN()) right = (polygon.maxOf { it[0] } - x).coerceAtLeast(0f)
        if (top.isNaN()) top = (y - polygon.minOf { it[1] }).coerceAtLeast(0f)
        if (bottom.isNaN()) bottom = (polygon.maxOf { it[1] } - y).coerceAtLeast(0f)
        var halfWidth = min(left, right)
        var halfHeight = min(top, bottom)
        others.forEach { other ->
            val dx = abs(other.x - at.x)
            val dy = abs(other.y - at.y)
            if (dx >= dy) halfWidth = min(halfWidth, dx / 2f) else halfHeight = min(halfHeight, dy / 2f)
        }
        return LabelRoom(halfWidth, halfHeight)
    }

    /**
     * What to write on a room whose box on screen is [width] x [height] (see [labelRoom]), keeping [margin] free on each
     * of the four sides.
     * The first of these that fits both the width and the height is chosen:
     * 1. the name (trimmed), wrapped to at most [LABEL_MAX_LINES] lines, at the normal size;
     * 2. the same at [LABEL_SMALL_SCALE] times the size;
     * 3. the number on one line at the normal size, then at the smaller one, then at [LABEL_TINY_SCALE]. For the number only the width counts, and
     *    the whole width of the box without the margin.
     * Null when none fits. A room without a name has only its number to show.
     *
     * [measure] gives the width of a text on one line at a multiple of the normal font size. [lineHeight] is the height
     * of a line at the normal size; lines at another size are that multiple high.
     */
    @Suppress("LongParameterList")
    fun roomLabel(
        name: String,
        number: String,
        width: Float,
        height: Float,
        margin: Float,
        lineHeight: Float,
        measure: (text: String, scale: Float) -> Float,
    ): RoomLabel? {
        val roomX = width - 2 * margin
        val roomY = height - 2 * margin
        val text = name.trim()
        if (text.isNotEmpty()) {
            for (scale in listOf(1f, LABEL_SMALL_SCALE)) {
                val lines = wrapLabel(text, roomX, LABEL_MAX_LINES) { measure(it, scale) } ?: continue
                if (lines.size * lineHeight * scale <= roomY) return RoomLabel(lines, scale)
            }
        }
        // The number only has to be no wider than the box itself: without it most small rooms would show nothing.
        if (number.isEmpty()) return null
        return listOf(1f, LABEL_SMALL_SCALE, LABEL_TINY_SCALE).firstOrNull { measure(number, it) <= width }?.let { RoomLabel(listOf(number), it) }
    }

    /**
     * Breaks [text] into lines no wider than [width]: a word joins the line while it fits, else it starts a new line.
     * A word wider than a whole line starts a new line and is broken by character; what is left of it is a line that
     * the next word may join. When the last piece of such a word is a single character, it takes one more from the
     * piece before it.
     *
     * Null when the text needs more than [maxLines] lines, when a character is too wide, or when a line would be a
     * single character (unless the whole text is one).
     */
    fun wrapLabel(text: String, width: Float, maxLines: Int, measure: (String) -> Float): List<String>? {
        val lines = ArrayList<String>()
        var line = ""
        for (word in text.trim().split(WHITESPACE)) {
            if (word.isEmpty()) continue
            val joined = if (line.isEmpty()) word else "$line $word"
            if (measure(joined) <= width) {
                line = joined
                continue
            }
            if (line.isNotEmpty()) {
                lines += line
                line = ""
            }
            if (measure(word) <= width) {
                line = word
                continue
            }
            val pieces = lines.size
            var at = 0
            while (at < word.length) {
                // A character outside the basic plane is two chars long.
                val end = word.offsetByCodePoints(at, 1)
                val next = line + word.substring(at, end)
                if (measure(next) <= width) {
                    line = next
                } else {
                    if (line.isEmpty()) return null
                    lines += line
                    line = word.substring(at, end)
                    if (measure(line) > width) return null
                }
                at = end
            }
            if (line.codePointCount(0, line.length) == 1 && lines.size > pieces) {
                // A last piece of one character is not left alone.
                val before = lines.last()
                val cut = before.offsetByCodePoints(before.length, -1)
                lines[lines.lastIndex] = before.substring(0, cut)
                line = before.substring(cut) + line
                if (measure(line) > width) return null
            }
            if (lines.size >= maxLines) return null
        }
        if (line.isNotEmpty()) lines += line
        val whole = text.trim()
        val single = whole.codePointCount(0, whole.length) > 1 && lines.any { it.codePointCount(0, it.length) == 1 }
        return lines.takeIf { it.isNotEmpty() && it.size <= maxLines && !single }
    }

    /** A room's name is written on at most this many lines. */
    const val LABEL_MAX_LINES = 3

    /** The smaller size tried for a name that does not fit: this multiple of the normal font size and line height. */
    const val LABEL_SMALL_SCALE = 0.8f

    /** The last size tried for a number, so that a narrow room is not left blank. */
    const val LABEL_TINY_SCALE = 0.65f

    /** A building is drawn turned when that shows it at least this many times as large. */
    const val TURN_GAIN = 1.15f

    private val WHITESPACE = Regex("\\s+")
    private const val INSIDE_BONUS = 1_000_000f
}
