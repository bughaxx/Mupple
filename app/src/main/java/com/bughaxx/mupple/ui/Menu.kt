package com.bughaxx.mupple

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.zIndex
import androidx.media3.common.*
import coil.compose.AsyncImage
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.*
import kotlinx.coroutines.*
import org.json.JSONObject

class MenuTarget(val title: String, val artist: String, val songId: String? = null, val albumId: String? = null,
                 val preview: Boolean = false, val inAlbum: Boolean = false, val songs: suspend () -> List<Song>)

object Menu {
    var target by mutableStateOf<MenuTarget?>(null)
    var origin by mutableStateOf<Rect?>(null)
    var go by mutableStateOf<Page?>(null)
    var anchor = 0f
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.holdable(target: MenuTarget?, click: () -> Unit): Modifier {
    var bounds by remember { mutableStateOf(Rect.Zero) }
    val haptic = LocalHapticFeedback.current
    return onGloballyPositioned { bounds = it.boundsInRoot() }.combinedClickable(onClick = click, onLongClick = target?.let { t -> {
        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
        Menu.origin = bounds; Menu.target = t
    } })
}

@Composable
fun MoreButton(target: MenuTarget, tint: Color, modifier: Modifier = Modifier) {
    var bounds by remember { mutableStateOf(Rect.Zero) }
    Box(modifier.size(32.dp).onGloballyPositioned { bounds = it.boundsInRoot() }
        .alpha(if (Menu.target != null && Menu.origin == bounds) 0f else 1f)
        .clip(CircleShape).clickable { Menu.origin = bounds; Menu.target = target }, Alignment.Center) {
        SfIcon(R.drawable.sf_ellipsis, "More", 18.dp, tint)
    }
}

@Composable
fun ContextMenu(api: Navidrome, backdrop: Backdrop, player: Player?) {
    var shown by remember { mutableStateOf<MenuTarget?>(null) }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Menu.target) {
        if (Menu.target != null) {
            shown = Menu.target
            progress.snapTo(0f)
            progress.animateTo(1f, spring(.76f, 320f, .001f))
        } else if (shown != null) {
            progress.animateTo(0f, spring(1f, 500f, .001f))
            shown = null
            Menu.origin = null
        }
    }
    val t = shown ?: return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var lists by remember(t) { mutableStateOf<List<Playlist>?>(null) }
    var credits by remember(t) { mutableStateOf<String?>(null) }
    var info by remember(t) { mutableStateOf<JSONObject?>(null) }
    var height by remember(t) { mutableIntStateOf(0) }
    val local = t.songId?.startsWith("local:") == true
    LaunchedEffect(t) {
        if (t.songId != null && !local) info = runCatching { api.get("getSong", "id" to t.songId).getJSONObject("song") }.getOrNull()
    }
    val surface = if (LocalDark.current) Color(0x99161616) else Color(0xB3FFFFFF)
    val solid = if (LocalDark.current) Color(0xFF2A2A2C) else Color.White
    val ink = Fg
    val current = t.songId != null && t.songId == player?.currentMediaItem?.mediaId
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
    fun album() {
        val id = info?.optString("albumId")?.ifEmpty { null } ?: return
        close()
        Menu.go = Page(info?.optString("album").orEmpty(), albumId = id) { api.songs(id) }
    }
    BackHandler(Menu.target != null) { close() }

