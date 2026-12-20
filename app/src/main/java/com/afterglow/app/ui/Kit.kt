package com.afterglow.app.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import kotlinx.coroutines.launch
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.border
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.afterglow.core.PostKind
import com.afterglow.core.PostRef

// ------------------------------------------------------------------ motion & feedback

/**
 * Press feedback: content shrinks slightly while pressed — the physical cue that makes taps feel responsive.
 * Built as an Indication node (no per-item composition work), so long grids stay cheap.
 */
private data class PressScale(val scale: Float) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = PressScaleNode(interactionSource, scale)
}

private class PressScaleNode(private val source: InteractionSource, private val target: Float) : Modifier.Node(), DrawModifierNode {
    private val anim = Animatable(1f)
    override fun onAttach() {
        coroutineScope.launch {
            var pressed = 0
            source.interactions.collect { i ->
                when (i) {
                    is PressInteraction.Press -> pressed++
                    is PressInteraction.Release, is PressInteraction.Cancel -> pressed = (pressed - 1).coerceAtLeast(0)
                }
                launch { anim.animateTo(if (pressed > 0) target else 1f, spring(dampingRatio = 0.7f, stiffness = 900f)) }
            }
        }
    }
    override fun ContentDrawScope.draw() {
        val s = anim.value
        if (s == 1f) drawContent() else scale(s) { this@draw.drawContent() }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
fun Modifier.pressable(
    onLongClick: (() -> Unit)? = null,
    scaleDown: Float = 0.97f,
    role: Role = Role.Button,
    onClick: () -> Unit,
): Modifier = this.combinedClickable(
    interactionSource = null, indication = PressScale(scaleDown), role = role, onLongClick = onLongClick, onClick = onClick,
)

/** Loading placeholder: a soft light band sweeping across. */
fun Modifier.shimmer(base: Color = Ag.s2): Modifier = composed {
    val t = rememberInfiniteTransition(label = "shimmer")
    val x by t.animateFloat(-1f, 2f, infiniteRepeatable(tween(1300, easing = LinearEasing), RepeatMode.Restart), label = "x")
    this.background(base).drawWithContent {
        drawContent()
        val w = size.width
        drawRect(
            Brush.linearGradient(
                listOf(Color.Transparent, Color.White.copy(alpha = 0.06f), Color.Transparent),
                start = Offset(w * x - w * 0.5f, 0f), end = Offset(w * x, size.height),
            ),
        )
    }
}

// ------------------------------------------------------------------ glass

/**
 * Frosted glass: a faint translucent fill, lighter at the top, with a cyan rim that catches the light on
 * the upper edge and fades away below.
 */
fun Modifier.glass(shape: androidx.compose.ui.graphics.Shape, strong: Boolean = false): Modifier = this
    .clip(shape)
    .background(Brush.verticalGradient(if (strong) listOf(Color(0x2AA8D8FF), Color(0x149CCBFF)) else listOf(Color(0x1CA8D8FF), Color(0x0B9CCBFF))))
    .border(1.dp, Brush.verticalGradient(listOf(Color(0x666CF0FF), Color(0x1A6CF0FF), Color(0x0D6CF0FF))), shape)

/** A soft cyan light under the main action of a screen. */
fun Modifier.cyanGlow(shape: androidx.compose.ui.graphics.Shape, elevation: androidx.compose.ui.unit.Dp = 14.dp): Modifier =
    this.shadow(elevation, shape, ambientColor = Color(0xFF2EC9FF), spotColor = Color(0xFF2EC9FF))

// ------------------------------------------------------------------ bars & headers

@Composable
fun TopBar(
    title: String,
    onBack: (() -> Unit)?,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Column(Modifier.fillMaxWidth().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) IconBtn(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onClick = onBack) else Spacer(Modifier.width(12.dp))
            if (leading != null) { leading(); Spacer(Modifier.width(10.dp)) }
            Column(Modifier.weight(1f)) {
                Text(title, style = Ag.heading.copy(fontSize = 17.sp), color = Ag.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle != null) Text(subtitle, style = Ag.micro, color = Ag.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            actions()
        }
    }
}

@Composable
fun IconBtn(icon: ImageVector, desc: String, tint: Color = Ag.text, size: Int = 24, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = desc, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, desc, tint = tint, modifier = Modifier.size(size.dp)) }
}

@Composable
fun SectionHeader(title: String, action: String? = null, onAction: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 22.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = Ag.heading, color = Ag.text, modifier = Modifier.weight(1f))
        if (action != null) Text(action, style = Ag.small.copy(fontWeight = FontWeight.SemiBold), color = Ag.link,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onAction).padding(horizontal = 8.dp, vertical = 4.dp))
    }
}

