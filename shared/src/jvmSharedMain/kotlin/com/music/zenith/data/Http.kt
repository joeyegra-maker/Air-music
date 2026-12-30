package com.music.zenith.data

import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import okio.Buffer
import okio.BufferedSource
import okio.ForwardingSource
import okio.Source
import okio.buffer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * One OkHttp client for the whole app.
 *
 * This matters: googlevideo binds a stream URL to the connection context of
 * the `player` request that minted it. If Innertube and ExoPlayer used
 * separate HTTP stacks they could resolve to different addresses (v4 vs v6)
 * and the media fetch would come back 403. Sharing the client keeps DNS,
 * address family and connection pooling identical for both.
 *
 * That sharing has a cost the defaults don't budget for. Every request the
 * app makes — [Innertube]'s player/browse calls, NewPipe's own signature and
 * `next`-endpoint fetches, [ChunkedDataSource][com.music.zenith.playback.ChunkedDataSource]
 * and [AudioCache][com.music.zenith.playback.AudioCache]'s multi-megabyte
 * chunk downloads, and every [StreamResolver] probe — funnels through this
 * one client, and OkHttp's stock [Dispatcher] allows only 5 requests in
 * flight to a single host at a time. A track streaming while its successor
 * pre-caches is two or three of those requests already; a resolve running
 * alongside them queues behind whichever is occupying the rest — invisibly,
 * since a request stuck in OkHttp's queue and a slow server both just look
 * like a request that took several extra seconds. Sized well past anything
 * this app actually drives concurrently, so the queue is never the reason a
 * request was slow.
 */
object Http {

    // ---- Temporary data-usage instrumentation --------------------------
    //
    // Added to answer, with real numbers instead of code-reading, which of
    // this app's network callers actually account for the reported data
    // usage (issue #48): every request funnels through this one client, so
    // a network interceptor here sees every byte the app receives,
    // regardless of which subsystem asked for it. Categorised by host —
    // googlevideo.com is YouTube's own audio bytes (and StreamResolver's
    // probes, distinguishable by their small actual read against a 2MB
    // Range ask), a canvas provider's CDN is motion artwork, youtube.com /
    // youtubei is API/extraction traffic. Grep logcat for "BCDataUsage"
    // during a play session; each line is one response with its actual
    // transferred bytes and the running total for its host.
    //
    // Left in place rather than deleted — the investigation this served is
    // not the last one this app will need — but off by default: flip to
    // true only while actively measuring. Wrapping every response body in a
    // counting source and writing a log line per request is not free, and
    // paying that on every install for a question already answered is the
    // wrong trade.
    private const val USAGE_LOGGING_ENABLED = false
    private const val USAGE_TAG = "BCDataUsage"
    private val usageTotals = ConcurrentHashMap<String, AtomicLong>()

    private class CountingSource(source: Source, private val onClose: (Long) -> Unit) :
        ForwardingSource(source) {
        private var bytes = 0L
        override fun read(sink: Buffer, byteCount: Long): Long {
            val read = super.read(sink, byteCount)
            if (read > 0) bytes += read
            return read
        }
        override fun close() {
            super.close()
            onClose(bytes)
        }
    }

    private class CountedBody(
        private val delegate: ResponseBody,
        private val counted: BufferedSource,
    ) : ResponseBody() {
        override fun contentType() = delegate.contentType()
        override fun contentLength() = delegate.contentLength()
        override fun source() = counted
    }

    private val usageInterceptor = okhttp3.Interceptor { chain ->
        val request = chain.request()
        val response = chain.proceed(request)
        val body = response.body
        if (body == null) {
            response
        } else {
            val host = request.url.host
            val range = request.header("Range")
            val counting = CountingSource(body.source()) { bytes ->
                val total = usageTotals.computeIfAbsent(host) { AtomicLong() }.addAndGet(bytes)
                DebugLog.d(
                    USAGE_TAG,
                    "$host ${request.method} ${request.url.encodedPath} " +
                        "range=$range status=${response.code} bytes=$bytes total[$host]=$total",
                )
            }.buffer()
            response.newBuilder().body(CountedBody(body, counting)).build()
        }
    }
    // ---- End temporary instrumentation ----------------------------------

    /**
     * Adds the WebDAV Basic credential to requests aimed at the configured
     * server, so both PROPFIND listings and ExoPlayer's media fetches (which
     * share this client via OkHttpDataSource) authenticate the same way.
     *
     * Read off [com.music.zenith.data.webdav.WebDavAuth] rather than prefs
     * so the network layer never touches storage: AppSettings publishes here.
     */
    private val webDavInterceptor = okhttp3.Interceptor { chain ->
        val request = chain.request()
        if (request.header("Authorization") == null &&
            com.music.zenith.data.webdav.WebDavAuth.shouldAuthorize(request.url.host)
        ) {
            val header = com.music.zenith.data.webdav.WebDavAuth.authHeader
            if (!header.isNullOrBlank()) {
                return@Interceptor chain.proceed(
                    request.newBuilder().header("Authorization", header).build(),
                )
            }
        }
        chain.proceed(request)
    }

