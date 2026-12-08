package app.radioreplay.ui

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Text
import app.radioreplay.data.Playable
import app.radioreplay.data.VideoChannel
import app.radioreplay.data.VideoItem
import app.radioreplay.data.VideoStatus
import coil.compose.AsyncImage
import kotlinx.coroutines.delay

// ---------------------------------------------------------------- Vidéo tab

@Composable
fun VideoTab(vm: AppViewModel, onWatch: () -> Unit, onOpenChannel: (String) -> Unit) {
    val videos by vm.videos.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.loadVideos() }
    when (val v = videos) {
        is Load.Loading -> CenterMessage("Recherche des radios en vidéo…")
        is Load.Failed -> CenterMessage("Impossible de charger les vidéos.", "Réessayer") { vm.loadVideos() }
        is Load.Ready -> {
            val live = v.value.filter { it.isLive }
            val all = v.value.flatMap { s -> s.uploads.map { s.channel to it } }
            val newest = all.sortedByDescending { it.second.publishedAt }.take(20)
            val pastLives = all.filter { it.second.isPastLive }.sortedByDescending { it.second.publishedAt }.take(16)
            val listState = rememberLazyListState()
            RowChainProvider(listState) {
            LazyColumn(state = listState, contentPadding = PaddingValues(start = 44.dp, top = 6.dp, bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    Text(
                        "Les radios en vidéo, depuis leurs chaînes YouTube officielles · direct, lives passés et émissions",
                        style = Mouja.Meta.copy(fontSize = 13.sp),
                    )
                }
                if (live.isNotEmpty()) item {
                    SectionTitle("En direct en vidéo", "مباشر بالصورة", badge = "${live.size} EN DIRECT")
                    LazyRow(Modifier.tvRow(), contentPadding = PaddingValues(top = 16.dp, bottom = 14.dp, end = 44.dp, start = 4.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        itemsIndexed(live, key = { _, s -> s.channel.channelId }) { i, s ->
                            LiveVideoCard(s, i) { vm.watch(s); onWatch() }
                        }
                    }
                }
                item {
                    SectionTitle("Les chaînes", "القنوات", badge = "${v.value.size}")
                    LazyRow(Modifier.tvRow(), contentPadding = PaddingValues(top = 14.dp, bottom = 8.dp, end = 44.dp, start = 4.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        itemsIndexed(v.value, key = { _, s -> s.channel.channelId }) { i, s ->
                            ChannelChip(s, i) { onOpenChannel(s.channel.channelId) }
                        }
                    }
                }
                if (newest.isNotEmpty()) item {
                    SectionTitle("Nouvelles vidéos", "جديد الفيديو")
                    ClipRow(newest) { ch, item -> vm.watch(ch, item); onWatch() }
                }
                if (pastLives.isNotEmpty()) item {
                    SectionTitle("Lives à revoir", "عاود شوف المباشر", badge = "${pastLives.size}")
                    ClipRow(pastLives) { ch, item -> vm.watch(ch, item); onWatch() }
                }
            }
            }
        }
    }
}

@Composable
private fun ClipRow(items: List<Pair<VideoChannel, VideoItem>>, onClick: (VideoChannel, VideoItem) -> Unit) {
    LazyRow(Modifier.tvRow(), contentPadding = PaddingValues(top = 16.dp, bottom = 14.dp, end = 44.dp, start = 4.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        itemsIndexed(items, key = { _, p -> p.second.id }) { i, (ch, item) ->
            ClipCard(ch, item, i, 236.dp) { onClick(ch, item) }
        }
    }
}

@Composable
private fun LiveVideoCard(s: VideoStatus, index: Int, onClick: () -> Unit) {
    val width = 380.dp
    Column(Modifier.width(width)) {
        FocusCard(
            onClick = onClick,
            modifier = Modifier.width(width).height(width * 9f / 16f).glowEdge(16.dp, phaseMs = index * 500, strong = true),
            radius = 16.dp, focusedScale = 1.05f, container = Mouja.Surface2,
        ) {
            Box(Modifier.fillMaxSize()) {
                AsyncImage(s.thumbnail, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Mouja.Bg.copy(alpha = 0.8f)))))
                Sheen(Modifier.fillMaxSize())
                Badge("EN DIRECT", live = true, modifier = Modifier.align(Alignment.BottomStart))
                PlayDisc(Modifier.align(Alignment.BottomEnd))
            }
        }
        CaptionRow(s.channel, s.title ?: s.channel.name, s.channel.name + " · en direct")
    }
}

