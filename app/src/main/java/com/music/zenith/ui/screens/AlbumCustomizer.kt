package com.music.zenith.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.Job
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateValueAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.zenith.data.settings.AppSettings
import androidx.compose.foundation.gestures.detectTapGestures
import com.music.zenith.ui.components.IosSlider
import com.music.zenith.ui.components.IosSwitch
import com.music.zenith.ui.components.popupShade
import com.music.zenith.ui.components.LocalLiquidGlassEnabled
import com.music.zenith.ui.components.isGlassSupported
import com.music.zenith.ui.components.liquidGlass
import com.music.zenith.ui.components.popupGlassClarity
import com.music.zenith.ui.components.popupGlassCustom
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.material3.Icon
import androidx.compose.ui.zIndex
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

internal data class AlbumCustom(
    val logo: String? = null,
    val removeBg: Boolean = true,
    val strength: Float = 0.25f,
    val scale: Float = 1f,
    val x: Float = 0f,
    val y: Float = 0f,
    val iconColor: Int? = null,
    val pageColor: Int? = null,
    /** A video the listener uploaded to play in the album header in place of the cover. */
    val video: String? = null,
    val videoScale: Float = 1f,
    val videoX: Float = 0f,
    val videoY: Float = 0f,
    /** Subtle tilt parallax on the logo; [logoFlip] moves it with the tilt instead of against it. */
    val logo3d: Boolean = false,
    val logoFlip: Boolean = false,
)

private val LOGO_PARALLAX_X = 10.dp
private const val LOGO_PARALLAX_Z = 0.05f

/** Hard-coded on purpose: only sideways movement and a slight push towards the viewer. */
@Composable
internal fun Modifier.logoParallax(data: AlbumCustom?): Modifier {
    val reduce by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val on = data?.logo3d == true && !reduce
    val tilt = rememberTilt(on)
    if (!on) return this
    val direction = if (data?.logoFlip == true) 1f else -1f
    return graphicsLayer {
        val (tx, ty) = tilt.value
        translationX = direction * tx * LOGO_PARALLAX_X.toPx()
        val zoom = 1f + kotlin.math.hypot(tx, ty).coerceAtMost(1f) * LOGO_PARALLAX_Z
        scaleX = zoom
        scaleY = zoom
    }
}

/** Carries the uploaded header video and its placement over to another design. */
internal fun AlbumCustom.keepingVideoOf(o: AlbumCustom) =
    copy(video = o.video, videoScale = o.videoScale, videoX = o.videoX, videoY = o.videoY)

/** A logo kept in the library folder, with the settings it was saved with. */
internal data class SavedLogo(
    val path: String,
    val removeBg: Boolean = true,
    val strength: Float = 0.25f,
    val scale: Float = 1f,
    val x: Float = 0f,
    val y: Float = 0f,
    val iconColor: Int? = null,
    val pageColor: Int? = null,
    /** browseId of the album that owns this entry; empty for an unclaimed old one. */
    val album: String = "",
)

object AlbumCustomizer {
    private const val PREFS = "album_customization"
    private val saved = mutableStateMapOf<String, AlbumCustom>()
    private var loaded = false
    internal var editingId by mutableStateOf<String?>(null)
        private set
    internal var draft by mutableStateOf(AlbumCustom())
    internal var panel by mutableStateOf<(@Composable () -> Unit)?>(null)
    private const val LIB_PREFS = "album_logo_library_meta"

    /** Logos saved before, newest first. Kept apart from [dir], which is wiped of anything unused. */
    internal val library = mutableStateListOf<SavedLogo>()

    internal var picker by mutableStateOf<LogoPicker?>(null)

    @Composable
    fun Overlay() {
        panel?.invoke()
        picker?.let { key(it) { LogoPickerOverlay(it) } }
    }

    internal fun openPicker(
        context: Context,
        id: String,
        title: String,
        anchor: Offset,
        original: @Composable () -> Unit,
    ): Boolean {
        if (editingId != null || picker != null) return false
        ensure(context)
        saved[id]?.let { s -> s.logo?.let { keepLogo(context, it, s, id) } }
        if (library.none { it.album == id }) return false
        val current = saved[id] ?: AlbumCustom()
        val currentName = current.logo?.let { File(it).name }
        val first = if (current.logo == null) {
            current
        } else {
            AlbumCustom(logo3d = current.logo3d, logoFlip = current.logoFlip).keepingVideoOf(current)
        }
        val logos = library.filter { it.album == id }.map { e ->
            if (File(e.path).name == currentName) {
                current
            } else {
                AlbumCustom(e.path, e.removeBg, e.strength, e.scale, e.x, e.y, e.iconColor, e.pageColor)
                    .keepingVideoOf(current)
                    .copy(logo3d = current.logo3d, logoFlip = current.logoFlip)
            }
        }
        val items = listOf(first) + logos
        val start = items.indexOfFirst { it === current }.coerceAtLeast(0)
        picker = LogoPicker(id, title, items, start, original, anchor)
        return true
    }

    internal fun commit(context: Context, p: LogoPicker, index: Int) {
        if (index == p.start) return
        editingId = p.albumId
        draft = p.items[index]
        save(context)
    }

