package com.music.zenith

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Bundle
import android.os.LocaleList
import android.os.Process
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import java.io.File

private const val COLOR_BG = 0xFF0E0E10.toInt()
private const val COLOR_CARD = 0xFF1A1A1E.toInt()
private const val COLOR_BUTTON = 0xFF2A2A30.toInt()
private const val COLOR_TEXT = 0xFFF2F2F4.toInt()
private const val COLOR_MUTED = 0xFF9A9AA3.toInt()
private const val COLOR_ERROR = 0xFFFF8A80.toInt()
private const val COLOR_ACCENT = 0xFFFA3C55.toInt()

/**
 * Halaman laporan crash. Hanya memakai View biasa dan membaca laporan dari file,
 * jadi tidak bergantung pada state app yang baru saja crash. Berjalan di proses ":crash".
 *
 * Seluruh isi bisa di-scroll, sedangkan tombol aksi selalu menempel di bawah layar
 * sehingga tidak terdorong keluar oleh pesan error yang sangat panjang.
 */
class CrashActivity : Activity() {
    private var report = ""

    /** Resource teks dalam bahasa yang dipilih di app. */
    private lateinit var lang: Resources

    private fun str(id: Int, vararg args: Any): String = lang.getString(id, *args)

    private fun localizedResources(): Resources {
        val tags = intent.getStringExtra(CrashReporter.EXTRA_LOCALES)
        if (tags.isNullOrEmpty()) return resources
        val config = Configuration(resources.configuration)
        config.setLocales(LocaleList.forLanguageTags(tags))
        return createConfigurationContext(config).resources
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lang = localizedResources()
        val path = intent.getStringExtra(CrashReporter.EXTRA_PATH)
        report = runCatching { File(path.orEmpty()).readText() }
            .getOrElse { str(R.string.crash_unreadable, it.toString()) }
        val root = buildUi()
        setContentView(root)
        WindowCompat.getInsetsController(window, root).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        // Proses ":crash" tidak dibutuhkan lagi setelah halaman ini ditutup.
        if (isFinishing) Process.killProcess(Process.myPid())
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    // ---- Membaca isi laporan ----

    private fun section(title: String): String =
        report.substringAfter("\n== $title ==\n", "").substringBefore("\n== ")

    private fun value(section: String, key: String): String =
        section(section).lineSequence()
            .firstOrNull { it.startsWith("$key: ") }
            ?.removePrefix("$key: ")
            ?.takeIf { it.isNotBlank() && it != "null" }
            ?: "-"

    private fun header(key: String): String =
        report.lineSequence().firstOrNull { it.startsWith("$key: ") }?.removePrefix("$key: ") ?: "-"

    private fun errorText(): String {
        val full = report.substringAfter("\nError: ", "").substringBefore("\n\n== ").trim()
        return full.ifEmpty { report.take(2_000) }
    }

    /** Daftar parameter yang sangat panjang diringkas supaya alasan error tetap terlihat. */
    private fun shortError(): String {
        val short = errorText()
            .replace(Regex("\\([^()]{80,}\\)"), "(…)")
            .replace("com.music.zenith.", "")
        return if (short.length <= 1_200) short else short.take(500) + "\n…\n" + short.takeLast(700)
    }

    private fun errorType(): String =
        errorText().substringBefore(':').substringBefore('\n').substringAfterLast('.').take(60)

    private fun location(): String {
        val trace = section("STACK TRACE").lineSequence().map { it.trim() }.toList()
        val own = trace.filter { it.startsWith("at com.music.zenith") }.take(4)
        val causes = trace.filter { it.startsWith("Caused by:") }.take(2)
        val lines = (own.ifEmpty { trace.filter { it.startsWith("at ") }.take(4) } + causes)
        return lines.joinToString("\n") { tidy(it) }
    }

    /** Nama paket dan penanda R8 dipendekkan supaya baris stack trace muat di layar. */
    private fun tidy(line: String): String = line
        .replace("com.music.zenith.", "")
        .replace(Regex("\\(r8-map-id-[0-9a-f]+:(\\d+)\\)"), "(r8:$1)")
        .take(220)

    private fun isOutOfMemory(): Boolean = errorText().contains("OutOfMemoryError")

    /** Heap Java dari laporan: terpakai, dialokasi, maks. Null bila barisnya tidak ada. */
    private fun heapParts(): List<String>? {
        val raw = value("MEMORI DAN PENYIMPANAN", "Heap Java")
        return Regex("terpakai (.+?), dialokasi (.+?), maks (.+)").find(raw)?.groupValues?.drop(1)
    }

    private fun heapSummary(): String {
        val parts = heapParts() ?: return value("MEMORI DAN PENYIMPANAN", "Heap Java")
        val percent = value("MEMORI DAN PENYIMPANAN", "Heap Java persen").let { if (it == "-") "?" else it }
        return str(R.string.crash_heap_fmt, parts[0], parts[2], percent)
    }

    /** Penjelasan singkat untuk OutOfMemoryError; kosong untuk error lain. */
    private fun hintText(): String {
        if (!isOutOfMemory()) return ""
        val parts = heapParts()
        return str(R.string.crash_hint_oom, parts?.get(0) ?: "?", parts?.get(2) ?: "?")
    }

    /** Penyebab terdalam dari rantai "Caused by", kosong bila tidak ada. */
    private fun rootCause(): String = section("STACK TRACE").lineSequence()
        .map { it.trim() }
        .lastOrNull { it.startsWith("Caused by: ") }
        ?.removePrefix("Caused by: ")
        ?.let { tidy(it) }
        .orEmpty()

    /** Di mana thread main berada saat crash, bila yang crash thread lain. */
    private fun mainThreadLocation(): String {
        val body = section("THREAD")
        if ("Stack thread main:" !in body) return ""
        val frames = body.substringAfter("Stack thread main:\n").lineSequence()
            .takeWhile { it.startsWith("    at ") }
            .map { it.trim().removePrefix("at ") }
            .toList()
        val own = frames.filter { it.startsWith("com.music.zenith") || it.startsWith("com.motion") }
        return (frames.take(3) + own.take(3)).distinct().joinToString("\n") { "at " + tidy(it) }
    }

    private fun memoryRows(): List<Pair<String, String>> = listOf(
        str(R.string.crash_heap) to heapSummary(),
        str(R.string.crash_native_heap) to value("MEMORI DAN PENYIMPANAN", "Heap native"),
        str(R.string.crash_process_memory) to value("MEMORI DAN PENYIMPANAN", "Memori proses (PSS)"),
        str(R.string.crash_rss) to value("PROSES", "RSS"),
        str(R.string.crash_threads) to value("THREAD", "Jumlah thread"),
        str(R.string.crash_top_threads) to value("THREAD", "Kelompok thread"),
        str(R.string.crash_open_files) to value("PROSES", "FD terbuka"),
    ).filter { it.second != "-" }

    // Nilai di laporan ditulis untuk pengembang; di layar diterjemahkan lagi.
    private fun freeOf(raw: String): String {
        val parts = raw.split(" bebas dari ")
        return if (parts.size == 2) str(R.string.crash_free_of, parts[0], parts[1]) else raw
    }

    private fun duration(raw: String): String =
        if (raw.endsWith(" dtk")) str(R.string.crash_seconds, raw.removeSuffix(" dtk")) else raw

    private fun networkName(raw: String): String = raw
        .replace("Seluler", str(R.string.crash_cellular))
        .replace("tidak ada", str(R.string.crash_none))
        .replace("lainnya", str(R.string.crash_other))

    private fun deviceRows(): List<Pair<String, String>> = listOf(
        str(R.string.crash_phone) to "${value("PERANGKAT", "Pabrikan")} ${value("PERANGKAT", "Model")}",
        str(R.string.crash_brand) to "${value("PERANGKAT", "Merek")} / ${value("PERANGKAT", "Device")}",
        str(R.string.crash_chipset) to value("PERANGKAT", "SoC").let { if (it == "-") value("PERANGKAT", "Hardware") else it },
        str(R.string.crash_arch) to value("PERANGKAT", "ABI"),
        str(R.string.crash_android) to value("SISTEM", "Android"),
        str(R.string.crash_patch) to value("SISTEM", "Patch keamanan"),
        str(R.string.crash_system_build) to value("SISTEM", "Build sistem"),
        str(R.string.crash_screen) to "${value("LAYAR", "Resolusi")}, ${value("LAYAR", "Refresh rate")}",
        str(R.string.crash_ram) to freeOf(value("MEMORI DAN PENYIMPANAN", "RAM")),
        str(R.string.crash_storage) to freeOf(value("MEMORI DAN PENYIMPANAN", "Penyimpanan")),
        str(R.string.crash_battery) to value("BATERAI DAN JARINGAN", "Baterai"),
        str(R.string.crash_network) to networkName(value("BATERAI DAN JARINGAN", "Jaringan")),
        str(R.string.crash_language) to value("SISTEM", "Bahasa"),
    )

    private fun appRows(): List<Pair<String, String>> = listOf(
        str(R.string.crash_version) to value("APLIKASI", "Versi"),
        str(R.string.crash_build_type) to value("APLIKASI", "Build"),
        str(R.string.crash_package) to value("APLIKASI", "Paket"),
        str(R.string.crash_time) to header("Waktu"),
        str(R.string.crash_thread) to header("Thread").substringBefore(" (prioritas"),
        str(R.string.crash_uptime) to duration(value("APLIKASI", "Umur proses")),
    )

    private fun summaryText(): String = buildString {
        append("ZENITH CRASH (ringkasan)\n\n")
        append(shortError()).append("\n\n")
        append(location()).append("\n\n")
        rootCause().takeIf { it.isNotEmpty() }?.let { append("Root cause: ").append(it).append("\n\n") }
        mainThreadLocation().takeIf { it.isNotEmpty() }?.let { append("Main thread:\n").append(it).append("\n\n") }
        (appRows() + memoryRows() + deviceRows()).forEach { append(it.first).append(": ").append(it.second).append('\n') }
    }

    // ---- Tampilan ----

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    private fun label(value: String, size: Float, color: Int, bold: Boolean = false) =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }

    private fun spaced(top: Int) = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.WRAP_CONTENT,
    ).apply { topMargin = dp(top) }

    private fun card(parent: LinearLayout, title: String, body: LinearLayout.() -> Unit) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(COLOR_CARD, 16)
            setPadding(dp(14), dp(14), dp(14), dp(14))
        }
        box.addView(label(title, 12f, COLOR_MUTED, bold = true))
        box.body()
        parent.addView(box, spaced(12))
    }

    private fun LinearLayout.rows(items: List<Pair<String, String>>) {
        items.forEach { (key, content) ->
            val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(
                label(key, 13f, COLOR_MUTED),
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 2f),
            )
            row.addView(
                label(content, 13f, COLOR_TEXT).apply { setTextIsSelectable(true) },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 3f),
            )
            addView(row, spaced(8))
        }
    }

    private fun code(value: String, color: Int) = label(value, 12f, color).apply {
        typeface = Typeface.MONOSPACE
        setTextIsSelectable(true)
    }

    private fun button(title: String, color: Int, onClick: () -> Unit) =
        label(title, 14f, COLOR_TEXT, bold = true).apply {
            gravity = Gravity.CENTER
            minHeight = dp(48)
            setPadding(dp(8), dp(8), dp(8), dp(8))
            background = RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), rounded(color, 14), null)
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }

    private fun buildUi(): View {
        val pad = dp(16)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(COLOR_BG)
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout(),
            )
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            WindowInsetsCompat.CONSUMED
        }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        content.addView(label(str(R.string.crash_title), 22f, COLOR_TEXT, bold = true))
        content.addView(
            label(
                str(R.string.crash_subtitle),
                13f,
                COLOR_MUTED,
            ),
            spaced(6),
        )

        card(content, str(R.string.crash_cause)) {
            addView(label(errorType(), 17f, COLOR_ERROR, bold = true), spaced(8))
            addView(code(shortError(), COLOR_TEXT), spaced(8))
            val hint = hintText()
            if (hint.isNotEmpty()) addView(label(hint, 13f, COLOR_MUTED), spaced(10))
            val root = rootCause()
            if (root.isNotEmpty()) {
                addView(label(str(R.string.crash_root_cause), 12f, COLOR_MUTED, bold = true), spaced(12))
                addView(code(root, COLOR_ERROR), spaced(4))
            }
        }
        val where = location()
        if (where.isNotEmpty()) {
            card(content, str(R.string.crash_location)) { addView(code(where, COLOR_TEXT), spaced(8)) }
        }
        val mainAt = mainThreadLocation()
        if (mainAt.isNotEmpty()) {
            card(content, str(R.string.crash_main_thread)) { addView(code(mainAt, COLOR_TEXT), spaced(8)) }
        }
        val memory = memoryRows()
        if (memory.isNotEmpty()) {
            card(content, str(R.string.crash_memory)) { rows(memory) }
        }
        card(content, str(R.string.crash_device)) { rows(deviceRows()) }
        card(content, str(R.string.crash_app)) { rows(appRows()) }
        card(content, str(R.string.crash_full_report)) {
            val full = code("", COLOR_TEXT).apply { visibility = View.GONE }
            lateinit var toggle: TextView
            toggle = button(str(R.string.crash_show), COLOR_BUTTON) {
                val show = full.visibility != View.VISIBLE
                if (show && full.text.isEmpty()) full.text = report
                full.visibility = if (show) View.VISIBLE else View.GONE
                toggle.text = if (show) str(R.string.crash_hide) else str(R.string.crash_show)
            }
            addView(toggle, spaced(10))
            addView(full, spaced(10))
        }

        val scroll = ScrollView(this).apply { isVerticalScrollBarEnabled = true }
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, dp(8), pad, dp(12))
        }
        fun actionRow(vararg buttons: View) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            buttons.forEachIndexed { index, view ->
                row.addView(
                    view,
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                        .apply { if (index > 0) marginStart = dp(8) },
                )
            }
            actions.addView(row, spaced(8))
        }
        actionRow(
            button(str(R.string.crash_copy_report), COLOR_ACCENT) { copy(report, str(R.string.crash_copied_report)) },
            button(str(R.string.crash_copy_summary), COLOR_BUTTON) { copy(summaryText(), str(R.string.crash_copied_summary)) },
        )
        actionRow(
            button(str(R.string.crash_share), COLOR_BUTTON) { shareReport() },
            button(str(R.string.crash_restart), COLOR_BUTTON) { restartApp() },
            button(str(R.string.crash_close), COLOR_BUTTON) { finish() },
        )
        root.addView(actions)
        return root
    }

    private fun copy(value: String, message: String) {
        runCatching {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("Zenith crash report", value))
        }.onSuccess {
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        }.onFailure {
            Toast.makeText(this, str(R.string.crash_copy_failed), Toast.LENGTH_SHORT).show()
        }
    }

    private fun shareReport() {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Zenith crash report")
            // Dipotong supaya aman dari batas ukuran data antar proses.
            putExtra(Intent.EXTRA_TEXT, report.take(100_000))
        }
        startActivity(Intent.createChooser(send, str(R.string.crash_share_title)))
    }

    private fun restartApp() {
        val launch = packageManager.getLaunchIntentForPackage(packageName)
            ?: Intent(this, MainActivity::class.java)
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        startActivity(launch)
        finish()
    }
}
