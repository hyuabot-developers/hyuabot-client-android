package app.kobuggi.hyuabot.ui.map

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.ui.common.compose.openExternalUrl
import app.kobuggi.hyuabot.ui.common.compose.sheetTitle

/**
 * 건물 안내 시트: 위 64부터 펼쳐지는 모달 시트 안에 건물 안내 페이지(WebView)를 보여 준다.
 * 위 모서리 28 · 핸들 32×4 · 머리(이름 20/26 B + '닫기') · 로딩 바 2dp · 본문. 아래 지도는 검정 32% 스크림으로 덮는다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BuildingGuideSheet(title: String, url: String, onClose: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    var reloadKey by remember { mutableIntStateOf(0) }
    var failed by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    // 위 64부터: 상태 표시줄과 상관없이 화면 높이에서 64를 뺀 높이로 고정한다.
    val screenHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        // 안의 웹 페이지가 세로로 스크롤되어야 하므로 시트를 끌어 내리는 제스처는 끈다. 닫기는 '닫기' · 바깥 · 뒤로.
        sheetGesturesEnabled = false,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = scheme.surfaceContainer,
        scrimColor = Color.Black.copy(alpha = 0.32f),
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        dragHandle = null,
    ) {
        Box(modifier = Modifier.fillMaxWidth().navigationBarsPadding().height((screenHeight - 64.dp).coerceAtLeast(0.dp))) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 16.dp)
                    .size(width = 32.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(scheme.outline),
            )
            Column(modifier = Modifier.fillMaxSize()) {
                // 머리 64: 위 20 · 왼쪽 20 · 오른쪽 88, 이름 20/26 B 왼쪽 1줄, '닫기'는 오른쪽 8 · 위 22(40 높이).
                Box(modifier = Modifier.fillMaxWidth().height(64.dp)) {
                    Text(
                        title,
                        style = MaterialTheme.typography.sheetTitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = 20.dp, end = 88.dp, top = 20.dp)
                            .semantics { heading() },
                    )
                    TextButton(
                        onClick = onClose,
                        modifier = Modifier.align(Alignment.TopEnd).padding(top = 18.dp, end = 8.dp),
                        shape = RoundedCornerShape(20.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                    ) {
                        Text(stringResource(R.string.close), style = MaterialTheme.typography.labelLarge, color = scheme.primary)
                    }
                }
                val loadingLabel = stringResource(R.string.map_guide_loading_a11y)
                // 로딩 바 2dp: 트랙 separator + brand 40% 폭이 오가는 무한 바.
                Box(modifier = Modifier.fillMaxWidth().height(2.dp)) {
                    if (!failed && progress < 1f) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().height(2.dp).semantics { contentDescription = loadingLabel },
                            color = scheme.primary,
                            trackColor = scheme.outlineVariant,
                        )
                    }
                }
                if (failed) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        MapMessageBlock(
                            illustration = R.drawable.mascot_error,
                            title = stringResource(R.string.map_guide_failed_title),
                            body = stringResource(R.string.map_guide_failed_body),
                            actionLabel = stringResource(R.string.map_guide_failed_action),
                            onAction = {
                                failed = false
                                progress = 0f
                                reloadKey += 1
                            },
                            topPadding = 0.dp,
                            bottomPadding = 80.dp,
                        )
                    }
                } else {
                    key(reloadKey) {
                        GuideWebView(
                            url = url,
                            onProgress = { progress = it },
                            onError = { failed = true },
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun GuideWebView(url: String, onProgress: (Float) -> Unit, onError: () -> Unit, modifier: Modifier = Modifier) {
    // 페이지가 그려지기 전 WebView 기본 배경(검정)이 비치지 않게 시트 색을 깐다.
    val background = MaterialTheme.colorScheme.surfaceContainer.toArgb()
    AndroidView(
        modifier = modifier,
        factory = { context ->
            WebView(context).apply {
                setBackgroundColor(background)
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                        val uri = request?.url ?: return false
                        if (uri.scheme == "http" || uri.scheme == "https") return false
                        return openExternalUrl(context, uri.toString(), view)
                    }

                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) = onProgress(0f)

                    override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                        if (request?.isForMainFrame == true) onError()
                    }
                }
                webChromeClient = object : WebChromeClient() {
                    override fun onProgressChanged(view: WebView?, newProgress: Int) = onProgress(newProgress / 100f)
                }
                loadUrl(url)
            }
        },
        onRelease = { webView ->
            webView.stopLoading()
            webView.webChromeClient = null
            webView.destroy()
        },
    )
}