    @Synchronized
    private fun ensure(context: Context) {
        if (loaded) return
        loaded = true
        loadLibrary(context)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).all.forEach { (id, raw) ->
            runCatching {
                val o = JSONObject(raw as String)
                saved[id] = AlbumCustom(
                    logo = o.optString("logo").takeIf { it.isNotBlank() },
                    removeBg = o.optBoolean("removeBg", true),
                    strength = o.optDouble("strength", 0.25).toFloat(),
                    scale = o.optDouble("scale", 1.0).toFloat(),
                    x = o.optDouble("x", 0.0).toFloat(),
                    y = o.optDouble("y", 0.0).toFloat(),
                    iconColor = if (o.has("icon")) o.getInt("icon") else null,
                    pageColor = if (o.has("page")) o.getInt("page") else null,
                    video = o.optString("video").takeIf { it.isNotBlank() && File(it).isFile },
                    logo3d = o.optBoolean("logo3d"),
                    logoFlip = o.optBoolean("logoFlip"),
                    videoScale = o.optDouble("vScale", 1.0).toFloat(),
                    videoX = o.optDouble("vX", 0.0).toFloat(),
                    videoY = o.optDouble("vY", 0.0).toFloat(),
                )
            }
        }
        adoptOldLogos(context)
    }

    /** Hands logos from the old shared library to the albums that are using them. */
    private fun adoptOldLogos(context: Context) {
        if (library.none { it.album.isEmpty() }) return
        val adopted = library.toList().flatMap { e ->
            val owners = if (e.album.isEmpty()) {
                saved.filterValues { s -> s.logo?.let { File(it).name } == File(e.path).name }
            } else {
                emptyMap()
            }
            if (owners.isEmpty()) {
                listOf(e)
            } else {
                owners.map { (id, s) ->
                    SavedLogo(e.path, s.removeBg, s.strength, s.scale, s.x, s.y, s.iconColor, s.pageColor, id)
                }
            }
        }.distinctBy { it.album to it.path }
        if (adopted == library.toList()) return
        library.clear()
        library.addAll(adopted)
        persistLibrary(context)
    }

    internal fun effective(context: Context, id: String): AlbumCustom? {
        ensure(context)
        picker?.takeIf { it.albumId == id }?.let { return it.preview() }
        return if (editingId == id) draft else saved[id]
    }

    fun start(context: Context, id: String) {
        ensure(context)
        // A logo saved before the library existed is kept in it too, so it stays
        // available once another logo replaces it on this album.
        saved[id]?.let { s -> s.logo?.let { keepLogo(context, it, s, id) } }
        draft = saved[id] ?: AlbumCustom()
        editingId = id
    }

    internal fun cancel(context: Context) {
        editingId?.let { ParallaxStore.discard(context, it) }
        editingId = null
        clean(context)
    }

    internal fun save(context: Context) {
        val id = editingId ?: return
        ParallaxStore.commit(context, id)
        val d = draft.let { cur -> cur.logo?.let { cur.copy(logo = keepLogo(context, it, cur, id)) } ?: cur }
        val editor = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        if (d == AlbumCustom()) {
            saved.remove(id)
            editor.remove(id)
        } else {
            saved[id] = d
            val o = JSONObject()
                .put("removeBg", d.removeBg)
                .put("strength", d.strength.toDouble())
                .put("scale", d.scale.toDouble())
                .put("x", d.x.toDouble())
                .put("y", d.y.toDouble())
            d.logo?.let { o.put("logo", it) }
            d.iconColor?.let { o.put("icon", it) }
            d.pageColor?.let { o.put("page", it) }
            o.put("logo3d", d.logo3d).put("logoFlip", d.logoFlip)
            d.video?.let {
                o.put("video", it)
                    .put("vScale", d.videoScale.toDouble())
                    .put("vX", d.videoX.toDouble())
                    .put("vY", d.videoY.toDouble())
            }
            editor.putString(id, o.toString())
        }
        editor.apply()
        editingId = null
        clean(context)
    }

    private fun libDir(context: Context) = File(context.filesDir, "album_logo_library").apply { mkdirs() }

    private fun loadLibrary(context: Context) {
        val raw = context.getSharedPreferences(LIB_PREFS, Context.MODE_PRIVATE).getString("items", null) ?: return
        runCatching {
            val arr = JSONArray(raw)
            val items = (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val path = o.optString("path")
                if (path.isBlank() || !File(path).isFile) return@mapNotNull null
                SavedLogo(
                    path = path,
                    album = o.optString("album"),
                    removeBg = o.optBoolean("removeBg", true),
                    strength = o.optDouble("strength", 0.25).toFloat(),
                    scale = o.optDouble("scale", 1.0).toFloat(),
                    x = o.optDouble("x", 0.0).toFloat(),
                    y = o.optDouble("y", 0.0).toFloat(),
                    iconColor = if (o.has("icon")) o.getInt("icon") else null,
                    pageColor = if (o.has("page")) o.getInt("page") else null,
                )
            }
            library.clear()
            library.addAll(items)
        }
    }

    private fun persistLibrary(context: Context) {
        val arr = JSONArray()
        library.forEach {
            arr.put(
                JSONObject()
                    .put("path", it.path)
                    .put("album", it.album)
                    .put("removeBg", it.removeBg)
                    .put("strength", it.strength.toDouble())
                    .put("scale", it.scale.toDouble())
                    .put("x", it.x.toDouble())
                    .put("y", it.y.toDouble())
                    .apply {
                        it.iconColor?.let { c -> put("icon", c) }
                        it.pageColor?.let { c -> put("page", c) }
                    },
            )
        }
        context.getSharedPreferences(LIB_PREFS, Context.MODE_PRIVATE).edit()
            .putString("items", arr.toString())
            .apply()
    }

    /**
     * Puts [path] in the library folder (copied once, under the same file name) and records
     * the settings it is saved with. Returns the library path, or [path] if the copy failed.
     */
    private fun keepLogo(context: Context, path: String, d: AlbumCustom, album: String): String {
        val dst = File(libDir(context), File(path).name)
        if (dst.absolutePath != File(path).absolutePath && !dst.exists()) {
            runCatching { File(path).copyTo(dst) }
        }
        if (!dst.isFile) return path
        val entry = SavedLogo(
            dst.absolutePath, d.removeBg, d.strength, d.scale, d.x, d.y, d.iconColor, d.pageColor, album,
        )
        val i = library.indexOfFirst { it.path == entry.path && it.album == album }
        when {
            i < 0 -> library.add(0, entry)
            library[i] != entry -> library[i] = entry
            else -> return dst.absolutePath
        }
        persistLibrary(context)
        return dst.absolutePath
    }

    /** Drops a logo from the library; its file goes too unless an album or the open draft still uses it. */
    internal fun removeFromLibrary(context: Context, logo: SavedLogo) {
        library.removeAll { it.path == logo.path && it.album == logo.album }
        persistLibrary(context)
        val path = logo.path
        val unused = library.none { it.path == path } && saved.values.none { it.logo == path }
        if (unused && draft.logo != path) File(path).delete()
    }

    private fun dir(context: Context) = File(context.filesDir, "album_custom").apply { mkdirs() }

    private fun clean(context: Context) {
        val used = saved.values.mapNotNull { it.logo }.toSet()
        dir(context).listFiles()?.forEach { if (it.absolutePath !in used) it.delete() }
        val kept = used + library.map { it.path }
        libDir(context).listFiles()?.forEach { if (it.absolutePath !in kept) it.delete() }
        val usedVideos = saved.values.mapNotNull { it.video }.toSet()
        videoDir(context).listFiles()?.forEach { if (it.absolutePath !in usedVideos) it.delete() }
    }

    internal suspend fun importLogo(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1200) sample *= 2
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            val bitmap = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                ?: return@runCatching null
            val file = File(dir(context), "${UUID.randomUUID()}.png")
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            file.absolutePath
        }.getOrNull()
    }

    private const val VIDEO_MAX_BYTES = 5L * 1024 * 1024

    private fun videoDir(context: Context) = File(context.filesDir, "album_video").apply { mkdirs() }

    /** Copies a picked video into app storage so it keeps playing after the picker's access ends. Null if it failed or is over the size cap. */
    internal suspend fun importVideo(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        val file = File(videoDir(context), "${UUID.randomUUID()}.mp4")
        runCatching {
            var total = 0L
            val input = context.contentResolver.openInputStream(uri)
                ?: throw java.io.IOException("Cannot open video")
            input.use { src ->
                file.outputStream().use { out ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val n = src.read(buffer)
                        if (n < 0) break
                        total += n
                        if (total > VIDEO_MAX_BYTES) throw java.io.IOException("Video too large")
                        out.write(buffer, 0, n)
                    }
                }
            }
            file.absolutePath
        }.getOrElse {
            file.delete()
            null
        }
    }

    private const val DESIGN_FORMAT = "zenith-album-design"
    private const val DESIGN_VERSION = 1
    private const val DESIGN_JSON = "design.json"
    private const val DESIGN_LOGO = "logo.png"
    private const val DESIGN_VIDEO = "video.mp4"
    private const val DESIGN_MAX_JSON = 64 * 1024
    private const val DESIGN_MAX_LOGO = 8 * 1024 * 1024
    private const val DESIGN_MAX_PIXELS = 64_000_000L

    /** Writes [d] (logo, icon colour, page colour and logo placement) to [uri] as one shareable zip. */
    internal suspend fun exportDesign(context: Context, uri: Uri, d: AlbumCustom): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                val logoFile = d.logo?.let { File(it) }?.takeIf { it.isFile }
                val videoFile = d.video?.let { File(it) }?.takeIf { it.isFile }
                val json = JSONObject()
                    .put("format", DESIGN_FORMAT)
                    .put("version", DESIGN_VERSION)
                    .put("hasLogo", logoFile != null)
                    .put("removeBg", d.removeBg)
                    .put("strength", d.strength.toDouble())
                    .put("scale", d.scale.toDouble())
                    .put("x", d.x.toDouble())
                    .put("y", d.y.toDouble())
                    .put("logo3d", d.logo3d)
                    .put("logoFlip", d.logoFlip)
                d.iconColor?.let { json.put("icon", it) }
                d.pageColor?.let { json.put("page", it) }
                json.put("hasVideo", videoFile != null)
                if (videoFile != null) {
                    json.put("vScale", d.videoScale.toDouble())
                        .put("vX", d.videoX.toDouble())
                        .put("vY", d.videoY.toDouble())
                }
                val out = context.contentResolver.openOutputStream(uri) ?: return@runCatching false
                java.util.zip.ZipOutputStream(out.buffered()).use { zip ->
                    zip.putNextEntry(java.util.zip.ZipEntry(DESIGN_JSON))
                    zip.write(json.toString().toByteArray(Charsets.UTF_8))
                    zip.closeEntry()
                    logoFile?.let { f ->
                        zip.putNextEntry(java.util.zip.ZipEntry(DESIGN_LOGO))
                        f.inputStream().use { input -> input.copyTo(zip) }
                        zip.closeEntry()
                    }
                    videoFile?.let { f ->
                        zip.putNextEntry(java.util.zip.ZipEntry(DESIGN_VIDEO))
                        f.inputStream().use { input -> input.copyTo(zip) }
                        zip.closeEntry()
                    }
                    editingId?.let { ParallaxStore.export(context, it, zip) }
                }
                true
            }.getOrDefault(false)
        }

    /** Writes the design to the share folder and opens the system share sheet for it. */
    internal suspend fun shareDesign(context: Context, d: AlbumCustom, fileName: String): Boolean {
        val file = withContext(Dispatchers.IO) {
            File(File(context.cacheDir, "shared").apply { mkdirs() }, fileName)
        }
        if (!exportDesign(context, Uri.fromFile(file), d)) return false
        return runCatching {
            val uri = androidx.core.content.FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file,
            )
            val send = android.content.Intent(android.content.Intent.ACTION_SEND)
                .setType("application/octet-stream")
                .putExtra(android.content.Intent.EXTRA_STREAM, uri)
                .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            context.startActivity(
                android.content.Intent.createChooser(send, null)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.isSuccess
    }

    /** Reads a design file made by [exportDesign]; null when it is not one or is damaged. */
    internal suspend fun importDesign(context: Context, uri: Uri): AlbumCustom? =
        withContext(Dispatchers.IO) {
            runCatching {
                var json: JSONObject? = null
                var logoBytes: ByteArray? = null
                var videoBytes: ByteArray? = null
                var parallaxJson: String? = null
                val parallaxPaths = mutableMapOf<String, String>()
                val input = context.contentResolver.openInputStream(uri) ?: return@runCatching null
                java.util.zip.ZipInputStream(input.buffered()).use { zip ->
                    while (true) {
                        val entry = zip.nextEntry ?: break
                        when (entry.name) {
                            DESIGN_JSON -> json = JSONObject(String(readCapped(zip, DESIGN_MAX_JSON), Charsets.UTF_8))
                            DESIGN_LOGO -> logoBytes = readCapped(zip, DESIGN_MAX_LOGO)
                            DESIGN_VIDEO -> videoBytes = readCapped(zip, VIDEO_MAX_BYTES.toInt())
                            else -> editingId?.let { id ->
                                if (ParallaxStore.isManifest(entry.name)) {
                                    parallaxJson = String(readCapped(zip, DESIGN_MAX_JSON), Charsets.UTF_8)
                                } else if (entry.name in ParallaxStore.entryNames) {
                                    parallaxPaths[entry.name] =
                                        ParallaxStore.unpack(context, id, readCapped(zip, DESIGN_MAX_LOGO))
                                }
                            }
                        }
                        zip.closeEntry()
                    }
                }
                val o = json ?: return@runCatching null
                if (o.optString("format") != DESIGN_FORMAT || o.optInt("version", 0) > DESIGN_VERSION) {
                    return@runCatching null
                }
                val bytes = logoBytes
                val logoPath = if (o.optBoolean("hasLogo") && bytes != null) {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
                    if (bounds.outWidth.toLong() * bounds.outHeight > DESIGN_MAX_PIXELS) return@runCatching null
                    var sample = 1
                    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1200) sample *= 2
                    val options = BitmapFactory.Options().apply { inSampleSize = sample }
                    val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                        ?: return@runCatching null
                    val file = File(dir(context), "${UUID.randomUUID()}.png")
                    file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    file.absolutePath
                } else {
                    null
                }
                val vBytes = videoBytes
                val videoPath = if (o.optBoolean("hasVideo") && vBytes != null && vBytes.isNotEmpty()) {
                    val file = File(videoDir(context), "${UUID.randomUUID()}.mp4")
                    file.writeBytes(vBytes)
                    file.absolutePath
                } else {
                    null
                }
                editingId?.let { id -> parallaxJson?.let { ParallaxStore.stage(id, it, parallaxPaths) } }
                AlbumCustom(
                    logo = logoPath,
                    removeBg = o.optBoolean("removeBg", true),
                    strength = o.optDouble("strength", 0.25).toFloat().coerceIn(0f, 1f),
                    scale = o.optDouble("scale", 1.0).toFloat().coerceIn(0.3f, 4f),
                    x = o.optDouble("x", 0.0).toFloat().coerceIn(-240f, 240f),
                    y = o.optDouble("y", 0.0).toFloat().coerceIn(-460f, 140f),
                    iconColor = if (o.has("icon")) o.getInt("icon") else null,
                    pageColor = if (o.has("page")) o.getInt("page") else null,
                    video = videoPath,
                    logo3d = o.optBoolean("logo3d"),
                    logoFlip = o.optBoolean("logoFlip"),
                    videoScale = o.optDouble("vScale", 1.0).toFloat().coerceIn(0.5f, 3f),
                    videoX = o.optDouble("vX", 0.0).toFloat().coerceIn(-200f, 200f),
                    videoY = o.optDouble("vY", 0.0).toFloat().coerceIn(-300f, 300f),
                )
            }.getOrNull()
        }

    private fun readCapped(input: java.io.InputStream, max: Int): ByteArray {
        val buffer = java.io.ByteArrayOutputStream()
        val chunk = ByteArray(8192)
        while (true) {
            val n = input.read(chunk)
            if (n < 0) break
            buffer.write(chunk, 0, n)
            if (buffer.size() > max) throw java.io.IOException("Design entry too large")
        }
        return buffer.toByteArray()
    }
}

