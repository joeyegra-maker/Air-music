package com.music.zenith.data

import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.Response

object OwnerMedia : Interceptor {

    private const val STORAGE_HOST = "ljckgisqhlypvszlckvf.supabase.co"
    private const val ENDPOINT = "https://zenith-canvas.vercel.app/api/mine"

    @Volatile
    var token: String = ""

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val response = chain.proceed(request)
        val key = token
        val path = request.url.pathSegments
        if (response.isSuccessful || key.isEmpty() || request.url.host != STORAGE_HOST) return response
        if (path.size != 6 || path[3] != "public") return response
        response.close()
        val url = ENDPOINT.toHttpUrl().newBuilder()
            .addQueryParameter("b", path[4])
            .addQueryParameter("f", path[5])
            .build()
        return chain.proceed(
            request.newBuilder()
                .url(url)
                .header("Authorization", "Bearer $key")
                .build(),
        )
    }
}