    /** Node googlevideo yang baru gagal disambung, dan sampai kapan diletakkan paling belakang. */
    private val deadMediaHosts = ConcurrentHashMap<String, Long>()
    private const val MEDIA_CONNECT_TIMEOUT_SECONDS = 6
    private const val DEAD_HOST_MS = 5 * 60 * 1000L

    /**
     * URL googlevideo mencantumkan server cadangannya di parameter `mn`. Bila satu node tidak
     * bisa disambung, permintaan yang sama dicoba ke node berikutnya.
     */
    private val mediaHostInterceptor = okhttp3.Interceptor { chain ->
        val request = chain.request()
        val url = request.url
        if (!url.host.endsWith(".googlevideo.com")) return@Interceptor chain.proceed(request)
        val prefix = url.host.substringBefore("---", "")
        val alternates = if (prefix.isEmpty()) {
            emptyList()
        } else {
            url.queryParameter("mn").orEmpty().split(',')
                .filter { it.isNotBlank() }
                .map { "$prefix---$it.googlevideo.com" }
        }
        val now = System.currentTimeMillis()
        val hosts = (listOf(url.host) + alternates)
            .distinct()
            .sortedBy { if ((deadMediaHosts[it] ?: 0L) > now) 1 else 0 }
        var failure: java.io.IOException? = null
        for (host in hosts) {
            try {
                val response = chain
                    .withConnectTimeout(MEDIA_CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                    .proceed(request.newBuilder().url(url.newBuilder().host(host).build()).build())
                deadMediaHosts.remove(host)
                return@Interceptor response
            } catch (e: java.io.IOException) {
                if (chain.call().isCanceled() || !isConnectFailure(e)) throw e
                deadMediaHosts[host] = System.currentTimeMillis() + DEAD_HOST_MS
                DebugLog.d("Zenith", "media host unreachable: $host (${e.javaClass.simpleName})")
                failure = e
            }
        }
        throw failure ?: java.io.IOException("No media host reachable for ${url.host}")
    }

    private fun isConnectFailure(e: java.io.IOException): Boolean =
        e is java.net.ConnectException ||
            e is java.net.NoRouteToHostException ||
            e is java.net.UnknownHostException ||
            (e is java.net.SocketTimeoutException && e.message.orEmpty().contains("connect"))

    private val YOUTUBE_DOMAINS = listOf(
        "googlevideo.com",
        "youtube.com",
        "youtubei.googleapis.com",
        "youtube-nocookie.com",
    )

    /**
     * YouTube's hosts resolved to IPv4 only, so the `player` request and the
     * media fetch leave by the same address family. A host with no IPv4 address
     * keeps all of its own. Everything else resolves as the system does.
     */
    private val youTubeDns = okhttp3.Dns { host ->
        val all = okhttp3.Dns.SYSTEM.lookup(host)
        val h = host.lowercase()
        if (YOUTUBE_DOMAINS.any { h == it || h.endsWith(".$it") }) {
            all.filter { it is java.net.Inet4Address }.ifEmpty { all }
        } else {
            all
        }
    }

    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .dispatcher(Dispatcher().apply { maxRequestsPerHost = 16 })
        .connectionPool(ConnectionPool(16, 5, TimeUnit.MINUTES))
        .dns(youTubeDns)
        // YouTube on IPv4 only, on networks where the families split its link
        // from its media; everything else resolves as the system does.
        .dns(YouTubeAddressFamily.dns)
        .addInterceptor(YouTubeAddressFamily.connectGuard)
        .addInterceptor(webDavInterceptor)
        .addInterceptor(mediaHostInterceptor)
        .addInterceptor(OwnerMedia)
        .apply { if (USAGE_LOGGING_ENABLED) addNetworkInterceptor(usageInterceptor) }
        .build()

    /** Closing an idle TLS socket can perform network I/O, so never do it on the caller's thread. */
    private val connectionEvictor = Executors.newSingleThreadExecutor { task ->
        Thread(task, "zenith-connection-evictor").apply { isDaemon = true }
    }

    /** Drops pooled connections, so the next request opens one over the address family now in force. */
    fun evictConnections() {
        connectionEvictor.execute { client.connectionPool.evictAll() }
    }
}
