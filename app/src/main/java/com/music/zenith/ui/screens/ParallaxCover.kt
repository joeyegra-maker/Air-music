package com.music.zenith.ui.screens

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.music.zenith.data.settings.AppSettings
import com.music.zenith.ui.rememberIsForeground
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.zIndex
import com.music.zenith.ui.components.GlassConfirmDialog
import com.music.zenith.ui.components.GlassSegmentedControl
import com.music.zenith.ui.components.IosSlider
import com.music.zenith.ui.components.IosSwitch
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import com.music.zenith.ui.components.IosMenuPlacement
import com.music.zenith.ui.components.IosMenuPopover
import com.music.zenith.ui.components.IosMenuRow
import com.music.zenith.ui.components.IosMenuSeparator
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import com.music.zenith.ui.components.LocalLiquidGlassEnabled
import com.music.zenith.ui.components.backdrop.Backdrop
import com.music.zenith.ui.components.backdrop.backdrops.layerBackdrop
import com.music.zenith.ui.components.backdrop.backdrops.rememberLayerBackdrop
import com.music.zenith.ui.components.isGlassSupported
import com.music.zenith.ui.components.liquidGlass
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

private val EditorBackground = Color(0xFF0E0E10)
private val drawEditorBackdrop: ContentDrawScope.() -> Unit = {
    drawRect(EditorBackground)
    drawContent()
}

/** Width over height of the album header as last laid out, so the preview matches it. */
private var heroAspect by mutableFloatStateOf(0.72f)

internal fun Modifier.reportHeroAspect(): Modifier =
    onSizeChanged { if (it.width > 0 && it.height > 0) heroAspect = it.width.toFloat() / it.height }

private const val MAX_LAYERS = 10

internal data class ParallaxLayer(
    val path: String,
    val alpha: Float = 1f,
    val scale: Float = 1f,
    val x: Float = 0f,
    val y: Float = 0f,
    val individual: Boolean = false,
    val mx: Float = 0f,
    val my: Float = 0f,
    val mz: Float = 0f,
    /** False fills the header and lets the excess hang outside; true shows the whole picture. */
    val fit: Boolean = false,
)

/** Layers run from bottom to top. [base]: 0 bottom, 1 center, 2 top. */
internal data class ParallaxConfig(
    val on: Boolean = true,
    val base: Int = 0,
    val mx: Float = 40f,
    val my: Float = 30f,
    val mz: Float = 0f,
    val layers: List<ParallaxLayer> = emptyList(),
    val particle: ParticleConfig = ParticleConfig(),
)

internal object ParallaxStore {
    private val cache = mutableStateMapOf<String, ParallaxConfig>()

    private fun prefs(context: Context) = context.getSharedPreferences("parallax_cover", Context.MODE_PRIVATE)
    private fun dir(context: Context, id: String) =
        File(context.filesDir, "parallax/${id.hashCode()}").apply { mkdirs() }

    private const val ENTRY_JSON = "parallax.json"

    private const val PARTICLE_ENTRY = "particle_image"

    /** The only image entry names a design file may carry. */
    val entryNames = (0 until MAX_LAYERS).map { "layer_$it" } + PARTICLE_ENTRY

    /** Cover of each open release page, shown behind the editor preview. */
    val art = mutableStateMapOf<String, Any>()

    /** An imported design waiting for the customizer to be saved. */
    private var pending by mutableStateOf<Pair<String, ParallaxConfig>?>(null)

    private fun saved(context: Context, id: String) = cache.getOrPut(id) { load(context, id) }

    fun get(context: Context, id: String): ParallaxConfig =
        pending?.takeIf { it.first == id }?.second ?: saved(context, id)

    private fun load(context: Context, id: String): ParallaxConfig = runCatching {
        decode(JSONObject(prefs(context).getString(id, null)!!)) { path -> path.takeIf { File(it).isFile } }
    }.getOrDefault(ParallaxConfig())

