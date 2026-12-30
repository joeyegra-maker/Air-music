package com.music.zenith.data.model

/** Key of the Top Picks for You slot on Home. */
const val HOME_SLOT_TOP_PICKS = "slot:top-picks"

/** Key of the Find Your Mood slot on Home. */
const val HOME_SLOT_MOODS = "slot:moods"

/** Key of the Playlists Made for You slot on Home. */
const val HOME_SLOT_MADE_FOR_YOU = "slot:made-for-you"

/** Keys of the fixed rows of the Library tab. Shelves use [homeShelfKey]. */
const val LIBRARY_SLOT_PINNED = "slot:library-pinned"
const val LIBRARY_SLOT_LINKS = "slot:library-links"
const val LIBRARY_SLOT_REPLAY = "slot:library-replay"
const val LIBRARY_SLOT_ON_DEVICE = "slot:library-on-device"

/** Title of the speed dial built from local listening; kept apart from YouTube's Quick picks / Speed dial shelf. */
const val LOCAL_SPEED_DIAL_TITLE = "My speed dial"

private val LISTEN_AGAIN_ALIASES = listOf("Listen again", "Nghe lại", "もう一度聴く", "Dengarkan lagi", "Putar ulang", "다시 듣기")
private val QUICK_PICKS_ALIASES = listOf("Quick picks", "Speed dial", "Panggilan cepat", "Quay số nhanh", "スピードダイヤル", "스피드 다이얼", "Lựa chọn nhanh", "Chọn nhanh đài phát", "クイック ミックス", "Pilihan cepat", "Pilihan singkat", "빠른 선곡", "빠른 선택")

/**
 * A stable key for a feed shelf. The same shelf keeps its key across app
 * languages where its title is known in several, so a saved order survives.
 */
fun homeShelfKey(title: String): String {
    val clean = title.trim().replace('\n', ' ')
    return when {
        LISTEN_AGAIN_ALIASES.any { it.equals(clean, ignoreCase = true) } -> "shelf:listen-again"
        QUICK_PICKS_ALIASES.any { it.equals(clean, ignoreCase = true) } -> "shelf:quick-picks"
        else -> "shelf:" + clean.lowercase()
    }
}

/** One place on Home: where it sits in [HomeLayout.slots] is its position, [hidden] takes it off the page. */
data class HomeSlot(val key: String, val hidden: Boolean = false)

/**
 * The listener's own arrangement of Home. Empty means "not customised": Home
 * keeps its built-in order. Anything the layout has not seen yet goes after
 * everything it has.
 */
data class HomeLayout(val slots: List<HomeSlot> = emptyList()) {
    val isCustom: Boolean get() = slots.isNotEmpty()

    fun isHidden(key: String): Boolean = slots.any { it.key == key && it.hidden }

    /**
     * [items] in the saved order. Items the layout has not seen go last, in the
     * order they came in; saved keys without an item are skipped. Hidden items
     * are dropped unless [dropHidden] is false.
     */
    fun <T> arrange(items: List<T>, dropHidden: Boolean = true, keyOf: (T) -> String): List<T> {
        if (!isCustom) return items
        val position = HashMap<String, Int>()
        slots.forEachIndexed { index, slot -> position.putIfAbsent(slot.key, index) }
        val known = items.filter { keyOf(it) in position }.sortedBy { position.getValue(keyOf(it)) }
        val fresh = items.filter { keyOf(it) !in position }
        return (known + fresh).filterNot { dropHidden && isHidden(keyOf(it)) }
    }

    fun encode(): String = slots.joinToString("\n") { (if (it.hidden) "1" else "0") + it.key }

    companion object {
        val DEFAULT_HOME = HomeLayout(
            listOf(
                HomeSlot(HOME_SLOT_TOP_PICKS),
                HomeSlot("shelf:quick-picks"),
                HomeSlot("shelf:cover dan remix"),
                HomeSlot("shelf:listen-again"),
                HomeSlot(HOME_SLOT_MADE_FOR_YOU),
                HomeSlot("shelf:my speed dial", hidden = true),
                HomeSlot("slot:moods", hidden = true),
                HomeSlot("shelf:fresh finds, old favorites"),
                HomeSlot("shelf:temuan baru, favorit lama"),
                HomeSlot("shelf:recents", hidden = true),
                HomeSlot("shelf:dari koleksi anda"),
                HomeSlot("shelf:lagu trending untuk kamu"),
                HomeSlot("shelf:dari komunitas"),
                HomeSlot("shelf:rilis baru"),
                HomeSlot("shelf:album untuk kamu"),
                HomeSlot("shelf:featured playlists for you"),
                HomeSlot("shelf:albums & singles"),
                HomeSlot("shelf:new albums & singles"),
                HomeSlot("shelf:trending", hidden = true),
                HomeSlot("shelf:covers and remixes"),
                HomeSlot("shelf:from your library"),
                HomeSlot("shelf:from the community"),
                HomeSlot("shelf:trending songs for you"),
                HomeSlot("shelf:your daily discover"),
                HomeSlot("shelf:new releases"),
                HomeSlot("shelf:albums for you"),
                HomeSlot("shelf:mixed for you"),
                HomeSlot("shelf:hip hop hits"),
                HomeSlot("shelf:song mixes"),
                HomeSlot("shelf:trending community playlists"),
                HomeSlot("shelf:pop"),
                HomeSlot("shelf:forgotten favorites"),
                HomeSlot("shelf:live performances"),
                HomeSlot("shelf:indie corner 🎧"),
                HomeSlot("shelf:indie & alternative"),
            ),
        )

        val DEFAULT_LIBRARY = HomeLayout(
            listOf(
                HomeSlot(LIBRARY_SLOT_PINNED),
                HomeSlot(LIBRARY_SLOT_LINKS),
                HomeSlot(LIBRARY_SLOT_ON_DEVICE, hidden = true),
                HomeSlot("shelf:playlists"),
                HomeSlot("shelf:artists"),
                HomeSlot("shelf:podcasts", hidden = true),
                HomeSlot("slot:library-replay", hidden = true),
                HomeSlot("shelf:subscriptions"),
                HomeSlot("shelf:albums"),
            ),
        )

        fun decode(text: String?): HomeLayout = HomeLayout(
            text.orEmpty().lineSequence()
                .filter { it.length > 1 }
                .map { HomeSlot(key = it.substring(1), hidden = it[0] == '1') }
                .distinctBy { it.key }
                .toList(),
        )
    }
}