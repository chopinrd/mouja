package app.radioreplay.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Hits YouTube's public pages and feeds; needs network. */
class VideoChannelsTest {
    @Test
    // runBlocking (real time): runTest's virtual clock would skip straight past the 20 s timeout.
    fun checksEveryChannel() = runBlocking {
        val all = VideoChannels.statuses()
        assertEquals(VideoChannels.all.size, all.size)
        // Most channels post regularly, so the feed should give a latest video for several of them.
        assertTrue("expected recent videos", all.count { it.uploads.size >= 5 } >= 5)
        assertTrue(all.flatMap { it.uploads }.all { it.id.length == 11 && it.publishedAt > 1_600_000_000L })
        all.filter { it.isLive }.forEach { assertEquals(11, it.liveVideoId!!.length) }
        println(all.joinToString("\n") { "${it.channel.name}: live=${it.isLive} uploads=${it.uploads.size} pastLives=${it.uploads.count { u -> u.isPastLive }}" })
    }
}