@Composable
private fun ClipCard(ch: VideoChannel, item: VideoItem, index: Int, width: Dp, onClick: () -> Unit) {
    Column(Modifier.width(width)) {
        FocusCard(
            onClick = onClick,
            modifier = Modifier.width(width).height(width * 9f / 16f).glowEdge(14.dp, phaseMs = (index % 8) * 400),
            radius = 14.dp, focusedScale = 1.07f, container = Mouja.Surface2,
        ) {
            Box(Modifier.fillMaxSize()) {
                AsyncImage(item.thumbnail, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                Sheen(Modifier.fillMaxSize())
                if (item.isPastLive) Badge("LIVE PASSÉ", live = false, modifier = Modifier.align(Alignment.BottomStart))
                PlayDisc(Modifier.align(Alignment.BottomEnd))
            }
        }
        Text(
            item.title, style = Mouja.BodyStrong.copy(fontSize = 13.sp, lineHeight = 17.sp),
            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp),
        )
        Text("${ch.name} · ${ago(item.publishedAt)}", style = Mouja.Meta, maxLines = 1, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
private fun ChannelChip(s: VideoStatus, index: Int, onClick: () -> Unit) {
    Column(Modifier.width(92.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(70.dp), contentAlignment = Alignment.Center) {
            if (s.isLive) SignalRing(66.dp, phaseMs = index * 300)
            FocusCard(onClick = onClick, modifier = Modifier.size(62.dp), shape = CircleShape, focusedScale = 1.15f, container = Color.Transparent) {
                StationLogo(s.channel.name, s.channel.logo, 62.dp, lightLogo = s.channel.lightLogo)
            }
        }
        Text(s.channel.name, style = Mouja.Meta.copy(fontSize = 11.sp, color = Mouja.Cream.copy(alpha = 0.88f)), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
        Text(
            if (s.isLive) "● en direct" else "${s.uploads.size} vidéos",
            style = Mouja.Meta.copy(fontSize = 10.sp, color = if (s.isLive) Mouja.LiveRed else Mouja.Muted),
        )
    }
}

@Composable
private fun Badge(text: String, live: Boolean, modifier: Modifier = Modifier) {
    Row(
        modifier.padding(10.dp).clip(RoundedCornerShape(11.dp))
            .background(if (live) Color(0xFFC8102E) else Color.Black.copy(alpha = 0.6f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (live) { LiveDot(7.dp); Spacer(Modifier.width(6.dp)) }
        Text(text, style = Mouja.Kicker.copy(color = Color.White, fontSize = 10.sp))
    }
}

@Composable
private fun PlayDisc(modifier: Modifier = Modifier) {
    Box(modifier.padding(10.dp).size(30.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
        Glyph(MoujaIcon.PLAY, 15.dp, tint = Color.White)
    }
}

@Composable
private fun CaptionRow(ch: VideoChannel, title: String, meta: String) {
    Row(Modifier.padding(top = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        StationLogo(ch.name, ch.logo, 26.dp, lightLogo = ch.lightLogo)
        Column(Modifier.padding(start = 8.dp)) {
            Text(title, style = Mouja.BodyStrong.copy(fontSize = 13.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(meta, style = Mouja.Meta, maxLines = 1)
        }
    }
}

private fun ago(epochSeconds: Long): String {
    if (epochSeconds <= 0) return ""
    val h = (System.currentTimeMillis() / 1000 - epochSeconds) / 3600
    return when {
        h < 1 -> "il y a moins d'une heure"
        h < 24 -> "il y a $h h"
        else -> "il y a ${h / 24} j"
    }
}

// ---------------------------------------------------------------- Channel page

@Composable
fun ChannelScreen(vm: AppViewModel, channelId: String, onWatch: () -> Unit) {
    val videos by vm.videos.collectAsStateWithLifecycle()
    val s = (videos as? Load.Ready)?.value?.firstOrNull { it.channel.channelId == channelId }
    val context = LocalContext.current
    val first = remember { FocusRequester() }
    if (s == null) { CenterMessage("Chargement…"); return }

    Column(Modifier.fillMaxSize().padding(start = 44.dp, end = 44.dp, top = 24.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StationLogo(s.channel.name, s.channel.logo, 64.dp, Modifier.glowEdge(32.dp), lightLogo = s.channel.lightLogo)
            Column(Modifier.padding(start = 16.dp).weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) { Star(9.dp, Mouja.GoldLight); Text("  CHAÎNE YOUTUBE OFFICIELLE", style = Mouja.Kicker) }
                Text(s.channel.name, style = Mouja.Hero.copy(fontSize = 26.sp), modifier = Modifier.padding(top = 2.dp))
                Text("${s.uploads.size} vidéos récentes · lives passés et émissions", style = Mouja.Meta)
            }
            if (s.isLive) {
                PillButton(onClick = { vm.watch(s); onWatch() }, primary = true) { LiveDot(8.dp); ButtonLabel("Regarder le direct") }
                Spacer(Modifier.width(12.dp))
            }
            PillButton(onClick = { openChannelInYouTube(context, s.channel) }) { Glyph(MoujaIcon.ARROW, 16.dp); ButtonLabel("Plus dans YouTube") }
        }
        if (s.uploads.isEmpty()) {
            CenterMessage("Aucune vidéo trouvée pour cette chaîne.")
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                contentPadding = PaddingValues(top = 22.dp, bottom = 40.dp, start = 4.dp, end = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                itemsIndexed(s.uploads, key = { _, v -> v.id }) { i, item ->
                    Box(if (i == 0) Modifier.focusRequester(first) else Modifier) {
                        ClipCard(s.channel, item, i, 196.dp) { vm.watch(s.channel, item); onWatch() }
                    }
                }
            }
        }
    }
    LaunchedEffect(s.uploads.isNotEmpty()) { delay(150); runCatching { first.requestFocus() } }
}

private fun openChannelInYouTube(context: Context, ch: VideoChannel) =
    launchYouTube(context, Uri.parse("https://www.youtube.com/channel/${ch.channelId}/videos"))

/** Opens the TV's YouTube app (or any app that handles YouTube links). */
private fun launchYouTube(context: Context, uri: Uri) {
    val tv = Intent(Intent.ACTION_VIEW, uri).setPackage("com.google.android.youtube.tv").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(tv)
    } catch (_: ActivityNotFoundException) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}
