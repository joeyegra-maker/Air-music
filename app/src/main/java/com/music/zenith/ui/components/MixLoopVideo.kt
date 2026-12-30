package com.music.zenith.ui.components

import android.content.Context
import android.content.ContextWrapper
import android.graphics.Matrix
import android.os.Handler
import android.os.Looper
import android.view.TextureView
import android.view.View
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import com.music.zenith.ui.screens.LocalMixCoverBackground
import com.music.zenith.ui.screens.mixContrastPalette
import com.music.zenith.ui.screens.mixPalette
import com.music.zenith.ui.screens.mixSeed
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.RawResourceDataSource
import androidx.media3.exoplayer.ExoPlayer
import kotlin.math.max

/** Nama berkas raw (res/raw) yang menyimpan klip loop sebuah mix, atau null bila tidak ada. */
private fun mixClipName(title: String): String? = when (title.trim().lowercase()) {
    "new music mix", "new music" -> "new_music_mix"
    "heavy rotation mix", "heavy rotation" -> "heavy_rotation_mix"
    "your essentials" -> "your_essentials_mix"
    else -> null
}

/**
 * Satu ExoPlayer (satu decoder) per klip, dipakai bersama oleh kartu, cover terbang,
 * dan halaman. Hanya TextureView yang paling akhir terpasang yang menerima frame, dan
 * video berhenti bila tidak ada yang terlihat. Hanya dipakai dari main thread.
 */
@androidx.annotation.OptIn(UnstableApi::class)
private object MixClipPlayers {
    private class Entry(val player: ExoPlayer) {
        var refs = 0
        val views = ArrayList<TextureView>()
        val wanting = HashSet<Any>()
        /** Views whose surface holds a current frame. */
        val ready = HashSet<TextureView>()
        var still: Bitmap? = null
    }

    /** Saves the frame of the view that is playing, uncropped and undistorted. */
    fun capture(resId: Int, view: TextureView) {
        val entry = entries[resId] ?: return
        if (view !== entry.views.lastOrNull() || view !in entry.ready || !view.isAvailable) return
        val size = entry.player.videoSize
        if (size.width <= 0 || size.height <= 0) return
        val scale = minOf(1f, 720f / maxOf(size.width, size.height))
        runCatching {
            val transform = view.getTransform(null)
            view.setTransform(Matrix())
            try {
                view.getBitmap(
                    (size.width * scale).toInt().coerceAtLeast(1),
                    (size.height * scale).toInt().coerceAtLeast(1),
                )
            } finally {
                view.setTransform(transform)
            }
        }.getOrNull()?.let { entry.still = it }
    }

    fun snapshot(resId: Int): Bitmap? {
        val entry = entries[resId] ?: return null
        entry.views.lastOrNull()?.let { capture(resId, it) }
        return entry.still
    }

    fun still(resId: Int): Bitmap? = entries[resId]?.still

    fun rendered(resId: Int, view: TextureView): Boolean {
        val entry = entries[resId] ?: return false
        if (view !== entry.views.lastOrNull()) return false
        entry.ready.add(view)
        return true
    }

    private val entries = HashMap<Int, Entry>()
    private val handler = Handler(Looper.getMainLooper())

    fun acquire(context: Context, resId: Int): ExoPlayer {
        val entry = entries.getOrPut(resId) {
            Entry(
                ExoPlayer.Builder(context.applicationContext).build().apply {
                    volume = 0f
                    repeatMode = Player.REPEAT_MODE_ONE
                    setMediaItem(MediaItem.fromUri(RawResourceDataSource.buildRawResourceUri(resId)))
                    prepare()
                },
            )
        }
        entry.refs++
        return entry.player
    }

    fun release(resId: Int) {
        val entry = entries[resId] ?: return
        entry.refs--
        if (entry.refs > 0) return
        // Ditunda sebentar: kartu -> cover terbang -> halaman tidak perlu menyiapkan decoder ulang.
        handler.postDelayed(
            {
                val current = entries[resId]
                if (current != null && current.refs <= 0) {
                    current.player.release()
                    entries.remove(resId)
                }
            },
            8000L,
        )
    }

    fun attach(resId: Int, view: TextureView) {
        val entry = entries[resId] ?: return
        entry.views.remove(view)
        entry.ready.remove(view)
        entry.views.add(view)
        entry.player.setVideoTextureView(view)
        update(entry)
    }

    fun detach(resId: Int, view: TextureView) {
        val entry = entries[resId] ?: return
        val wasTop = entry.views.lastOrNull() === view
        entry.views.remove(view)
        entry.ready.remove(view)
        if (wasTop) {
            val next = entry.views.lastOrNull()
            if (next != null) {
                // Its old frame is stale: cover it until a new one arrives.
                entry.ready.remove(next)
                (next as? MixClipTextureView)?.onResume?.invoke()
                entry.player.setVideoTextureView(next)
            } else {
                entry.player.clearVideoTextureView(view)
            }
        }
        update(entry)
    }

    fun want(resId: Int, owner: Any, wanted: Boolean) {
        val entry = entries[resId] ?: return
        if (wanted) entry.wanting.add(owner) else entry.wanting.remove(owner)
        update(entry)
    }

    private fun update(entry: Entry) {
        entry.player.playWhenReady = entry.wanting.isNotEmpty() && entry.views.isNotEmpty()
    }
}