@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    val fg by androidx.compose.animation.animateColorAsState(if (selected) Ag.bg else Ag.text, label = "chipText")
    val shape = RoundedCornerShape(17.dp)
    Box(
        Modifier.height(34.dp).then(if (selected) Modifier.cyanGlow(shape, 8.dp).clip(shape).background(Ag.ember) else Modifier.glass(shape))
            .clickable(onClick = onClick).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = Ag.small.copy(fontWeight = FontWeight.SemiBold), color = fg, maxLines = 1) }
}

@Composable
fun SearchField(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().height(42.dp).glass(RoundedCornerShape(14.dp)).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Search, null, tint = Ag.muted, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(placeholder, style = Ag.body, color = Ag.faint, maxLines = 1)
            BasicTextField(value, onChange, singleLine = true, textStyle = Ag.body.copy(color = Ag.text), cursorBrush = SolidColor(Ag.ember), modifier = Modifier.fillMaxWidth())
        }
        if (value.isNotEmpty()) Icon(Icons.Rounded.Close, "Clear", tint = Ag.muted, modifier = Modifier.size(20.dp).clip(CircleShape).clickable { onChange("") })
    }
}

@Composable
fun Empty(title: String, body: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(horizontal = 40.dp, vertical = 56.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = Ag.title, color = Ag.text, textAlign = TextAlign.Center)
        if (body.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(body, style = Ag.small, color = Ag.muted, textAlign = TextAlign.Center)
        }
    }
}

// ------------------------------------------------------------------ posts

/**
 * A saved post as a card. The export has no thumbnails (and Afterglow doesn't scrape them), so the card is
 * typographic: who posted it, the caption, and a mark for reels. The picture opens in the viewer.
 */
@Composable
fun PostCard(p: PostRef, modifier: Modifier = Modifier, aspect: Float = 0.8f, onClick: () -> Unit) {
    val owner = p.ownerUsername ?: p.ownerName ?: "instagram"
    val (a, b) = Ag.tint(owner)
    Box(
        modifier.aspectRatio(aspect).clip(RoundedCornerShape(6.dp)).border(0.5.dp, Ag.line, RoundedCornerShape(6.dp))
            .background(Brush.linearGradient(listOf(a, b), start = Offset.Zero, end = Offset(0f, Float.POSITIVE_INFINITY)))
            .pressable(onClick = onClick),
    ) {
        Column(Modifier.fillMaxSize().padding(9.dp)) {
            Text(
                p.caption.ifBlank { "No caption" }.replace('\n', ' ').trim(),
                style = Ag.micro.copy(fontSize = 11.5.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium),
                color = Color.White.copy(alpha = if (p.caption.isBlank()) 0.5f else 0.92f),
                maxLines = 5, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            Text("@$owner", style = Ag.micro, color = Color.White.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (p.kind == PostKind.REEL) {
            Icon(Icons.Rounded.PlayArrow, "Reel", tint = Color.White, modifier = Modifier.align(Alignment.TopEnd).padding(5.dp).size(18.dp))
        }
    }
}

/** Caption with the username in bold and #tags / @mentions tinted; collapses to [lines] with "more". */
@Composable
fun Caption(user: String?, text: String, lines: Int = 2, color: Color = Ag.text, modifier: Modifier = Modifier, onMore: (() -> Unit)? = null) {
    if (text.isBlank()) return
    val s = buildAnnotatedString {
        if (user != null) { withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(user) }; append("  ") }
        val re = Regex("[#@][\\p{L}\\p{N}_.]+")
        var i = 0
        for (m in re.findAll(text)) {
            append(text.substring(i, m.range.first))
            withStyle(SpanStyle(color = Ag.link)) { append(m.value) }
            i = m.range.last + 1
        }
        append(text.substring(i))
    }
    Text(s, style = Ag.body.copy(fontSize = 14.sp, lineHeight = 20.sp), color = color, maxLines = lines, overflow = TextOverflow.Ellipsis,
        modifier = modifier.then(if (onMore != null) Modifier.clickable(onClick = onMore) else Modifier))
}

// ------------------------------------------------------------------ helpers

fun share(context: Context, text: String) {
    val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(i, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

fun copy(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("text", text))
}

fun profileUrl(username: String) = "https://www.instagram.com/$username/"

val TextStyle.semibold get() = copy(fontWeight = FontWeight.SemiBold)
