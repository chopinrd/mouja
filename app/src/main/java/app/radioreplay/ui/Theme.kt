package app.radioreplay.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.roundToInt
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Typography
import androidx.tv.material3.darkColorScheme
import app.radioreplay.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Mouja "Royal" palette: deep royal green with gold. */
object Mouja {
    val Bg = Color(0xFF04140E)
    val Surface = Color(0xFF0A2018)
    val Surface2 = Color(0xFF103024)
    val Line = Color(0xFF1E4636)
    val Gold = Color(0xFFD4AF37)
    val GoldLight = Color(0xFFF3D47E)
    val Emerald = Color(0xFF0F7A4A)
    val EmeraldLight = Color(0xFF2FA36B)
    val Cream = Color(0xFFF6F0DC)
    val Muted = Color(0xFFA9BDB2)
    val LiveRed = Color(0xFFFF5A5A)
    val Glow = Color(0x80D4AF37)

    const val SLOGAN = "ما يفوتك والو"

    val Sans = FontFamily(
        Font(R.font.outfit_regular, FontWeight.Normal),
        Font(R.font.outfit_medium, FontWeight.Medium),
        Font(R.font.outfit_semibold, FontWeight.SemiBold),
        Font(R.font.outfit_bold, FontWeight.Bold),
        Font(R.font.outfit_extrabold, FontWeight.ExtraBold),
    )
    val Arabic = FontFamily(
        Font(R.font.reemkufi_medium, FontWeight.Medium),
        Font(R.font.reemkufi_bold, FontWeight.Bold),
    )

    val Hero = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 33.sp, color = Cream, letterSpacing = (-0.5).sp)
    val Title = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 26.sp, color = Cream)
    val Section = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Cream)
    val Kicker = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 2.sp, color = GoldLight)
    val Body = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp, color = Cream)
    val BodyStrong = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = Cream)
    val Meta = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 12.sp, color = Muted)
    val ArabicMeta = TextStyle(fontFamily = Arabic, fontWeight = FontWeight.Medium, fontSize = 13.sp, color = Muted)
    val SloganStyle = TextStyle(fontFamily = Arabic, fontWeight = FontWeight.Medium, fontSize = 11.sp, color = GoldLight)
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun MoujaTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = MoujaColors, typography = MoujaTypography) { AmbientClock(content) }
}

private val MoujaTypography: Typography by lazy {
    val base = Typography()
    fun TextStyle.sans() = copy(fontFamily = Mouja.Sans)
    Typography(
        displayLarge = base.displayLarge.sans(), displayMedium = base.displayMedium.sans(), displaySmall = base.displaySmall.sans(),
        headlineLarge = base.headlineLarge.sans(), headlineMedium = base.headlineMedium.sans(), headlineSmall = base.headlineSmall.sans(),
        titleLarge = base.titleLarge.sans(), titleMedium = base.titleMedium.sans(), titleSmall = base.titleSmall.sans(),
        bodyLarge = base.bodyLarge.sans(), bodyMedium = base.bodyMedium.sans(), bodySmall = base.bodySmall.sans(),
        labelLarge = base.labelLarge.sans(), labelMedium = base.labelMedium.sans(), labelSmall = base.labelSmall.sans(),
    )
}

@OptIn(ExperimentalTvMaterial3Api::class)
private val MoujaColors by lazy {
    darkColorScheme(
        primary = Mouja.Gold, onPrimary = Mouja.Bg, secondary = Mouja.GoldLight,
        background = Mouja.Bg, onBackground = Mouja.Cream,
        surface = Mouja.Surface, onSurface = Mouja.Cream,
        surfaceVariant = Mouja.Surface2, onSurfaceVariant = Mouja.Muted,
        border = Mouja.Line,
    )
}

