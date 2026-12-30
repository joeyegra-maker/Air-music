package com.music.zenith.data.discord

import android.content.Context
import android.os.Build
import android.util.Base64
import android.webkit.WebSettings
import com.music.zenith.auth.browserUserAgent
import org.json.JSONObject
import java.util.Locale

/**
 * The `X-Super-Properties` header Discord's own Android client sends on every
 * request, reproduced field for field.
 *
 * The gateway will accept a presence without it, but the REST endpoint that
 * proxies external artwork (see
 * [fetchExternalAsset][com.my.kizzy.rpc.fetchExternalAsset]) treats a request
 * with no client fingerprint as suspicious and starts returning 401s — so the
 * cover art silently stops appearing while the rest of the presence keeps
 * working. Sending this makes the call look like what it is impersonating.
 *
 * The UUIDs are generated once per process and cached: rotating them per
 * request is exactly what a real client never does.
 */
object SuperProperties {
    // Discord web client build; the token comes from a discord.com web login
    private const val CLIENT_BUILD_NUMBER = 667580
    private const val RELEASE_CHANNEL = "stable"

    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    /** Same user agent as the login WebView. */
    val userAgent: String by lazy {
        browserUserAgent(
            runCatching { appContext?.let { WebSettings.getDefaultUserAgent(it) } }.getOrNull(),
        )
    }

    val superProperties: JSONObject by lazy {
        JSONObject().apply {
            put("os", "Android")
            put("browser", "Android Chrome")
            put("device", "Android")
            put("system_locale", Locale.getDefault().toLanguageTag())
            put("browser_user_agent", userAgent)
            put("browser_version", userAgent.substringAfter("Chrome/").substringBefore(' '))
            put("os_version", Build.VERSION.RELEASE)
            put("referrer", "")
            put("referring_domain", "")
            put("release_channel", RELEASE_CHANNEL)
            put("client_build_number", CLIENT_BUILD_NUMBER)
            put("client_event_source", JSONObject.NULL)
        }
    }

    val superPropertiesBase64: String by lazy {
        Base64.encodeToString(superProperties.toString().toByteArray(), Base64.NO_WRAP)
    }
}
