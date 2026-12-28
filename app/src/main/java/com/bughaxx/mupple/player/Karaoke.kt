package com.bughaxx.mupple

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText

/** The player position, read again on every frame so the wipe is smooth. */
@Composable
fun rememberPosition(read: () -> Long): LongState {
    val latest by rememberUpdatedState(read)
    val position = remember { mutableLongStateOf(read()) }
    LaunchedEffect(Unit) {
        while (true) withFrameNanos { position.longValue = latest() }
    }
    return position
}

/** A dim line with a bright copy on top, revealed letter by letter as each word is sung. */
@Composable
fun KaraokeLine(
    line: Line,
    position: LongState,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = LocalContentColor.current,
) {
    var layout by remember(line) { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        text = line.text,
        style = style,
        color = color.copy(alpha = 0.35f),
        onTextLayout = { layout = it },
        modifier = modifier.drawWithContent {
            drawContent()
            val result = layout ?: return@drawWithContent
            // Read while drawing, so a new frame only redraws and does not recompose.
            val now = position.longValue
            val lit = Path()
            var offset = 0
            for (word in line.words) {
                val letters = word.text.trimEnd().length
                val progress = ((now - word.start).toFloat() / (word.end - word.start).coerceAtLeast(1)).coerceIn(0f, 1f)
                for (i in 0 until letters) {
                    val part = (progress * letters - i).coerceIn(0f, 1f)
                    if (part > 0f) {
                        val box = result.getBoundingBox(offset + i)
                        lit.addRect(Rect(box.left, box.top, box.left + box.width * part, box.bottom))
                    }
                }
                offset += word.text.length
            }
            clipPath(lit) { drawText(result, color = color) }
        },
    )
}