    private fun decode(o: JSONObject, pathOf: (String) -> String?): ParallaxConfig {
        val a = o.getJSONArray("layers")
        fun JSONObject.f(key: String) = getDouble(key).toFloat()
        return ParallaxConfig(
            o.getBoolean("on"), o.getInt("base"), o.f("mx"), o.f("my"), o.f("mz"),
            (0 until minOf(a.length(), MAX_LAYERS)).map { a.getJSONObject(it) }.mapNotNull {
                val path = pathOf(it.getString("path")) ?: return@mapNotNull null
                ParallaxLayer(
                    path, it.f("alpha"), it.f("scale"), it.f("x"), it.f("y"),
                    it.getBoolean("individual"), it.f("mx"), it.f("my"), it.f("mz"),
                    fit = it.optBoolean("fit"),
                )
            },
            decodeParticle(o.optJSONObject("particle"), pathOf),
        )
    }

    private fun decodeParticle(j: JSONObject?, pathOf: (String) -> String?): ParticleConfig {
        if (j == null) return ParticleConfig()
        fun f(key: String, fallback: Float) = j.optDouble(key, fallback.toDouble()).toFloat()
        return ParticleConfig(
            preset = j.optInt("preset").coerceIn(0, ParticlePreset.entries.lastIndex),
            amount = f("amount", 1f).coerceIn(0.1f, 2f),
            size = f("size", 1f).coerceIn(0.2f, 3f),
            speed = f("speed", 1f).coerceIn(0.2f, 3f),
            wind = f("wind", 0f).coerceIn(-1f, 1f),
            motion = j.optInt("motion").coerceIn(0, 3),
            image = j.optString("image").takeIf { it.isNotEmpty() }?.let(pathOf),
        )
    }

    private fun encode(
        c: ParallaxConfig,
        particleImage: String? = c.particle.image,
        pathOf: (Int, ParallaxLayer) -> String,
    ): JSONObject {
        val a = JSONArray()
        c.layers.forEachIndexed { i, it ->
            a.put(
                JSONObject().put("path", pathOf(i, it)).put("alpha", it.alpha).put("scale", it.scale)
                    .put("x", it.x).put("y", it.y).put("individual", it.individual)
                    .put("mx", it.mx).put("my", it.my).put("mz", it.mz).put("fit", it.fit),
            )
        }
        return JSONObject().put("on", c.on).put("base", c.base)
            .put("mx", c.mx).put("my", c.my).put("mz", c.mz).put("layers", a)
            .put(
                "particle",
                JSONObject().put("preset", c.particle.preset).put("amount", c.particle.amount)
                    .put("size", c.particle.size).put("speed", c.particle.speed)
                    .put("wind", c.particle.wind).put("motion", c.particle.motion)
                    .put("image", particleImage),
            )
    }

    fun save(context: Context, id: String, c: ParallaxConfig) {
        prefs(context).edit().putString(id, encode(c) { _, layer -> layer.path }.toString()).apply()
        cache[id] = c
        if (pending?.first == id) pending = null
    }

    private fun newFile(context: Context, id: String) = File(dir(context, id), "${UUID.randomUUID()}.img")

    fun import(context: Context, id: String, uri: Uri): ParallaxLayer? = runCatching {
        val file = newFile(context, id)
        context.contentResolver.openInputStream(uri)!!.use { input -> file.outputStream().use { input.copyTo(it) } }
        ParallaxLayer(file.path)
    }.getOrNull()

