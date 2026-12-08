package com.example.media

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.SystemClock
import android.util.LruCache
import android.view.KeyEvent
import com.example.MainActivity
import com.example.data.LastSessionStore
import com.example.data.WidgetPreferencesRepository
import com.example.model.DEFAULT_UNKNOWN_ARTIST
import com.example.model.DEFAULT_UNKNOWN_TITLE
import com.example.model.MediaSource
import com.example.model.PlaybackUiState
import com.example.model.TrackItem
import com.example.model.WidgetConfig
import com.example.model.defaultUnknownTrack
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
 * - Real system MediaSessions (Spotify, YouTube Music, Deezer, etc.) with persistent disk backup
 *   so the connection and last-played artwork stay intact even if the player closes or Android
 *   restarts the background process
 * - User-imported local audio files
 * - The real Android Home Screen 3-card carousel widget (MusicWidgetProvider)
 */
object MusicStateHolder {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _playbackState = MutableStateFlow(PlaybackUiState())
    val playbackState: StateFlow<PlaybackUiState> = _playbackState.asStateFlow()

    private val _widgetConfig = MutableStateFlow(WidgetConfig())
    val widgetConfig: StateFlow<WidgetConfig> = _widgetConfig.asStateFlow()

    private var initialized = false
    private var appContext: Context? = null
    private var prefsRepo: WidgetPreferencesRepository? = null
    private var lastSessionStore: LastSessionStore? = null
    private var audioEngine: AmbientAudioEngine? = null
    private var activeSessionActivity: PendingIntent? = null

    // Bidirectional history + artwork cache so previous & next cards reliably keep real artwork
    private val backHistory = ArrayDeque<TrackItem>()
    private val forwardHistory = ArrayDeque<TrackItem>()
    private val artworkCache = LruCache<String, Bitmap>(32)

    // Tracks user-initiated skip direction for async external MediaSessions
    private var pendingSkipDirection: Int = 0
    private var pendingSkipTimestampMs: Long = 0L

    private var systemTransportActions: SystemTransportActions? = null

    interface SystemTransportActions {
        fun hasActiveController(): Boolean
        fun play(): Boolean
        fun pause(): Boolean
        fun skipToNext(): Boolean
        fun skipToPrevious(): Boolean
        fun refreshActiveSession()
    }

    fun ensureInitialized(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        if (lastSessionStore == null) {
            lastSessionStore = LastSessionStore(ctx)
        }

        if (initialized) {
            refreshNotificationAccessStatus(ctx)
            return
        }
        initialized = true
        val repo = WidgetPreferencesRepository(ctx)
        prefsRepo = repo
        audioEngine = AmbientAudioEngine(ctx)

        // Synchronously restore last played real session from disk before rendering any widget frame
        // so killing/pausing the player or restarting the process NEVER drops covers or reverts to placeholders!
        if (_playbackState.value.source == MediaSource.IDLE) {
            lastSessionStore?.loadSession()?.let { saved ->
                saved.currentTrack.coverBitmap?.let {
                    cacheArtwork(saved.currentTrack.title, saved.currentTrack.artist, saved.currentTrack.coverUri, it)
                }
                saved.previousTrack.coverBitmap?.let {
                    cacheArtwork(saved.previousTrack.title, saved.previousTrack.artist, saved.previousTrack.coverUri, it)
                }
                saved.nextTrack.coverBitmap?.let {
                    cacheArtwork(saved.nextTrack.title, saved.nextTrack.artist, saved.nextTrack.coverUri, it)
                }
                _playbackState.update { state ->
                    state.copy(
                        currentTrack = saved.currentTrack,
                        previousTrack = saved.previousTrack,
                        nextTrack = saved.nextTrack,
                        isPlaying = false,
                        source = MediaSource.SYSTEM_SESSION,
                        activePackageName = saved.packageName,
                        activeAppLabel = saved.appLabel
                    )
                }
            }
        }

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
            if (systemTransportActions == null) {
                // Wake up & rebind NotificationListenerService if the OS unbound it after inactivity
                MusicNotificationListenerService.requestRebindIfEnabled(context)
            } else {
                systemTransportActions?.refreshActiveSession()
            }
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

            val previousWasReal = previousCurrent.title != DEFAULT_UNKNOWN_TITLE
            when {
                backHistory.lastOrNull()?.id == current.id || recentManualDir < 0 -> {
                    if (backHistory.lastOrNull()?.id == current.id) {
                        backHistory.removeLast()
                    }
                    if (previousWasReal) {
                        forwardHistory.addLast(previousCurrent)
                        if (forwardHistory.size > 12) forwardHistory.removeFirst()
                    }
                    direction = -1
                }
                forwardHistory.lastOrNull()?.id == current.id -> {
                    forwardHistory.removeLast()
                    if (previousWasReal) {
                        backHistory.addLast(previousCurrent)
                        if (backHistory.size > 12) backHistory.removeFirst()
                    }
                    direction = +1
                }
                else -> {
                    if (previousWasReal) {
                        backHistory.addLast(previousCurrent)
                        if (backHistory.size > 12) backHistory.removeFirst()
                    }
                    forwardHistory.clear()
                    direction = +1
                }
            }
        }