private val customLogoCache = LruCache<String, ImageBitmap>(8)

internal class LogoPicker(
    val albumId: String,
    val title: String,
    val items: List<AlbumCustom>,
    val start: Int,
    val original: @Composable () -> Unit,
    anchor: Offset,
) {
    var anchor by mutableStateOf(anchor)
    var position by mutableFloatStateOf(start.toFloat())
    var target by mutableStateOf<Int?>(null)
    var originalFramed by mutableStateOf(false)
    val shown: Int get() = target ?: start

    private val low: Int get() = position.toInt().coerceIn(0, items.lastIndex)
    private val high: Int get() = (low + 1).coerceAtMost(items.lastIndex)

    fun preview(): AlbumCustom {
        target?.let { return items[it] }
        val t = (position - low).coerceIn(0f, 1f)
        val near = items[position.roundToInt().coerceIn(0, items.lastIndex)]
        fun blend(a: Int?, b: Int?, fallback: Int?): Int? =
            if (a != null && b != null) {
                androidx.compose.ui.graphics.lerp(Color(a), Color(b), t).toArgb()
            } else {
                fallback
            }
        return items[start].copy(
            iconColor = blend(items[low].iconColor, items[high].iconColor, near.iconColor),
            pageColor = blend(items[low].pageColor, items[high].pageColor, near.pageColor),
        )
    }

    fun tintFollowsDrag(): Boolean =
        target == null && items[low].iconColor != null && items[high].iconColor != null
}

internal class LogoPickerHandle(val anchor: Modifier, val press: Modifier)

