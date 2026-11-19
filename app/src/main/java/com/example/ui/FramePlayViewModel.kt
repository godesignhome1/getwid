package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import com.example.R
import com.example.media.MusicStateHolder
import com.example.model.BackdropPreset
import com.example.model.FrameStyle
import com.example.model.PlaybackUiState
import com.example.model.TrackItem
import com.example.model.WidgetConfig
import com.example.model.WidgetLayoutStyle
import com.example.widget.MusicWidgetProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class FramePlayViewModel(application: Application) : AndroidViewModel(application) {

    private val ctx = application.applicationContext

    val playbackState: StateFlow<PlaybackUiState> = MusicStateHolder.playbackState
    val widgetConfig: StateFlow<WidgetConfig> = MusicStateHolder.widgetConfig

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    init {
        MusicStateHolder.ensureInitialized(ctx)
    }

    fun onResume() {
        MusicStateHolder.refreshNotificationAccessStatus(ctx)
    }

    fun togglePlayPause() = MusicStateHolder.togglePlayPause(ctx)

    fun skipNext() = MusicStateHolder.skipToNext(ctx)

    fun skipPrevious() = MusicStateHolder.skipToPrevious(ctx)

    fun seekTo(fraction: Float) = MusicStateHolder.seekToFraction(ctx, fraction)

    fun selectTrack(track: TrackItem) = MusicStateHolder.selectTrack(ctx, track, autoPlay = true)

    fun toggleFavorite() = MusicStateHolder.toggleFavorite(ctx)

    fun shareTrack() = MusicStateHolder.shareCurrentTrack(ctx)

    fun setLayoutStyle(style: WidgetLayoutStyle) {
        MusicStateHolder.updateWidgetConfig(ctx) { it.copy(layoutStyle = style) }
    }

    fun setFrameStyle(style: FrameStyle) {
        MusicStateHolder.updateWidgetConfig(ctx) { it.copy(frameStyle = style) }
    }

    fun setCornerRadius(radiusDp: Float) {
        MusicStateHolder.updateWidgetConfig(ctx) { it.copy(cornerRadiusDp = radiusDp) }
    }

    fun setGlassOpacity(opacity: Float) {
        MusicStateHolder.updateWidgetConfig(ctx) { it.copy(glassOpacity = opacity) }
    }

    fun setShowArtistAvatar(show: Boolean) {
        MusicStateHolder.updateWidgetConfig(ctx) { it.copy(showArtistAvatar = show) }
    }

    fun setShowShareButton(show: Boolean) {
        MusicStateHolder.updateWidgetConfig(ctx) { it.copy(showShareButton = show) }
    }

    fun setShowFavoriteButton(show: Boolean) {
        MusicStateHolder.updateWidgetConfig(ctx) { it.copy(showFavoriteButton = show) }
    }

    fun setShowRemainingTime(show: Boolean) {
        MusicStateHolder.updateWidgetConfig(ctx) { it.copy(showRemainingTime = show) }
    }

    fun setShowTrackTitleFirst(titleFirst: Boolean) {
        MusicStateHolder.updateWidgetConfig(ctx) { it.copy(showTrackTitleFirst = titleFirst) }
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

    fun setCustomArtistUri(uri: Uri) {
        runCatching {
            ctx.contentResolver.takePersistableUriPermission(
                uri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        MusicStateHolder.updateWidgetConfig(ctx) { it.copy(customArtistUri = uri.toString()) }
        _statusBanner.value = ctx.getString(R.string.msg_artwork_updated)
    }

    fun resetCustomArtwork() {
        MusicStateHolder.updateWidgetConfig(ctx) {
            it.copy(customCoverUri = null, customArtistUri = null)
        }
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
