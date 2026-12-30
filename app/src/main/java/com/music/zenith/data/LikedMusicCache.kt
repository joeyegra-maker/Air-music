package com.music.zenith.data

import android.content.Context
import com.music.zenith.data.model.ArtistRef
import com.music.zenith.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Salinan daftar Liked Music per akun, supaya halaman tidak menunggu semua continuation. */
object LikedMusicCache {
    private fun file(context: Context, key: String) =
        File(context.filesDir, "liked_music_${key.hashCode()}.json")

    private fun JSONObject.text(name: String): String? =
        if (has(name)) getString(name) else null

    suspend fun read(context: Context, key: String): List<Song> = withContext(Dispatchers.IO) {
        runCatching {
            val array = JSONArray(file(context, key).readText())
            List(array.length()) { index ->
                val o = array.getJSONObject(index)
                val artists = o.optJSONArray("artists") ?: JSONArray()
                Song(
                    videoId = o.getString("videoId"),
                    title = o.getString("title"),
                    artist = o.getString("artist"),
                    thumbnailUrl = o.text("thumbnailUrl"),
                    durationText = o.text("durationText"),
                    artistId = o.text("artistId"),
                    artists = List(artists.length()) { i ->
                        val a = artists.getJSONObject(i)
                        ArtistRef(a.getString("name"), a.text("browseId"))
                    },
                    albumId = o.text("albumId"),
                    albumName = o.text("albumName"),
                    isVideo = o.optBoolean("isVideo"),
                    setVideoId = o.text("setVideoId"),
                )
            }
        }.getOrDefault(emptyList())
    }

    suspend fun write(context: Context, key: String, songs: List<Song>) = withContext(Dispatchers.IO) {
        runCatching {
            val array = JSONArray()
            songs.forEach { song ->
                val artists = JSONArray()
                song.artists.forEach {
                    artists.put(JSONObject().put("name", it.name).put("browseId", it.browseId))
                }
                array.put(
                    JSONObject()
                        .put("videoId", song.videoId)
                        .put("title", song.title)
                        .put("artist", song.artist)
                        .put("thumbnailUrl", song.thumbnailUrl)
                        .put("durationText", song.durationText)
                        .put("artistId", song.artistId)
                        .put("artists", artists)
                        .put("albumId", song.albumId)
                        .put("albumName", song.albumName)
                        .put("isVideo", song.isVideo)
                        .put("setVideoId", song.setVideoId),
                )
            }
            file(context, key).writeText(array.toString())
        }
        Unit
    }
}