@Composable
internal fun rememberLogoPickerHandle(
    browseId: String,
    enabled: Boolean,
    title: String,
    originalFramed: Boolean,
    original: @Composable () -> Unit,
): LogoPickerHandle {
    val latestFramed by rememberUpdatedState(originalFramed)
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val latest by rememberUpdatedState(original)
    val center = remember(browseId) { arrayOf(Offset.Zero) }
    if (!enabled) return LogoPickerHandle(Modifier, Modifier)
    val anchor = Modifier
        .onGloballyPositioned { c ->
            center[0] = c.positionInRoot() + Offset(c.size.width / 2f, c.size.height / 2f)
            AlbumCustomizer.picker?.takeIf { it.albumId == browseId }?.anchor = center[0]
        }
        .graphicsLayer { alpha = if (AlbumCustomizer.picker?.albumId == browseId) 0f else 1f }
    val press = Modifier.pointerInput(browseId, title) {
        detectTapGestures(
            onLongPress = {
                val opened = AlbumCustomizer.openPicker(
                    context = context,
                    id = browseId,
                    title = title,
                    anchor = center[0],
                    original = { latest() },
                )
                if (opened) {
                    AlbumCustomizer.picker?.originalFramed = latestFramed
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                }
            },
        )
    }
    return LogoPickerHandle(anchor, press)
}

private fun mixFloat(a: Float, b: Float, t: Float): Float = a + (b - a) * t

/** Size of a logo's bitmap and the box around its visible pixels. */
private class LogoBounds(
    val width: Int,
    val height: Int,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
)

private fun logoBounds(bitmap: Bitmap): LogoBounds {
    val w = bitmap.width
    val h = bitmap.height
    val row = IntArray(w)
    var left = w
    var top = h
    var right = 0
    var bottom = 0
    for (y in 0 until h) {
        bitmap.getPixels(row, 0, w, 0, y, w, 1)
        for (x in 0 until w) {
            if ((row[x] ushr 24) > 16) {
                if (x < left) left = x
                if (x >= right) right = x + 1
                if (y < top) top = y
                if (y >= bottom) bottom = y + 1
            }
        }
    }
    return if (right > left && bottom > top) {
        LogoBounds(w, h, left, top, right, bottom)
    } else {
        LogoBounds(w, h, 0, 0, w, h)
    }
}

@Composable
private fun rememberLogoBounds(data: AlbumCustom): LogoBounds? {
    val path = data.logo ?: return null
    val bounds by produceState<LogoBounds?>(null, path, data.removeBg, data.strength) {
        value = withContext(Dispatchers.Default) {
            runCatching {
                val key = "$path|${data.removeBg}|${if (data.removeBg) data.strength else 0f}"
                val image = customLogoCache.get(key) ?: run {
                    val src = BitmapFactory.decodeFile(path) ?: return@runCatching null
                    val out = if (data.removeBg) removeLogoBackground(src, data.strength) else src
                    out.asImageBitmap().also { customLogoCache.put(key, it) }
                }
                logoBounds(image.asAndroidBitmap())
            }.getOrNull()
        }
    }
    return bounds
}

