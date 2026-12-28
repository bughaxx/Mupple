package com.bughaxx.mupple

import android.content.Intent
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.kyant.backdrop.backdrops.rememberCanvasBackdrop
import com.kyant.backdrop.catalog.components.LiquidButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray

private class Station(val title: String, val sub: String, val art: String, val link: String = "", val song: Song? = null)
private class Shelf(val title: String, val items: List<Station>)

private val shelves = HashMap<String, List<Station>>()

private suspend fun directory(query: String): List<Station> = withContext(Dispatchers.IO) {
    listOf("de1", "nl1", "fi1").firstNotNullOfOrNull { server ->
        runCatching {
            val url = "https://$server.api.radio-browser.info/json/stations/search?order=clickcount&reverse=true&hidebroken=true&limit=20&$query"
            val connection = java.net.URL(url).openConnection().apply {
                connectTimeout = 5000; readTimeout = 8000; setRequestProperty("User-Agent", "Mupple/0.1")
            }
            val array = JSONArray(connection.getInputStream().bufferedReader().use { it.readText() })
            (0 until array.length()).map { array.getJSONObject(it) }.map { j ->
                val name = j.optString("name").trim()
                val stream = j.optString("url_resolved").ifEmpty { j.optString("url") }
                val icon = j.optString("favicon").takeIf { it.startsWith("https://") }.orEmpty()
                val sub = listOf(j.optString("country"), j.optString("codec")).filter { it.isNotEmpty() }.joinToString(" · ")
                Station(name, sub, icon, stream, Song("local:radio:${j.optString("stationuuid")}", name, "Live radio", icon, stream))
            }.filter { it.title.isNotEmpty() }.distinctBy { it.title.lowercase() }
        }.getOrNull()
    }.orEmpty()
}

private fun tune(station: Station, all: List<Station>, play: Play) {
    val songs = all.mapNotNull { it.song }
    play(songs, songs.indexOfFirst { it.id == station.song?.id }.coerceAtLeast(0), false)
}

