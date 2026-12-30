package io.github.adistianto.hoyostamp

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.os.Message
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import androidx.core.view.children

const val HOYOLAB = "https://www.hoyolab.com/"

// Enough to check in. The tokens that can redeem codes or change the account are never stored.
private val SESSION_COOKIES = setOf("ltoken_v2", "ltuid_v2", "ltmid_v2", "ltoken", "ltuid")

/** Keeps only the session cookies, or returns null when the user is not logged in. */
fun sessionCookie(all: String?): String? {
    val kept = all.orEmpty().split(";").map { it.trim() }.filter { it.substringBefore("=") in SESSION_COOKIES }
    return kept.joinToString("; ").takeIf { c -> kept.any { it.startsWith("ltoken") } && kept.any { it.startsWith("ltuid") || it.startsWith("ltmid") } }
}

fun clearBrowser() {
    CookieManager.getInstance().removeAllCookies(null)
    WebStorage.getInstance().deleteAllData()
}

/**
 * HoYoLAB's own website, for logging in and for CAPTCHAs.
 * With a [session] the user closes it when finished. Without one it closes itself after login.
 */
@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HoyolabPage(session: Session?, onClose: (Session?) -> Unit) {
    var host by remember { mutableStateOf("") }
    var progress by remember { mutableIntStateOf(0) }
    var frame by remember { mutableStateOf<FrameLayout?>(null) }
    fun top() = frame?.children?.lastOrNull() as WebView?
    var closed by remember { mutableStateOf(false) } // the page still loads things while it fades out
    fun close() {
        if (closed) return
        closed = true
        val userAgent = (frame?.getChildAt(0) as WebView?)?.settings?.userAgentString.orEmpty()
        val cookie = sessionCookie(CookieManager.getInstance().getCookie(Game.GENSHIN.api))
        clearBrowser()
        onClose(cookie?.let { Session(it, userAgent) })
    }
    fun closePopup() = frame?.run {
        val popup = top()
        if (childCount > 1 && popup != null) {
            removeView(popup)
            popup.destroy()
        }
    }

    BackHandler {
        val web = top()
        when {
            web?.canGoBack() == true -> web.goBack()
            (frame?.childCount ?: 0) > 1 -> closePopup()
            else -> close()
        }
    }
    Column(Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
        TopAppBar(
            title = { Text(host, maxLines = 1) }, // the real host, so users can see whose page asks for a password
            navigationIcon = { IconButton(::close) { Icon(painterResource(R.drawable.ic_close), stringResource(R.string.close)) } },
            actions = { if (session != null) TextButton(::close) { Text(stringResource(R.string.done)) } },
        )
        if (progress < 100) LinearProgressIndicator({ progress / 100f }, Modifier.fillMaxWidth())
        AndroidView(
            modifier = Modifier.weight(1f),
            factory = { context ->
                fun FrameLayout.addWeb(): WebView = WebView(context).also { web ->
                    addView(web, FrameLayout.LayoutParams(-1, -1))
                    web.settings.javaScriptEnabled = true
                    web.settings.domStorageEnabled = true
                    web.settings.setSupportMultipleWindows(true) // Apple and X sign-in open a popup
                    web.settings.javaScriptCanOpenWindowsAutomatically = true
                    web.settings.allowFileAccess = false
                    web.settings.allowContentAccess = false
                    CookieManager.getInstance().setAcceptThirdPartyCookies(web, true)
                    web.webViewClient = object : WebViewClient() {
                        override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                            host = url.toUri().host.orEmpty()
                        }

                        // Phones low on memory kill the browser. Without this, Android would close the whole app too.
                        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                            view.post {
                                if (frame != null && !closed) {
                                    closed = true
                                    onClose(null)
                                }
                            }
                            return true
                        }

                        // Login finishes without a page load, so look for the cookie on every request the page makes.
                        override fun onLoadResource(view: WebView, url: String) {
                            if (session == null && sessionCookie(CookieManager.getInstance().getCookie(Game.GENSHIN.api)) != null) {
                                view.post { if (frame != null) close() }
                            }
                        }
                    }
                    web.webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView, percent: Int) {
                            progress = percent
                        }

                        override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, result: Message): Boolean {
                            (result.obj as WebView.WebViewTransport).webView = addWeb()
                            result.sendToTarget()
                            return true
                        }

                        override fun onCloseWindow(window: WebView) {
                            closePopup()
                        }
                    }
                }
                FrameLayout(context).apply {
                    frame = this
                    val web = addWeb()
                    session?.cookie?.split("; ")?.forEach {
                        CookieManager.getInstance().setCookie(HOYOLAB, "$it; Domain=.hoyolab.com; Path=/; Secure")
                    }
                    web.loadUrl(HOYOLAB)
                }
            },
            onRelease = { released ->
                frame = null
                released.children.toList().forEach { (it as WebView).destroy() }
                clearBrowser() // again, because the page may have saved its login once more while it faded out
            },
        )
    }
}