        val enrichedQueuePrev = queuePrevious?.enrichWithCachedArt()
        val enrichedQueueNext = queueNext?.enrichWithCachedArt()

        // Preserve already-resolved previous/next tracks across repeated onPlaybackStateChanged ticks
        val existingPrevIfValid = if (!trackChanged &&
            prevState.source == MediaSource.SYSTEM_SESSION &&
            !prevState.previousTrack.id.startsWith("sys_prev_placeholder_") &&
            prevState.previousTrack.title != DEFAULT_UNKNOWN_TITLE
        ) {
            prevState.previousTrack.enrichWithCachedArt()
        } else {
            null
        }
        val existingNextIfValid = if (!trackChanged &&
            prevState.source == MediaSource.SYSTEM_SESSION &&
            !prevState.nextTrack.id.startsWith("sys_next_placeholder_") &&
            prevState.nextTrack.title != DEFAULT_UNKNOWN_TITLE
        ) {
            prevState.nextTrack.enrichWithCachedArt()
        } else {
            null
        }

        val resolvedPrev = enrichedQueuePrev
            ?: existingPrevIfValid
            ?: backHistory.lastOrNull()?.enrichWithCachedArt()
            ?: defaultUnknownTrack("sys_prev_placeholder_$packageName")

        val resolvedNext = enrichedQueueNext
            ?: existingNextIfValid
            ?: forwardHistory.lastOrNull()?.enrichWithCachedArt()
            ?: defaultUnknownTrack("sys_next_placeholder_$packageName")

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

        persistSessionAsync(newState)