@Composable
private fun LogoPickerOverlay(picker: LogoPicker) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val reduce by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    var focus by remember { mutableFloatStateOf(0f) }
    var origin by remember { mutableStateOf<Offset?>(null) }
    var width by remember { mutableFloatStateOf(1f) }
    var settle by remember { mutableStateOf<Job?>(null) }
    LaunchedEffect(Unit) {
        if (reduce) {
            focus = 1f
        } else {
            animate(0f, 1f, animationSpec = spring(dampingRatio = 0.8f, stiffness = 380f)) { v, _ -> focus = v }
        }
    }

    fun moveTo(index: Int) {
        if (picker.target != null) return
        val to = index.coerceIn(0, picker.items.lastIndex).toFloat()
        settle?.cancel()
        settle = scope.launch {
            if (reduce) {
                picker.position = to
            } else {
                animate(picker.position, to, animationSpec = spring(dampingRatio = 0.85f, stiffness = 380f)) { v, _ ->
                    picker.position = v
                }
            }
        }
    }

    fun close(edit: Boolean = false) {
        if (picker.target != null) return
        settle?.cancel()
        val index = picker.position.roundToInt().coerceIn(0, picker.items.lastIndex)
        picker.target = index
        AlbumCustomizer.commit(context, picker, index)
        scope.launch {
            val from = picker.position
            val startFocus = focus
            if (!reduce) {
                animate(0f, 1f, animationSpec = tween(280)) { v, _ ->
                    picker.position = mixFloat(from, index.toFloat(), v)
                    focus = startFocus * (1f - v)
                }
            }
            AlbumCustomizer.picker = null
            if (edit) AlbumCustomizer.start(context, picker.albumId)
        }
    }

    BackHandler { close() }

    Box(
        Modifier
            .fillMaxSize()
            .zIndex(2f)
            .onGloballyPositioned {
                origin = it.positionInRoot()
                width = it.size.width.toFloat().coerceAtLeast(1f)
            }
            .background(Color.Black.copy(alpha = 0.25f * focus.coerceIn(0f, 1f)))
            .draggable(
                state = rememberDraggableState { delta ->
                    if (picker.target == null) {
                        picker.position = (picker.position - delta / (width * 0.385f))
                            .coerceIn(0f, picker.items.lastIndex.toFloat())
                    }
                },
                orientation = Orientation.Horizontal,
                onDragStarted = { settle?.cancel() },
                onDragStopped = { velocity ->
                    moveTo((picker.position - velocity / (width * 0.385f) * 0.12f).roundToInt())
                },
            )
            .pointerInput(picker) {
                detectTapGestures { tap ->
                    val center = picker.anchor - (origin ?: Offset.Zero)
                    val dx = tap.x - center.x
                    val onRow = abs(tap.y - (center.y - 40.dp.toPx())) < 90.dp.toPx()
                    if (onRow && abs(dx) > width * 0.27f) {
                        moveTo(picker.position.roundToInt() + if (dx > 0f) 1 else -1)
                    } else {
                        close()
                    }
                }
            },
    ) {
        val buttonOrigin = origin
        if (buttonOrigin != null) {
            val settled = (1f - abs(picker.position - picker.position.roundToInt()) * 3f).coerceIn(0f, 1f)
            Box(
                Modifier
                    .zIndex(1f)
                    .offset {
                        val c = picker.anchor - buttonOrigin
                        androidx.compose.ui.unit.IntOffset(
                            (c.x - 20.dp.toPx()).roundToInt(),
                            (c.y - 145.dp.toPx()).roundToInt(),
                        )
                    }
                    .size(40.dp)
                    .graphicsLayer { alpha = settled * focus.coerceIn(0f, 1f) }
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                    .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                    .clickable(enabled = settled > 0.5f) { close(edit = true) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Tune,
                    contentDescription = "Edit logo",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        picker.items.forEachIndexed { i, item ->
            val d = i - picker.position
            val isShown = i == picker.shown
            if (abs(d) < 2.5f || isShown) {
                key(i) {
                    val near = abs(d).coerceAtMost(1f)
                    val custom = item.logo != null
                    val bounds = if (custom) rememberLogoBounds(item) else null
                    Box(
                        Modifier
                            .zIndex(-abs(d))
                            .layout { measurable, constraints ->
                                val p = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                                val o = origin
                                layout(constraints.maxWidth, constraints.maxHeight) {
                                    if (o != null) {
                                        val c = picker.anchor - o
                                        p.place(
                                            (c.x - p.width / 2f).roundToInt(),
                                            (c.y - p.height / 2f).roundToInt(),
                                        )
                                    }
                                }
                            }
                            .graphicsLayer {
                                val f = focus.coerceIn(0f, 1f)
                                // Fades without an offscreen buffer, which would clip the
                                // parts of a logo drawn outside its slot.
                                compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                                val shrink = mixFloat(1f, 0.42f, near)
                                val rowY = -40.dp.toPx()
                                val arc = abs(d).coerceAtMost(2f) * 28.dp.toPx()
                                val slideX = d * size.width * 0.385f
                                if (custom) {
                                    var fill = 1f
                                    var offX = 0f
                                    var offY = 0f
                                    bounds?.let { b ->
                                        val fit = minOf(size.width * 0.7f / b.width, 96.dp.toPx() / b.height)
                                        fill = minOf(
                                            size.width * 0.54f / ((b.right - b.left) * fit),
                                            110.dp.toPx() / ((b.bottom - b.top) * fit),
                                        )
                                        offX = ((b.left + b.right) / 2f - b.width / 2f) * fit
                                        offY = ((b.top + b.bottom) / 2f - b.height / 2f) * fit
                                    }
                                    val end = fill * shrink
                                    // The image sits above its slot, so scale around the image.
                                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(
                                        0.5f,
                                        1f - 48.dp.toPx() / size.height.coerceAtLeast(1f),
                                    )
                                    scaleX = mixFloat(item.scale, end, f)
                                    scaleY = scaleX
                                    translationX = mixFloat(item.x.dp.toPx(), slideX - end * offX, f)
                                    translationY = mixFloat(
                                        item.y.dp.toPx(),
                                        rowY + 28.dp.toPx() - end * offY + arc,
                                        f,
                                    )
                                } else {
                                    // A framed API logo is drawn upward from its slot.
                                    val lift = if (picker.originalFramed) 54.dp.toPx() else 0f
                                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(
                                        0.5f,
                                        0.5f - lift / size.height.coerceAtLeast(1f),
                                    )
                                    scaleX = mixFloat(1f, 0.62f * shrink, f)
                                    scaleY = scaleX
                                    translationX = mixFloat(0f, slideX, f)
                                    translationY = mixFloat(0f, lift + rowY + arc, f)
                                }
                                val row = if (abs(d) > 2f) 0f else 1f - 0.5f * near
                                alpha = if (isShown) mixFloat(1f, row, f) else row * f
                            },
                    ) {
                        if (custom) {
                            CustomAlbumLogo(
                                browseId = "",
                                data = item.copy(scale = 1f, x = 0f, y = 0f),
                                title = picker.title,
                            )
                        } else {
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                picker.original()
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun glassOn(): Boolean = LocalLiquidGlassEnabled.current && isGlassSupported()

@Composable
private fun jellyOn(): Boolean {
    val reduce by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    return glassOn() && !reduce
}

@Composable
private fun JellyHandle(offset: Animatable<Offset, *>) {
    val scope = rememberCoroutineScope()
    Box(
        Modifier
            .fillMaxWidth()
            .height(22.dp)
            .pointerInput(offset) {
                var raw = Offset.Zero
                val release: () -> Unit = {
                    scope.launch {
                        offset.animateTo(Offset.Zero, spring(dampingRatio = 0.38f, stiffness = 380f))
                    }
                }
                detectDragGestures(
                    onDragStart = { raw = Offset.Zero },
                    onDragEnd = release,
                    onDragCancel = release,
                ) { change, amount ->
                    change.consume()
                    raw += amount
                    val limit = 90.dp.toPx()
                    val target = Offset(
                        raw.x / (1f + kotlin.math.abs(raw.x) / limit),
                        raw.y / (1f + kotlin.math.abs(raw.y) / limit),
                    )
                    scope.launch { offset.snapTo(target) }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(width = 38.dp, height = 5.dp)
                .background(Color.White.copy(alpha = 0.35f), CircleShape),
        )
    }
}

private fun removeLogoBackground(src: Bitmap, strength: Float): Bitmap {
    val w = src.width
    val h = src.height
    val px = IntArray(w * h)
    src.getPixels(px, 0, w, 0, 0, w, h)
    val border = ArrayList<Int>((w + h) * 2)
    for (i in 0 until w) {
        border.add(i)
        border.add((h - 1) * w + i)
    }
    for (j in 0 until h) {
        border.add(j * w)
        border.add(j * w + w - 1)
    }
    val opaque = border.filter { (px[it] ushr 24) > 128 }
    if (opaque.size < border.size / 2) return src
    val dominant = opaque.groupBy { px[it] and 0xF0F0F0 }.maxByOrNull { it.value.size }!!.value
    val r = dominant.sumOf { (px[it] shr 16) and 0xFF } / dominant.size
    val g = dominant.sumOf { (px[it] shr 8) and 0xFF } / dominant.size
    val b = dominant.sumOf { px[it] and 0xFF } / dominant.size
    val limit = 20f + strength * 220f
    val limitSq = limit * limit
    val seen = BooleanArray(px.size)
    val stack = IntArray(px.size)
    var top = 0
    fun visit(i: Int) {
        if (seen[i]) return
        seen[i] = true
        val p = px[i]
        val dr = ((p shr 16) and 0xFF) - r
        val dg = ((p shr 8) and 0xFF) - g
        val db = (p and 0xFF) - b
        if ((p ushr 24) < 16 || dr * dr + dg * dg + db * db <= limitSq) {
            px[i] = p and 0x00FFFFFF
            stack[top++] = i
        }
    }
    fun spread() {
        while (top > 0) {
            val i = stack[--top]
            val x = i % w
            if (x > 0) visit(i - 1)
            if (x < w - 1) visit(i + 1)
            if (i >= w) visit(i - w)
            if (i < px.size - w) visit(i + w)
        }
    }
    border.forEach(::visit)
    spread()
    // Areas closed off by the artwork, such as the inside of O or A. They must be
    // closer to the background colour than the edge fill needs, to spare details.
    val holeLimitSq = limitSq / 4f
    for (i in px.indices) {
        if (seen[i]) continue
        val p = px[i]
        val dr = ((p shr 16) and 0xFF) - r
        val dg = ((p shr 8) and 0xFF) - g
        val db = (p and 0xFF) - b
        if (dr * dr + dg * dg + db * db <= holeLimitSq) {
            visit(i)
            spread()
        }
    }
    return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { it.setPixels(px, 0, w, 0, 0, w, h) }
}

@Composable
internal fun CustomAlbumLogo(
    browseId: String,
    data: AlbumCustom,
    title: String,
    imageModifier: Modifier = Modifier,
) {
    val path = data.logo ?: return
    val key = "$path|${data.removeBg}|${if (data.removeBg) data.strength else 0f}"
    val image by produceState(customLogoCache.get(key), key) {
        value = customLogoCache.get(key) ?: withContext(Dispatchers.Default) {
            runCatching {
                val src = BitmapFactory.decodeFile(path) ?: return@runCatching null
                val out = if (data.removeBg) removeLogoBackground(src, data.strength) else src
                out.asImageBitmap()
            }.getOrNull()
        }?.also { customLogoCache.put(key, it) }
    }
    val editing = AlbumCustomizer.editingId == browseId
    Box(
        modifier = Modifier
            .fillMaxWidth()
            // Takes the same room as an API logo and draws upward over the cover.
            .height(ALBUM_LOGO_SLOT_DP.dp)
            .wrapContentHeight(align = Alignment.Bottom, unbounded = true)
            .height(96.dp)
            .then(
                if (editing) {
                    Modifier
                        .border(1.dp, Color.White.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                        .pointerInput(browseId) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val d = AlbumCustomizer.draft
                                AlbumCustomizer.draft = d.copy(
                                    scale = (d.scale * zoom).coerceIn(0.3f, 4f),
                                    x = (d.x + pan.x / density).coerceIn(-240f, 240f),
                                    y = (d.y + pan.y / density).coerceIn(-460f, 140f),
                                )
                            }
                        }
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        image?.let {
            Image(
                bitmap = it,
                contentDescription = title,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth(0.7f)
                    .fillMaxHeight()
                    .logoParallax(data)
                    .graphicsLayer {
                        scaleX = data.scale
                        scaleY = data.scale
                        translationX = data.x.dp.toPx()
                        translationY = data.y.dp.toPx()
                    }
                    .then(if (editing) Modifier else imageModifier),
            )
        }
    }
}

/** "Positions" -> "Positions.zenithdesign", or "Positions [3D].zenithdesign" when the 3D effect is used. */
private fun designFileName(context: android.content.Context, id: String, title: String): String {
    val clean = title.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "").trim().take(60).trim()
    val parallax = ParallaxStore.get(context, id)
    val tag = if (parallax.on && parallax.layers.isNotEmpty()) " [3D]" else ""
    return "${clean.ifEmpty { "album-design" }}$tag.zenithdesign"
}

@Composable
internal fun AlbumCustomizerHost(browseId: String, title: String = "") {
    val context = LocalContext.current
    DisposableEffect(browseId) {
        onDispose {
            if (AlbumCustomizer.editingId == browseId) AlbumCustomizer.cancel(context)
            if (AlbumCustomizer.picker?.albumId == browseId) AlbumCustomizer.picker = null
        }
    }
    if (AlbumCustomizer.editingId != browseId) return
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                AlbumCustomizer.importLogo(context, uri)?.let {
                    AlbumCustomizer.draft = AlbumCustomizer.draft.copy(logo = it, scale = 1f, x = 0f, y = 0f)
                }
            }
        }
    }
    var importingVideo by remember { mutableStateOf(false) }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                importingVideo = true
                val path = AlbumCustomizer.importVideo(context, uri)
                importingVideo = false
                if (path != null) {
                    AlbumCustomizer.draft = AlbumCustomizer.draft.copy(
                        video = path,
                        videoScale = 1f,
                        videoX = 0f,
                        videoY = 0f,
                    )
                } else {
                    android.widget.Toast.makeText(
                        context,
                        "Could not import video (max 5 MB)",
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        }
    }
    val exporter = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = AlbumCustomizer.exportDesign(context, uri, AlbumCustomizer.draft)
                android.widget.Toast.makeText(
                    context,
                    if (ok) "Design exported" else "Could not export design",
                    android.widget.Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val design = AlbumCustomizer.importDesign(context, uri)
                if (design != null) {
                    AlbumCustomizer.draft =
                        if (design.video != null) design else design.keepingVideoOf(AlbumCustomizer.draft)
                }
                android.widget.Toast.makeText(
                    context,
                    if (design != null) "Design imported" else "Not a valid Zenith design file",
                    android.widget.Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }
    BackHandler { AlbumCustomizer.cancel(context) }
    var edit3d by remember { mutableStateOf(false) }
    if (edit3d) ParallaxEditor(browseId) { edit3d = false }
    var askReset by remember { mutableStateOf(false) }
    if (askReset) {
        ResetDesignDialog(
            onConfirm = {
                AlbumCustomizer.draft = AlbumCustom()
                ParallaxStore.reset(browseId)
                askReset = false
            },
            onDismiss = { askReset = false },
        )
    }
    var tab by remember { mutableIntStateOf(0) }
    var showFile by remember { mutableStateOf(false) }
    var hidden by remember { mutableStateOf(false) }
    val panel: @Composable () -> Unit = {
        Box(Modifier.fillMaxSize().zIndex(1f), contentAlignment = Alignment.BottomEnd) {
        val d = AlbumCustomizer.draft
        val shape = RoundedCornerShape(28.dp)
        val jelly = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
        val jellyEnabled = jellyOn()
        val reduce by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
        val lift by animateDpAsState(
            targetValue = if (hidden) 140.dp else 0.dp,
            animationSpec = if (reduce) snap() else spring(dampingRatio = 0.85f, stiffness = 380f),
            label = "customizerLift",
        )
        Box(
            Modifier
                .navigationBarsPadding()
                .padding(bottom = lift.coerceAtLeast(0.dp))
                .padding(12.dp)
                .graphicsLayer {
                    val o = jelly.value
                    val fx = (kotlin.math.abs(o.x) / size.width.coerceAtLeast(1f)).coerceAtMost(0.25f)
                    val fy = (kotlin.math.abs(o.y) / size.height.coerceAtLeast(1f)).coerceAtMost(0.25f)
                    translationX = o.x
                    translationY = o.y
                    scaleX = 1f + fx * 0.5f - fy * 0.35f
                    scaleY = 1f + fy * 0.5f - fx * 0.35f
                }
                .then(
                    if (glassOn()) {
                        Modifier.liquidGlass(
                            shape,
                            surfaceTint = Color.Black.copy(alpha = 0.45f),
                            clarityOverride = popupGlassClarity(),
                            customOverride = popupGlassCustom(),
                        )
                    } else {
                        Modifier
                            .background(Color(0xE61C1C1E), shape)
                            .border(1.dp, Color.White.copy(alpha = 0.14f), shape)
                    },
                )
                .clip(shape)
                .popupShade()
                .pointerInput(Unit) { detectTapGestures { } }
                .animateContentSize(
                    animationSpec = if (reduce) snap() else spring(dampingRatio = 0.85f, stiffness = 380f),
                ),
        ) {
        if (hidden) {
            Box(
                Modifier
                    .size(56.dp)
                    .clickable { hidden = false },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Tune, contentDescription = "Show customizer", tint = Color.White)
            }
        } else Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            if (jellyEnabled) JellyHandle(jelly)
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 6.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.08f))
                    .padding(3.dp),
            ) {
                listOf("Logo", "Icon color", "Page color", "Canvas").forEachIndexed { index, label ->
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = if (tab == index) 0.24f else 0f))
                            .clickable { tab = index }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            color = Color.White,
                            fontSize = 12.5.sp,
                            maxLines = 1,
                            fontWeight = if (tab == index) {
                                androidx.compose.ui.text.font.FontWeight.Medium
                            } else {
                                androidx.compose.ui.text.font.FontWeight.Normal
                            },
                        )
                    }
                }
            }
            when (tab) {
                0 -> {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        PanelPill(onClick = {
                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }) { Text(if (d.logo == null) "Choose logo" else "Change logo") }
                        if (d.logo != null) {
                            PanelPill(onClick = { AlbumCustomizer.draft = d.copy(logo = null) }) { Text("Remove logo") }
                        }
                    }
                    SavedLogoRow(d)
                    LogoMotionRow(d)
                    if (d.logo != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Auto remove background", color = Color.White, fontSize = 13.sp, modifier = Modifier.weight(1f))
                            if (glassOn()) {
                                IosSwitch(checked = d.removeBg, onCheckedChange = { AlbumCustomizer.draft = AlbumCustomizer.draft.copy(removeBg = it) })
                            } else {
                                Switch(checked = d.removeBg, onCheckedChange = { AlbumCustomizer.draft = d.copy(removeBg = it) })
                            }
                        }
                        if (d.removeBg) {
                            var strength by remember(d.logo, d.strength) { mutableFloatStateOf(d.strength) }
                            CustomSlider("Strength", strength, 0f..1f, { strength = it }, valueLabel = "${(strength * 100).roundToInt()}%") {
                                AlbumCustomizer.draft = AlbumCustomizer.draft.copy(strength = strength)
                            }
                        }
                        CustomSlider(
                            "Size", d.scale, 0.3f..4f, { AlbumCustomizer.draft = d.copy(scale = it) },
                            valueLabel = String.format(java.util.Locale.US, "%.2f×", d.scale),
                        )
                        PositionSlider("X", d.x, -240f..240f) { AlbumCustomizer.draft = d.copy(x = it) }
                        PositionSlider("Y", d.y, -460f..140f) { AlbumCustomizer.draft = d.copy(y = it) }
                    }
                }
                1 -> ColorEditor(d.iconColor) { AlbumCustomizer.draft = AlbumCustomizer.draft.copy(iconColor = it) }
                3 -> {
                    Row(
                        Modifier.fillMaxWidth().padding(top = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        PanelPill(onClick = {
                            videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                        }) { Text(if (d.video == null) "Choose video" else "Change video") }
                        if (d.video != null) {
                            PanelPill(onClick = {
                                AlbumCustomizer.draft = d.copy(video = null, videoScale = 1f, videoX = 0f, videoY = 0f)
                            }) { Text("Remove video") }
                        }
                    }
                    val canvasOn by AppSettings.animatedCanvas.collectAsStateWithLifecycle()
                    Text(
                        text = when {
                            importingVideo -> "Importing video…"
                            !canvasOn -> "Animated canvas is off in Settings, so the video is hidden."
                            else -> "Plays in the album header in place of the cover. Max 5 MB."
                        },
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 6.dp, bottom = 4.dp),
                    )
                    if (d.video != null) {
                        CustomSlider(
                            "Zoom", d.videoScale, 0.5f..3f, { AlbumCustomizer.draft = d.copy(videoScale = it) },
                            valueLabel = String.format(java.util.Locale.US, "%.2f×", d.videoScale),
                        )
                        PositionSlider("X", d.videoX, -200f..200f) { AlbumCustomizer.draft = d.copy(videoX = it) }
                        PositionSlider("Y", d.videoY, -300f..300f) { AlbumCustomizer.draft = d.copy(videoY = it) }
                        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.Center) {
                            PanelPill(onClick = {
                                AlbumCustomizer.draft = d.copy(videoScale = 1f, videoX = 0f, videoY = 0f)
                            }) { Text("Reset position") }
                        }
                    }
                }
                else -> ColorEditor(d.pageColor) { AlbumCustomizer.draft = AlbumCustomizer.draft.copy(pageColor = it) }
            }
            if (showFile) Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                PanelPill(
                    onClick = { importer.launch(arrayOf("*/*")) },
                ) { Text("Import") }
                PanelPill(
                    onClick = { exporter.launch(designFileName(context, browseId, title)) },
                ) { Text("Export") }
                PanelPill(
                    onClick = {
                        scope.launch {
                            val ok = AlbumCustomizer.shareDesign(
                                context,
                                AlbumCustomizer.draft,
                                designFileName(context, browseId, title),
                            )
                            if (!ok) {
                                android.widget.Toast.makeText(
                                    context,
                                    "Could not share design",
                                    android.widget.Toast.LENGTH_SHORT,
                                ).show()
                            }
                        }
                    },
                ) { Text("Share") }
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .height(0.5.dp)
                    .background(Color.White.copy(alpha = 0.14f)),
            )
            Row(
                Modifier.fillMaxWidth().padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PanelPill(onClick = { askReset = true }, subtle = true) { Text("Reset") }
                PanelPill(onClick = { hidden = true }, subtle = true) { Text("Hide") }
                PanelPill(onClick = { edit3d = true }, subtle = true) { Text("3D") }
                PanelPill(onClick = { showFile = !showFile }, subtle = true) {
                    Text(if (showFile) "File ▴" else "File ▾")
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PanelPill(onClick = { AlbumCustomizer.cancel(context) }, modifier = Modifier.weight(1f)) {
                    Text("Cancel")
                }
                PanelPill(
                    onClick = { AlbumCustomizer.save(context) },
                    modifier = Modifier.weight(1f),
                    primary = true,
                ) { Text("Save") }
            }
        }
        }
        }
    }
    val latestPanel by rememberUpdatedState(panel)
    DisposableEffect(Unit) {
        val host: @Composable () -> Unit = { latestPanel() }
        AlbumCustomizer.panel = host
        onDispose {
            if (AlbumCustomizer.panel === host) AlbumCustomizer.panel = null
        }
    }
}

