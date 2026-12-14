package com.afterglow.app.web

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.MutableContextWrapper
import android.graphics.Bitmap
import android.net.Uri
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.afterglow.core.Links
import com.afterglow.core.PostKind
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

    fun embedUrl(p: PostRef): String? {
        val code = p.shortcode ?: return null
        return Links.embedUrl(code, p.kind).removeSuffix("captioned/")
    }

    fun signedIn(): Boolean = runCatching {
        CookieManager.getInstance().getCookie("https://www.instagram.com")?.contains("sessionid=") == true
    }.getOrDefault(false)

    fun signOut(done: () -> Unit) {
        val cm = CookieManager.getInstance()
        cm.removeAllCookies { cm.flush(); WebStorage.getInstance().deleteAllData(); WebPool.clear(); done() }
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

/** One embed load: observed by Compose to fade the page in once it has laid out, with no size jump. */
class EmbedSession(val url: String, val kind: PostKind) {
    var ready by mutableStateOf(false)
    var failed by mutableStateOf(false)
    /** Page height / width once measured, else 0. */
    var ratio by mutableFloatStateOf(0f)
    var onNavigate: (String) -> Unit = {}
    internal var loadedAt = System.currentTimeMillis()
}

/**
 * A small pool of WebViews. Creating a WebView is the slowest part of showing an embed, so:
 * - one spare is created while the app is idle,
 * - pages you swipe away from stay loaded for a while (swiping back is instant),
 * - the viewer composes the next/previous page early, so they load before you get there.
 */
object WebPool {
    private const val MAX_IDLE = 4
    private const val SPARES = 2
    private val idle = LinkedHashMap<String, WebView>(8, 0.75f, true)
    private val spares = ArrayDeque<WebView>()
    private var appContext: Context? = null

    /** Instrumented tests replace the network page with a local one. */
    @Volatile var testHtml: ((String) -> String)? = null

    fun warmUp(context: Context) {
        appContext = context.applicationContext
        Looper.myQueue().addIdleHandler {
            // Creating a WebView and loading a blank page starts the web engine and its renderer process,
            // which is most of the delay before the first post appears.
            if (spares.size < SPARES) spares.addLast(create(context.applicationContext).apply { loadUrl("about:blank") })
            spares.size < SPARES // keep running on later idle moments until both spares exist
        }
    }

    fun obtain(context: Context, url: String, kind: PostKind): WebView {
        appContext = context.applicationContext
        idle.remove(url)?.let { w ->
            (w.context as? MutableContextWrapper)?.baseContext = context
            val s = w.tag as? EmbedSession
            if (s != null && !s.failed) return w
            load(w, url, kind); return w
        }
        val w = spares.removeFirstOrNull()
            ?: (if (idle.size >= MAX_IDLE) idle.entries.first().let { e -> idle.remove(e.key); e.value } else null)
            ?: create(context.applicationContext)
        (w.context as? MutableContextWrapper)?.baseContext = context
        load(w, url, kind)
        // Refill spares when the app is idle (never mid-swipe), so the next page doesn't pay for a new WebView.
        Looper.myQueue().addIdleHandler {
            if (spares.size < SPARES) appContext?.let { spares.addLast(create(it).apply { loadUrl("about:blank") }) }
            spares.size < SPARES
        }
        return w
    }

    fun release(w: WebView) {
        (w.parent as? ViewGroup)?.removeView(w)
        appContext?.let { (w.context as? MutableContextWrapper)?.baseContext = it }
        val s = w.tag as? EmbedSession
        if (s == null || s.failed) { w.destroy(); return }
        idle.remove(s.url)?.takeIf { it !== w }?.destroy()
        idle[s.url] = w
        while (idle.size > MAX_IDLE) idle.entries.first().let { e -> idle.remove(e.key); e.value.destroy() }
    }

    fun session(w: WebView): EmbedSession = w.tag as EmbedSession

    fun retry(w: WebView) { val s = session(w); load(w, s.url, s.kind) }

    fun clear() {
        idle.values.forEach { it.destroy() }; idle.clear()
        spares.forEach { it.destroy() }; spares.clear()
    }

    private fun load(w: WebView, url: String, kind: PostKind) {
        w.stopLoading()
        w.tag = EmbedSession(url, kind)
        val fake = testHtml
        if (fake != null) w.loadDataWithBaseURL(url, fake(url), "text/html", "utf-8", url) else w.loadUrl(url)
    }

    private fun create(appCtx: Context): WebView = WebView(MutableContextWrapper(appCtx)).apply {
        Web.configure(this)
        isVerticalScrollBarEnabled = false
        isHorizontalScrollBarEnabled = false
        overScrollMode = View.OVER_SCROLL_NEVER
        settings.offscreenPreRaster = true
        layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        webViewClient = object : WebViewClient() {
            private fun s(v: WebView) = v.tag as? EmbedSession

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                if (!request.isForMainFrame) return false
                val target = request.url.toString()
                val s = s(view) ?: return true
                if (target == s.url || target.contains("/embed")) return false
                s.onNavigate(target)
                return true
            }

            override fun onPageStarted(view: WebView, u: String?, favicon: Bitmap?) {}

            override fun onPageFinished(view: WebView, u: String?) {
                val s = s(view) ?: return
                if (u == null || u == "about:blank") return
                measure(view, s)
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) s(view)?.failed = true
            }

            override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, errorResponse: WebResourceResponse) {
                if (request.isForMainFrame && errorResponse.statusCode >= 400) s(view)?.failed = true
            }
        }
    }

    /** Reads the page's height/width ratio a few times (images arrive late) and marks the page ready. */
    private fun measure(w: WebView, s: EmbedSession) {
        val js = "(function(){var d=document.documentElement,b=document.body;" +
            "var h=Math.max(d?d.scrollHeight:0,b?b.scrollHeight:0);return h/Math.max(1,window.innerWidth);})()"
        listOf(0L, 350L, 1000L, 2500L, 5000L).forEach { delay ->
            w.postDelayed({
                if (w.tag !== s) return@postDelayed
                runCatching {
                    w.evaluateJavascript(js) { r ->
                        val ratio = r?.toFloatOrNull() ?: return@evaluateJavascript
                        if (w.tag !== s || ratio !in 0.3f..6f) return@evaluateJavascript
                        if (kotlin.math.abs(ratio - s.ratio) > 0.01f) s.ratio = ratio
                        if (!s.ready) w.postDelayed({ if (w.tag === s) s.ready = true }, 120)
                    }
                }
            }, delay)
        }
    }
}

/** A full Instagram page (post, profile, or the sign-in page). Links to other sites open in the browser. */
@SuppressLint("ViewConstructor")
class InstagramPageView(context: Context, url: String, onLoading: (Boolean) -> Unit, onLoaded: (String?) -> Unit) : FrameLayout(context) {
    val web = WebView(context).apply {
        Web.configure(this)
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val target = request.url.toString()
                if (request.url.scheme != "https") return true
                if (Web.isInstagram(target)) return false
                if (request.isForMainFrame) Web.openExternal(context, target)
                return true
            }
            override fun onPageStarted(view: WebView, u: String?, favicon: Bitmap?) = onLoading(true)
            override fun onPageFinished(view: WebView, u: String?) {
                onLoading(false); CookieManager.getInstance().flush(); onLoaded(u)
            }
        }
        loadUrl(url)
    }
    init { addView(web, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)) }
}
