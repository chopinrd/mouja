package app.radioreplay.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.progressDataStore by preferencesDataStore(name = "progress")

/** Episode info kept locally so "Continuer l'écoute" works without refetching. */
@Serializable
data class RecentEpisode(
    val id: String,
    val stationId: String = "radio2m",
    val showId: String,
    val showName: String,
    val title: String,
    val subtitle: String,
    val imageUrl: String? = null,
    val publishedAt: Long = 0,
    val audioUrl: String,
) {
    fun toEpisode() = Episode(id, showId, title, subtitle, imageUrl, publishedAt, audioUrl)

    companion object {
        fun from(stationId: String, e: Episode, showName: String) =
            RecentEpisode(e.id, stationId, e.showId, showName, e.title, e.subtitle, e.imageUrl, e.publishedAt, e.audioUrl)
    }
}

/** Where each episode was left (ms) and its length, so we can resume and mark listened. */
class ProgressStore(private val context: Context) {

    data class Progress(val positionMs: Long, val durationMs: Long) {
        val finished: Boolean get() = durationMs > 0 && positionMs >= durationMs - 60_000
        val fraction: Float get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    }

    val all: Flow<Map<String, Progress>> = context.progressDataStore.data.map { prefs ->
        val out = mutableMapOf<String, Progress>()
        prefs.asMap().forEach { (key, value) ->
            val name = key.name
            if (name.startsWith(POS)) {
                val id = name.removePrefix(POS)
                val dur = prefs[longPreferencesKey(DUR + id)] ?: 0L
                out[id] = Progress(value as Long, dur)
            }
        }
        out
    }

    /** Most recently played first. */
    val recent: Flow<List<RecentEpisode>> = context.progressDataStore.data.map { prefs ->
        prefs[RECENT]?.let { runCatching { json.decodeFromString<List<RecentEpisode>>(it) }.getOrNull() }.orEmpty()
    }

    /** Favourite keys: "live:<stationId>" or "show:<stationId>/<showId>". */
    val favorites: Flow<Set<String>> = context.progressDataStore.data.map { it[FAVORITES].orEmpty() }

    suspend fun toggleFavorite(key: String) {
        context.progressDataStore.edit { prefs ->
            val cur = prefs[FAVORITES].orEmpty()
            prefs[FAVORITES] = if (key in cur) cur - key else cur + key
        }
    }

    suspend fun get(episodeId: String): Progress? = all.first()[episodeId]

    suspend fun save(episodeId: String, positionMs: Long, durationMs: Long) {
        if (positionMs <= 0) return
        context.progressDataStore.edit {
            it[longPreferencesKey(POS + episodeId)] = positionMs
            if (durationMs > 0) it[longPreferencesKey(DUR + episodeId)] = durationMs
        }
    }

    suspend fun markPlayed(episode: RecentEpisode) {
        context.progressDataStore.edit { prefs ->
            val list = prefs[RECENT]?.let { runCatching { json.decodeFromString<List<RecentEpisode>>(it) }.getOrNull() }.orEmpty()
            val updated = (listOf(episode) + list.filter { it.id != episode.id }).take(MAX_RECENT)
            prefs[RECENT] = json.encodeToString(updated)
        }
    }

    private companion object {
        const val POS = "pos_"
        const val DUR = "dur_"
        const val MAX_RECENT = 20
        val RECENT = stringPreferencesKey("recent_episodes")
        val FAVORITES = stringSetPreferencesKey("favorites")
        val json = Json { ignoreUnknownKeys = true }
    }
}
