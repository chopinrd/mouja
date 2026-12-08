package app.radioreplay.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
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
import app.radioreplay.data.Category
import app.radioreplay.data.LiveStation
import app.radioreplay.data.RecentEpisode
import app.radioreplay.data.Show
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class Tab(val label: String) { HOME("Accueil"), LIVE("Direct"), VIDEO("Vidéo"), REPLAYS("Replays"), FAVORITES("Favoris") }

/** A show plus the replay station it belongs to. */
data class ShowRef(val stationId: String, val show: Show)

@Composable
fun HomeScreen(
    vm: AppViewModel,
    onOpenShow: (stationId: String, showId: String) -> Unit,
    onOpenPlayer: () -> Unit,
    onOpenSearch: () -> Unit,
    onWatch: () -> Unit,
    onOpenChannel: (String) -> Unit,
) {
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    val np by vm.nowPlaying.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize()) {
        TopBar(tab, onTab = { tab = it }, np = np, onOpenPlayer = onOpenPlayer, onOpenSearch = onOpenSearch)
        Box(Modifier.weight(1f)) {
            when (tab) {
                Tab.HOME -> HomeTab(vm, onOpenShow, onOpenPlayer, onSeeAllLive = { tab = Tab.LIVE })
                Tab.LIVE -> LiveTab(vm, onOpenPlayer)
                Tab.VIDEO -> VideoTab(vm, onWatch, onOpenChannel)
                Tab.REPLAYS -> ReplaysTab(vm, onOpenShow)
                Tab.FAVORITES -> FavoritesTab(vm, onOpenShow, onOpenPlayer)
            }
        }
    }
}

// ---------------------------------------------------------------- Top bar

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun TopBar(tab: Tab, onTab: (Tab) -> Unit, np: NowPlaying?, onOpenPlayer: () -> Unit, onOpenSearch: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 44.dp, end = 44.dp, top = 16.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Wordmark(26)
        Spacer(Modifier.width(30.dp))
        Tab.entries.forEach { t ->
            val selected = t == tab
            Surface(
                onClick = { onTab(t) },
                modifier = Modifier.padding(end = 6.dp),
                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(18.dp)),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = Color.Transparent,
                    contentColor = if (selected) Mouja.Cream else Mouja.Muted,
                    focusedContainerColor = Mouja.Gold,
                    focusedContentColor = Mouja.Bg,
                ),
                glow = ClickableSurfaceDefaults.glow(focusedGlow = Glow(Mouja.Gold, 12.dp)),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f),
            ) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (t == Tab.LIVE) { LiveDot(7.dp); Spacer(Modifier.width(6.dp)) }
                        if (t == Tab.VIDEO) { Glyph(MoujaIcon.PLAY, 16.dp); Spacer(Modifier.width(4.dp)) }
                        Text(t.label, style = Mouja.BodyStrong.copy(color = Color.Unspecified, fontSize = 15.sp))
                    }
                    Box(
                        Modifier.padding(top = 4.dp).width(22.dp).height(2.dp).clip(RoundedCornerShape(1.dp))
                            .background(if (selected) Mouja.Gold else Color.Transparent)
                    )
                }
            }
        }
        Spacer(Modifier.weight(1f))
        if (np != null) {
            // Compact, so the clock always has room.
            PillButton(onClick = onOpenPlayer, compact = true) {
                if (np.isPlaying) Equalizer(height = 11.dp) else Glyph(MoujaIcon.PAUSE, 14.dp)
                Text(np.title, style = Mouja.BodyStrong.copy(color = Color.Unspecified, fontSize = 13.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 120.dp))
            }
            Spacer(Modifier.width(10.dp))
        }
        // With the "now playing" pill showing there is no room for the label: magnifier only.
        PillButton(onClick = onOpenSearch, compact = np != null) { Glyph(MoujaIcon.SEARCH); if (np == null) ButtonLabel("Rechercher") }
        Spacer(Modifier.width(14.dp))
        Clock()
    }
}

@Composable
fun Clock() {
    val fmt = remember { SimpleDateFormat("HH:mm", Locale.FRENCH) }
    var now by remember { mutableStateOf(fmt.format(Date())) }
    LaunchedEffect(Unit) { while (true) { now = fmt.format(Date()); delay(15_000) } }
    Text(now, style = Mouja.Meta.copy(fontSize = 14.sp), maxLines = 1, softWrap = false)
}

