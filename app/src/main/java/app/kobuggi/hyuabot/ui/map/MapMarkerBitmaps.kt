package app.kobuggi.hyuabot.ui.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.util.TypedValue
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.PathParser
import androidx.core.graphics.createBitmap
import androidx.core.graphics.toColorInt
import app.kobuggi.hyuabot.R
import com.naver.maps.map.overlay.OverlayImage
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/** 핀 그림과 풍선 꼭짓점 위치(그림 높이에 대한 비율). 마커의 anchor y로 쓴다. */
class MarkerIcon(val image: OverlayImage, val anchorY: Float)

/**
 * 지도 핀 비트맵 (DevCampus3 마커). 풍선 30×38(선택 44×56) · 테두리 1.5 · 건물 글리프 15(22) ·
 * 이름 12/14 B(선택 13) 최대 폭 120 · 풍선과 이름 사이 2. 같은 그림은 캐시에서 다시 쓴다.
 * 색: 풍선 brand · 글리프 on-brand · 테두리 흰 / #1E2023 · 이름 label(라이트 #0B0F14 / 다크 흰) + halo(흰 / 검정).
 */
class MapMarkerBitmaps(context: Context, private val dark: Boolean) {
    private val metrics = context.resources.displayMetrics
    private val bold = ResourcesCompat.getFont(context, R.font.godo_bold)
    private val glyphPath: Path = PathParser.createPathFromPathData(MapIcons.PIN_GLYPH_PATH)
    private val balloonPath: Path = PathParser.createPathFromPathData(MapIcons.PIN_BALLOON_PATH)
    private val busPath: Path = PathParser.createPathFromPathData(BUS_GLYPH_PATH)
    private val restaurantPath: Path = PathParser.createPathFromPathData(RESTAURANT_GLYPH_PATH)
    private val cache = mutableMapOf<String, MarkerIcon>()

    // 풍선·글리프는 DevTokens(brand / on-brand) 리소스, 테두리·이름·halo는 시안의 지도 팔레트.
    private val fillColor = ContextCompat.getColor(context, R.color.md_primary)
    private val glyphColor = ContextCompat.getColor(context, R.color.md_on_primary)
    private val edgeColor = if (dark) "#1E2023".toColorInt() else Color.WHITE
    private val labelColor = if (dark) Color.WHITE else ContextCompat.getColor(context, R.color.md_on_surface)
    private val haloColor = if (dark) Color.BLACK else Color.WHITE

    fun clear() = cache.clear()

    fun building(label: String, selected: Boolean, maxLabelDp: Float = 120f): MarkerIcon =
        cache.getOrPut("b:$selected:$maxLabelDp:$label") { draw(selected, label, count = null, maxLabelDp = maxLabelDp) }

    /** 정류장 핀: 동그란 풍선에 버스 그림. 중심이 위치이고, 이름은 아래에 붙는다. */
    fun busStop(label: String, maxLabelDp: Float = 120f): MarkerIcon =
        cache.getOrPut("s:$maxLabelDp:$label") { drawBusStop(label, maxLabelDp) }

    /** 식당 핀: 정류장 핀과 같은 동그란 풍선에 수저 그림. */
    fun restaurant(label: String, maxLabelDp: Float = 120f): MarkerIcon =
        cache.getOrPut("r:$maxLabelDp:$label") { drawBusStop(label, maxLabelDp, restaurantPath) }

    fun cluster(size: Int): MarkerIcon {
        val text = MapLogic.clusterLabel(size)
        return cache.getOrPut("c:$text") { draw(selected = false, label = null, count = text) }
    }

    private fun dp(value: Float) = value * metrics.density
    private fun sp(value: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, metrics)

