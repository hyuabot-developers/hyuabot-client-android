package app.kobuggi.hyuabot.ui.cafeteria

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** 학식 보드의 24 격자 선 아이콘. 선 굵기는 보드 값 그대로. */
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

internal object CafeteriaIcons {
    val Share = lineIcon("CafeteriaShare", 2f, "M12 3v12", "m8 7 4-4 4 4", "M20 13v5a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2v-5")
    val ChevronDown = lineIcon("CafeteriaChevronDown", 3f, "m6 9 6 6 6-6")
    val ChevronLeft = lineIcon("CafeteriaChevronLeft", 2.5f, "m15 18-6-6 6-6")
    val ChevronRight = lineIcon("CafeteriaChevronRight", 2.5f, "m9 18 6-6-6-6")
    val Check = lineIcon("CafeteriaCheck", 2.25f, "M20 6 9 17l-5-5")
    val Close = lineIcon("CafeteriaClose", 2f, "M18 6 6 18", "m6 6 12 12")
    val Info = lineIcon("CafeteriaInfo", 2.4f, "M12 2.2a9.8 9.8 0 1 0 0 19.6 9.8 9.8 0 0 0 0-19.6Z", "M12 16.5v-5", "M12 7.6h.01")
    val ForkKnife = lineIcon(
        "CafeteriaForkKnife", 1.75f,
        "M3 2v7c0 1.1.9 2 2 2h4a2 2 0 0 0 2-2V2", "M7 2v20", "M21 15V2a5 5 0 0 0-5 5v6c0 1.1.9 2 2 2h3Zm0 0v7",
    )
    val WifiOff = lineIcon(
        "CafeteriaWifiOff", 1.75f,
        "M12 20h.01", "M8.5 16.43a5 5 0 0 1 7 0", "M5 12.86a10 10 0 0 1 5.17-2.69", "M19 12.86a10 10 0 0 0-2.01-1.52",
        "M2 8.82a15 15 0 0 1 4.18-2.65", "M22 8.82a15 15 0 0 0-11.29-3.76", "m2 2 20 20",
    )
}