/** Reports leaving while its surface can still be read. */
private class MixClipTextureView(
    context: Context,
    private val onLeaving: (TextureView) -> Unit,
) : TextureView(context) {
    var onResume: (() -> Unit)? = null

    override fun onDetachedFromWindow() {
        onLeaving(this)
        super.onDetachedFromWindow()
    }
}

private fun Context.lifecycleOwner(): LifecycleOwner? {
    var current: Context = this
    while (current !is LifecycleOwner && current is ContextWrapper) current = current.baseContext
    return current as? LifecycleOwner
}

/** Memenuhi tampilan dengan klip, dipotong di tengah (seperti ContentScale.Crop). */
private fun fillCrop(view: TextureView, size: VideoSize) {
    val width = view.width.toFloat()
    val height = view.height.toFloat()
    if (width <= 0f || height <= 0f || size.width <= 0 || size.height <= 0) return
    val videoWidth = size.width * size.pixelWidthHeightRatio
    val scale = max(width / videoWidth, height / size.height)
    view.setTransform(
        Matrix().apply {
            setScale(videoWidth * scale / width, size.height * scale / height, width / 2f, height / 2f)
        },
    )
}

/**
 * Memutar klip mp4 sebuah mix tanpa suara dan berulang. Mengembalikan false bila
 * berkas klipnya tidak ada di res/raw, supaya pemanggil memakai latar cairan.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun MixLoopVideo(title: String, playing: Boolean, modifier: Modifier): Boolean {
    val context = LocalContext.current
    val resId = remember(title) {
        mixClipName(title)?.let { context.resources.getIdentifier(it, "raw", context.packageName) } ?: 0
    }
    if (resId == 0) return false

    val player = remember(resId) { MixClipPlayers.acquire(context, resId) }
    DisposableEffect(resId) { onDispose { MixClipPlayers.release(resId) } }
    val owner = remember { Any() }
    val screenHeight = context.resources.displayMetrics.heightPixels
    var onScreen by remember { mutableStateOf(true) }

    var started by remember { mutableStateOf(true) }
    DisposableEffect(context) {
        val owner = context.lifecycleOwner()
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) started = false
            if (event == Lifecycle.Event.ON_START) started = true
        }
        owner?.lifecycle?.addObserver(observer)
        onDispose { owner?.lifecycle?.removeObserver(observer) }
    }
    // Below Android 14 the clip holds its first frame instead of looping.
    val wanted = playing && started && onScreen &&
        android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE
    DisposableEffect(resId, wanted) {
        MixClipPlayers.want(resId, owner, wanted)
        onDispose { MixClipPlayers.want(resId, owner, false) }
    }

    // TextureView bening sampai klip merender frame pertama. Latar cairan statis
    // di bawahnya mengisi jeda itu, lalu klip di-fade masuk.
    var firstFrame by remember(resId) { mutableStateOf(false) }
    LaunchedEffect(resId) {
        kotlinx.coroutines.delay(2500)
        firstFrame = true
    }
    val videoAlpha by animateFloatAsState(
        targetValue = if (firstFrame) 1f else 0f,
        animationSpec = tween(300),
        label = "mixClipFade",
    )
    var still by remember(resId) { mutableStateOf(MixClipPlayers.snapshot(resId)) }
    var stale by remember(resId) { mutableStateOf(false) }
    Box(modifier) {
    val cover = LocalMixCoverBackground.current
    if (cover != null) {
        val palette = remember(title) { mixContrastPalette(mixPalette(title)) }
        cover(palette, false, mixSeed(title), Modifier.matchParentSize())
    }
    still?.let { frame ->
        Image(
            bitmap = frame.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize(),
        )
    }
    key(player) {
        AndroidView(
            factory = { ctx ->
                MixClipTextureView(ctx) { MixClipPlayers.capture(resId, it) }.also { view ->
                    view.onResume = {
                        still = MixClipPlayers.still(resId)
                        stale = true
                    }
                    val sizeListener = object : Player.Listener {
                        override fun onVideoSizeChanged(videoSize: VideoSize) = fillCrop(view, videoSize)
                        override fun onRenderedFirstFrame() {
                            firstFrame = true
                            if (MixClipPlayers.rendered(resId, view)) stale = false
                        }
                    }
                    view.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> fillCrop(view, player.videoSize) }
                    view.addOnAttachStateChangeListener(
                        object : View.OnAttachStateChangeListener {
                            override fun onViewAttachedToWindow(v: View) {
                                player.addListener(sizeListener)
                                MixClipPlayers.attach(resId, view)
                                fillCrop(view, player.videoSize)
                            }

                            override fun onViewDetachedFromWindow(v: View) {
                                player.removeListener(sizeListener)
                                MixClipPlayers.detach(resId, view)
                            }
                        },
                    )
                }
            },
            // 0.01 rather than 0 so the surface keeps being drawn while covered.
            modifier = Modifier.matchParentSize().alpha(
                if (stale) 0.01f else if (still != null) 1f else videoAlpha,
            ).onGloballyPositioned { coords ->
                val bounds = coords.boundsInWindow()
                onScreen = coords.isAttached && bounds.width > 0f && bounds.height > 0f &&
                    bounds.bottom > 0f && bounds.top < screenHeight
            },
        )
    }
    }
    return true
}