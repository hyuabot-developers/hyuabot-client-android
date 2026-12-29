package app.kobuggi.hyuabot.ui.map

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow

private const val FOCUS_MAX_ZOOM = 2f
private const val CONTENT_MAX_ZOOM = 4f
private const val DOUBLE_TAP_ZOOM = 2f
private const val TOILET_MARK = "WC"
private const val ELEVATOR_MARK = "EV"

/** The colours of a floor drawing, taken from the app's theme so that it follows light and dark. */
private class FloorColors(
    val corridor: Color,
    val cell: Color,
    val room: Color,
    val toilet: Color,
    val lift: Color,
    val line: Color,
    val text: Color,
    val mutedText: Color,
    val accent: Color,
    val onAccent: Color,
    val casing: Color,
)

/** The colours of a floor drawing, from the app's theme. */
@Composable
private fun floorColors(): FloorColors {
    val scheme = MaterialTheme.colorScheme
    return FloorColors(
        corridor = scheme.surfaceContainerLow,
        cell = scheme.surfaceContainerHighest,
        room = brandTint(),
        toilet = scheme.tertiaryContainer,
        lift = scheme.secondaryContainer,
        line = scheme.outline,
        text = scheme.onSurface,
        mutedText = scheme.onSurfaceVariant,
        accent = scheme.primary,
        onAccent = scheme.onPrimary,
        casing = scheme.surface,
    )
}

/** The shapes of one floor in its own pixel space, and its labels. Built once for a floor. */
private class FloorShapes(floor: IndoorFloor, private val measurer: TextMeasurer, private val label: TextStyle, mark: TextStyle) {
    val corridors = Path().apply { floor.corridors.forEach { addRing(it) } }
    val cells = pathOf(floor) { it.kind == IndoorKind.CELL }
    val rooms = pathOf(floor) { it.kind == IndoorKind.ROOM }
    val toilets = pathOf(floor) { it.kind == IndoorKind.TOILET }
    val lifts = pathOf(floor) { it.kind == IndoorKind.STAIRS || it.kind == IndoorKind.ELEVATOR }
    val outlines = pathOf(floor) { true }

    /** The label style at each multiple of its size that has been asked for. */
    private val styles = HashMap<Float, TextStyle>()

    /** The height of one line at the normal style. */
    private val lineHeight = measurer.measure("0", label).size.height.toFloat()

    // Measuring is costly and a drawing is redrawn on every move: widths and laid out texts are measured once.
    private val widths = HashMap<Pair<String, Float>, Float>()
    private val texts = HashMap<Pair<String, Float>, TextLayoutResult>()

    /** Room labels: where each is written and the room left around that point, in pixels (none without a shape). */
    val labels: List<Label> = floor.spaces.flatMap { space ->
        val points = space.rooms.map { FloorPoint(it.x, it.y) }
        space.rooms.mapIndexed { index, room ->
            // Rooms of one space keep out of each other's way.
            val others = points.filterIndexed { other, _ -> other != index }
            val around = IndoorLogic.labelRoom(space.polygon, points[index], others)
            Label(room, around.halfWidth * 2f, around.halfHeight * 2f, space.polygon.isEmpty())
        }
    }

    private fun style(scale: Float) =
        if (scale == 1f) {
            label
        } else {
            styles.getOrPut(scale) { label.copy(fontSize = label.fontSize * scale, lineHeight = label.lineHeight * scale) }
        }

    private fun width(text: String, scale: Float): Float =
        widths.getOrPut(text to scale) {
            measurer.measure(text, style(scale), softWrap = false, maxLines = 1).size.width.toFloat()
        }

    /** [lines] as they are drawn: one below the other, each in the middle. The lines are never broken again. */
    private fun text(lines: List<String>, scale: Float): TextLayoutResult =
        texts.getOrPut(lines.joinToString("\n") to scale) {
            measurer.measure(lines.joinToString("\n"), style(scale).copy(textAlign = TextAlign.Center), softWrap = false)
        }

