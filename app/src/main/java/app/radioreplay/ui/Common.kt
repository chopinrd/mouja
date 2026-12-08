package app.radioreplay.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.TransformOrigin
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.PI
import kotlin.math.cos
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Glow
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val dateFormat = SimpleDateFormat("EEEE d MMMM", Locale.FRENCH)
private val dateFormatYear = SimpleDateFormat("EEEE d MMMM yyyy", Locale.FRENCH)

fun formatDate(epochSeconds: Long): String {
    if (epochSeconds <= 0) return ""
    val date = Date(epochSeconds * 1000)
    val year = Calendar.getInstance().apply { time = date }.get(Calendar.YEAR)
    val fmt = if (year == Calendar.getInstance().get(Calendar.YEAR)) dateFormat else dateFormatYear
    return fmt.format(date).replaceFirstChar { it.uppercase() }
}

fun formatTime(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

// ---------------------------------------------------------------- Brand

@Composable
fun Star(size: Dp, color: Color = Mouja.Gold, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        drawPath(starPath(this.size.width / 2, this.size.height / 2, this.size.minDimension / 2), color)
    }
}

/** "mouja" + gold star, with the slogan small underneath. */
@Composable
fun Wordmark(fontSize: Int = 28) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "mouja",
                style = Mouja.Hero.copy(fontSize = fontSize.sp, lineHeight = fontSize.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-1).sp),
            )
            Star(size = (fontSize * 0.5f).dp, modifier = Modifier.padding(start = 3.dp, top = (fontSize * 0.3f).dp))
        }
        Text(Mouja.SLOGAN, style = Mouja.SloganStyle, modifier = Modifier.padding(top = 2.dp))
    }
}

/** Section title: gold star, French title, Darija title. */
@Composable
fun SectionTitle(fr: String, ar: String? = null, badge: String? = null, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Star(10.dp)
        Text("  $fr", style = Mouja.Section)
        if (ar != null) Text("  ·  $ar", style = Mouja.ArabicMeta)
        if (badge != null) {
            Box(
                Modifier.padding(start = 10.dp).clip(RoundedCornerShape(8.dp)).background(Mouja.Surface2)
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) { Text(badge, style = Mouja.Kicker.copy(letterSpacing = 1.sp)) }
        }
    }
}

// ---------------------------------------------------------------- Motion

/*
 * Performance: every ambient animation (glow, float, sheen, equalizer, rings, background)
 * reads ONE shared clock that ticks ~30 times a second and stops while the screen is hidden.
 * Animations only change layer properties (alpha, translation, scale) wherever possible, so
 * the TV re-uses what it already drew instead of re-drawing covers every frame.
 */
val LocalAmbientClock = staticCompositionLocalOf<State<Long>> { mutableLongStateOf(0L) }

private const val AMBIENT_FRAME_MS = 40L // + wait for next vsync ≈ 20 fps: smooth enough for slow ambient motion

/** Ambient motion holds still while the remote is in use, so focus moves get the whole GPU. */
private const val PAUSE_AFTER_KEY_MS = 1_200L

object RemoteActivity {
    @Volatile var lastKeyAt = 0L
    fun onKey() { lastKeyAt = android.os.SystemClock.uptimeMillis() }
    fun busy() = android.os.SystemClock.uptimeMillis() - lastKeyAt < PAUSE_AFTER_KEY_MS
}

@Composable
fun AmbientClock(content: @Composable () -> Unit) {
    val clock = remember { mutableLongStateOf(0L) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var origin = -1L
            while (true) {
                val now = withFrameMillis { it }
                if (origin < 0 || RemoteActivity.busy()) {
                    // (Re)anchor so the animations continue from where they stopped, no jump.
                    origin = now - clock.longValue
                } else {
                    clock.longValue = now - origin
                }
                delay(AMBIENT_FRAME_MS)
            }
        }
    }
    CompositionLocalProvider(LocalAmbientClock provides clock, content = content)
}

