package com.example

import android.content.Context
import android.graphics.Bitmap
import android.widget.FrameLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.example.data.LastSessionStore
import com.example.media.MusicStateHolder
import com.example.model.DEFAULT_UNKNOWN_ARTIST
import com.example.model.DEFAULT_UNKNOWN_TITLE
import com.example.model.MediaSource
import com.example.model.PlaybackUiState
import com.example.model.TrackItem
import com.example.model.WidgetConfig
import com.example.model.defaultUnknownTrack
import com.example.widget.CarouselWidgetRenderer
import com.example.widget.MusicWidgetProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
    fun `initial default state uses unknown placeholders with no fake artists`() {
        val initial = PlaybackUiState()
        assertEquals(MediaSource.IDLE, initial.source)
        assertEquals(0, initial.tracks.size)
        assertEquals(DEFAULT_UNKNOWN_TITLE, initial.currentTrack.title)
        assertEquals(DEFAULT_UNKNOWN_ARTIST, initial.currentTrack.artist)
        assertNull(initial.currentTrack.coverResId)
        assertEquals(DEFAULT_UNKNOWN_TITLE, initial.previousTrack.title)
        assertEquals(DEFAULT_UNKNOWN_ARTIST, initial.previousTrack.artist)
        assertNull(initial.previousTrack.coverResId)
        assertEquals(DEFAULT_UNKNOWN_TITLE, initial.nextTrack.title)
        assertEquals(DEFAULT_UNKNOWN_ARTIST, initial.nextTrack.artist)
        assertNull(initial.nextTrack.coverResId)
    }

    @Test
    fun `three card carousel remote views inflates cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val remoteViews = MusicWidgetProvider.buildRemoteViews(context)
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

    @Test
    fun `marking system session inactive preserves real tracks and artwork`() {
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

        // Simulate player being finalized / session destroyed
        MusicStateHolder.markSystemSessionInactive()

        val afterClose = MusicStateHolder.playbackState.value
        assertEquals(MediaSource.SYSTEM_SESSION, afterClose.source)
        assertFalse(afterClose.isPlaying)
        assertEquals("Faixa Atual", afterClose.currentTrack.title)
        assertEquals("Artista Atual", afterClose.currentTrack.artist)
        assertNotNull(afterClose.currentTrack.coverBitmap)
        assertEquals("Próxima Faixa", afterClose.nextTrack.title)
        assertNotNull(afterClose.nextTrack.coverBitmap)
        assertEquals("com.spotify.music", afterClose.activePackageName)
    }

    @Test
    fun `last session store persists and restores tracks and covers`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = LastSessionStore(context)
        store.clear()

        val coverBmp = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888)
        val current = TrackItem(id = "c1", title = "Minha Música", artist = "Meu Artista", coverBitmap = coverBmp)
        val prev = TrackItem(id = "p1", title = "Anterior", artist = "Artista 1", coverBitmap = coverBmp)
        val next = TrackItem(id = "n1", title = "Seguinte", artist = "Artista 2", coverBitmap = coverBmp)

        store.saveSession(current, prev, next, "com.spotify.music", "Spotify")
        val restored = store.loadSession()
        assertNotNull(restored)
        assertEquals("Minha Música", restored!!.currentTrack.title)
        assertEquals("Anterior", restored.previousTrack.title)
        assertEquals("Seguinte", restored.nextTrack.title)
        assertEquals("com.spotify.music", restored.packageName)
        assertNotNull(restored.currentTrack.coverBitmap)
        assertNotNull(restored.nextTrack.coverBitmap)
    }

    @Test
    fun `carousel renders settled and forward or reverse transition frames cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val config = WidgetConfig()
        val fromState = PlaybackUiState(
            previousTrack = defaultUnknownTrack("p0"),
            currentTrack = defaultUnknownTrack("c0"),
            nextTrack = defaultUnknownTrack("n0"),
            isPlaying = false
        )
        val toNextState = PlaybackUiState(
            previousTrack = defaultUnknownTrack("c0"),
            currentTrack = defaultUnknownTrack("n0"),
            nextTrack = defaultUnknownTrack("n1"),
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
    }
}
