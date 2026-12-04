package app.kobuggi.hyuabot.ui.navigation

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * NavigationBar icons from the NavBar board: 24dp, 1.75 line icons; the selected tab uses the
 * filled variant of the same shape (M3 convention).
 */
private class TabPath(val data: String, val fillWhenSelected: Boolean = false)

private fun tabIcon(name: String, filled: Boolean, vararg paths: TabPath): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        paths.forEach { path ->
            val fill = filled && path.fillWhenSelected
            addPath(
                pathData = addPathNodes(path.data),
                fill = if (fill) SolidColor(Color.Black) else null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.75f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()

internal object NavigationIcons {
    private val shuttleOutline = tabIcon(
        "Shuttle", false,
        TabPath("M8 6v6"), TabPath("M15 6v6"), TabPath("M2 12h19.6"),
        TabPath("M18 18h3s.5-1.7.8-2.8c.1-.4.2-.8.2-1.2 0-.4-.1-.8-.2-1.2l-1.4-5C20.1 6.8 19.1 6 18 6H4a2 2 0 0 0-2 2v10h3"),
        TabPath("M5 18a2 2 0 1 0 4 0a2 2 0 1 0-4 0"), TabPath("M14 18a2 2 0 1 0 4 0a2 2 0 1 0-4 0"),
    )
    private val shuttleFilled: ImageVector = ImageVector.Builder("ShuttleFilled", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(
            pathData = addPathNodes(
                "M4 5h14c1.3 0 2.4.9 2.8 2.1l1.4 5c.1.5.2.9.2 1.4v3.5a1 1 0 0 1-1 1h-2.7a2.6 2.6 0 0 0-5.2 0H9.6a2.6 2.6 0 0 0-5.2 0H3a1 1 0 0 1-1-1V7a2 2 0 0 1 2-2Z" +
                    " M4 7.5v4h3.4v-4Z M9.4 7.5v4h4.6v-4Z M16 7.5v4h3.1l-1.1-4Z",
            ),
            fill = SolidColor(Color.Black),
            pathFillType = PathFillType.EvenOdd,
        )
        addPath(pathData = addPathNodes("M5.1 18.5a1.9 1.9 0 1 0 3.8 0a1.9 1.9 0 1 0-3.8 0Z"), fill = SolidColor(Color.Black))
        addPath(pathData = addPathNodes("M14.2 18.5a1.9 1.9 0 1 0 3.8 0a1.9 1.9 0 1 0-3.8 0Z"), fill = SolidColor(Color.Black))
    }.build()

    private val busOutline = tabIcon(
        "Bus", false,
        TabPath("M4 6 2 7"), TabPath("M10 6h4"), TabPath("m22 7-2-1"),
        TabPath("M6 3h12a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2Z"),
        TabPath("M4 11h16"), TabPath("M8 15h.01"), TabPath("M16 15h.01"), TabPath("M6 19v2"), TabPath("M18 21v-2"),
    )

    /**
     * Filled bus: the body is solid with the windshield and the two lamps punched out (even-odd), the way the
     * Material filled icons do it. Stroking the same shape black-on-black would hide every detail.
     */
    private val busFilled: ImageVector = ImageVector.Builder("BusFilled", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(
            pathData = addPathNodes(
                "M6 3h12a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2Z" +
                    " M7 5.4h10a1 1 0 0 1 1 1v3.2H6V6.4a1 1 0 0 1 1-1Z" +
                    " M6.7 15a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0-2.6 0Z" +
                    " M14.7 15a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0-2.6 0Z",
            ),
            fill = SolidColor(Color.Black),
            pathFillType = PathFillType.EvenOdd,
        )
        listOf("M4 6 2 7", "m22 7-2-1", "M6 19v2", "M18 21v-2").forEach { d ->
            addPath(
                pathData = addPathNodes(d),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.75f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()

    private val subwayOutline = tabIcon(
        "Subway", false,
        TabPath("M8 3.1V7a4 4 0 0 0 8 0V3.1"),
        TabPath("M9 19c-2.8 0-5-2.2-5-5v-4a8 8 0 0 1 16 0v4c0 2.8-2.2 5-5 5Z"),
        TabPath("m8 19-2 3"), TabPath("m16 19 2 3"),
    )

    /** Filled train front: solid body with the windshield and two lamps punched out; the legs stay strokes. */
    private val subwayFilled: ImageVector = ImageVector.Builder("SubwayFilled", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(
            pathData = addPathNodes(
                "M9 19c-2.8 0-5-2.2-5-5v-4a8 8 0 0 1 16 0v4c0 2.8-2.2 5-5 5Z" +
                    " M8.7 4.6V7a3.3 3.3 0 0 0 6.6 0V4.6A7.2 7.2 0 0 0 8.7 4.6Z" +
                    " M7.4 14.6a1.2 1.2 0 1 0 2.4 0a1.2 1.2 0 1 0-2.4 0Z" +
                    " M14.2 14.6a1.2 1.2 0 1 0 2.4 0a1.2 1.2 0 1 0-2.4 0Z",
            ),
            fill = SolidColor(Color.Black),
            pathFillType = PathFillType.EvenOdd,
        )
        listOf("m8 19-2 3", "m16 19 2 3").forEach { d ->
            addPath(
                pathData = addPathNodes(d),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.75f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()

    private fun cafeteria(filled: Boolean) = tabIcon(
        "Cafeteria", filled,
        TabPath("M3 2v7c0 1.1.9 2 2 2h4a2 2 0 0 0 2-2V2"), TabPath("M7 2v20"),
        TabPath("M21 15V2a5 5 0 0 0-5 5v6c0 1.1.9 2 2 2h3Zm0 0v7", fillWhenSelected = true),
    )

    private val campusOutline = tabIcon(
        "Campus", false,
        TabPath("M4.5 3h4A1.5 1.5 0 0 1 10 4.5v4A1.5 1.5 0 0 1 8.5 10h-4A1.5 1.5 0 0 1 3 8.5v-4A1.5 1.5 0 0 1 4.5 3Z"),
        TabPath("M15.5 3h4A1.5 1.5 0 0 1 21 4.5v4a1.5 1.5 0 0 1-1.5 1.5h-4A1.5 1.5 0 0 1 14 8.5v-4A1.5 1.5 0 0 1 15.5 3Z"),
        TabPath("M15.5 14h4a1.5 1.5 0 0 1 1.5 1.5v4a1.5 1.5 0 0 1-1.5 1.5h-4a1.5 1.5 0 0 1-1.5-1.5v-4a1.5 1.5 0 0 1 1.5-1.5Z"),
        TabPath("M4.5 14h4A1.5 1.5 0 0 1 10 15.5v4A1.5 1.5 0 0 1 8.5 21h-4A1.5 1.5 0 0 1 3 19.5v-4A1.5 1.5 0 0 1 4.5 14Z"),
    )
    private val campusFilled: ImageVector = ImageVector.Builder("CampusFilled", 24.dp, 24.dp, 24f, 24f).apply {
        listOf(2.5f to 2.5f, 13.5f to 2.5f, 13.5f to 13.5f, 2.5f to 13.5f).forEach { (x, y) ->
            addPath(
                pathData = addPathNodes("M${x + 2} ${y}h4a2 2 0 0 1 2 2v4a2 2 0 0 1-2 2h-4a2 2 0 0 1-2-2v-4a2 2 0 0 1 2-2Z"),
                fill = SolidColor(Color.Black),
            )
        }
    }.build()

    private val cache = HashMap<Pair<TopLevelTab, Boolean>, ImageVector>()

    fun forTab(tab: TopLevelTab, selected: Boolean): ImageVector = cache.getOrPut(tab to selected) {
        when (tab) {
            TopLevelTab.Shuttle -> if (selected) shuttleFilled else shuttleOutline
            TopLevelTab.Bus -> if (selected) busFilled else busOutline
            TopLevelTab.Subway -> if (selected) subwayFilled else subwayOutline
            TopLevelTab.Cafeteria -> cafeteria(selected)
            TopLevelTab.Campus -> if (selected) campusFilled else campusOutline
        }
    }
}