        if (trackChanged) {
            pushWidgetCarouselTransition(prevState, newState, direction)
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

    /**
     * Called when the music player app is closed/finalized or its MediaSession is destroyed.
     * Preserves the real last-played tracks, cover artwork, and player package so the widget
     * NEVER resets to unknown/fake tracks and can still wake up & resume the player on tap.
     */
    fun markSystemSessionInactive() {
        activeSessionActivity = null
        val prevState = _playbackState.value
        if (prevState.source == MediaSource.SYSTEM_SESSION && prevState.isPlaying) {
            _playbackState.update { it.copy(isPlaying = false) }
            pushWidgetUpdate()
        }
    }

    /**
     * Applies asynchronously downloaded artwork bitmaps onto the matching current/previous/next card
     * and persists + refreshes the Home Screen widget.
     */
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
                persistSessionAsync(_playbackState.value)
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

    /**
     * Resets state cleanly to default unknown placeholders (Música Desconhecida / Artista Desconhecido
     * with black default music icon). Used only for explicit resets/tests—never called when a player closes.
     */
    fun clearSystemSession() {
        activeSessionActivity = null
        backHistory.clear()
        forwardHistory.clear()
        lastSessionStore?.clear()
        val list = _playbackState.value.tracks
        if (list.isNotEmpty()) {
            val current = list.first()
            _playbackState.update {
                it.copy(
                    currentTrack = current,
                    previousTrack = neighborTrack(list, 0, -1),
                    nextTrack = neighborTrack(list, 0, +1),
                    isPlaying = false,
                    source = MediaSource.LOCAL_FILE,
                    activePackageName = null,
                    activeAppLabel = null,
                    transitionSequence = it.transitionSequence + 1L,
                    transitionDirection = 1
                )
            }
        } else {
            _playbackState.update {
                it.copy(
                    currentTrack = defaultUnknownTrack("default_current"),
                    previousTrack = defaultUnknownTrack("default_previous"),
                    nextTrack = defaultUnknownTrack("default_next"),
                    isPlaying = false,
                    source = MediaSource.IDLE,
                    activePackageName = null,
                    activeAppLabel = null,
                    transitionSequence = it.transitionSequence + 1L,
                    transitionDirection = 1
                )
            }
        }
        pushWidgetUpdate()
    }

    fun togglePlayPause(context: Context) {
        ensureInitialized(context)
        val state = _playbackState.value

        if (state.source == MediaSource.LOCAL_FILE && state.currentTrack.localAudioUri != null) {
            if (state.isPlaying) {
                audioEngine?.stopAll()
                _playbackState.update { it.copy(isPlaying = false) }
            } else {
                audioEngine?.playLocalAudio(state.currentTrack.localAudioUri, 0L) {
                    scope.launch { skipToNext(context) }
                }
                _playbackState.update { it.copy(isPlaying = true) }
            }
            pushWidgetUpdate()
            return
        }

        // 1. Control active system MediaController directly if connected
        val handledByController = if (state.isPlaying) {
            systemTransportActions?.pause() == true
        } else {
            systemTransportActions?.play() == true
        }
        if (handledByController) return

        // 2. Player was finalized/closed or listener unbound: rebind listener & wake player via MediaButton!
        MusicNotificationListenerService.requestRebindIfEnabled(context)
        val keyCode = if (state.isPlaying) KeyEvent.KEYCODE_MEDIA_PAUSE else KeyEvent.KEYCODE_MEDIA_PLAY
        dispatchMediaButtonToPlayer(context, keyCode, state.activePackageName)
    }

    fun skipToNext(
        context: Context,
        onWidgetTransitionReady: ((PlaybackUiState, PlaybackUiState, Int) -> Unit)? = null
    ) {
        ensureInitialized(context)
        val state = _playbackState.value

        if (state.source == MediaSource.LOCAL_FILE && state.tracks.isNotEmpty()) {
            val idx = state.tracks.indexOfFirst { it.id == state.currentTrack.id }.coerceAtLeast(0)
            val nextIdx = (idx + 1) % state.tracks.size
            selectTrackAt(context, state.tracks, nextIdx, autoPlay = state.isPlaying, direction = +1, onWidgetTransitionReady = onWidgetTransitionReady)
            return
        }

        pendingSkipDirection = +1
        pendingSkipTimestampMs = System.currentTimeMillis()
        if (systemTransportActions?.skipToNext() == true) return

        MusicNotificationListenerService.requestRebindIfEnabled(context)
        dispatchMediaButtonToPlayer(context, KeyEvent.KEYCODE_MEDIA_NEXT, state.activePackageName)
    }

    fun skipToPrevious(
        context: Context,
        onWidgetTransitionReady: ((PlaybackUiState, PlaybackUiState, Int) -> Unit)? = null
    ) {
        ensureInitialized(context)
        val state = _playbackState.value

        if (state.source == MediaSource.LOCAL_FILE && state.tracks.isNotEmpty()) {
            val idx = state.tracks.indexOfFirst { it.id == state.currentTrack.id }.coerceAtLeast(0)
            val prevIdx = if (idx == 0) state.tracks.lastIndex else idx - 1
            selectTrackAt(context, state.tracks, prevIdx, autoPlay = state.isPlaying, direction = -1, onWidgetTransitionReady = onWidgetTransitionReady)
            return
        }

        pendingSkipDirection = -1
        pendingSkipTimestampMs = System.currentTimeMillis()
        if (systemTransportActions?.skipToPrevious() == true) return

        MusicNotificationListenerService.requestRebindIfEnabled(context)
        dispatchMediaButtonToPlayer(context, KeyEvent.KEYCODE_MEDIA_PREVIOUS, state.activePackageName)
    }

    /**
     * Dispatches standard Android media key events to wake up and resume the last active music player
     * even after the player app was closed/finalized in the background.
     */
    private fun dispatchMediaButtonToPlayer(context: Context, keyCode: Int, targetPackage: String?) {
        val now = SystemClock.uptimeMillis()
        val downEvent = KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0)
        val upEvent = KeyEvent(now, now + 20L, KeyEvent.ACTION_UP, keyCode, 0)

        // 1. Target the remembered music player package directly via ACTION_MEDIA_BUTTON
        if (!targetPackage.isNullOrBlank()) {
            runCatching {
                val downIntent = Intent(Intent.ACTION_MEDIA_BUTTON).apply {
                    setPackage(targetPackage)
                    putExtra(Intent.EXTRA_KEY_EVENT, downEvent)
                }
                val upIntent = Intent(Intent.ACTION_MEDIA_BUTTON).apply {
                    setPackage(targetPackage)
                    putExtra(Intent.EXTRA_KEY_EVENT, upEvent)
                }
                context.sendBroadcast(downIntent)
                context.sendBroadcast(upIntent)
            }
        }

        // 2. Also dispatch via AudioManager so Android's MediaSessionService routes it to the last player
        runCatching {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            audioManager?.dispatchMediaKeyEvent(downEvent)
            audioManager?.dispatchMediaKeyEvent(upEvent)
        }
    }

