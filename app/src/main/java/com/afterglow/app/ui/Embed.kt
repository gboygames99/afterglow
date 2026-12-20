package com.afterglow.app.ui

import android.webkit.WebView
import android.widget.FrameLayout
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.viewinterop.AndroidView
import com.afterglow.app.web.EmbedSession
import com.afterglow.app.web.Web
import com.afterglow.app.web.WebPool
import com.afterglow.core.PostKind
import com.afterglow.core.PostRef
import kotlinx.coroutines.delay

/** Holds a pooled WebView for as long as the composable is on screen, then returns it to the pool. */
private class EmbedLease(val view: WebView) : RememberObserver {
    override fun onRemembered() {}
    override fun onForgotten() = WebPool.release(view)
    override fun onAbandoned() = WebPool.release(view)
}

/** Typical page height/width before measuring: header + media + footer of Instagram's embed card. */
private fun estimate(kind: PostKind) = if (kind == PostKind.REEL) 1.78f else 1.42f

/**
 * Instagram's embed for one post, fitted inside the available box (no inner scrolling, so swipes always
 * reach the pager). A skeleton of the same size shows until the page has laid out, then the page fades in.
 */
@Composable
fun Embed(post: PostRef, modifier: Modifier = Modifier, onNavigate: (String) -> Unit, onOpenOutside: () -> Unit) {
    val url = Web.embedUrl(post)
    if (url == null) {
        EmbedProblem("This link isn't a post or reel.", modifier, onOpenOutside, null); return
    }
    val ctx = LocalContext.current
    val lease = remember(url) { EmbedLease(WebPool.obtain(ctx, url, post.kind)) }
    val session: EmbedSession = remember(lease) { WebPool.session(lease.view) }
    val nav by rememberUpdatedState(onNavigate)
    session.onNavigate = { nav(it) }
    LaunchedEffect(session, session.failed) { if (!session.failed) { delay(15_000); if (!session.ready) session.failed = true } }

    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val ratio = if (session.ratio > 0f) session.ratio else estimate(post.kind)
        val targetW: Dp = min(maxWidth, maxHeight / ratio)
        val w by animateDpAsState(targetW, tween(260, easing = Ag.emphasized), label = "w")
        val h by animateDpAsState(targetW * ratio, tween(260, easing = Ag.emphasized), label = "h")
        val alpha by animateFloatAsState(if (session.ready) 1f else 0f, tween(280), label = "fade")
        Box(Modifier.size(w, h).clip(RoundedCornerShape(14.dp)).testTag(if (session.ready) "embedReady" else "embed")) {
            if (!session.failed) {
                AndroidView(
                    factory = { c -> FrameLayout(c).apply { (lease.view.parent as? android.view.ViewGroup)?.removeView(lease.view); addView(lease.view) } },
                    modifier = Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha },
                    onRelease = { it.removeAllViews() },
                )
            }
            if (alpha < 1f && !session.failed) EmbedSkeleton(post.kind, Modifier.fillMaxSize().graphicsLayer { this.alpha = 1f - alpha })
            if (session.failed) EmbedProblem("Couldn't load this post. It may have been removed, or you're offline.", Modifier.fillMaxSize(), onOpenOutside) {
                session.failed = false; session.ready = false; WebPool.retry(lease.view)
            }
        }
    }
}

/** Same shape as Instagram's embed card: header, media block, footer lines. */
@Composable
fun EmbedSkeleton(kind: PostKind, modifier: Modifier = Modifier) {
    Column(modifier.background(Color(0xFF0B1834)).padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(32.dp).clip(CircleShape).shimmer())
            Spacer(Modifier.width(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.width(110.dp).height(10.dp).clip(RoundedCornerShape(5.dp)).shimmer())
                Box(Modifier.width(70.dp).height(8.dp).clip(RoundedCornerShape(4.dp)).shimmer())
            }
        }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(8.dp)).shimmer(), contentAlignment = Alignment.Center) {}
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth(0.7f).height(10.dp).clip(RoundedCornerShape(5.dp)).shimmer())
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth(0.45f).height(10.dp).clip(RoundedCornerShape(5.dp)).shimmer())
    }
}

@Composable
private fun EmbedProblem(message: String, modifier: Modifier, onOpenOutside: () -> Unit, onRetry: (() -> Unit)?) {
    Column(modifier.background(Color(0xFF0B1834)).padding(24.dp).wrapContentHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(Icons.Rounded.CloudOff, null, tint = Ag.muted, modifier = Modifier.size(36.dp))
        Spacer(Modifier.height(12.dp))
        Text(message, style = Ag.small, color = Ag.muted, textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (onRetry != null) PillButton("Try again", onClick = onRetry)
            PillButton("Open on Instagram", onClick = onOpenOutside)
        }
    }
}

@Composable
fun PillButton(text: String, modifier: Modifier = Modifier, primary: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier.height(40.dp)
            .then(if (primary) Modifier.cyanGlow(shape).clip(shape).background(Ag.glow) else Modifier.glass(shape))
            .pressable(onClick = onClick).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = Ag.small.semibold, color = if (primary) Color.White else Ag.text, maxLines = 1) }
}
