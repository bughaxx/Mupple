package com.bughaxx.mupple

import android.content.Context
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbManager
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioMixerAttributes
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import java.io.File

private class Check(val verdict: String, val explanation: String, val good: Boolean, val rows: List<Pair<String, String>>)

private fun khz(rates: List<Int>) = if (rates.isEmpty()) "Not reported" else rates.distinct().sorted().joinToString { "${it / 1000.0}".removeSuffix(".0") } + " kHz"

private fun bits(encodings: List<Int>) = encodings.mapNotNull {
    when (it) { AudioFormat.ENCODING_PCM_16BIT -> "16"; AudioFormat.ENCODING_PCM_24BIT_PACKED -> "24"; AudioFormat.ENCODING_PCM_32BIT -> "32"; AudioFormat.ENCODING_PCM_FLOAT -> "32 float"; else -> null }
}.distinct().let { if (it.isEmpty()) "Not reported" else it.joinToString() + " bit" }

private fun declared(): Boolean? {
    val folders = listOf("/vendor/etc", "/odm/etc", "/vendor/etc/audio", "/system/etc").map(::File)
    val all = folders + folders.flatMap { it.listFiles()?.filter { child -> child.isDirectory && child.name.startsWith("sku_") }.orEmpty() }
    val files = all.flatMap { it.listFiles()?.filter { f -> f.name.contains("audio") && f.name.endsWith(".xml") && f.canRead() }.orEmpty() }
    if (files.isEmpty()) return null
    return files.any { runCatching { "AUDIO_OUTPUT_FLAG_BIT_PERFECT" in it.readText() }.getOrDefault(false) }
}

private fun check(context: Context): Check {
    val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    val dac = BitPerfect.dac(context)
    val usb = (context.getSystemService(Context.USB_SERVICE) as UsbManager).deviceList.values.firstNotNullOfOrNull { device ->
        (0 until device.interfaceCount).map { device.getInterface(it) }.firstOrNull { it.interfaceClass == UsbConstants.USB_CLASS_AUDIO }
            ?.let { when (it.interfaceProtocol) { 0x20 -> "UAC2"; 0x30 -> "UAC3"; else -> "UAC1" } }
    }
    val modern = Build.VERSION.SDK_INT >= 34
    val exact = if (Build.VERSION.SDK_INT >= 34 && dac != null) audio.getSupportedMixerAttributes(dac)
        .filter { it.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT }.map { it.format } else emptyList()
    val flag = declared()
    val rows = listOf(
        "Phone" to "${Build.MANUFACTURER} ${Build.MODEL}",
        "Android" to "${Build.VERSION.RELEASE}" + if (modern) "" else " (14 needed)",
        "USB DAC" to (dac?.productName?.toString() ?: "None connected"),
        "USB class" to (usb ?: "Unknown"),
        "Android sample rates" to khz(dac?.sampleRates?.toList().orEmpty()),
        "Android bit depths" to bits(dac?.encodings?.toList().orEmpty()),
        "Bit-perfect in phone config" to when (flag) { true -> "Declared"; false -> "Not declared"; null -> "Unreadable" },
        "Bit-perfect rates" to if (dac == null) "Connect a DAC" else if (exact.isEmpty()) "None" else khz(exact.map { it.sampleRate }),
        "Bit-perfect depths" to if (exact.isEmpty()) "None" else bits(exact.map { it.encoding })
    )
    return when {
        !modern -> Check("Not possible", "Android 14 or later is required. Music plays normally through the Android mixer.", false, rows)
        dac == null -> Check("Connect your DAC", if (flag == true) "Your phone says it can do bit-perfect. Plug in a USB DAC to confirm." else "Plug in a USB DAC, then check again.", false, rows)
        exact.isEmpty() -> Check("Not possible with this phone", "Your DAC works, but Android does not offer a bit-perfect mode here. An app with it's own USB driver can still do it, or some root modules can enable it.", false, rows)
        else -> Check("Bit-perfect available", "Turn on Bit-Perfect Output in Audio Quality. It works for the rates listed below.", true, rows)
    }
}

@Composable
fun AudioCheck(card: Color) {
    val context = LocalContext.current
    var run by remember { mutableIntStateOf(0) }
    val result = remember(run) { check(context) }
    Column(Modifier.padding(top = 20.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(card).padding(20.dp)) {
        Text(result.verdict, color = if (result.good) Color(0xFF34C759) else Color(0xFFFF9F0A), fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(result.explanation, Modifier.padding(top = 6.dp), fontSize = 14.sp, lineHeight = 19.sp)
    }
    Column(Modifier.padding(top = 20.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(card).padding(20.dp, 8.dp)) {
        result.rows.forEach { (label, value) ->
            Column(Modifier.padding(vertical = 8.dp)) {
                Text(label, color = Color.Gray, fontSize = 13.sp)
                Text(value, fontSize = 16.sp)
            }
        }
    }
    Text("Check again", Modifier.fillMaxWidth().padding(top = 12.dp).clickable { run++ }.padding(16.dp), color = Red, fontSize = 17.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
}