package com.afterglow.app.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.afterglow.core.PostKind
import com.afterglow.core.PostRef

@Composable
fun TopBar(title: String, onBack: (() -> Unit)?, subtitle: String? = null, actions: @Composable RowScope.() -> Unit = {}) {
    Column(Modifier.fillMaxWidth().background(Ag.bg).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
            else Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle != null) Text(subtitle, color = Ag.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            actions()
        }
        HorizontalDivider(color = Ag.line, thickness = 0.5.dp)
    }
}

@Composable
fun BarIcon(icon: ImageVector, desc: String, onClick: () -> Unit) {
    IconButton(onClick = onClick) { Icon(icon, desc, tint = Ag.text) }
}

/**
 * Grid tile for a post. The export has no thumbnails, so a tile shows the caption on a colour drawn from
 * the owner's name; the real media appears when the post is opened (Instagram's embed).
 */
@Composable
fun PostTile(p: PostRef, onClick: () -> Unit) {
    val (a, b) = Ag.tint(p.ownerUsername ?: p.url)
    Box(
        Modifier.aspectRatio(0.8f)
            .background(Brush.linearGradient(listOf(a.copy(alpha = 0.85f), b.copy(alpha = 0.9f))))
            .clickable(onClick = onClick)
            .padding(8.dp),
    ) {
        Text(
            p.caption.ifBlank { p.ownerUsername?.let { "@$it" } ?: "Post" }.replace('\n', ' '),
            color = Color.White, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 5, overflow = TextOverflow.Ellipsis,
            fontWeight = FontWeight.Medium, modifier = Modifier.padding(end = 14.dp),
        )
        Icon(
            if (p.kind == PostKind.REEL) Icons.Filled.Movie else Icons.Filled.Photo, null, tint = Color.White,
            modifier = Modifier.align(Alignment.TopEnd).size(14.dp),
        )
        if (p.ownerUsername != null) Text(
            p.ownerUsername!!, color = Color.White.copy(alpha = 0.85f), fontSize = 10.sp, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.align(Alignment.BottomStart),
        )
    }
}

/** Caption with the username in bold, collapsed to [lines] with a "more" toggle. */
@Composable
fun Caption(user: String?, text: String, lines: Int = 2, modifier: Modifier = Modifier) {
    if (text.isBlank()) return
    var open by rememberSaveable(text) { mutableStateOf(false) }
    val s = buildAnnotatedString {
        if (user != null) { withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(user) }; append("  ") }
        appendWithTags(text)
    }
    Column(modifier) {
        Text(s, fontSize = 14.sp, lineHeight = 19.sp, maxLines = if (open) Int.MAX_VALUE else lines, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.clickable { open = !open })
        if (!open && (text.length > 90 || text.count { it == '\n' } >= lines)) {
            Text("more", color = Ag.muted, fontSize = 14.sp, modifier = Modifier.clickable { open = true })
        }
    }
}

private fun AnnotatedString.Builder.appendWithTags(text: String) {
    val re = Regex("[#@][\\p{L}\\p{N}_.]+")
    var i = 0
    for (m in re.findAll(text)) {
        append(text.substring(i, m.range.first))
        withStyle(SpanStyle(color = Ag.link)) { append(m.value) }
        i = m.range.last + 1
    }
    append(text.substring(i))
}

@Composable
fun Empty(title: String, body: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Spacer(Modifier.height(6.dp))
        Text(body, color = Ag.muted, fontSize = 14.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable
fun SectionLabel(text: String) {
    Text(text, color = Ag.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 16.dp, top = 18.dp, bottom = 8.dp))
}

@Composable
fun FillCenter(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
}

fun share(context: Context, text: String) {
    val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(i, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

fun copy(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("text", text))
}

fun profileUrl(username: String) = "https://www.instagram.com/$username/"

/** Rows of [n] tiles; avoids nesting a lazy grid in a lazy list. */
@Composable
fun TileRow(items: List<PostRef>, n: Int, onClick: (PostRef) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        for (i in 0 until n) {
            Box(Modifier.weight(1f)) { items.getOrNull(i)?.let { p -> PostTile(p) { onClick(p) } } }
        }
    }
}
