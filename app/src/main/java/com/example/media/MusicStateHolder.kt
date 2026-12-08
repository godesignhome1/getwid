package com.example.media

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import com.example.MainActivity
import com.example.data.WidgetPreferencesRepository
import com.example.model.DEFAULT_UNKNOWN_ARTIST
import com.example.model.DEFAULT_UNKNOWN_TITLE
import com.example.model.DefaultCarouselTracks
import com.example.model.MediaSource
import com.example.model.PlaybackUiState
import com.example.model.TrackItem
import com.example.model.WidgetConfig
import com.example.widget.MusicWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Process-wide reactive bridge synchronizing:
 * - The Compose 3-card interactive carousel (with smooth frame-swap rotation animations)
 * - Real system MediaSessions (Spotify, YouTube Music, Deezer, etc.) with queue & bidirectional history
 * - Built-in & local audio playback
 * - The real Android Home Screen 3-card carousel widget (MusicWidgetProvider)
 */
object MusicStateHolder {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _playbackState = MutableStateFlow(PlaybackUiState())
    val playbackState: StateFlow<PlaybackUiState> = _playbackState.asStateFlow()

    private val _widgetConfig = MutableStateFlow(WidgetConfig())
    val widgetConfig: StateFlow<WidgetConfig> = _widgetConfig.asStateFlow()

    private var initialized = false
    private var appContext: Context? = null
    private var prefsRepo: WidgetPreferencesRepository? = null
    private var audioEngine: AmbientAudioEngine? = null
    private var activeSessionActivity: PendingIntent? = null

    private val backHistory = ArrayDeque<TrackItem>()
    private val forwardHistory = ArrayDeque<TrackItem>()
    private val artworkCache = LruCache<String, Bitmap>(32)

    private var pendingSkipDirection: Int = 0
    private var pendingSkipTimestampMs: Long = 0L

    private var systemTransportActions: SystemTransportActions? = null

    interface SystemTransportActions {
        fun play()
        fun pause()
        fun skipToNext()
        fun skipToPrevious()
        fun refreshActiveSession()
    }

    fun ensureInitialized(context: Context) {
        if (initialized) {
            refreshNotificationAccessStatus(context)
            return
        }
        initialized = true
        val ctx = context.applicationContext
        appContext = ctx
        val repo = WidgetPreferencesRepository(ctx)
        prefsRepo = repo
        audioEngine = AmbientAudioEngine(ctx)

        refreshNotificationAccessStatus(ctx)

        scope.launch {
            val savedConfig = repo.widgetConfigFlow.first()
            _widgetConfig.value = savedConfig
            pushWidgetUpdate()
        }

        scope.launch {
            repo.widgetConfigFlow.collect { config ->
                _widgetConfig.value = config
                pushWidgetUpdate()
            }
        }
    }

    fun registerSystemTransport(actions: SystemTransportActions?) {
        systemTransportActions = actions
    }

    fun refreshNotificationAccessStatus(context: Context) {
        val granted = MusicNotificationListenerService.isNotificationAccessEnabled(context)
        _playbackState.update { it.copy(isNotificationAccessGranted = granted) }
        if (granted) {
            systemTransportActions?.refreshActiveSession()
        }
    }

