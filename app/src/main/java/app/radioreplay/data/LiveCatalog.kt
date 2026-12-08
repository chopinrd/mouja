package app.radioreplay.data

import kotlinx.serialization.Serializable
import java.io.IOException

/** Station families shown as categories in the library. */
enum class Category(val label: String) {
    NEWS("Actualités & débats"),
    SPORT("Sport"),
    CHAABI("Chaabi & Tarab"),
    AMAZIGH("Amazigh"),
    HITS("Hits & Pop"),
    RAP("Rap & Urbain"),
    SPIRITUAL("Coran & Spirituel"),
    OTHER("Autres radios"),
}

/** A live Moroccan radio station from the Radio Browser directory. */
data class LiveStation(
    val id: String,
    val name: String,
    val streamUrl: String,
    val logoUrl: String?,
    val city: String?,
    val tags: List<String>,
    val category: Category,
    val votes: Int,
    /** White logo on transparent: show it on a dark disc instead of a white one. */
    val lightLogo: Boolean = false,
)

/**
 * Every Moroccan station listed on Radio Browser (radio-browser.info), a free, open
 * community directory with a public API meant for apps. Only stations whose stream
 * passed the directory's last check are kept.
 */
object LiveCatalog {
    private val servers = listOf(
        "https://de1.api.radio-browser.info",
        "https://fi1.api.radio-browser.info",
        "https://nl1.api.radio-browser.info",
    )

    suspend fun fetch(): List<LiveStation> {
        var lastError: Exception? = null
        for (server in servers) {
            try {
                val body = Net.get("$server/json/stations/bycountrycodeexact/MA?hidebroken=true&order=votes&reverse=true")
                return parse(Net.json.decodeFromString<List<Dto>>(body))
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw lastError ?: IOException("Radio Browser unreachable")
    }

    internal fun parse(items: List<Dto>): List<LiveStation> =
        items.asSequence()
            .filter { it.lastcheckok != 0 && !it.url_resolved.isNullOrBlank() }
            .map { d ->
                val name = cleanName(d.name.orEmpty())
                val tags = d.tags.orEmpty().split(',').map { it.trim().lowercase() }.filter { it.isNotBlank() }
                LiveStation(
                    id = d.stationuuid ?: d.url_resolved!!,
                    name = name,
                    streamUrl = d.url_resolved!!,
                    logoUrl = d.favicon?.takeIf { it.startsWith("https://") },
                    city = d.state?.takeIf { it.isNotBlank() && it.length < 30 },
                    tags = tags,
                    category = classify(name, tags),
                    votes = d.votes ?: 0,
                )
            }
            .filter { it.name.isNotBlank() }
            // The directory has duplicates (same station added several times): keep the most voted.
            .groupBy { normalize(it.name) }
            .map { (_, same) -> same.maxBy { it.votes } }
            .sortedByDescending { it.votes }

    /** "MRC:-Radio plus\t" -> "Radio plus"; "Medina FM Tarab (128 kbps)" -> "Medina FM Tarab". */
    internal fun cleanName(raw: String): String = raw
        .replace(Regex("^(MA|MRC):-\\s*"), "")
        .replace(Regex("\\(\\d+\\s*kbps\\)", RegexOption.IGNORE_CASE), "")
        .replace(Regex("[©®™]"), "")
        .replace(Regex("\\s+"), " ")
        .trim()

    private fun normalize(name: String) =
        name.lowercase().replace(Regex("[^a-z0-9]"), "").removePrefix("radio")

    /** Key used for bundled logo files (assets/logos/<key>.<ext>); matches design/fetch-logos.ps1. */
    fun logoKey(name: String) = normalize(cleanName(name))

    /** Prefer the logo bundled in the app; fall back to the directory's favicon. */
    fun withLocalLogos(stations: List<LiveStation>, assetFiles: List<String>): List<LiveStation> {
        val byKey = assetFiles.associateBy { it.substringBeforeLast('.') }
        return stations.map { st ->
            val key = logoKey(st.name)
            val file = byKey[key]
            val withLogo = if (file != null) st.copy(logoUrl = "file:///android_asset/logos/$file") else st
            withLogo.copy(lightLogo = key in LIGHT_LOGOS)
        }
    }

    /** Logos that are white on transparent (found by design/fetch-logos.ps1's luminance check). */
    private val LIGHT_LOGOS = setOf("atlanticradio", "yabiladichaabimaroc", "yabiladiazawanamazigh", "yabiladiradio")

    internal fun classify(name: String, tags: List<String>): Category {
        val text = (name + " " + tags.joinToString(" ")).lowercase()
        fun has(vararg words: String) = words.any { text.contains(it) }
        return when {
            has("coran", "quran", "manarat", "islam", "sawt al amal", "sawt alamal", "espoir") -> Category.SPIRITUAL
            has("mars", "sport") -> Category.SPORT
            has("amazigh", "azawan", "achkid", "atbir", "tamazgha", "berb", "yan plus") -> Category.AMAZIGH
            has("rap", "hip hop", "hip-hop", "urban") -> Category.RAP
            has("tarab", "chaabi", "andalou", "malhoun", "fayroz", "oriental", "nostalg", "oldies") -> Category.CHAABI
            has("hit", "pop", "dance", "skyrock", "star", "u radio", "music", "groove") -> Category.HITS
            has("news", "actualit", "talk", "aswat", "med radio", "medi1", "cap radio", "atlantic", "mfm",
                "radio plus", "chada", "medina fm", "culture", "generalist") -> Category.NEWS
            else -> Category.OTHER
        }
    }

    @Serializable
    internal data class Dto(
        val stationuuid: String? = null,
        val name: String? = null,
        val url_resolved: String? = null,
        val favicon: String? = null,
        val tags: String? = null,
        val state: String? = null,
        val votes: Int? = null,
        val lastcheckok: Int? = null,
    )
}