@Composable
private fun Art(station: Station, modifier: Modifier, logo: Boolean = false) {
    val context = LocalContext.current
    val colors = listOf(Color(0xFFE80538), Color(0xFF0A84FF), Color(0xFFE5A50A), Color(0xFFE0338A))
    Box(modifier.background(Panel), Alignment.Center) {
        Column(Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(station.title, color = colors[Math.floorMod(station.title.hashCode(), colors.size)], fontSize = 20.sp, lineHeight = 22.sp,
                fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Text("Mupple Radio", Modifier.padding(top = 6.dp), fontSize = 10.sp, color = Color.Gray)
        }
        if (!logo && station.art.isNotEmpty()) {
            val request = remember(station.art) {
                ImageRequest.Builder(context).data(station.art).error(android.R.color.transparent).fallback(android.R.color.transparent).build()
            }
            AsyncImage(request, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        }
    }
}

@Composable
fun RadioScreen(api: Navidrome, open: (Page) -> Unit, play: Play) {
    val country = java.util.Locale.getDefault().country.ifEmpty { "FR" }
    val own by load(Unit, emptyList<Station>()) {
        api.radios().map { Station(it.title, "Navidrome", "", it.url, it.copy(id = "local:radio:${it.id}")) }
    }
    val popular by load(Unit, emptyList<Station>()) { directory("countrycode=$country") }
    val hits by load(Unit, emptyList<Station>()) { directory("tag=hits") }
    val chill by load(Unit, emptyList<Station>()) { directory("tag=chillout") }
    val club by load(Unit, emptyList<Station>()) { directory("tag=dance") }
    val jazz by load(Unit, emptyList<Station>()) { directory("tag=jazz") }
    val world by load(Unit, emptyList<Station>()) { directory("") }
    val grid = (own.take(6) + popular).take(6)
    val onAir = (own + popular.drop(6 - own.size.coerceAtMost(6))).take(10)
    val rows = listOf(Shelf("Your Stations", own), Shelf("Popular Near You", popular), Shelf("Hits", hits), Shelf("Chill", chill),
        Shelf("Club", club), Shelf("Jazz", jazz), Shelf("International Broadcasters", world)).filter { it.items.isNotEmpty() }

    LazyColumn(contentPadding = PaddingValues(top = 12.dp, bottom = 190.dp)) {
        item {
            Row(Modifier.padding(20.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Radio", Modifier.weight(1f), fontSize = 34.sp, fontWeight = FontWeight.Bold)
                Avatar(api, 46.dp) { Account.visible = true }
            }
            Column(Modifier.padding(horizontal = 20.dp), Arrangement.spacedBy(12.dp)) {
                grid.chunked(3).forEach { line ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        line.forEach { s ->
                            Art(s, Modifier.weight(1f).aspectRatio(1f).shadow(8.dp, RoundedCornerShape(18.dp)).clip(RoundedCornerShape(18.dp)).clickable { tune(s, grid, play) }, logo = true)
                        }
                        repeat(3 - line.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                if (grid.isEmpty()) Text("No station available. Check your connection.", color = Color.Gray)
            }
        }
        if (onAir.isNotEmpty()) item {
            Text("On Air Now", Modifier.padding(20.dp, 24.dp, 20.dp, 12.dp), fontSize = 22.sp, fontWeight = FontWeight.Bold)
            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(onAir) { s ->
                    Column(Modifier.fillParentMaxWidth(.9f).clip(RoundedCornerShape(14.dp)).clickable { tune(s, onAir, play) }) {
                        Art(s, Modifier.fillMaxWidth().aspectRatio(1.45f))
                        Column(Modifier.fillMaxWidth().background(Color(0xFF6E6458)).padding(16.dp, 12.dp).height(62.dp)) {
                            Text(s.sub.ifEmpty { "Live radio" }, color = Color.White.copy(.75f), fontSize = 13.sp, maxLines = 1)
                            Text(s.title, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        items(rows) { shelf ->
            Row(Modifier.clickable { shelves[shelf.title] = shelf.items; open(Page(shelf.title, albumId = "radio:${shelf.title}")) }.padding(20.dp, 24.dp, 20.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(shelf.title, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                SfIcon(R.drawable.sf_chevron_right, null, 15.dp, Color.Gray)
            }
            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(shelf.items) { s ->
                    Column(Modifier.width(170.dp).clickable { tune(s, shelf.items, play) }) {
                        Art(s, Modifier.size(170.dp).clip(RoundedCornerShape(10.dp)))
                        Text(s.title, Modifier.padding(top = 6.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
                        Text(s.sub, color = Color.Gray, maxLines = 1, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun RadioList(title: String, play: Play) {
    val context = LocalContext.current
    val back = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val background = Bg
    val panel = Panel
    val backdrop = rememberCanvasBackdrop { drawRect(background) }
    val stations = shelves[title].orEmpty()
    Column(Modifier.fillMaxSize().background(background).statusBarsPadding()) {
        Box(Modifier.fillMaxWidth().padding(16.dp, 8.dp), Alignment.Center) {
            LiquidButton({ back?.onBackPressed() }, backdrop, Modifier.align(Alignment.CenterStart).size(52.dp), surfaceColor = panel) { SfIcon(R.drawable.sf_chevron_left, "Back", 20.dp, Fg) }
            Text(title, Modifier.padding(horizontal = 60.dp), fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 12.dp, bottom = 190.dp)) {
            items(stations) { s ->
                Row(Modifier.fillMaxWidth().clickable { tune(s, stations, play) }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Art(s, Modifier.size(100.dp).clip(RoundedCornerShape(8.dp)))
                    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                        Text(s.title, maxLines = 2, fontSize = 17.sp)
                        Text(s.sub, color = Color.Gray, maxLines = 1)
                    }
                    IconButton({
                        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, s.link.ifEmpty { s.title }), null))
                    }) { SfIcon(R.drawable.sf_ellipsis, "Share", 18.dp, Fg) }
                }
                HorizontalDivider(Modifier.padding(start = 114.dp), color = panel)
            }
        }
    }
}