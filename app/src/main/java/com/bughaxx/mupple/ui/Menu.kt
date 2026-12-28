package com.bughaxx.mupple

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.zIndex
import androidx.media3.common.*
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.*
import kotlinx.coroutines.*

class MenuTarget(val title: String, val artist: String, val songId: String? = null, val albumId: String? = null, val songs: suspend () -> List<Song>)

object Menu {
    var target by mutableStateOf<MenuTarget?>(null)
    var anchor = 0f
}

/** Tap, or hold to open the glass menu at this element. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.holdable(target: MenuTarget?, click: () -> Unit): Modifier {
    var y by remember { mutableFloatStateOf(0f) }
    val haptic = LocalHapticFeedback.current
    return onGloballyPositioned { y = it.positionInRoot().y }.combinedClickable(onClick = click, onLongClick = target?.let { t -> {
        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
        Menu.anchor = y; Menu.target = t
    } })
}

@Composable
fun ContextMenu(api: Navidrome, backdrop: Backdrop, player: Player?) {
    var shown by remember { mutableStateOf<MenuTarget?>(null) }
    Menu.target?.let { shown = it }
    val t = shown ?: return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var lists by remember(t) { mutableStateOf<List<Playlist>?>(null) }
    var credits by remember(t) { mutableStateOf<String?>(null) }
    val surface = if (LocalDark.current) Color(0x99161616) else Color(0xB3FFFFFF)
    val ink = Fg
    fun close() { Menu.target = null }
    fun run(block: suspend () -> Unit) {
        close()
        scope.launch { try { block() } catch (e: CancellationException) { throw e } catch (e: Exception) { android.widget.Toast.makeText(context, "Action failed: ${e.message}", 0).show() } }
    }
    suspend fun queue(next: Boolean, songs: List<Song>) {
        val p = player ?: return
        p.addMediaItems(if (next) (p.currentMediaItemIndex + 1).coerceAtMost(p.mediaItemCount) else p.mediaItemCount, songs.map { api.mediaItem(it) })
        p.prepare()
    }
    BackHandler(Menu.target != null) { close() }

    @Composable
    fun Item(icon: ImageVector, label: String, click: () -> Unit) =
        Row(Modifier.fillMaxWidth().clickable(onClick = click).padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = ink); Spacer(Modifier.width(16.dp)); Text(label, color = ink, fontSize = 17.sp)
        }
    @Composable
    fun RowScope.Top(icon: ImageVector, label: String, click: () -> Unit) =
        Column(Modifier.weight(1f).clickable(onClick = click).padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, tint = ink); Text(label, color = ink, fontSize = 13.sp)
        }

    AnimatedVisibility(Menu.target != null, Modifier.zIndex(10f), enter = fadeIn(), exit = fadeOut()) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black.copy(.2f)).clickable(null, null) { close() }) {
            val density = LocalDensity.current
            val y = with(density) { Menu.anchor.toDp() }.coerceIn(48.dp, (maxHeight - 470.dp).coerceAtLeast(48.dp))
            val grow = Modifier.animateEnterExit(
                enter = scaleIn(spring(.6f, 350f), .2f, TransformOrigin(1f, 0f)),
                exit = scaleOut(targetScale = .4f, transformOrigin = TransformOrigin(1f, 0f)))
            Column(Modifier.align(Alignment.TopEnd).padding(end = 16.dp).offset(y = y).then(grow).width(270.dp)
                .drawBackdrop(backdrop, { RoundedCornerShape(32.dp) },
                    effects = { vibrancy(); blur(16.dp.toPx()); lens(20.dp.toPx(), 40.dp.toPx()) },
                    onDrawSurface = { drawRect(surface) })
                .clickable(null, null) { }.heightIn(max = 460.dp).verticalScroll(rememberScrollState()).padding(vertical = 10.dp)) {
                val playlists = lists
                if (credits != null) Text(credits!!, Modifier.padding(20.dp), color = ink)
                else if (playlists != null) {
                    if (playlists.isEmpty()) Text("No playlists yet", Modifier.padding(20.dp), color = ink)
                    playlists.forEach { p -> Item(Icons.Rounded.QueueMusic, p.name) { run {
                        api.get("updatePlaylist", *(listOf("playlistId" to p.id) + t.songs().map { "songIdToAdd" to it.id }).toTypedArray())
                    } } }
                } else {
                    Row(Modifier.padding(horizontal = 8.dp)) {
                        Top(Icons.Rounded.AddCircle, "Add") { run { queue(false, t.songs()) } }
                        Top(Icons.Rounded.Star, "Favorite") { run { if (t.albumId != null) api.starAlbum(t.albumId, true) else api.star(t.songId!!, true) } }
                        Top(Icons.Rounded.IosShare, "Share") { close()
                            context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "${t.title} — ${t.artist}"), null)) }
                    }
                    HorizontalDivider(Modifier.padding(horizontal = 20.dp))
                    Item(Icons.Rounded.PlaylistAdd, "Add to a Playlist") { scope.launch { try { lists = api.playlists() } catch (e: java.io.IOException) { lists = emptyList() } } }
                    Item(Icons.Rounded.PlaylistPlay, "Play Next") { run { queue(true, t.songs()) } }
                    Item(Icons.Rounded.LowPriority, "Play Last") { run { queue(false, t.songs()) } }
                    Item(Icons.Rounded.Sensors, "Create Station") { run {
                        val seed = t.songs().first()
                        val station = listOf(seed) + api.similar(seed.id)
                        player?.run { setMediaItems(station.map { api.mediaItem(it) }); prepare(); play() }
                    } }
                    Item(Icons.Rounded.Info, "View Credits") { scope.launch { try {
                        val s = t.songs().first()
                        credits = listOf(t.title, "Artist: ${t.artist}", "Year: ${s.year}", "Genre: ${s.genre}", "Format: ${s.suffix}").joinToString("\n")
                    } catch (e: java.io.IOException) { credits = "Server unreachable" } } }
                    Item(Icons.Rounded.ThumbDown, "Suggest Less") { run { QueueState.hidden += t.songs().map { it.id } } }
                }
            }
        }
    }
}