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
import android.view.KeyEvent
import com.example.MainActivity
import com.example.R
import com.example.data.WidgetPreferencesRepository
import com.example.model.DefaultPreviewTracks
import com.example.model.MediaSource
import com.example.model.PlaybackUiState
import com.example.model.TrackItem
import com.example.model.WidgetConfig
import com.example.widget.MusicWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Process-wide reactive bridge synchronizing:
 * - The Compose studio UI
 * - Real system MediaSessions (via MusicNotificationListenerService)
 * - Built-in & local audio playback
 * - The real 2:1 Android Home Screen Widget (MusicWidgetProvider)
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
    private var tickerJob: Job? = null
    private var activeSessionActivity: PendingIntent? = null

    private var systemTransportActions: SystemTransportActions? = null

    interface SystemTransportActions {
        fun play()
        fun pause()
        fun skipToNext()
        fun skipToPrevious()
        fun seekTo(positionMs: Long)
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
            val savedFavs = repo.favoriteIdsFlow.first()
            _widgetConfig.value = savedConfig
            _playbackState.update { it.copy(favoriteIds = savedFavs) }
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
        positionMs: Long,
        isPlaying: Boolean,
        packageName: String,
        appLabel: String,
        albumArt: Bitmap?,
        sessionActivity: PendingIntent? = null
    ) {
        activeSessionActivity = sessionActivity
        // Stop internal preview audio when an external player takes over
        if (isPlaying) {
            audioEngine?.stopAll()
        }

        val cleanArtist = artist.ifBlank { appLabel }
        val handle = "@" + cleanArtist.lowercase()
            .replace(Regex("[^a-z0-9]"), "")
            .take(14)
            .ifBlank { "artista" }

        val trackId = "sys_${packageName}_${title.hashCode()}_${cleanArtist.hashCode()}"
        val track = TrackItem(
            id = trackId,
            title = title.ifBlank { "Sem título" },
            artist = cleanArtist,
            artistHandle = handle,
            album = album.ifBlank { appLabel },
            durationMs = durationMs.coerceAtLeast(1_000L),
            coverResId = null,
            artistResId = null
        )

        _playbackState.update { current ->
            current.copy(
                currentTrack = track,
                isPlaying = isPlaying,
                positionMs = positionMs.coerceIn(0L, track.durationMs),
                durationMs = track.durationMs,
                source = MediaSource.SYSTEM_SESSION,
                activePackageName = packageName,
                activeAppLabel = appLabel,
                systemCoverBitmap = albumArt,
                isNotificationAccessGranted = true
            )
        }

        if (isPlaying) startProgressTicker() else stopProgressTicker()
        pushWidgetUpdate()
    }

    fun clearSystemSession() {
        activeSessionActivity = null
        if (_playbackState.value.source == MediaSource.SYSTEM_SESSION) {
            val fallback = _playbackState.value.tracks.firstOrNull() ?: DefaultPreviewTracks.first()
            _playbackState.update {
                it.copy(
                    currentTrack = fallback,
                    isPlaying = false,
                    positionMs = 52_000L.coerceAtMost(fallback.durationMs),
                    durationMs = fallback.durationMs,
                    source = if (fallback.localAudioUri != null) MediaSource.LOCAL_FILE else MediaSource.BUILT_IN_PREVIEW,
                    activePackageName = null,
                    activeAppLabel = null,
                    systemCoverBitmap = null
                )
            }
            stopProgressTicker()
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
            stopProgressTicker()
            _playbackState.update { it.copy(isPlaying = false) }
        } else {
            val track = state.currentTrack
            if (track.localAudioUri != null) {
                audioEngine?.playLocalAudio(track.localAudioUri, state.positionMs) {
                    scope.launch { skipToNext(context) }
                }
            } else {
                audioEngine?.playSynthPreset(track.synthPresetIndex)
            }
            _playbackState.update { it.copy(isPlaying = true) }
            startProgressTicker()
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
        val idx = list.indexOfFirst { it.id == state.currentTrack.id }
        val nextTrack = list[(idx + 1) % list.size]
        selectTrack(context, nextTrack, autoPlay = state.isPlaying)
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
        val idx = list.indexOfFirst { it.id == state.currentTrack.id }
        val prevIdx = if (idx <= 0) list.lastIndex else idx - 1
        selectTrack(context, list[prevIdx], autoPlay = state.isPlaying)
    }

    fun selectTrack(context: Context, track: TrackItem, autoPlay: Boolean = true) {
        ensureInitialized(context)
        audioEngine?.stopAll()
        val src = if (track.localAudioUri != null) MediaSource.LOCAL_FILE else MediaSource.BUILT_IN_PREVIEW
        _playbackState.update {
            it.copy(
                currentTrack = track,
                positionMs = 0L,
                durationMs = track.durationMs,
                isPlaying = autoPlay,
                source = src,
                systemCoverBitmap = null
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
            startProgressTicker()
        } else {
            stopProgressTicker()
        }
        pushWidgetUpdate()
    }

    fun seekToFraction(context: Context, fraction: Float) {
        ensureInitialized(context)
        val state = _playbackState.value
        val targetMs = (fraction.coerceIn(0f, 1f) * state.durationMs).toLong()
        if (state.source == MediaSource.SYSTEM_SESSION && systemTransportActions != null) {
            systemTransportActions?.seekTo(targetMs)
        } else if (state.currentTrack.localAudioUri != null) {
            audioEngine?.seekLocalTo(targetMs)
        }
        _playbackState.update { it.copy(positionMs = targetMs) }
        pushWidgetUpdate()
    }

    fun toggleFavorite(context: Context) {
        ensureInitialized(context)
        val currentId = _playbackState.value.currentTrack.id
        val updated = _playbackState.value.favoriteIds.toMutableSet().apply {
            if (contains(currentId)) remove(currentId) else add(currentId)
        }
        _playbackState.update { it.copy(favoriteIds = updated) }
        scope.launch {
            prefsRepo?.saveFavorites(updated)
        }
        pushWidgetUpdate()
    }

    fun shareCurrentTrack(context: Context) {
        val track = _playbackState.value.currentTrack
        val shareBody = context.getString(R.string.share_track_template, track.title, track.artist)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, track.title)
            putExtra(Intent.EXTRA_TEXT, shareBody)
        }
        val chooser = Intent.createChooser(
            sendIntent,
            context.getString(R.string.share_chooser_title)
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(chooser) }
    }

    /**
     * Opens the currently playing music app (e.g. YouTube Music, Spotify, Deezer).
     * Falls back to FramePlay when playing built-in/local audio.
     */
    fun openActivePlayer(context: Context) {
        ensureInitialized(context)
        val state = _playbackState.value

        if (state.source == MediaSource.SYSTEM_SESSION) {
            // 1. Try the player's official Now Playing PendingIntent
            val sent = runCatching {
                activeSessionActivity?.send()
                activeSessionActivity != null
            }.getOrDefault(false)
            if (sent) return

            // 2. Fallback to launching the player app by its package name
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

        // 3. Fallback when using built-in/local player: open FramePlay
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
                ?: uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.')
                ?: "Áudio Importado"
            val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?: "Artista Local"
            val album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                ?: "Biblioteca Local"
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.coerceAtLeast(5_000L) ?: 180_000L
            val artBytes = retriever.embeddedPicture
            val embeddedArt = artBytes?.let {
                BitmapFactory.decodeByteArray(it, 0, it.size)
            }
            retriever.release()

            val handle = "@" + artist.lowercase().replace(Regex("[^a-z0-9]"), "").take(14)
                .ifBlank { "local" }

            val item = TrackItem(
                id = "local_${uri.toString().hashCode()}",
                title = title,
                artist = artist,
                artistHandle = handle,
                album = album,
                durationMs = durationMs,
                coverResId = R.drawable.img_cover_velvet_night_1795113975295,
                artistResId = R.drawable.img_artist_marina_1795113975156,
                localAudioUri = uri.toString(),
                embeddedCoverBitmap = embeddedArt
            )

            _playbackState.update { state ->
                val filtered = state.tracks.filterNot { it.id == item.id }
                state.copy(tracks = listOf(item) + filtered)
            }
            selectTrack(context, item, autoPlay = true)
            item
        } catch (_: Exception) {
            null
        }
    }

    fun dispatchFallbackSystemMediaKey(context: Context, keyCode: Int) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val eventTime = SystemClock.uptimeMillis()
        am.dispatchMediaKeyEvent(KeyEvent(eventTime, eventTime, KeyEvent.ACTION_DOWN, keyCode, 0))
        am.dispatchMediaKeyEvent(KeyEvent(eventTime, eventTime, KeyEvent.ACTION_UP, keyCode, 0))
    }

    private fun startProgressTicker() {
        if (tickerJob?.isActive == true) return
        tickerJob = scope.launch {
            var widgetTickCounter = 0
            while (isActive && _playbackState.value.isPlaying) {
                delay(1_000L)
                val state = _playbackState.value
                if (!state.isPlaying) break
                val localPos = if (state.source == MediaSource.LOCAL_FILE) {
                    audioEngine?.currentLocalPositionMs()
                } else null
                val nextPos = localPos ?: (state.positionMs + 1_000L)

                if (nextPos >= state.durationMs && state.source != MediaSource.SYSTEM_SESSION) {
                    appContext?.let { skipToNext(it) }
                } else {
                    _playbackState.update {
                        it.copy(positionMs = nextPos.coerceAtMost(it.durationMs))
                    }
                    widgetTickCounter++
                    if (widgetTickCounter % 2 == 0) {
                        pushWidgetUpdate()
                    }
                }
            }
        }
    }

    private fun stopProgressTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }

    fun pushWidgetUpdate() {
        val ctx = appContext ?: return
        MusicWidgetProvider.updateAllWidgets(ctx)
    }
}
