package io.github.conditionstech.sdm.ui

import android.graphics.Bitmap
import android.net.Uri
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.MotionDurationScale
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.conditionstech.sdm.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.sin

/** Light, dark, or as the phone is set (Settings). */
enum class ThemeMode(val label: String) { SYSTEM("Auto"), LIGHT("Light"), DARK("Dark") }

/** One set of SDM's colours. */
class SdmPalette(
    val background: Color,
    val surface: Color,
    val raised: Color,
    val line: Color,
    val sky: Color,
    val text: Color,
    val muted: Color,
    val error: Color,
    /** The moving clouds of colour behind the screens. */
    val glow: List<Color>,
    /** Cards and bars over them: see-through. */
    val glass: Color,
)

private val DarkPalette = SdmPalette(
    background = Color(0xFF0A0A12), surface = Color(0xFF13131D), raised = Color(0xFF1C1C29), line = Color(0xFF2A2A3A),
    sky = Color(0xFF38BDF8), text = Color(0xFFF4F4F8), muted = Color(0xFF9A9AB0), error = Color(0xFFFF6B7A),
    glow = listOf(Color(0xFF123BB8), Color(0xFF7A2466), Color(0xFF0B7388), Color(0xFF4420A8)),
    glass = Color(0x24FFFFFF),
)
private val LightPalette = SdmPalette(
    background = Color(0xFFF5F5FA), surface = Color(0xFFFFFFFF), raised = Color(0xFFFFFFFF), line = Color(0xFFE1E1EA),
    sky = Color(0xFF0B84C6), text = Color(0xFF15151F), muted = Color(0xFF66667A), error = Color(0xFFD23A4B),
    glow = listOf(Color(0xFFA9C2FF), Color(0xFFFFC4DC), Color(0xFFA8E4EE), Color(0xFFD3C4FF)),
    glass = Color(0x99FFFFFF),
)

private val LocalPalette = staticCompositionLocalOf { DarkPalette }

/**
 * SDM's artwork-led look (owner's choice, 2026-11-24), now light or dark (owner's request,
 * 2026-12-04): the logo's indigo-to-sky gradient as the accent, big bold titles, generous
 * rounded corners. Our own design and colours; no other app's assets or layouts.
 */
object SdmColors {
    val Background: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.background
    val Surface: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.surface
    val Raised: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.raised
    val Glass: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.glass
    val Line: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.line
    val Sky: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.sky
    val Text: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.text
    val Muted: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.muted
    val Error: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.error
    val Glow: List<Color> @Composable @ReadOnlyComposable get() = LocalPalette.current.glow
    val IsDark: Boolean @Composable @ReadOnlyComposable get() = LocalPalette.current === DarkPalette
    val Indigo = Color(0xFF6366F1)
    private val SkyBright = Color(0xFF38BDF8)

    /** The accent: SDM's logo gradient, used for progress, the play button and highlights. */
    val Accent = Brush.linearGradient(listOf(Indigo, SkyBright))
}

private fun colorsOf(p: SdmPalette, dark: Boolean) = (if (dark) darkColorScheme() else lightColorScheme()).copy(
    primary = p.sky,
    onPrimary = if (dark) Color(0xFF041019) else Color.White,
    primaryContainer = SdmColors.Indigo,
    onPrimaryContainer = Color.White,
    secondary = SdmColors.Indigo,
    secondaryContainer = if (dark) Color(0xFF26264A) else Color(0xFFE3E3FF),
    onSecondaryContainer = p.text,
    background = p.background,
    onBackground = p.text,
    surface = p.background,
    onSurface = p.text,
    surfaceVariant = p.raised,
    onSurfaceVariant = p.muted,
    surfaceContainer = p.surface,
    surfaceContainerLow = p.surface,
    surfaceContainerHigh = p.raised,
    surfaceContainerHighest = p.raised,
    outline = p.line,
    outlineVariant = p.line,
    error = p.error,
)

private val Type = Typography().let { base ->
    base.copy(
        headlineLarge = base.headlineLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
        headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
        headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.Bold),
        titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = base.labelLarge.copy(fontWeight = FontWeight.SemiBold),
    )
}