    private fun draw(selected: Boolean, label: String?, count: String?, maxLabelDp: Float = 120f): MarkerIcon {
        val balloonW = dp(if (selected) 44f else 30f)
        val balloonH = dp(if (selected) 56f else 38f)
        // 시안 svg는 30×38 격자를 풍선 상자에 맞춰(meet) 그린다: 선택 핀은 44×56 → 배율 1.4667.
        val scale = min(balloonW / 30f, balloonH / 38f)
        val glyph = dp(if (selected) 22f else 15f)
        val halo = dp(3f)
        val pad = dp(3f)
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = bold
            textSize = sp(if (selected) 13f else 12f)
            color = labelColor
        }
        val text = label?.let { ellipsize(it, labelPaint, dp(maxLabelDp)) }
        val textWidth = text?.let { labelPaint.measureText(it) } ?: 0f
        val labelBand = if (text != null) dp(2f) + dp(14f) + halo else 0f
        val width = ceil(max(balloonW, textWidth + halo * 2) + pad * 2).toInt()
        val height = ceil(pad + balloonH + labelBand + pad).toInt()
        val bitmap = createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val cx = width / 2f
        val top = pad
        val matrix = Matrix().apply {
            setScale(scale, scale)
            postTranslate(cx - 30f * scale / 2f, top + (balloonH - 38f * scale) / 2f)
        }
        val balloon = Path(balloonPath).apply { transform(matrix) }
        // 그림자 y1 blur2 28%
        canvas.drawPath(
            balloon,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = fillColor
                setShadowLayer(dp(2f), 0f, dp(1f), Color.argb(71, 0, 0, 0))
            },
        )
        canvas.drawPath(
            balloon,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = edgeColor
                style = Paint.Style.STROKE
                strokeWidth = 1.5f * scale
                strokeJoin = Paint.Join.ROUND
            },
        )
        val glyphCenterY = top + balloonH * 15f / 38f
        if (count != null) {
            val numberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = bold
                textSize = sp(13f)
                color = glyphColor
                textAlign = Paint.Align.CENTER
                fontFeatureSettings = "tnum"
            }
            canvas.drawText(count, cx, glyphCenterY - (numberPaint.descent() + numberPaint.ascent()) / 2f, numberPaint)
        } else {
            val glyphScale = glyph / 24f
            val glyphMatrix = Matrix().apply {
                setScale(glyphScale, glyphScale)
                postTranslate(cx - glyph / 2f, glyphCenterY - glyph / 2f)
            }
            val placed = Path(glyphPath).apply { transform(glyphMatrix) }
            canvas.drawPath(placed, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = glyphColor })
        }
        if (text != null) {
            val baseline = top + balloonH + dp(2f) + dp(14f) - labelPaint.descent() / 2f
            labelPaint.textAlign = Paint.Align.CENTER
            val haloPaint = Paint(labelPaint).apply {
                style = Paint.Style.STROKE
                strokeWidth = halo
                strokeJoin = Paint.Join.ROUND
                color = haloColor
            }
            canvas.drawText(text, cx, baseline, haloPaint)
            canvas.drawText(text, cx, baseline, labelPaint)
        }
        // 꼭짓점은 격자 (15, 37) — 마커의 anchor y.
        val tipY = top + (balloonH - 38f * scale) / 2f + 37f * scale
        return MarkerIcon(OverlayImage.fromBitmap(bitmap), tipY / height)
    }

    private fun drawBusStop(label: String, maxLabelDp: Float, glyphShape: Path = busPath): MarkerIcon {
        val diameter = dp(28f)
        val glyph = dp(17f)
        val halo = dp(3f)
        val pad = dp(3f)
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = bold
            textSize = sp(13f)
            color = labelColor
            textAlign = Paint.Align.CENTER
        }
        val text = ellipsize(label, labelPaint, dp(maxLabelDp))
        val textWidth = labelPaint.measureText(text)
        val labelBand = dp(2f) + dp(14f) + halo
        val width = ceil(max(diameter, textWidth + halo * 2) + pad * 2).toInt()
        val height = ceil(pad + diameter + labelBand + pad).toInt()
        val bitmap = createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val cx = width / 2f
        val cy = pad + diameter / 2f
        val radius = diameter / 2f - dp(1.5f)
        canvas.drawCircle(
            cx,
            cy,
            radius,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = fillColor
                setShadowLayer(dp(2f), 0f, dp(1f), Color.argb(71, 0, 0, 0))
            },
        )
        canvas.drawCircle(
            cx,
            cy,
            radius,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = edgeColor
                style = Paint.Style.STROKE
                strokeWidth = dp(1.5f)
            },
        )
        val glyphScale = glyph / 24f
        val matrix = Matrix().apply {
            setScale(glyphScale, glyphScale)
            postTranslate(cx - glyph / 2f, cy - glyph / 2f)
        }
        val bus = Path(glyphShape).apply { transform(matrix) }
        canvas.drawPath(bus, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = glyphColor })
        val baseline = pad + diameter + dp(2f) + dp(14f) - labelPaint.descent() / 2f
        val haloPaint = Paint(labelPaint).apply {
            style = Paint.Style.STROKE
            strokeWidth = halo
            strokeJoin = Paint.Join.ROUND
            color = haloColor
        }
        canvas.drawText(text, cx, baseline, haloPaint)
        canvas.drawText(text, cx, baseline, labelPaint)
        return MarkerIcon(OverlayImage.fromBitmap(bitmap), cy / height)
    }

    private fun ellipsize(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 1 && paint.measureText(text.take(end) + "…") > maxWidth) end--
        return text.take(end) + "…"
    }
}

private const val RESTAURANT_GLYPH_PATH =
    "M11,9H9V2H7v7H5V2H3v7c0,2.12 1.66,3.84 3.75,3.97V22h2.5v-9.03C11.34,12.84 13,11.12 13,9V2h-2V9z" +
        "M16,6v8h2.5v8H21V2C18.24,2 16,4.24 16,6z"

private const val BUS_GLYPH_PATH =
    "M4,16c0,0.88 0.39,1.67 1,2.22V20c0,0.55 0.45,1 1,1h1c0.55,0 1,-0.45 1,-1v-1h8v1c0,0.55 0.45,1 1,1h1" +
        "c0.55,0 1,-0.45 1,-1v-1.78c0.61,-0.55 1,-1.34 1,-2.22V6c0,-3.5 -3.58,-4 -8,-4s-8,0.5 -8,4v10z" +
        "M7.5,17c-0.83,0 -1.5,-0.67 -1.5,-1.5S6.67,14 7.5,14s1.5,0.67 1.5,1.5S8.33,17 7.5,17z" +
        "M16.5,17c-0.83,0 -1.5,-0.67 -1.5,-1.5s0.67,-1.5 1.5,-1.5 1.5,0.67 1.5,1.5 -0.67,1.5 -1.5,1.5z" +
        "M18,11H6V6h12v5z"