    fun updateFromSystemSession(
        title: String,
        artist: String,
        album: String,
        durationMs: Long,
        isPlaying: Boolean,
        packageName: String,
        appLabel: String,
        albumArt: Bitmap?,
        albumArtUri: String? = null,
        queuePrevious: TrackItem? = null,
        queueNext: TrackItem? = null,
        sessionActivity: PendingIntent? = null
    ) {
        activeSessionActivity = sessionActivity
        if (isPlaying) {
            audioEngine?.stopAll()
        }

        val cleanTitle = title.ifBlank { DEFAULT_UNKNOWN_TITLE }
        val cleanArtist = artist.ifBlank { DEFAULT_UNKNOWN_ARTIST }
        val cacheKey = trackCacheKey(cleanTitle, cleanArtist)
        if (albumArt != null) {
            cacheArtwork(cleanTitle, cleanArtist, albumArtUri, albumArt)
        }
        val resolvedCurrentBitmap = albumArt
            ?: albumArtUri?.let { artworkCache.get("uri:$it") }
            ?: artworkCache.get(cacheKey)

        val trackId = "sys_${packageName}_${cleanTitle.hashCode()}_${cleanArtist.hashCode()}"
        val current = TrackItem(
            id = trackId,
            title = cleanTitle,
            artist = cleanArtist,
            album = album.ifBlank { appLabel },
            durationMs = durationMs.coerceAtLeast(1_000L),
            coverUri = albumArtUri,
            coverBitmap = resolvedCurrentBitmap,
            coverResId = null
        )

        val prevState = _playbackState.value
        val trackChanged = prevState.source != MediaSource.SYSTEM_SESSION || prevState.currentTrack.id != current.id
        var direction = prevState.transitionDirection

        if (prevState.source == MediaSource.SYSTEM_SESSION && prevState.currentTrack.id != current.id) {
            val previousCurrent = prevState.currentTrack
            val recentManualDir = if (System.currentTimeMillis() - pendingSkipTimestampMs <= 3_500L) {
                pendingSkipDirection
            } else {
                0
            }
            pendingSkipDirection = 0

            when {
                backHistory.lastOrNull()?.id == current.id || recentManualDir < 0 -> {
                    if (backHistory.lastOrNull()?.id == current.id) {
                        backHistory.removeLast()
                    }
                    forwardHistory.addLast(previousCurrent)
                    if (forwardHistory.size > 12) forwardHistory.removeFirst()
                    direction = -1
                }
                forwardHistory.lastOrNull()?.id == current.id -> {
                    forwardHistory.removeLast()
                    backHistory.addLast(previousCurrent)
                    if (backHistory.size > 12) backHistory.removeFirst()
                    direction = +1
                }
                else -> {
                    backHistory.addLast(previousCurrent)
                    if (backHistory.size > 12) backHistory.removeFirst()
                    forwardHistory.clear()
                    direction = +1
                }
            }
        }

        val enrichedQueuePrev = queuePrevious?.enrichWithCachedArt()
        val enrichedQueueNext = queueNext?.enrichWithCachedArt()

        val existingPrevIfValid = if (!trackChanged &&
            prevState.source == MediaSource.SYSTEM_SESSION &&
            !prevState.previousTrack.id.startsWith("sys_prev_placeholder_")
        ) {
            prevState.previousTrack.enrichWithCachedArt()
        } else {
            null
        }
        val existingNextIfValid = if (!trackChanged &&
            prevState.source == MediaSource.SYSTEM_SESSION &&
            !prevState.nextTrack.id.startsWith("sys_next_placeholder_")
        ) {
            prevState.nextTrack.enrichWithCachedArt()
        } else {
            null
        }

        val resolvedPrev = enrichedQueuePrev
            ?: existingPrevIfValid
            ?: backHistory.lastOrNull()?.enrichWithCachedArt()
            ?: TrackItem(
                id = "sys_prev_placeholder_$packageName",
                title = DEFAULT_UNKNOWN_TITLE,
                artist = DEFAULT_UNKNOWN_ARTIST,
                coverBitmap = null,
                coverResId = null
            )

        val resolvedNext = enrichedQueueNext
            ?: existingNextIfValid
            ?: forwardHistory.lastOrNull()?.enrichWithCachedArt()
            ?: TrackItem(
                id = "sys_next_placeholder_$packageName",
                title = DEFAULT_UNKNOWN_TITLE,
                artist = DEFAULT_UNKNOWN_ARTIST,
                coverBitmap = null,
                coverResId = null
            )

        val newState = prevState.copy(
            currentTrack = current,
            previousTrack = resolvedPrev,
            nextTrack = resolvedNext,
            isPlaying = isPlaying,
            source = MediaSource.SYSTEM_SESSION,
            activePackageName = packageName,
            activeAppLabel = appLabel,
            isNotificationAccessGranted = true,
            transitionSequence = if (trackChanged) prevState.transitionSequence + 1L else prevState.transitionSequence,
            transitionDirection = direction
        )
        _playbackState.value = newState

        if (trackChanged) {
            pushWidgetCarouselTransition(prevState, newState, direction, fromExternalEvent = true)
        } else {
            val visualChanged = prevState.isPlaying != newState.isPlaying ||
                prevState.currentTrack.coverBitmap !== newState.currentTrack.coverBitmap ||
                prevState.previousTrack.id != newState.previousTrack.id ||
                prevState.previousTrack.coverBitmap !== newState.previousTrack.coverBitmap ||
                prevState.nextTrack.id != newState.nextTrack.id ||
                prevState.nextTrack.coverBitmap !== newState.nextTrack.coverBitmap
            if (visualChanged) {
                pushWidgetUpdate()
            }
        }
    }

