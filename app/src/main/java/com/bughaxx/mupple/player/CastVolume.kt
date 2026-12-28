package com.bughaxx.mupple

import android.view.KeyEvent
import androidx.media3.common.DeviceInfo
import androidx.media3.common.ForwardingSimpleBasePlayer
import androidx.media3.common.Player
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlin.math.roundToInt

private const val STEPS = 20

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class CastVolumePlayer(player: Player) : ForwardingSimpleBasePlayer(player) {
    fun refresh() = invalidateState()

    override fun getState(): State {
        val state = super.getState()
        if (Cast.device?.rendering == null) return state
        val commands = state.availableCommands.buildUpon()
            .addAll(Player.COMMAND_GET_DEVICE_VOLUME, Player.COMMAND_SET_DEVICE_VOLUME_WITH_FLAGS, Player.COMMAND_ADJUST_DEVICE_VOLUME_WITH_FLAGS)
            .build()
        return state.buildUpon().setAvailableCommands(commands)
            .setDeviceInfo(DeviceInfo.Builder(DeviceInfo.PLAYBACK_TYPE_REMOTE).setMinVolume(0).setMaxVolume(STEPS).build())
            .setDeviceVolume((Cast.volume * STEPS).roundToInt())
            .build()
    }

    private fun change(value: Int): ListenableFuture<*> {
        Cast.changeVolume(value.coerceIn(0, STEPS) / STEPS.toFloat())
        return Futures.immediateFuture(Unit)
    }

    override fun handleSetDeviceVolume(deviceVolume: Int, flags: Int) = change(deviceVolume)
    override fun handleIncreaseDeviceVolume(flags: Int) = change((Cast.volume * STEPS).roundToInt() + 1)
    override fun handleDecreaseDeviceVolume(flags: Int) = change((Cast.volume * STEPS).roundToInt() - 1)
}

fun castKey(event: KeyEvent): Boolean {
    val up = event.keyCode == KeyEvent.KEYCODE_VOLUME_UP
    if (Cast.device?.rendering == null || (!up && event.keyCode != KeyEvent.KEYCODE_VOLUME_DOWN)) return false
    if (event.action == KeyEvent.ACTION_DOWN) Cast.changeVolume((Cast.volume + if (up) .05f else -.05f).coerceIn(0f, 1f))
    return true
}