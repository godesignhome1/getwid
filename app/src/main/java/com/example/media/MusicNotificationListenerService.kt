package com.example.media

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.util.LruCache
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.example.model.DEFAULT_UNKNOWN_ARTIST
import com.example.model.DEFAULT_UNKNOWN_TITLE
import com.example.model.TrackItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Connects to active Android system MediaSessions (Spotify, YouTube Music, Deezer, Apple Music, etc.)
 * to mirror the current track, queue neighbors (previous & next), album art (both Bitmaps and URIs),
 * and playback controls.
 */
class MusicNotificationListenerService : NotificationListenerService() {

    private var mediaSessionManager: MediaSessionManager? = null
    private var activeController: MediaController? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var artworkFetchJob: Job? = null
    private val uriBitmapCache = LruCache<String, Bitmap>(16)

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
            artworkFetchJob?.cancel()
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
        artworkFetchJob?.cancel()
        detachActiveController()
        runCatching {
            mediaSessionManager?.removeOnActiveSessionsChangedListener(sessionsChangedListener)
        }
        MusicStateHolder.registerSystemTransport(null)
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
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

        val currentArtUri = metadata.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI)
            ?: metadata.getString(MediaMetadata.METADATA_KEY_ART_URI)
            ?: metadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI)

        val artBitmap = metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
            ?: currentArtUri?.let { uriBitmapCache.get(it) }

        val isPlaying = pbState?.state == PlaybackState.STATE_PLAYING

        val appLabel = runCatching {
            val ai = packageManager.getApplicationInfo(controller.packageName, 0)
            packageManager.getApplicationLabel(ai).toString()
        }.getOrDefault(controller.packageName)

        // Read real previous & next items from the MediaSession queue (handles full queues AND "Up Next" queues)
        val queue = runCatching { controller.queue }.getOrNull().orEmpty()
        val activeQueueId = pbState?.activeQueueItemId ?: MediaSession.QueueItem.UNKNOWN_ID.toLong()
        var queuePrev: TrackItem? = null
        var queueNext: TrackItem? = null

        if (queue.isNotEmpty()) {
            val normalizedTitle = title.trim()
            val currentIdx = when {
                activeQueueId != MediaSession.QueueItem.UNKNOWN_ID.toLong() ->
                    queue.indexOfFirst { it.queueId == activeQueueId }
                else -> -1
            }.takeIf { it >= 0 }
                ?: queue.indexOfFirst {
                    it.description.title?.toString()?.trim().equals(normalizedTitle, ignoreCase = true)
                }

            if (currentIdx >= 0) {
                queue.getOrNull(currentIdx - 1)?.let { item ->
                    queuePrev = item.toTrackItem(prefix = "qprev_${controller.packageName}")
                }
                queue.getOrNull(currentIdx + 1)?.let { item ->
                    queueNext = item.toTrackItem(prefix = "qnext_${controller.packageName}")
                }
            } else {
                // Some players only expose upcoming items in controller.queue (without the currently playing track)
                val upNext = queue.firstOrNull { item ->
                    val candidate = item.description.title?.toString()?.trim().orEmpty()
                    candidate.isNotEmpty() && !candidate.equals(normalizedTitle, ignoreCase = true)
                } ?: queue.firstOrNull()
                upNext?.let { item ->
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
            albumArtUri = currentArtUri,
            queuePrevious = queuePrev,
            queueNext = queueNext,
            sessionActivity = controller.sessionActivity
        )

        // Asynchronously resolve any remote/content URI artwork for current, previous, and next tracks
        val pendingUris = listOfNotNull(
            if (artBitmap == null && !currentArtUri.isNullOrBlank()) Triple("current", currentArtUri, title) else null,
            if (queuePrev?.coverBitmap == null && !queuePrev?.coverUri.isNullOrBlank()) Triple("prev", queuePrev!!.coverUri!!, queuePrev!!.id) else null,
            if (queueNext?.coverBitmap == null && !queueNext?.coverUri.isNullOrBlank()) Triple("next", queueNext!!.coverUri!!, queueNext!!.id) else null
        )

        if (pendingUris.isNotEmpty()) {
            artworkFetchJob?.cancel()
            artworkFetchJob = serviceScope.launch {
                val resolvedCurrent = if (artBitmap == null && !currentArtUri.isNullOrBlank()) {
                    loadBitmapForUri(currentArtUri)
                } else {
                    null
                }
                val resolvedPrev = if (queuePrev?.coverBitmap == null && !queuePrev?.coverUri.isNullOrBlank()) {
                    loadBitmapForUri(queuePrev!!.coverUri!!)
                } else {
                    null
                }
                val resolvedNext = if (queueNext?.coverBitmap == null && !queueNext?.coverUri.isNullOrBlank()) {
                    loadBitmapForUri(queueNext!!.coverUri!!)
                } else {
                    null
                }
                if (resolvedCurrent != null || resolvedPrev != null || resolvedNext != null) {
                    MusicStateHolder.applyResolvedSystemArtwork(
                        currentBitmap = resolvedCurrent,
                        prevTrackId = queuePrev?.id,
                        prevBitmap = resolvedPrev,
                        nextTrackId = queueNext?.id,
                        nextBitmap = resolvedNext
                    )
                }
            }
        }
    }

    private fun MediaSession.QueueItem.toTrackItem(prefix: String): TrackItem {
        val desc = description
        val qTitle = desc.title?.toString()?.takeIf { it.isNotBlank() } ?: DEFAULT_UNKNOWN_TITLE
        val qArtist = desc.subtitle?.toString()?.takeIf { it.isNotBlank() } ?: DEFAULT_UNKNOWN_ARTIST
        val extras = desc.extras
        val uriStr = desc.iconUri?.toString()
            ?: extras?.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI)
            ?: extras?.getString(MediaMetadata.METADATA_KEY_ART_URI)
            ?: extras?.getString(MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI)
        val cachedOrInlineBitmap = desc.iconBitmap ?: uriStr?.let { uriBitmapCache.get(it) }
        return TrackItem(
            id = "${prefix}_${queueId}_${qTitle.hashCode()}",
            title = qTitle,
            artist = qArtist,
            coverUri = uriStr,
            coverBitmap = cachedOrInlineBitmap,
            coverResId = null
        )
    }

    private suspend fun loadBitmapForUri(uriString: String): Bitmap? {
        uriBitmapCache.get(uriString)?.let { return it }

        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return null
        val loaded: Bitmap? = when (uri.scheme?.lowercase()) {
            "content", "file", "android.resource" -> {
                runCatching {
                    contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream)
                    }
                }.getOrNull()
            }
            "http", "https" -> {
                runCatching {
                    val loader = ImageLoader(applicationContext)
                    val request = ImageRequest.Builder(applicationContext)
                        .data(uriString)
                        .size(360, 360)
                        .allowHardware(false)
                        .build()
                    val result = loader.execute(request)
                    if (result is SuccessResult) {
                        (result.drawable as? BitmapDrawable)?.bitmap
                    } else {
                        null
                    }
                }.getOrNull()
            }
            else -> null
        }

        if (loaded != null) {
            uriBitmapCache.put(uriString, loaded)
        }
        return loaded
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