    fun applyResolvedSystemArtwork(
        currentBitmap: Bitmap?,
        prevTrackId: String?,
        prevBitmap: Bitmap?,
        nextTrackId: String?,
        nextBitmap: Bitmap?,
        resolvedTitle: String? = null,
        resolvedArtist: String? = null,
        resolvedCoverUri: String? = null
    ) {
        scope.launch {
            var updated = false
            _playbackState.update { state ->
                if (state.source != MediaSource.SYSTEM_SESSION) return@update state
                var cur = state.currentTrack
                var prev = state.previousTrack
                var next = state.nextTrack

                if (currentBitmap != null && cur.coverBitmap == null) {
                    cacheArtwork(cur.title, cur.artist, cur.coverUri ?: resolvedCoverUri, currentBitmap)
                    cur = cur.copy(coverBitmap = currentBitmap)
                    updated = true
                }
                if (prevBitmap != null && matchesTrack(prev, prevTrackId, resolvedTitle, resolvedCoverUri)) {
                    cacheArtwork(prev.title, prev.artist, prev.coverUri ?: resolvedCoverUri, prevBitmap)
                    prev = prev.copy(coverBitmap = prevBitmap)
                    updated = true
                }
                if (nextBitmap != null && matchesTrack(next, nextTrackId, resolvedTitle, resolvedCoverUri)) {
                    cacheArtwork(next.title, next.artist, next.coverUri ?: resolvedCoverUri, nextBitmap)
                    next = next.copy(coverBitmap = nextBitmap)
                    updated = true
                }

                if (updated) {
                    state.copy(currentTrack = cur, previousTrack = prev, nextTrack = next)
                } else {
                    state
                }
            }
            if (updated) {
                pushWidgetUpdate()
            }
        }
    }

    private fun matchesTrack(
        candidate: TrackItem,
        trackId: String?,
        title: String?,
        coverUri: String?
    ): Boolean {
        if (trackId != null && candidate.id == trackId) return true
        if (!coverUri.isNullOrBlank() && candidate.coverUri == coverUri) return true
        if (!title.isNullOrBlank() && candidate.title.equals(title.trim(), ignoreCase = true)) return true
        return trackId == null && title == null && coverUri == null
    }

    fun clearSystemSession() {
        activeSessionActivity = null
        backHistory.clear()
        forwardHistory.clear()
        if (_playbackState.value.source == MediaSource.SYSTEM_SESSION) {
            val list = _playbackState.value.tracks.ifEmpty { DefaultCarouselTracks }
            val centerIdx = 1.coerceAtMost(list.lastIndex)
            val current = list[centerIdx]
            _playbackState.update {
                it.copy(
                    currentTrack = current,
                    previousTrack = neighborTrack(list, centerIdx, -1),
                    nextTrack = neighborTrack(list, centerIdx, +1),
                    isPlaying = false,
                    source = if (current.localAudioUri != null) MediaSource.LOCAL_FILE else MediaSource.BUILT_IN_PREVIEW,
                    activePackageName = null,
                    activeAppLabel = null,
                    transitionSequence = it.transitionSequence + 1L,
                    transitionDirection = 1
                )
            }
            pushWidgetUpdate()
        }
    }

    fun togglePlayPause(context: Context) {
        ensureInitialized(context)
        val state = _playbackState.value

        if (state.source == MediaSource.SYSTEM_SESSION) {
            val actions = systemTransportActions
            if (actions != null) {
                if (state.isPlaying) {
                    actions.pause()
                } else {
                    actions.play()
                }
            } else {
                dispatchMediaKeyFallback(
                    context = context,
                    keyCode = if (state.isPlaying) android.view.KeyEvent.KEYCODE_MEDIA_PAUSE else android.view.KeyEvent.KEYCODE_MEDIA_PLAY,
                    targetPackage = state.activePackageName
                )
            }
            return
        }

        if (state.isPlaying) {
            audioEngine?.stopAll()
            _playbackState.update { it.copy(isPlaying = false) }
        } else {
            val track = state.currentTrack
            if (track.localAudioUri != null) {
                audioEngine?.playLocalAudio(track.localAudioUri, 0L) {
                    scope.launch { skipToNext(context) }
                }
            } else {
                audioEngine?.playSynthPreset(track.synthPresetIndex)
            }
            _playbackState.update { it.copy(isPlaying = true) }
        }
        pushWidgetUpdate()
    }