/** Smooth 0 → 1 → 0 wave over [periodMs]. */
fun wave(t: Long, periodMs: Int, phaseMs: Int = 0): Float {
    val x = ((t + phaseMs) % periodMs).toFloat() / periodMs
    return 0.5f - 0.5f * cos(2f * PI.toFloat() * x)
}

/** Linear 0 → 1 → 0 triangle over [periodMs]. */
fun triangle(t: Long, periodMs: Int, phaseMs: Int = 0): Float {
    val x = ((t + phaseMs) % periodMs).toFloat() / periodMs
    return if (x < 0.5f) x * 2f else 2f - x * 2f
}

/** 0 → 1 then restart, over [periodMs]. */
fun ramp(t: Long, periodMs: Int, phaseMs: Int = 0): Float = ((t + phaseMs) % periodMs).toFloat() / periodMs

/** Pulsing golden glow around a shape: the "glowing edges" of every cover. */
fun Modifier.glowEdge(radius: Dp, phaseMs: Int = 0, strong: Boolean = false): Modifier = composed {
    val clock = LocalAmbientClock.current
    // The glow sits in its own small layer and the cover in another, so a pulse only
    // re-draws a few gold strokes, never the picture.
    graphicsLayer().drawWithCache {
        val r = radius.toPx()
        // Fewer, wider halo strokes: same soft glow, about half the GPU work.
        val layers = if (strong) 4 else 3
        val spread = (if (strong) 5.6f else 3.7f).dp.toPx()
        val stroke = Stroke(width = spread * 1.5f)
        val edge = Stroke(width = 1.5.dp.toPx())
        val period = if (strong) 6800 else 6000
        onDrawBehind {
        val pulse = wave(clock.value, period, phaseMs)
        for (i in layers downTo 1) {
            val grow = i * spread * (0.6f + 0.6f * pulse)
            val a = (if (strong) 0.2f else 0.15f) * (1f - i / (layers + 1f)) * (0.55f + 0.45f * pulse)
            drawRoundRect(
                color = Mouja.Gold.copy(alpha = a),
                topLeft = Offset(-grow, -grow),
                size = Size(size.width + 2 * grow, size.height + 2 * grow),
                cornerRadius = CornerRadius(r + grow),
                style = stroke,
            )
        }
        drawRoundRect(
            color = (if (pulse > 0.5f) Mouja.GoldLight else Mouja.Gold).copy(alpha = 0.75f + 0.25f * pulse),
            cornerRadius = CornerRadius(r),
            style = edge,
        )
        }
    }.graphicsLayer()
}

/** Gentle up-and-down float, each cover on its own rhythm. */
fun Modifier.floating(phaseMs: Int = 0, amplitude: Dp = 4.dp): Modifier = composed {
    val clock = LocalAmbientClock.current
    graphicsLayer { translationY = -amplitude.toPx() * wave(clock.value, 4600, phaseMs) }
}

/** Dancing equalizer bars. */
@Composable
fun Equalizer(color: Color = Mouja.Gold, height: Dp = 14.dp, bars: Int = 4) {
    val clock = LocalAmbientClock.current
    Row(Modifier.height(height), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
        repeat(bars) { i ->
            Box(
                Modifier.width(4.dp).fillMaxHeight()
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(0.5f, 1f)
                        scaleY = 0.25f + 0.75f * triangle(clock.value, 2 * (420 + i * 90), i * 150)
                    }
                    .clip(RoundedCornerShape(2.dp)).background(color)
            )
        }
    }
}

@Composable
fun LiveDot(size: Dp = 9.dp) {
    val clock = LocalAmbientClock.current
    Box(Modifier.size(size).graphicsLayer { alpha = 1f - 0.65f * triangle(clock.value, 1400) }.clip(CircleShape).background(Mouja.LiveRed))
}

/** A ring that keeps expanding outward like a broadcast signal. */
@Composable
fun SignalRing(size: Dp, phaseMs: Int = 0) {
    val clock = LocalAmbientClock.current
    Canvas(
        Modifier.size(size).graphicsLayer {
            val p = ramp(clock.value, 1800, phaseMs)
            val s = 1f + 0.32f * p
            scaleX = s; scaleY = s
            alpha = 0.85f * (1f - p)
        }
    ) {
        drawCircle(color = Mouja.Gold, radius = this.size.minDimension / 2, style = Stroke(2.dp.toPx()))
    }
}

