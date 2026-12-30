package com.music.zenith.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/**
 * Warna aksen dari server (keyColor Apple Music atau accent logo komunitas)
 * untuk halaman artis yang punya logo. Halaman artis mengisinya per browseId;
 * [active] adalah aksen halaman yang sedang tampil, dibaca oleh tombol back,
 * share, tab aktif, dan mini player. Null berarti pakai warna bawaan.
 */
object PageChromeAccent {
    private val accents = mutableStateMapOf<String, Color?>()

    var active by mutableStateOf<Color?>(null)

    fun set(pageId: String, color: Color?) {
        if (accents[pageId] != color) accents[pageId] = color
    }

    fun of(pageId: String): Color? = accents[pageId]
}