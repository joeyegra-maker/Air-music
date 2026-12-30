package com.music.zenith.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.zenith.sharedui.resources.*
import com.music.zenith.ui.player.MeshGradientBackground
import com.music.zenith.ui.player.MeshPalette
import org.jetbrains.compose.resources.stringResource

/*
 * Kartu "Made for You Mix" di Top Picks: latar blob cairan (warna per mix) dan
 * teks ala sampul Apple Music: wordmark kecil di kiri atas, nama mix besar dua
 * baris di bawahnya ("Chill" / "Mix"), dan satu baris artis di kaki kartu.
 */

/**
 * Klip video loop untuk sampul sebuah mix: (judul mix, boleh bergerak, modifier),
 * mengembalikan true bila klip untuk mix itu digambar. Android yang mengisinya.
 */
val LocalMixVideoBackground =
    androidx.compose.runtime.staticCompositionLocalOf<(@Composable (String, Boolean, Modifier) -> Boolean)?> { null }

/** Latar cairan; Android memasok AGSL lewat [LocalMixCoverBackground], lainnya mesh gradient. */
@Composable
fun MixFluidArt(title: String, modifier: Modifier = Modifier) {
    val clip = LocalMixVideoBackground.current
    if (clip != null && clip(title, LocalArtworkMotion.current, modifier)) return
    val palette = remember(title) { mixContrastPalette(mixPalette(title)) }
    val background = LocalMixCoverBackground.current
    val motion = LocalArtworkMotion.current
    if (background != null) {
        background(palette, motion, mixSeed(title), modifier)
    } else {
        MeshGradientBackground(
            palette = remember(palette) { MeshPalette(palette.take(4)) },
            modifier = modifier,
            trackKey = title,
            blurRadius = 32.dp,
        )
    }
}

/**
 * Palet bertingkat gelap-terang untuk kartu Top Picks: dua warna digelapkan dan
 * satu diputihkan, supaya blob cairan punya bayangan dan sorot, bukan satu warna rata.
 * Urutan mengikuti shader: dasar mengambil warna ke-2 dan ke-3, blob berputar di kelimanya.
 */
fun mixContrastPalette(base: List<Color>): List<Color> {
    fun at(i: Int) = base[i % base.size]
    return listOf(
        lerp(at(3), Color.Black, 0.62f),
        at(1),
        lerp(at(2), Color.White, 0.45f),
        at(0),
        lerp(at(0), Color.Black, 0.35f),
    )
}

/**
 * Seed gerak per mix (0..1), stabil dari judulnya: tiap kartu bergerak dan berbayang
 * berbeda, sedangkan kartu, halaman, dan cover terbang untuk mix yang sama tetap kembar.
 * Judul diacak dulu supaya "My Mix 1" dan "My Mix 2" tidak berdekatan nilainya.
 */
fun mixSeed(title: String): Float {
    var h = title.trim().lowercase().hashCode()
    h = h xor (h ushr 16)
    h *= 0x45d9f3b
    h = h xor (h ushr 16)
    h *= 0x45d9f3b
    h = h xor (h ushr 16)
    return ((h and 0x7fffffff) % 1000) / 1000f
}

/** Deskripsi singkat per jenis mix, dipakai kalau mix tidak punya subtitle (daftar artis). */
fun mixDescription(title: String): String {
    val t = title.lowercase()
    return when {
        "new music" in t || "new release" in t -> "Discover new music from artists we think you'll like."
        "chill" in t -> "Laid-back tracks to unwind to, picked from what you love."
        "friends" in t -> "Songs to share with friends, tuned to your taste."
        "get up" in t -> "High-energy tracks to get you moving."
        "favorite" in t -> "The songs you keep coming back to, all in one mix."
        "heavy rotation" in t -> "The songs you have had on repeat lately."
        "essentials" in t -> "The songs that define your taste."
        "replay" in t -> "Your recent listening, ready to play again."
        else -> "A mix made just for you, from the music you love."
    }
}

/** Teks di atas [MixFluidArt]; bayangan lembut menjaga keterbacaan di atas warna terang. */
@Composable
fun MixCoverOverlay(title: String, subtitle: String, modifier: Modifier = Modifier, band: Boolean = true) {
    val (name, tail) = remember(title) { splitMixTitle(title) }
    val style = MaterialTheme.typography.headlineMedium.copy(
        fontSize = 34.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.5).sp,
        shadow = Shadow(Color(0x45000000), Offset(0f, 2f), 12f),
    )
    val madeForYou = stringResource(Res.string.top_pick_made_for_you)
    Box(modifier) {
        // Band gelap di kaki kartu, seperti kartu Top Picks lain.
        if (band) Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(0.40f)
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.45f to Color.Black.copy(alpha = 0.16f),
                        1f to Color.Black.copy(alpha = 0.42f),
                    ),
                ),
        )
        Wordmark(
            logoHeight = 14.dp,
            fontSize = 16.sp,
            color = Color.White,
            gap = 2.dp,
            modifier = Modifier.align(Alignment.TopEnd).padding(top = 12.dp, end = 12.dp),
        )
        Column(
            Modifier.align(Alignment.Center).padding(horizontal = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Tanpa kata "Mix" (New Music, Heavy Rotation): tiap kata satu baris, seperti Apple Music.
            Text(
                text = if (tail == null) name.replace(' ', '\n') else name,
                color = Color.White,
                style = style.copy(fontWeight = FontWeight.Bold),
                textAlign = TextAlign.Center,
                maxLines = if (tail == null) 3 else 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (tail != null) {
                Text(
                    text = tail,
                    color = Color.White.copy(alpha = 0.92f),
                    style = style.copy(fontWeight = FontWeight.Normal),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
        }
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(start = 18.dp, end = 18.dp, bottom = 16.dp),
        ) {
            Text(
                text = madeForYou,
                color = Color.White.copy(alpha = 0.92f),
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 13.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Medium,
                    shadow = Shadow(Color(0x40000000), Offset(0f, 1f), 6f),
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val detail = subtitle.ifBlank { mixDescription(title) }
            if (detail.isNotBlank()) {
                Text(
                    text = detail,
                    color = Color.White.copy(alpha = 0.88f),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 13.sp,
                        lineHeight = 16.sp,
                        shadow = Shadow(Color(0x40000000), Offset(0f, 1f), 6f),
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
