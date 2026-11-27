package app.kobuggi.hyuabot.ui.commuter

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** 통학버스 보드의 24 격자 선 아이콘. 선 굵기는 보드 값 그대로(아이콘마다 다름). */
internal object CommuterIcons {
    private fun line(name: String, stroke: Float, vararg paths: String): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            paths.forEach { data ->
                addPath(
                    pathData = addPathNodes(data),
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = stroke,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()

    val Back = line("CommuterBack", 2f, "M19 12H5", "m12 19-7-7 7-7")
    val NearMe = line("CommuterNearMe", 1.75f, "M3 11 22 2l-9 19-2-8-8-2z")
    val LocationOff = line(
        "CommuterLocationOff", 1.75f,
        "M12.75 7.09a3 3 0 0 1 2.16 2.16",
        "M17.072 17.072c-1.634 2.17-3.527 3.912-4.471 4.727a1 1 0 0 1-1.202 0C9.539 20.193 4 14.993 4 10a8 8 0 0 1 1.432-4.568",
        "m2 2 20 20",
        "M8.475 2.818A8 8 0 0 1 20 10c0 1.183-.31 2.377-.81 3.533",
        "M9.13 9.13a3 3 0 0 0 3.74 3.74",
    )
    val ChevronRight = line("CommuterChevronRight", 3f, "m9 18 6-6-6-6")
    val ChevronDown = line("CommuterChevronDown", 2.5f, "m6 9 6 6 6-6")
    val Check = line("CommuterCheck", 2.25f, "M20 6 9 17l-5-5")
    val Map = line(
        "CommuterMap", 1.75f,
        "M14.106 5.553a2 2 0 0 0 1.788 0l3.659-1.83A1 1 0 0 1 21 4.619v12.764a1 1 0 0 1-.553.894l-4.553 2.277a2 2 0 0 1-1.788 0l-4.212-2.106a2 2 0 0 0-1.788 0l-3.659 1.83A1 1 0 0 1 3 19.381V6.618a1 1 0 0 1 .553-.894l4.553-2.277a2 2 0 0 1 1.788 0z",
        "M15 5.764v15",
        "M9 3.236v15",
    )
    val Bus = line("CommuterBus", 2.5f, "M8 3h8a3 3 0 0 1 3 3v9a3 3 0 0 1-3 3H8a3 3 0 0 1-3-3V6a3 3 0 0 1 3-3Z", "M5 11h14M8 21v-3M16 21v-3")
    val WifiOff = line(
        "CommuterWifiOff", 1.75f,
        "M12 20h.01",
        "M8.5 16.43a5 5 0 0 1 7 0",
        "M5 12.86a10 10 0 0 1 5.17-2.69",
        "M19 12.86a10 10 0 0 0-2.01-1.52",
        "M2 8.82a15 15 0 0 1 4.18-2.65",
        "M22 8.82a15 15 0 0 0-11.29-3.76",
        "m2 2 20 20",
    )
}