/** White text for the panel's buttons: the theme's blue is lost on the dark glass. */
@Composable
private fun panelButtonColors() = androidx.compose.material3.ButtonDefaults.textButtonColors(
    contentColor = Color.White,
)

/**
 * Pill button for the panel. Default has a tinted fill and hairline ring; [subtle] is a smaller,
 * quieter chip for secondary actions; [primary] is the solid white call to action.
 */
@Composable
private fun PanelPill(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    subtle: Boolean = false,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    val fill = when {
        primary -> Color.White
        subtle -> Color.White.copy(alpha = 0.08f)
        else -> Color.White.copy(alpha = 0.16f)
    }
    val ink = if (primary) Color(0xFF1C1C1E) else Color.White
    Row(
        modifier = modifier
            .heightIn(min = if (subtle) 32.dp else 38.dp)
            .clip(CircleShape)
            .background(fill)
            .then(
                if (primary || subtle) Modifier else Modifier.border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape),
            )
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
            .padding(horizontal = if (subtle) 12.dp else 16.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.material3.LocalContentColor provides ink,
        ) {
            androidx.compose.material3.ProvideTextStyle(
                androidx.compose.ui.text.TextStyle(
                    fontSize = if (subtle) 12.5.sp else 14.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                ),
            ) {
                content()
            }
        }
    }
}