    /**
     * What is written on a room with a shape when a pixel is [scale] on screen: its name where that fits the label's
     * box inside [margin], else its number, else nothing. The answer is kept for a small range of scales and worked out at
     * the range's lower end, so that it is not worked out again on every frame and never spills while zooming.
     */
    fun fitted(label: Label, scale: Float, margin: Float): TextLayoutResult? {
        val step = floor(ln(scale) / ln(ZOOM_STEP)).toInt()
        if (label.step != step) {
            val low = ZOOM_STEP.pow(step)
            val room = label.room
            val chosen = IndoorLogic.roomLabel(room.name, room.number, label.width * low, label.height * low, margin, lineHeight, ::width)
            label.step = step
            label.fitted = chosen?.let { text(it.lines, it.scale) }
        }
        return label.fitted
    }

    /** A room's number on one line: below the dot of a room without a shape, and on the selected room when nothing fits. */
    fun number(label: Label): TextLayoutResult = text(listOf(label.room.number), 1f)

    /** Marks of toilets, elevators and stairs, at the middle of each shape. */
    val marks: List<Mark> = floor.spaces.filter { it.kind != IndoorKind.ROOM && it.kind != IndoorKind.CELL && it.polygon.size >= 3 }.map { space ->
        val left = space.polygon.minOf { it[0] }.toFloat()
        val right = space.polygon.maxOf { it[0] }.toFloat()
        val top = space.polygon.minOf { it[1] }.toFloat()
        val bottom = space.polygon.maxOf { it[1] }.toFloat()
        val text = when (space.kind) {
            IndoorKind.TOILET -> measurer.measure(TOILET_MARK, mark)
            IndoorKind.ELEVATOR -> measurer.measure(ELEVATOR_MARK, mark)
            else -> null
        }
        Mark((left + right) / 2f, (top + bottom) / 2f, minOf(right - left, bottom - top), text)
    }

    /** [width] and [height] are the box left for the label around its point, in pixels. */
    class Label(val room: IndoorRoom, val width: Float, val height: Float, val shapeless: Boolean) {
        val x = room.x.toFloat()
        val y = room.y.toFloat()

        /** The range of scales [fitted] was worked out for. */
        var step = Int.MIN_VALUE
        var fitted: TextLayoutResult? = null
    }

    /** [text] is null for stairs, which are drawn as steps. [size] is the shorter side of the shape in pixels. */
    class Mark(val x: Float, val y: Float, val size: Float, val text: TextLayoutResult?)

    private companion object {
        /** Labels are fitted again each time the scale has grown by this factor. */
        const val ZOOM_STEP = 1.05f

        fun pathOf(floor: IndoorFloor, wanted: (IndoorSpace) -> Boolean) =
            Path().apply { floor.spaces.forEach { if (wanted(it)) addRing(it.polygon) } }

        fun Path.addRing(ring: List<List<Int>>) {
            if (ring.size < 3) return
            ring.forEachIndexed { index, point ->
                if (index == 0) moveTo(point[0].toFloat(), point[1].toFloat()) else lineTo(point[0].toFloat(), point[1].toFloat())
            }
            close()
        }
    }
}

/**
 * One floor drawn from the vector data: corridors, rooms with their names (their numbers where a name does not fit),
 * toilets, stairs and elevators, and spaces without a name as plain shapes. Pinch to zoom, drag to move, double tap to zoom in.
 *
 * [selected] is highlighted and gets a pin. The view starts on [focus] (the whole floor when empty) and starts over
 * whenever [focusKey] or the floor changes; a change of the view's size alone keeps the zoom and the place the user
 * left. [onTap] gets the room that was tapped, or null for a tap on nothing; without it taps do nothing.
 *
 * [extent] is the largest width and height among the floors of the floor's building (see [IndoorLogic.extent]). With
 * it, the floor is drawn a quarter turn clockwise when that shows the building larger in this view; only the shapes
 * turn, texts and marks stay upright. Everything passed in and out is still in the floor's own pixels.
 */
