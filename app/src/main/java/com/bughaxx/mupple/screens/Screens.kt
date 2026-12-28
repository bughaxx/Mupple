package com.bughaxx.mupple

import android.widget.Toast
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import coil.compose.AsyncImage
import kotlinx.coroutines.launch

class Page(val title: String, val cards: (suspend () -> List<Card>)? = null, val albumId: String? = null, val artist: String? = null, val load: suspend () -> List<Song> = { emptyList() })
data class Card(val title: String, val sub: String, val cover: String, val round: Boolean, val page: Page)
typealias Play = (List<Song>, Int, Boolean) -> Unit
private val bottom = PaddingValues(20.dp, 12.dp, 20.dp, 190.dp)

val LocalScreen = compositionLocalOf { "root" }
private val loaded = HashMap<Any, Any?>()

@Suppress("UNCHECKED_CAST")
@Composable
fun <T> load(key: Any?, initial: T, block: suspend () -> T): State<T> {
    val context = LocalContext.current
    val slot = listOf(LocalScreen.current, block.javaClass.name, key)
    return produceState(if (loaded.containsKey(slot)) loaded[slot] as T else initial, key) {
        try { value = block(); loaded[slot] = value }
        catch (e: java.io.IOException) { Toast.makeText(context, "Server unreachable", Toast.LENGTH_SHORT).show() }
        catch (e: org.json.JSONException) { Toast.makeText(context, "Unreadable server response", Toast.LENGTH_SHORT).show() }
        catch (e: IllegalStateException) { }
    }
}

@Composable
fun Header(title: String, actions: @Composable RowScope.() -> Unit = {}) =
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), fontSize = 34.sp, fontWeight = FontWeight.Bold, maxLines = 2)
        actions()
    }

@Composable
fun Round(icon: ImageVector, click: () -> Unit) = Box(Modifier.padding(start = 8.dp).size(40.dp).clip(CircleShape)
    .background(Panel).border(1.dp, Fg.copy(.15f), CircleShape).clickable(onClick = click), Alignment.Center) { Icon(icon, null) }

@Composable
fun Section(text: String) = Text(text, Modifier.padding(top = 20.dp, bottom = 12.dp), fontSize = 22.sp, fontWeight = FontWeight.Bold)

@Composable
fun Pill(text: String, icon: ImageVector, color: Color, modifier: Modifier, click: () -> Unit) =
    Row(modifier.height(48.dp).clip(CircleShape).background(color).clickable(onClick = click), Arrangement.Center, Alignment.CenterVertically) {
        val content = if (color == Color(0xFFE80538)) Color.White else LocalContentColor.current
        Icon(icon, null, tint = content); Spacer(Modifier.width(8.dp)); Text(text, color = content, fontWeight = FontWeight.SemiBold)
    }

@Composable
fun Tile(image: String?, title: String, sub: String, modifier: Modifier, hold: MenuTarget? = null, click: () -> Unit) = Column(modifier.holdable(hold, click)) {
    val square = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(10.dp))
    if (image == null) Box(square.background(Brush.linearGradient(listOf(Color(0xFFFF3D7F), Color(0xFF8A5CFF), Color(0xFF18F0FF)))), Alignment.Center) {
        Icon(Icons.Rounded.Favorite, null, Modifier.fillMaxSize(.45f), Color.White) }
    else AsyncImage(image, null, square.background(Panel), contentScale = ContentScale.Crop)
    Text(title, Modifier.padding(top = 6.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
    if (sub.isNotEmpty()) Text(sub, color = Color.Gray, maxLines = 1, fontSize = 13.sp)
}

fun Card.target() = page.albumId?.let { MenuTarget(title, sub, albumId = it, songs = page.load) }

@Composable
fun CardTile(api: Navidrome, c: Card, open: (Page) -> Unit) {
    val target = if (c.round) Page(c.title, artist = c.title) else c.page
    Column(Modifier.holdable(c.target()) { open(target) }, horizontalAlignment = Alignment.CenterHorizontally) {
        AsyncImage(api.cover(c.cover), null, Modifier.fillMaxWidth().aspectRatio(1f).clip(if (c.round) CircleShape else RoundedCornerShape(8.dp)).background(Panel), contentScale = ContentScale.Crop)
        Text(c.title, Modifier.padding(top = 8.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
        if (c.sub.isNotEmpty()) Text(c.sub, color = Color.Gray, maxLines = 1, fontSize = 12.sp)
    }
}

@Composable
fun CardGrid(api: Navidrome, title: String, cards: List<Card>, empty: String, open: (Page) -> Unit) =
    LazyVerticalGrid(GridCells.Fixed(2), contentPadding = bottom, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item(span = { GridItemSpan(maxLineSpan) }) { Column { Header(title); if (cards.isEmpty()) Text(empty, color = Color.Gray) } }
        items(cards) { CardTile(api, it, open) }
    }

@Composable
fun SongRow(api: Navidrome, s: Song, click: () -> Unit) {
    Row(Modifier.fillMaxWidth().holdable(MenuTarget(s.title, s.artist, songId = s.id) { listOf(s) }, click).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        AsyncImage(if (s.cover.isEmpty()) null else api.cover(s.cover), null, Modifier.size(52.dp).clip(RoundedCornerShape(6.dp)).background(Panel))
        Column(Modifier.padding(start = 12.dp)) {
            Text(s.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(s.artist, color = Color.Gray, maxLines = 1, fontSize = 14.sp)
        }
    }
    HorizontalDivider(Modifier.padding(start = 64.dp))
}

@Composable
fun SongsPage(api: Navidrome, page: Page, open: (Page) -> Unit, play: Play) {
    if (page.albumId?.startsWith("radio:") == true) RadioList(page.title, play)
    else
    if (page.albumId?.startsWith("playlists:") == true) PlaylistsScreen(api, page.albumId.removePrefix("playlists:"), open)
    else if (page.artist != null) ArtistScreen(api, page.artist, open, play)
    else if (page.cards != null) {
        val cards by key(page) { load(page, emptyList(), page.cards) }
        CardGrid(api, page.title, cards, "", open)
    } else AlbumScreen(api, page, play)
}