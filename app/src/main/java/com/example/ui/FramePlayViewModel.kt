package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.WidgetPreferencesRepository
import com.example.media.MusicStateHolder
import com.example.model.BackdropPreset
import com.example.model.FrostedTone
import com.example.model.PlaybackUiState
import com.example.model.TrackItem
import com.example.model.WidgetConfig
import com.example.widget.MusicWidgetProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class FramePlayViewModel(application: Application) : AndroidViewModel(application) {

    private val ctx = application.applicationContext
    private val prefsRepo = WidgetPreferencesRepository(ctx)

    val playbackState: StateFlow<PlaybackUiState> = MusicStateHolder.playbackState
    val widgetConfig: StateFlow<WidgetConfig> = MusicStateHolder.widgetConfig

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _showFirstLaunchNotifDialog = MutableStateFlow(false)
    val showFirstLaunchNotifDialog: StateFlow<Boolean> = _showFirstLaunchNotifDialog.asStateFlow()

    init {
        MusicStateHolder.ensureInitialized(ctx)
        viewModelScope.launch {
            val alreadyShown = prefsRepo.hasShownNotificationPromptFlow.first()
            val granted = playbackState.value.isNotificationAccessGranted
            if (!alreadyShown && !granted) {
                _showFirstLaunchNotifDialog.value = true
            }
        }
    }

    fun onResume() {
        MusicStateHolder.refreshNotificationAccessStatus(ctx)
        if (playbackState.value.isNotificationAccessGranted) {
            _showFirstLaunchNotifDialog.value = false
        }
    }

    fun dismissNotificationPrompt() {
        _showFirstLaunchNotifDialog.value = false
        viewModelScope.launch {
            prefsRepo.markNotificationPromptShown()
        }
    }

    fun togglePlayPause() = MusicStateHolder.togglePlayPause(ctx)

    fun skipNext() = MusicStateHolder.skipToNext(ctx)

    fun skipPrevious() = MusicStateHolder.skipToPrevious(ctx)

    fun selectTrack(track: TrackItem) = MusicStateHolder.selectTrack(ctx, track, autoPlay = true)

    fun openActivePlayer() = MusicStateHolder.openActivePlayer(ctx)

    fun setFrostedTone(tone: FrostedTone) {
        MusicStateHolder.updateWidgetConfig(ctx) { it.copy(frostedTone = tone) }
    }

    fun setBlurStrength(strength: Float) {
        MusicStateHolder.updateWidgetConfig(ctx) { it.copy(blurStrength = strength) }
    }

    fun setCornerRadius(radiusDp: Float) {
        MusicStateHolder.updateWidgetConfig(ctx) { it.copy(cornerRadiusDp = radiusDp) }
    }

    fun setCardOpacity(opacity: Float) {
        MusicStateHolder.updateWidgetConfig(ctx) { it.copy(cardOpacity = opacity) }
    }

    fun setBackdropPreset(preset: BackdropPreset) {
        MusicStateHolder.updateWidgetConfig(ctx) { it.copy(backdropPreset = preset) }
    }

    fun setCustomCoverUri(uri: Uri) {
        runCatching {
            ctx.contentResolver.takePersistableUriPermission(
                uri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        MusicStateHolder.updateWidgetConfig(ctx) { it.copy(customCoverUri = uri.toString()) }
        _statusBanner.value = ctx.getString(R.string.msg_artwork_updated)
    }

    fun resetCustomArtwork() {
        MusicStateHolder.updateWidgetConfig(ctx) { it.copy(customCoverUri = null) }
        _statusBanner.value = ctx.getString(R.string.msg_artwork_reset)
    }

    fun importLocalAudio(uri: Uri) {
        val track = MusicStateHolder.importLocalAudio(ctx, uri)
        if (track != null) {
            _statusBanner.value = ctx.getString(R.string.msg_local_audio_loaded, track.title)
        }
    }

    fun requestPinWidget() {
        val requested = MusicWidgetProvider.requestPinWidget(ctx)
        _statusBanner.value = if (requested) {
            ctx.getString(R.string.msg_widget_pin_requested)
        } else {
            ctx.getString(R.string.msg_widget_pin_manual)
        }
    }

    fun clearBanner() {
        _statusBanner.value = null
    }
}
