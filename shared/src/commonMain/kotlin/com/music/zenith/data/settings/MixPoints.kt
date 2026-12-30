package com.music.zenith.data.settings

/**
 * Titik mix pilihan pendengar untuk satu lagu, dalam detik lagu itu sendiri.
 * null berarti titik itu mengikuti Automix.
 */
data class MixPoints(
    /** Lagu ini berakhir (mix keluar) di titik ini. */
    val outSeconds: Double? = null,
    /** Lagu ini mulai diputar dari titik ini saat dimix masuk. */
    val inSeconds: Double? = null,
)