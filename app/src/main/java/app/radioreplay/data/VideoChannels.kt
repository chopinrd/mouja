package app.radioreplay.data

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import java.time.OffsetDateTime

/** A radio's official YouTube channel (linked from the station's own website). */
data class VideoChannel(
    val name: String,
    val channelId: String,
    val logo: String,
    val lightLogo: Boolean = false,
)

/** One video of a channel (a recorded live or a regular upload). */
data class VideoItem(
    val id: String,
    val title: String,
    /** Unix seconds, 0 if unknown. */
    val publishedAt: Long,
) {
    val thumbnail get() = "https://i.ytimg.com/vi/$id/hqdefault.jpg"
    /** Recorded lives usually say so in their title. */
    val isPastLive get() = Regex("(?i)live|مباشر|direct").containsMatchIn(title)
}

/** What a channel shows right now, plus its recent videos. */
data class VideoStatus(
    val channel: VideoChannel,
    val liveVideoId: String? = null,
    val liveTitle: String? = null,
    val uploads: List<VideoItem> = emptyList(),
) {
    val isLive get() = liveVideoId != null
    val videoId get() = liveVideoId ?: uploads.firstOrNull()?.id
    val title get() = liveTitle ?: uploads.firstOrNull()?.title
    val thumbnail get() = videoId?.let { "https://i.ytimg.com/vi/$it/hqdefault.jpg" }
}

/** What the full-screen video player plays. */
data class Playable(val channel: VideoChannel, val videoId: String?, val title: String?, val isLive: Boolean)

object VideoChannels {
    private const val LOGOS = "file:///android_asset/logos"

    val all = listOf(
        VideoChannel("Radio Mars", "UCGBuA7vzbaAzrImRWmI8Iwg", "$LOGOS/mars.png"),
        VideoChannel("MFM Radio", "UCFGC3iySyVURobB8-49Iz6A", "$LOGOS/mfmradio.png"),
        VideoChannel("Radio 2M", "UCSX_h-ZS-8WjEQ45U3rSsgQ", "$LOGOS/radio2m.png"),
        VideoChannel("Medi1 Radio", "UCLY9_wE72IwhJI9d4aT3ACg", "$LOGOS/medi1radio.png"),
        VideoChannel("Hit Radio", "UCoS0xYkuJq07NU92yFBEfKA", "$LOGOS/hitradio.webp"),
        VideoChannel("Atlantic Radio", "UCROqe2Qp8PpuPo29NB_r_Bw", "$LOGOS/atlanticradio.png", lightLogo = true),
        VideoChannel("Chada TV", "UCuSyI3P8JZOD1nPa_pqjutg", "$LOGOS/chadafm.png"),
        VideoChannel("Radio Aswat", "UC1qvMMpzeoZoogITNnIYtMA", "$LOGOS/aswat.png"),
        VideoChannel("Med Radio", "UCgEL_zmaQl_8FzOLscGIA-g", "$LOGOS/medradio.png"),
        VideoChannel("Cap Radio", "UC60oFA4VVcBpLyn5G_CVaFg", "$LOGOS/capradio.png"),
    )

    /** Checks every channel in parallel; a channel that can't be checked still appears. */
    suspend fun statuses(): List<VideoStatus> = coroutineScope {
        all.map { ch -> async { withTimeoutOrNull(20_000) { status(ch) } ?: VideoStatus(ch) } }.awaitAll()
            .sortedByDescending { it.isLive }
    }

    private suspend fun status(ch: VideoChannel): VideoStatus = coroutineScope {
        val live = async { runCatching { liveNow(ch.channelId) }.getOrNull() }
        val uploads = async { runCatching { uploads(ch.channelId) }.getOrDefault(emptyList()) }
        VideoStatus(ch, live.await()?.first, live.await()?.second, uploads.await())
    }

    /** The channel's /live page points at its current live video when it is live. */
    private suspend fun liveNow(channelId: String): Pair<String, String?>? {
        val html = Net.get("https://www.youtube.com/channel/$channelId/live", accept = "text/html", cookie = "CONSENT=YES+1")
        if (!html.contains("\"isLiveNow\":true")) return null
        val id = Regex("<link rel=\"canonical\" href=\"https://www\\.youtube\\.com/watch\\?v=([A-Za-z0-9_-]{11})\"")
            .find(html)?.groupValues?.get(1) ?: return null
        val title = Regex("<meta name=\"title\" content=\"([^\"]+)\"").find(html)?.groupValues?.get(1)
        return id to title?.let(::unescapeHtml)
    }

    /** YouTube's public RSS feed: the channel's 15 most recent videos, recorded lives included. */
    suspend fun uploads(channelId: String): List<VideoItem> {
        val xml = Net.get("https://www.youtube.com/feeds/videos.xml?channel_id=$channelId", accept = "application/atom+xml")
        return Regex("(?s)<entry>(.*?)</entry>").findAll(xml).mapNotNull { m ->
            val e = m.groupValues[1]
            val id = Regex("<yt:videoId>([^<]+)</yt:videoId>").find(e)?.groupValues?.get(1) ?: return@mapNotNull null
            val title = Regex("<title>([^<]+)</title>").find(e)?.groupValues?.get(1)?.let(::unescapeHtml).orEmpty()
            val published = Regex("<published>([^<]+)</published>").find(e)?.groupValues?.get(1)
                ?.let { runCatching { OffsetDateTime.parse(it).toEpochSecond() }.getOrNull() } ?: 0L
            VideoItem(id, title, published)
        }.toList()
    }

    private fun unescapeHtml(s: String) = s.replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'")
        .replace("&lt;", "<").replace("&gt;", ">").replace(Regex("\\s+"), " ").trim()
}
