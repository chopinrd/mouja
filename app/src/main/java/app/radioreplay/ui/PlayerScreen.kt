package app.radioreplay.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Glow
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import app.radioreplay.playback.PlaybackService
import coil.compose.AsyncImage

@Composable
fun PlayerScreen(vm: AppViewModel) {
    val np by vm.nowPlaying.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val playFocus = remember { FocusRequester() }

    val cur = np
    if (cur == null) {
        CenterMessage("Préparation de la lecture…")
        return
    }
    val liveId = if (cur.isLive) cur.id.removePrefix(AppViewModel.LIVE_PREFIX) else null

    Box(Modifier.fillMaxSize()) {
        if (cur.imageUrl != null && !cur.isLive) {
            AsyncImage(
                model = cur.imageUrl, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().blur(70.dp).alpha(0.28f),
            )
        }
        Box(Modifier.fillMaxSize().background(Mouja.Bg.copy(alpha = 0.55f)))

        Row(Modifier.fillMaxSize().padding(horizontal = 70.dp), verticalAlignment = Alignment.CenterVertically) {
            // Artwork: the whole cover with glowing edges, or the station logo with broadcast rings.
            if (cur.isLive) {
                Box(Modifier.size(320.dp), contentAlignment = Alignment.Center) {
                    SignalRing(250.dp, 0); SignalRing(250.dp, 600); SignalRing(250.dp, 1200)
                    val light = cur.imageUrl?.let { "yabiladi" in it || "atlanticradio" in it } == true
                    StationLogo(cur.title, cur.imageUrl, 240.dp, Modifier.glowEdge(120.dp, strong = true), lightLogo = light)
                }
            } else {
                Box(Modifier.size(300.dp).glowEdge(20.dp, strong = true)) {
                    Cover(cur.imageUrl, Modifier.fillMaxSize(), radius = 20.dp)
                    Sheen(Modifier.fillMaxSize().clip(RoundedCornerShape(20.dp)))
                    Box(
                        Modifier.align(Alignment.BottomEnd).offset(14.dp, 14.dp).size(62.dp).clip(CircleShape).background(Mouja.Bg),
                        contentAlignment = Alignment.Center,
                    ) { Star(30.dp) }
                }
            }
            Spacer(Modifier.width(60.dp))

            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (cur.isLive) {
                        LiveDot(); Text("  EN DIRECT", style = Mouja.Kicker.copy(color = Mouja.LiveRed))
                    } else {
                        Star(10.dp, Mouja.GoldLight); Text("  ${cur.subtitle.uppercase()}", style = Mouja.Kicker)
                    }
                    if (cur.isPlaying) { Spacer(Modifier.width(14.dp)); Equalizer(height = 13.dp) }
                }
                Text(
                    cur.title, style = Mouja.Hero.copy(fontSize = 34.sp, lineHeight = 39.sp),
                    maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 10.dp),
                )
                if (cur.description.isNotBlank()) {
                    Text(cur.description, style = Mouja.Meta.copy(fontSize = 14.sp), modifier = Modifier.padding(top = 8.dp))
                }
                cur.error?.let { Text(it, style = Mouja.BodyStrong.copy(color = Mouja.LiveRed), modifier = Modifier.padding(top = 12.dp)) }
                Spacer(Modifier.height(30.dp))

                if (cur.isLive) {
                    Text(
                        if (cur.isBuffering) "Connexion au direct…" else if (cur.isPlaying) "Vous écoutez le direct." else "En pause.",
                        style = Mouja.Body.copy(color = Mouja.Muted),
                    )
                } else {
                    Scrubber(if (cur.durationMs > 0) cur.positionMs.toFloat() / cur.durationMs else 0f)
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                        Text(formatTime(cur.positionMs), style = Mouja.Meta.copy(fontSize = 14.sp), modifier = Modifier.weight(1f))
                        Text(
                            when {
                                cur.isBuffering -> "Chargement…"
                                cur.durationMs > 0 -> "−" + formatTime(cur.durationMs - cur.positionMs)
                                else -> ""
                            },
                            style = Mouja.Meta.copy(fontSize = 14.sp),
                        )
                    }
                }
                Spacer(Modifier.height(28.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
                    val step = PlaybackService.SEEK_MS
                    if (!cur.isLive) {
                        RoundButton("−5m", onClick = { vm.seekBy(-5 * 60_000) })
                        RoundButton("−30", onClick = { vm.seekBy(-step) })
                    }
                    RoundButton(
                        label = "",
                        icon = if (cur.isPlaying) MoujaIcon.PAUSE else MoujaIcon.PLAY,
                        onClick = vm::togglePlay, size = 86.dp, primary = true,
                        modifier = Modifier.focusRequester(playFocus),
                    )
                    if (!cur.isLive) {
                        RoundButton("+30", onClick = { vm.seekBy(step) })
                        RoundButton("+5m", onClick = { vm.seekBy(5 * 60_000) })
                    } else if (liveId != null) {
                        val fav = "live:$liveId" in favorites
                        PillButton(onClick = { vm.toggleFavorite("live:$liveId") }) {
                            Glyph(if (fav) MoujaIcon.HEART else MoujaIcon.HEART_OUTLINE)
                            ButtonLabel(if (fav) "Dans vos favoris" else "Favoris")
                        }
                    }
                }
                Spacer(Modifier.height(22.dp))
                Text("OK pour pause · Retour pour revenir · la lecture continue en arrière-plan", style = Mouja.Meta)
            }
        }
    }

    LaunchedEffect(Unit) { runCatching { playFocus.requestFocus() } }
}

@Composable
private fun Scrubber(fraction: Float) {
    val f = fraction.coerceIn(0f, 1f)
    BoxWithConstraints(Modifier.fillMaxWidth().height(18.dp), contentAlignment = Alignment.CenterStart) {
        ProgressBar(f, height = 6.dp)
        Box(
            Modifier.offset(x = maxWidth * f - 9.dp).size(18.dp).glowEdge(9.dp).clip(CircleShape).background(Mouja.GoldLight)
        )
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun RoundButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 60.dp,
    primary: Boolean = false,
    icon: MoujaIcon? = null,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.size(size),
        shape = ClickableSurfaceDefaults.shape(CircleShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (primary) Mouja.Gold else Mouja.Surface.copy(alpha = 0.9f),
            contentColor = if (primary) Mouja.Bg else Mouja.Cream,
            focusedContainerColor = if (primary) Mouja.GoldLight else Mouja.Cream,
            focusedContentColor = Mouja.Bg,
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(1.dp, if (primary) Mouja.Gold else Mouja.Line), shape = CircleShape),
            focusedBorder = Border(BorderStroke(3.dp, Mouja.GoldLight), inset = (-5).dp, shape = CircleShape),
        ),
        glow = ClickableSurfaceDefaults.glow(focusedGlow = Glow(Mouja.Gold, 20.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.08f),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (icon != null) {
                Glyph(icon, size * 0.46f)
            } else {
                Text(label, style = Mouja.BodyStrong.copy(color = Color.Unspecified, fontSize = if (primary) 28.sp else 14.sp, fontWeight = FontWeight.Bold))
            }
        }
    }
}
