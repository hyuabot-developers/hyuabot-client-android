package app.kobuggi.hyuabot.ui.subway

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** 전철 보드의 24 격자 선 아이콘. 선 굵기는 보드 값 그대로. */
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

internal object SubwayIcons {
    val ChevronRight = lineIcon("SubwayChevronRight", 3f, "m9 18 6-6-6-6")
    val ChevronDown = lineIcon("SubwayChevronDown", 2.5f, "m6 9 6 6 6-6")
    val Check = lineIcon("SubwayCheck", 2.25f, "M20 6 9 17l-5-5")
}