    @Composable
    fun Item(icon: Painter, label: String, sub: String = "", click: () -> Unit) =
        Row(Modifier.fillMaxWidth().clickable(onClick = click).padding(horizontal = 20.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(21.dp), ink)
            Column(Modifier.padding(start = 16.dp)) {
                Text(label, color = ink, fontSize = 16.sp)
                if (sub.isNotEmpty()) Text(sub, color = ink.copy(.6f), fontSize = 13.sp, maxLines = 1)
            }
        }
    @Composable
    fun RowScope.Top(icon: Painter, label: String, click: () -> Unit) =
        Column(Modifier.weight(1f).clickable(onClick = click).padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, Modifier.size(22.dp), ink); Text(label, color = ink, fontSize = 12.sp)
        }
    @Composable
    fun Line() = HorizontalDivider(Modifier.padding(horizontal = 20.dp, vertical = 4.dp), color = ink.copy(.12f))

    BoxWithConstraints(Modifier.zIndex(10f).fillMaxSize().clickable(null, null) { close() }) {
        val density = LocalDensity.current
        fun px(value: Dp) = with(density) { value.toPx() }
        val screenWidth = constraints.maxWidth.toFloat()
        val screenHeight = constraints.maxHeight.toFloat()
        val source = Menu.origin ?: Rect(screenWidth - px(68.dp), Menu.anchor, screenWidth - px(20.dp), Menu.anchor + px(48.dp))
        val width = px(270.dp)
        val tall = if (height > 0) height.toFloat() else px(400.dp)
        val card = if (t.preview) px(150.dp) else 0f
        val left = (if (source.center.x > screenWidth / 2) source.right - width else source.left).coerceIn(px(16.dp), screenWidth - width - px(16.dp))
        val top = source.top.coerceAtMost(screenHeight - tall - px(48.dp)).coerceAtLeast(px(48.dp) + card)
        val p = progress.value
        val solidness = p.coerceIn(0f, 1f)
        val rect = lerp(source, Rect(left, top, left + width, top + tall), p)
        val start = minOf(source.width, source.height) / 2
        val corner = start + (px(32.dp) - start) * solidness

        if (t.preview) Row(Modifier.offset { IntOffset(left.toInt(), (top - card).toInt()) }.width(290.dp).height(138.dp)
            .graphicsLayer { alpha = solidness; scaleX = .8f + .2f * p; scaleY = .8f + .2f * p }
            .clip(RoundedCornerShape(22.dp)).background(solid).clickable { album() }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            AsyncImage(info?.optString("coverArt")?.ifEmpty { null }?.let { api.cover(it) }, null, Modifier.size(100.dp).clip(RoundedCornerShape(10.dp)))
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(t.title, color = ink, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 2)
                Text(t.artist, color = Color.Gray, fontSize = 14.sp, maxLines = 1)
                Text(listOfNotNull(info?.optString("album")?.ifEmpty { null }, info?.optInt("year")?.takeIf { it > 0 }?.toString()).joinToString(" · "), color = Color.Gray, fontSize = 13.sp, maxLines = 2)
            }
            SfIcon(R.drawable.sf_chevron_right, null, 13.dp, Color.Gray)
        }

        Box(Modifier.offset { IntOffset(rect.left.toInt(), rect.top.toInt()) }
            .size(with(density) { rect.width.coerceAtLeast(1f).toDp() }, with(density) { rect.height.coerceAtLeast(1f).toDp() })
            .drawBackdrop(backdrop, { RoundedCornerShape(corner) },
                effects = { vibrancy(); blur((4 + 12 * solidness).dp.toPx()); lens(20.dp.toPx(), 40.dp.toPx()) },
                onDrawSurface = { drawRect(surface) })
            .clip(RoundedCornerShape(corner)).clickable(null, null) { }) {
            Column(Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).width(270.dp).heightIn(max = 480.dp)
                .onSizeChanged { height = it.height }
                .graphicsLayer { alpha = ((p - .3f) / .7f).coerceIn(0f, 1f) }
                .verticalScroll(rememberScrollState()).padding(vertical = 10.dp)) {
                val playlists = lists
                if (credits != null) Text(credits!!, Modifier.padding(20.dp), color = ink)
                else if (playlists != null) {
                    if (playlists.isEmpty()) Text("No playlists yet", Modifier.padding(20.dp), color = ink)
                    playlists.forEach { list -> Item(rememberVectorPainter(Icons.Rounded.QueueMusic), list.name) { run {
                        api.get("updatePlaylist", *(listOf("playlistId" to list.id) + t.songs().map { "songIdToAdd" to it.id }).toTypedArray())
                    } } }
                } else {
                    Row(Modifier.padding(horizontal = 8.dp)) {
                        if (!current) Top(rememberVectorPainter(Icons.Rounded.AddCircle), "Add") { run { queue(false, t.songs()) } }
                        if (!local) Top(painterResource(R.drawable.sf_star_fill), "Favorite") { run { if (t.albumId != null) api.starAlbum(t.albumId, true) else api.star(t.songId!!, true) } }
                        Top(painterResource(R.drawable.sf_square_and_arrow_up), "Share") {
                            close()
                            context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "${t.title} — ${t.artist}"), null))
                        }
                    }
                    Line()
                    if (!local) Item(painterResource(R.drawable.sf_text_badge_plus), "Add to a Playlist") { scope.launch { try { lists = api.playlists() } catch (e: java.io.IOException) { lists = emptyList() } } }
                    Line()
                    if (!current) Item(rememberVectorPainter(Icons.Rounded.PlaylistPlay), "Play Next") { run { queue(true, t.songs()) } }
                    if (t.albumId != null) Item(rememberVectorPainter(Icons.Rounded.LowPriority), "Play Last") { run { queue(false, t.songs()) } }
                    else if (!local) Item(painterResource(R.drawable.sf_dot_radiowaves_right), "Create Station") { run {
                        val seed = t.songs().first()
                        val station = listOf(seed) + api.similar(seed.id)
                        player?.run { setMediaItems(station.map { api.mediaItem(it) }); prepare(); play() }
                    } }
                    Line()
                    if (t.songId != null && !t.inAlbum && info != null) Item(painterResource(R.drawable.sf_music_note), "Go to Album", info?.optString("album").orEmpty()) { album() }
                    if (!t.preview && t.artist.isNotEmpty()) Item(painterResource(R.drawable.sf_music_microphone), "Go to Artist", t.artist) { close(); Nav.artist = t.artist }
                    Item(painterResource(R.drawable.sf_info_circle), "View Credits") { scope.launch { try {
                        val s = t.songs().first()
                        credits = listOf(t.title, "Artist: ${t.artist}", "Year: ${s.year}", "Genre: ${s.genre}", "Format: ${s.suffix}").joinToString("\n")
                    } catch (e: java.io.IOException) { credits = "Server unreachable" } } }
                    Line()
                    Item(painterResource(R.drawable.sf_hand_thumbsdown), "Suggest Less") { run { QueueState.hidden += t.songs().map { it.id } } }
                }
            }
            if (p < .3f) Box(Modifier.matchParentSize(), Alignment.Center) { SfIcon(R.drawable.sf_ellipsis, null, 18.dp, ink.copy((1 - p / .3f).coerceIn(0f, 1f))) }
        }
    }
}