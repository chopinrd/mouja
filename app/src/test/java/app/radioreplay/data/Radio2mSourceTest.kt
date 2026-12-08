package app.radioreplay.data

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Hits the live Radio 2M API; needs network. */
class Radio2mSourceTest {
    private val source = Radio2mSource()

    @Test
    fun listsShows() = runTest {
        val shows = source.listShows()
        assertTrue("expected shows", shows.size >= 5)
        assertTrue(shows.all { it.id.isNotBlank() && it.name.isNotBlank() })
        assertEquals(shows.size, shows.map { it.id }.toSet().size)
    }

    @Test
    fun episodesHavePlayableUrlsAndPaginate() = runTest {
        val freetime = "407"
        val p1 = source.listEpisodes(freetime, 1)
        assertEquals("Freetime", p1.show.name)
        assertTrue(p1.episodes.isNotEmpty())
        assertTrue(p1.episodes.all { it.audioUrl.startsWith("https://") && it.audioUrl.endsWith(".mp3") })
        assertTrue(p1.episodes.first().publishedAt > 1_600_000_000L)
        val p2 = source.listEpisodes(freetime, 2)
        assertNotEquals(p1.episodes.first().id, p2.episodes.first().id)
    }

    @Test
    fun liveUrl() = runTest {
        val url = source.liveStreamUrl()
        assertTrue(url!!.startsWith("https://") && url.endsWith(".m3u8"))
    }

    @Test
    fun cleansHtml() {
        assertEquals("Aujourd'hui c'est demain", "<p>Aujourd&#039;hui c'est&nbsp;demain</p>\r\n".cleanText())
    }
}
