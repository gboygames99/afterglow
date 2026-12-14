package com.afterglow.app.web

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.afterglow.core.Links
import com.afterglow.core.PostRef

/**
 * Instagram content is shown only through Instagram's own public embed page, loaded live and never saved.
 * Pages run with JavaScript (the embed needs it) but no file/content access and no JavaScript bridge.
 */
object Web {
    private val instagramHosts = listOf("instagram.com", "cdninstagram.com", "fbcdn.net", "facebook.com", "fbsbx.com")

    fun isInstagram(url: String?): Boolean {
        val host = runCatching { Uri.parse(url).host?.lowercase() }.getOrNull() ?: return false
        return instagramHosts.any { host == it || host.endsWith(".$it") }
    }

    fun embedUrl(p: PostRef, captioned: Boolean = false): String? {
        val code = p.shortcode ?: return null
        val base = Links.embedUrl(code, p.kind).removeSuffix("captioned/")
        return if (captioned) base + "captioned/" else base
    }

    fun signedIn(): Boolean = runCatching {
        CookieManager.getInstance().getCookie("https://www.instagram.com")?.contains("sessionid=") == true
    }.getOrDefault(false)

    fun signOut(done: () -> Unit) {
        val cm = CookieManager.getInstance()
        cm.removeAllCookies { cm.flush(); WebStorage.getInstance().deleteAllData(); done() }
    }

    fun openExternal(context: Context, url: String) {
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return
        if (uri.scheme != "https" && uri.scheme != "http") return
        try {
            CustomTabsIntent.Builder()
                .setDefaultColorSchemeParams(CustomTabColorSchemeParams.Builder().setToolbarColor(0xFF000000.toInt()).build())
                .build().launchUrl(context, uri)
        } catch (e: Exception) {
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun configure(w: WebView) {
        w.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            mediaPlaybackRequiresUserGesture = true
            setSupportMultipleWindows(false)
            javaScriptCanOpenWindowsAutomatically = false
            safeBrowsingEnabled = true
            setGeolocationEnabled(false)
        }
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(w, true)
        w.setBackgroundColor(android.graphics.Color.BLACK)
        w.webChromeClient = WebChromeClient()
    }
}

/**
 * One post via Instagram's embed. With [fitContent] the view grows to the page's height (for feeds);
 * otherwise it fills [modifier] and scrolls. Taps that leave the embed open [onNavigate].
 */
@Composable
fun EmbedView(
    post: PostRef,
    modifier: Modifier = Modifier,
    fitContent: Boolean = false,
    captioned: Boolean = false,
    onRatio: ((Float) -> Unit)? = null,
    onNavigate: (String) -> Unit,
) {
    val url = Web.embedUrl(post, captioned) ?: return
    val density = LocalDensity.current
    var loading by remember(url) { mutableStateOf(true) }
    var contentHeightPx by remember(url) { mutableStateOf(0) }
    val sizeMod = if (fitContent) {
        val h = if (contentHeightPx > 0) with(density) { contentHeightPx.toDp() } else 560.dp
        modifier.fillMaxWidth().height(h)
    } else modifier
    Box(sizeMod, contentAlignment = Alignment.Center) {
        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    Web.configure(this)
                    isVerticalScrollBarEnabled = !fitContent
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                            if (!request.isForMainFrame) return false
                            val target = request.url.toString()
                            if (target.contains("/embed")) return false
                            onNavigate(target)
                            return true
                        }
                        override fun onPageStarted(view: WebView, u: String?, favicon: Bitmap?) { loading = true }
                        override fun onPageFinished(view: WebView, u: String?) {
                            loading = false
                            if (fitContent || onRatio != null) measure(view) { r ->
                                if (fitContent) contentHeightPx = (r * view.width).toInt() + 2
                                onRatio?.invoke(r)
                            }
                        }
                    }
                    addOnLayoutChangeListener { v, l, _, r, _, oldL, _, oldR, _ ->
                        if (r - l != oldR - oldL && !loading && onRatio != null) measure(v as WebView) { onRatio(it) }
                    }
                }
            },
            update = { w -> if (w.tag != url) { w.tag = url; w.loadUrl(url) } },
            onReset = { w -> w.stopLoading(); w.tag = null },
            onRelease = { w -> w.stopLoading(); w.destroy() },
        )
        if (loading) CircularProgressIndicator(color = Color.White.copy(alpha = 0.6f))
    }
}

/** Reads the page's height/width ratio a few times (images load late). */
private fun measure(w: WebView, report: (Float) -> Unit) {
    val js = "(function(){var d=document.documentElement,b=document.body;" +
        "var h=Math.max(d?d.scrollHeight:0,b?b.scrollHeight:0);return h/Math.max(1,window.innerWidth);})()"
    listOf(0L, 700L, 1800L, 4000L).forEach { delay ->
        w.postDelayed({
            if (w.width == 0) return@postDelayed
            runCatching {
                w.evaluateJavascript(js) { r ->
                    val ratio = r?.toFloatOrNull() ?: return@evaluateJavascript
                    if (ratio in 0.3f..6f) report(ratio)
                }
            }
        }, delay)
    }
}

/** A full Instagram page (post, profile, or the sign-in page). Links to other sites open in the browser. */
@Composable
fun InstagramPage(url: String, modifier: Modifier = Modifier, onLoaded: (String?) -> Unit = {}) {
    var loading by remember { mutableStateOf(true) }
    Box(modifier, contentAlignment = Alignment.Center) {
        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    Web.configure(this)
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                            val target = request.url.toString()
                            if (request.url.scheme != "https") return true
                            if (Web.isInstagram(target)) return false
                            if (request.isForMainFrame) Web.openExternal(ctx, target)
                            return true
                        }
                        override fun onPageStarted(view: WebView, u: String?, favicon: Bitmap?) { loading = true }
                        override fun onPageFinished(view: WebView, u: String?) {
                            loading = false; CookieManager.getInstance().flush(); onLoaded(u)
                        }
                    }
                    loadUrl(url)
                }
            },
            onRelease = { it.stopLoading(); it.destroy() },
        )
        if (loading) CircularProgressIndicator(color = Color.White.copy(alpha = 0.6f))
    }
}

/** The embed scaled to fit inside the available box (used where the page itself must not scroll: Reels). */
@Composable
fun FitEmbed(post: PostRef, modifier: Modifier = Modifier, onNavigate: (String) -> Unit) {
    androidx.compose.foundation.layout.BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        var ratio by remember(post.url) { mutableStateOf(if (post.kind == com.afterglow.core.PostKind.REEL) 1.95f else 1.55f) }
        val w = minOf(maxWidth, maxHeight / ratio)
        EmbedView(
            post, Modifier.width(w).height(w * ratio), onRatio = { r -> if (kotlin.math.abs(r - ratio) > 0.01f) ratio = r },
            onNavigate = onNavigate,
        )
    }
}
