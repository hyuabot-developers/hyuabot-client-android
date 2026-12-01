package app.kobuggi.hyuabot.ui.common.compose

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import app.kobuggi.hyuabot.ui.bus.BusSheet

/** 웹 페이지를 보여 주는 전체 높이 시트(공지 · 건물 안내 등). 앱 밖으로 나가는 링크는 외부 앱으로 넘긴다. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun NoticeSheet(title: String, url: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var progress by remember { mutableIntStateOf(0) }
    BusSheet(title, onDismiss, fullHeight = true, scrollable = false, bodyPadding = false) {
        if (progress in 1..99) {
            LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
        }
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = {
                WebView(context).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                            val uri = request?.url ?: return false
                            if (uri.scheme == "http" || uri.scheme == "https") return false
                            return openExternalUrl(context, uri.toString(), view)
                        }
                    }
                    webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                            progress = newProgress
                        }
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
}

/** http(s)가 아닌 주소(intent://, 앱 스킴 등)는 외부 앱으로 연다. 열 앱이 없으면 `browser_fallback_url`로 이어 간다. */
internal fun openExternalUrl(context: Context, url: String, view: WebView?): Boolean {
    val intent = runCatching {
        if (url.startsWith("intent://")) Intent.parseUri(url, Intent.URI_INTENT_SCHEME) else Intent(Intent.ACTION_VIEW, url.toUri())
    }.getOrNull() ?: return true
    // 웹 페이지가 앱 내부 화면을 열지 못하도록 명시적 대상과 selector를 지우고 BROWSABLE만 허용한다.
    intent.addCategory(Intent.CATEGORY_BROWSABLE)
    intent.component = null
    intent.selector = null
    runCatching { context.startActivity(intent) }.onFailure { error ->
        if (error is ActivityNotFoundException) {
            intent.getStringExtra("browser_fallback_url")?.let { fallbackUrl -> view?.loadUrl(fallbackUrl) }
        }
    }
    return true
}
