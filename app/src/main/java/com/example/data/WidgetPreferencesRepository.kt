package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.BackdropPreset
import com.example.model.FrameStyle
import com.example.model.WidgetConfig
import com.example.model.WidgetLayoutStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.widgetDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "frameplay_widget_prefs"
)

class WidgetPreferencesRepository(private val context: Context) {

    private object Keys {
        val LAYOUT_STYLE = stringPreferencesKey("layout_style")
        val FRAME_STYLE = stringPreferencesKey("frame_style")
        val CORNER_RADIUS = floatPreferencesKey("corner_radius")
        val GLASS_OPACITY = floatPreferencesKey("glass_opacity")
        val SHOW_ARTIST_AVATAR = booleanPreferencesKey("show_artist_avatar")
        val SHOW_SHARE_BUTTON = booleanPreferencesKey("show_share_button")
        val SHOW_FAVORITE_BUTTON = booleanPreferencesKey("show_favorite_button")
        val SHOW_REMAINING_TIME = booleanPreferencesKey("show_remaining_time")
        val SHOW_TRACK_TITLE_FIRST = booleanPreferencesKey("show_track_title_first")
        val CUSTOM_COVER_URI = stringPreferencesKey("custom_cover_uri")
        val CUSTOM_ARTIST_URI = stringPreferencesKey("custom_artist_uri")
        val BACKDROP_PRESET = stringPreferencesKey("backdrop_preset")
        val FAVORITE_IDS = stringSetPreferencesKey("favorite_ids")
        val HAS_SHOWN_NOTIF_PROMPT = booleanPreferencesKey("has_shown_notif_prompt")
    }

    val widgetConfigFlow: Flow<WidgetConfig> = context.widgetDataStore.data.map { prefs ->
        WidgetConfig(
            layoutStyle = prefs[Keys.LAYOUT_STYLE]?.let {
                runCatching { WidgetLayoutStyle.valueOf(it) }.getOrNull()
            } ?: WidgetLayoutStyle.IMMERSIVE_2X1,
            frameStyle = prefs[Keys.FRAME_STYLE]?.let {
                runCatching { FrameStyle.valueOf(it) }.getOrNull()
            } ?: FrameStyle.SMOKED_DARK,
            cornerRadiusDp = prefs[Keys.CORNER_RADIUS] ?: 28f,
            glassOpacity = prefs[Keys.GLASS_OPACITY] ?: 0.58f,
            showArtistAvatar = prefs[Keys.SHOW_ARTIST_AVATAR] ?: true,
            showShareButton = prefs[Keys.SHOW_SHARE_BUTTON] ?: true,
            showFavoriteButton = prefs[Keys.SHOW_FAVORITE_BUTTON] ?: true,
            showRemainingTime = prefs[Keys.SHOW_REMAINING_TIME] ?: true,
            showTrackTitleFirst = prefs[Keys.SHOW_TRACK_TITLE_FIRST] ?: false,
            customCoverUri = prefs[Keys.CUSTOM_COVER_URI]?.takeIf { it.isNotBlank() },
            customArtistUri = prefs[Keys.CUSTOM_ARTIST_URI]?.takeIf { it.isNotBlank() },
            backdropPreset = prefs[Keys.BACKDROP_PRESET]?.let {
                runCatching { BackdropPreset.valueOf(it) }.getOrNull()
            } ?: BackdropPreset.AMBER_DUSK
        )
    }

    val favoriteIdsFlow: Flow<Set<String>> = context.widgetDataStore.data.map { prefs ->
        prefs[Keys.FAVORITE_IDS] ?: setOf("preview_amber_soul")
    }

    val hasShownNotificationPromptFlow: Flow<Boolean> = context.widgetDataStore.data.map { prefs ->
        prefs[Keys.HAS_SHOWN_NOTIF_PROMPT] ?: false
    }

    suspend fun saveConfig(config: WidgetConfig) {
        context.widgetDataStore.edit { prefs ->
            prefs[Keys.LAYOUT_STYLE] = config.layoutStyle.name
            prefs[Keys.FRAME_STYLE] = config.frameStyle.name
            prefs[Keys.CORNER_RADIUS] = config.cornerRadiusDp
            prefs[Keys.GLASS_OPACITY] = config.glassOpacity
            prefs[Keys.SHOW_ARTIST_AVATAR] = config.showArtistAvatar
            prefs[Keys.SHOW_SHARE_BUTTON] = config.showShareButton
            prefs[Keys.SHOW_FAVORITE_BUTTON] = config.showFavoriteButton
            prefs[Keys.SHOW_REMAINING_TIME] = config.showRemainingTime
            prefs[Keys.SHOW_TRACK_TITLE_FIRST] = config.showTrackTitleFirst
            if (config.customCoverUri != null) {
                prefs[Keys.CUSTOM_COVER_URI] = config.customCoverUri
            } else {
                prefs.remove(Keys.CUSTOM_COVER_URI)
            }
            if (config.customArtistUri != null) {
                prefs[Keys.CUSTOM_ARTIST_URI] = config.customArtistUri
            } else {
                prefs.remove(Keys.CUSTOM_ARTIST_URI)
            }
            prefs[Keys.BACKDROP_PRESET] = config.backdropPreset.name
        }
    }

    suspend fun saveFavorites(ids: Set<String>) {
        context.widgetDataStore.edit { prefs ->
            prefs[Keys.FAVORITE_IDS] = ids
        }
    }

    suspend fun markNotificationPromptShown() {
        context.widgetDataStore.edit { prefs ->
            prefs[Keys.HAS_SHOWN_NOTIF_PROMPT] = true
        }
    }
}
