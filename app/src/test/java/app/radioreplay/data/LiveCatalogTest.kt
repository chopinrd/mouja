package app.radioreplay.data

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveCatalogTest {

    @Test
    fun cleansDirectoryNames() {
        assertEquals("Radio plus", LiveCatalog.cleanName("MRC:-Radio plus\t"))
        assertEquals("Medina FM Tarab", LiveCatalog.cleanName("Medina FM Tarab (128 kbps)"))
        assertEquals("Hit Radio Maroc", LiveCatalog.cleanName("MA:-Hit Radio Maroc"))
    }

    @Test
    fun classifiesStations() {
        assertEquals(Category.SPORT, LiveCatalog.classify("Radio Mars", emptyList()))
        assertEquals(Category.AMAZIGH, LiveCatalog.classify("Medina FM Amazigh", listOf("berber amazigh music")))
        assertEquals(Category.CHAABI, LiveCatalog.classify("Tarab Radio", listOf("oldies", "tarab")))
        assertEquals(Category.SPIRITUAL, LiveCatalog.classify("Aziz Mustaphi", listOf("coran", "quran")))
    }

    /** Hits the live Radio Browser API; needs network. */
    @Test
    fun fetchesMoroccanStations() = runTest {
        val all = LiveCatalog.fetch()
        assertTrue("expected 30+ stations, got ${all.size}", all.size >= 30)
        assertTrue(all.all { it.streamUrl.startsWith("http") })
        assertEquals(all.size, all.map { it.name.lowercase() }.toSet().size)
        assertTrue(all.any { it.category == Category.NEWS })
        println("Stations: ${all.size}; per category: " + all.groupingBy { it.category }.eachCount())
    }
}
