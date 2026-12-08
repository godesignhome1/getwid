package com.example

import android.content.Context
import android.graphics.Bitmap
import android.widget.FrameLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.example.media.MusicStateHolder
import com.example.model.DefaultCarouselTracks
import com.example.model.PlaybackUiState
import com.example.model.TrackItem
import com.example.model.WidgetConfig
import com.example.widget.CarouselWidgetRenderer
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
    fun `three card carousel remote views inflates cleanly in both responsive layouts`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        for (layoutRes in listOf(R.layout.widget_carousel_3card, R.layout.widget_carousel_3card_tall)) {
            val remoteViews = MusicWidgetProvider.buildRemoteViews(context, layoutRes)
            val inflated = remoteViews.apply(context, FrameLayout(context))
            assertNotNull(inflated)
            assertNotNull(inflated.findViewById(R.id.widget_carousel_canvas))
            assertNotNull(inflated.findViewById(R.id.widget_card_prev))
            assertNotNull(inflated.findViewById(R.id.widget_card_next))
            assertNotNull(inflated.findViewById(R.id.widget_current_backdrop))
            assertNotNull(inflated.findViewById(R.id.widget_current_text_area))
            assertNotNull(inflated.findViewById(R.id.widget_current_title))
            assertNotNull(inflated.findViewById(R.id.widget_current_artist))
            assertNotNull(inflated.findViewById(R.id.widget_btn_play_pause))
        }

        val wideOptions = android.os.Bundle().apply {
            putInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 380)
            putInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 160)
        }
        val tallOptions = android.os.Bundle().apply {
            putInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 260)
            putInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 200)
        }
        assertEquals(R.layout.widget_carousel_3card, MusicWidgetProvider.selectResponsiveLayoutRes(wideOptions))
        assertEquals(R.layout.widget_carousel_3card_tall, MusicWidgetProvider.selectResponsiveLayoutRes(tallOptions))
    }

    @Test
    fun `missing track metadata falls back to unknown strings and default black cover`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        MusicStateHolder.clearSystemSession()
        MusicStateHolder.updateFromSystemSession(
            title = "",
            artist = "",
            album = "",
            durationMs = 120_000L,
            isPlaying = false,
            packageName = "com.example.player",
            appLabel = "Player",
            albumArt = null
        )
        val state = MusicStateHolder.playbackState.value
        assertEquals("Música Desconhecida", state.currentTrack.title)
        assertEquals("Artista Desconhecido", state.currentTrack.artist)
        assertEquals("Música Desconhecida", state.previousTrack.title)
        assertEquals("Artista Desconhecido", state.previousTrack.artist)
        assertEquals("Música Desconhecida", state.nextTrack.title)
        assertEquals("Artista Desconhecido", state.nextTrack.artist)

        val remoteViews = MusicWidgetProvider.buildRemoteViews(context)
        val inflated = remoteViews.apply(context, FrameLayout(context))
        assertNotNull(inflated)
        val titleView = inflated.findViewById<TextView>(R.id.widget_current_title)
        val artistView = inflated.findViewById<TextView>(R.id.widget_current_artist)
        assertEquals("Música Desconhecida", titleView.text.toString())
        assertEquals("Artista Desconhecido", artistView.text.toString())
    }

    @Test
    fun `next track artwork is preserved across repeated playback state ticks`() {
        MusicStateHolder.clearSystemSession()
        val artCurrent = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        val artNext = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        val queueNext = TrackItem(
            id = "qnext_spotify_1",
            title = "Próxima Faixa",
            artist = "Artista Futuro",
            coverUri = "https://example.com/next.jpg",
            coverBitmap = artNext
        )

        MusicStateHolder.updateFromSystemSession(
            title = "Faixa Atual",
            artist = "Artista Atual",
            album = "Álbum",
            durationMs = 180_000L,
            isPlaying = true,
            packageName = "com.spotify.music",
            appLabel = "Spotify",
            albumArt = artCurrent,
            queueNext = queueNext
        )

        assertEquals("Próxima Faixa", MusicStateHolder.playbackState.value.nextTrack.title)
        assertNotNull(MusicStateHolder.playbackState.value.nextTrack.coverBitmap)

        MusicStateHolder.updateFromSystemSession(
            title = "Faixa Atual",
            artist = "Artista Atual",
            album = "Álbum",
            durationMs = 180_000L,
            isPlaying = true,
            packageName = "com.spotify.music",
            appLabel = "Spotify",
            albumArt = artCurrent,
            queueNext = null
        )

        val afterTick = MusicStateHolder.playbackState.value
        assertEquals("Próxima Faixa", afterTick.nextTrack.title)
        assertNotNull(afterTick.nextTrack.coverBitmap)
    }

    @Test
    fun `carousel renders settled and forward or reverse transition frames cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val config = WidgetConfig()
        val fromState = PlaybackUiState(
            previousTrack = DefaultCarouselTracks[0],
            currentTrack = DefaultCarouselTracks[1],
            nextTrack = DefaultCarouselTracks[2],
            isPlaying = true
        )
        val toNextState = PlaybackUiState(
            previousTrack = DefaultCarouselTracks[1],
            currentTrack = DefaultCarouselTracks[2],
            nextTrack = DefaultCarouselTracks[3],
            isPlaying = true
        )

        val settled = CarouselWidgetRenderer.renderSettledCarousel(context, fromState, config)
        assertEquals(CarouselWidgetRenderer.CAROUSEL_W, settled.width)
        assertEquals(CarouselWidgetRenderer.CAROUSEL_H, settled.height)

        val forwardAssets = CarouselWidgetRenderer.prepareTransitionAssets(
            context = context,
            fromState = fromState,
            toState = toNextState,
            direction = +1,
            config = config
        )
        for (p in floatArrayOf(0f, 0.35f, 0.70f, 1f)) {
            val frame = CarouselWidgetRenderer.renderTransitionFrame(forwardAssets, +1, p)
            assertEquals(CarouselWidgetRenderer.CAROUSEL_W, frame.width)
            assertEquals(CarouselWidgetRenderer.CAROUSEL_H, frame.height)
        }

        val reverseAssets = CarouselWidgetRenderer.prepareTransitionAssets(
            context = context,
            fromState = toNextState,
            toState = fromState,
            direction = -1,
            config = config
        )
        for (p in floatArrayOf(0f, 0.35f, 0.70f, 1f)) {
            val frame = CarouselWidgetRenderer.renderTransitionFrame(reverseAssets, -1, p)
            assertEquals(CarouselWidgetRenderer.CAROUSEL_W, frame.width)
            assertEquals(CarouselWidgetRenderer.CAROUSEL_H, frame.height)
        }
    }
}
