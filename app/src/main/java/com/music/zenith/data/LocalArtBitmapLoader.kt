package com.music.zenith.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.session.BitmapLoader
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import java.io.FileNotFoundException
import java.util.concurrent.Executors

/**
 * Memuat cover untuk notifikasi dan lock screen.
 *
 * Cover lagu lokal berupa `zenith-art:<uri>` atau URI `albumart` lama: keduanya hanya
 * dipahami [LocalArtFetcher] milik Coil, jadi loader bawaan Media3 gagal dan sesi tampil
 * tanpa gambar. Di sini keduanya dibaca lewat [LocalArtFetcher.readBytes]; selain itu
 * diteruskan ke [DataSourceBitmapLoader].
 */
@UnstableApi
class LocalArtBitmapLoader(private val context: Context) : BitmapLoader {
    private val delegate = DataSourceBitmapLoader(context)
    private val executor = MoreExecutors.listeningDecorator(Executors.newSingleThreadExecutor())

    override fun supportsMimeType(mimeType: String): Boolean = delegate.supportsMimeType(mimeType)

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> = delegate.decodeBitmap(data)

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> {
        val art = LocalArt.parse(uri.toString()) ?: return delegate.loadBitmap(uri)
        return executor.submit<Bitmap> {
            val bytes = LocalArtFetcher.readBytes(context, art)
                ?: throw FileNotFoundException("No artwork for ${art.raw}")
            decodeScaled(bytes) ?: throw IllegalStateException("Undecodable artwork for ${art.raw}")
        }
    }

    private fun decodeScaled(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= MAX_PX && bounds.outHeight / (sample * 2) >= MAX_PX) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }

    private companion object {
        const val MAX_PX = 1024
    }
}