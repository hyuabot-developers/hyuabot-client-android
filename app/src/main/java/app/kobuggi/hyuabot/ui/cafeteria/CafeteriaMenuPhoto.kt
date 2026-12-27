package app.kobuggi.hyuabot.ui.cafeteria

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.ui.common.compose.HyuabotIcons
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.request.ImageRequest
import coil3.size.Precision
import kotlinx.coroutines.launch

/** 사진 주소와 메뉴 이름(보이는 그대로)을 받아 크게 보기를 연다. */
internal typealias CafeteriaPhotoOpen = (url: String, title: String) -> Unit

internal const val MENU_PHOTO_TAG = "cafeteria.row.photo"
internal const val PHOTO_VIEWER_TAG = "cafeteria.photo"

/** 크게 볼 때 읽는 긴 변(px). 확대해도 흐리지 않으면서 원본 전체를 메모리에 올리지 않는 크기. */
private const val VIEWER_PIXELS = 2048
private const val MAX_ZOOM = 4f
private const val DOUBLE_TAP_ZOOM = 2.5f

private fun thumbnailKey(url: String) = "thumbnail:$url"

/**
 * 메뉴 행의 사진. 학교 사진이 대부분 4:3이라 같은 비율로 그려 식판이 잘리지 않게 한다.
 * 받는 중이거나 받지 못하면 수저 아이콘이 보인다. TalkBack은 행 하나로 읽으므로 여는 동작은 행이 맡는다.
 */
@Composable
internal fun CafeteriaMenuPhoto(url: String, dimmed: Boolean, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val request = remember(context, url) { ImageRequest.Builder(context).data(url).memoryCacheKey(thumbnailKey(url)).build() }
    Box(
        modifier = modifier
            .clearAndSetSemantics { testTag = MENU_PHOTO_TAG }
            .size(width = 96.dp, height = 72.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(scheme.surfaceContainerHighest)
            .clickable(onClick = onOpen),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(R.drawable.ic_tab_cafeteria), contentDescription = null, tint = scheme.outline, modifier = Modifier.size(24.dp))
        AsyncImage(
            model = request,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().alpha(if (dimmed) 0.5f else 1f),
        )
    }
}

/** 메뉴 사진 크게 보기: 검은 바탕 전체 화면. 두 손가락이나 두 번 탭으로 확대하고, 뒤로 가기나 닫기로 나간다. */
@Composable
internal fun CafeteriaPhotoViewer(url: String, title: String, onDismiss: () -> Unit) {
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val context = LocalContext.current
        val request = remember(context, url) {
            ImageRequest.Builder(context).data(url).size(VIEWER_PIXELS).precision(Precision.INEXACT)
                // 큰 사진이 준비될 때까지 행의 작은 사진을 보여 준다.
                .placeholderMemoryCacheKey(thumbnailKey(url)).build()
        }
        var load by remember(url) { mutableStateOf<AsyncImagePainter.State>(AsyncImagePainter.State.Empty) }
        Box(Modifier.fillMaxSize().background(Color.Black).testTag(PHOTO_VIEWER_TAG)) {
            AsyncImage(
                model = request,
                contentDescription = title,
                contentScale = ContentScale.Fit,
                onState = { load = it },
                modifier = Modifier.fillMaxSize().zoomable(),
            )
            Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                when (load) {
                    is AsyncImagePainter.State.Error ->
                        Text(
                            stringResource(R.string.cafeteria_photo_failed),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White,
                            modifier = Modifier.align(Alignment.Center),
                        )
                    is AsyncImagePainter.State.Success -> Unit
                    else -> if (load.painter == null) CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)
                }
                Text(
                    title,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    // 사진이 같은 이름으로 읽힌다.
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(24.dp).clearAndSetSemantics {},
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).size(CafeteriaTouch).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f)),
                ) {
                    Icon(HyuabotIcons.Close, contentDescription = stringResource(R.string.cafeteria_sheet_close), tint = Color.White)
                }
            }
        }
    }
}

/** 두 손가락 확대 · 끌기와 두 번 탭 확대. 확대한 만큼만 끌 수 있어 사진이 화면 밖으로 사라지지 않는다. */
@Composable
private fun Modifier.zoomable(): Modifier {
    val scope = rememberCoroutineScope()
    val scale = remember { Animatable(1f) }
    val offset = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    return this
        .pointerInput(Unit) {
            detectTransformGestures { centroid, pan, zoom, _ ->
                val next = (scale.value * zoom).coerceIn(1f, MAX_ZOOM)
                val target = zoomOffset(offset.value, centroid, size.toSize(), scale.value, next) + pan
                scope.launch {
                    scale.snapTo(next)
                    offset.snapTo(limitOffset(target, size.toSize(), next))
                }
            }
        }
        .pointerInput(Unit) {
            detectTapGestures(
                onDoubleTap = { point ->
                    val next = if (scale.value > 1f) 1f else DOUBLE_TAP_ZOOM
                    val target = limitOffset(zoomOffset(offset.value, point, size.toSize(), scale.value, next), size.toSize(), next)
                    scope.launch { scale.animateTo(next) }
                    scope.launch { offset.animateTo(target) }
                },
            )
        }
        .graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
            translationX = offset.value.x
            translationY = offset.value.y
        }
}

/** 화면 가운데를 기준으로 [from]배에서 [to]배로 바꿀 때 [point] 아래의 사진이 그 자리에 머무는 이동량. */
internal fun zoomOffset(offset: Offset, point: Offset, size: Size, from: Float, to: Float): Offset {
    val fromCenter = point - Offset(size.width / 2, size.height / 2)
    return fromCenter - (fromCenter - offset) * (to / from)
}

internal fun limitOffset(offset: Offset, size: Size, scale: Float): Offset {
    val x = size.width * (scale - 1) / 2
    val y = size.height * (scale - 1) / 2
    return Offset(offset.x.coerceIn(-x, x), offset.y.coerceIn(-y, y))
}