    fun export(context: Context, id: String, zip: ZipOutputStream) {
        val c = get(context, id)
        if (c.layers.isEmpty() && c.particle.preset == 0) return
        val image = c.particle.image?.let { File(it) }?.takeIf { it.isFile }
        zip.putNextEntry(ZipEntry(ENTRY_JSON))
        zip.write(
            encode(c, image?.let { PARTICLE_ENTRY }) { i, _ -> entryNames[i] }.toString().toByteArray(Charsets.UTF_8),
        )
        zip.closeEntry()
        image?.let { file ->
            zip.putNextEntry(ZipEntry(PARTICLE_ENTRY))
            file.inputStream().use { it.copyTo(zip) }
            zip.closeEntry()
        }
        c.layers.forEachIndexed { i, layer ->
            zip.putNextEntry(ZipEntry(entryNames[i]))
            File(layer.path).inputStream().use { it.copyTo(zip) }
            zip.closeEntry()
        }
    }

    fun isManifest(name: String) = name == ENTRY_JSON

    /** Writes one layer from a design file; returns its path on this device. */
    fun unpack(context: Context, id: String, bytes: ByteArray): String =
        newFile(context, id).apply { writeBytes(bytes) }.path

    fun stage(id: String, manifest: String, paths: Map<String, String>) {
        runCatching { decode(JSONObject(manifest)) { paths[it] } }.getOrNull()
            ?.takeIf { it.layers.isNotEmpty() || it.particle.preset != 0 }
            ?.let { pending = id to it }
    }

    /** Staged like an import: the layers only go away once the customizer is saved. */
    fun reset(id: String) {
        pending = id to ParallaxConfig()
    }

    fun commit(context: Context, id: String) {
        pending?.takeIf { it.first == id }?.let { save(context, id, it.second) }
        clean(context, id)
    }

    fun discard(context: Context, id: String) {
        if (pending?.first == id) pending = null
        clean(context, id)
    }

    /** Drops files used by neither the saved design nor a pending import. */
    fun clean(context: Context, id: String) {
        val configs = listOf(saved(context, id), get(context, id))
        val used = configs.flatMap { c -> c.layers.map { it.path } + listOfNotNull(c.particle.image) }.toSet()
        dir(context, id).listFiles()?.filter { it.path !in used }?.forEach { it.delete() }
    }
}

/** Device tilt in -1..1, slowly re-centred on however the phone is being held. */
@Composable
internal fun rememberTilt(enabled: Boolean): State<Pair<Float, Float>> {
    val context = LocalContext.current
    val tilt = remember { mutableStateOf(0f to 0f) }
    val active = enabled && rememberIsForeground()
    DisposableEffect(active) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = manager.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        var baseX = Float.NaN
        var baseY = 0f
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val rx = event.values[0] / 9.81f
                val ry = event.values[1] / 9.81f
                if (baseX.isNaN()) { baseX = rx; baseY = ry }
                baseX += (rx - baseX) * 0.01f
                baseY += (ry - baseY) * 0.01f
                val (x, y) = tilt.value
                tilt.value = x + (((rx - baseX) * 3f).coerceIn(-1f, 1f) - x) * 0.15f to
                    y + (((ry - baseY) * 3f).coerceIn(-1f, 1f) - y) * 0.15f
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (active && sensor != null) manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        onDispose {
            manager.unregisterListener(listener)
            tilt.value = 0f to 0f
        }
    }
    return tilt
}

