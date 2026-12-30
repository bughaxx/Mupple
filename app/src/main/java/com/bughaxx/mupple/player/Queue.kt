package com.bughaxx.mupple

import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.zIndex
import androidx.media3.common.*
import coil.compose.AsyncImage
import com.kyant.backdrop.effects.*
import kotlinx.coroutines.*

object QueueState {
    var autoplay by mutableStateOf(false)
    var fade by mutableStateOf(false)
    var shuffled by mutableStateOf(false)
    val hidden = mutableSetOf<String>() // "Suggest Less", for this session
}

fun Navidrome.mediaItem(s: Song): MediaItem {
    val uri = android.net.Uri.parse(s.url.ifEmpty { url("stream", *(listOf("id" to s.id) + Settings.streamLimit()).toTypedArray()) })
    return MediaItem.Builder().setMediaId(s.id).setUri(uri)
        .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(uri).build())
        .setMediaMetadata(MediaMetadata.Builder().setTitle(s.title).setArtist(s.artist)
            .setArtworkUri(if (s.cover.isEmpty()) null else android.net.Uri.parse(cover(s.cover))).build()).build()
}

/** Shuffles what comes next, so the list on screen is the real playing order. */
fun Player.shuffleUpcoming() {
    val from = currentMediaItemIndex + 1
    if (from < mediaItemCount) replaceMediaItems(from, mediaItemCount, (from until mediaItemCount).map { getMediaItemAt(it) }.shuffled())
    QueueState.shuffled = !QueueState.shuffled
}

/** Keeps similar songs coming, and fades between tracks. */
@Composable
fun QueueEffects(api: Navidrome, player: Player?, tick: Int) {
    val item = remember(tick, player) { player?.currentMediaItem }
    LaunchedEffect(item?.mediaId, QueueState.autoplay, tick) {
        val p = player ?: return@LaunchedEffect
        if (!QueueState.autoplay || item == null || p.mediaItemCount - p.currentMediaItemIndex > 2) return@LaunchedEffect
        try {
            val queued = (0 until p.mediaItemCount).map { p.getMediaItemAt(it).mediaId }.toSet()
            p.addMediaItems(api.smartQueue((0..p.currentMediaItemIndex).map { p.getMediaItemAt(it).mediaId }.takeLast(5), queued).filter { it.id !in queued && it.id !in QueueState.hidden }.take(10).map { api.mediaItem(it) })
        } catch (e: java.io.IOException) { }
    }
    LaunchedEffect(player, QueueState.fade) {
        val p = player ?: return@LaunchedEffect
        p.volume = 1f
        while (QueueState.fade) {
            if (p.duration > 0) p.volume = (minOf(p.currentPosition, p.duration - p.currentPosition) / 3000f).coerceIn(.05f, 1f)
            delay(100)
        }
    }
}

@Composable
fun QueueView(player: Player, tick: Int, modifier: Modifier) {
    val rows = remember { mutableStateListOf<Pair<Int, MediaItem>>() }
    var dragging by remember { mutableStateOf<Int?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(tick) {
        if (dragging == null) { rows.clear(); rows.addAll((player.currentMediaItemIndex + 1 until player.mediaItemCount).map { it to player.getMediaItemAt(it) }) }
    }
    val height = with(LocalDensity.current) { 60.dp.toPx() }
    val repeat = remember(tick) { player.repeatMode != Player.REPEAT_MODE_OFF }

    @Composable
    fun RowScope.Toggle(icon: Int, label: String, on: Boolean, click: () -> Unit) =
        Box(Modifier.weight(1f).height(38.dp).clip(CircleShape).background(Color.White.copy(if (on) .6f else .12f)).clickable(onClick = click), Alignment.Center) {
            SfIcon(icon, label, 20.dp, if (on) Color.Black.copy(.7f) else Color.White)
        }

    Column(modifier) {
        Row(Modifier.padding(vertical = 12.dp), Arrangement.spacedBy(12.dp)) {
            Toggle(R.drawable.sf_shuffle, "Shuffle", QueueState.shuffled) { player.shuffleUpcoming() }
            Toggle(R.drawable.sf_repeat, "Repeat", repeat) { player.repeatMode = if (repeat) Player.REPEAT_MODE_OFF else Player.REPEAT_MODE_ALL }
            Toggle(R.drawable.sf_infinity, "AutoPlay", QueueState.autoplay) { QueueState.autoplay = !QueueState.autoplay }
            Toggle(R.drawable.sf_waveform, "Fade", QueueState.fade) { QueueState.fade = !QueueState.fade }
        }
        Text(if (QueueState.autoplay) "∞ AutoPlay" else "Continue Playing", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text(if (QueueState.autoplay) "Similar music will keep playing" else "Up next", color = Color.White.copy(.6f), fontSize = 14.sp)
        LazyColumn(Modifier.weight(1f).padding(top = 8.dp)) {
            itemsIndexed(rows, key = { _, r -> r.first }) { _, row ->
                val (key, item) = row
                val m = item.mediaMetadata
                Row(Modifier.zIndex(if (dragging == key) 1f else 0f).graphicsLayer { translationY = if (dragging == key) offset else 0f }
                    .then(if (dragging == key) Modifier else Modifier.animateItem())
                    .fillMaxWidth().height(60.dp).clickable { player.seekTo(key, 0) }, verticalAlignment = Alignment.CenterVertically) {
                    AsyncImage(m.artworkUri, null, Modifier.size(48.dp).clip(RoundedCornerShape(6.dp)))
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text("${m.title}", maxLines = 1); Text("${m.artist}", color = Color.White.copy(.6f), maxLines = 1, fontSize = 13.sp) }
                    Icon(androidx.compose.ui.res.painterResource(R.drawable.sf_line_3_horizontal), "Reorder", Modifier.size(40.dp).padding(9.dp).pointerInput(key) {
                        fun drop() {
                            val to = rows.indexOfFirst { it.first == key }
                            if (to >= 0) player.moveMediaItem(key, player.currentMediaItemIndex + 1 + to)
                            dragging = null; offset = 0f
                        }
                        detectDragGestures(onDragStart = { dragging = key }, onDragEnd = ::drop, onDragCancel = ::drop) { change, delta ->
                            change.consume()
                            offset += delta.y
                            val at = rows.indexOfFirst { it.first == key }
                            val to = if (offset > height / 2) at + 1 else if (offset < -height / 2) at - 1 else at
                            if (to != at && to in rows.indices) { rows.add(to, rows.removeAt(at)); offset += if (to > at) -height else height }
                        }
                    }, Color.White.copy(.5f))
                }
            }
        }
    }
}