@Composable
fun IndoorFloorView(
    floor: IndoorFloor,
    description: String,
    modifier: Modifier = Modifier,
    selected: RoomSpot? = null,
    focus: List<FloorPoint> = emptyList(),
    focusKey: Any? = null,
    extent: FloorPoint? = null,
    onTap: ((RoomSpot?) -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val colors = floorColors()
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum", fontSize = 11.sp, lineHeight = 14.sp)
    val markStyle = labelStyle.copy(fontWeight = FontWeight.Bold, fontSize = 9.sp, lineHeight = 12.sp)
    val density = LocalDensity.current
    val currentOnTap by rememberUpdatedState(onTap)

    BoxWithConstraints(modifier = modifier.clipToBounds().background(scheme.surface).semantics { contentDescription = description }) {
        val viewWidth = constraints.maxWidth.toFloat()
        val viewHeight = constraints.maxHeight.toFloat()
        // The floor as it is drawn: turned with its building when that shows it larger in this view. It is decided when
        // the view is first laid out and again only when its width changes (the device is turned), not when the room
        // panel below changes its height: the drawing must not flip under the user's finger.
        val turn = remember(extent, viewWidth) {
            extent != null && IndoorLogic.isTurned(extent.x, extent.y, viewWidth, viewHeight)
        }
        val plan = remember(floor, turn) { if (turn) IndoorLogic.turned(floor) else floor }
        val shapes = remember(plan, measurer, labelStyle, markStyle) {
            FloorShapes(plan, measurer, labelStyle, markStyle)
        }
        val shownSelected = remember(plan, selected) { selected?.let { IndoorLogic.sameRoom(it, floor, plan) } }
        // The selected room's shape: built once, not on every frame.
        val selectedPath = remember(plan, shownSelected) {
            shownSelected?.let { plan.spaces.getOrNull(it.space) }?.polygon?.takeIf { it.size >= 3 }?.let { ring ->
                Path().apply {
                    ring.forEachIndexed { index, point ->
                        val x = point[0].toFloat()
                        val y = point[1].toFloat()
                        if (index == 0) moveTo(x, y) else lineTo(x, y)
                    }
                    close()
                }
            }
        }
        val shownFocus = if (turn) IndoorLogic.turned(focus, floor.height) else focus
        val padding = with(density) { 24.dp.toPx() }
        val touch = with(density) { 20.dp.toPx() }
        val base = remember(plan, viewWidth, viewHeight) { IndoorLogic.fit(plan.width, plan.height, viewWidth, viewHeight, padding) }
        // The view is the user's until the floor or the focus key changes: selecting a room changes the height (the
        // panel below grows) but must not undo the zoom and the place.
        var view by remember(plan, focusKey) {
            mutableStateOf(
                if (shownFocus.isEmpty()) {
                    // The drawing itself, which may be a small part of its picture.
                    IndoorLogic.focus(IndoorLogic.contentBox(plan), base, viewWidth, viewHeight, padding, CONTENT_MAX_ZOOM)
                } else {
                    // Room for the pin and the labels around the points in focus.
                    IndoorLogic.focus(shownFocus, base, viewWidth, viewHeight, padding * 3, FOCUS_MAX_ZOOM)
                },
            )
        }
        // The size the view was last brought in line with.
        val sized = remember(plan, focusKey) { floatArrayOf(viewWidth, viewHeight) }
        LaunchedEffect(viewWidth, viewHeight) {
            if (sized[0] != viewWidth || sized[1] != viewHeight) {
                // The selected room's pin stays in sight when the panel grows over where it was.
                val pin = shownSelected?.let { FloorPoint(it.room.x, it.room.y) }
                view = IndoorLogic.resized(
                    view, base, pin, plan.width, plan.height, sized[0], sized[1], viewWidth, viewHeight, padding * 2,
                )
                sized[0] = viewWidth
                sized[1] = viewHeight
            }
        }
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(plan, base, focusKey) {
                    detectTransformGestures { centroid, pan, zoom, _ ->
                        view = IndoorLogic.transform(
                            view, base, zoom, centroid.x, centroid.y, pan.x, pan.y, plan.width, plan.height, viewWidth, viewHeight,
                        )
                    }
                }
                .pointerInput(plan, base, focusKey) {
                    detectTapGestures(
                        onDoubleTap = { at ->
                            view = IndoorLogic.transform(
                                view, base, DOUBLE_TAP_ZOOM, at.x, at.y, 0f, 0f, plan.width, plan.height, viewWidth, viewHeight,
                            )
                        },
                        onTap = { at ->
                            val x = (at.x - view.offsetX) / view.scale
                            val y = (at.y - view.offsetY) / view.scale
                            val hit = IndoorLogic.roomAt(plan, x, y, touch / view.scale)
                            // The room is reported as it is on the floor itself, not on its turned copy.
                            currentOnTap?.invoke(hit?.let { IndoorLogic.sameRoom(it, plan, floor) })
                        },
                    )
                },
        ) {
            drawFloor(plan, shapes, colors, view, base, shownSelected, selectedPath)
        }
    }
}

