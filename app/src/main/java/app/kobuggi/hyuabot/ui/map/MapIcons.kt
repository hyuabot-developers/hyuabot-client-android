package app.kobuggi.hyuabot.ui.map

/**
 * 지도 마커 모양 경로. 마커 비트맵([MapMarkerBitmaps])이 이 경로로 핀 풍선과 안의 건물 글리프를 그린다.
 * 화면 아이콘은 [app.kobuggi.hyuabot.ui.common.compose.HyuabotIcons]를 쓴다.
 */
object MapIcons {
    /** 핀 풍선(30×38 격자). 시안 `M15 37C15 37 2 24.5 2 15a13 13 0 0 1 26 0c0 9.5-13 22-13 22Z`. */
    const val PIN_BALLOON_PATH = "M15 37C15 37 2 24.5 2 15a13 13 0 0 1 26 0c0 9.5-13 22-13 22Z"

    /** 핀 안의 채운 건물 글리프(24 격자). */
    const val PIN_GLYPH_PATH =
        "M4 21V5.5A1.5 1.5 0 0 1 5.5 4h7A1.5 1.5 0 0 1 14 5.5V9h4.5A1.5 1.5 0 0 1 20 10.5V21h1v1.5H3V21Zm3-13v2h2V8Zm4 0v2h2V8ZM7 12v2h2v-2Zm4 0v2h2v-2Zm5 0v2h2v-2ZM7 16v2h2v-2Zm4 0v2h2v-2Zm5 0v2h2v-2Z"
}
