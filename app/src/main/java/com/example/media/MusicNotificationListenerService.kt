package com.example.media

import android.app.Notification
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
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.LruCache
import coil.Coil
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.example.model.DEFAULT_UNKNOWN_ARTIST
import com.example.model.DEFAULT_UNKNOWN_TITLE
import com.example.model.TrackItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Collections

/**
 * Connects to active Android system MediaSessions (Spotify, YouTube Music, Deezer, Apple Music, etc.)
 * to mirror the current track, queue neighbors (previous & next), album art, and playback controls.
 *
 * Resilient connection behavior:
 * - Never wipes the last real played track when a player is paused or finalized/closed.
 * - Automatically re-attaches when media notifications reappear or sessions change.
 * - Proactively calls NotificationListenerService.requestRebind() if disconnected by the OS.
 */
class MusicNotificationListenerService : NotificationListenerService() {

    private var mediaSessionManager: MediaSessionManager? = null
    private var activeController: MediaController? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val uriBitmapCache = LruCache<String, Bitmap>(32)
    private val inFlightArtKeys: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())
    private val noResultLookupKeys: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())
    private val cachedQueuesByPackage = mutableMapOf<String, List<MediaSession.QueueItem>>()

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
            val pkg = activeController?.packageName
            if (!pkg.isNullOrBlank() && !queue.isNullOrEmpty()) {
                cachedQueuesByPackage[pkg] = queue.toList()
            }
            publishControllerState(activeController)
        }

        override fun onSessionDestroyed() {
            activeController = null
            // Keep the last real track, covers, and player package intact (just mark paused)
            MusicStateHolder.markSystemSessionInactive()
            refreshSessions()
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        MusicStateHolder.ensureInitialized(applicationContext)
        mediaSessionManager = getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager

        MusicStateHolder.registerSystemTransport(object : MusicStateHolder.SystemTransportActions {
            override fun hasActiveController(): Boolean {
                if (activeController == null) {
                    refreshSessions()
                }
                return activeController != null
            }

            override fun play(): Boolean {
                if (activeController == null) refreshSessions()
                val ctrl = activeController ?: return false
                ctrl.transportControls.play()
                return true
            }

            override fun pause(): Boolean {
                if (activeController == null) refreshSessions()
                val ctrl = activeController ?: return false
                ctrl.transportControls.pause()
                return true
            }

            override fun skipToNext(): Boolean {
                if (activeController == null) refreshSessions()
                val ctrl = activeController ?: return false
                ctrl.transportControls.skipToNext()
                return true
            }

            override fun skipToPrevious(): Boolean {
                if (activeController == null) refreshSessions()
                val ctrl = activeController ?: return false
                ctrl.transportControls.skipToPrevious()
                return true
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

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        if (sbn != null && isMediaNotification(sbn)) {
            refreshSessions()
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        super.onNotificationRemoved(sbn)
        if (sbn != null && isMediaNotification(sbn)) {
            refreshSessions()
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        detachActiveController()
        runCatching {
            mediaSessionManager?.removeOnActiveSessionsChangedListener(sessionsChangedListener)
        }
        MusicStateHolder.registerSystemTransport(null)
        // Automatically request OS rebind so the connection stays alive across long idle periods
        requestRebindIfEnabled(applicationContext)
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    private fun isMediaNotification(sbn: StatusBarNotification): Boolean {
        val notif = sbn.notification ?: return false
        return notif.category == Notification.CATEGORY_TRANSPORT ||
            notif.extras?.containsKey("android.mediaSession") == true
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
        } ?: list.firstOrNull()

        if (chosen == null) {
            detachActiveController()
            // Preserve the last real track, covers, and active player package even when the player is closed
            MusicStateHolder.markSystemSessionInactive()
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
            ?: metadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
            ?: ""
        val album = metadata.getString(MediaMetadata.METADATA_KEY_ALBUM) ?: ""
        val duration = metadata.getLong(MediaMetadata.METADATA_KEY_DURATION).coerceAtLeast(1_000L)

        val currentArtUri = metadata.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI)
            ?: metadata.getString(MediaMetadata.METADATA_KEY_ART_URI)
            ?: metadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI)

        val currentLookupKey = buildLookupKey(title, artist)
        val artBitmap = metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
            ?: currentArtUri?.let { uriBitmapCache.get(it) }
            ?: currentLookupKey?.let { uriBitmapCache.get(it) }
            ?: extractNotificationLargeIcon(controller.packageName)

        val isPlaying = pbState?.state == PlaybackState.STATE_PLAYING

        val appLabel = runCatching {
            val ai = packageManager.getApplicationInfo(controller.packageName, 0)
            packageManager.getApplicationLabel(ai).toString()
        }.getOrDefault(controller.packageName)

        // Read queue items (caching the last non-empty queue per package so transient empty reads never wipe nextTrack)
        val liveQueue = runCatching { controller.queue }.getOrNull().orEmpty()
        val queue = if (liveQueue.isNotEmpty()) {
            cachedQueuesByPackage[controller.packageName] = liveQueue
            liveQueue
        } else {
            cachedQueuesByPackage[controller.packageName].orEmpty()
        }

        val activeQueueId = pbState?.activeQueueItemId ?: MediaSession.QueueItem.UNKNOWN_ID.toLong()
        var queuePrev: TrackItem? = null
        var queueNext: TrackItem? = null

        if (queue.isNotEmpty()) {
            val normalizedTitle = title.trim()
            val normalizedArtist = artist.trim()
            val currentIdx = when {
                activeQueueId != MediaSession.QueueItem.UNKNOWN_ID.toLong() ->
                    queue.indexOfFirst { it.queueId == activeQueueId }
                else -> -1
            }.takeIf { it >= 0 }
                ?: queue.indexOfFirst { item ->
                    val qTitle = item.description.title?.toString()?.trim().orEmpty()
                    val qArtist = item.description.subtitle?.toString()?.trim().orEmpty()
                    normalizedTitle.isNotEmpty() &&
                        qTitle.equals(normalizedTitle, ignoreCase = true) &&
                        (normalizedArtist.isEmpty() || qArtist.equals(normalizedArtist, ignoreCase = true))
                }.takeIf { it >= 0 }
                ?: queue.indexOfFirst { item ->
                    val qTitle = item.description.title?.toString()?.trim().orEmpty()
                    normalizedTitle.isNotEmpty() && qTitle.equals(normalizedTitle, ignoreCase = true)
                }

            if (currentIdx >= 0) {
                queue.getOrNull(currentIdx - 1)?.let { item ->
                    queuePrev = item.toTrackItem(prefix = "qprev_${controller.packageName}")
                }
                queue.getOrNull(currentIdx + 1)?.let { item ->
                    queueNext = item.toTrackItem(prefix = "qnext_${controller.packageName}")
                }
            } else {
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

        if (artBitmap == null) {
            scheduleArtworkResolution(
                slot = ArtworkSlot.CURRENT,
                trackId = null,
                title = title,
                artist = artist,
                coverUri = currentArtUri
            )
        }
        queuePrev?.let { prev ->
            if (prev.coverBitmap == null) {
                scheduleArtworkResolution(
                    slot = ArtworkSlot.PREVIOUS,
                    trackId = prev.id,
                    title = prev.title,
                    artist = prev.artist,
                    coverUri = prev.coverUri
                )
            }
        }
        queueNext?.let { next ->
            if (next.coverBitmap == null) {
                scheduleArtworkResolution(
                    slot = ArtworkSlot.NEXT,
                    trackId = next.id,
                    title = next.title,
                    artist = next.artist,
                    coverUri = next.coverUri
                )
            }
        }
    }

    private enum class ArtworkSlot { CURRENT, PREVIOUS, NEXT }

    private fun scheduleArtworkResolution(
        slot: ArtworkSlot,
        trackId: String?,
        title: String,
        artist: String,
        coverUri: String?
    ) {
        val cleanTitle = title.trim()
        val cleanArtist = artist.trim()
        val hasRealTitle = cleanTitle.isNotEmpty() && cleanTitle != DEFAULT_UNKNOWN_TITLE

        val fetchKey = when {
            !coverUri.isNullOrBlank() -> "uri:$coverUri"
            hasRealTitle -> buildLookupKey(cleanTitle, cleanArtist) ?: return
            else -> return
        }

        uriBitmapCache.get(fetchKey)?.let { cached ->
            deliverResolvedArtwork(slot, trackId, cleanTitle, cleanArtist, coverUri, cached)
            return
        }
        if (coverUri.isNullOrBlank() && noResultLookupKeys.contains(fetchKey)) {
            return
        }
        if (!inFlightArtKeys.add(fetchKey)) return

        serviceScope.launch {
            try {
                var bitmap: Bitmap? = null
                if (!coverUri.isNullOrBlank()) {
                    bitmap = loadBitmapForUri(coverUri)
                }
                if (bitmap == null && hasRealTitle) {
                    val lookupUrl = lookupOnlineArtworkUrl(cleanTitle, cleanArtist)
                    if (!lookupUrl.isNullOrBlank()) {
                        bitmap = loadBitmapForUri(lookupUrl)
                    } else if (coverUri.isNullOrBlank()) {
                        noResultLookupKeys.add(fetchKey)
                    }
                }
                if (bitmap != null) {
                    uriBitmapCache.put(fetchKey, bitmap)
                    if (!coverUri.isNullOrBlank()) {
                        uriBitmapCache.put(coverUri, bitmap)
                    }
                    deliverResolvedArtwork(slot, trackId, cleanTitle, cleanArtist, coverUri, bitmap)
                }
            } finally {
                inFlightArtKeys.remove(fetchKey)
            }
        }
    }

    private fun deliverResolvedArtwork(
        slot: ArtworkSlot,
        trackId: String?,
        title: String,
        artist: String,
        coverUri: String?,
        bitmap: Bitmap
    ) {
        MusicStateHolder.applyResolvedSystemArtwork(
            currentBitmap = if (slot == ArtworkSlot.CURRENT) bitmap else null,
            prevTrackId = if (slot == ArtworkSlot.PREVIOUS) trackId else null,
            prevBitmap = if (slot == ArtworkSlot.PREVIOUS) bitmap else null,
            nextTrackId = if (slot == ArtworkSlot.NEXT) trackId else null,
            nextBitmap = if (slot == ArtworkSlot.NEXT) bitmap else null,
            resolvedTitle = title,
            resolvedArtist = artist,
            resolvedCoverUri = coverUri
        )
    }

    private fun MediaSession.QueueItem.toTrackItem(prefix: String): TrackItem {
        val desc = description
        val extras = desc.extras
        val qTitle = desc.title?.toString()?.takeIf { it.isNotBlank() }
            ?: extras?.getString(MediaMetadata.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() }
            ?: DEFAULT_UNKNOWN_TITLE
        val qArtist = desc.subtitle?.toString()?.takeIf { it.isNotBlank() }
            ?: extras?.getString(MediaMetadata.METADATA_KEY_ARTIST)?.takeIf { it.isNotBlank() }
            ?: extras?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)?.takeIf { it.isNotBlank() }
            ?: desc.description?.toString()?.takeIf { it.isNotBlank() }
            ?: DEFAULT_UNKNOWN_ARTIST

        val uriStr = desc.iconUri?.toString()?.takeIf { it.isNotBlank() }
            ?: extractExtraUriString(extras, MediaMetadata.METADATA_KEY_ALBUM_ART_URI)
            ?: extractExtraUriString(extras, MediaMetadata.METADATA_KEY_ART_URI)
            ?: extractExtraUriString(extras, MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI)
            ?: extractExtraUriString(extras, "com.google.android.gms.cast.metadata.IMAGE_URL")

        val inlineBitmap = desc.iconBitmap
            ?: extractExtraBitmap(extras, MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: extractExtraBitmap(extras, MediaMetadata.METADATA_KEY_ART)
            ?: extractExtraBitmap(extras, MediaMetadata.METADATA_KEY_DISPLAY_ICON)

        val lookupKey = buildLookupKey(qTitle, qArtist)
        val cachedOrInlineBitmap = inlineBitmap
            ?: uriStr?.let { uriBitmapCache.get(it) ?: uriBitmapCache.get("uri:$it") }
            ?: lookupKey?.let { uriBitmapCache.get(it) }

        return TrackItem(
            id = "${prefix}_${queueId}_${qTitle.hashCode()}",
            title = qTitle,
            artist = qArtist,
            coverUri = uriStr,
            coverBitmap = cachedOrInlineBitmap,
            coverResId = null
        )
    }

    private fun extractNotificationLargeIcon(packageName: String): Bitmap? {
        return runCatching {
            val notifications = activeNotifications ?: return null
            val mediaNotification = notifications.firstOrNull { sbn ->
                sbn.packageName == packageName && isMediaNotification(sbn)
            } ?: return null
            val icon = mediaNotification.notification.getLargeIcon() ?: return null
            val drawable = icon.loadDrawable(applicationContext)
            (drawable as? BitmapDrawable)?.bitmap
        }.getOrNull()
    }

    @Suppress("DEPRECATION")
    private fun extractExtraBitmap(extras: Bundle?, key: String): Bitmap? {
        if (extras == null || !extras.containsKey(key)) return null
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                extras.getParcelable(key, Bitmap::class.java)
            } else {
                extras.getParcelable(key) as? Bitmap
            }
        }.getOrNull()
    }

    @Suppress("DEPRECATION")
    private fun extractExtraUriString(extras: Bundle?, key: String): String? {
        if (extras == null || !extras.containsKey(key)) return null
        extras.getString(key)?.takeIf { it.isNotBlank() }?.let { return it }
        return runCatching {
            val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                extras.getParcelable(key, Uri::class.java)
            } else {
                extras.getParcelable(key) as? Uri
            }
            uri?.toString()?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    private fun buildLookupKey(title: String, artist: String): String? {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty() || cleanTitle == DEFAULT_UNKNOWN_TITLE) return null
        val cleanArtist = artist.trim().takeUnless { it == DEFAULT_UNKNOWN_ARTIST }.orEmpty()
        return "lookup:${cleanTitle.lowercase()}|${cleanArtist.lowercase()}"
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
                val coilBitmap = runCatching {
                    val loader = Coil.imageLoader(applicationContext)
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

                coilBitmap ?: downloadBitmapDirect(uriString)
            }
            else -> null
        }

        if (loaded != null) {
            uriBitmapCache.put(uriString, loaded)
        }
        return loaded
    }

    private fun downloadBitmapDirect(urlString: String): Bitmap? {
        return runCatching {
            val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                connectTimeout = 4500
                readTimeout = 4500
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "FramePlay/1.0")
            }
            try {
                if (conn.responseCode in 200..299) {
                    conn.inputStream.use { stream ->
                        BitmapFactory.decodeStream(stream)
                    }
                } else {
                    null
                }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    private fun lookupOnlineArtworkUrl(title: String, artist: String): String? {
        val cleanArtist = artist.takeUnless { it == DEFAULT_UNKNOWN_ARTIST }.orEmpty()
        val query = listOf(title, cleanArtist).filter { it.isNotBlank() }.joinToString(" ")
        if (query.isBlank()) return null

        val encoded = runCatching { URLEncoder.encode(query, "UTF-8") }.getOrNull() ?: return null
        val itunesUrl = "https://itunes.apple.com/search?term=$encoded&entity=song&limit=1"
        fetchJsonString(itunesUrl)?.let { jsonStr ->
            val artwork = runCatching {
                val results = JSONObject(jsonStr).optJSONArray("results")
                if (results != null && results.length() > 0) {
                    results.getJSONObject(0)
                        .optString("artworkUrl100")
                        .takeIf { it.isNotBlank() }
                        ?.replace("100x100bb", "300x300bb")
                } else {
                    null
                }
            }.getOrNull()
            if (!artwork.isNullOrBlank()) return artwork
        }

        val deezerUrl = "https://api.deezer.com/search?q=$encoded&limit=1"
        fetchJsonString(deezerUrl)?.let { jsonStr ->
            val artwork = runCatching {
                val data = JSONObject(jsonStr).optJSONArray("data")
                if (data != null && data.length() > 0) {
                    data.getJSONObject(0)
                        .optJSONObject("album")
                        ?.optString("cover_medium")
                        ?.takeIf { it.isNotBlank() }
                } else {
                    null
                }
            }.getOrNull()
            if (!artwork.isNullOrBlank()) return artwork
        }

        return null
    }

    private fun fetchJsonString(urlString: String): String? {
        return runCatching {
            val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                connectTimeout = 4000
                readTimeout = 4000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "FramePlay/1.0")
            }
            try {
                if (conn.responseCode in 200..299) {
                    conn.inputStream.bufferedReader().use { it.readText() }
                } else {
                    null
                }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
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

        fun requestRebindIfEnabled(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return
            if (!isNotificationAccessEnabled(context)) return
            val componentName = ComponentName(context, MusicNotificationListenerService::class.java)
            runCatching {
                requestRebind(componentName)
            }
        }
    }
}
