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
        val remoteViews = MusicWidgetProvider.buildRemoteViews(
            context = context,
            forward = true,
            slot = 0,
            animateFlip = false
        )
        val inflated = remoteViews.apply(context, FrameLayout(context))
        assertNotNull(inflated)
        assertNotNull(inflated.findViewById(R.id.widget_side_cards_row))
        assertNotNull(inflated.findViewById(R.id.flipper_prev_fwd))
        assertNotNull(inflated.findViewById(R.id.flipper_current_fwd))
        assertNotNull(inflated.findViewById(R.id.flipper_next_fwd))
        assertNotNull(inflated.findViewById(R.id.flipper_prev_rev))
        assertNotNull(inflated.findViewById(R.id.flipper_current_rev))
        assertNotNull(inflated.findViewById(R.id.flipper_next_rev))
        assertNotNull(inflated.findViewById(R.id.widget_cur_fwd_title_a))

        // Verify forward cascade flip to slot 1 applies cleanly
        val fwdFlip = MusicWidgetProvider.buildRemoteViews(
            context = context,
            forward = true,
            slot = 1,
            animateFlip = true
        )
        fwdFlip.reapply(context, inflated)
        assertNotNull(inflated.findViewById(R.id.widget_cur_fwd_title_b))

        // Verify reverse cascade flip (Previous track) applies cleanly
        val revFlip = MusicWidgetProvider.buildRemoteViews(
            context = context,
            forward = false,
            slot = 1,
            animateFlip = true
        )
        revFlip.reapply(context, inflated)
        assertNotNull(inflated.findViewById(R.id.widget_cur_rev_title_b))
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

        val remoteViews = MusicWidgetProvider.buildRemoteViews(
            context = context,
            forward = true,
            slot = 0,
            animateFlip = false
        )
        val inflated = remoteViews.apply(context, FrameLayout(context))
        assertNotNull(inflated)
        val titleView = inflated.findViewById<android.widget.TextView>(R.id.widget_cur_fwd_title_a)
        val artistView = inflated.findViewById<android.widget.TextView>(R.id.widget_cur_fwd_artist_a)
        assertEquals("Música Desconhecida", titleView.text.toString())
        assertEquals("Artista Desconhecido", artistView.text.toString())
    }

    @Test
    fun `center and side bitmaps preserve exact 1to1 artwork geometry and next track history`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val config = com.example.model.WidgetConfig()
        val track = com.example.model.DefaultCarouselTracks[1]
        val centerBmp = com.example.widget.CarouselWidgetRenderer.renderCenterCardBackdrop(context, track, config)
        val sideBmp = com.example.widget.CarouselWidgetRenderer.renderSideFlatCard(context, track, config)
        assertEquals(com.example.widget.CarouselWidgetRenderer.CENTER_W, centerBmp.width)
        assertEquals(com.example.widget.CarouselWidgetRenderer.CENTER_H, centerBmp.height)
        assertEquals(com.example.widget.CarouselWidgetRenderer.SIDE_W, sideBmp.width)
        assertEquals(com.example.widget.CarouselWidgetRenderer.SIDE_H, sideBmp.height)

        // Simulate A -> B -> back to A: Song B must appear as nextTrack with its artwork preserved
        val artA = android.graphics.Bitmap.createBitmap(64, 64, android.graphics.Bitmap.Config.ARGB_8888)
        val artB = android.graphics.Bitmap.createBitmap(64, 64, android.graphics.Bitmap.Config.ARGB_8888)
        com.example.media.MusicStateHolder.updateFromSystemSession(
            title = "Faixa A", artist = "Artista A", album = "", durationMs = 120_000L,
            isPlaying = true, packageName = "com.spotify.music", appLabel = "Spotify", albumArt = artA
        )
        com.example.media.MusicStateHolder.updateFromSystemSession(
            title = "Faixa B", artist = "Artista B", album = "", durationMs = 120_000L,
            isPlaying = true, packageName = "com.spotify.music", appLabel = "Spotify", albumArt = artB
        )
        assertEquals("Faixa A", com.example.media.MusicStateHolder.playbackState.value.previousTrack.title)
        assertEquals(1, com.example.media.MusicStateHolder.playbackState.value.transitionDirection)

        com.example.media.MusicStateHolder.updateFromSystemSession(
            title = "Faixa A", artist = "Artista A", album = "", durationMs = 120_000L,
            isPlaying = true, packageName = "com.spotify.music", appLabel = "Spotify", albumArt = artA
        )
        val backState = com.example.media.MusicStateHolder.playbackState.value
        assertEquals("Faixa B", backState.nextTrack.title)
        assertNotNull(backState.nextTrack.coverBitmap)
        assertEquals(-1, backState.transitionDirection)
    }
}
