package com.example.dynamicisland

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.SystemClock
import android.service.notification.NotificationListenerService

data class TrackInfo(
    val title: String = "Нет музыки",
    val artist: String = "",
    val albumArt: Bitmap? = null,
    val isPlaying: Boolean = false,
    val durationMs: Long = 0L,
    val positionMs: Long = 0L
)

object MediaStateHolder {
    var currentTrack: TrackInfo = TrackInfo()
    var activeController: MediaController? = null
    var onUpdate: ((TrackInfo) -> Unit)? = null

    fun getLivePositionMs(): Long {
        val state = activeController?.playbackState ?: return 0L
        var pos = state.position
        if (state.state == PlaybackState.STATE_PLAYING) {
            val timeDelta = SystemClock.elapsedRealtime() - state.lastPositionUpdateTime
            pos += (timeDelta * state.playbackSpeed).toLong()
        }
        return pos.coerceAtLeast(0L)
    }

    fun togglePlayPause() {
        val ctrl = activeController ?: return
        if (currentTrack.isPlaying) ctrl.transportControls.pause()
        else ctrl.transportControls.play()
    }

    fun next() = activeController?.transportControls?.skipToNext()
    fun previous() = activeController?.transportControls?.skipToPrevious()
    fun seekTo(ms: Long) = activeController?.transportControls?.seekTo(ms)
}

class MediaMonitorService : NotificationListenerService() {

    private var sessionManager: MediaSessionManager? = null
    private var controller: MediaController? = null

    private val controllerCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = pushState()
        override fun onPlaybackStateChanged(state: PlaybackState?) = pushState()
    }

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        attachToController(controllers?.firstOrNull())
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        sessionManager = getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
        val component = ComponentName(this, MediaMonitorService::class.java)
        try {
            val active = sessionManager?.getActiveSessions(component)
            attachToController(active?.firstOrNull())
            sessionManager?.addOnActiveSessionsChangedListener(sessionsListener, component)
        } catch (_: SecurityException) {
        }
    }

    private fun attachToController(newController: MediaController?) {
        controller?.unregisterCallback(controllerCallback)
        controller = newController
        MediaStateHolder.activeController = newController
        controller?.registerCallback(controllerCallback)
        pushState()
    }

    private fun pushState() {
        val meta = controller?.metadata
        val state = controller?.playbackState
        val info = TrackInfo(
            title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: "Нет музыки",
            artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: "",
            albumArt = meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_ART),
            isPlaying = state?.state == PlaybackState.STATE_PLAYING,
            durationMs = meta?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L,
            positionMs = state?.position ?: 0L
        )
        MediaStateHolder.currentTrack = info
        MediaStateHolder.onUpdate?.invoke(info)
    }

    override fun onDestroy() {
        controller?.unregisterCallback(controllerCallback)
        sessionManager?.removeOnActiveSessionsChangedListener(sessionsListener)
        super.onDestroy()
    }
}
