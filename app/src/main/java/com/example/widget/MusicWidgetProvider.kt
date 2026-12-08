package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.widget.RemoteViews
import com.example.R
import com.example.media.MusicStateHolder
import com.example.model.DEFAULT_UNKNOWN_ARTIST
import com.example.model.DEFAULT_UNKNOWN_TITLE
import com.example.model.PlaybackUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MusicWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        MusicStateHolder.ensureInitialized(context)
        for (appWidgetId in appWidgetIds) {
            updateSingleWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle?
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        MusicStateHolder.ensureInitialized(context)
        updateSingleWidget(context, appWidgetManager, appWidgetId)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        MusicStateHolder.ensureInitialized(context)
        when (intent.action) {
            ACTION_PLAY_PAUSE -> MusicStateHolder.togglePlayPause(context)
            ACTION_NEXT -> {
                val pendingResult = goAsync()
                var animated = false
                MusicStateHolder.skipToNext(context) { fromState, toState, direction ->
                    animated = true
                    animateCarouselTransition(context, fromState, toState, direction) {
                        runCatching { pendingResult.finish() }
                    }
                }
                if (!animated) {
                    runCatching { pendingResult.finish() }
                }
            }
            ACTION_PREV -> {
                val pendingResult = goAsync()
                var animated = false
                MusicStateHolder.skipToPrevious(context) { fromState, toState, direction ->
                    animated = true
                    animateCarouselTransition(context, fromState, toState, direction) {
                        runCatching { pendingResult.finish() }
                    }
                }
                if (!animated) {
                    runCatching { pendingResult.finish() }
                }
            }
            ACTION_OPEN_PLAYER -> MusicStateHolder.openActivePlayer(context)
        }
    }

    companion object {
        const val ACTION_PLAY_PAUSE = "com.example.widget.ACTION_PLAY_PAUSE"
        const val ACTION_NEXT = "com.example.widget.ACTION_NEXT"
        const val ACTION_PREV = "com.example.widget.ACTION_PREV"
        const val ACTION_OPEN_PLAYER = "com.example.widget.ACTION_OPEN_PLAYER"

        private val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        private var activeTransitionJob: Job? = null

        private val ANIMATION_STEPS = floatArrayOf(0.16f, 0.36f, 0.58f, 0.80f, 0.94f, 1.0f)
        private const val FRAME_INTERVAL_MS = 42L

        fun updateAllWidgets(context: Context) {
            activeTransitionJob?.cancel()
            val appCtx = context.applicationContext
            val manager = AppWidgetManager.getInstance(appCtx)
            val component = ComponentName(appCtx, MusicWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return
            val views = buildRemoteViews(appCtx)
            for (id in ids) {
                manager.updateAppWidget(id, views)
            }
        }

        /**
         * Plays a smooth 6-frame horizontal carousel frame-swap animation directly on the Home Screen
         * widget (both forward when Next is tapped and reverse when Previous is tapped).
         * Renders pre-built card bitmaps onto a single proportional canvas per frame so the animation
         * runs reliably across every Android launcher, including Samsung One UI.
         */
        fun animateCarouselTransition(
            context: Context,
            fromState: PlaybackUiState,
            toState: PlaybackUiState,
            direction: Int,
            onFinished: (() -> Unit)? = null
        ) {
            activeTransitionJob?.cancel()
            val appCtx = context.applicationContext
            val manager = AppWidgetManager.getInstance(appCtx)
            val component = ComponentName(appCtx, MusicWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) {
                onFinished?.invoke()
                return
            }

            val config = MusicStateHolder.widgetConfig.value
            activeTransitionJob = widgetScope.launch {
                try {
                    val assets = CarouselWidgetRenderer.prepareTransitionAssets(
                        context = appCtx,
                        fromState = fromState,
                        toState = toState,
                        direction = direction,
                        config = config
                    )

                    ANIMATION_STEPS.forEachIndexed { index, progress ->
                        val frameBitmap = CarouselWidgetRenderer.renderTransitionFrame(
                            assets = assets,
                            direction = direction,
                            progress = progress
                        )
                        val frameViews = buildRemoteViewsWithBitmap(appCtx, toState, frameBitmap)
                        for (id in ids) {
                            manager.updateAppWidget(id, frameViews)
                        }
                        if (index < ANIMATION_STEPS.lastIndex) {
                            delay(FRAME_INTERVAL_MS)
                        }
                    }
                } finally {
                    onFinished?.invoke()
                }
            }
        }

        fun requestPinWidget(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
            val manager = AppWidgetManager.getInstance(context)
            if (!manager.isRequestPinAppWidgetSupported) return false
            val provider = ComponentName(context, MusicWidgetProvider::class.java)
            val extras = Bundle().apply {
                putParcelable(AppWidgetManager.EXTRA_APPWIDGET_PREVIEW, buildRemoteViews(context))
            }
            return runCatching {
                manager.requestPinAppWidget(provider, extras, null)
            }.getOrDefault(false)
        }

        private fun updateSingleWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            appWidgetManager.updateAppWidget(appWidgetId, buildRemoteViews(context))
        }

        fun buildRemoteViews(context: Context): RemoteViews {
            val state = MusicStateHolder.playbackState.value
            val config = MusicStateHolder.widgetConfig.value
            val carouselBitmap = CarouselWidgetRenderer.renderSettledCarousel(
                context = context,
                state = state,
                config = config
            )
            return buildRemoteViewsWithBitmap(context, state, carouselBitmap)
        }

        private fun buildRemoteViewsWithBitmap(
            context: Context,
            state: PlaybackUiState,
            carouselBitmap: Bitmap
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_carousel_3card)

            views.setImageViewBitmap(R.id.widget_carousel_canvas, carouselBitmap)

            // Keep accessible title & artist strings updated for TalkBack & verification
            views.setTextViewText(
                R.id.widget_current_title,
                state.currentTrack.title.ifBlank { DEFAULT_UNKNOWN_TITLE }
            )
            views.setTextViewText(
                R.id.widget_current_artist,
                state.currentTrack.artist.ifBlank { DEFAULT_UNKNOWN_ARTIST }
            )

            // Interactive PendingIntents on all 3 carousel zones + Play/Pause target
            views.setOnClickPendingIntent(
                R.id.widget_card_prev,
                actionPendingIntent(context, ACTION_PREV, 201)
            )
            views.setOnClickPendingIntent(
                R.id.widget_card_next,
                actionPendingIntent(context, ACTION_NEXT, 202)
            )
            views.setOnClickPendingIntent(
                R.id.widget_current_backdrop,
                actionPendingIntent(context, ACTION_OPEN_PLAYER, 203)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_play_pause,
                actionPendingIntent(context, ACTION_PLAY_PAUSE, 204)
            )
            views.setOnClickPendingIntent(
                R.id.widget_current_text_area,
                actionPendingIntent(context, ACTION_OPEN_PLAYER, 205)
            )

            return views
        }

        private fun actionPendingIntent(
            context: Context,
            action: String,
            requestCode: Int
        ): PendingIntent {
            val intent = Intent(context, MusicWidgetProvider::class.java).apply {
                this.action = action
            }
            return PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}
