package com.bughaxx.mupple

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import androidx.media3.common.Player

fun applyBehaviors(context: Context, player: Player): AutoCloseable {
    QueueState.autoplay = Settings.flag("autoplay", false)
    QueueState.fade = Settings.flag("fade", false) && !BitPerfect.enabled
    player.addListener(object : Player.Listener {
        override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
            if (reason == Player.DISCONTINUITY_REASON_SEEK && oldPosition.mediaItemIndex != newPosition.mediaItemIndex &&
                player.repeatMode == Player.REPEAT_MODE_ONE && Settings.flag("stopRepeat", true)) player.repeatMode = Player.REPEAT_MODE_OFF
        }
    })
    val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    val headphones = listOf(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_USB_HEADSET)
    val callback = object : AudioDeviceCallback() {
        private var ready = false
        override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) {
            if (ready && Settings.flag("headphones", false) && player.mediaItemCount > 0 && added.any { it.isSink && it.type in headphones }) player.play()
            ready = true
        }
    }
    audio.registerAudioDeviceCallback(callback, null)
    return AutoCloseable { audio.unregisterAudioDeviceCallback(callback) }
}