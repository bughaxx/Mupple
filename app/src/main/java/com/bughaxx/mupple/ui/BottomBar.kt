package com.bughaxx.mupple

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.ui.res.painterResource
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import coil.compose.AsyncImage
import com.kyant.backdrop.Backdrop

private enum class Mode { Full, Compact, Search }
private class Slot(val x: Dp, val y: Dp, val w: Dp, val h: Dp)

/** Each element keeps one instance and glides to its place in the new composition. */
@Composable
private fun Modifier.slot(s: Slot): Modifier {
    val motion = spring<Dp>(.8f, 380f)
    val x by animateDpAsState(s.x, motion, label = "x")
    val y by animateDpAsState(s.y, motion, label = "y")
    val w by animateDpAsState(s.w, motion, label = "w")
    val h by animateDpAsState(s.h, motion, label = "h")
    return offset(x, -y).size(w, h)
}

private var lastTab by mutableIntStateOf(0)
@Composable
fun BottomBar(
    tab: Int, collapsed: Boolean, opened: Boolean, backdrop: Backdrop, player: Player?, item: MediaItem?, playing: Boolean,
    query: String, onQuery: (String) -> Unit, art: Modifier, open: () -> Unit, select: (Int) -> Unit
) {
    if (tab < 4) lastTab = tab

    val keyboard = WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0
    val mode = if (collapsed && !keyboard) Mode.Compact else if (tab == 4 && !opened) Mode.Search else Mode.Full

    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) {
            r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let(onQuery)
        }
    }
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val typing = tab == 4 && WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0

    BoxWithConstraints(Modifier.fillMaxWidth().height(122.dp), Alignment.BottomStart) {
        val all = maxWidth
        val small = 54.dp
        val gap = 8.dp

        val mini = if (mode == Mode.Compact) {
            Slot(small + gap, 0.dp, all - (small + gap) * 2, small)
        } else {
            Slot(0.dp, 72.dp, all, 50.dp)
        }

        val left = if (mode == Mode.Full) {
            Slot(0.dp, 0.dp, all - 72.dp, 64.dp)
        } else {
            Slot(0.dp, 0.dp, small, small)
        }

        val right = when (mode) {
            Mode.Full -> Slot(all - 64.dp, 0.dp, 64.dp, 64.dp)
            Mode.Compact -> Slot(all - small, 0.dp, small, small)
            Mode.Search -> if (typing) Slot(0.dp, 0.dp, all - small - gap, small) else Slot(small + gap, 0.dp, all - small - gap, small)
        }

        Box(Modifier.slot(left), Alignment.CenterStart) {
            AnimatedVisibility(
                mode == Mode.Full,
                enter = fadeIn() + scaleIn(
                    initialScale = .3f,
                    transformOrigin = TransformOrigin(0f, .5f)
                ),
                exit = fadeOut() + scaleOut(
                    targetScale = .3f,
                    transformOrigin = TransformOrigin(0f, .5f)
                )
            ) {
                // Fixed width: the tab component must not be measured while the slot is animating.
                Box(
                    Modifier.wrapContentWidth(Alignment.Start, unbounded = true)
                        .width(all - 72.dp)
                ) {
                    if (tab == 4) PlainNavBar(backdrop, select) else NavBar(lastTab, backdrop, select)
                }
            }

            AnimatedVisibility(
                mode != Mode.Full && !typing,
                enter = fadeIn() + scaleIn(),
                exit = fadeOut() + scaleOut()
            ) {
                Box(
                    Modifier.size(small).glass(backdrop).clickable {
                        select(if (opened) 0 else if (tab == 4) lastTab else tab)                    },
                    Alignment.Center
                ) {
                    SfIcon(
                        if (opened) TabIcons[0] else TabIcons[lastTab],
                        "Back",
                        26.dp,
                        if (tab == 4) Fg else Accent                    )
                }
            }
        }

        Box(
            Modifier.slot(right).glass(backdrop).clickable(mode != Mode.Search) {
                select(4)
            },
            Alignment.CenterStart
        ) {
            if (mode != Mode.Search) {
                Icon(
                    painterResource(R.drawable.ic_modern_navigation_search),
                    "Search",
                    Modifier.align(Alignment.Center).size(26.dp),
                    if (tab == 4) Accent else Fg
                )
            } else {
                Row(
                    Modifier.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SfIcon(R.drawable.ic_modern_navigation_search, null, 20.dp, Fg)

                    Box(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                        if (query.isEmpty()) {
                            Text(
                                "Artists, Songs, Lyrics and more",
                                color = Color.Gray,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        BasicTextField(
                            query,
                            onQuery,
                            Modifier.fillMaxWidth(),
                            singleLine = true,
                            textStyle = TextStyle(
                                color = Fg,
                                fontFamily = Inter,
                                fontSize = 16.sp
                            ),
                            cursorBrush = SolidColor(Accent)
                        )
                    }

                    Icon(
                        painterResource(R.drawable.sf_music_microphone),
                        "Voice search",
                        Modifier.size(22.dp).clickable {
                            try {
                                voice.launch(
                                    Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                                        .putExtra(
                                            RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                            RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                                        )
                                )
                            } catch (e: android.content.ActivityNotFoundException) {
                            }
                        }
                    )
                    if (query.isNotEmpty()) Box(Modifier.padding(start = 10.dp).size(22.dp).clip(CircleShape).background(Color.Black).clickable { onQuery("") }, Alignment.Center) {
                        SfIcon(R.drawable.sf_xmark, "Clear", 10.dp, Color.White)
                    }
                }
            }
        }
        if (typing) Box(Modifier.align(Alignment.BottomEnd).size(small).glass(backdrop).clickable { onQuery(""); focus.clearFocus() }, Alignment.Center) {
            SfIcon(R.drawable.sf_xmark, "Close search", 20.dp, Fg)
        }
        if (item != null) {
            Row(
                Modifier.slot(mini).sheetDrag().glass(backdrop).clickable(onClick = open)                    .padding(start = 14.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AsyncImage(
                    item.mediaMetadata.artworkUri,
                    null,
                    art.size(34.dp).clip(RoundedCornerShape(5.dp)),
                    contentScale = ContentScale.Crop
                )

                Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                    Text(
                        "${item.mediaMetadata.title}",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontSize = 14.sp,
                        lineHeight = 17.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        "${item.mediaMetadata.artist}",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontSize = 13.sp,
                        lineHeight = 16.sp,
                    )
                }

                IconButton(
                    {
                        player?.let {
                            if (playing) it.pause() else it.play()
                        }
                    },
                    Modifier.size(40.dp)
                ) {
                    SfIcon(
                        if (playing) R.drawable.sf_pause_fill else R.drawable.sf_play_fill,
                        "Play or pause",
                        22.dp,
                        Fg
                    )
                }

                AnimatedVisibility(mode != Mode.Compact) {
                    IconButton(
                        { player?.seekToNext() },
                        Modifier.size(40.dp)
                    ) {
                        SfIcon(R.drawable.sf_forward_fill, "Next", 26.dp, Fg)
                    }
                }
            }
        }
    }
}
@Composable
private fun PlainNavBar(backdrop: Backdrop, select: (Int) -> Unit) =
    Row(Modifier.height(64.dp).glass(backdrop), verticalAlignment = Alignment.CenterVertically) {
        listOf("Home", "New", "Radio", "Library").forEachIndexed { i, label ->
            Column(Modifier.weight(1f).clickable { select(i) }, horizontalAlignment = Alignment.CenterHorizontally) {
                SfIcon(TabIcons[i], null, 26.dp, Fg)
                Text(label, color = Fg, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }