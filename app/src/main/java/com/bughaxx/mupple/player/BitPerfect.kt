package com.bughaxx.mupple

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioMixerAttributes
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.annotation.RequiresApi
import androidx.compose.runtime.*
import androidx.media3.common.C
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.*
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

object BitPerfect {
    var status by mutableStateOf("Not verified")
        private set
    var detail by mutableStateOf("Play a song to check the output.")
        private set
    val enabled get() = Settings.flag("bitperfect", false)
    private var watching = false
    private val media = android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA)
        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC).build()

    private fun set(state: String, why: String) { status = state; detail = why }

    fun dac(context: Context): AudioDeviceInfo? = (context.getSystemService(Context.AUDIO_SERVICE) as AudioManager)
        .getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        .firstOrNull { it.type == AudioDeviceInfo.TYPE_USB_DEVICE || it.type == AudioDeviceInfo.TYPE_USB_HEADSET || it.type == AudioDeviceInfo.TYPE_USB_ACCESSORY }

    fun configure(context: Context, rate: Int, mask: Int, encoding: Int): Int? {
        if (Build.VERSION.SDK_INT < 34) { if (enabled) set("Incompatible", "Requires Android 14 or later."); return null }
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        watch(audio)
        val device = dac(context)
        if (!enabled) {
            device?.let { runCatching { audio.clearPreferredMixerAttributes(media, it) } }
            return null
        }
        if (device == null) { set("Incompatible", "No USB DAC connected."); return null }
        return request(audio, device, rate, mask, encoding)
    }

    @RequiresApi(34)
    private fun request(audio: AudioManager, device: AudioDeviceInfo, rate: Int, mask: Int, encoding: Int): Int? {
        val wanted = if (encoding == C.ENCODING_PCM_16BIT) listOf(AudioFormat.ENCODING_PCM_16BIT, AudioFormat.ENCODING_PCM_32BIT, AudioFormat.ENCODING_PCM_24BIT_PACKED)
        else listOf(AudioFormat.ENCODING_PCM_32BIT, AudioFormat.ENCODING_PCM_24BIT_PACKED)
        if (audio.getSupportedMixerAttributes(device).none { it.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT }) {
            set("Incompatible", "This phone offers no bit-perfect mode. A direct USB driver is needed.")
            return null
        }
        val supported = audio.getSupportedMixerAttributes(device).filter {
            it.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT && it.format.sampleRate == rate && it.format.channelMask == mask
        }
        val match = wanted.firstNotNullOfOrNull { e -> supported.firstOrNull { it.format.encoding == e } }
        if (match == null || !audio.setPreferredMixerAttributes(media, device, match)) {
            audio.clearPreferredMixerAttributes(media, device)
            set("Incompatible", "${device.productName} offers no bit-perfect mode for ${rate / 1000.0} kHz.")
            return null
        }
        val bits = mapOf(AudioFormat.ENCODING_PCM_16BIT to 16, AudioFormat.ENCODING_PCM_24BIT_PACKED to 24, AudioFormat.ENCODING_PCM_32BIT to 32)[match.format.encoding]
        if (audio.getPreferredMixerAttributes(media, device) == match) set("Confirmed by Android", "${device.productName} · $bits-bit / ${rate / 1000.0} kHz")
        else set("Not verified", "Requested, but Android does not report it yet.")
        return match.format.encoding
    }

    private fun watch(audio: AudioManager) {
        if (watching) return
        watching = true
        audio.registerAudioDeviceCallback(object : AudioDeviceCallback() {
            override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) = set("Not verified", "The audio device changed.")
        }, Handler(Looper.getMainLooper()))
    }
}

private fun size(encoding: Int) = when (encoding) { C.ENCODING_PCM_16BIT -> 2; C.ENCODING_PCM_24BIT -> 3; else -> 4 }

@SuppressLint("UnsafeOptInUsageError")
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
private class Repack(output: AudioOutput, private val from: Int, private val to: Int) : ForwardingAudioOutput(output) {
    private var out = ByteBuffer.allocateDirect(0)

    override fun write(buffer: ByteBuffer, encodedAccessUnitCount: Int, presentationTimeUs: Long): Boolean {
        val samples = buffer.remaining() / size(from)
        if (out.capacity() < samples * size(to)) out = ByteBuffer.allocateDirect(samples * size(to))
        out.clear().limit(samples * size(to))
        out.order(ByteOrder.nativeOrder())
        val source = buffer.duplicate().order(ByteOrder.nativeOrder())
        repeat(samples) {
            val value = if (from == C.ENCODING_PCM_FLOAT) (source.float * 8388608f).roundToInt().coerceIn(-8388608, 8388607) shl 8
            else source.short.toInt() shl 16
            if (to == C.ENCODING_PCM_32BIT) out.putInt(value)
            else { out.put((value shr 8).toByte()); out.put((value shr 16).toByte()); out.put((value shr 24).toByte()) }
        }
        out.flip()
        super.write(out, encodedAccessUnitCount, presentationTimeUs)
        buffer.position(buffer.position() + out.position() / size(to) * size(from))
        return !buffer.hasRemaining()
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
private class Provider(private val context: Context) : ForwardingAudioOutputProvider(AudioTrackAudioOutputProvider.Builder(context).build()) {
    private var repack: Pair<Int, Int>? = null

    override fun getOutputConfig(formatConfig: AudioOutputProvider.FormatConfig): AudioOutputProvider.OutputConfig {
        val config = super.getOutputConfig(formatConfig)
        repack = null
        val target = BitPerfect.configure(context, config.sampleRate, config.channelMask, config.encoding)
        if (target == null || target == config.encoding) return config
        repack = config.encoding to target
        return config.buildUpon().setEncoding(target).setBufferSize(config.bufferSize / size(config.encoding) * size(target)).build()
    }

    override fun getAudioOutput(config: AudioOutputProvider.OutputConfig): AudioOutput {
        val output = super.getAudioOutput(config)
        val change = repack
        return if (change != null && change.second == config.encoding) Repack(output, change.first, change.second) else output
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class HiFiRenderersFactory(context: Context) : DefaultRenderersFactory(context) {
    override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioOutputPlaybackParams: Boolean): AudioSink =
        DefaultAudioSink.Builder(context)
            .setEnableFloatOutput(enableFloatOutput || BitPerfect.enabled)
            .setAudioOutputProvider(Provider(context))
            .build()
}