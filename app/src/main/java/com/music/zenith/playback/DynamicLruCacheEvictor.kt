package com.music.zenith.playback

import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheEvictor
import androidx.media3.datasource.cache.CacheSpan
import java.util.TreeSet

/**
 * [androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor], except the
 * ceiling is a `var` rather than baked into the constructor.
 *
 * [SimpleCache] can only be opened once per process, so a settings change
 * can't just build a new one with a bigger evictor — this is what lets the
 * limit move without tearing the cache down and reopening it, which would
 * orphan the [CacheDataSource][androidx.media3.datasource.cache.CacheDataSource]
 * the player already holds a reference to.
 *
 * ## Why the opening of a track is treated differently
 *
 * Plain LRU has a pathology here that took a while to see. A track's first
 * bytes are read once, when playback starts, and never touched again; its tail
 * is read continuously as the listener keeps listening. So the head is always
 * the oldest span a track owns, and plain LRU always evicts it first. Measured
 * on the reference device with a full cache: 48 of 170 spans still began at
 * byte 0 — most tracks were sitting on disk almost complete, with their
 * openings gone.
 *
 * That is invisible for playback, which re-fetches whatever it needs. It is
 * fatal for Automix, whose analyzer can only decode from the start of a
 * container: a track holding 95% of itself but nothing at byte 0 reads as
 * entirely uncached, and is silently never analysed. Worse, with the cache at
 * its ceiling a track downloading its own tail could evict its own head while
 * still playing.
 *
 * So head spans are held back from eviction, up to [headBudgetBytes] in total.
 * The budget matters: heads are never re-read, so nothing would ever age them
 * out, and an unbounded exemption would fill the cache with openings. Past the
 * budget the oldest protected head is released back to ordinary LRU, which is
 * both a bound and roughly the right policy — the tracks you played longest ago
 * are the ones least likely to come round again.
 */