// ---------------------------------------------------------------- Accueil

@Composable
private fun HomeTab(
    vm: AppViewModel,
    onOpenShow: (String, String) -> Unit,
    onOpenPlayer: () -> Unit,
    onSeeAllLive: () -> Unit,
) {
    val recent by vm.recent.collectAsStateWithLifecycle()
    val progress by vm.progress.collectAsStateWithLifecycle()
    val latest by vm.latest.collectAsStateWithLifecycle()
    val showsMap by vm.shows.collectAsStateWithLifecycle()
    val live by vm.live.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()

    val inProgress = recent.filter { r -> progress[r.id]?.let { !it.finished && it.positionMs > 0 } == true }
    // Hero: what you were listening to, else the newest Radio 2M episode (it has wide covers), else any.
    val newest = (latest["radio2m"].orEmpty() + latest.values.flatten())
        .map { RecentEpisode.from(stationOf(latest, it.episode.id), it.episode, it.showName) }
    val hero = inProgress.firstOrNull() ?: newest.firstOrNull()
    val heroShow = hero?.let { h -> (showsMap[h.stationId] as? Load.Ready)?.value?.firstOrNull { it.id == h.showId } }
    val allShows = mixShows(vm, showsMap)
    val heroFocus = remember { FocusRequester() }
    val listState = rememberLazyListState()

    RowChainProvider(listState) {
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(start = 44.dp, end = 0.dp, top = 6.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item {
            if (hero != null) {
                Hero(
                    ep = hero,
                    show = heroShow,
                    isResume = hero in inProgress,
                    stationName = vm.station(hero.stationId).name,
                    fraction = progress[hero.id]?.fraction ?: 0f,
                    isFavorite = "show:${hero.stationId}/${hero.showId}" in favorites,
                    playFocus = heroFocus,
                    onPlay = { vm.playRecent(hero); onOpenPlayer() },
                    onFavorite = { if (hero.showId.isNotBlank()) vm.toggleFavorite("show:${hero.stationId}/${hero.showId}") },
                )
            } else {
                Box(Modifier.height(190.dp).fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                    Text("Chargement des replays…", style = Mouja.Title)
                }
            }
        }
        if (inProgress.isNotEmpty()) {
            item {
                SectionTitle("Continuer l'écoute", "كمّل السمع")
                LazyRow(
                    modifier = Modifier.tvRow(),
                    contentPadding = PaddingValues(top = 12.dp, bottom = 12.dp, end = 44.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    itemsIndexed(inProgress.take(10), key = { _, r -> r.id }) { i, r ->
                        ResumeCard(r, vm.station(r.stationId).name, progress[r.id]?.fraction ?: 0f, i) {
                            vm.playRecent(r); onOpenPlayer()
                        }
                    }
                }
            }
        }
        item {
            SectionTitle("Les émissions", "البرامج")
            PosterRow(allShows, onOpenShow)
        }
        item {
            val stations = (live as? Load.Ready)?.value.orEmpty()
            SectionTitle("En direct", "مباشر", badge = if (stations.isNotEmpty()) "${stations.size} RADIOS" else null)
            when (live) {
                is Load.Ready -> LiveRow(stations.take(16), vm, onOpenPlayer, trailing = { SeeAllCard(onSeeAllLive) })
                is Load.Failed -> Text("Radios indisponibles pour le moment.", style = Mouja.Meta, modifier = Modifier.padding(top = 10.dp))
                Load.Loading -> Text("Chargement des radios…", style = Mouja.Meta, modifier = Modifier.padding(top = 10.dp))
            }
        }
    }
    }

    LaunchedEffect(hero != null) {
        if (hero != null) { delay(150); runCatching { heroFocus.requestFocus() } }
    }
}

private fun stationOf(latest: Map<String, List<app.radioreplay.data.LatestEpisode>>, episodeId: String): String =
    latest.entries.firstOrNull { (_, list) -> list.any { it.episode.id == episodeId } }?.key ?: "radio2m"

/** Shows of all replay stations, interleaved so every station appears early in the row. */
private fun mixShows(vm: AppViewModel, showsMap: Map<String, Load<List<Show>>>): List<ShowRef> {
    val lists = vm.stations.map { st -> (showsMap[st.id] as? Load.Ready)?.value.orEmpty().map { ShowRef(st.id, it) } }
    val out = mutableListOf<ShowRef>()
    var i = 0
    while (lists.any { i < it.size }) {
        lists.forEach { if (i < it.size) out += it[i] }
        i++
    }
    return out
}

@Composable
private fun Hero(
    ep: RecentEpisode,
    show: Show?,
    isResume: Boolean,
    stationName: String,
    fraction: Float,
    isFavorite: Boolean,
    playFocus: FocusRequester,
    onPlay: () -> Unit,
    onFavorite: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().height(224.dp).padding(end = 44.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 28.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Star(10.dp, Mouja.GoldLight)
                Text(
                    "  " + listOf(if (isResume) "CONTINUER" else "NOUVEAU", ep.showName.uppercase(), stationName.uppercase())
                        .filter { it.isNotBlank() }.joinToString(" · "),
                    style = Mouja.Kicker, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                ep.subtitle.ifBlank { ep.title },
                style = Mouja.Hero.copy(fontSize = 26.sp, lineHeight = 30.sp), maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 8.dp),
            )
            Text(formatDate(ep.publishedAt), style = Mouja.Meta.copy(fontSize = 13.sp), modifier = Modifier.padding(top = 6.dp))
            if (isResume) ProgressBar(fraction, Modifier.padding(top = 10.dp).width(260.dp))
            Row(Modifier.padding(top = 14.dp).tvRow(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PillButton(onClick = onPlay, primary = true, modifier = Modifier.focusRequester(playFocus)) {
                    Glyph(MoujaIcon.PLAY, 20.dp)
                    ButtonLabel(if (isResume) "Reprendre" else "Écouter")
                }
                if (ep.showId.isNotBlank()) {
                    PillButton(onClick = onFavorite) {
                        Glyph(if (isFavorite) MoujaIcon.HEART else MoujaIcon.HEART_OUTLINE)
                        ButtonLabel(if (isFavorite) "Dans vos favoris" else "Favoris")
                    }
                }
            }
        }
        // The cover: the show's wide banner when it has one, else the episode picture. Always whole.
        val wide = show?.coverUrl?.takeIf { it != show.imageUrl }
        val coverModifier = if (wide != null) Modifier.width(480.dp).height(124.dp) else Modifier.size(170.dp)
        Box(coverModifier.glowEdge(16.dp, strong = true)) {
            Cover(wide ?: ep.imageUrl ?: show?.imageUrl, Modifier.fillMaxSize(), radius = 16.dp)
            Sheen(Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)))
            Row(
                Modifier.align(Alignment.BottomStart).padding(10.dp).clip(RoundedCornerShape(12.dp))
                    .background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Equalizer(height = 11.dp)
                Text("  ${stationName.uppercase()}", style = Mouja.Kicker.copy(color = Color.White, fontSize = 10.sp))
            }
        }
    }
}

