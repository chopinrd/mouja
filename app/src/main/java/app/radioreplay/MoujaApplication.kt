package app.radioreplay

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.SvgDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache

/**
 * Image loading tuned for a TV with little RAM: pictures are decoded at the size they are
 * shown (Coil's default), kept as GPU "hardware" bitmaps, the in-memory cache is capped,
 * and everything else is cached on disk so scrolling back never re-downloads.
 */
class MoujaApplication : Application(), ImageLoaderFactory {
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .components { add(SvgDecoder.Factory()) }
            .memoryCache { MemoryCache.Builder(this).maxSizePercent(0.15).build() }
            .diskCache { DiskCache.Builder().directory(cacheDir.resolve("images")).maxSizeBytes(80L * 1024 * 1024).build() }
            .respectCacheHeaders(false)
            .crossfade(120)
            .build()
}
