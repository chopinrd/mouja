package app.radioreplay.data

import app.radioreplay.R
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.Serializable
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Medi1 Radio. Data from the feeds behind medi1.com:
 *  - cdn.medi1.com/rss/emissions_all.php?lg=ar|fr&all=1           -> shows
 *  - idara.medi1tv.ma/rss/medi1radio/episodes.aspx?id=&previous_ids=N -> 12 episodes from offset N
 *  - idara.medi1tv.ma/rss/medi1radio/episode.aspx?id=               -> one episode incl. its MP3 file name
 *  - idara.medi1tv.ma/rss/medi1radio/replay2.aspx?lg=ar             -> latest episodes, all shows
 *  - live: the easybroadcast CDN stream (live.aspx's streaming1/2 links don't answer)
 * Episode lists don't carry the audio file, so it is fetched when an episode is played.
 */
class Medi1Source : Station {
    override val id = "medi1"
    override val name = "Medi1 Radio"
    override val tagline = "Info, débats et magazines"
    override val logoRes = R.drawable.logo_medi1

    @Volatile private var showCache: Map<String, Show> = emptyMap()

    override suspend fun listShows(): List<Show> = coroutineScope {
        val ar = async { fetchShows("ar") }
        val fr = async { fetchShows("fr") }
        // Some shows are listed in both the Arabic and French catalogues: keep one per name.
        val all = (ar.await() + fr.await())
            .distinctBy { it.id }
            .distinctBy { it.name.lowercase().trim() }
            .sortedBy { it.name.lowercase() }
        showCache = all.associateBy { it.id }
        all
    }

    private suspend fun fetchShows(lang: String): List<Show> =
        runCatching {
            Net.json.decodeFromString<List<ShowDto>>(Net.get("$CDN/emissions_all.php?cat=&lg=$lang&all=1"))
        }.getOrDefault(emptyList()).mapNotNull { it.toShow() }

    override suspend fun listEpisodes(showId: String, page: Int): EpisodePage = coroutineScope {
        val offset = (page.coerceAtLeast(1) - 1) * PAGE_SIZE
        val showAsync = async { showCache[showId] ?: fetchShow(showId) }
        val items = Net.json.decodeFromString<List<EpisodeDto>>(
            Net.get("$API/episodes.aspx?id=$showId&type=0&previous_ids=$offset")
        )
        val show = showAsync.await()
        val episodes = items.mapNotNull { it.toEpisode(showId) }
        EpisodePage(show, episodes, hasNext = items.size >= PAGE_SIZE)
    }

    private suspend fun fetchShow(showId: String): Show =
        Net.json.decodeFromString<ShowDto>(Net.get("$API/emission.aspx?id=$showId")).toShow()
            ?: throw IOException("Medi1 show $showId not found")

    override suspend fun resolveAudioUrl(episode: Episode): String {
        if (episode.audioUrl.startsWith("http")) return episode.audioUrl
        val rawId = episode.id.removePrefix("$id:")
        val detail = Net.json.decodeFromString<EpisodeDto>(Net.get("$API/episode.aspx?id=$rawId"))
        val media = detail.media?.takeIf { it.isNotBlank() } ?: throw IOException("No audio for this episode")
        return if (media.startsWith("http")) media else "$MEDIA/$media"
    }

    override suspend fun latest(shows: List<Show>): List<LatestEpisode> = coroutineScope {
        listOf("ar", "fr").map { lang ->
            async {
                runCatching {
                    Net.json.decodeFromString<List<EpisodeDto>>(Net.get("$API/replay2.aspx?lg=$lang"))
                }.getOrDefault(emptyList())
            }
        }.flatMap { it.await() }
            .mapNotNull { dto -> dto.toEpisode(showId = "")?.let { LatestEpisode(it, dto.em_titre.orEmpty().cleanText()) } }
            .distinctBy { it.episode.id }
            .sortedByDescending { it.episode.publishedAt }
            .take(Station.LATEST_COUNT)
    }

    // The streaming1/2.medi1tv.com links from live.aspx don't answer; this CDN stream (also used
    // by medi1.com's player, and listed on Radio Browser) does.
    override suspend fun liveStreamUrl(): String = LIVE

    // --- DTOs: every field is a string on the server ---

    @Serializable
    private data class ShowDto(
        val id: String? = null,
        val titre: String? = null,
        val description: String? = null,
        val resume: String? = null,
        val horaire: String? = null,
        val image: String? = null,
        val image_author: String? = null,
    ) {
        fun toShow(): Show? {
            val showId = id?.takeIf { it.isNotBlank() } ?: return null
            return Show(
                id = showId,
                name = titre.orEmpty().cleanText(),
                description = (description ?: resume).orEmpty().cleanText(),
                imageUrl = image?.takeIf { it.startsWith("http") },
                coverUrl = image_author?.takeIf { it.startsWith("http") },
                host = horaire?.cleanText()?.takeIf { it.isNotBlank() && it != titre },
            )
        }
    }

    @Serializable
    private data class EpisodeDto(
        val id: String? = null,
        val titre: String? = null,
        val em_titre: String? = null,
        val resume: String? = null,
        val image: String? = null,
        val date: String? = null,
        val media: String? = null,
    ) {
        fun toEpisode(showId: String): Episode? {
            val rawId = id?.takeIf { it.isNotBlank() } ?: return null
            return Episode(
                id = "medi1:$rawId",
                showId = showId,
                title = titre.orEmpty().cleanText(),
                subtitle = resume.orEmpty().cleanText(),
                imageUrl = image?.takeIf { it.startsWith("http") },
                publishedAt = parseDate(date),
                audioUrl = media?.takeIf { it.isNotBlank() }?.let { "$MEDIA/$it" } ?: "",
            )
        }
    }

    companion object {
        private const val CDN = "https://cdn.medi1.com/rss"
        private const val API = "https://idara.medi1tv.ma/rss/medi1radio"
        private const val MEDIA = "https://mediacenter.medi1.com/medi1-static"
        private const val LIVE = "https://cdn.live.easybroadcast.io/live/83_medi1radio-maghreb_8s9i4bn/playlist.m3u8"
        private const val PAGE_SIZE = 12

        private fun parseDate(s: String?): Long = runCatching {
            // dd/MM/yyyy -> noon that day, so all episodes of a day sort together
            SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US).parse("$s 12:00")!!.time / 1000
        }.getOrDefault(0L)
    }
}
