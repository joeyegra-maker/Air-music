package com.music.zenith.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

/**
 * Foto header YouTube dan warna halaman artis yang sedang terbuka. Diisi oleh
 * halaman artis hanya saat Apple Music tidak punya art untuk artis itu, dan
 * dibaca "Salin info lagu" supaya preview web persis sama dengan app.
 */
object ArtistPageSnapshot {
    private class Snap(
        val browseId: String,
        val name: String,
        val photoUrl: String,
        val wash: Color,
        val elevated: Color,
        val accent: Color,
    )

    @Volatile
    private var current: Snap? = null

    private val credit = Regex("""\s*(?:,|&|;|\bfeat\.?|\bft\.?)\s*""", RegexOption.IGNORE_CASE)

    fun set(browseId: String, name: String, photoUrl: String, wash: Color, elevated: Color, accent: Color) {
        current = Snap(browseId, name, photoUrl, wash, elevated, accent)
    }

    fun clear(browseId: String) {
        if (current?.browseId == browseId) current = null
    }

    /**
     * Baris tambahan untuk teks salinan, atau "" bila halaman artis yang
     * terbuka bukan artis utama lagu ini.
     */
    fun lines(songArtist: String): String {
        val snap = current ?: return ""
        val primary = songArtist.split(credit).first().trim()
        if (!primary.equals(snap.name.trim(), ignoreCase = true)) return ""
        return "\nFoto: ${snap.photoUrl}\nWarna: ${hex(snap.wash)},${hex(snap.elevated)},${hex(snap.accent)}"
    }

    private class AlbumSnap(val title: String, val coverUrl: String, val wash: Color, val elevated: Color)

    private var album: AlbumSnap? = null

    /** Sampul dan warna album terakhir yang dibuka, disimpan sampai album lain dibuka. */
    fun setAlbum(title: String, coverUrl: String, wash: Color, elevated: Color) {
        album = AlbumSnap(title, coverUrl, wash, elevated)
    }

    fun albumLines(albumTitle: String): String {
        val snap = album ?: return ""
        if (!albumTitle.trim().equals(snap.title.trim(), ignoreCase = true)) return ""
        return "\nAlbumCover: ${snap.coverUrl}\nAlbumColors: ${hex(snap.wash)},${hex(snap.elevated)}"
    }

    private fun hex(color: Color): String = "#%06x".format(color.toArgb() and 0xFFFFFF)
}