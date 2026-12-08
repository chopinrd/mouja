package app.radioreplay.ui

import android.app.Application
import android.content.ComponentName
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import app.radioreplay.data.Episode
import app.radioreplay.data.LatestEpisode
import app.radioreplay.data.LiveCatalog
import app.radioreplay.data.LiveStation
import app.radioreplay.data.Playable
import app.radioreplay.data.VideoChannel
import app.radioreplay.data.VideoChannels
import app.radioreplay.data.VideoItem
import app.radioreplay.data.VideoStatus
import app.radioreplay.data.ProgressStore
import app.radioreplay.data.RecentEpisode
import app.radioreplay.data.Show
import app.radioreplay.data.Station
import app.radioreplay.data.Stations
import app.radioreplay.playback.PlaybackService
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data class Ready<T>(val value: T) : Load<T>
    data class Failed(val message: String) : Load<Nothing>
}

data class EpisodeListState(
    val show: Show? = null,
    val episodes: List<Episode> = emptyList(),
    val nextPage: Int = 1,
    val hasMore: Boolean = true,
    val loading: Boolean = false,
    val error: String? = null,
)

data class NowPlaying(
    val id: String,
    val title: String,
    val subtitle: String,
    val description: String = "",
    val imageUrl: String?,
    val isLive: Boolean,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val error: String? = null,
)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    val stations: List<Station> = Stations.all
    fun station(id: String): Station = Stations.byId(id)

    private val progressStore = ProgressStore(app)

    /** Shows per station id. */
    private val _shows = MutableStateFlow<Map<String, Load<List<Show>>>>(emptyMap())
    val shows: StateFlow<Map<String, Load<List<Show>>>> = _shows.asStateFlow()

    /** Newest episodes per station id. */
    private val _latest = MutableStateFlow<Map<String, List<LatestEpisode>>>(emptyMap())
    val latest: StateFlow<Map<String, List<LatestEpisode>>> = _latest.asStateFlow()

    /** Episode lists keyed by "stationId/showId". */
    private val _episodes = MutableStateFlow<Map<String, EpisodeListState>>(emptyMap())
    val episodes: StateFlow<Map<String, EpisodeListState>> = _episodes.asStateFlow()

    val progress: StateFlow<Map<String, ProgressStore.Progress>> =
        progressStore.all.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val recent: StateFlow<List<RecentEpisode>> =
        progressStore.recent.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _nowPlaying = MutableStateFlow<NowPlaying?>(null)
    val nowPlaying: StateFlow<NowPlaying?> = _nowPlaying.asStateFlow()

    /** Every Moroccan live station (Radio Browser), with logos bundled in the app where we have them. */
    private val _live = MutableStateFlow<Load<List<LiveStation>>>(Load.Loading)
    val live: StateFlow<Load<List<LiveStation>>> = _live.asStateFlow()

    val favorites: StateFlow<Set<String>> =
        progressStore.favorites.stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    private var controller: MediaController? = null
    private var playbackError: String? = null

    init {
        viewModelScope.launch { connectPlayer() }
        loadLive()
        stations.forEach { ensureStation(it.id) }
    }

    fun loadLive() {
        _live.value = Load.Loading
        viewModelScope.launch {
            val assets = runCatching { getApplication<Application>().assets.list("logos")?.toList() }.getOrNull().orEmpty()
            _live.value = runCatching { LiveCatalog.withLocalLogos(LiveCatalog.fetch(), assets) }
                .fold({ Load.Ready(it) }, { Load.Failed(it.message ?: "Erreur réseau") })
        }
    }

    /** YouTube video channels: live now first, then latest uploads. */
    private val _videos = MutableStateFlow<Load<List<VideoStatus>>>(Load.Loading)
    val videos: StateFlow<Load<List<VideoStatus>>> = _videos.asStateFlow()

    /** The video opened in the full-screen video player. */
    private val _watching = MutableStateFlow<Playable?>(null)
    val watching: StateFlow<Playable?> = _watching.asStateFlow()

    fun loadVideos() {
        if (_videos.value is Load.Ready) {
            // Refresh in the background without blanking the screen.
            viewModelScope.launch { runCatching { VideoChannels.statuses() }.onSuccess { _videos.value = Load.Ready(it) } }
            return
        }
        _videos.value = Load.Loading
        viewModelScope.launch {
            _videos.value = runCatching { VideoChannels.statuses() }
                .fold({ Load.Ready(it) }, { Load.Failed(it.message ?: "Erreur réseau") })
        }
    }

    /** Watch a channel's live (or, if not live, its newest video). */
    fun watch(video: VideoStatus) =
        watch(Playable(video.channel, video.videoId, video.title, video.isLive))

    /** Watch one specific past video. */
    fun watch(channel: VideoChannel, item: VideoItem) =
        watch(Playable(channel, item.id, item.title, isLive = false))

    private fun watch(p: Playable) {
        controller?.pause() // radio audio stops while a video plays
        _watching.value = p
    }

    fun toggleFavorite(key: String) {
        viewModelScope.launch { progressStore.toggleFavorite(key) }
    }

    fun playLiveStation(st: LiveStation) {
        val c = controller ?: return
        playbackError = null
        saveProgress()
        val mediaId = LIVE_PREFIX + st.id
        c.setMediaItem(
            MediaItem.Builder()
                .setMediaId(mediaId)
                .setUri(st.streamUrl)
                .apply { if (st.streamUrl.contains(".m3u8")) setMimeType(MimeTypes.APPLICATION_M3U8) }
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(st.name)
                        .setArtist(st.category.label)
                        .setDescription(listOfNotNull("En direct", st.city).joinToString(" · "))
                        .setArtworkUri(st.logoUrl?.let(Uri::parse))
                        .build()
                )
                .build()
        )
        c.prepare()
        c.play()
        viewModelScope.launch {
            delay(LIVE_TIMEOUT_MS)
            if (c.currentMediaItem?.mediaId == mediaId && !c.isPlaying && c.playWhenReady) {
                playbackError = "${st.name} ne répond pas pour le moment. Réessayez plus tard."
                refreshState()
            }
        }
    }

    fun episodeKey(stationId: String, showId: String) = "$stationId/$showId"

    // ---------------- Browsing ----------------

    /** Loads a station's shows (and newest episodes) unless already loaded. */
    fun ensureStation(stationId: String, force: Boolean = false) {
        val current = _shows.value[stationId]
        if (!force && (current is Load.Ready || current is Load.Loading)) return
        _shows.update { it + (stationId to Load.Loading) }
        val st = station(stationId)
        viewModelScope.launch {
            val result = runCatching { st.listShows() }
            _shows.update {
                it + (stationId to result.fold({ s -> Load.Ready(s) }, { e -> Load.Failed(e.message ?: "Erreur réseau") }))
            }
            result.getOrNull()?.let { list ->
                val newest = runCatching { st.latest(list) }.getOrDefault(emptyList())
                _latest.update { it + (stationId to newest) }
            }
        }
    }

    fun loadMoreEpisodes(stationId: String, showId: String) {
        val key = episodeKey(stationId, showId)
        val current = _episodes.value[key] ?: EpisodeListState()
        if (current.loading || !current.hasMore) return
        _episodes.update { it + (key to current.copy(loading = true, error = null)) }
        viewModelScope.launch {
            val result = runCatching { station(stationId).listEpisodes(showId, current.nextPage) }
            _episodes.update { map ->
                val s = map[key] ?: EpisodeListState()
                val next = result.fold(
                    onSuccess = { page ->
                        val known = s.episodes.mapTo(HashSet()) { it.id }
                        val fresh = page.episodes.filter { it.id !in known }
                        s.copy(
                            show = page.show,
                            episodes = s.episodes + fresh,
                            nextPage = s.nextPage + 1,
                            // Stop if the server repeats a page instead of advancing.
                            hasMore = page.hasNext && fresh.isNotEmpty(),
                            loading = false,
                        )
                    },
                    onFailure = { s.copy(loading = false, error = it.message ?: "Erreur réseau") },
                )
                map + (key to next)
            }
        }
    }

    fun retryEpisodes(stationId: String, showId: String) {
        val key = episodeKey(stationId, showId)
        _episodes.update { m -> m[key]?.let { m + (key to it.copy(error = null, hasMore = true)) } ?: m }
        loadMoreEpisodes(stationId, showId)
    }

    // ---------------- Playback ----------------

    private suspend fun connectPlayer() {
        val ctx = getApplication<Application>()
        val token = SessionToken(ctx, ComponentName(ctx, PlaybackService::class.java))
        val c = runCatching { MediaController.Builder(ctx, token).buildAsync().await() }.getOrNull() ?: return
        controller = c
        c.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) playbackError = null
                refreshState()
                if (!isPlaying) saveProgress()
            }
            override fun onPlaybackStateChanged(state: Int) = refreshState()
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = refreshState()
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                playbackError = "Lecture impossible pour le moment."
                refreshState()
            }
        })
        refreshState()
        // Tick: update the progress bar and persist the position.
        var ticks = 0
        while (currentCoroutineContext().isActive) {
            delay(500)
            refreshState()
            if (c.isPlaying && ++ticks % 10 == 0) saveProgress()
        }
    }

    private fun refreshState() {
        val c = controller ?: return
        val item = c.currentMediaItem
        if (item == null) {
            _nowPlaying.value = null
            return
        }
        val md = item.mediaMetadata
        _nowPlaying.value = NowPlaying(
            id = item.mediaId,
            title = md.title?.toString().orEmpty(),
            subtitle = md.artist?.toString().orEmpty(),
            description = md.description?.toString().orEmpty(),
            imageUrl = md.artworkUri?.toString(),
            isLive = item.mediaId.startsWith(LIVE_PREFIX),
            isPlaying = c.isPlaying,
            isBuffering = c.playbackState == Player.STATE_BUFFERING,
            positionMs = c.currentPosition.coerceAtLeast(0),
            durationMs = c.duration.takeIf { it > 0 } ?: 0,
            error = playbackError,
        )
    }

    private fun saveProgress() {
        val c = controller ?: return
        val id = c.currentMediaItem?.mediaId ?: return
        if (id.startsWith(LIVE_PREFIX)) return
        val pos = c.currentPosition
        val dur = c.duration
        viewModelScope.launch { progressStore.save(id, pos, if (dur > 0) dur else 0) }
    }

    fun play(stationId: String, episode: Episode, showName: String, fromStart: Boolean = false) {
        val c = controller ?: return
        if (c.currentMediaItem?.mediaId == episode.id && !fromStart) {
            c.play(); return
        }
        saveProgress()
        playbackError = null
        val st = station(stationId)
        viewModelScope.launch {
            val url = runCatching { st.resolveAudioUrl(episode) }.getOrNull()
            if (url.isNullOrBlank()) {
                playbackError = "Cet épisode n'est pas disponible."
                refreshState()
                return@launch
            }
            val playable = episode.copy(audioUrl = url)
            progressStore.markPlayed(RecentEpisode.from(stationId, playable, showName))
            val saved = progressStore.get(episode.id)
            val start = if (fromStart || saved == null || saved.finished) 0L else saved.positionMs
            val item = MediaItem.Builder()
                .setMediaId(episode.id)
                .setUri(url)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(episode.subtitle.ifBlank { episode.title })
                        .setArtist(showName)
                        .setAlbumTitle(st.name)
                        .setDescription(listOf(st.name, formatDate(episode.publishedAt)).filter { it.isNotBlank() }.joinToString(" · "))
                        .setArtworkUri(episode.imageUrl?.let(Uri::parse))
                        .build()
                )
                .build()
            c.setMediaItem(item, start)
            c.prepare()
            c.play()
        }
    }

    fun playRecent(r: RecentEpisode) = play(r.stationId, r.toEpisode(), r.showName)

    fun playLive(stationId: String) {
        val c = controller ?: return
        val st = station(stationId)
        playbackError = null
        viewModelScope.launch {
            val url = st.liveStreamUrl() ?: return@launch
            saveProgress()
            val ctx = getApplication<Application>()
            val mediaId = LIVE_PREFIX + st.id
            c.setMediaItem(
                MediaItem.Builder()
                    .setMediaId(mediaId)
                    .setUri(url)
                    .apply { if (url.contains(".m3u8")) setMimeType(MimeTypes.APPLICATION_M3U8) }
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle("${st.name} — en direct")
                            .setArtist(st.name)
                            .setDescription("Direct")
                            .setArtworkUri(Uri.parse("android.resource://${ctx.packageName}/${st.logoRes}"))
                            .build()
                    )
                    .build()
            )
            c.prepare()
            c.play()
            // Some stations' live servers don't answer at times: say so instead of spinning forever.
            delay(LIVE_TIMEOUT_MS)
            if (c.currentMediaItem?.mediaId == mediaId && !c.isPlaying && c.playWhenReady) {
                playbackError = "Le direct de ${st.name} ne répond pas pour le moment. Réessayez plus tard."
                refreshState()
            }
        }
    }

    fun togglePlay() {
        val c = controller ?: return
        if (c.isPlaying) c.pause() else {
            if (c.playbackState == Player.STATE_ENDED) c.seekTo(0)
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            c.play()
        }
    }

    fun seekBy(deltaMs: Long) {
        val c = controller ?: return
        if (c.currentMediaItem?.mediaId?.startsWith(LIVE_PREFIX) == true) return
        val dur = c.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
        c.seekTo((c.currentPosition + deltaMs).coerceIn(0, dur))
        refreshState()
    }

    override fun onCleared() {
        controller?.release()
        controller = null
    }

    companion object {
        const val LIVE_PREFIX = "__live__:"
        private const val LIVE_TIMEOUT_MS = 15_000L
    }
}
