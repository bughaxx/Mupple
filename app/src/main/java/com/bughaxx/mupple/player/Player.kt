package com.bughaxx.mupple

import android.content.Context
import android.media.AudioManager
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.res.painterResource
import androidx.media3.common.*
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot

@Composable
fun Bar(value: Float, modifier: Modifier, change: (Float) -> Unit, done: () -> Unit = {}) {
    val onChange by rememberUpdatedState(change)
    val onDone by rememberUpdatedState(done)
    Box(
        modifier
            .height(28.dp)
            .pointerInput(Unit) {
                detectTapGestures {
                    onChange(
                        (it.x / size.width).coerceIn(
                            0f,
                            1f
                        )
                    ); onDone()
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(onDragEnd = { onDone() }) { c, _ ->
                    onChange(
                        (c.position.x / size.width).coerceIn(0f, 1f)
                    )
                }
            },
        Alignment.CenterStart
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(CircleShape)
                .background(Color.White.copy(.25f))
        ) {
            Box(
                Modifier
                    .fillMaxWidth(value.coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .background(Color.White.copy(.7f))
            )
        }
    }
}

@Composable
fun SfIcon(id: Int, label: String?, size: Dp, tint: Color = Color.White) =
    Icon(painterResource(id), label, Modifier.size(size), tint)

@Composable
fun FullPlayer(
    api: Navidrome,
    player: Player,
    item: MediaItem,
    tick: Int,
    liked: Boolean,
    like: () -> Unit,
    art: Modifier,
    close: () -> Unit
) {
    val context = LocalContext.current
    val image = item.mediaMetadata.artworkUri
    var base by remember { mutableStateOf(Color(0xFF12303A)) }
    LaunchedEffect(image) {
        dominant(context, image)?.let {
            base = lerp(it.copy(alpha = 1f), Color.Black, .45f)
        }
    }
    val background by animateColorAsState(base, tween(600), label = "bg")
    var mode by remember { mutableIntStateOf(0) } // 0 cover, 1 lyrics, 2 queue
    var position by remember { mutableLongStateOf(0) }
    var drag by remember { mutableStateOf<Float?>(null) }
    var atmos by remember(item.mediaId) { mutableStateOf(false) }
    LaunchedEffect(item) {
        while (true) {
            position = player.currentPosition
            atmos =
                player.currentTracks.groups.any { it.isSelected && it.getTrackFormat(0).sampleMimeType == MimeTypes.AUDIO_E_AC3_JOC }
            delay(250)
        }
    }
    val words by key(item.mediaId) {
        load(item.mediaId, emptyList<Line>()) {
            lyrics(
                api,
                item.mediaId,
                "${item.mediaMetadata.title}",
                "${item.mediaMetadata.artist}"
            )
        }
    }
    val song by key(item.mediaId) { load<Song?>(item.mediaId, null) { api.song(item.mediaId) } }
    val playing =
        remember(tick) { if (Cast.device != null) player.playWhenReady else player.isPlaying }
    val duration = player.duration.coerceAtLeast(1)
    fun time(ms: Long) = "%d:%02d".format(ms / 60000, ms / 1000 % 60)
    val offset = remember { androidx.compose.animation.core.Animatable(0f) }
    val scope = rememberCoroutineScope()
    val faint = Color.White.copy(.6f)

    @Composable
    fun Circle(icon: Int, label: String, modifier: Modifier = Modifier, click: () -> Unit) =
        Box(
            modifier
                .padding(start = 12.dp)
                .size(32.dp)
                .clip(CircleShape)
                .background(Color.White.copy(.13f))
                .clickable(onClick = click), Alignment.Center
        ) { SfIcon(icon, label, 20.dp) }

    @Composable
    fun Info(modifier: Modifier) =
        Row(modifier.height(48.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "${item.mediaMetadata.title}",
                    Modifier.basicMarquee(),
                    fontSize = 20.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                Text(
                    "${item.mediaMetadata.artist}",
                    Modifier.clickable { Nav.artist = "${item.mediaMetadata.artist}" },
                    color = faint,
                    fontSize = 19.sp,
                    lineHeight = 23.sp,
                    maxLines = 1
                )
            }
            Circle(
                if (liked) R.drawable.sf_star_fill else R.drawable.sf_star,
                "Favorite",
                click = like
            )
            var at by remember { mutableFloatStateOf(0f) }
            Circle(
                R.drawable.sf_ellipsis,
                "More",
                Modifier.onGloballyPositioned { at = it.positionInRoot().y }) {
                Menu.anchor = at
                Menu.target = MenuTarget(
                    "${item.mediaMetadata.title}",
                    "${item.mediaMetadata.artist}",
                    songId = item.mediaId
                ) { listOf(api.song(item.mediaId)) }
            }
        }

    @Composable
    fun Control(icon: Int, label: String, size: Dp, click: () -> Unit) =
        IconButton(click, Modifier.size(72.dp)) { SfIcon(icon, label, size) }

    Box(
        Modifier
            .fillMaxSize()
            .sheetDrag()
            .background(background)
    ) {
        // Edge to edge cover that melts into the background colour.
        if (mode == 0) AsyncImage(
            image,
            null,
            art
                .fillMaxWidth()
                .aspectRatio(.85f)
                .drawWithContent {
                    drawContent()
                    drawRect(Brush.verticalGradient(.6f to Color.Transparent, 1f to background))
                },
            contentScale = ContentScale.Crop
        )

        Column(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                Modifier
                    .clickable(onClick = close)
                    .padding(10.dp)
                    .size(36.dp, 5.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(.4f))
            )
            Column(Modifier
                .weight(1f)
                .fillMaxWidth(), Arrangement.Bottom) {
                if (mode == 2) QueueView(player, tick, Modifier.fillMaxSize())
                else if (mode == 1) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AsyncImage(image, null, art
                            .size(64.dp)
                            .clip(RoundedCornerShape(8.dp)))
                        Info(Modifier
                            .weight(1f)
                            .padding(start = 12.dp))
                    }
                    // Read on every frame: the 250 ms `position` above is too coarse for word by word.
                    val karaoke = rememberPosition { player.currentPosition }
                    val current by remember(words) { derivedStateOf { words.indexOfLast { it.time in 0..karaoke.longValue } } }
                    val style = LocalTextStyle.current.merge(
                        TextStyle(
                            fontSize = 26.sp,
                            lineHeight = 32.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    val list = rememberLazyListState()
                    LaunchedEffect(current) {
                        if (current >= 0) list.animateScrollToItem(
                            current,
                            -200
                        )
                    }
                    LazyColumn(Modifier
                        .weight(1f)
                        .padding(top = 20.dp), list) {
                        if (words.isEmpty()) item { Text("No lyrics found") }
                        itemsIndexed(words) { i, l ->
                            val line = Modifier
                                .fillMaxWidth()
                                .clickable(l.time >= 0) { player.seekTo(l.time) }
                                .padding(vertical = 8.dp)
                            if (i == current && l.words.isNotEmpty()) KaraokeLine(
                                l,
                                karaoke,
                                style,
                                line,
                                Color.White
                            )
                            else Text(
                                l.text,
                                line,
                                color = Color.White.copy(if (i == current || l.time < 0) 1f else .35f),
                                style = style
                            )
                        }
                    }
                } else Info(Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(22.dp))
            Bar(
                drag ?: (position.toFloat() / duration),
                Modifier.fillMaxWidth(),
                { drag = it }) {
                drag?.let { player.seekTo((it * duration).toLong()) }; drag = null
            }
            Box(Modifier
                .fillMaxWidth()
                .height(22.dp)) {
                Text(
                    time(position),
                    Modifier.align(Alignment.CenterStart),
                    color = faint,
                    fontSize = 12.sp
                )
                (if (atmos) Quality.Atmos else song?.quality)?.let {
                    QualityBadge(
                        it, faint, Modifier
                            .align(Alignment.Center)
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color.White.copy(.13f))
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        detail = song?.detail
                    )
                }
                Text(
                    "−" + time((duration - position).coerceAtLeast(0)),
                    Modifier.align(Alignment.CenterEnd),
                    color = faint,
                    fontSize = 12.sp
                )
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(112.dp),
                Arrangement.SpaceEvenly,
                Alignment.CenterVertically
            ) {
                Control(R.drawable.sf_backward_fill, "Previous", 46.dp) { player.seekToPrevious() }
                PlayPause(playing) { if (playing) player.pause() else player.play() }
                Control(R.drawable.sf_forward_fill, "Next", 46.dp) { player.seekToNext() }
            }
            Spacer(Modifier.height(14.dp))
            val audio = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
            val max = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC) }
            var volume by remember {
                mutableFloatStateOf(
                    audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                SfIcon(R.drawable.sf_speaker_fill, null, 14.dp, faint)
                Bar(
                    if (Cast.device != null) Cast.volume else volume,
                    Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp),
                    {
                        if (Cast.device != null) Cast.changeVolume(it)
                        else {
                            volume = it; audio.setStreamVolume(
                                AudioManager.STREAM_MUSIC,
                                (it * max).toInt(),
                                0
                            )
                        }
                    })
                SfIcon(R.drawable.sf_speaker_wave_3_fill, null, 18.dp, faint)
            }
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .padding(horizontal = 22.dp),
                Arrangement.SpaceBetween,
                Alignment.CenterVertically
            ) {
                IconButton({
                    mode = if (mode == 1) 0 else 1
                }) {
                    SfIcon(
                        if (mode == 1) R.drawable.sf_quote_bubble_fill else R.drawable.sf_quote_bubble,
                        "Lyrics",
                        26.dp,
                        faint
                    )
                }
                IconButton({ Cast.menu = true }) {
                    SfIcon(
                        if (Cast.device == null) R.drawable.sf_airplay_audio else R.drawable.sf_hifispeaker,
                        "Output",
                        26.dp,
                        faint
                    )
                }
                IconButton({
                    mode = if (mode == 2) 0 else 2
                }) {
                    SfIcon(
                        if (mode == 2) R.drawable.sf_list_bullet_circle_fill else R.drawable.sf_list_bullet,
                        "Queue",
                        if (mode == 2) 34.dp else 26.dp,
                        faint
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        if (Cast.menu) OutputMenu(player, background)
    }
}