@Suppress("LongParameterList")
private fun DrawScope.drawFloor(
    floor: IndoorFloor,
    shapes: FloorShapes,
    colors: FloorColors,
    view: FloorFit,
    base: FloorFit,
    selected: RoomSpot?,
    selectedPath: Path?,
) {
    val hairline = 1.dp.toPx() / view.scale
    withTransform({
        translate(view.offsetX, view.offsetY)
        scale(view.scale, view.scale, pivot = Offset.Zero)
    }) {
        drawPath(shapes.corridors, colors.corridor)
        drawPath(shapes.cells, colors.cell)
        drawPath(shapes.rooms, colors.room)
        drawPath(shapes.toilets, colors.toilet)
        drawPath(shapes.lifts, colors.lift)
        drawPath(shapes.outlines, colors.line, style = Stroke(width = hairline, join = StrokeJoin.Round))
        if (selectedPath != null) {
            drawPath(selectedPath, colors.accent.copy(alpha = 0.32f))
            drawPath(selectedPath, colors.accent, style = Stroke(width = hairline * 2.5f, join = StrokeJoin.Round))
        }
    }

    fun screen(x: Float, y: Float) = Offset(x * view.scale + view.offsetX, y * view.scale + view.offsetY)

    // Marks and room numbers keep their size on screen, and are left out where their space is too small for them.
    shapes.marks.forEach { mark ->
        val room = mark.size * view.scale
        val at = screen(mark.x, mark.y)
        val text = mark.text
        if (text != null) {
            if (room >= text.size.width + 4.dp.toPx()) {
                drawText(text, colors.mutedText, Offset(at.x - text.size.width / 2f, at.y - text.size.height / 2f))
            }
        } else if (room >= 14.dp.toPx()) {
            // Stairs: three steps.
            val half = 5.dp.toPx()
            for (step in -1..1) {
                val y = at.y + step * 3.5f.dp.toPx()
                drawLine(colors.mutedText, Offset(at.x - half, y), Offset(at.x + half, y), strokeWidth = 1.5f.dp.toPx(), cap = StrokeCap.Round)
            }
        }
    }
    val zoomedIn = view.scale >= base.scale * 2f
    val margin = 2.dp.toPx()
    // How far the selected room's label reaches above its point: the pin stays clear of it.
    var selectedLabelTop = 0f
    shapes.labels.forEach { label ->
        val at = screen(label.x, label.y)
        if (label.shapeless) drawCircle(colors.line, radius = 2.5f.dp.toPx(), center = at)
        val isSelected = selected != null && selected.floor == floor.index && label.room == selected.room
        // A room's name where it fits at this zoom, else its number, else nothing. The selected room always has at
        // least its number; a room without a shape has its number when zoomed in or selected.
        val text = when {
            label.shapeless -> shapes.number(label).takeIf { zoomedIn || isSelected }
            else -> shapes.fitted(label, view.scale, margin) ?: shapes.number(label).takeIf { isSelected }
        }
        if (text != null) {
            val below = if (label.shapeless) 4.dp.toPx() else -text.size.height / 2f
            drawText(text, colors.text, Offset(at.x - text.size.width / 2f, at.y + below))
            if (!label.shapeless && isSelected) selectedLabelTop = text.size.height / 2f
        }
    }

    if (selected != null && selected.floor == floor.index) {
        // The tip stays above the room's label so that the label can still be read.
        val at = screen(selected.room.x.toFloat(), selected.room.y.toFloat())
        drawPin(Offset(at.x, at.y - maxOf(9.dp.toPx(), selectedLabelTop + 2.dp.toPx())), colors)
    }
}

/** A map pin whose tip is at [tip]. */
private fun DrawScope.drawPin(tip: Offset, colors: FloorColors) {
    val radius = 11.dp.toPx()
    val centre = Offset(tip.x, tip.y - 26.dp.toPx())
    val body = Path().apply {
        moveTo(tip.x, tip.y)
        lineTo(centre.x - radius * 0.86f, centre.y + radius * 0.5f)
        lineTo(centre.x + radius * 0.86f, centre.y + radius * 0.5f)
        close()
    }
    drawCircle(colors.casing, radius = radius + 2.dp.toPx(), center = centre)
    drawPath(body, colors.accent)
    drawCircle(colors.accent, radius = radius, center = centre)
    drawCircle(colors.onAccent, radius = 4.dp.toPx(), center = centre)
}
