package app.radioreplay.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Shared HTTP + JSON helpers for station sources. */
internal object Net {
    val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true; explicitNulls = false }

    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    /** GET [url] as text. On HTTP 429 waits (Retry-After, max 10 s) and retries once. */
    suspend fun get(
        url: String,
        client: OkHttpClient = this.client,
        accept: String = "application/json",
        cookie: String? = null,
    ): String = withContext(Dispatchers.IO) {
        repeat(2) { attempt ->
            val req = Request.Builder().url(url)
                .header("Accept", accept)
                .header("Accept-Language", "fr")
                .header("User-Agent", "Mozilla/5.0 (Linux; Android TV) Mouja/1.0")
                .apply { if (cookie != null) header("Cookie", cookie) }
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.code == 429 && attempt == 0) {
                    val wait = resp.header("Retry-After")?.toLongOrNull()?.coerceIn(1, 10) ?: 3
                    delay(wait * 1000)
                    return@repeat
                }
                if (!resp.isSuccessful) throw IOException("HTTP ${resp.code} for $url")
                return@withContext resp.body?.string() ?: throw IOException("Empty body for $url")
            }
        }
        throw IOException("Too many requests for $url")
    }
}
