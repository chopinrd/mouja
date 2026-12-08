package app.radioreplay.data

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Hits the live Medi1 and Hit Radio feeds; needs network. */
class NewStationsTest {

    @Test
    fun medi1ShowsEpisodesAndAudio() = runTest {
        val st = Medi1Source()
        val shows = st.listShows()
        assertTrue("expected Medi1 shows", shows.size >= 20)
        val podium = shows.firstOrNull { it.name.contains("Podium", ignoreCase = true) } ?: shows.first()
        val p1 = st.listEpisodes(podium.id, 1)
        assertTrue(p1.episodes.isNotEmpty())
        assertTrue(p1.episodes.first().publishedAt > 1_600_000_000L)
        val p2 = st.listEpisodes(podium.id, 2)
        if (p2.episodes.isNotEmpty()) assertNotEquals(p1.episodes.first().id, p2.episodes.first().id)
        val url = st.resolveAudioUrl(p1.episodes.first())
        assertTrue(url, url.startsWith("https://") && url.endsWith(".mp3"))
        assertTrue(st.latest(shows).isNotEmpty())
    }

    @Test
    fun hitRadioShowsAndEpisodes() = runTest {
        val st = HitRadioSource()
        val shows = st.listShows()
        assertTrue("expected Hit Radio shows", shows.size >= 3)
        val page = st.listEpisodes(shows.first().id, 1)
        assertTrue(page.episodes.isNotEmpty())
        assertTrue(page.episodes.all { it.audioUrl.startsWith("https://") && it.audioUrl.endsWith(".mp3") })
        assertTrue(page.hasNext || page.episodes.size < 10)
    }
}
