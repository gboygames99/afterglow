package com.afterglow.app.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.afterglow.app.R
import com.afterglow.app.media.VaultImage

/** Design tokens. Everything on screen takes its colour, type and motion from here. */
object Ag {
    // Surfaces: true black canvas, then three raised tones.
    val bg = Color(0xFF000000)
    val s1 = Color(0xFF0E0E10)
    val s2 = Color(0xFF17171A)
    val s3 = Color(0xFF222226)
    val line = Color(0xFF2A2A2E)

    // Text
    val text = Color(0xFFF4F4F5)
    val muted = Color(0xFFA1A1AA)
    val faint = Color(0xFF6E6E76)

    // Brand: ember → rose → violet ("afterglow")
    val ember = Color(0xFFFFB067)
    val rose = Color(0xFFFF5F8A)
    val violet = Color(0xFF9D6BFF)
    val link = Color(0xFFC9B2FF)
    val danger = Color(0xFFFF6B6B)

    val glow = Brush.linearGradient(listOf(ember, rose, violet))
    val glowSweep = Brush.sweepGradient(listOf(ember, rose, violet, ember))
    val myBubble = Brush.linearGradient(listOf(Color(0xFFE5486F), Color(0xFF8E54FF)))
    val theirBubble = Color(0xFF26262A)

    // Motion: Material "emphasized" curves.
    val emphasized = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val emphasizedDecel = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    val emphasizedAccel = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

    val font = FontFamily(
        Font(R.font.dm_sans, FontWeight.Normal), Font(R.font.dm_sans, FontWeight.Medium),
        Font(R.font.dm_sans, FontWeight.SemiBold), Font(R.font.dm_sans, FontWeight.Bold),
    )

    // Type scale
    val display = TextStyle(fontFamily = font, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.6).sp)
    val title = TextStyle(fontFamily = font, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 26.sp, letterSpacing = (-0.3).sp)
    val heading = TextStyle(fontFamily = font, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp, letterSpacing = (-0.1).sp)
    val body = TextStyle(fontFamily = font, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 21.sp)
    val bodyStrong = body.copy(fontWeight = FontWeight.SemiBold)
    val small = TextStyle(fontFamily = font, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp)
    val micro = TextStyle(fontFamily = font, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 0.1.sp)

    /** Two related tones from a name, for avatars and post cards. Muted jewel tones, never neon. */
    fun tint(seed: String): Pair<Color, Color> {
        val palette = listOf(
            Color(0xFF7A3E5C) to Color(0xFF2B1A3D), Color(0xFF8A4B2E) to Color(0xFF3A1E1B),
            Color(0xFF34557A) to Color(0xFF16233D), Color(0xFF2F6B5E) to Color(0xFF12302B),
            Color(0xFF6B4A8F) to Color(0xFF231A3D), Color(0xFF8C6A2E) to Color(0xFF3A2A14),
            Color(0xFF7A3A3A) to Color(0xFF2E1616), Color(0xFF3E6A8C) to Color(0xFF1A2B3A),
            Color(0xFF5C6B2F) to Color(0xFF242B14), Color(0xFF8A3F6E) to Color(0xFF3A1730),
        )
        return palette[(seed.lowercase().hashCode() and 0x7fffffff) % palette.size]
    }
}

@Composable
fun AfterglowTheme(content: @Composable () -> Unit) {
    val t = Typography()
    fun TextStyle.f() = copy(fontFamily = Ag.font)
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Ag.rose, onPrimary = Color.White, secondary = Ag.ember, background = Ag.bg, onBackground = Ag.text,
            surface = Ag.bg, onSurface = Ag.text, surfaceVariant = Ag.s2, onSurfaceVariant = Ag.muted,
            surfaceContainerLowest = Ag.bg, surfaceContainerLow = Ag.s1, surfaceContainer = Ag.s1,
            surfaceContainerHigh = Ag.s2, surfaceContainerHighest = Ag.s3, outline = Ag.line, outlineVariant = Ag.line,
            inverseSurface = Ag.text, inverseOnSurface = Ag.bg,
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

/** Round avatar: a vault photo when we have one, else initials on the person's tone. Optional glow ring. */
@Composable
fun Avatar(name: String, size: Dp, photoVault: String? = null, ring: Boolean = false, modifier: Modifier = Modifier) {
    val inner = if (ring) size - 8.dp else size
    Box(
        modifier.size(size).then(if (ring) Modifier.border(2.dp, Ag.glow, CircleShape) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        val (a, b) = Ag.tint(name)
        Box(
            Modifier.size(inner).clip(CircleShape).background(Brush.linearGradient(listOf(a, b))),
            contentAlignment = Alignment.Center,
        ) {
            Text(initials(name), color = Color.White.copy(alpha = 0.92f), fontFamily = Ag.font, fontWeight = FontWeight.SemiBold, fontSize = (inner.value * 0.38f).sp)
            if (photoVault != null) AsyncImage(VaultImage(photoVault), null, Modifier.size(inner).clip(CircleShape), contentScale = ContentScale.Crop)
        }
    }
}

@Composable
fun BrandMark(size: Dp) {
    Image(
        androidx.compose.ui.res.painterResource(R.drawable.ic_launcher_foreground), null,
        Modifier.size(size).clip(androidx.compose.foundation.shape.RoundedCornerShape(size * 0.28f))
            .background(Brush.verticalGradient(listOf(Color(0xFF120E24), Color(0xFF3A1838), Color(0xFF8A3426)))),
    )
}

fun initials(name: String): String {
    val parts = name.trim().split(Regex("[\\s._]+")).filter { it.isNotEmpty() && it[0].isLetterOrDigit() }
    return when {
        parts.isEmpty() -> name.trim().take(1).ifEmpty { "?" }
        parts.size == 1 -> parts[0].take(1).uppercase()
        else -> (parts[0].take(1) + parts[1].take(1)).uppercase()
    }
}
