package app.radioreplay.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Text
import app.radioreplay.data.ProgressStore

@Composable
fun ShowScreen(vm: AppViewModel, stationId: String, showId: String, onOpenPlayer: () -> Unit) {
    val all by vm.episodes.collectAsStateWithLifecycle()
    val progress by vm.progress.collectAsStateWithLifecycle()
    val np by vm.nowPlaying.collectAsStateWithLifecycle()
    val shows by vm.shows.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val state = all[vm.episodeKey(stationId, showId)] ?: EpisodeListState()
    val show = (shows[stationId] as? Load.Ready)?.value?.firstOrNull { it.id == showId } ?: state.show
    val station = vm.station(stationId)
    val favKey = "show:$stationId/$showId"

    LaunchedEffect(stationId, showId) { if (state.episodes.isEmpty()) vm.loadMoreEpisodes(stationId, showId) }

    Row(Modifier.fillMaxSize().padding(horizontal = 44.dp, vertical = 24.dp)) {
        Column(Modifier.width(300.dp).fillMaxHeight()) {
            Wordmark(22)
            Spacer(Modifier.height(18.dp))
            val wide = show?.coverUrl?.takeIf { it != show.imageUrl }
            Box(
                Modifier.fillMaxWidth().aspectRatio(if (wide != null) 3.9f else 1.35f).glowEdge(14.dp, strong = true),
            ) {
                Cover(wide ?: show?.imageUrl, Modifier.fillMaxSize(), radius = 14.dp)
                Sheen(Modifier.fillMaxSize())
            }
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Star(9.dp, Mouja.GoldLight)
                Text("  ${station.name.uppercase()}", style = Mouja.Kicker)
            }
            Text(show?.name.orEmpty(), style = Mouja.Hero.copy(fontSize = 26.sp, lineHeight = 29.sp), modifier = Modifier.padding(top = 6.dp))
            show?.host?.let { Text(it, style = Mouja.BodyStrong.copy(color = Mouja.GoldLight), modifier = Modifier.padding(top = 4.dp)) }
            Text(
                show?.description.orEmpty(),
                style = Mouja.Body.copy(color = Mouja.Muted, fontSize = 13.sp),
                maxLines = 5, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 10.dp),
            )
            Spacer(Modifier.weight(1f))
            PillButton(onClick = { vm.toggleFavorite(favKey) }) {
                Glyph(if (favKey in favorites) MoujaIcon.HEART else MoujaIcon.HEART_OUTLINE)
                ButtonLabel(if (favKey in favorites) "Dans vos favoris" else "Ajouter aux favoris")
            }
        }
        Spacer(Modifier.width(36.dp))
        Column(Modifier.weight(1f).fillMaxHeight()) {
            SectionTitle("Replays", "إعادة الاستماع")
            Spacer(Modifier.height(10.dp))
            when {
                state.episodes.isEmpty() && state.error != null ->
                    CenterMessage("Impossible de charger les replays.", "Réessayer") { vm.retryEpisodes(stationId, showId) }
                state.episodes.isEmpty() && (state.loading || state.hasMore) -> CenterMessage("Chargement…")
                state.episodes.isEmpty() -> CenterMessage("Aucun replay pour cette émission.")
                else -> EpisodeList(vm, stationId, showId, show?.name.orEmpty(), state, progress, np, onOpenPlayer)
            }
        }
    }
}

@Composable
private fun EpisodeList(
    vm: AppViewModel,
    stationId: String,
    showId: String,
    showName: String,
    state: EpisodeListState,
    progress: Map<String, ProgressStore.Progress>,
    np: NowPlaying?,
    onOpenPlayer: () -> Unit,
) {
    val listState = rememberLazyListState()
    val first = remember { FocusRequester() }
    var focusedOnce by rememberSaveable(showId) { mutableStateOf(false) }

    val nearEnd by remember {
        derivedStateOf {
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            last >= listState.layoutInfo.totalItemsCount - 4
        }
    }
    LaunchedEffect(nearEnd, state.episodes.size) {
        if (nearEnd && state.hasMore && !state.loading) vm.loadMoreEpisodes(stationId, showId)
    }

    LazyColumn(
        state = listState,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 28.dp, start = 8.dp, end = 8.dp),
    ) {
        itemsIndexed(state.episodes, key = { _, e -> e.id }) { i, ep ->
            val p = progress[ep.id]
            val isCurrent = np?.id == ep.id
            FocusCard(
                onClick = { vm.play(stationId, ep, showName); onOpenPlayer() },
                modifier = Modifier.fillMaxWidth().then(if (i == 0) Modifier.focusRequester(first) else Modifier),
                focusedScale = 1.02f,
            ) {
                Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Cover(ep.imageUrl, Modifier.size(58.dp).glowEdge(10.dp, phaseMs = (i % 6) * 500), radius = 10.dp)
                    Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                        Text(ep.subtitle.ifBlank { ep.title }, style = Mouja.BodyStrong.copy(fontSize = 15.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(formatDate(ep.publishedAt), style = Mouja.Meta, modifier = Modifier.padding(top = 3.dp))
                        if (p != null && !p.finished && p.fraction > 0.01f) {
                            ProgressBar(p.fraction, Modifier.padding(top = 7.dp).width(220.dp), height = 3.dp)
                        }
                    }
                    when {
                        isCurrent && np?.isPlaying == true -> Equalizer()
                        p?.finished == true -> Row(verticalAlignment = Alignment.CenterVertically) {
                            Glyph(MoujaIcon.CHECK, 14.dp, tint = Mouja.Muted)
                            Text(" Écouté", style = Mouja.Meta)
                        }
                        p != null && p.positionMs > 0 -> Text("Reprendre · ${formatTime(p.positionMs)}", style = Mouja.BodyStrong.copy(color = Mouja.GoldLight))
                    }
                }
            }
        }
        if (state.loading) {
            item { Text("Chargement…", style = Mouja.Meta, modifier = Modifier.padding(16.dp)) }
        } else if (state.error != null) {
            item { PillButton(onClick = { vm.retryEpisodes(stationId, showId) }) { ButtonLabel("Réessayer") } }
        }
    }

    LaunchedEffect(state.episodes.isNotEmpty()) {
        if (!focusedOnce && state.episodes.isNotEmpty()) {
            runCatching { first.requestFocus() }
            focusedOnce = true
        }
    }
}
