package app.kobuggi.hyuabot.ui.contact

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Contact board icons (24 grid). Line icons use a 2 stroke unless noted; the phone glyph is filled. */
internal object ContactIcons {
    private fun line(name: String, width: Float, vararg paths: String): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            paths.forEach {
                addPath(
                    pathData = addPathNodes(it),
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = width,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()

    val Back = line("ContactBack", 2f, "M19 12H5", "m12 19-7-7 7-7")

    /** Circle r7 at (11, 11) + handle. */
    private const val LENS = "M4 11a7 7 0 1 0 14 0a7 7 0 1 0-14 0"
    val Search = line("ContactSearch", 2f, LENS, "m20 20-3.5-3.5")
    val SearchLarge = line("ContactSearchLarge", 1.5f, LENS, "m20 20-3.5-3.5")
    val Close = line("ContactClose", 2f, "M18 6 6 18M6 6l12 12")

    /** Copy (1.75 stroke): rect 8,8 12x12 r2 + back sheet. */
    val Copy = line(
        "ContactCopy", 1.75f,
        "M10 8h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2h-8a2 2 0 0 1-2-2v-8a2 2 0 0 1 2-2Z",
        "M16 8V5a1 1 0 0 0-1-1H5a1 1 0 0 0-1 1v10a1 1 0 0 0 1 1h3",
    )
    val Share = line("ContactShare", 1.75f, "M12 15V3", "m8 7 4-4 4 4", "M5 12v7a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2v-7")

    val Phone: ImageVector = ImageVector.Builder("ContactPhone", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(
            pathData = addPathNodes(
                "M6.6 10.8a15.1 15.1 0 0 0 6.6 6.6l2.2-2.2a1 1 0 0 1 1-.25 11.4 11.4 0 0 0 3.6.57 1 1 0 0 1 1 1V20a1 1 0 0 1-1 1A17 17 0 0 1 3 4a1 1 0 0 1 1-1h3.5a1 1 0 0 1 1 1c0 1.25.2 2.45.57 3.57a1 1 0 0 1-.25 1z",
            ),
            fill = SolidColor(Color.Black),
        )
    }.build()
}
