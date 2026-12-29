package com.bughaxx.mupple

import android.content.Context
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

private var version by mutableIntStateOf(0)
private var built = -1
private var sections by mutableStateOf(listOf<Pair<String, List<Card>>>())
private var reachable by mutableStateOf<Boolean?>(null)

private suspend fun build(api: Navidrome, context: Context): List<Pair<String, List<Card>>> = coroutineScope {
    suspend fun safe(block: suspend () -> List<Card>) = try { block() }
    catch (e: kotlinx.coroutines.CancellationException) { throw e }
    catch (e: Exception) { emptyList() }
    val played = async { safe { api.albumCards("recent") } }
    val frequent = async { safe { api.albumCards("frequent") } }
    val added = async { safe { api.albumCards("newest") } }
    val starred = async { safe { api.albumCards("starred") } }
    val playlists = async { safe { api.playlistCards() } }
    val artists = async { safe { val names = api.liked().map { it.artist }.toSet(); api.artists().filter { it.title in names } } }
    val library = if (Sources.server) Store.albums else emptyList()
    val prefs = context.getSharedPreferences("home", Context.MODE_PRIVATE)
    val shown = prefs.getString("shown", "")!!.split(",").filter { it.isNotEmpty() }
    val recent = played.await()
    val used = recent.take(15).mapNotNull { it.page.albumId }.toMutableSet()
    val taste = Taste(library)
    fun choose(from: List<org.json.JSONObject>) = taste.pick(from, used + shown).ifEmpty { taste.pick(from, used) }
        .also { list -> used += list.map { it.getString("id") } }
    val picks = choose(library)
    val seed = library.filter { a -> recent.take(8).any { it.page.albumId == a.optString("id") } }.randomOrNull()
    val like = seed?.let { s -> choose(library.filter { it.optString("artist") != s.optString("artist") && sharesGenre(s, it) }) }.orEmpty()
    val forgotten = choose(library.filter { it.optInt("playCount") == 0 || it.optString("played") < java.time.Instant.now().minusSeconds(60L * 86400).toString() })
    val fresh = (picks + like + forgotten).map { it.getString("id") }
    prefs.edit().putString("shown", (fresh + shown).distinct().take(120).joinToString(",")).apply()
    val random = if (library.isEmpty()) safe { api.albumCards("random").shuffled().take(15) } else emptyList()
    listOf("Top Picks for You" to picks.map { api.albumCard(it) }, "Recently Played" to recent,
        "More Like ${seed?.optString("name")}" to like.map { api.albumCard(it) }, "Recently Added" to added.await(),
        "Rediscover" to forgotten.map { api.albumCard(it) } + random, "Most Played" to frequent.await().shuffled(),
        "Artists You Like" to artists.await().shuffled(), "Your Playlists" to playlists.await(), "Albums You Like" to starred.await().shuffled())
        .filter { it.second.isNotEmpty() }
}

@Composable
fun CannotConnect(retry: () -> Unit) =
    Column(Modifier.fillMaxSize().background(Bg).padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        Text("Cannot Connect", color = Fg, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text("The page couldn’t be loaded.\nTry again.", Modifier.padding(top = 4.dp), color = Color.Gray, fontSize = 18.sp, lineHeight = 24.sp, textAlign = TextAlign.Center)
        Text("Retry", Modifier.padding(top = 18.dp).clickable(onClick = retry).padding(12.dp), color = Red, fontSize = 18.sp)
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Home(api: Navidrome, open: (Page) -> Unit, play: Play) {
    val context = LocalContext.current
    var refreshing by remember { mutableStateOf(false) }
    var force by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(version, attempt) {
        val online = !Sources.server || !api.loggedIn || try { api.fresh("ping"); true }
        catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: Exception) { false }
        reachable = online
        if (online && (version != built || sections.isEmpty())) {
            if (force) { if (Sources.server) Store.sync(api, true); force = false }
            sections = build(api, context)
            built = version
        }
        refreshing = false
    }
    if (reachable == false && !Sources.local) {
        CannotConnect { reachable = null; attempt++ }
        return
    }
    PullToRefreshBox(refreshing, { refreshing = true; force = true; version++ }, Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 12.dp, bottom = 190.dp)) {
            item {
                Box(Modifier.padding(horizontal = 20.dp)) { Header("Home") { Avatar(api, 46.dp) { Account.visible = true } } }
                if (sections.isEmpty()) Box(Modifier.fillMaxWidth().padding(64.dp), Alignment.Center) { CircularProgressIndicator(color = Red) }
            }
            items(sections, key = { it.first }) { (title, cards) ->
                val large = title == "Top Picks for You"
                Column(Modifier.padding(top = 16.dp)) {
                    Row(Modifier.clickable { open(Page(title, cards = { cards })) }.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(title, Modifier.weight(1f, false), fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        Icon(Icons.Rounded.ChevronRight, "See all", tint = Color.Gray)
                    }
                    LazyRow(Modifier.padding(top = 10.dp), contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(cards.take(15)) { c ->
                            if (c.round) Box(Modifier.width(120.dp)) { CardTile(api, c, open) }
                            else Tile(api.cover(c.cover), c.title, c.sub, Modifier.width(if (large) 240.dp else 156.dp), c.target()) { open(c.page) }
                        }
                    }
                }
            }
        }
    }
}