# R8 aktif untuk speed & size. Baris di bawah HANYA untuk hal yang benar-benar
# butuh nama tetap (reflection, JNI, manifest) — bukan untuk kemudahan baca

# stack trace. Stack trace tetap bisa dibaca lewat mapping.txt + retrace/R8
# retrace tool, BUKAN dengan mengorbankan obfuscation seluruh app.
-keepattributes SourceFile,LineNumberTable,Signature,InnerClasses,EnclosingMethod,Exceptions,*Annotation*

# ---- Entry point yang WAJIB tetap (AndroidManifest sudah otomatis keep ini,
# tapi dieksplisitkan biar jelas & aman dari perubahan AGP) ----------------
-keep class com.music.zenith.MainActivity
-keep class com.music.zenith.ZenithApplication
-keep class com.music.zenith.CrashActivity
-keep class com.music.zenith.CrashReporter

# ---- SEMUA -keepnames broad di bawah ini DIHAPUS: -----------------------
# -keepnames class com.music.zenith.auth.** { *; }
# -keepnames class com.music.zenith.data.** { *; }
# -keepnames class com.music.zenith.download.** { *; }

# -keepnames class com.music.zenith.playback.** { *; }
# -keepnames class com.music.zenith.ui.** { *; }
# -keepnames class com.music.zenith.widget.** { *; }
# Sekarang com.music.zenith.* seluruhnya di-rename R8 (a.b.c...).

# ---- Enum yang disimpan sebagai nama string di SharedPreferences --------
# Simpan HANYA nama konstanta enum (valueOf perlu ini), BUKAN nama class.
-keepclassmembers enum com.music.zenith.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# ---- Logging dibuang total di release ------------------------------------
-assumenosideeffects class android.util.Log {
    public static int v(...); public static int d(...); public static int i(...);
    public static int w(...); public static int e(...); public static int wtf(...);
    public static int println(...);
}

# ---- Script engine & extractor (WAJIB, reflection-heavy) -----------------
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.** { *; }
-keep class org.schabi.newpipe.** { *; }
-keep class com.grack.nanojson.** { *; }
-keep class org.jsoup.** { *; }
-keep class com.metrolist.** { *; }
-keep class com.dokar.quickjs.** { *; }

# ---- Native / JNI (WAJIB) --------------------------------------------------
-keep class ai.onnxruntime.** { *; }
-keep class com.hierynomus.** { *; }
-keep class net.engio.mbassy.** { *; }
-keep class org.bouncycastle.** { *; }
-keepclasseswithmembernames,includedescriptorclasses class * { native <methods>; }
-keep,includedescriptorclasses class androidx.media3.decoder.ffmpeg.FfmpegAudioDecoder {
    private java.nio.ByteBuffer growOutputBuffer(androidx.media3.decoder.SimpleDecoderOutputBuffer, int);
}

# ---- Serialization (WAJIB) -------------------------------------------------
-keep class * extends com.google.protobuf.GeneratedMessageLite { *; }
-keep class io.ktor.** { *; }
-keep @kotlinx.serialization.Serializable class com.music.zenith.** { *; }
-keep @kotlinx.serialization.Serializable class com.my.kizzy.** { *; }

# ---- WebView bridge (WAJIB) -------------------------------------------------
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# ---- JVM-only API yang tidak eksis di Android ------------------------------
-dontwarn java.beans.**
-dontwarn java.lang.management.**
-dontwarn javax.el.**
-dontwarn javax.script.**
-dontwarn jdk.dynalink.**
-dontwarn org.ietf.jgss.**

# ---- Watch pairing (WAJIB) --------------------------------------------------

-keep class io.github.muntashirakon.adb.** { *; }
-keep class org.conscrypt.** { *; }
-keep class com.android.org.conscrypt.** { *; }
-dontwarn org.conscrypt.**
-dontwarn com.android.org.conscrypt.**
-dontwarn io.github.muntashirakon.adb.**