@UnstableApi
class DynamicLruCacheEvictor(
    @Volatile var maxBytes: Long,
    /**
     * How far into a track counts as its "head" — the region the analyzer needs
     * contiguously from zero. Sized for lossless, where twelve seconds of audio
     * is a few megabytes; a compressed rendition's head fits many times over.
     */
    private val headBytes: Long = DEFAULT_HEAD_BYTES,
    /** Ceiling on the total held back. See the class doc. */
    private val headBudgetBytes: Long = DEFAULT_HEAD_BUDGET_BYTES,
) : CacheEvictor {

    private val leastRecentlyUsed = TreeSet<CacheSpan>(::compare)

    /**
     * Head spans exempt from eviction, oldest first. Ordered by the same clock
     * as [leastRecentlyUsed] so that releasing one back to ordinary LRU picks
     * the least useful.
     */
    private val protectedHeads = TreeSet<CacheSpan>(::compare)
    private var protectedSize = 0L
    private var currentSize = 0L

    /** The entry written or read most recently; its spans are never the first to go. */
    @Volatile private var activeKey: String? = null

    /** Spans of the entry in use, or touched within [ACTIVE_WINDOW_MS], are evicted only as a last resort. */
    private fun isActive(span: CacheSpan, now: Long): Boolean =
        span.key == activeKey || now - span.lastTouchTimestamp < ACTIVE_WINDOW_MS

    /**
     * Whether the cache entry [key] holds a copy worth keeping over ordinary
     * ones — lossless or Dolby. Such entries are passed over by eviction for as
     * long as anything else can go, and only the last thing to be dropped when
     * nothing else is left, so the ceiling still holds.
     */
    @Volatile var keepKey: ((Cache, String) -> Boolean)? = null

    /** Told when the first span of an entry goes, so a verdict on its format can be forgotten. */
    @Volatile var onHeadRemoved: ((String) -> Unit)? = null

    private fun keeps(cache: Cache, span: CacheSpan): Boolean =
        keepKey?.let { check -> runCatching { check(cache, span.key) }.getOrDefault(false) } ?: false

    /** A span is a head if it starts at the very beginning, or within [headBytes] of it. */
    private fun isHead(span: CacheSpan): Boolean = span.position < headBytes

    override fun requiresCacheSpanTouches() = true

    override fun onCacheInitialized() = Unit

    override fun onStartFile(cache: Cache, key: String, position: Long, length: Long) {
        activeKey = key
        if (length != C.LENGTH_UNSET.toLong()) {
            evictCache(cache, length)
        }
    }

    override fun onSpanAdded(cache: Cache, span: CacheSpan) {
        activeKey = span.key
        if (isHead(span) && protectedSize + span.length <= headBudgetBytes) {
            protectedHeads.add(span)
            protectedSize += span.length
        } else {
            leastRecentlyUsed.add(span)
        }
        currentSize += span.length
        evictCache(cache, 0)
    }

    override fun onSpanRemoved(cache: Cache, span: CacheSpan) {
        if (protectedHeads.remove(span)) {
            protectedSize -= span.length
        } else {
            leastRecentlyUsed.remove(span)
        }
        currentSize -= span.length
        if (span.position == 0L) onHeadRemoved?.invoke(span.key)
    }

    override fun onSpanTouched(cache: Cache, oldSpan: CacheSpan, newSpan: CacheSpan) {
        onSpanRemoved(cache, oldSpan)
        onSpanAdded(cache, newSpan)
    }

    /**
     * Reclaims space right away when [maxBytes] drops, rather than waiting for
     * the next write to notice — otherwise a lowered limit only takes effect
     * whenever the listener next happens to play something.
     */
    fun applyNow(cache: Cache) = evictCache(cache, 0)

    private fun evictCache(cache: Cache, requiredSpace: Long) {
        val now = System.currentTimeMillis()
        while (currentSize + requiredSpace > maxBytes) {
            // 1. Oldest span of an ordinary copy that nobody is using right now.
            val ordinary = leastRecentlyUsed.firstOrNull { !isActive(it, now) && !keeps(cache, it) }
            if (ordinary != null) {
                cache.removeSpan(ordinary)
                continue
            }
            // 2. Protected opening of an ordinary copy that is idle.
            val idleHead = protectedHeads.firstOrNull { !isActive(it, now) && !keeps(cache, it) }
            if (idleHead != null) {
                cache.removeSpan(idleHead)
                continue
            }
            // 3. Only kept (lossless / Dolby) copies or the track in use are left. An idle
            // kept span goes before anything being played or fetched, so a new track can
            // always be cached instead of evicting its own spans as fast as it writes them.
            val idleKept = leastRecentlyUsed.firstOrNull { !isActive(it, now) }
            if (idleKept != null) {
                cache.removeSpan(idleKept)
                continue
            }
            val idleKeptHead = protectedHeads.firstOrNull { !isActive(it, now) }
            if (idleKeptHead != null) {
                cache.removeSpan(idleKeptHead)
                continue
            }
            // 4. Last resort, so the ceiling is still a ceiling.
            val any = leastRecentlyUsed.firstOrNull() ?: protectedHeads.firstOrNull() ?: return
            cache.removeSpan(any)
        }
    }

    private companion object {
        /** Twelve seconds of lossless, comfortably: what the head-only analysis pass reads. */
        const val DEFAULT_HEAD_BYTES = 4L * 1024 * 1024

        /**
         * Total held back from eviction. Roughly a hundred compressed openings,
         * or a couple of dozen lossless ones — enough that a session's worth of
         * tracks stay analysable without meaningfully denting the cache.
         */
        const val DEFAULT_HEAD_BUDGET_BYTES = 96L * 1024 * 1024

        /** How long after its last touch a span still counts as in use. */
        const val ACTIVE_WINDOW_MS = 10L * 60 * 1000

        fun compare(lhs: CacheSpan, rhs: CacheSpan): Int {
            val delta = lhs.lastTouchTimestamp - rhs.lastTouchTimestamp
            return when {
                delta == 0L -> lhs.compareTo(rhs)
                delta < 0L -> -1
                else -> 1
            }
        }
    }
}