@Composable
internal fun ParallaxLayers(config: ParallaxConfig, modifier: Modifier = Modifier) {
    val reduce by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val tilt = rememberTilt((config.on || config.particle.preset != 0) && !reduce)
    Box(modifier.clipToBounds()) {
        val last = (config.layers.size - 1).coerceAtLeast(1)
        val base = last * config.base / 2f
        config.layers.forEachIndexed { index, layer ->
            val depth = (index - base) / last
            val mx = if (layer.individual) layer.mx else config.mx * depth
            val my = if (layer.individual) layer.my else config.my * depth
            val mz = if (layer.individual) layer.mz else config.mz * depth
            var aspect by remember(layer.path) { mutableStateOf<Float?>(null) }
            AsyncImage(
                model = File(layer.path),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onSuccess = {
                    val image = it.painter.intrinsicSize
                    if (image.width > 0f && image.height > 0f) aspect = image.width / image.height
                },
                modifier = Modifier.matchParentSize()
                    .graphicsLayer {
                        val (tx, ty) = if (config.on) tilt.value else 0f to 0f
                        // 1.1 is the overscan that keeps edges out of sight while moving.
                        val s = 1.1f * layer.scale * (1f + hypot(tx, ty) * mz / 100f * 0.06f)
                        scaleX = s
                        scaleY = s
                        alpha = layer.alpha
                        // An offscreen alpha buffer would cut the picture at the header's bounds.
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                        translationX = layer.x * size.width - tx * mx / 100f * 0.08f * size.width
                        translationY = layer.y * size.height + ty * my / 100f * 0.08f * size.width
                    }
                    // Sized to the picture's own shape, so nothing is cropped away before it moves.
                    .layout { measurable, constraints ->
                        val boxWidth = constraints.maxWidth
                        val boxHeight = constraints.maxHeight
                        val ratio = aspect ?: (boxWidth.toFloat() / boxHeight.coerceAtLeast(1))
                        val fromHeight = boxHeight * ratio
                        val width = if (layer.fit) {
                            minOf(boxWidth.toFloat(), fromHeight)
                        } else {
                            maxOf(boxWidth.toFloat(), fromHeight)
                        }
                        val placeable = measurable.measure(
                            Constraints.fixed(width.roundToInt(), (width / ratio).roundToInt()),
                        )
                        layout(boxWidth, boxHeight) {
                            placeable.place((boxWidth - placeable.width) / 2, (boxHeight - placeable.height) / 2)
                        }
                    },
            )
        }
        ParticleField(config.particle, { tilt.value.first }, !reduce, Modifier.matchParentSize())
    }
}