    fun selectTrack(context: Context, track: TrackItem, autoPlay: Boolean = true) {
        ensureInitialized(context)
        val state = _playbackState.value
        val list = state.tracks
        if (list.isEmpty()) return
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

        val newState = prevState.copy(
            currentTrack = track,
            previousTrack = neighborTrack(list, index, -1),
            nextTrack = neighborTrack(list, index, +1),
            isPlaying = autoPlay,
            source = MediaSource.LOCAL_FILE,
            transitionSequence = prevState.transitionSequence + 1L,
            transitionDirection = direction
        )
        _playbackState.value = newState

        if (autoPlay && track.localAudioUri != null) {
            audioEngine?.playLocalAudio(track.localAudioUri, 0L) {
                scope.launch { skipToNext(context) }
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
        if (size <= 1) return defaultUnknownTrack(if (delta < 0) "local_prev_empty" else "local_next_empty")
        val target = ((index + delta) % size + size) % size
        return list[target]
    }

    private fun persistSessionAsync(state: PlaybackUiState) {
        if (state.source != MediaSource.SYSTEM_SESSION) return
        val store = lastSessionStore ?: return
        ioScope.launch {
            store.saveSession(
                current = state.currentTrack,
                previous = state.previousTrack,
                next = state.nextTrack,
                packageName = state.activePackageName,
                appLabel = state.activeAppLabel
            )
        }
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

    /**
     * Opens the currently playing (or last connected) music app (YouTube Music, Spotify, Deezer, etc.).
     * Falls back to FramePlay when no external player has been connected yet.
     */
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
        direction: Int
    ) {
        val ctx = appContext ?: return
        MusicWidgetProvider.animateCarouselTransition(ctx, fromState, toState, direction)
    }
}