@Composable
private fun ResumeCard(r: RecentEpisode, stationName: String, fraction: Float, index: Int, onClick: () -> Unit) {
    FocusCard(onClick = onClick, modifier = Modifier.width(280.dp), focusedScale = 1.04f) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Cover(r.imageUrl, Modifier.size(54.dp).glowEdge(10.dp, phaseMs = index * 600), radius = 10.dp)
            Column(Modifier.padding(start = 12.dp)) {
                Text(r.subtitle.ifBlank { r.title }, style = Mouja.BodyStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${r.showName} · $stationName", style = Mouja.Meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
                ProgressBar(fraction, Modifier.padding(top = 7.dp), height = 3.dp)
            }
        }
    }
}

@Composable
fun PosterRow(shows: List<ShowRef>, onOpenShow: (String, String) -> Unit, size: Dp = 104.dp) {
    if (shows.isEmpty()) {
        Text("Chargement des émissions…", style = Mouja.Meta, modifier = Modifier.padding(top = 10.dp))
        return
    }
    LazyRow(
        modifier = Modifier.tvRow(),
        contentPadding = PaddingValues(top = 16.dp, bottom = 16.dp, end = 44.dp, start = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        itemsIndexed(shows, key = { _, s -> s.stationId + "/" + s.show.id }) { i, ref ->
            Poster(ref, i, size) { onOpenShow(ref.stationId, ref.show.id) }
        }
    }
}

@Composable
fun Poster(ref: ShowRef, index: Int, size: Dp, onClick: () -> Unit) {
    Column(Modifier.width(size)) {
        FocusCard(
            onClick = onClick,
            modifier = Modifier.size(size).floating(phaseMs = index * 380).glowEdge(14.dp, phaseMs = index * 450),
            radius = 14.dp,
            focusedScale = 1.1f,
            container = Mouja.Surface2,
        ) {
            Cover(ref.show.imageUrl ?: ref.show.coverUrl, Modifier.fillMaxSize(), radius = 14.dp)
        }
        Text(
            ref.show.name, style = Mouja.Meta.copy(fontSize = 11.sp, color = Mouja.Cream.copy(alpha = 0.85f)),
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 9.dp),
        )
    }
}

