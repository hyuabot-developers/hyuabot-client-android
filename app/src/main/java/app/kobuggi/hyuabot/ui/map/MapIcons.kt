package app.kobuggi.hyuabot.ui.map

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * 지도 화면 아이콘: 시안(Map.dc.html)의 24 격자 선(stroke) 아이콘 경로. 선 굵기는 시안 값 그대로(1.75 · 2).
 * 지도 핀 안의 글리프만 시안의 채운 모양([PIN_GLYPH_PATH])이고 마커 비트맵이 같은 경로를 그린다.
 */
object MapIcons {
    /** 핀 풍선(30×38 격자). 시안 `M15 37C15 37 2 24.5 2 15a13 13 0 0 1 26 0c0 9.5-13 22-13 22Z`. */
    const val PIN_BALLOON_PATH = "M15 37C15 37 2 24.5 2 15a13 13 0 0 1 26 0c0 9.5-13 22-13 22Z"

    /** 핀 안의 채운 건물 글리프(24 격자). */
    const val PIN_GLYPH_PATH =
        "M4 21V5.5A1.5 1.5 0 0 1 5.5 4h7A1.5 1.5 0 0 1 14 5.5V9h4.5A1.5 1.5 0 0 1 20 10.5V21h1v1.5H3V21Zm3-13v2h2V8Zm4 0v2h2V8ZM7 12v2h2v-2Zm4 0v2h2v-2Zm5 0v2h2v-2ZM7 16v2h2v-2Zm4 0v2h2v-2Zm5 0v2h2v-2Z"

    private fun circle(cx: Float, cy: Float, r: Float) = "M${cx - r} ${cy}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0"

    private fun line(name: String, strokeWidth: Float, vararg paths: String): ImageVector {
        val builder = ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        paths.forEach { d ->
            builder.addPath(
                pathData = addPathNodes(d),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = strokeWidth,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
        return builder.build()
    }

    /** 뒤로 화살표 (선 2). */
    val Back = line("MapBack", 2f, "M19 12H5", "m12 19-7-7 7-7")

    /** 닫기 x (선 2). */
    val Close = line("MapClose", 2f, "M18 6 6 18M6 6l12 12")

    /** 검색 돋보기 (선 2). 결과 없음 안내의 큰 돋보기는 같은 경로를 선 1.75로 그린다. */
    val Search = line("MapSearch", 2f, circle(11f, 11f, 7f), "m20 20-3.5-3.5")
    val SearchLarge = line("MapSearchLarge", 1.75f, circle(11f, 11f, 7f), "m20 20-3.5-3.5")

    /** 내 위치 버튼: 원 + 십자 + 가운데 채운 점 (선 2.25). 앱 바에서 또렷하게 보이도록 다른 선 아이콘보다 굵다. */
    val MyLocation: ImageVector = run {
        val builder = ImageVector.Builder(name = "MapMyLocation", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        listOf(circle(12f, 12f, 7.5f), "M12 2v3", "M12 19v3", "M2 12h3", "M19 12h3").forEach { d ->
            builder.addPath(
                pathData = addPathNodes(d),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.25f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
        builder.addPath(pathData = addPathNodes(circle(12f, 12f, 3f)), fill = SolidColor(Color.Black))
        builder.build()
    }

    /** 건물 (선 1.75). */
    val Building = line(
        "MapBuilding", 1.75f,
        "M6 22V4a2 2 0 0 1 2-2h8a2 2 0 0 1 2 2v18Z",
        "M6 12H4a2 2 0 0 0-2 2v6a2 2 0 0 0 2 2h2",
        "M18 9h2a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2h-2",
        "M10 6h4", "M10 10h4", "M10 14h4", "M10 18h4",
    )

    /** 문 (강의실, 선 1.75). */
    val Door = line(
        "MapDoor", 1.75f,
        "M13 4h3a2 2 0 0 1 2 2v14", "M2 20h3", "M13 20h9", "M10 12v.01",
        "M13 4.562v16.157a1 1 0 0 1-1.242.97L5 20V5.562a2 2 0 0 1 1.515-1.94l4-1A2 2 0 0 1 13 4.561Z",
    )

    /** 문서 (건물 안내 보기, 선 1.75). */
    val Document = line(
        "MapDocument", 1.75f,
        "M15 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7Z",
        "M14 2v4a2 2 0 0 0 2 2h4", "M10 13H8", "M16 17H8", "M16 13h-2",
    )

    /** 연결 끊김 (wifi-off, 선 1.75): 검색·안내 실패. */
    val WifiOff = line(
        "MapWifiOff", 1.75f,
        "M12 20h.01", "M8.5 16.429a5 5 0 0 1 7 0", "M5 12.859a10 10 0 0 1 5.17-2.69", "M19 12.859a10 10 0 0 0-2.007-1.523",
        "M2 8.82a15 15 0 0 1 4.177-2.643", "M22 8.82a15 15 0 0 0-11.288-3.764", "m2 2 20 20",
    )
}