@Composable
internal fun ParallaxEditor(id: String, onClose: () -> Unit) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val start = remember(id) { ParallaxStore.get(context, id) }
    var cfg by remember { mutableStateOf(start) }
    val history = remember { mutableStateListOf(start) }
    var pos by remember { mutableIntStateOf(0) }
    var selected by remember { mutableIntStateOf(0) }
    var tab by remember { mutableIntStateOf(0) }
    var presetOpen by remember { mutableStateOf(false) }
    var presetAnchor by remember { mutableStateOf<Rect?>(null) }
    var confirm by remember { mutableStateOf(false) }
    var panelShown by remember { mutableStateOf(true) }
    var dragged by remember { mutableStateOf<String?>(null) }
    var dragX by remember { mutableFloatStateOf(0f) }
    val slot = with(LocalDensity.current) { 82.dp.toPx() }

    fun record() {
        if (history[pos] == cfg) return
        while (history.lastIndex > pos) history.removeAt(history.lastIndex)
        history.add(cfg)
        pos++
    }
    fun edit(change: (ParallaxLayer) -> ParallaxLayer) {
        cfg = cfg.copy(layers = cfg.layers.mapIndexed { i, l -> if (i == selected) change(l) else l })
    }
    fun swap(from: Int, to: Int) {
        cfg = cfg.copy(layers = cfg.layers.toMutableList().apply { add(to, removeAt(from)) })
        selected = to
    }
    fun remove(path: String) {
        val index = cfg.layers.indexOfFirst { it.path == path }
        cfg = cfg.copy(layers = cfg.layers.filterNot { it.path == path })
        if (index < selected || selected > cfg.layers.lastIndex) selected = (selected - 1).coerceAtLeast(0)
        record()
    }
    fun close() {
        ParallaxStore.clean(context, id)
        onClose()
    }
    fun leave() {
        if (cfg == start) close() else confirm = true
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        val added = uris.take(MAX_LAYERS - cfg.layers.size).mapNotNull { ParallaxStore.import(context, id, it) }
        if (added.isNotEmpty()) {
            selected = cfg.layers.size
            cfg = cfg.copy(layers = cfg.layers + added)
            record()
        }
    }

    val particlePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { ParallaxStore.import(context, id, it) }?.let {
            cfg = cfg.copy(
                particle = cfg.particle.copy(preset = ParticlePreset.IMAGE.ordinal, image = it.path),
            )
            record()
        }
    }

    Dialog(
        onDismissRequest = { leave() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        MaterialTheme(colorScheme = darkColorScheme()) {
            CompositionLocalProvider(LocalContentColor provides Color.White) {
                val backdrop = rememberLayerBackdrop(onDraw = drawEditorBackdrop)
                Box(Modifier.fillMaxSize().background(EditorBackground)) {
                    // The preview runs edge to edge at the top, as the album page draws it.
                    Box(Modifier.fillMaxSize().layerBackdrop(backdrop)) {
                        Box(Modifier.fillMaxWidth().aspectRatio(heroAspect)) {
                            ParallaxStore.art[id]?.let {
                                AsyncImage(
                                    model = it,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.matchParentSize(),
                                )
                            }
                            ParallaxLayers(
                                cfg,
                                Modifier.matchParentSize()
                                    .pointerInput(Unit) {
                                        detectTransformGestures { _, pan, zoom, _ ->
                                            edit {
                                                it.copy(
                                                    x = (it.x + pan.x / size.width).coerceIn(-1f, 1f),
                                                    y = (it.y + pan.y / size.height).coerceIn(-1f, 1f),
                                                    scale = (it.scale * zoom).coerceIn(0.2f, 4f),
                                                )
                                            }
                                        }
                                    }
                                    .recordOnRelease { record() },
                            )
                            Box(
                                Modifier.matchParentSize().background(
                                    Brush.verticalGradient(0.65f to Color.Transparent, 1f to EditorBackground),
                                ),
                            )
                            if (cfg.layers.isEmpty() && cfg.particle.preset == 0) {
                                Text("Add transparent PNG layers, bottom first", Modifier.align(Alignment.Center))
                            }
                        }
                    }

                    Row(
                        Modifier.fillMaxWidth().statusBarsPadding().padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        GlassIcon(backdrop, Icons.Rounded.Close, "Cancel") { leave() }
                        Spacer(Modifier.weight(1f))
                        GlassIcon(backdrop, Icons.AutoMirrored.Rounded.Undo, "Undo", pos > 0) { cfg = history[--pos] }
                        GlassIcon(backdrop, Icons.AutoMirrored.Rounded.Redo, "Redo", pos < history.lastIndex) {
                            cfg = history[++pos]
                        }
                        GlassIcon(
                            backdrop,
                            if (panelShown) Icons.Rounded.KeyboardArrowDown else Icons.Rounded.KeyboardArrowUp,
                            "Toggle controls",
                        ) { panelShown = !panelShown }
                        Spacer(Modifier.weight(1f))
                        GlassIcon(backdrop, Icons.Rounded.Check, "Save") {
                            ParallaxStore.save(context, id, cfg)
                            close()
                        }
                    }

                    Box(Modifier.fillMaxSize().zIndex(2f)) {
                        IosMenuPopover(
                            item = if (presetOpen) Unit else null,
                            anchor = presetAnchor,
                            onDismiss = { presetOpen = false },
                            backdrop = backdrop,
                            placement = IosMenuPlacement.AboveStart,
                        ) {
                            ParticleMenu(cfg.particle.kind) { preset ->
                                presetOpen = false
                                if (preset == ParticlePreset.IMAGE && cfg.particle.image == null) {
                                    particlePicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                    )
                                } else {
                                    cfg = cfg.copy(particle = cfg.particle.copy(preset = preset.ordinal))
                                    record()
                                }
                            }
                        }
                    }

                    if (panelShown) {
                        Column(
                            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(10.dp)
                                .widthIn(max = 520.dp).fillMaxWidth()
                                .editorGlass(RoundedCornerShape(30.dp), backdrop)
                                .pointerInput(Unit) { detectTapGestures { } }
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                cfg.layers.forEachIndexed { i, layer ->
                                    key(layer.path) {
                                        Box(
                                            Modifier.size(72.dp)
                                                .zIndex(if (dragged == layer.path) 1f else 0f)
                                                .graphicsLayer {
                                                    if (dragged == layer.path) {
                                                        translationX = dragX
                                                        scaleX = 1.12f
                                                        scaleY = 1.12f
                                                    }
                                                }
                                                .pointerInput(layer.path) {
                                                    detectDragGesturesAfterLongPress(
                                                        onDragStart = {
                                                            dragged = layer.path
                                                            dragX = 0f
                                                            selected = cfg.layers.indexOfFirst { it.path == layer.path }
                                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        },
                                                        onDragEnd = { dragged = null; record() },
                                                        onDragCancel = { dragged = null; record() },
                                                    ) { change, amount ->
                                                        change.consume()
                                                        dragX += amount.x
                                                        val from = cfg.layers.indexOfFirst { it.path == layer.path }
                                                        if (dragX > slot / 2 && from < cfg.layers.lastIndex) {
                                                            swap(from, from + 1)
                                                            dragX -= slot
                                                        } else if (dragX < -slot / 2 && from > 0) {
                                                            swap(from, from - 1)
                                                            dragX += slot
                                                        }
                                                    }
                                                },
                                        ) {
                                            AsyncImage(
                                                model = File(layer.path),
                                                contentDescription = "Layer ${i + 1}",
                                                modifier = Modifier.align(Alignment.BottomStart).size(64.dp)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .background(Color.White.copy(alpha = 0.12f))
                                                    .border(
                                                        2.dp,
                                                        if (i == selected) Color.White else Color.Transparent,
                                                        RoundedCornerShape(14.dp),
                                                    )
                                                    .clickable { selected = i },
                                            )
                                            Box(
                                                Modifier.align(Alignment.TopEnd).size(22.dp).clip(CircleShape)
                                                    .background(Color(0xFFFF453A))
                                                    .clickable { remove(layer.path) },
                                                contentAlignment = Alignment.Center,
                                            ) { Icon(Icons.Rounded.Remove, "Delete layer", Modifier.size(16.dp)) }
                                        }
                                    }
                                }
                                if (cfg.layers.size < MAX_LAYERS) {
                                    GlassIcon(backdrop, Icons.Rounded.Add, "Add layer") {
                                        picker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                        )
                                    }
                                }
                            }
                            GlassSegmentedControl(
                                listOf("Layer", "Motion", "Particle"),
                                tab,
                                { tab = it },
                                Modifier.fillMaxWidth(),
                            )
                            Column(Modifier.heightIn(max = 190.dp).verticalScroll(rememberScrollState())) {
                                val layer = cfg.layers.getOrNull(selected)
                                if (tab == 0 && layer != null) {
                                    ParallaxSlider("Opacity", layer.alpha * 100, 0f..100f, ::record) { v ->
                                        edit { it.copy(alpha = v / 100) }
                                    }
                                    ParallaxSlider("Size", layer.scale * 100, 20f..400f, ::record) { v ->
                                        edit { it.copy(scale = v / 100) }
                                    }
                                    SwitchRow("Show full image", layer.fit) { v ->
                                        edit { it.copy(fit = v) }
                                        record()
                                    }
                                    SwitchRow("Own motion", layer.individual) { v ->
                                        edit { it.copy(individual = v) }
                                        record()
                                    }
                                    if (layer.individual) {
                                        ParallaxSlider("X movement", layer.mx, -100f..100f, ::record) { v -> edit { it.copy(mx = v) } }
                                        ParallaxSlider("Y movement", layer.my, -100f..100f, ::record) { v -> edit { it.copy(my = v) } }
                                        ParallaxSlider("Z movement", layer.mz, -100f..100f, ::record) { v -> edit { it.copy(mz = v) } }
                                    }
                                } else if (tab == 1) {
                                    SwitchRow("3D effect", cfg.on) { cfg = cfg.copy(on = it); record() }
                                    GlassSegmentedControl(
                                        listOf("Bottom", "Center", "Top"),
                                        cfg.base,
                                        { cfg = cfg.copy(base = it); record() },
                                        Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                    )
                                    ParallaxSlider("X movement", cfg.mx, -100f..100f, ::record) { cfg = cfg.copy(mx = it) }
                                    ParallaxSlider("Y movement", cfg.my, -100f..100f, ::record) { cfg = cfg.copy(my = it) }
                                    ParallaxSlider("Z movement", cfg.mz, -100f..100f, ::record) { cfg = cfg.copy(mz = it) }
                                } else if (tab == 2) {
                                    ParticleControls(
                                        cfg.particle,
                                        onPick = {
                                            particlePicker.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                            )
                                        },
                                        onDone = ::record,
                                        onMenu = {
                                            presetAnchor = it
                                            presetOpen = true
                                        },
                                    ) { cfg = cfg.copy(particle = it) }
                                }
                            }
                        }
                    }
                }
            }
            if (confirm) {
                GlassConfirmDialog(
                    title = "Discard changes?",
                    message = "Your unsaved 3D edits will be lost.",
                    confirmLabel = "Discard",
                    dismissLabel = "Keep editing",
                    onConfirm = { close() },
                    onDismiss = { confirm = false },
                    destructive = true,
                )
            }
        }
    }
}

