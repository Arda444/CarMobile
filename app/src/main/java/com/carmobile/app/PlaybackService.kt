package com.carmobile.app

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@UnstableApi
class PlaybackService : MediaSessionService() {
    private lateinit var player: ExoPlayer
    private var session: MediaSession? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val databaseWrites = Channel<Save>(Channel.UNLIMITED)
    private var lastSave: Save? = null
    private lateinit var writer: Job
    private lateinit var checkpoint: Job

    override fun onCreate() {
        super.onCreate()
        val dao = (application as CarMobileApplication).database.library()
        writer = scope.launch {
            for (change in databaseWrites) {
                runCatching {
                    when (change) {
                        is Save.Music -> dao.savePlayback(change.state)
                        is Save.Video -> dao.saveVideo(change.position)
                    }
                }.onFailure { Log.w("CarMobile", "Oynatma konumu kaydedilemedi", it) }
            }
        }
        player = ExoPlayer.Builder(this).build().apply {
            setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                true,
            )
            setHandleAudioBecomingNoisy(true)
            addListener(object : Player.Listener {
                override fun onPositionDiscontinuity(
                    oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int,
                ) {
                    val previous = oldPosition.mediaItem ?: return
                    if (!previous.isVideo) return
                    val completed = reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION
                    if (completed || previous.mediaId != newPosition.mediaItem?.mediaId) {
                        val bookmark = if (completed) 0 else oldPosition.positionMs.coerceAtLeast(0)
                        databaseWrites.trySend(Save.Video(VideoPosition(previous.mediaId, bookmark)))
                    }
                }

                override fun onEvents(player: Player, events: Player.Events) {
                    if (events.containsAny(
                            Player.EVENT_TIMELINE_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION,
                            Player.EVENT_POSITION_DISCONTINUITY, Player.EVENT_PLAY_WHEN_READY_CHANGED,
                            Player.EVENT_PLAYBACK_STATE_CHANGED, Player.EVENT_REPEAT_MODE_CHANGED,
                            Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED,
                        )
                    ) savePosition()
                }
            })
        }
        val activity = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        session = MediaSession.Builder(this, player).setSessionActivity(activity).setCallback(
            object : MediaSession.Callback {
                override fun onConnect(
                    session: MediaSession,
                    controller: MediaSession.ControllerInfo,
                ): MediaSession.ConnectionResult {
                    if (controller.uid != applicationInfo.uid && !controller.isTrusted &&
                        !session.isMediaNotificationController(controller)
                    ) return MediaSession.ConnectionResult.reject()
                    return super.onConnect(session, controller)
                }

                @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
                override fun onPlayerCommandRequest(
                    session: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    playerCommand: Int,
                ): Int {
                    if (player.currentMediaItem?.isVideo == true && !player.playWhenReady &&
                        playerCommand == Player.COMMAND_PLAY_PAUSE && controller.uid != applicationInfo.uid
                    ) return SessionResult.RESULT_ERROR_PERMISSION_DENIED
                    return SessionResult.RESULT_SUCCESS
                }

                override fun onAddMediaItems(
                    mediaSession: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    mediaItems: List<MediaItem>,
                ): ListenableFuture<List<MediaItem>> {
                    if (controller.packageName != packageName || controller.uid != applicationInfo.uid) {
                        return Futures.immediateFuture(emptyList())
                    }
                    val resolved = mediaItems.mapNotNull { item ->
                        val uri = Uri.parse(item.mediaId)
                        if (uri.scheme != "content") null else item.buildUpon().setUri(uri).build()
                    }
                    return Futures.immediateFuture(resolved)
                }
            }
        ).build()
        checkpoint = scope.launch {
            while (true) {
                delay(5_000)
                if (player.isPlaying) savePosition()
            }
        }
    }

    private fun savePosition() {
        val current = player.currentMediaItem ?: return
        val position = player.currentPosition.coerceAtLeast(0)
        val change = if (current.isVideo) {
            val bookmark = if (player.playbackState == Player.STATE_ENDED) 0 else position
            Save.Video(VideoPosition(current.mediaId, bookmark))
        } else {
            val queue = List(player.mediaItemCount, player::getMediaItemAt)
            Save.Music(PlaybackState(
                queue = PlaybackState.encode(queue),
                index = player.currentMediaItemIndex,
                position = position,
                repeatMode = player.repeatMode,
                shuffled = player.shuffleModeEnabled,
            ))
        }
        if (change != lastSave) {
            lastSave = change
            databaseWrites.trySend(change)
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onDestroy() {
        checkpoint.cancel()
        savePosition()
        session?.release()
        player.release()
        databaseWrites.close()
        scope.launch {
            writer.join()
            scope.cancel()
        }
        super.onDestroy()
    }

    private sealed interface Save {
        data class Music(val state: PlaybackState) : Save
        data class Video(val position: VideoPosition) : Save
    }
}

