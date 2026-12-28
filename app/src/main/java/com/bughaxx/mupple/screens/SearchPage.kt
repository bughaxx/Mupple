package com.bughaxx.mupple

import android.content.Context
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

data class Hit(val kind: String, val id: String, val title: String, val artist: String, val cover: String)

suspend fun Navidrome.find(q: String): List<Hit> {
    val mine = local().filter { "${it.song.title} ${it.song.artist} ${it.album}".contains(q, true) }
    val localArtists = mine.filter { it.song.artist.contains(q, true) }.distinctBy { it.song.artist }
        .map { Hit("Artist", "local:ar:${it.song.artist}", it.song.artist, "", it.song.cover) }
    val localAlbums = mine.filter { it.album.contains(q, true) }.distinctBy { it.albumId }
        .map { Hit("Album", it.albumId, it.album, it.song.artist, it.song.cover) }
    val localSongs = mine.map { Hit("Song", it.song.id, it.song.title, it.song.artist, it.song.cover) }
    var remote = emptyList<Hit>()
    if (Sources.server) {
        val r = get("search3", "query" to q, "artistCount" to "5", "albumCount" to "10", "songCount" to "40").getJSONObject("searchResult3")
        remote = r.list("artist").map { Hit("Artist", it.getString("id"), it.optString("name"), "", it.optString("coverArt", it.getString("id"))) } +
                r.list("album").map { Hit("Album", it.getString("id"), it.optString("name"), it.optString("artist"), it.optString("coverArt")) } +
                r.list("song").map { Hit("Song", it.getString("id"), it.optString("title"), it.optString("artist"), it.optString("coverArt")) }
    }
    return (remote + localArtists + localAlbums + localSongs).sortedBy { listOf("Artist", "Album", "Song").indexOf(it.kind) }
}

private fun history(context: Context): List<Hit> {
    val a = JSONArray(context.getSharedPreferences("search", Context.MODE_PRIVATE).getString("history", "[]"))
    return (0 until a.length()).map { a.getJSONObject(it) }.map { Hit(it.getString("kind"), it.getString("id"), it.getString("title"), it.getString("artist"), it.getString("cover")) }
}

private fun save(context: Context, hits: List<Hit>) {
    val a = JSONArray(hits.map { JSONObject().put("kind", it.kind).put("id", it.id).put("title", it.title).put("artist", it.artist).put("cover", it.cover) })
    context.getSharedPreferences("search", Context.MODE_PRIVATE).edit().putString("history", a.toString()).apply()
}

@Composable
fun Search(api: Navidrome, open: (Page) -> Unit, play: Play, query: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var recent by remember { mutableStateOf(history(context)) }
    var onlyLocal by remember { mutableStateOf(false) }
    val results by load(query, emptyList<Hit>()) { kotlinx.coroutines.delay(300); if (query.isBlank()) emptyList() else api.find(query) }
    val shown = if (query.isBlank()) recent else results.filter { !onlyLocal || it.id.startsWith("local:") }

    fun choose(h: Hit) {
        recent = (listOf(h) + recent.filter { it.id != h.id }).take(20)
        save(context, recent)
        when (h.kind) {
            "Artist" -> open(Page(h.title, artist = h.title))
            "Album" -> open(Page(h.title, albumId = h.id) { api.songs(h.id) })
            else -> scope.launch { try { play(listOf(api.song(h.id)), 0, false) } catch (e: Exception) { } }
        }
    }

    LazyColumn(contentPadding = PaddingValues(20.dp, 12.dp, 20.dp, 190.dp)) {
        item {
            Header("Search")
            if (query.isNotBlank() && Sources.local && Sources.server) {
                val trackColor = Panel.copy(alpha = 0.35f)
                val thumbColor = Panel.copy(alpha = 0.85f)

                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .background(trackColor)
                        .border(1.dp, Color.White.copy(alpha = 0.65f), CircleShape)
                        .padding(3.dp)
                ) {
                    listOf("All" to false, "Library" to true).forEach { (name, value) ->
                        val selected = onlyLocal == value
                        Box(
                            Modifier
                                .weight(1f)
                                .height(38.dp)
                                .then(
                                    if (selected) {
                                        Modifier
                                            .shadow(4.dp, CircleShape, clip = false)
                                            .clip(CircleShape)
                                            .background(thumbColor)
                                            .border(0.5.dp, Color.White.copy(alpha = 0.8f), CircleShape)
                                    } else {
                                        Modifier.clip(CircleShape)
                                    }
                                )
                                .clickable { onlyLocal = value },
                            Alignment.Center
                        ) {
                            Text(
                                name,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (selected) Color(0xFF1C1C1E) else Color(0xFF3A3A3C)
                            )
                        }
                    }
                }
            }
            if (query.isBlank() && recent.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                Text("Recently Searched", Modifier.weight(1f), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("Clear", Modifier.clickable { recent = emptyList(); save(context, recent) }, color = Red, fontSize = 18.sp)
            }
        }
        items(shown) { h ->
            val target = if (h.kind == "Song") MenuTarget(h.title, h.artist, songId = h.id) { listOf(api.song(h.id)) } else null
            Row(Modifier.fillMaxWidth().height(94.dp).holdable(target) { choose(h) }, verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(if (h.cover.isEmpty()) null else api.cover(h.cover), null,
                    Modifier.size(70.dp).clip(if (h.kind == "Artist") CircleShape else RoundedCornerShape(6.dp)).background(Panel))
                Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                    Text(h.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 17.sp)
                    Text(if (h.artist.isEmpty()) h.kind else "${h.kind} · ${h.artist}", color = Color.Gray, maxLines = 1, fontSize = 15.sp)
                }
                if (target != null) IconButton({ Menu.anchor = 400f; Menu.target = target }) { Icon(Icons.Rounded.MoreHoriz, "More") }
                else Icon(Icons.Rounded.ChevronRight, null, tint = Color.Gray)
            }
            HorizontalDivider(Modifier.padding(start = 86.dp), color = Panel)
        }
        if (query.isBlank() && Sources.server) item { Recommendations(api, open) }
    }
}