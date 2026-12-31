package com.bughaxx.mupple

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.foundation.clickable
import androidx.compose.runtime.*

enum class Quality(val label: String) { Lossless("Lossless"), HiRes("Hi-Res Lossless"), Atmos("Dolby Atmos") }

val Song.detail: String?
    get() = if (bitDepth > 0 && samplingRate > 0) "$bitDepth-bit / ${
        java.text.DecimalFormat(
            "0.#",
            java.text.DecimalFormatSymbols(java.util.Locale.US)
        ).format(samplingRate / 1000.0)
    } kHz" else null
val Song.quality: Quality?
    get() {
        val type = suffix.lowercase()
        val mp4 = type == "m4a" || type == "mp4"
        val atmos =
            channels > 2 && (type == "ec3" || type == "eac3" || (mp4 && bitRate in 384..1024))
        val lossless = type in listOf(
            "flac",
            "alac",
            "wav",
            "aif",
            "aiff"
        ) || (mp4 && bitDepth > 0 && bitRate > 400)
        return when {
            atmos -> Quality.Atmos
            !lossless -> null
            samplingRate > 48000 -> Quality.HiRes
            else -> Quality.Lossless
        }
    }

@Composable
fun QualityBadge(quality: Quality, color: Color, modifier: Modifier = Modifier, detail: String? = null) {
    if (!Settings.flag("badges", true)) return
    val context = LocalContext.current
    val dolby = context.resources.getIdentifier(
        "ic_modern_custom_0_dolbyatmos",
        "drawable",
        context.packageName
    )
    var expanded by remember(detail) { mutableStateOf(false) }
    Row(modifier.clickable(detail != null) { expanded = !expanded }, verticalAlignment = Alignment.CenterVertically) {
        if (quality != Quality.Atmos) {
            Image(
                painterResource(R.drawable.am_lossless_left),
                null,
                Modifier.height(9.dp),
                colorFilter = ColorFilter.tint(color)
            )
            Image(
                painterResource(R.drawable.am_lossless_right),
                null,
                Modifier.height(9.dp),
                colorFilter = ColorFilter.tint(color)
            )
        } else if (dolby != 0) Image(
            painterResource(dolby),
            null,
            Modifier.height(10.dp),
            colorFilter = ColorFilter.tint(color)
        )
        Text(
            " ${if (expanded && detail != null) detail else quality.label}",
            color = color,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}