    private fun dispatchMediaKeyFallback(context: Context, keyCode: Int, targetPackage: String?) {
        val now = android.os.SystemClock.uptimeMillis()
        val down = android.view.KeyEvent(now, now, android.view.KeyEvent.ACTION_DOWN, keyCode, 0)
        val up = android.view.KeyEvent(now, now + 20L, android.view.KeyEvent.ACTION_UP, keyCode, 0)
        if (!targetPackage.isNullOrBlank()) {
            runCatching {
                context.sendBroadcast(Intent(Intent.ACTION_MEDIA_BUTTON).apply {
                    setPackage(targetPackage)
                    putExtra(Intent.EXTRA_KEY_EVENT, down)
                })
                context.sendBroadcast(Intent(Intent.ACTION_MEDIA_BUTTON).apply {
                    setPackage(targetPackage)
                    putExtra(Intent.EXTRA_KEY_EVENT, up)
                })
            }
        }
        runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? android.media.AudioManager
            am?.dispatchMediaKeyEvent(down)
            am?.dispatchMediaKeyEvent(up)
        }
    }

    fun skipToNext(context: Context, onWidgetTransitionReady: ((PlaybackUiState, PlaybackUiState, Int) -> Unit)? = null) {
        ensureInitialized(context)
        val state = _playbackState.value
        if (state.source == MediaSource.SYSTEM_SESSION && systemTransportActions != null) {
            pendingSkipDirection = +1
            pendingSkipTimestampMs = System.currentTimeMillis()
            systemTransportActions?.skipToNext()
            return
        }
        val list = state.tracks
        if (list.isEmpty()) return
        val idx = list.indexOfFirst { it.id == state.currentTrack.id }.coerceAtLeast(0)
        val nextIdx = (idx + 1) % list.size
        selectTrackAt(context, list, nextIdx, autoPlay = state.isPlaying, direction = +1, onWidgetTransitionReady = onWidgetTransitionReady)
    }

    fun skipToPrevious(context: Context, onWidgetTransitionReady: ((PlaybackUiState, PlaybackUiState, Int) -> Unit)? = null) {
        ensureInitialized(context)
        val state = _playbackState.value
        if (state.source == MediaSource.SYSTEM_SESSION && systemTransportActions != null) {
            pendingSkipDirection = -1
            pendingSkipTimestampMs = System.currentTimeMillis()
            systemTransportActions?.skipToPrevious()
            return
        }
        val list = state.tracks
        if (list.isEmpty()) return
        val idx = list.indexOfFirst { it.id == state.currentTrack.id }.coerceAtLeast(0)
        val prevIdx = if (idx == 0) list.lastIndex else idx - 1
        selectTrackAt(context, list, prevIdx, autoPlay = state.isPlaying, direction = -1, onWidgetTransitionReady = onWidgetTransitionReady)
    }

    fun selectTrack(context: Context, track: TrackItem, autoPlay: Boolean = true) {
        ensureInitialized(context)
        val state = _playbackState.value
        val list = state.tracks
        val currentIdx = list.indexOfFirst { it.id == state.currentTrack.id }.coerceAtLeast(0)
        val targetIdx = list.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        val dir = if (targetIdx < currentIdx) -1 else +1
        selectTrackAt(context, list, targetIdx, autoPlay = autoPlay, direction = dir)
    }

    private fun selectTrackAt(
        context: Context,
        list: List<TrackItem>,
        index: Int,
        autoPlay: Boolean,
        direction: Int,
        onWidgetTransitionReady: ((PlaybackUiState, PlaybackUiState, Int) -> Unit)? = null
    ) {
        if (list.isEmpty()) return
        audioEngine?.stopAll()
        val prevState = _playbackState.value
        val track = list[index]
        val src = if (track.localAudioUri != null) MediaSource.LOCAL_FILE else MediaSource.BUILT_IN_PREVIEW

        val newState = prevState.copy(
            currentTrack = track,
            previousTrack = neighborTrack(list, index, -1),
            nextTrack = neighborTrack(list, index, +1),
            isPlaying = autoPlay,
            source = src,
            transitionSequence = prevState.transitionSequence + 1L,
            transitionDirection = direction
        )
        _playbackState.value = newState

        if (autoPlay) {
            if (track.localAudioUri != null) {
                audioEngine?.playLocalAudio(track.localAudioUri, 0L) {
                    scope.launch { skipToNext(context) }
                }
            } else {
                audioEngine?.playSynthPreset(track.synthPresetIndex)
            }
        }
        if (onWidgetTransitionReady != null) {
            onWidgetTransitionReady(prevState, newState, direction)
        } else {
            pushWidgetCarouselTransition(prevState, newState, direction)
        }
    }

    private fun neighborTrack(list: List<TrackItem>, index: Int, delta: Int): TrackItem {
        val size = list.size
        val target = ((index + delta) % size + size) % size
        return list[target]
    }

    private fun TrackItem.enrichWithCachedArt(): TrackItem {
        if (coverBitmap != null) {
            cacheArtwork(title, artist, coverUri, coverBitmap)
            return this
        }
        val cached = coverUri?.let { artworkCache.get("uri:$it") }
            ?: artworkCache.get(trackCacheKey(title, artist))
            ?: artworkCache.get(titleOnlyCacheKey(title))
        return if (cached != null) copy(coverBitmap = cached) else this
    }

    private fun cacheArtwork(title: String, artist: String, coverUri: String?, bitmap: Bitmap) {
        val cleanTitle = title.trim()
        if (cleanTitle.isNotEmpty() && cleanTitle != DEFAULT_UNKNOWN_TITLE) {
            artworkCache.put(trackCacheKey(cleanTitle, artist), bitmap)
            artworkCache.put(titleOnlyCacheKey(cleanTitle), bitmap)
        }
        if (!coverUri.isNullOrBlank()) {
            artworkCache.put("uri:$coverUri", bitmap)
        }
    }

    private fun trackCacheKey(title: String, artist: String): String {
        return "${title.trim().lowercase()}|${artist.trim().lowercase()}"
    }

    private fun titleOnlyCacheKey(title: String): String {
        return "title:${title.trim().lowercase()}"
    }

    fun openActivePlayer(context: Context) {
        ensureInitialized(context)
        val state = _playbackState.value

        if (state.source == MediaSource.SYSTEM_SESSION) {
            val sent = runCatching {
                activeSessionActivity?.send()
                activeSessionActivity != null
            }.getOrDefault(false)
            if (sent) return

            val pkg = state.activePackageName
            if (!pkg.isNullOrBlank()) {
                val launchIntent = context.packageManager.getLaunchIntentForPackage(pkg)?.apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (launchIntent != null) {
                    runCatching { context.startActivity(launchIntent) }
                    return
                }
            }
        }

        val appIntent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        runCatching { context.startActivity(appIntent) }
    }

    fun updateWidgetConfig(context: Context, transform: (WidgetConfig) -> WidgetConfig) {
        ensureInitialized(context)
        val updated = transform(_widgetConfig.value)
        _widgetConfig.value = updated
        scope.launch {
            prefsRepo?.saveConfig(updated)
        }
        pushWidgetUpdate()
    }

    fun importLocalAudio(context: Context, uri: Uri): TrackItem? {
        ensureInitialized(context)
        return try {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val retriever = MediaMetadataRetriever()
            retriever.setDataSource(context, uri)
            val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                ?.takeIf { it.isNotBlank() }
                ?: DEFAULT_UNKNOWN_TITLE
            val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?.takeIf { it.isNotBlank() }
                ?: DEFAULT_UNKNOWN_ARTIST
            val album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                ?.takeIf { it.isNotBlank() }
                ?: "Biblioteca Local"
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.coerceAtLeast(5_000L) ?: 180_000L
            val artBytes = retriever.embeddedPicture
            val embeddedArt = artBytes?.let {
                BitmapFactory.decodeByteArray(it, 0, it.size)
            }
            retriever.release()

            val item = TrackItem(
                id = "local_${uri.toString().hashCode()}",
                title = title,
                artist = artist,
                album = album,
                durationMs = durationMs,
                coverResId = null,
                localAudioUri = uri.toString(),
                coverBitmap = embeddedArt
            )

            val newList = listOf(item) + _playbackState.value.tracks.filterNot { it.id == item.id }
            _playbackState.update { it.copy(tracks = newList) }
            selectTrackAt(context, newList, 0, autoPlay = true, direction = +1)
            item
        } catch (_: Exception) {
            null
        }
    }

    fun pushWidgetUpdate() {
        val ctx = appContext ?: return
        MusicWidgetProvider.updateAllWidgets(ctx)
    }

    fun pushWidgetCarouselTransition(
        fromState: PlaybackUiState,
        toState: PlaybackUiState,
        direction: Int,
        fromExternalEvent: Boolean = false
    ) {
        val ctx = appContext ?: return
        MusicWidgetProvider.animateCarouselTransition(
            context = ctx,
            fromState = fromState,
            toState = toState,
            direction = direction,
            fromExternalEvent = fromExternalEvent
        )
    }
}