/** The app's liquid glass over [backdrop], or a solid slab where glass is off or unsupported. */
@Composable
private fun Modifier.editorGlass(shape: RoundedCornerShape, backdrop: Backdrop): Modifier =
    if (LocalLiquidGlassEnabled.current && isGlassSupported()) {
        liquidGlass(shape = shape, source = backdrop)
    } else {
        background(Color(0xEB1C1C1E), shape).border(0.5.dp, Color.White.copy(alpha = 0.1f), shape)
    }

@Composable
private fun GlassIcon(
    backdrop: Backdrop,
    icon: ImageVector,
    label: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        Modifier.size(46.dp).editorGlass(RoundedCornerShape(23.dp), backdrop)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, tint = Color.White.copy(alpha = if (enabled) 1f else 0.35f))
    }
}

private fun Modifier.recordOnRelease(onRelease: () -> Unit): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        do {
            val event = awaitPointerEvent(PointerEventPass.Final)
        } while (event.changes.any { it.pressed })
        onRelease()
    }
}

@Composable
private fun ParticleChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(CircleShape)
            .background(Color.White.copy(alpha = if (selected) 0.28f else 0.1f))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(label)
    }
}

@Composable
private fun ParticleControls(
    particle: ParticleConfig,
    onPick: () -> Unit,
    onDone: () -> Unit,
    onMenu: (Rect) -> Unit,
    onChange: (ParticleConfig) -> Unit,
) {
    var bounds by remember { mutableStateOf<Rect?>(null) }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp)
            .onGloballyPositioned { bounds = it.boundsInWindow() }
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.1f))
            .clickable { bounds?.let(onMenu) }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Effect", Modifier.weight(1f))
        Text(particle.kind.label, color = Color.White.copy(alpha = 0.7f))
        Icon(Icons.Rounded.KeyboardArrowDown, null, Modifier.padding(start = 6.dp).size(20.dp))
    }
    if (particle.kind == ParticlePreset.OFF) return
    if (particle.kind == ParticlePreset.IMAGE) {
        ParticleChip("Change image", false, onPick)
        GlassSegmentedControl(
            listOf("Fall", "Rise", "Float", "Bounce"),
            particle.motion,
            {
                onChange(particle.copy(motion = it))
                onDone()
            },
            Modifier.fillMaxWidth().padding(vertical = 6.dp),
        )
    }
    ParallaxSlider("Amount", particle.amount * 100, 10f..200f, onDone) { onChange(particle.copy(amount = it / 100)) }
    ParallaxSlider("Particle size", particle.size * 100, 20f..300f, onDone) { onChange(particle.copy(size = it / 100)) }
    ParallaxSlider("Speed", particle.speed * 100, 20f..300f, onDone) { onChange(particle.copy(speed = it / 100)) }
    ParallaxSlider("Wind", particle.wind * 100, -100f..100f, onDone) { onChange(particle.copy(wind = it / 100)) }
}

