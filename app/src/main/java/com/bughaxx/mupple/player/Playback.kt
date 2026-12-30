package com.bughaxx.mupple

import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import kotlinx.coroutines.*

object Favorites {
    var ids by mutableStateOf(setOf<String>())
}

private val favorite = SessionCommand("favorite", Bundle.EMPTY)

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null
    private val scope = MainScope()

    private var behaviors: AutoCloseable? = null

    override fun onCreate() {
        super.onCreate()
        val audio = AudioAttributes.Builder().setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build()
        Settings.init(this)
        val renderers =
            DefaultRenderersFactory(this).setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)
                .setEnableAudioFloatOutput(Settings.flag("float", true))
        val player = ExoPlayer.Builder(this, renderers).setAudioAttributes(audio, true)
            .setHandleAudioBecomingNoisy(true).build()
        behaviors = applyBehaviors(this, player)
        val api = Navidrome(this)
        player.addListener(object : Player.Listener {
            private var job: Job? = null

            override fun onMediaItemTransition(item: MediaItem?, reason: Int) {
                job?.cancel()
                showFavorite(player)
                val id = item?.mediaId ?: return
                job = scope.launch {
                    try {
                        Favorites.ids = api.liked().map { it.id }.toSet(); showFavorite(player)
                    } catch (e: Exception) {
                    }
                    delay(30_000)
                    try {
                        if (Settings.scrobble) api.get("scrobble", "id" to id)
                    } catch (e: Exception) {
                    }
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                if (!tracks.containsType(C.TRACK_TYPE_AUDIO) || tracks.isTypeSupported(C.TRACK_TYPE_AUDIO)) return
                if (!flacFallback(player)) report("Unsupported audio")
            }

            override fun onPlayerError(error: PlaybackException) {
                val undecodable =
                    error.errorCode in PlaybackException.ERROR_CODE_DECODER_INIT_FAILED..PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ||
                            error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED
                if (!undecodable || !flacFallback(player)) report(
                    "Playback error: ${error.errorCodeName}",
                    error
                )
            }
        })
        val output = CastVolumePlayer(player)
        scope.launch {
            androidx.compose.runtime.snapshotFlow { Cast.device to Cast.volume }
                .collect { output.refresh() }
        }
        session = MediaSession.Builder(this, output).setSessionActivity(
            android.app.PendingIntent.getActivity(
                this, 0,
                android.content.Intent(this, MainActivity::class.java).putExtra("player", true)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP or android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP),
                android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT
            )
        ).setCallback(object : MediaSession.Callback {
            override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo) =
                MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailableSessionCommands(
                        MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                            .add(favorite).build()
                    )
                    .build()

            override fun onCustomCommand(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                customCommand: SessionCommand,
                args: Bundle
            ) =
                Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS)).also {
                    val id = player.currentMediaItem?.mediaId
                    if (customCommand.customAction == "favorite" && id != null) scope.launch {
                        val on = id !in Favorites.ids
                        try {
                            api.star(id, on)
                            Favorites.ids = if (on) Favorites.ids + id else Favorites.ids - id
                            showFavorite(player)
                        } catch (e: Exception) {
                            report("Favorite failed", e)
                        }
                    }
                }

            override fun onAddMediaItems(
                s: MediaSession,
                c: MediaSession.ControllerInfo,
                items: MutableList<MediaItem>
            ) =
                Futures.immediateFuture(items.map {
                    it.buildUpon().setUri(it.requestMetadata.mediaUri).build()
                }.toMutableList())
        }).build()
        showFavorite(player)
    }

    private fun showFavorite(player: Player) {
        val on = player.currentMediaItem?.mediaId in Favorites.ids
        val button =
            CommandButton.Builder(if (on) CommandButton.ICON_STAR_FILLED else CommandButton.ICON_STAR_UNFILLED)
                .setDisplayName("Favorite").setSessionCommand(favorite).build()
        session?.setMediaButtonPreferences(ImmutableList.of(button))
    }

    private fun flacFallback(player: Player): Boolean {
        val item = player.currentMediaItem ?: return false
        val uri = item.localConfiguration?.uri ?: return false
        if (uri.getQueryParameter("format") != null || uri.lastPathSegment != "stream") return false
        val flac = uri.buildUpon().appendQueryParameter("format", "flac").build()
        val request = MediaItem.RequestMetadata.Builder().setMediaUri(flac).build()
        player.replaceMediaItem(
            player.currentMediaItemIndex,
            item.buildUpon().setUri(flac).setRequestMetadata(request).build()
        )
        player.prepare()
        return true
    }

    private fun report(message: String, cause: Throwable? = null) {
        Log.w("Mupple", message, cause)
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session

    override fun onDestroy() {
        behaviors?.close()
        behaviors = null
        session?.run { player.release(); release() }
        session = null
        scope.cancel()
        super.onDestroy()
    }
}