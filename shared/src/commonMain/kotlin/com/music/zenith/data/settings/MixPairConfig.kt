package com.music.zenith.data.settings

import kotlin.math.sqrt

/** Satu titik kurva fader buatan pendengar: [x] posisi dalam transisi 0..1, [y] level volume 0..1. */
data class MixCurvePoint(val x: Float, val y: Float)

/**
 * Nilai kurva di [p] (0..1): interpolasi kubik monoton antar titik, jadi kurva halus
 * tanpa overshoot. Titik harus terurut menurut x.
 */
fun List<MixCurvePoint>.curveAt(p: Float): Float {
    if (isEmpty()) return 1f
    if (size == 1) return first().y
    val x = p.coerceIn(0f, 1f)
    if (x <= first().x) return first().y
    if (x >= last().x) return last().y
    var i = 0
    while (i < size - 2 && x > this[i + 1].x) i++
    val a = this[i]
    val b = this[i + 1]
    val h = b.x - a.x
    if (h <= 1e-6f) return b.y
    fun secant(k: Int): Float = (this[k + 1].y - this[k].y) / (this[k + 1].x - this[k].x).coerceAtLeast(1e-6f)
    fun tangent(k: Int): Float {
        if (k == 0) return secant(0)
        if (k == size - 1) return secant(size - 2)
        val s0 = secant(k - 1)
        val s1 = secant(k)
        return if (s0 * s1 <= 0f) 0f else (s0 + s1) / 2f
    }
    var m0 = tangent(i)
    var m1 = tangent(i + 1)
    val s = secant(i)
    if (s == 0f) {
        m0 = 0f
        m1 = 0f
    } else {
        val a0 = m0 / s
        val b0 = m1 / s
        val r = a0 * a0 + b0 * b0
        if (r > 9f) {
            val t = 3f / sqrt(r)
            m0 = t * a0 * s
            m1 = t * b0 * s
        }
    }
    val t = (x - a.x) / h
    val t2 = t * t
    val t3 = t2 * t
    val y = (2 * t3 - 3 * t2 + 1) * a.y + (t3 - 2 * t2 + t) * h * m0 +
        (-2 * t3 + 3 * t2) * b.y + (t3 - t2) * h * m1
    return y.coerceIn(0f, 1f)
}

/**
 * Pilihan pendengar untuk satu transisi: dari satu lagu ke lagu yang tepat setelahnya.
 * null berarti mengikuti pengaturan Automix global.
 */
data class MixPairConfig(
    /** Panjang overlap dalam bar (2, 4, 8, 16); 0 menyerahkannya ke planner; null mengikuti global. */
    val bars: Int? = null,
    /** Gaya transisi; null mengikuti global. */
    val style: AutomixTransitionStyle? = null,
    /** Kurva fader lagu keluar buatan pendengar; null mengikuti kurva gaya transisi. */
    val fadeOut: List<MixCurvePoint>? = null,
    /** Kurva fader lagu masuk buatan pendengar; null mengikuti kurva gaya transisi. */
    val fadeIn: List<MixCurvePoint>? = null,
    /** Kurva bass (EQ) lagu keluar/masuk: 1 = bass penuh, 0 = bass dipotong; null mengikuti gaya. */
    val eqOut: List<MixCurvePoint>? = null,
    val eqIn: List<MixCurvePoint>? = null,
    /** Kurva filter low-pass lagu keluar/masuk: 1 = terbuka, 0 = tertutup; null mengikuti gaya. */
    val filterOut: List<MixCurvePoint>? = null,
    val filterIn: List<MixCurvePoint>? = null,
    /** Kurva send echo lagu keluar: 0 = tanpa efek; null mengikuti gaya. */
    val effect: List<MixCurvePoint>? = null,
)

/** Garis yang bisa digambar di editor mix. */
enum class MixLane { VOLUME, EQ, FILTER, EFFECT }

/** Kurva buatan pendengar untuk [lane] pada lagu keluar/masuk; null bila belum ada (efek hanya ada di lagu keluar). */
fun MixPairConfig.curveOf(lane: MixLane, outgoing: Boolean): List<MixCurvePoint>? = when (lane) {
    MixLane.VOLUME -> if (outgoing) fadeOut else fadeIn
    MixLane.EQ -> if (outgoing) eqOut else eqIn
    MixLane.FILTER -> if (outgoing) filterOut else filterIn
    MixLane.EFFECT -> if (outgoing) effect else null
}

fun MixPairConfig.withCurve(lane: MixLane, outgoing: Boolean, points: List<MixCurvePoint>?): MixPairConfig = when (lane) {
    MixLane.VOLUME -> if (outgoing) copy(fadeOut = points) else copy(fadeIn = points)
    MixLane.EQ -> if (outgoing) copy(eqOut = points) else copy(eqIn = points)
    MixLane.FILTER -> if (outgoing) copy(filterOut = points) else copy(filterIn = points)
    MixLane.EFFECT -> if (outgoing) copy(effect = points) else this
}

/** Level garis saat belum ada kurva: volume/EQ/filter penuh terbuka, efek mati. */
fun MixLane.restLevel(): Float = if (this == MixLane.EFFECT) 0f else 1f

/**
 * Permintaan editor untuk memutar pratinjau suara transisi [outId]>[inId] mulai [fromSeconds] di lagu
 * keluar; [fromSeconds] null berarti hentikan pratinjau.
 */
data class MixPreviewRequest(val outId: String, val inId: String, val fromSeconds: Double?)

/** Kunci pasangan lagu untuk [MixPairConfig]: "idKeluar>idMasuk". */
fun mixPairKey(outId: String, inId: String): String = "$outId>$inId"

/** Panjang transisi yang bisa dipilih di editor, dalam bar; 0 berarti Auto. */
val MixBarChoices: List<Int> = listOf(0, 2, 4, 8, 16)