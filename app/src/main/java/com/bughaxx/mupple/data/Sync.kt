package com.bughaxx.mupple

import android.content.Context
import android.graphics.drawable.BitmapDrawable
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import coil.Coil
import coil.ImageLoader
import coil.disk.DiskCache
import coil.imageLoader
import coil.request.ImageRequest
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Local copy of the library, so albums and artists open instantly. */
object Store {
    var albums: List<JSONObject> = emptyList()
    var songs: Map<String, List<JSONObject>> = emptyMap() // by album id, in disc and track order
    var syncing by mutableStateOf(false)
        private set
    var status by mutableStateOf("Never synced")
        private set
    private var time = 0L
    private lateinit var file: File

    private fun JSONArray.objects() = List(length()) { getJSONObject(it) }

    fun init(context: Context) {
        val app = context.applicationContext
        file = File(app.filesDir, "library.json")
        Coil.setImageLoader(ImageLoader.Builder(app).respectCacheHeaders(false).crossfade(true)
            .diskCache { DiskCache.Builder().directory(File(app.cacheDir, "covers")).maxSizeBytes(512L * 1024 * 1024).build() }.build())
        if (file.exists()) try { apply(JSONObject(file.readText())) } catch (e: org.json.JSONException) { file.delete() }
    }

    private fun apply(j: JSONObject) {
        albums = j.getJSONArray("albums").objects()
        songs = j.getJSONArray("songs").objects().groupBy { it.optString("albumId") }
            .mapValues { (_, l) -> l.sortedWith(compareBy({ it.optInt("discNumber", 1) }, { it.optInt("track") })) }
        time = j.getLong("time")
        status = "${albums.size} albums, ${songs.values.sumOf { it.size }} songs · " +
                java.text.DateFormat.getDateTimeInstance(3, 3).format(java.util.Date(time))
    }

    fun clear() { albums = emptyList(); songs = emptyMap(); time = 0; status = "Never synced"; file.delete() }

    suspend fun sync(api: Navidrome, force: Boolean = false) {
        if (syncing || (!force && System.currentTimeMillis() - time < 6 * 3600_000)) return
        syncing = true
        try {
            suspend fun all(page: suspend (Int) -> List<JSONObject>): JSONArray {
                val out = JSONArray()
                do { val p = page(out.length()); p.forEach { out.put(it) } } while (p.size == 500)
                return out
            }
            val a = all { api.fresh("getAlbumList2", "type" to "alphabeticalByName", "size" to "500", "offset" to "$it").getJSONObject("albumList2").list("album") }
            val s = all { api.fresh("search3", "query" to "", "songCount" to "500", "songOffset" to "$it", "albumCount" to "0", "artistCount" to "0").getJSONObject("searchResult3").list("song") }
            val j = JSONObject().put("albums", a).put("songs", s).put("time", System.currentTimeMillis())
            withContext(Dispatchers.IO) { file.writeText(j.toString()) }
            apply(j)
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) { status = "Sync failed: ${e.message}" }
        finally { syncing = false }
    }
}

fun JSONObject.list(key: String): List<JSONObject> = optJSONArray(key)?.let { a -> List(a.length()) { a.getJSONObject(it) } } ?: emptyList()

suspend fun dominant(context: Context, data: Any?): Color? {
    val bitmap = (context.imageLoader.execute(ImageRequest.Builder(context).data(data).size(64).allowHardware(false).build())
        .drawable as? BitmapDrawable)?.bitmap ?: return null
    return Color(android.graphics.Bitmap.createScaledBitmap(bitmap, 1, 1, true).getPixel(0, 0))
}