private val Shape = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun SdmTheme(mode: ThemeMode = ThemeMode.DARK, content: @Composable () -> Unit) {
    val dark = when (mode) { ThemeMode.SYSTEM -> isSystemInDarkTheme(); ThemeMode.LIGHT -> false; ThemeMode.DARK -> true }
    val palette = if (dark) DarkPalette else LightPalette
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect { // dark icons on a light screen, light icons on a dark one
            (view.context as? android.app.Activity)?.window?.let { window ->
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
        }
    }
    CompositionLocalProvider(LocalPalette provides palette) {
        MaterialTheme(colorScheme = colorsOf(palette, dark), typography = Type, shapes = Shape, content = content)
    }
}

/**
 * Big soft clouds of colour that fill the whole screen, wander and melt into each other (owner's
 * request, 2026-12-19; our own colours and drawing). The music's [beat] (0..1) makes them
 * brighter, larger and quicker. Android's "Remove animations" setting holds them still.
 */
@Composable
fun MovingGlow(modifier: Modifier = Modifier, beat: () -> Float = { 0f }) {
    val colors = SdmColors.Glow
    val time = remember { mutableFloatStateOf(0f) } // seconds, running faster on a beat
    val pulse = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        if (coroutineContext[MotionDurationScale]?.scaleFactor == 0f) return@LaunchedEffect
        var last = withFrameMillis { it }
        while (true) {
            withFrameMillis { now ->
                // 30 pictures a second are plenty for soft clouds; 120 kept a processor core busy.
                if (now - last < 30) return@withFrameMillis
                pulse.floatValue = beat()
                time.floatValue += (now - last).coerceIn(0, 100) / 1000f * (1f + 2.5f * pulse.floatValue)
                last = now
            }
        }
    }
    Canvas(modifier.clipToBounds()) {
        val hit = pulse.floatValue // read while drawing, so a beat redraws the glow and nothing else
        val t = time.floatValue
        colors.forEachIndexed { index, color ->
            // Each cloud wanders over the whole screen, and past its edges, on its own slow path.
            val turn = index * 1.7f
            val x = 0.5f + 0.62f * sin(t * (0.31f + 0.07f * index) + turn)
            val y = 0.5f + 0.58f * cos(t * (0.23f + 0.06f * index) + turn * 1.9f)
            val centre = Offset(size.width * x, size.height * y)
            val radius = size.height * 0.54f * (1f + 0.35f * hit)
            val strength = 0.55f + 0.45f * hit
            drawCircle(
                Brush.radialGradient( // falls off softly, so no edge of a cloud can be seen
                    0f to color.copy(alpha = strength),
                    0.35f to color.copy(alpha = strength * 0.68f),
                    0.7f to color.copy(alpha = strength * 0.2f),
                    1f to color.copy(alpha = 0f),
                    center = centre,
                    radius = radius,
                ),
                radius,
                centre,
            )
        }
    }
}

/** The big screen titles ("Music", "Videos", "Downloads"). */
val ScreenTitle = TextStyle(fontSize = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.8).sp)

/**
 * A song's or video's picture, made by Android from the file itself (the embedded cover or a
 * video frame); a gradient tile with a note when there is none.
 */
@Composable
fun rememberArtwork(uri: String?, pixels: Int = 512): ImageBitmap? {
    val context = LocalContext.current
    val art by produceState<ImageBitmap?>(null, uri, pixels) {
        value = if (uri == null) {
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching<Bitmap> { context.contentResolver.loadThumbnail(Uri.parse(uri), Size(pixels, pixels), null) }
                    .getOrNull()?.asImageBitmap()
            }
        }
    }
    return art
}

@Composable
fun Artwork(uri: String?, size: Dp, modifier: Modifier = Modifier, corner: Dp = 12.dp, pixels: Int = 256) {
    val art = rememberArtwork(uri, pixels)
    Box(
        modifier.then(Modifier.clip(RoundedCornerShape(corner)).background(SdmColors.Accent)).let {
            if (size > 0.dp) it.then(Modifier.size(size)) else it
        },
        contentAlignment = Alignment.Center,
    ) {
        if (art != null) {
            Image(art, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Icon(painterResource(R.drawable.ic_tab_music), contentDescription = null, tint = Color.White.copy(alpha = 0.85f),
                modifier = Modifier.size(if (size > 0.dp) size * 0.42f else 96.dp))
        }
    }
}

