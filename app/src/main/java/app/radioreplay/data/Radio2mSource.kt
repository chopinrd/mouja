package app.radioreplay.data

import app.radioreplay.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Radio 2M (Morocco). Uses the JSON API behind radio2m.ma (Drupal back office).
 *  - GET /api/emissions?page=N       -> shows, 0-based pages, empty list at the end
 *  - GET /api/emission/{id}?page=N   -> show + 15 episodes, 1-based pages
 *  - GET /api/live                   -> live HLS path, relative to the Globecast CDN
 */
class Radio2mSource(
    private val client: OkHttpClient = defaultClient,
    private val baseUrl: String = "https://bo.radio2m.ma",
) : Station {
    override val id = "radio2m"
    override val name = "Radio 2M"
    override val tagline = "Musique, culture et débats"
    override val logoRes = R.drawable.logo_radio2m

    // The 2M live stream is restricted to listeners on radio2m.ma, so the app offers replays only.
    override val hasLive = false

    override suspend fun listShows(): List<Show> {
        val all = mutableListOf<Show>()
        for (page in 0 until MAX_SHOW_PAGES) {
            val body = get("$baseUrl/api/emissions?page=$page")
            val items = json.decodeFromString<Envelope<ShowsData>>(body).data?.data.orEmpty()
            if (items.isEmpty()) break
            all += items.map { it.toShow() }
        }
        return all.distinctBy { it.id }
    }

    override suspend fun listEpisodes(showId: String, page: Int): EpisodePage {
        val body = get("$baseUrl/api/emission/$showId?page=${page.coerceAtLeast(1)}")
        val data = json.decodeFromString<Envelope<ShowDetailWrapper>>(body).data?.data
            ?: throw IOException("Show $showId not found")
        val episodes = data.podcast.orEmpty().mapNotNull { p ->
            val url = p.mp3_file?.urlALL?.takeIf { it.isNotBlank() }
                ?: p.mp3_file?.url?.takeIf { it.isNotBlank() }?.let { baseUrl + it }
                ?: return@mapNotNull null
            Episode(
                id = p.idNode ?: url,
                showId = showId,
                title = p.title.orEmpty().cleanText(),
                subtitle = p.subtitle.orEmpty().cleanText(),
                imageUrl = p.src ?: p.image_mp3?.img,
                publishedAt = p.date_creation?.jsonPrimitive?.content?.toLongOrNull() ?: 0L,
                audioUrl = url,
            )
        }
        return EpisodePage(data.toShow(), episodes, data.podcastNextPage == true && episodes.isNotEmpty())
    }

    override suspend fun liveStreamUrl(): String? = runCatching {
        val root = json.parseToJsonElement(get("$baseUrl/api/live")).jsonObject
        val path = ((root["data"] as? JsonObject)?.get("data") as? JsonObject)
            ?.get("link_ecouter")?.jsonPrimitive?.content
        when {
            path.isNullOrBlank() -> null
            path.startsWith("http") -> path
            else -> LIVE_CDN + path
        }
    }.getOrNull() ?: FALLBACK_LIVE

    private suspend fun get(url: String): String = withContext(Dispatchers.IO) {
        client.newCall(Request.Builder().url(url).header("Accept", "application/json").build())
            .execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("HTTP ${resp.code} for $url")
                resp.body?.string() ?: throw IOException("Empty body for $url")
            }
    }

    // --- API DTOs (fields are loosely typed on the server, so keep everything nullable) ---

    @Serializable
    private data class Envelope<T>(val success: Boolean? = null, val data: T? = null)

    @Serializable
    private data class ShowsData(val data: List<ShowDto>? = null)

    @Serializable
    private data class ShowDetailWrapper(val data: ShowDto? = null)

    @Serializable
    private data class ShowDto(
        val id: String? = null,
        val name: String? = null,
        val body_fr: String? = null,
        val body_ar: String? = null,
        val img: String? = null,
        val imgCover: String? = null,
        val animator: String? = null,
        val podcast: List<PodcastDto>? = null,
        val podcastNextPage: Boolean? = null,
    ) {
        fun toShow() = Show(
            id = id.orEmpty(),
            name = name.orEmpty().cleanText(),
            description = (body_fr?.takeIf { it.isNotBlank() } ?: body_ar).orEmpty().cleanText(),
            imageUrl = img?.takeIf { it.isNotBlank() },
            coverUrl = imgCover?.takeIf { it.isNotBlank() },
            host = animator?.takeIf { it.isNotBlank() },
        )
    }

    @Serializable
    private data class PodcastDto(
        val idNode: String? = null,
        val title: String? = null,
        val subtitle: String? = null,
        val src: String? = null,
        val date_creation: JsonElement? = null,
        val mp3_file: FileDto? = null,
        val image_mp3: ImageDto? = null,
    )

    @Serializable
    private data class FileDto(val name: String? = null, val url: String? = null, val urlALL: String? = null)

    @Serializable
    private data class ImageDto(val img: String? = null)

    companion object {
        private const val MAX_SHOW_PAGES = 10
        private const val LIVE_CDN = "https://cdn-globecast.akamaized.net"
        private const val FALLBACK_LIVE =
            "$LIVE_CDN/live/eds/radio_2m/radio_hls_ts_hy217612tge1f21j83/radio_2m.m3u8"

        private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true; explicitNulls = false }

        val defaultClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .build()
        }
    }
}

/** Strips HTML tags/entities the CMS leaves in text fields. */
internal fun String.cleanText(): String =
    replace(Regex("<[^>]+>"), " ")
        .replace("&nbsp;", " ").replace("&amp;", "&").replace("&#039;", "'")
        .replace("&quot;", "\"").replace("&lt;", "<").replace("&gt;", ">")
        .replace(Regex("\\s+"), " ")
        .trim()
