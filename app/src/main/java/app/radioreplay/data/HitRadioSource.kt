package app.radioreplay.data

import app.radioreplay.R
import kotlinx.serialization.Serializable
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Hit Radio. Data from the REST backend behind hitradio.ma:
 *  - hittradio.com/fr/rest/list/podcasts        -> shows (slug, picture, episode count)
 *  - hittradio.com/fr/rest/podcast/{slug}?page=N -> show + 10 episodes per page, direct MP3 paths
 * The backend rate-limits (HTTP 429), so the home screen only samples a few shows.
 */
class HitRadioSource : Station {
    override val id = "hitradio"
    override val name = "Hit Radio"
    override val tagline = "Momo Morning Show et les hits"
    override val logoRes = R.drawable.logo_hitradio

    override suspend fun listShows(): List<Show> =
        Net.json.decodeFromString<List<ShowDto>>(Net.get("$API/list/podcasts"))
            .filter { (it.podcasts_count ?: 1) > 0 && it.statut != 0 }
            .mapNotNull { it.toShow() }

    override suspend fun listEpisodes(showId: String, page: Int): EpisodePage {
        val p = page.coerceAtLeast(1)
        val resp = Net.json.decodeFromString<PodcastResponse>(Net.get("$API/podcast/$showId?page=$p"))
        val art = resp.article
        val show = Show(
            id = showId,
            name = art?.title.orEmpty().cleanText(),
            description = art?.body.orEmpty().cleanText(),
            imageUrl = absolute(art?.field_image),
            coverUrl = absolute(art?.field_image),
            host = null,
        )
        val data = resp.podcasts?.data.orEmpty()
        val episodes = data.mapNotNull { d ->
            val audio = absolute(d.audio_url) ?: return@mapNotNull null
            Episode(
                id = "hit:${d.id ?: audio}",
                showId = showId,
                title = d.name.orEmpty().cleanText(),
                subtitle = "",
                imageUrl = show.imageUrl,
                publishedAt = parseDate(d.published_at),
                audioUrl = audio,
            )
        }
        val pager = resp.podcasts
        val hasNext = pager != null && (pager.current_page ?: p) < (pager.last_page ?: p)
        return EpisodePage(show, episodes, hasNext)
    }

    /** Only a few shows, to stay under the backend's rate limit. */
    override suspend fun latest(shows: List<Show>): List<LatestEpisode> {
        val out = mutableListOf<LatestEpisode>()
        for (show in shows.take(3)) {
            runCatching { listEpisodes(show.id, 1) }.getOrNull()?.let { page ->
                page.episodes.take(3).forEach { out += LatestEpisode(it, page.show.name) }
            }
        }
        return out.sortedByDescending { it.episode.publishedAt }.take(Station.LATEST_COUNT)
    }

    override suspend fun liveStreamUrl(): String = LIVE

    @Serializable
    private data class ShowDto(
        val title: String? = null,
        val slug: String? = null,
        val body: String? = null,
        val field_image: String? = null,
        val podcasts_count: Int? = null,
        val statut: Int? = null,
    ) {
        fun toShow(): Show? {
            val s = slug?.takeIf { it.isNotBlank() } ?: return null
            return Show(
                id = s,
                name = title.orEmpty().cleanText(),
                description = body.orEmpty().cleanText(),
                imageUrl = absolute(field_image),
                coverUrl = absolute(field_image),
                host = podcasts_count?.let { "$it épisodes" },
            )
        }
    }

    @Serializable
    private data class PodcastResponse(val article: Article? = null, val podcasts: Pager? = null)

    @Serializable
    private data class Article(val title: String? = null, val body: String? = null, val field_image: String? = null)

    @Serializable
    private data class Pager(
        val data: List<Item>? = null,
        val current_page: Int? = null,
        val last_page: Int? = null,
    )

    @Serializable
    private data class Item(
        val id: String? = null,
        val name: String? = null,
        val published_at: String? = null,
        val audio_url: String? = null,
    )

    companion object {
        private const val HOST = "https://hittradio.com"
        private const val API = "$HOST/fr/rest"
        private const val LIVE = "https://hitradio-maroc.ice.infomaniak.ch/hitradio-maroc-128.mp3"

        private fun absolute(path: String?): String? = when {
            path.isNullOrBlank() -> null
            path.startsWith("http") -> path
            else -> HOST + (if (path.startsWith("/")) path else "/$path")
        }

        private fun parseDate(s: String?): Long = runCatching {
            SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).parse(s!!)!!.time / 1000
        }.getOrDefault(0L)
    }
}