/** A soft band of light that sweeps across a cover every few seconds. */
@Composable
fun Sheen(modifier: Modifier = Modifier) {
    val clock = LocalAmbientClock.current
    Box(modifier.clipToBounds()) {
        Box(
            Modifier.fillMaxHeight().fillMaxWidth(SHEEN_BAND)
                .graphicsLayer {
                    val p = -0.4f + 2.2f * FastOutSlowInEasing.transform(ramp(clock.value, 4800))
                    alpha = if (p > 1.2f) 0f else 1f // pause between sweeps
                    translationX = size.width / SHEEN_BAND * p - size.width / 2
                    rotationZ = 18f
                    scaleY = 1.6f
                }
                .background(Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.18f), Color.Transparent)))
        )
    }
}

private const val SHEEN_BAND = 0.32f

// ---------------------------------------------------------------- Row navigation

/**
 * Up / Down on the remote jump straight to the row above / below.
 *
 * Without this, Compose guesses by geometry, and because the focused cover is scaled up and
 * covers float, a neighbour in the same row can look "lower" — so Down slid sideways first.
 * Each row also remembers which item was selected when you come back to it.
 */
class RowChain(val list: LazyListState?) {
    internal class Entry { val requester = FocusRequester(); var top = 0f }
    internal val rows = mutableListOf<Entry>()

    internal fun move(from: Entry, down: Boolean, scope: CoroutineScope, retry: Boolean = true): Boolean {
        val target = rows.filter { it !== from && if (down) it.top > from.top + 1f else it.top < from.top - 1f }
            .let { c -> if (down) c.minByOrNull { it.top } else c.maxByOrNull { it.top } }
        if (target != null) return runCatching { target.requester.requestFocus() }.isSuccess
        // The next row is not on screen yet: scroll a little so it gets built, then jump.
        if (down && retry && list != null && list.canScrollForward) {
            scope.launch {
                list.scrollBy(260f * scrollDensity)
                withFrameMillis { }
                move(from, down = true, scope = scope, retry = false)
            }
            return true
        }
        return false
    }

    internal var scrollDensity = 2f
}

val LocalRowChain = staticCompositionLocalOf<RowChain?> { null }

@Composable
fun RowChainProvider(list: LazyListState?, content: @Composable () -> Unit) {
    val density = LocalDensity.current.density
    val chain = remember(list) { RowChain(list) }
    chain.scrollDensity = density
    CompositionLocalProvider(LocalRowChain provides chain, content = content)
}

/** Put on each horizontal row (LazyRow, button row) of a vertical screen. */
@OptIn(ExperimentalComposeUiApi::class)
fun Modifier.tvRow(): Modifier = composed {
    val chain = LocalRowChain.current ?: return@composed this
    val entry = remember { RowChain.Entry() }
    val scope = rememberCoroutineScope()
    DisposableEffect(chain) {
        chain.rows += entry
        onDispose { chain.rows -= entry }
    }
    onGloballyPositioned { entry.top = it.positionInRoot().y }
        .onPreviewKeyEvent { e ->
            if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            when (e.key) {
                Key.DirectionDown -> chain.move(entry, down = true, scope = scope)
                Key.DirectionUp -> chain.move(entry, down = false, scope = scope)
                else -> false
            }
        }
        .focusRequester(entry.requester)
        .focusRestorer()
}

// ---------------------------------------------------------------- Pictures

/** A picture shown whole (never cropped) on a dark tile. */
@Composable
fun Cover(url: String?, modifier: Modifier = Modifier, radius: Dp = 12.dp, background: Color = Mouja.Surface2) {
    Box(modifier.clip(RoundedCornerShape(radius)).background(background)) {
        if (url != null) {
            AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
        }
    }
}