@Composable
private fun LogoMotionRow(d: AlbumCustom) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .padding(start = 14.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("3D logo", color = Color.White, fontSize = 13.sp, modifier = Modifier.weight(1f))
        if (d.logo3d) {
            Row(
                Modifier
                    .padding(end = 10.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.08f))
                    .padding(2.dp),
            ) {
                listOf(false to "−X", true to "+X").forEach { (flip, label) ->
                    Box(
                        Modifier
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = if (d.logoFlip == flip) 0.24f else 0f))
                            .clickable { AlbumCustomizer.draft = AlbumCustomizer.draft.copy(logoFlip = flip) }
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(label, color = Color.White, fontSize = 12.sp)
                    }
                }
            }
        }
        val toggle: (Boolean) -> Unit = { AlbumCustomizer.draft = AlbumCustomizer.draft.copy(logo3d = it) }
        if (glassOn()) {
            IosSwitch(checked = d.logo3d, onCheckedChange = toggle)
        } else {
            Switch(checked = d.logo3d, onCheckedChange = toggle)
        }
    }
}

@Composable
private fun SavedLogoRow(current: AlbumCustom) {
    val items = AlbumCustomizer.library.filter { it.album == AlbumCustomizer.editingId }
    if (items.isEmpty()) return
    Text(
        text = "Saved logos",
        color = Color.White.copy(alpha = 0.7f),
        fontSize = 12.sp,
        modifier = Modifier.padding(top = 4.dp, bottom = 6.dp),
    )
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items.toList().forEach { logo ->
            key(logo.path) { SavedLogoThumb(logo, selected = current.logo == logo.path) }
        }
    }
    Spacer(Modifier.height(6.dp))
}

@Composable
private fun SavedLogoThumb(logo: SavedLogo, selected: Boolean) {
    val context = LocalContext.current
    val image by produceState<ImageBitmap?>(null, logo.path, logo.removeBg, logo.strength) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val src = BitmapFactory.decodeFile(
                    logo.path,
                    BitmapFactory.Options().apply { inSampleSize = 4 },
                ) ?: return@runCatching null
                (if (logo.removeBg) removeLogoBackground(src, logo.strength) else src).asImageBitmap()
            }.getOrNull()
        }
    }
    val shape = RoundedCornerShape(14.dp)
    Box(
        Modifier
            .size(width = 84.dp, height = 56.dp)
            .clip(shape)
            .background(Color.White.copy(alpha = 0.08f), shape)
            .border(
                if (selected) 2.dp else 1.dp,
                if (selected) Color(0xFF0A84FF) else Color.White.copy(alpha = 0.18f),
                shape,
            )
            .pointerInput(logo.path) {
                detectTapGestures {
                    AlbumCustomizer.draft = AlbumCustomizer.draft.copy(
                        logo = logo.path,
                        removeBg = logo.removeBg,
                        strength = logo.strength,
                        scale = logo.scale,
                        x = logo.x,
                        y = logo.y,
                        iconColor = logo.iconColor,
                        pageColor = logo.pageColor,
                    )
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        image?.let {
            Image(
                bitmap = it,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding(6.dp),
            )
        }
        Text(
            text = "×",
            color = Color.White,
            fontSize = 14.sp,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .clip(CircleShape)
                .clickable { AlbumCustomizer.removeFromLibrary(context, logo) }
                .padding(horizontal = 7.dp, vertical = 1.dp),
        )
    }
}

@Composable
private fun CustomSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    valueLabel: String? = null,
    onFinished: () -> Unit = {},
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Color.White, fontSize = 12.sp, modifier = Modifier.width(72.dp))
        if (glassOn()) {
            val finished by rememberUpdatedState(onFinished)
            LaunchedEffect(value) {
                kotlinx.coroutines.delay(250)
                finished()
            }
            IosSlider(
                value = value,
                onValueChange = onChange,
                valueRange = range,
                modifier = Modifier.weight(1f),
            )
        } else {
            Slider(
                value = value,
                onValueChange = onChange,
                onValueChangeFinished = onFinished,
                valueRange = range,
                modifier = Modifier.weight(1f).height(38.dp),
            )
        }
        if (valueLabel != null) {
            Spacer(Modifier.width(8.dp))
            ValueChip(valueLabel)
        }
    }
}

