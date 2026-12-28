package com.bughaxx.mupple

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.kyant.backdrop.backdrops.rememberCanvasBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.vibrancy
import kotlinx.coroutines.launch

@Composable
fun Library(api: Navidrome, open: (Page) -> Unit, search: () -> Unit) {
    var version by remember { mutableIntStateOf(0) }
    var name by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val recent by load(version, emptyList()) { api.albumCards("newest").take(30) }
    val background = Bg
    val panel = Panel
    val backdrop = rememberCanvasBackdrop { drawRect(background) }
    val playlists = playlistsPage()

    val rows = listOf(
        Triple("Playlists", R.drawable.sf_music_note_list, playlists),
        Triple("Artists", R.drawable.sf_music_microphone, Page("Artists", cards = { api.artists() })),
        Triple("Albums", R.drawable.sf_square_stack, Page("Albums", cards = { api.albumCards("alphabeticalByName") })),
        Triple("Songs", R.drawable.sf_music_note, Page("Songs") { api.allSongs() }),
        Triple("Downloaded", R.drawable.sf_arrow_down_circle, Page("Downloaded") { emptyList() }))

    LazyVerticalGrid(GridCells.Fixed(2), contentPadding = PaddingValues(20.dp, 12.dp, 20.dp, 190.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        item(span = { GridItemSpan(2) }) {
            Row(Modifier.padding(bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Library", Modifier.weight(1f), fontSize = 34.sp, fontWeight = FontWeight.Bold)
                Row(Modifier.height(52.dp).drawBackdrop(backdrop, { CircleShape }, effects = { vibrancy(); blur(4.dp.toPx()) }, onDrawSurface = { drawRect(panel) })) {
                    Box(Modifier.size(52.dp).clip(CircleShape).clickable { name = "" }, Alignment.Center) { SfIcon(R.drawable.sf_text_badge_plus, "New playlist", 20.dp, Fg) }
                    Box(Modifier.size(52.dp).clip(CircleShape).clickable { version++ }, Alignment.Center) { SfIcon(R.drawable.sf_ellipsis, "Refresh", 20.dp, Fg) }
                }
                Spacer(Modifier.width(10.dp))
                Avatar(api, 46.dp) { Account.visible = true }
            }
        }
        items(rows, span = { GridItemSpan(2) }) { (label, icon, page) ->
            Column(Modifier.clickable { open(page) }) {
                Row(Modifier.height(54.dp), verticalAlignment = Alignment.CenterVertically) {
                    SfIcon(icon, null, 22.dp, Red)
                    Text(label, Modifier.weight(1f).padding(start = 18.dp), fontSize = 17.sp)
                    SfIcon(R.drawable.sf_chevron_right, null, 12.dp, Color.Gray)
                }
                HorizontalDivider(Modifier.padding(start = 40.dp), color = panel)
            }
        }
        item(span = { GridItemSpan(2) }) { Section("Recently Added") }
        items(recent) { c ->
            Column(Modifier.padding(bottom = 18.dp).holdable(c.target()) { open(c.page) }) {
                Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(10.dp)).background(panel), Alignment.Center) {
                    AsyncImage(api.cover(c.cover), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
                Text(c.title, Modifier.padding(top = 6.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
                Text(c.sub.ifEmpty { "Unknown Artist" }, color = Color.Gray, maxLines = 1, fontSize = 13.sp)
            }
        }
    }
    name?.let { n -> AlertDialog({ name = null }, title = { Text("New playlist") }, text = { OutlinedTextField(n, { name = it }) },
        confirmButton = { TextButton({ name = null; if (n.isNotBlank()) scope.launch { try { api.createPlaylist(n); version++ } catch (e: Exception) { } } }) { Text("Create") } }) }
}