/** 16 points of an 8-point khatam star (two overlapping squares). */
fun starPath(cx: Float, cy: Float, outer: Float): Path {
    val inner = outer * cos(PI / 4).toFloat() / cos(PI / 8).toFloat()
    return Path().apply {
        for (i in 0 until 16) {
            val a = ((i * 22.5 - 90) * PI / 180)
            val r = if (i % 2 == 1) inner else outer
            val x = cx + r * cos(a).toFloat()
            val y = cy + r * sin(a).toFloat()
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
}

/** One zellige cell (a star centred in a 56 dp square), rendered once into a small bitmap. */
private fun zelligeTile(density: Density, color: Color, strokeDp: Float, fill: Color = Color.Transparent): ImageBitmap {
    val step = with(density) { 56.dp.toPx() }.roundToInt()
    val bitmap = ImageBitmap(step, step)
    CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(bitmap), Size(step.toFloat(), step.toFloat())) {
        if (fill != Color.Transparent) drawRect(fill)
        drawPath(starPath(step / 2f, step / 2f, step * 0.42f), color, style = Stroke(width = strokeDp * density.density))
    }
    return bitmap
}

/**
 * "Zellige lumière": a faint zellige star lattice over the whole screen, with a soft
 * golden spotlight that glides slowly across it, like light moving over riad tiles.
 *
 * Light on the TV: the lattice is one tiny tile, painted once into a cached GPU texture; the
 * moving light is a single circle (bright tiles masked by a radial fade in one shader).
 */
private const val LIGHT_STEP_MS = 100L

@Composable
fun ZelligeLumiere(modifier: Modifier = Modifier) {
    val clock = LocalAmbientClock.current
    val density = LocalDensity.current
    // Opaque: the royal-green background and the faint lattice in ONE full-screen pass.
    val dim = remember(density) {
        ShaderBrush(ImageShader(zelligeTile(density, Mouja.GoldLight.copy(alpha = 0.07f), 0.8f, fill = Mouja.Bg), TileMode.Repeated, TileMode.Repeated))
    }
    val bright = remember(density) {
        ImageShader(zelligeTile(density, Mouja.GoldLight.copy(alpha = 0.55f), 1f), TileMode.Repeated, TileMode.Repeated)
    }
    Box(modifier) {
        // Drawn once into a GPU texture (offscreen layer) and re-used every frame: tiling
        // the pattern live costs this TV's GPU ~8 ms per frame, the cached copy almost nothing.
        Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) { drawRect(dim) }
        // The light repaints a large area, so it moves in small steps 10 times a second
        // (its edge is so soft the steps don't show) instead of on every ambient tick.
        val step = remember(clock) { derivedStateOf { clock.value / LIGHT_STEP_MS } }
        Canvas(Modifier.fillMaxSize().graphicsLayer()) {
            val t = step.value * LIGHT_STEP_MS
            val center = Offset(
                size.width * (-0.2f + 1.35f * triangle(t, 48_000)),
                size.height * (0.1f + 0.75f * triangle(t, 34_000)),
            )
            val r = 300.dp.toPx()
            val fade = android.graphics.RadialGradient(
                center.x, center.y, r,
                intArrayOf(android.graphics.Color.BLACK, 0x73000000, 0x00000000), floatArrayOf(0f, 0.4f, 1f),
                android.graphics.Shader.TileMode.CLAMP,
            )
            // A whisper of gold light where the spotlight is, merged into the same single pass.
            val whisper = android.graphics.RadialGradient(
                center.x, center.y, 260.dp.toPx(),
                intArrayOf(Mouja.Gold.copy(alpha = 0.10f).toArgb(), 0), null,
                android.graphics.Shader.TileMode.CLAMP,
            )
            val tiles = android.graphics.ComposeShader(bright, fade, android.graphics.PorterDuff.Mode.DST_IN)
            drawCircle(ShaderBrush(android.graphics.ComposeShader(tiles, whisper, android.graphics.PorterDuff.Mode.SRC_OVER)), radius = r, center = center)
        }
    }
}
