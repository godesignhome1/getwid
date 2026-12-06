package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.BackdropPreset
import com.example.model.FrostedTone
import com.example.model.WidgetConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.widgetDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "frameplay_carousel_prefs"
)

class WidgetPreferencesRepository(private val context: Context) {

    private object Keys {
        val FROSTED_TONE = stringPreferencesKey("frosted_tone")
        val BLUR_STRENGTH = floatPreferencesKey("blur_strength")
        val CORNER_RADIUS = floatPreferencesKey("corner_radius")
        val CARD_OPACITY = floatPreferencesKey("card_opacity")
        val CUSTOM_COVER_URI = stringPreferencesKey("custom_cover_uri")
        val BACKDROP_PRESET = stringPreferencesKey("backdrop_preset")
        val HAS_SHOWN_NOTIF_PROMPT = booleanPreferencesKey("has_shown_notif_prompt")
    }

    val widgetConfigFlow: Flow<WidgetConfig> = context.widgetDataStore.data.map { prefs ->
        WidgetConfig(
            frostedTone = prefs[Keys.FROSTED_TONE]?.let {
                runCatching { FrostedTone.valueOf(it) }.getOrNull()
            } ?: FrostedTone.FROSTED_TRANSLUCENT,
            blurStrength = prefs[Keys.BLUR_STRENGTH] ?: 0.72f,
            cornerRadiusDp = prefs[Keys.CORNER_RADIUS] ?: 22f,
            cardOpacity = (prefs[Keys.CARD_OPACITY] ?: 0.62f).coerceIn(0.32f, 0.86f),
            customCoverUri = prefs[Keys.CUSTOM_COVER_URI]?.takeIf { it.isNotBlank() },
            backdropPreset = prefs[Keys.BACKDROP_PRESET]?.let {
                runCatching { BackdropPreset.valueOf(it) }.getOrNull()
            } ?: BackdropPreset.CRIMSON_GOLD
        )
    }

    val hasShownNotificationPromptFlow: Flow<Boolean> = context.widgetDataStore.data.map { prefs ->
        prefs[Keys.HAS_SHOWN_NOTIF_PROMPT] ?: false
    }

    suspend fun saveConfig(config: WidgetConfig) {
        context.widgetDataStore.edit { prefs ->
            prefs[Keys.FROSTED_TONE] = config.frostedTone.name
            prefs[Keys.BLUR_STRENGTH] = config.blurStrength
            prefs[Keys.CORNER_RADIUS] = config.cornerRadiusDp
            prefs[Keys.CARD_OPACITY] = config.cardOpacity
            if (config.customCoverUri != null) {
                prefs[Keys.CUSTOM_COVER_URI] = config.customCoverUri
            } else {
                prefs.remove(Keys.CUSTOM_COVER_URI)
            }
            prefs[Keys.BACKDROP_PRESET] = config.backdropPreset.name
        }
    }

    suspend fun markNotificationPromptShown() {
        context.widgetDataStore.edit { prefs ->
            prefs[Keys.HAS_SHOWN_NOTIF_PROMPT] = true
        }
    }
}