private val particleGroups = listOf(
    "Weather" to listOf(
        ParticlePreset.LIGHT_SNOW, ParticlePreset.SNOW, ParticlePreset.HEAVY_SNOW,
        ParticlePreset.LIGHT_RAIN, ParticlePreset.RAIN, ParticlePreset.HEAVY_RAIN, ParticlePreset.FOG,
    ),
    "Nature" to listOf(
        ParticlePreset.BUTTERFLIES, ParticlePreset.SAKURA, ParticlePreset.LEAVES,
        ParticlePreset.FEATHERS, ParticlePreset.FIREFLIES,
    ),
    "Light" to listOf(
        ParticlePreset.BOKEH, ParticlePreset.SPARKLES, ParticlePreset.STARS,
        ParticlePreset.SHOOTING_STARS, ParticlePreset.DUST, ParticlePreset.EMBERS,
    ),
    "Music & party" to listOf(
        ParticlePreset.MUSIC_NOTES, ParticlePreset.HEARTS, ParticlePreset.CONFETTI,
        ParticlePreset.BUBBLES, ParticlePreset.BALLS,
    ),
    "Custom" to listOf(ParticlePreset.IMAGE),
)

@Composable
private fun ParticleMenu(selected: ParticlePreset, onSelect: (ParticlePreset) -> Unit) {
    @Composable
    fun item(preset: ParticlePreset) {
        IosMenuRow(
            label = preset.label,
            icon = null,
            onClick = { onSelect(preset) },
            compact = true,
            trailing = if (preset == selected) {
                { Icon(Icons.Rounded.Check, null, Modifier.size(20.dp)) }
            } else {
                null
            },
        )
    }
    Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
        item(ParticlePreset.OFF)
        particleGroups.forEach { (title, presets) ->
            IosMenuSeparator()
            Text(
                title,
                Modifier.padding(start = 20.dp, bottom = 2.dp),
                color = Color.White.copy(alpha = 0.5f),
                style = MaterialTheme.typography.labelMedium,
            )
            presets.forEach { item(it) }
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        IosSwitch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun ParallaxSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onDone: () -> Unit,
    onChange: (Float) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    var snappedAt by remember { mutableStateOf<Float?>(null) }
    val points = when {
        range.start < 0f -> listOf(-100f, -50f, 0f, 50f, 100f)
        range.endInclusive > 100f -> listOf(100f, 200f, 300f)
        else -> listOf(0f, 25f, 50f, 75f, 100f)
    }
    val threshold = (range.endInclusive - range.start) * 0.03f

    Row(Modifier.fillMaxWidth()) {
        Text(label, Modifier.weight(1f))
        Text(value.roundToInt().toString())
    }
    IosSlider(
        value = value,
        onValueChange = { v ->
            val hit = points.firstOrNull { abs(v - it) <= threshold }
            if (hit != null && hit != snappedAt) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            snappedAt = hit
            onChange(hit ?: v)
        },
        valueRange = range,
        modifier = Modifier.recordOnRelease(onDone),
        activeColor = Color.White,
        inactiveColor = Color.White.copy(alpha = 0.2f),
    )
}

@Composable
internal fun ResetDesignDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    GlassConfirmDialog(
        title = "Reset to original?",
        message = "Logo, colors, canvas and 3D layers are removed once you save.",
        confirmLabel = "Reset",
        dismissLabel = "Cancel",
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        destructive = true,
    )
}