/** Station logo on a white disc, or a gold monogram when the station has no logo. */
@Composable
fun StationLogo(name: String, logoUrl: String?, size: Dp, modifier: Modifier = Modifier, lightLogo: Boolean = false) {
    Box(
        modifier.size(size).clip(CircleShape)
            .background(if (logoUrl != null && !lightLogo) Color.White else Mouja.Surface2),
        contentAlignment = Alignment.Center,
    ) {
        if (logoUrl != null) {
            AsyncImage(
                model = logoUrl, contentDescription = name, contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding(size * 0.12f),
            )
        } else {
            Star(size * 0.62f, Mouja.Emerald.copy(alpha = 0.55f))
            Text(monogram(name), style = Mouja.Title.copy(fontSize = (size.value * 0.3f).sp, color = Mouja.GoldLight, fontWeight = FontWeight.ExtraBold))
        }
    }
}

fun monogram(name: String): String {
    val words = name.replace(Regex("(?i)^radio\\s+"), "").split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotBlank() }
    return when {
        words.isEmpty() -> "?"
        words.size == 1 -> words[0].take(2).uppercase()
        else -> (words[0].take(1) + words[1].take(1)).uppercase()
    }
}

@Composable
fun ProgressBar(fraction: Float, modifier: Modifier = Modifier, height: Dp = 4.dp, color: Color = Mouja.Gold) {
    Box(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(height)).background(Mouja.Line)) {
        Box(
            Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(height).clip(RoundedCornerShape(height))
                .background(Brush.horizontalGradient(listOf(color.copy(alpha = 0.8f), color)))
        )
    }
}

// ---------------------------------------------------------------- Focusable surfaces

/** A focusable card: gold edge and glow when the remote selects it. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun FocusCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    radius: Dp = 14.dp,
    focusedScale: Float = 1.05f,
    shape: Shape = RoundedCornerShape(radius),
    container: Color = Mouja.Surface.copy(alpha = 0.88f),
    content: @Composable BoxScope.() -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = ClickableSurfaceDefaults.shape(shape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = container, contentColor = Mouja.Cream,
            focusedContainerColor = Mouja.Surface2, focusedContentColor = Mouja.Cream,
            pressedContainerColor = Mouja.Surface2, pressedContentColor = Mouja.Cream,
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(1.dp, Mouja.Line), shape = shape),
            focusedBorder = Border(BorderStroke(2.dp, Mouja.GoldLight), shape = shape),
        ),
        glow = ClickableSurfaceDefaults.glow(focusedGlow = Glow(elevationColor = Mouja.Gold, elevation = 14.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = focusedScale),
        content = content,
    )
}

/** Rounded pill: gold when focused. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun PillButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    compact: Boolean = false,
    content: @Composable () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = ClickableSurfaceDefaults.shape(CircleShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (primary) Mouja.Gold else Mouja.Surface.copy(alpha = 0.9f),
            contentColor = if (primary) Mouja.Bg else Mouja.Cream,
            focusedContainerColor = if (primary) Mouja.GoldLight else Mouja.Cream,
            focusedContentColor = Mouja.Bg,
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(1.dp, if (primary) Mouja.Gold else Mouja.Line), shape = CircleShape),
            focusedBorder = Border(BorderStroke(2.dp, Mouja.GoldLight), inset = (-3).dp, shape = CircleShape),
        ),
        glow = ClickableSurfaceDefaults.glow(focusedGlow = Glow(elevationColor = Mouja.Gold, elevation = 16.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f),
    ) {
        Row(
            Modifier.padding(horizontal = if (compact) 14.dp else 22.dp, vertical = if (compact) 8.dp else 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 7.dp else 9.dp),
        ) { content() }
    }
}

@Composable
fun ButtonLabel(text: String) {
    Text(text, style = Mouja.BodyStrong.copy(color = Color.Unspecified, fontSize = 15.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
fun CenterMessage(text: String, actionLabel: String? = null, onAction: () -> Unit = {}) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text, style = Mouja.Title)
        if (actionLabel != null) {
            PillButton(onClick = onAction, modifier = Modifier.padding(top = 18.dp)) { ButtonLabel(actionLabel) }
        }
    }
}
