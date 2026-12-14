package com.afterglow.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.afterglow.app.R

object Ag {
    val bg = Color(0xFF000000)
    val surface = Color(0xFF121212)
    val raised = Color(0xFF1C1C1E)
    val line = Color(0xFF262626)
    val text = Color(0xFFF5F5F5)
    val muted = Color(0xFFA8A8A8)
    val faint = Color(0xFF737373)
    val link = Color(0xFFE0B3FF)
    val ember = Color(0xFFFFB86B)
    val rose = Color(0xFFFF6F91)
    val violet = Color(0xFF9B5CFF)
    val theirBubble = Color(0xFF262626)

    /** The app's own "afterglow" gradient: ember → rose → violet. */
    val glow = Brush.linearGradient(listOf(ember, rose, violet))
    val myBubble = Brush.linearGradient(listOf(Color(0xFFE2557A), Color(0xFF8B4DFF)))

    val font = FontFamily(Font(R.font.dm_sans, FontWeight.Normal), Font(R.font.dm_sans, FontWeight.Medium),
        Font(R.font.dm_sans, FontWeight.SemiBold), Font(R.font.dm_sans, FontWeight.Bold))

    /** A stable pair of colours from a name, for initials avatars and text tiles. */
    fun tint(seed: String): Pair<Color, Color> {
        val palette = listOf(
            Color(0xFFFF8A65) to Color(0xFFD81B60), Color(0xFFFFB74D) to Color(0xFFE64A19),
            Color(0xFF9575CD) to Color(0xFF3949AB), Color(0xFF4DB6AC) to Color(0xFF00796B),
            Color(0xFFF06292) to Color(0xFF8E24AA), Color(0xFF64B5F6) to Color(0xFF5E35B1),
            Color(0xFFAED581) to Color(0xFF00897B), Color(0xFFFFD54F) to Color(0xFFF4511E),
        )
        return palette[(seed.hashCode() and 0x7fffffff) % palette.size]
    }
}

@Composable
fun AfterglowTheme(content: @Composable () -> Unit) {
    val t = Typography()
    fun TextStyle.f() = copy(fontFamily = Ag.font)
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Ag.rose, onPrimary = Color.White, secondary = Ag.ember, background = Ag.bg, onBackground = Ag.text,
            surface = Ag.bg, onSurface = Ag.text, surfaceVariant = Ag.raised, onSurfaceVariant = Ag.muted,
            surfaceContainer = Ag.surface, surfaceContainerHigh = Ag.raised, surfaceContainerHighest = Ag.raised,
            outline = Ag.line, outlineVariant = Ag.line,
        ),
        typography = Typography(
            displaySmall = t.displaySmall.f(), headlineSmall = t.headlineSmall.f(), titleLarge = t.titleLarge.f(),
            titleMedium = t.titleMedium.f(), titleSmall = t.titleSmall.f(), bodyLarge = t.bodyLarge.f(),
            bodyMedium = t.bodyMedium.f(), bodySmall = t.bodySmall.f(), labelLarge = t.labelLarge.f(),
            labelMedium = t.labelMedium.f(), labelSmall = t.labelSmall.f(),
        ),
        content = content,
    )
}

/** Round avatar: a photo when we have one, else initials on a gradient. Optional glow ring (stories). */
@Composable
fun Avatar(name: String, size: Dp, image: ImageBitmap? = null, ring: Boolean = false, modifier: Modifier = Modifier) {
    val inner = if (ring) size - 7.dp else size
    Box(
        modifier.size(size).then(if (ring) Modifier.border(2.dp, Ag.glow, CircleShape) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        val (a, b) = Ag.tint(name)
        Box(
            Modifier.size(inner).clip(CircleShape).background(Brush.linearGradient(listOf(a, b))),
            contentAlignment = Alignment.Center,
        ) {
            if (image != null) {
                androidx.compose.foundation.Image(image, null, Modifier.size(inner), contentScale = ContentScale.Crop)
            } else {
                Text(
                    initials(name), color = Color.White, fontWeight = FontWeight.SemiBold,
                    fontSize = (inner.value * 0.36f).sp, modifier = Modifier.padding(2.dp),
                )
            }
        }
    }
}

fun initials(name: String): String {
    val parts = name.trim().split(Regex("[\\s._]+")).filter { it.isNotEmpty() && it[0].isLetterOrDigit() }
    return when {
        parts.isEmpty() -> name.trim().take(1).ifEmpty { "?" }
        parts.size == 1 -> parts[0].take(1).uppercase()
        else -> (parts[0].take(1) + parts[1].take(1)).uppercase()
    }
}