@Composable
fun LiveRow(
    stations: List<LiveStation>,
    vm: AppViewModel,
    onOpenPlayer: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
) {
    LazyRow(
        modifier = Modifier.tvRow(),
        contentPadding = PaddingValues(top = 14.dp, bottom = 8.dp, end = 44.dp, start = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        itemsIndexed(stations, key = { _, s -> s.id }) { i, st ->
            LiveBadge(st, i, isFavorite = false) { vm.playLiveStation(st); onOpenPlayer() }
        }
        if (trailing != null) item { trailing() }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun LiveBadge(st: LiveStation, index: Int, isFavorite: Boolean, onClick: () -> Unit) {
    Column(Modifier.width(84.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(70.dp), contentAlignment = Alignment.Center) {
            SignalRing(66.dp, phaseMs = index * 300)
            Surface(
                onClick = onClick,
                modifier = Modifier.size(62.dp),
                shape = ClickableSurfaceDefaults.shape(CircleShape),
                colors = ClickableSurfaceDefaults.colors(containerColor = Color.Transparent, focusedContainerColor = Color.Transparent),
                border = ClickableSurfaceDefaults.border(
                    border = Border(BorderStroke(2.dp, Mouja.Gold), shape = CircleShape),
                    focusedBorder = Border(BorderStroke(3.dp, Mouja.GoldLight), shape = CircleShape),
                ),
                glow = ClickableSurfaceDefaults.glow(focusedGlow = Glow(Mouja.Gold, 18.dp)),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.15f),
            ) {
                StationLogo(st.name, st.logoUrl, 62.dp, lightLogo = st.lightLogo)
            }
        }
        Text(
            st.name,
            style = Mouja.Meta.copy(fontSize = 11.sp, color = if (isFavorite) Mouja.GoldLight else Mouja.Cream.copy(alpha = 0.88f)),
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp),
        )
    }
}

@Composable
private fun SeeAllCard(onClick: () -> Unit) {
    FocusCard(onClick = onClick, modifier = Modifier.size(width = 120.dp, height = 62.dp).padding(top = 4.dp), radius = 31.dp) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Toutes  ", style = Mouja.BodyStrong.copy(color = Mouja.GoldLight))
                Glyph(MoujaIcon.ARROW, 16.dp, tint = Mouja.GoldLight)
            }
        }
    }
}

// ---------------------------------------------------------------- Direct

