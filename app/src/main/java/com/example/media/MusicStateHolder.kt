package com.example.media

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.example.MainActivity
import com.example.R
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
 * - The Compose 3-card draggable carousel preview
 * - Real system MediaSessions (Spotify, YouTube Music, Deezer, etc.) with queue & track history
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
    private var lastSystemTrack: TrackItem? = null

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
        val trackId = "sys_${packageName}_${cleanTitle.hashCode()}_${cleanArtist.hashCode()}"
        val current = TrackItem(
            id = trackId,
            title = cleanTitle,
            artist = cleanArtist,
            album = album.ifBlank { appLabel },
            durationMs = durationMs.coerceAtLeast(1_000L),
            coverBitmap = albumArt,
            coverResId = null
        )

        val prevState = _playbackState.value
        if (prevState.source == MediaSource.SYSTEM_SESSION && prevState.currentTrack.id != current.id) {
            lastSystemTrack = prevState.currentTrack
        }

        val resolvedPrev = queuePrevious ?: lastSystemTrack ?: TrackItem(
            id = "sys_prev_placeholder_$packageName",
            title = DEFAULT_UNKNOWN_TITLE,
            artist = DEFAULT_UNKNOWN_ARTIST,
            coverBitmap = null,
            coverResId = null
        )
        val resolvedNext = queueNext ?: TrackItem(
            id = "sys_next_placeholder_$packageName",
            title = DEFAULT_UNKNOWN_TITLE,
            artist = DEFAULT_UNKNOWN_ARTIST,
            coverBitmap = null,
            coverResId = null
        )

        _playbackState.update { state ->
            state.copy(
                currentTrack = current,
                previousTrack = resolvedPrev,
                nextTrack = resolvedNext,
                isPlaying = isPlaying,
                source = MediaSource.SYSTEM_SESSION,
                activePackageName = packageName,
                activeAppLabel = appLabel,
                isNotificationAccessGranted = true
            )
        }
        pushWidgetUpdate()
    }

    fun clearSystemSession() {
        activeSessionActivity = null
        lastSystemTrack = null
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
                    activeAppLabel = null
                )
            }
            pushWidgetUpdate()
        }
    }

    fun togglePlayPause(context: Context) {
        ensureInitialized(context)
        val state = _playbackState.value

        if (state.source == MediaSource.SYSTEM_SESSION && systemTransportActions != null) {
            if (state.isPlaying) {
                systemTransportActions?.pause()
            } else {
                systemTransportActions?.play()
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

    fun skipToNext(context: Context) {
        ensureInitialized(context)
        val state = _playbackState.value
        if (state.source == MediaSource.SYSTEM_SESSION && systemTransportActions != null) {
            systemTransportActions?.skipToNext()
            return
        }
        val list = state.tracks
        if (list.isEmpty()) return
        val idx = list.indexOfFirst { it.id == state.currentTrack.id }.coerceAtLeast(0)
        val nextIdx = (idx + 1) % list.size
        selectTrackAt(context, list, nextIdx, autoPlay = state.isPlaying)
    }

    fun skipToPrevious(context: Context) {
        ensureInitialized(context)
        val state = _playbackState.value
        if (state.source == MediaSource.SYSTEM_SESSION && systemTransportActions != null) {
            systemTransportActions?.skipToPrevious()
            return
        }
        val list = state.tracks
        if (list.isEmpty()) return
        val idx = list.indexOfFirst { it.id == state.currentTrack.id }.coerceAtLeast(0)
        val prevIdx = if (idx == 0) list.lastIndex else idx - 1
        selectTrackAt(context, list, prevIdx, autoPlay = state.isPlaying)
    }

    fun selectTrack(context: Context, track: TrackItem, autoPlay: Boolean = true) {
        ensureInitialized(context)
        val list = _playbackState.value.tracks
        val idx = list.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        selectTrackAt(context, list, idx, autoPlay = autoPlay)
    }

    private fun selectTrackAt(
        context: Context,
        list: List<TrackItem>,
        index: Int,
        autoPlay: Boolean
    ) {
        if (list.isEmpty()) return
        audioEngine?.stopAll()
        val track = list[index]
        val src = if (track.localAudioUri != null) MediaSource.LOCAL_FILE else MediaSource.BUILT_IN_PREVIEW

        _playbackState.update {
            it.copy(
                currentTrack = track,
                previousTrack = neighborTrack(list, index, -1),
                nextTrack = neighborTrack(list, index, +1),
                isPlaying = autoPlay,
                source = src
            )
        }

        if (autoPlay) {
            if (track.localAudioUri != null) {
                audioEngine?.playLocalAudio(track.localAudioUri, 0L) {
                    scope.launch { skipToNext(context) }
                }
            } else {
                audioEngine?.playSynthPreset(track.synthPresetIndex)
            }
        }
        pushWidgetUpdate()
    }

    private fun neighborTrack(list: List<TrackItem>, index: Int, delta: Int): TrackItem {
        val size = list.size
        val target = ((index + delta) % size + size) % size
        return list[target]
    }

    /**
     * Opens the currently playing music app (YouTube Music, Spotify, Deezer, etc.).
     * Falls back to FramePlay when playing built-in/local audio.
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
            selectTrackAt(context, newList, 0, autoPlay = true)
            item
        } catch (_: Exception) {
            null
        }
    }

    fun pushWidgetUpdate() {
        val ctx = appContext ?: return
        MusicWidgetProvider.updateAllWidgets(ctx)
    }
}
