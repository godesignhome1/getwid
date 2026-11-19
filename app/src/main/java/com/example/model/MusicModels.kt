package com.example.model

import android.graphics.Bitmap
import androidx.annotation.DrawableRes
import com.example.R

enum class WidgetLayoutStyle {
    IMMERSIVE_2X1,
    EDITORIAL_SPLIT_2X1
}

enum class FrameStyle {
    SMOKED_DARK,
    FROSTED_LIGHT,
    FRAMELESS
}

enum class BackdropPreset(val label: String) {
    AMBER_DUSK("Âmbar"),
    GRAPHITE_STUDIO("Grafite"),
    MIDNIGHT_BLUE("Meia-Noite"),
    WARM_SAND("Areia")
}

enum class MediaSource {
    SYSTEM_SESSION,
    LOCAL_FILE,
    BUILT_IN_PREVIEW
}

data class WidgetConfig(
    val layoutStyle: WidgetLayoutStyle = WidgetLayoutStyle.IMMERSIVE_2X1,
    val frameStyle: FrameStyle = FrameStyle.SMOKED_DARK,
    val cornerRadiusDp: Float = 28f,
    val glassOpacity: Float = 0.58f,
    val showArtistAvatar: Boolean = true,
    val showShareButton: Boolean = true,
    val showFavoriteButton: Boolean = true,
    val showRemainingTime: Boolean = true,
    val showTrackTitleFirst: Boolean = false,
    val customCoverUri: String? = null,
    val customArtistUri: String? = null,
    val backdropPreset: BackdropPreset = BackdropPreset.AMBER_DUSK
)

data class TrackItem(
    val id: String,
    val title: String,
    val artist: String,
    val artistHandle: String,
    val album: String,
    val durationMs: Long,
    @DrawableRes val coverResId: Int? = null,
    @DrawableRes val artistResId: Int? = null,
    val localAudioUri: String? = null,
    val embeddedCoverBitmap: Bitmap? = null,
    val synthPresetIndex: Int = 0
)

data class PlaybackUiState(
    val currentTrack: TrackItem = DefaultPreviewTracks.first(),
    val tracks: List<TrackItem> = DefaultPreviewTracks,
    val isPlaying: Boolean = false,
    val positionMs: Long = 52_000L,
    val durationMs: Long = 133_000L,
    val favoriteIds: Set<String> = setOf("preview_amber_soul"),
    val source: MediaSource = MediaSource.BUILT_IN_PREVIEW,
    val activePackageName: String? = null,
    val activeAppLabel: String? = null,
    val systemCoverBitmap: Bitmap? = null,
    val isNotificationAccessGranted: Boolean = false
) {
    val isCurrentFavorite: Boolean
        get() = favoriteIds.contains(currentTrack.id)

    val progressFraction: Float
        get() = if (durationMs > 0L) {
            (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
}

val DefaultPreviewTracks: List<TrackItem> = listOf(
    TrackItem(
        id = "preview_amber_soul",
        title = "Horizonte Âmbar",
        artist = "Lucas Ribeiro",
        artistHandle = "@lucasribeiro",
        album = "Sessão de Estúdio",
        durationMs = 133_000L,
        coverResId = R.drawable.img_cover_amber_soul_1795113974665,
        artistResId = R.drawable.img_artist_lucas_1795113975402,
        synthPresetIndex = 0
    ),
    TrackItem(
        id = "preview_velvet_night",
        title = "Sinais da Madrugada",
        artist = "Marina Costa",
        artistHandle = "@marinacosta",
        album = "Fita Analógica",
        durationMs = 184_000L,
        coverResId = R.drawable.img_cover_velvet_night_1795113975295,
        artistResId = R.drawable.img_artist_marina_1795113975156,
        synthPresetIndex = 1
    ),
    TrackItem(
        id = "preview_sol_poente",
        title = "Brisa em Dó Menor",
        artist = "Lucas Ribeiro",
        artistHandle = "@lucasribeiro",
        album = "Acústico 2:1",
        durationMs = 158_000L,
        coverResId = R.drawable.img_cover_amber_soul_1795113974665,
        artistResId = R.drawable.img_artist_lucas_1795113975402,
        synthPresetIndex = 2
    )
)

fun formatTrackTime(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) / 1000L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "%d:%02d".format(minutes, seconds)
}

fun formatRemainingTime(positionMs: Long, durationMs: Long): String {
    val remaining = (durationMs - positionMs).coerceAtLeast(0L)
    return "-${formatTrackTime(remaining)}"
}