@Composable
private fun LiveTab(vm: AppViewModel, onOpenPlayer: () -> Unit) {
    val live by vm.live.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    when (val l = live) {
        is Load.Loading -> CenterMessage("Chargement des radios…")
        is Load.Failed -> CenterMessage("Impossible de charger les radios.", "Réessayer") { vm.loadLive() }
        is Load.Ready -> {
            val byCat = l.value.groupBy { it.category }
            val listState = rememberLazyListState()
            RowChainProvider(listState) {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(start = 44.dp, top = 10.dp, bottom = 40.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item {
                    Text(
                        "${l.value.size} radios marocaines en direct · OK pour écouter · appui long pour ajouter aux favoris",
                        style = Mouja.Meta.copy(fontSize = 13.sp),
                    )
                }
                Category.entries.filter { byCat[it]?.isNotEmpty() == true }.forEach { cat ->
                    item(key = cat.name) {
                        SectionTitle(cat.label, badge = "${byCat[cat]!!.size}")
                        LazyRow(
                            modifier = Modifier.tvRow(),
                            contentPadding = PaddingValues(top = 14.dp, bottom = 6.dp, end = 44.dp, start = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                        ) {
                            itemsIndexed(byCat[cat]!!, key = { _, s -> s.id }) { i, st ->
                                FavoritableLiveBadge(st, i, "live:${st.id}" in favorites, vm, onOpenPlayer)
                            }
                        }
                    }
                }
            }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun FavoritableLiveBadge(st: LiveStation, index: Int, isFavorite: Boolean, vm: AppViewModel, onOpenPlayer: () -> Unit) {
    Column(Modifier.width(84.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(70.dp), contentAlignment = Alignment.Center) {
            SignalRing(66.dp, phaseMs = index * 300)
            Surface(
                onClick = { vm.playLiveStation(st); onOpenPlayer() },
                onLongClick = { vm.toggleFavorite("live:${st.id}") },
                modifier = Modifier.size(62.dp),
                shape = ClickableSurfaceDefaults.shape(CircleShape),
                colors = ClickableSurfaceDefaults.colors(containerColor = Color.Transparent, focusedContainerColor = Color.Transparent),
                border = ClickableSurfaceDefaults.border(
                    border = Border(BorderStroke(2.dp, Mouja.Gold), shape = CircleShape),
                    focusedBorder = Border(BorderStroke(3.dp, Mouja.GoldLight), shape = CircleShape),
                ),
                glow = ClickableSurfaceDefaults.glow(focusedGlow = Glow(Mouja.Gold, 18.dp)),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.15f),
            ) { StationLogo(st.name, st.logoUrl, 62.dp, lightLogo = st.lightLogo) }
        }
        Text(
            st.name,
            style = Mouja.Meta.copy(fontSize = 11.sp, color = if (isFavorite) Mouja.GoldLight else Mouja.Cream.copy(alpha = 0.88f)),
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp),
        )
        st.city?.let { Text(it, style = Mouja.Meta.copy(fontSize = 10.sp), maxLines = 1) }
    }
}

// ---------------------------------------------------------------- Replays

@Composable
private fun ReplaysTab(vm: AppViewModel, onOpenShow: (String, String) -> Unit) {
    val showsMap by vm.shows.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    RowChainProvider(listState) {
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(start = 44.dp, top = 10.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(vm.stations, key = { it.id }) { st ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.height(26.dp).width(64.dp).clip(RoundedCornerShape(6.dp)).background(Color.White).padding(3.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    androidx.compose.foundation.Image(
                        androidx.compose.ui.res.painterResource(st.logoRes), st.name,
                        contentScale = androidx.compose.ui.layout.ContentScale.Fit, modifier = Modifier.fillMaxSize(),
                    )
                }
                Spacer(Modifier.width(10.dp))
                SectionTitle(st.name, st.tagline)
            }
            when (val s = showsMap[st.id]) {
                is Load.Ready -> PosterRow(s.value.map { ShowRef(st.id, it) }, onOpenShow)
                is Load.Failed -> PillButton(onClick = { vm.ensureStation(st.id, force = true) }, modifier = Modifier.padding(top = 10.dp)) { ButtonLabel("Réessayer") }
                else -> Text("Chargement…", style = Mouja.Meta, modifier = Modifier.padding(vertical = 14.dp))
            }
        }
    }
    }
}

// ---------------------------------------------------------------- Favoris

@Composable
private fun FavoritesTab(vm: AppViewModel, onOpenShow: (String, String) -> Unit, onOpenPlayer: () -> Unit) {
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val live by vm.live.collectAsStateWithLifecycle()
    val showsMap by vm.shows.collectAsStateWithLifecycle()
    val liveFavs = (live as? Load.Ready)?.value.orEmpty().filter { "live:${it.id}" in favorites }
    val showFavs = vm.stations.flatMap { st ->
        (showsMap[st.id] as? Load.Ready)?.value.orEmpty().filter { "show:${st.id}/${it.id}" in favorites }.map { ShowRef(st.id, it) }
    }
    if (liveFavs.isEmpty() && showFavs.isEmpty()) {
        CenterMessage("Pas encore de favoris. Appui long sur une radio, ou « Favoris » sur une émission.")
        return
    }
    val listState = rememberLazyListState()
    RowChainProvider(listState) {
    LazyColumn(state = listState, contentPadding = PaddingValues(start = 44.dp, top = 10.dp, bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (liveFavs.isNotEmpty()) item {
            SectionTitle("Vos radios", "راديوهاتك")
            LiveRow(liveFavs, vm, onOpenPlayer)
        }
        if (showFavs.isNotEmpty()) item {
            SectionTitle("Vos émissions", "برامجك")
            PosterRow(showFavs, onOpenShow)
        }
    }
    }
}
