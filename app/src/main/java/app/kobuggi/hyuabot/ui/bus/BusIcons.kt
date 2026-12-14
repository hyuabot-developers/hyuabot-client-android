package app.kobuggi.hyuabot.ui.bus

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** 버스 보드의 24 격자 선 아이콘(lucide). 선 굵기는 보드 값 그대로. */
private fun lineIcon(name: String, stroke: Float, vararg paths: String): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        paths.forEach { data ->
            addPath(
                pathData = addPathNodes(data),
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = stroke,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()

internal object BusIcons {
    val SlidersHorizontal = lineIcon(
        "BusSlidersHorizontal", 2.4f,
        "M21 4h-7", "M10 4H3", "M21 12h-9", "M8 12H3", "M21 20h-5", "M12 20H3", "M14 2v4", "M8 10v4", "M16 18v4",
    )
    val Megaphone = lineIcon("BusMegaphone", 2.4f, "m3 11 18-5v12L3 14v-3z", "M11.6 16.8a3 3 0 1 1-5.8-1.6")
    val Info = lineIcon(
        "BusInfo", 2.25f,
        "M12 2.2a9.8 9.8 0 1 0 0 19.6 9.8 9.8 0 0 0 0-19.6Z", "M12 16.5v-5", "M12 7.6h.01",
    )
    val Clock = lineIcon("BusClock", 2.6f, "M12 2a10 10 0 1 0 0 20 10 10 0 0 0 0-20Z", "M12 6v6l4 2")
    val History = lineIcon(
        "BusHistory", 2.6f,
        "M3 12a9 9 0 1 0 9-9 9.75 9.75 0 0 0-6.74 2.74L3 8", "M3 3v5h5", "M12 7v5l4 2",
    )
    val BusFront = lineIcon(
        "BusFront", 2.4f,
        "M4 6 2 7", "M10 6h4", "m22 7-2-1", "M6 3h12a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2Z",
        "M4 11h16", "M8 15h.01", "M16 15h.01", "M6 19v2", "M18 21v-2",
    )
    val CircleHelp = lineIcon(
        "BusCircleHelp", 2.4f,
        "M12 2a10 10 0 1 0 0 20 10 10 0 0 0 0-20Z", "M9.09 9a3 3 0 0 1 5.83 1c0 2-3 3-3 3", "M12 17h.01",
    )
    val MessageCircle = lineIcon("BusMessageCircle", 2.4f, "M7.9 20A9 9 0 1 0 4 16.1L2 22Z")
    val ChevronDown = lineIcon("BusChevronDown", 2.6f, "m6 9 6 6 6-6")
    val ChevronRight = lineIcon("BusChevronRight", 2.6f, "m9 18 6-6-6-6")
    val ChevronsUpDown = lineIcon("BusChevronsUpDown", 2.8f, "m7 15 5 5 5-5", "m7 9 5-5 5 5")
    val Close = lineIcon("BusClose", 2f, "M18 6 6 18", "m6 6 12 12")
    val ArrowLeft = lineIcon("BusArrowLeft", 2f, "m12 19-7-7 7-7", "M19 12H5")
    val Check = lineIcon("BusCheck", 3f, "M20 6 9 17l-5-5")
    val Phone = lineIcon(
        "BusPhone", 2.4f,
        "M22 16.92v3a2 2 0 0 1-2.18 2 19.79 19.79 0 0 1-8.63-3.07 19.5 19.5 0 0 1-6-6 19.79 19.79 0 0 1-3.07-8.67A2 2 0 0 1 4.11 2h3a2 2 0 0 1 2 1.72 12.84 12.84 0 0 0 .7 2.81 2 2 0 0 1-.45 2.11L8.09 9.91a16 16 0 0 0 6 6l1.27-1.27a2 2 0 0 1 2.11-.45 12.84 12.84 0 0 0 2.81.7A2 2 0 0 1 22 16.92z",
    )
    val CalendarX = lineIcon(
        "BusCalendarX", 1.75f,
        "M8 2v4", "M16 2v4", "M21 13V6a2 2 0 0 0-2-2H5a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h8", "M3 10h18", "m17 22 5-5", "m22 22-5-5",
    )
}
