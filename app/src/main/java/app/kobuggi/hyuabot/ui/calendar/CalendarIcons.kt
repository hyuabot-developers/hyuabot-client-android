package app.kobuggi.hyuabot.ui.calendar

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** 학사일정 보드의 24 격자 선 아이콘. 색은 Icon tint로 입힌다. */
internal object CalendarIcons {
    /** 뒤로 화살표: 선 2. */
    val Back: ImageVector = lineIcon("CalendarBack", 2f, "M19 12H5", "m12 19-7-7 7-7")

    /** 이전 달 꺾쇠: 선 2.5. */
    val ChevronLeft: ImageVector = lineIcon("CalendarChevronLeft", 2.5f, "m15 18-6-6 6-6")

    /** 다음 달 꺾쇠: 선 2.5. */
    val ChevronRight: ImageVector = lineIcon("CalendarChevronRight", 2.5f, "m9 18 6-6-6-6")

    /** 빈 날짜 달력: 선 1.5. */
    val CalendarEmpty: ImageVector = lineIcon(
        "CalendarEmpty",
        1.5f,
        "M5 4h14a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2z",
        "M16 2v4",
        "M8 2v4",
        "M3 10h18",
    )

    /** 오류 와이파이 끊김: 선 1.75. */
    val WifiOff: ImageVector = lineIcon(
        "CalendarWifiOff",
        1.75f,
        "M12 20h.01",
        "M8.5 16.43a5 5 0 0 1 7 0",
        "M5 12.86a10 10 0 0 1 5.17-2.69",
        "M19 12.86a10 10 0 0 0-2.01-1.52",
        "M2 8.82a15 15 0 0 1 4.18-2.65",
        "M22 8.82a15 15 0 0 0-11.29-3.76",
        "m2 2 20 20",
    )

    private fun lineIcon(name: String, stroke: Float, vararg paths: String): ImageVector =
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
}
