package com.bughaxx.mupple

import android.content.res.Resources
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest

object Morph {
    var mini by mutableStateOf(Rect.Zero)
    var full by mutableStateOf<Rect?>(null)
}

fun Modifier.miniArt(): Modifier = onGloballyPositioned { if (Sheet.progress == 0f) { Morph.mini = it.boundsInRoot(); Morph.full = null } }
    .graphicsLayer { alpha = if (Sheet.progress > 0f) 0f else 1f }

fun Modifier.fullArt(): Modifier = onGloballyPositioned { if (Sheet.progress == 1f) Morph.full = it.boundsInRoot() }
    .graphicsLayer { alpha = if (Sheet.progress < 1f) 0f else 1f }

@Composable
fun MorphCover(model: Any?) {
    val p = Sheet.progress
    if (p <= 0f || p >= 1f) return
    val context = LocalContext.current
    val density = LocalDensity.current
    val width = Resources.getSystem().displayMetrics.widthPixels.toFloat()
    val rect = lerp(Morph.mini, Morph.full ?: Rect(0f, 0f, width, width / .85f), p)
    val request = remember(model) { ImageRequest.Builder(context).data(model).size(coil.size.Size.ORIGINAL).build() }
    AsyncImage(request, null, Modifier.offset { IntOffset(rect.left.toInt(), rect.top.toInt()) }
        .size(with(density) { rect.width.toDp() }, with(density) { rect.height.toDp() })
        .clip(RoundedCornerShape((5f * (1f - p)).dp))
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            drawRect(Brush.verticalGradient(.6f to Color.Black, 1f to Color.Black.copy(1f - p)), blendMode = BlendMode.DstIn)
        }, contentScale = ContentScale.Crop)
}