/** Fixed-width numeric readout beside a slider; with [onClick] it is a button. */
@Composable
private fun ValueChip(text: String, highlighted: Boolean = false, onClick: (() -> Unit)? = null) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        Modifier
            .width(56.dp)
            .height(28.dp)
            .clip(shape)
            .background(Color.White.copy(alpha = if (highlighted) 0.26f else 0.10f), shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = Color.White.copy(alpha = if (highlighted) 1f else 0.85f),
            fontSize = 12.sp,
            maxLines = 1,
            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
        )
    }
}

/**
 * Position slider with a live number, a center tick on the track, and a magnetic
 * snap to [center] (with a haptic tick). Tapping the number resets to [center].
 */
@Composable
private fun PositionSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    center: Float = 0f,
    onChange: (Float) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val span = (range.endInclusive - range.start).coerceAtLeast(1e-3f)
    val magnet = span * 0.03f
    val centered = value == center
    val move: (Float) -> Unit = { v ->
        val next = if (abs(v - center) <= magnet) center else v
        if (next == center && value != center) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        onChange(next)
    }
    val glass = glassOn()
    val inset = if (glass) 20.dp else 10.dp
    val tickColor = Color.White.copy(alpha = if (centered) 0.95f else 0.38f)
    val shown = (value - center).roundToInt()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Color.White, fontSize = 12.sp, modifier = Modifier.width(72.dp))
        Box(
            Modifier
                .weight(1f)
                .height(40.dp)
                .drawBehind {
                    val f = ((center - range.start) / span).coerceIn(0f, 1f)
                    val pad = inset.toPx()
                    val x = pad + (size.width - pad * 2f) * f
                    val half = 9.dp.toPx()
                    drawLine(
                        color = tickColor,
                        start = Offset(x, size.height / 2f - half),
                        end = Offset(x, size.height / 2f + half),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            if (glass) {
                IosSlider(value = value, onValueChange = move, valueRange = range)
            } else {
                Slider(
                    value = value,
                    onValueChange = move,
                    valueRange = range,
                    modifier = Modifier.fillMaxWidth().height(38.dp),
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        ValueChip(
            text = if (shown > 0) "+$shown" else "$shown",
            highlighted = centered,
            onClick = {
                if (!centered) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onChange(center)
            },
        )
    }
}

@Composable
private fun ColorEditor(color: Int?, onChange: (Int?) -> Unit) {
    val hsv = remember {
        FloatArray(3).also { android.graphics.Color.colorToHSV(color ?: 0xFF25BDF8.toInt(), it) }
    }
    var h by remember { mutableFloatStateOf(hsv[0]) }
    var s by remember { mutableFloatStateOf(hsv[1]) }
    var v by remember { mutableFloatStateOf(hsv[2]) }
    val change by rememberUpdatedState(onChange)
    fun emit() = change(Color.hsv(h, s, v).toArgb())
    val jelly = jellyOn()
    var pressed by remember { mutableStateOf(false) }
    val rad = Math.toRadians(h.toDouble())
    val thumbTarget = Offset(kotlin.math.cos(rad).toFloat() * s, kotlin.math.sin(rad).toFloat() * s)
    val thumbPos by animateValueAsState(
        targetValue = thumbTarget,
        typeConverter = Offset.VectorConverter,
        animationSpec = if (jelly) spring(dampingRatio = 0.5f, stiffness = 650f) else snap(),
        label = "wheelThumb",
    )
    val lift by animateFloatAsState(
        targetValue = if (pressed && jelly) 1.35f else 1f,
        animationSpec = spring(dampingRatio = 0.4f, stiffness = 500f),
        label = "wheelLift",
    )

    Column(
        Modifier.fillMaxWidth().padding(top = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Canvas(
            Modifier
                .size(190.dp)
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            pressed = event.changes.any { it.pressed }
                        }
                    }
                }
                .pointerInput(Unit) {
                    trackTouch { p ->
                        val radius = size.width / 2f
                        val dx = p.x - radius
                        val dy = p.y - radius
                        val angle = Math.toDegrees(kotlin.math.atan2(dy, dx).toDouble()).toFloat()
                        h = (angle + 360f) % 360f
                        s = (kotlin.math.hypot(dx, dy) / radius).coerceIn(0f, 1f)
                        if (v < 0.15f) v = 1f
                        emit()
                    }
                },
        ) {
            val radius = size.minDimension / 2f
            drawCircle(
                Brush.sweepGradient(
                    listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red),
                ),
            )
            drawCircle(Brush.radialGradient(listOf(Color.White, Color.White.copy(alpha = 0f)), radius = radius))
            drawCircle(Color.Black.copy(alpha = 1f - v))
            val thumb = center + thumbPos * radius
            val lag = (thumbTarget - thumbPos) * radius
            val stretch = (lag.getDistance() / 60.dp.toPx()).coerceAtMost(0.45f)
            val angle = Math.toDegrees(kotlin.math.atan2(lag.y, lag.x).toDouble()).toFloat()
            withTransform({
                rotate(angle, pivot = thumb)
                scale(lift * (1f + stretch), lift * (1f - stretch * 0.5f), pivot = thumb)
            }) {
                drawCircle(Color.hsv(h, s, v), radius = 13.dp.toPx(), center = thumb)
                drawCircle(Color.White, radius = 13.dp.toPx(), center = thumb, style = Stroke(3.dp.toPx()))
            }
        }
        Spacer(Modifier.height(16.dp))
        if (glassOn()) {
            IosSlider(
                value = v,
                onValueChange = {
                    v = it
                    emit()
                },
                valueRange = 0f..1f,
                activeColor = Color.hsv(h, s, 1f),
            )
        } else Canvas(
            Modifier
                .fillMaxWidth()
                .height(32.dp)
                .pointerInput(Unit) {
                    trackTouch { p ->
                        val r = size.height / 2f
                        v = ((p.x - r) / (size.width - 2 * r)).coerceIn(0f, 1f)
                        emit()
                    }
                },
        ) {
            val r = size.height / 2f
            drawRoundRect(
                Brush.horizontalGradient(listOf(Color.Black, Color.hsv(h, s, 1f))),
                cornerRadius = CornerRadius(r),
            )
            val thumb = Offset(r + v * (size.width - 2 * r), r)
            drawCircle(Color.hsv(h, s, v), radius = r - 2.dp.toPx(), center = thumb)
            drawCircle(Color.White, radius = r - 2.dp.toPx(), center = thumb, style = Stroke(3.dp.toPx()))
        }
    }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf(0xFF25BDF8, 0xFFFF375F, 0xFFFF9F0A, 0xFF30D158, 0xFFBF5AF2, 0xFFFFFFFF, 0xFF1C2E40).forEach { raw ->
            Box(
                Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(Color(raw))
                    .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                    .clickable {
                        val out = FloatArray(3)
                        android.graphics.Color.colorToHSV(raw.toInt(), out)
                        h = out[0]
                        s = out[1]
                        v = out[2]
                        change(raw.toInt())
                    },
            )
        }
    }
    PanelPill(
        onClick = { change(null) },
        modifier = Modifier.padding(bottom = 8.dp),
        primary = color == null,
    ) {
        Text(if (color == null) "Auto (active)" else "Use auto")
    }
}

private suspend fun PointerInputScope.trackTouch(onTouch: PointerInputScope.(Offset) -> Unit) {
    awaitEachGesture {
        val down = awaitFirstDown()
        down.consume()
        onTouch(down.position)
        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) break
            change.consume()
            onTouch(change.position)
        }
    }
}
