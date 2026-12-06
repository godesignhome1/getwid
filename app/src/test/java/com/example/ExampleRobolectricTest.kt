package com.example

import android.content.Context
import android.widget.FrameLayout
import androidx.test.core.app.ApplicationProvider
import com.example.widget.MusicWidgetProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("FramePlay", appName)
    }

    @Test
    fun `three card carousel remote views inflates cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val remoteViews = MusicWidgetProvider.buildRemoteViews(context)
        val inflated = remoteViews.apply(context, FrameLayout(context))
        assertNotNull(inflated)
        assertNotNull(inflated.findViewById(R.id.widget_card_prev))
        assertNotNull(inflated.findViewById(R.id.widget_card_next))
        assertNotNull(inflated.findViewById(R.id.widget_current_backdrop))
        assertNotNull(inflated.findViewById(R.id.widget_current_text_area))
        assertNotNull(inflated.findViewById(R.id.widget_current_title))
        assertNotNull(inflated.findViewById(R.id.widget_current_artist))
        assertNotNull(inflated.findViewById(R.id.widget_btn_play_pause))
    }

    @Test
    fun `missing track metadata falls back to unknown strings and default black cover`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        com.example.media.MusicStateHolder.updateFromSystemSession(
            title = "",
            artist = "",
            album = "",
            durationMs = 120_000L,
            isPlaying = false,
            packageName = "com.example.player",
            appLabel = "Player",
            albumArt = null
        )
        val state = com.example.media.MusicStateHolder.playbackState.value
        assertEquals("Música Desconhecida", state.currentTrack.title)
        assertEquals("Artista Desconhecido", state.currentTrack.artist)
        assertEquals("Música Desconhecida", state.previousTrack.title)
        assertEquals("Artista Desconhecido", state.previousTrack.artist)
        assertEquals("Música Desconhecida", state.nextTrack.title)
        assertEquals("Artista Desconhecido", state.nextTrack.artist)

        val remoteViews = MusicWidgetProvider.buildRemoteViews(context)
        val inflated = remoteViews.apply(context, FrameLayout(context))
        assertNotNull(inflated)
        val titleView = inflated.findViewById<android.widget.TextView>(R.id.widget_current_title)
        val artistView = inflated.findViewById<android.widget.TextView>(R.id.widget_current_artist)
        assertEquals("Música Desconhecida", titleView.text.toString())
        assertEquals("Artista Desconhecido", artistView.text.toString())
    }
}
