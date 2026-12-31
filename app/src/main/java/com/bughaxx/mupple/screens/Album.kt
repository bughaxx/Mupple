package com.bughaxx.mupple

import android.content.Intent
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.*
import coil.compose.AsyncImage
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.*
import com.kyant.backdrop.catalog.components.LiquidButton
import kotlinx.coroutines.launch

@Composable
private fun Glass(
    icon: Int,
    label: String,
    backdrop: Backdrop,
    surface: Color,
    tint: Color,
    click: () -> Unit
) =
    LiquidButton(click, backdrop, Modifier.size(52.dp), surfaceColor = surface) {
        SfIcon(
            icon,
            label,
            20.dp,
            tint
        )
    }

@Composable
fun AlbumScreen(api: Navidrome, page: Page, play: Play) {
    val id = page.albumId
    val songs by load(page, emptyList(), page.load)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val back = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val panel = Panel
    var color by remember { mutableStateOf<Color?>(null) }
    var added by remember { mutableStateOf(false) }
    val first = songs.firstOrNull()
    val artist = if (id != null) songs.groupingBy { it.artist }.eachCount()
        .maxByOrNull { it.value }?.key.orEmpty()
    else songs.map { it.artist }.distinct().singleOrNull().orEmpty()
    LaunchedEffect(first?.cover) {
        if (first != null) color = dominant(context, api.cover(first.cover))?.copy(alpha = 1f)
    }
    val background by animateColorAsState(color ?: panel, label = "album")
    val ink = if (background.luminance() > .3f) Color.Black else Color.White
    val soft = ink.copy(.12f)
    val content = rememberLayerBackdrop { drawRect(background); drawContent() }
    val flat = rememberCanvasBackdrop { drawRect(background) }

    CompositionLocalProvider(LocalContentColor provides ink) {
        Box(Modifier
            .fillMaxSize()
            .background(background)) {
            LazyColumn(
                Modifier
                    .fillMaxSize()
                    .layerBackdrop(content)
                    .statusBarsPadding(),
                contentPadding = PaddingValues(20.dp, 72.dp, 20.dp, 190.dp)
            ) {
                item {
                    Column(
                        Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        val covers = songs.filter { it.cover.isNotEmpty() }
                            .distinctBy { it.albumId.ifEmpty { it.cover } }.take(4)
                        val art = Modifier
                            .fillMaxWidth(.78f)
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(10.dp))
                        if (id == null && covers.size == 4) Column(art) {
                            covers.chunked(2).forEach { pair ->
                                Row(Modifier.weight(1f)) {
                                    pair.forEach {
                                        AsyncImage(
                                            api.cover(it.cover),
                                            null,
                                            Modifier
                                                .weight(1f)
                                                .fillMaxHeight(),
                                            contentScale = ContentScale.Crop
                                        )
                                    }
                                }
                            }
                        } else AsyncImage(first?.let { api.cover(it.cover) }, null, art)
                        Text(
                            page.title,
                            Modifier.padding(top = 20.dp),
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            artist,
                            Modifier.clickable(artist.isNotEmpty()) { Nav.artist = artist },
                            fontSize = 20.sp,
                            maxLines = 1
                        )
                        if (id != null) {
                            val quality = songs.map { it.quality }.distinct().singleOrNull()
                            val details = listOfNotNull(
                                first?.genre?.ifEmpty { null },
                                first?.year?.takeIf { it > 0 }?.toString()
                            ).joinToString(" · ")
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    if (quality != null && details.isNotEmpty()) "$details · " else details,
                                    color = ink.copy(.6f),
                                    fontSize = 13.sp
                                )
                                quality?.let { QualityBadge(it, ink.copy(.6f), detail = songs.map { s -> s.detail }.distinct().singleOrNull()) }                            }
                        }
                        Row(
                            Modifier.padding(vertical = 18.dp),
                            Arrangement.spacedBy(16.dp),
                            Alignment.CenterVertically
                        ) {
                            Glass(R.drawable.sf_shuffle, "Shuffle", flat, soft, ink) {
                                play(
                                    songs,
                                    0,
                                    true
                                )
                            }
                            LiquidButton(
                                { play(songs, 0, false) },
                                flat,
                                Modifier.size(190.dp, 52.dp),
                                surfaceColor = ink
                            ) {
                                SfIcon(R.drawable.sf_play_fill, null, 16.dp, background)
                                Text(
                                    "Play",
                                    color = background,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 17.sp
                                )
                            }
                            if (id != null) Glass(
                                if (added) R.drawable.sf_checkmark else R.drawable.sf_plus,
                                "Like album",
                                flat,
                                soft,
                                ink
                            ) {
                                scope.launch {
                                    try {
                                        api.starAlbum(id, !added); added = !added
                                    } catch (e: Exception) {
                                    }
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = soft)
                }
                itemsIndexed(songs) { i, s ->
                    val target =
                        MenuTarget(s.title, s.artist, songId = s.id, inAlbum = id != null) {
                            listOf(s)
                        }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(58.dp)
                            .holdable(target) { play(songs, i, false) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${if (id != null && s.track > 0) s.track else i + 1}",
                            Modifier
                                .width(44.dp)
                                .padding(start = 8.dp),
                            color = ink.copy(.6f)
                        )
                        Text(
                            s.title,
                            Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = 16.sp
                        )
                        MoreButton(target, ink)
                    }
                    HorizontalDivider(Modifier.padding(start = 44.dp), color = soft)
                }
                item {
                    Text("${songs.size} songs, ${songs.sumOf { it.duration } / 60} minutes",
                        Modifier.padding(top = 16.dp),
                        color = ink.copy(.6f),
                        fontSize = 13.sp)
                }
            }
            Row(
                Modifier
                    .statusBarsPadding()
                    .padding(20.dp, 8.dp)
                    .fillMaxWidth(),
                Arrangement.spacedBy(10.dp)
            ) {
                Glass(
                    R.drawable.sf_chevron_left,
                    "Back",
                    content,
                    soft,
                    ink
                ) { back?.onBackPressed() }
                Spacer(Modifier.weight(1f))
                GlassPair(content, soft, ink, share = {
                    context.startActivity(
                        Intent.createChooser(
                            Intent(Intent.ACTION_SEND).setType("text/plain")
                                .putExtra(Intent.EXTRA_TEXT, "${page.title} $artist".trim()), null
                        )
                    )
                }) {
                    Menu.anchor = 100f
                    Menu.target = if (id != null) MenuTarget(
                        page.title,
                        artist,
                        albumId = id
                    ) { songs } else first?.let {
                        MenuTarget(
                            page.title,
                            artist,
                            songId = it.id
                        ) { songs }
                    }
                }
            }
        }
    }
}