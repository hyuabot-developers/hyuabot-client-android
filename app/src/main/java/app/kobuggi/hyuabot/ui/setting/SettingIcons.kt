package app.kobuggi.hyuabot.ui.setting

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

private class LinePath(val data: String, val filled: Boolean = false)

private fun lineIcon(name: String, stroke: Float, vararg paths: LinePath): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        paths.forEach { path ->
            addPath(
                pathData = addPathNodes(path.data),
                fill = if (path.filled) SolidColor(Color.Black) else null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = stroke,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()

private const val CIRCLE = "M3 12a9 9 0 1 0 18 0a9 9 0 1 0-18 0"
private const val MAGNIFIER_LENS = "M18 11a7 7 0 1 0-14 0a7 7 0 1 0 14 0"
private const val CHECK = "M20 6 9 17l-5-5"

/** 설정·라이선스·생일 보드의 24 격자 선 아이콘 (lucide 경로). */
internal object SettingIcons {
    val Theme = lineIcon("Theme", 1.75f, LinePath(CIRCLE), LinePath("M12 3v18a9 9 0 0 0 0-18Z", filled = true))
    val Home = lineIcon(
        "Home", 1.75f,
        LinePath("M15 21v-8a1 1 0 0 0-1-1h-4a1 1 0 0 0-1 1v8"),
        LinePath("M3 10a2 2 0 0 1 .709-1.528l7-5.999a2 2 0 0 1 2.582 0l7 5.999A2 2 0 0 1 21 10v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"),
    )
    val Globe = lineIcon("Globe", 1.75f, LinePath(CIRCLE), LinePath("M3 12h18"), LinePath("M12 3a14 14 0 0 1 0 18a14 14 0 0 1 0-18"))
    val Analytics = lineIcon(
        "Analytics", 1.75f,
        LinePath("M3 3v16a2 2 0 0 0 2 2h16"), LinePath("M18 17V9"), LinePath("M13 17V5"), LinePath("M8 17v-3"),
    )
    val ShieldCheck = lineIcon(
        "ShieldCheck", 1.75f,
        LinePath("M20 13c0 5-3.5 7.5-7.66 8.95a1 1 0 0 1-.67-.01C7.5 20.5 4 18 4 13V6a1 1 0 0 1 1-1c2 0 4.5-1.2 6.24-2.72a1.17 1.17 0 0 1 1.52 0C14.51 3.81 17 5 19 5a1 1 0 0 1 1 1z"),
        LinePath("m9 12 2 2 4-4"),
    )
    val Help = lineIcon("Help", 1.75f, LinePath(CIRCLE), LinePath("M9.1 9a3 3 0 0 1 5.8 1c0 2-3 3-3 3"), LinePath("M12 17h.01"))
    val Sparkles = lineIcon(
        "Sparkles", 1.75f,
        LinePath("M9.94 15.5A2 2 0 0 0 8.5 14.06l-6.14-1.58a.5.5 0 0 1 0-.96L8.5 9.94A2 2 0 0 0 9.94 8.5l1.58-6.14a.5.5 0 0 1 .96 0L14.06 8.5A2 2 0 0 0 15.5 9.94l6.14 1.58a.5.5 0 0 1 0 .96L15.5 14.06a2 2 0 0 0-1.44 1.44l-1.58 6.14a.5.5 0 0 1-.96 0z"),
        LinePath("M20 3v4"), LinePath("M22 5h-4"),
    )
    val Document = lineIcon(
        "Document", 1.75f,
        LinePath("M15 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7Z"),
        LinePath("M14 2v4a2 2 0 0 0 2 2h4"), LinePath("M10 13h6"), LinePath("M10 17h6"),
    )
    val GraduationCap = lineIcon(
        "GraduationCap", 1.75f,
        LinePath("M21.42 10.92a1 1 0 0 0-.02-1.84L12.83 5.18a2 2 0 0 0-1.66 0L2.6 9.08a1 1 0 0 0 0 1.83l8.57 3.91a2 2 0 0 0 1.66 0z"),
        LinePath("M22 10v6"), LinePath("M6 12.5V16a6 3 0 0 0 12 0v-3.5"),
    )
    val Link = lineIcon(
        "Link", 1.75f,
        LinePath("M10 13a5 5 0 0 0 7.54.54l3-3a5 5 0 0 0-7.07-7.07l-1.72 1.71"),
        LinePath("M14 11a5 5 0 0 0-7.54-.54l-3 3a5 5 0 0 0 7.07 7.07l1.71-1.71"),
    )
    val ArrowUpRight = lineIcon("ArrowUpRight", 2.5f, LinePath("M7 17 17 7"), LinePath("M7 7h10v10"))
    val MenuCheck = lineIcon("MenuCheck", 2.25f, LinePath(CHECK))
    val SwitchCheck = lineIcon("SwitchCheck", 2.5f, LinePath(CHECK))
    val Search = lineIcon("Search", 2f, LinePath(MAGNIFIER_LENS), LinePath("m20 20-3.5-3.5"))
    val SearchLarge = lineIcon("SearchLarge", 1.5f, LinePath(MAGNIFIER_LENS), LinePath("m20 20-3.5-3.5"))
    val Cake = lineIcon(
        "Cake", 1.75f,
        LinePath("M20 21v-8a2 2 0 0 0-2-2H6a2 2 0 0 0-2 2v8"),
        LinePath("M4 16s.5-1 2-1 2.5 2 4 2 2.5-2 4-2 2.5 2 4 2 2-1 2-1"),
        LinePath("M2 21h20"), LinePath("M7 8v3"), LinePath("M12 8v3"), LinePath("M17 8v3"),
    )
    val ArrowDropDown: ImageVector = ImageVector.Builder("ArrowDropDown", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(pathData = addPathNodes("M7 10l5 5 5-5z"), fill = SolidColor(Color.Black))
    }.build()
}
