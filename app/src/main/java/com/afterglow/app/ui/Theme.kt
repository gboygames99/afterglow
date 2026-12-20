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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.graphics.graphicsLayer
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
    // Night sky: deep navy canvas; surfaces are frosted glass (translucent) so the sky glows through.
    val bg = Color(0xFF040A17)
    val bgSolid = Color(0xFF07112A)        // opaque navy for sheets and sticky bars
    val s1 = Color(0x149CCBFF)              // glass
    val s2 = Color(0x1F9CCBFF)              // glass, a bit denser
    val s3 = Color(0xE0122142)              // floating panels (toasts, prompts): nearly opaque
    val line = Color(0x2E5FD8FF)            // cyan hairline

    // Text
    val text = Color(0xFFEAF4FF)
    val muted = Color(0xFF93A9C6)
    val faint = Color(0xFF5E7392)

    // Light: cyan → azure → indigo
    val ember = Color(0xFF6CF0FF)   // cyan (primary accent)
    val rose = Color(0xFF2E9BFF)    // azure
    val violet = Color(0xFF6A6CFF)  // indigo
    val link = Color(0xFF8FE6FF)
    val danger = Color(0xFFFF7A8A)

    val glow = Brush.linearGradient(listOf(Color(0xFF39E1FF), Color(0xFF2E8BFF), Color(0xFF5B5CF6)))
    val glowSweep = Brush.sweepGradient(listOf(ember, rose, violet, ember))
    val myBubble = Brush.linearGradient(listOf(Color(0xFF138FD8), Color(0xFF3B4FE0)))
    val theirBubble = Color(0x269CCBFF)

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
            Color(0xFF1D5C86) to Color(0xFF0B1F3E), Color(0xFF155E6E) to Color(0xFF07243A),
            Color(0xFF2B3F8F) to Color(0xFF0E1638), Color(0xFF1B6F8A) to Color(0xFF0A2236),
            Color(0xFF3A3F94) to Color(0xFF141838), Color(0xFF0F7A8C) to Color(0xFF062A33),
            Color(0xFF26508F) to Color(0xFF0C1C3B), Color(0xFF41428A) to Color(0xFF17163A),
            Color(0xFF1A6A7E) to Color(0xFF0B2433), Color(0xFF2F5A9E) to Color(0xFF101F42),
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
            primary = Ag.ember, onPrimary = Ag.bg, secondary = Ag.ember, background = Ag.bg, onBackground = Ag.text,
            surface = Ag.bg, onSurface = Ag.text, surfaceVariant = Ag.s2, onSurfaceVariant = Ag.muted,
            surfaceContainerLowest = Ag.bg, surfaceContainerLow = Ag.s1, surfaceContainer = Ag.s1,
            surfaceContainerHigh = Ag.bgSolid, surfaceContainerHighest = Ag.bgSolid, outline = Ag.line, outlineVariant = Ag.line,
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
            Modifier.size(inner).clip(CircleShape).background(Brush.linearGradient(listOf(a, b))).border(0.5.dp, Ag.line, CircleShape),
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
            .background(Brush.verticalGradient(listOf(Color(0xFF0A1A3A), Color(0xFF07112A), Color(0xFF0B2E4A)))),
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

/**
 * The night-sky backdrop behind every screen: a deep navy gradient, two soft pools of light and a sparse,
 * still field of stars. Drawn once into its own layer, so scrolling never repaints it.
 */
@Composable
fun Backdrop(modifier: Modifier = Modifier) {
    androidx.compose.foundation.layout.Spacer(
        modifier.fillMaxSize().graphicsLayer().drawWithCache {
            val w = size.width; val h = size.height
            val base = Brush.verticalGradient(listOf(Color(0xFF071634), Color(0xFF040A19), Color(0xFF02060F)))
            val pool1 = Brush.radialGradient(listOf(Color(0x3326C8FF), Color.Transparent), center = androidx.compose.ui.geometry.Offset(w * 0.85f, h * 0.02f), radius = w * 0.95f)
            val pool2 = Brush.radialGradient(listOf(Color(0x223A4BFF), Color.Transparent), center = androidx.compose.ui.geometry.Offset(w * 0.05f, h * 0.92f), radius = w * 0.9f)
            val rnd = java.util.Random(11)
            val stars = List(90) {
                Triple(androidx.compose.ui.geometry.Offset(rnd.nextFloat() * w, rnd.nextFloat() * h), (0.5f + rnd.nextFloat() * 1.3f) * density, 0.10f + rnd.nextFloat() * 0.45f)
            }
            onDrawBehind {
                drawRect(base); drawRect(pool1); drawRect(pool2)
                stars.forEach { (o, r, a) -> drawCircle(Color(0xFFCDEFFF).copy(alpha = a), r, o) }
            }
        },
    )
}
