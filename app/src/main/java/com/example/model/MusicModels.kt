package com.example.model

import android.graphics.Bitmap
import androidx.annotation.DrawableRes

const val DEFAULT_UNKNOWN_TITLE = "Música Desconhecida"
const val DEFAULT_UNKNOWN_ARTIST = "Artista Desconhecido"

enum class FrostedTone(val label: String) {
    FROSTED_TRANSLUCENT("Vidro Claro"),
    PEARL_LIGHT("Pérola Fosco")
}

enum class BackdropPreset(val label: String) {
    CRIMSON_GOLD("Carmim & Ouro"),
    GRAPHITE_STUDIO("Grafite"),
    MIDNIGHT_BLUE("Meia-Noite"),
    WARM_SAND("Areia Clara")
}

enum class MediaSource {
    SYSTEM_SESSION,
    LOCAL_FILE,
    IDLE
}

data class WidgetConfig(
    val frostedTone: FrostedTone = FrostedTone.FROSTED_TRANSLUCENT,
    val blurStrength: Float = 0.72f,
    val cornerRadiusDp: Float = 22f,
    val cardOpacity: Float = 0.62f,
    val customCoverUri: String? = null,
    val backdropPreset: BackdropPreset = BackdropPreset.CRIMSON_GOLD
)

data class TrackItem(
    val id: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 180_000L,
    @DrawableRes val coverResId: Int? = null,
    val localAudioUri: String? = null,
    val coverUri: String? = null,
    val coverBitmap: Bitmap? = null,
    val synthPresetIndex: Int = 0
)

fun defaultUnknownTrack(id: String): TrackItem = TrackItem(
    id = id,
    title = DEFAULT_UNKNOWN_TITLE,
    artist = DEFAULT_UNKNOWN_ARTIST,
    album = "",
    durationMs = 0L,
    coverResId = null,
    coverUri = null,
    coverBitmap = null
)

data class PlaybackUiState(
    val currentTrack: TrackItem = defaultUnknownTrack("default_current"),
    val previousTrack: TrackItem = defaultUnknownTrack("default_previous"),
    val nextTrack: TrackItem = defaultUnknownTrack("default_next"),
    val tracks: List<TrackItem> = emptyList(),
    val isPlaying: Boolean = false,
    val source: MediaSource = MediaSource.IDLE,
    val activePackageName: String? = null,
    val activeAppLabel: String? = null,
    val isNotificationAccessGranted: Boolean = false,
    val transitionSequence: Long = 0L,
    val transitionDirection: Int = 1
)

fun formatTrackTime(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) / 1000L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "%d:%02d".format(minutes, seconds)
}
