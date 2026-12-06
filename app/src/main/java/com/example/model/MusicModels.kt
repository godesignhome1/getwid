package com.example.model

import android.graphics.Bitmap
import androidx.annotation.DrawableRes
import com.example.R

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
    BUILT_IN_PREVIEW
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

data class PlaybackUiState(
    val currentTrack: TrackItem = DefaultCarouselTracks[1],
    val previousTrack: TrackItem = DefaultCarouselTracks[0],
    val nextTrack: TrackItem = DefaultCarouselTracks[2],
    val tracks: List<TrackItem> = DefaultCarouselTracks,
    val isPlaying: Boolean = false,
    val source: MediaSource = MediaSource.BUILT_IN_PREVIEW,
    val activePackageName: String? = null,
    val activeAppLabel: String? = null,
    val isNotificationAccessGranted: Boolean = false,
    val transitionSequence: Long = 0L,
    val transitionDirection: Int = 1
)

val DefaultCarouselTracks: List<TrackItem> = listOf(
    TrackItem(
        id = "track_velvet_night",
        title = "Sinais da Madrugada",
        artist = "Marina Costa",
        album = "Fita Analógica",
        durationMs = 184_000L,
        coverResId = R.drawable.img_cover_velvet_night_1795113975295,
        synthPresetIndex = 1
    ),
    TrackItem(
        id = "track_amber_soul",
        title = "Horizonte Âmbar",
        artist = "Lucas Ribeiro",
        album = "Sessão de Estúdio",
        durationMs = 152_000L,
        coverResId = R.drawable.img_cover_amber_soul_1795113974665,
        synthPresetIndex = 0
    ),
    TrackItem(
        id = "track_luz_dourada",
        title = "Luz Dourada",
        artist = "Clara Mendes",
        album = "Retrato Acústico",
        durationMs = 166_000L,
        coverResId = R.drawable.img_artist_marina_1795113975156,
        synthPresetIndex = 2
    ),
    TrackItem(
        id = "track_brisa_noturna",
        title = "Brisa em Dó Menor",
        artist = "Mateus Silva",
        album = "Noite Aberta",
        durationMs = 174_000L,
        coverResId = R.drawable.img_artist_lucas_1795113975402,
        synthPresetIndex = 0
    )
)

fun formatTrackTime(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) / 1000L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "%d:%02d".format(minutes, seconds)
}
