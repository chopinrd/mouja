package app.radioreplay.data

import androidx.annotation.DrawableRes
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/** A radio show (e.g. "Freetime"), independent of which station it comes from. */
data class Show(
    val id: String,
    val name: String,
    val description: String,
    val imageUrl: String?,
    val coverUrl: String?,
    val host: String?,
)

/** One replay episode. [audioUrl] may be a placeholder until [Station.resolveAudioUrl]. */
data class Episode(
    val id: String,
    val showId: String,
    val title: String,
    val subtitle: String,
    val imageUrl: String?,
    /** Unix time in seconds, 0 if unknown. */
    val publishedAt: Long,
    val audioUrl: String,
)

data class EpisodePage(
    val show: Show,
    val episodes: List<Episode>,
    val hasNext: Boolean,
)

/** An episode plus the name of the show it belongs to (for cross-show lists). */
data class LatestEpisode(val episode: Episode, val showName: String)

/** A radio station that offers replays. Add a new implementation per station. */
interface Station {
    val id: String
    val name: String
    val tagline: String
    @get:DrawableRes val logoRes: Int

    suspend fun listShows(): List<Show>

    /** [page] starts at 1. */
    suspend fun listEpisodes(showId: String, page: Int): EpisodePage

    /** Whether the app offers this station's live stream. */
    val hasLive: Boolean get() = true

    /** Live HLS/MP3 stream URL, or null if the station has none. */
    suspend fun liveStreamUrl(): String?

    /** The playable URL. Stations whose lists don't carry it fetch it here. */
    suspend fun resolveAudioUrl(episode: Episode): String = episode.audioUrl

    /** Newest episodes across shows, for the station's home screen. */
    suspend fun latest(shows: List<Show>): List<LatestEpisode> = coroutineScope {
        shows.take(LATEST_SHOWS).map { show ->
            async { runCatching { listEpisodes(show.id, 1) }.getOrNull() }
        }.awaitAll().filterNotNull()
            .flatMap { page -> page.episodes.take(2).map { LatestEpisode(it, page.show.name) } }
            .sortedByDescending { it.episode.publishedAt }
            .take(LATEST_COUNT)
    }

    companion object {
        const val LATEST_SHOWS = 10
        const val LATEST_COUNT = 6
    }
}
