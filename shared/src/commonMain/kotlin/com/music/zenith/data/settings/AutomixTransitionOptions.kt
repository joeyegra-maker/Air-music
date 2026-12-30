package com.music.zenith.data.settings

/** Panjang overlap Automix. AUTO mengikuti planner; lainnya memaksa jumlah bar (phrase mix). */
enum class AutomixTransitionLength(val phraseBars: Int) {
    AUTO(0),
    SHORT(8),
    LONG(16),
}

/** Gaya transisi Automix. AUTO mengikuti planner; lainnya menggantikan gaya hasil planner. */
enum class AutomixTransitionStyle {
    AUTO,
    FILTER,
    CROSSFADE,
    BLEND,
}