package com.bughaxx.mupple

import android.content.res.Resources
import androidx.compose.animation.core.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.IconButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.AndroidUiDispatcher
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.*
import kotlinx.coroutines.*

object Sheet {
    var progress by mutableFloatStateOf(0f)
        private set
    private var target by mutableStateOf(false)
    val visible by derivedStateOf { progress > 0f }
    private var job: Job? = null
    private val scope = CoroutineScope(AndroidUiDispatcher.Main)
    private val height get() = Resources.getSystem().displayMetrics.heightPixels.toFloat()

    var open: Boolean
        get() = target
        set(value) = go(value)

    fun drag(dy: Float) {
        job?.cancel()
        progress = (progress - dy / height).coerceIn(0f, 1f)
    }

    fun release(velocity: Float) {
        val next = if (kotlin.math.abs(velocity) > 900) velocity < 0 else progress > if (target) .75f else .25f
        go(next, -velocity / height)
    }

    private fun go(value: Boolean, velocity: Float = 0f) {
        target = value
        job?.cancel()
        job = scope.launch {
            animate(progress, if (value) 1f else 0f, velocity, spring(.9f, 380f, .001f)) { v, _ -> progress = v.coerceIn(0f, 1f) }
        }
    }
}

@Composable
fun Modifier.sheetDrag(): Modifier =
    draggable(rememberDraggableState { Sheet.drag(it) }, Orientation.Vertical, onDragStopped = { Sheet.release(it) })

@Composable
fun PlayPause(playing: Boolean, toggle: () -> Unit) {
    val scale = remember { Animatable(1f) }
    var last by remember { mutableStateOf(playing) }
    LaunchedEffect(playing) {
        if (last != playing) {
            last = playing
            scale.snapTo(.55f)
            scale.animateTo(1f, spring(.35f, 450f))
        }
    }
    IconButton(toggle, Modifier.size(72.dp)) {
        Box(Modifier.graphicsLayer { scaleX = scale.value; scaleY = scale.value }) {
            SfIcon(if (playing) R.drawable.sf_pause_fill else R.drawable.sf_play_fill, "Play or pause", 50.dp)
        }
    }
}

@Composable
fun GlassPair(backdrop: Backdrop, surface: Color, tint: Color, share: () -> Unit, more: () -> Unit) =
    Row(Modifier.height(52.dp).drawBackdrop(backdrop, { CircleShape },
        effects = { vibrancy(); blur(4.dp.toPx()); lens(12.dp.toPx(), 24.dp.toPx()) },
        onDrawSurface = { drawRect(surface) })) {
        Box(Modifier.size(52.dp).clip(CircleShape).clickable(onClick = share), Alignment.Center) { SfIcon(R.drawable.sf_square_and_arrow_up, "Share", 20.dp, tint) }
        Box(Modifier.size(52.dp).clip(CircleShape).clickable(onClick = more), Alignment.Center) { SfIcon(R.drawable.sf_ellipsis, "More", 20.dp, tint) }
    }