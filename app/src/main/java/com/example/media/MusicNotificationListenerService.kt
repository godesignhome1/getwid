package com.example.media

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.provider.Settings
import android.service.notification.NotificationListenerService
import com.example.model.DEFAULT_UNKNOWN_ARTIST
import com.example.model.DEFAULT_UNKNOWN_TITLE
import com.example.model.TrackItem

/**
 * Connects to active Android system MediaSessions (Spotify, YouTube Music, Deezer, Apple Music, etc.)
 * to mirror the current track, queue neighbors (previous & next), album art, and playback controls.
 */
class MusicNotificationListenerService : NotificationListenerService() {

    private var mediaSessionManager: MediaSessionManager? = null
    private var activeController: MediaController? = null

    private val sessionsChangedListener =
        MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
            attachBestController(controllers)
        }

    private val controllerCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) {
            publishControllerState(activeController)
        }

        override fun onPlaybackStateChanged(state: PlaybackState?) {
            publishControllerState(activeController)
        }

        override fun onQueueChanged(queue: MutableList<MediaSession.QueueItem>?) {
            publishControllerState(activeController)
        }

        override fun onSessionDestroyed() {
            activeController = null
            MusicStateHolder.clearSystemSession()
            refreshSessions()
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        MusicStateHolder.ensureInitialized(applicationContext)
        mediaSessionManager = getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager

        MusicStateHolder.registerSystemTransport(object : MusicStateHolder.SystemTransportActions {
            override fun play() {
                activeController?.transportControls?.play()
            }

            override fun pause() {
                activeController?.transportControls?.pause()
            }

            override fun skipToNext() {
                activeController?.transportControls?.skipToNext()
            }

            override fun skipToPrevious() {
                activeController?.transportControls?.skipToPrevious()
            }

            override fun refreshActiveSession() {
                refreshSessions()
            }
        })

        val component = ComponentName(this, MusicNotificationListenerService::class.java)
        runCatching {
            mediaSessionManager?.addOnActiveSessionsChangedListener(sessionsChangedListener, component)
        }
        refreshSessions()
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        detachActiveController()
        runCatching {
            mediaSessionManager?.removeOnActiveSessionsChangedListener(sessionsChangedListener)
        }
        MusicStateHolder.registerSystemTransport(null)
    }

    private fun refreshSessions() {
        val component = ComponentName(this, MusicNotificationListenerService::class.java)
        val controllers = runCatching {
            mediaSessionManager?.getActiveSessions(component)
        }.getOrNull()
        attachBestController(controllers)
    }

    private fun attachBestController(controllers: List<MediaController>?) {
        val list = controllers.orEmpty()
        val chosen = list.firstOrNull {
            it.playbackState?.state == PlaybackState.STATE_PLAYING
        } ?: list.firstOrNull {
            it.metadata != null
        }

        if (chosen == null) {
            detachActiveController()
            MusicStateHolder.clearSystemSession()
            return
        }

        if (activeController?.sessionToken != chosen.sessionToken) {
            detachActiveController()
            activeController = chosen
            chosen.registerCallback(controllerCallback)
        }
        publishControllerState(chosen)
    }

    private fun detachActiveController() {
        runCatching {
            activeController?.unregisterCallback(controllerCallback)
        }
        activeController = null
    }

    private fun publishControllerState(controller: MediaController?) {
        if (controller == null) return
        val metadata = controller.metadata ?: return
        val pbState = controller.playbackState

        val title = metadata.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: metadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            ?: ""
        val artist = metadata.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: metadata.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: ""
        val album = metadata.getString(MediaMetadata.METADATA_KEY_ALBUM) ?: ""
        val duration = metadata.getLong(MediaMetadata.METADATA_KEY_DURATION).coerceAtLeast(1_000L)
        val artBitmap = metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)

        val isPlaying = pbState?.state == PlaybackState.STATE_PLAYING

        val appLabel = runCatching {
            val ai = packageManager.getApplicationInfo(controller.packageName, 0)
            packageManager.getApplicationLabel(ai).toString()
        }.getOrDefault(controller.packageName)

        // Attempt to read real previous & next items from the MediaSession queue
        val queue = runCatching { controller.queue }.getOrNull().orEmpty()
        val activeQueueId = pbState?.activeQueueItemId ?: MediaSession.QueueItem.UNKNOWN_ID.toLong()
        var queuePrev: TrackItem? = null
        var queueNext: TrackItem? = null

        if (queue.isNotEmpty()) {
            val currentIdx = queue.indexOfFirst { it.queueId == activeQueueId }
                .takeIf { it >= 0 }
                ?: queue.indexOfFirst {
                    it.description.title?.toString().equals(title, ignoreCase = true)
                }

            if (currentIdx >= 0) {
                queue.getOrNull(currentIdx - 1)?.let { item ->
                    queuePrev = item.toTrackItem(prefix = "qprev_${controller.packageName}")
                }
                queue.getOrNull(currentIdx + 1)?.let { item ->
                    queueNext = item.toTrackItem(prefix = "qnext_${controller.packageName}")
                }
            }
        }

        MusicStateHolder.updateFromSystemSession(
            title = title,
            artist = artist,
            album = album,
            durationMs = duration,
            isPlaying = isPlaying,
            packageName = controller.packageName,
            appLabel = appLabel,
            albumArt = artBitmap,
            queuePrevious = queuePrev,
            queueNext = queueNext,
            sessionActivity = controller.sessionActivity
        )
    }

    private fun MediaSession.QueueItem.toTrackItem(prefix: String): TrackItem {
        val desc = description
        val qTitle = desc.title?.toString()?.takeIf { it.isNotBlank() } ?: DEFAULT_UNKNOWN_TITLE
        val qArtist = desc.subtitle?.toString()?.takeIf { it.isNotBlank() } ?: DEFAULT_UNKNOWN_ARTIST
        return TrackItem(
            id = "${prefix}_${queueId}_${qTitle.hashCode()}",
            title = qTitle,
            artist = qArtist,
            coverBitmap = desc.iconBitmap,
            coverResId = null
        )
    }

    companion object {
        fun isNotificationAccessEnabled(context: Context): Boolean {
            val enabledListeners = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ) ?: return false
            val componentName = ComponentName(context, MusicNotificationListenerService::class.java)
            return enabledListeners.contains(componentName.flattenToString()) ||
                enabledListeners.contains(context.packageName)
        }
    }
}
