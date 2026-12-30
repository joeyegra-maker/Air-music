package com.music.zenith.data.canvas

import android.content.Context
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import okio.Path.Companion.toOkioPath

/**
 * The loader artist and album logos are drawn with: the app's own image loader
 * (same decoders, HTTP client and memory cache) with its disk cache moved to a
 * small folder of its own.
 *
 * Logos used to share the 200 MB image cache with every cover, so a few hundred
 * covers pushed them out (least recently used goes first) and the OS could drop
 * the whole cache directory. Each eviction meant downloading the logo from
 * Supabase again. Here they sit in no-backup storage, away from the covers.
 */
object LogoImageLoader {
    private const val MAX_BYTES = 48L * 1024 * 1024

    @Volatile
    private var loader: ImageLoader? = null

    fun get(context: Context): ImageLoader =
        loader ?: synchronized(this) {
            loader ?: build(context.applicationContext).also { loader = it }
        }

    private fun build(context: Context): ImageLoader =
        SingletonImageLoader.get(context).newBuilder()
            .diskCache {
                DiskCache.Builder()
                    .directory(context.noBackupFilesDir.resolve("logo_cache").toOkioPath())
                    .maxSizeBytes(MAX_BYTES)
                    .build()
            }
            .build()
}