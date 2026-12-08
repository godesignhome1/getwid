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
import com.example.model.MediaSource
import com.example.model.PlaybackUiState
import com.example.model.TrackItem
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
        updateSingleWidget(context, appWidgetManager, appWidgetId, newOptions)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        MusicStateHolder.ensureInitialized(context)
        when (intent.action) {
            ACTION_PLAY_PAUSE -> MusicStateHolder.togglePlayPause(context)
            ACTION_NEXT -> handleDirectionalSkip(context, direction = +1)
            ACTION_PREV -> handleDirectionalSkip(context, direction = -1)
            ACTION_OPEN_PLAYER -> MusicStateHolder.openActivePlayer(context)
        }
    }

    private fun handleDirectionalSkip(context: Context, direction: Int) {
        val pendingResult = goAsync()
        val beforeState = MusicStateHolder.playbackState.value
        var startedAnimation = false

        if (beforeState.source == MediaSource.SYSTEM_SESSION) {
            // Immediately glide the carousel on tap (while sending skip command to the external player)
            // so the user sees crisp, instant carousel motion on every Android launcher!
            val optimisticTo = if (direction >= 0) {
                beforeState.copy(
                    previousTrack = beforeState.currentTrack,
                    currentTrack = beforeState.nextTrack,
                    nextTrack = TrackItem(
                        id = "incoming_next",
                        title = DEFAULT_UNKNOWN_TITLE,
                        artist = DEFAULT_UNKNOWN_ARTIST
                    )
                )
            } else {
                beforeState.copy(
                    nextTrack = beforeState.currentTrack,
                    currentTrack = beforeState.previousTrack,
                    previousTrack = TrackItem(
                        id = "incoming_prev",
                        title = DEFAULT_UNKNOWN_TITLE,
                        artist = DEFAULT_UNKNOWN_ARTIST
                    )
                )
            }
            startedAnimation = true
            lastTapTransitionTimestampMs = System.currentTimeMillis()
            if (direction >= 0) {
                MusicStateHolder.skipToNext(context)
            } else {
                MusicStateHolder.skipToPrevious(context)
            }
            animateCarouselTransition(context, beforeState, optimisticTo, direction) {
                runCatching { pendingResult.finish() }
            }
        } else {
            val callback: (PlaybackUiState, PlaybackUiState, Int) -> Unit = { fromState, toState, dir ->
                startedAnimation = true
                animateCarouselTransition(context, fromState, toState, dir) {
                    runCatching { pendingResult.finish() }
                }
            }
            if (direction >= 0) {
                MusicStateHolder.skipToNext(context, callback)
            } else {
                MusicStateHolder.skipToPrevious(context, callback)
            }
        }

        if (!startedAnimation) {
            runCatching { pendingResult.finish() }
        }
    }

    companion object {
        const val ACTION_PLAY_PAUSE = "com.example.widget.ACTION_PLAY_PAUSE"
        const val ACTION_NEXT = "com.example.widget.ACTION_NEXT"
        const val ACTION_PREV = "com.example.widget.ACTION_PREV"
        const val ACTION_OPEN_PLAYER = "com.example.widget.ACTION_OPEN_PLAYER"

        private val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        private var activeTransitionJob: Job? = null

        @Volatile
        private var isTransitionAnimating: Boolean = false

        @Volatile
        private var pendingPostTransitionRefresh: Boolean = false

        @Volatile
        private var lastTapTransitionTimestampMs: Long = 0L

        // 4 launcher-friendly frames spaced 90ms apart (~270ms total) so Android AppWidgetHostView
        // paints every frame cleanly instead of coalescing rapid IPC updates
        private val ANIMATION_STEPS = floatArrayOf(0.28f, 0.58f, 0.84f, 1.0f)
        private const val FRAME_INTERVAL_MS = 90L

        fun updateAllWidgets(context: Context) {
            if (isTransitionAnimating) {
                // Never interrupt a running carousel frame-swap animation due to rapid MediaSession ticks!
                pendingPostTransitionRefresh = true
                return
            }
            val appCtx = context.applicationContext
            val manager = AppWidgetManager.getInstance(appCtx)
            val component = ComponentName(appCtx, MusicWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return

            val state = MusicStateHolder.playbackState.value
            val config = MusicStateHolder.widgetConfig.value
            val carouselBitmap = CarouselWidgetRenderer.renderSettledCarousel(appCtx, state, config)

            for (id in ids) {
                val layoutRes = selectResponsiveLayoutRes(manager.getAppWidgetOptions(id))
                val views = buildRemoteViewsWithBitmap(appCtx, state, carouselBitmap, layoutRes)
                manager.updateAppWidget(id, views)
            }
        }

        /**
         * Plays a smooth 4-frame horizontal carousel frame-swap animation across all widget instances
         * without being cancelled by rapid MediaSession metadata/playback bursts.
         */
        fun animateCarouselTransition(
            context: Context,
            fromState: PlaybackUiState,
            toState: PlaybackUiState,
            direction: Int,
            fromExternalEvent: Boolean = false,
            onFinished: (() -> Unit)? = null
        ) {
            // Skip duplicate transition if a widget tap just launched the optimistic glide < 800ms ago
            if (fromExternalEvent && System.currentTimeMillis() - lastTapTransitionTimestampMs < 800L) {
                pendingPostTransitionRefresh = true
                if (!isTransitionAnimating) {
                    updateAllWidgets(context)
                }
                onFinished?.invoke()
                return
            }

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
            isTransitionAnimating = true
            pendingPostTransitionRefresh = false

            activeTransitionJob = widgetScope.launch {
                try {
                    val assets = CarouselWidgetRenderer.prepareTransitionAssets(
                        context = appCtx,
                        fromState = fromState,
                        toState = toState,
                        direction = direction,
                        config = config
                    )

                    val layoutsById = ids.associateWith { id ->
                        selectResponsiveLayoutRes(manager.getAppWidgetOptions(id))
                    }

                    ANIMATION_STEPS.forEachIndexed { index, progress ->
                        val frameBitmap = CarouselWidgetRenderer.renderTransitionFrame(
                            assets = assets,
                            direction = direction,
                            progress = progress
                        )
                        for (id in ids) {
                            val layoutRes = layoutsById[id] ?: R.layout.widget_carousel_3card
                            val frameViews = buildRemoteViewsWithBitmap(appCtx, toState, frameBitmap, layoutRes)
                            manager.updateAppWidget(id, frameViews)
                        }
                        if (index < ANIMATION_STEPS.lastIndex) {
                            delay(FRAME_INTERVAL_MS)
                        }
                    }
                } finally {
                    isTransitionAnimating = false
                    if (pendingPostTransitionRefresh) {
                        pendingPostTransitionRefresh = false
                        updateAllWidgets(appCtx)
                    }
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
            appWidgetId: Int,
            optionsOverride: Bundle? = null
        ) {
            val options = optionsOverride ?: appWidgetManager.getAppWidgetOptions(appWidgetId)
            val layoutRes = selectResponsiveLayoutRes(options)
            appWidgetManager.updateAppWidget(appWidgetId, buildRemoteViews(context, layoutRes))
        }

        /**
         * Selects the responsive layout (height-fit vs width-fit) based on the widget's real
         * dimensions on any Android phone, foldable, or tablet so artwork stays 1:1 and touch
         * targets stay pixel-aligned over the Play/Pause button and side cards.
         */
        fun selectResponsiveLayoutRes(options: Bundle?): Int {
            if (options == null) return R.layout.widget_carousel_3card
            val minWidthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
            val maxHeightDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
            if (minWidthDp <= 0 || maxHeightDp <= 0) {
                return R.layout.widget_carousel_3card
            }
            val widgetAspect = minWidthDp.toFloat() / maxHeightDp.toFloat()
            return if (widgetAspect >= CarouselWidgetRenderer.CAROUSEL_ASPECT) {
                R.layout.widget_carousel_3card
            } else {
                R.layout.widget_carousel_3card_tall
            }
        }

        fun buildRemoteViews(
            context: Context,
            layoutRes: Int = R.layout.widget_carousel_3card
        ): RemoteViews {
            val state = MusicStateHolder.playbackState.value
            val config = MusicStateHolder.widgetConfig.value
            val carouselBitmap = CarouselWidgetRenderer.renderSettledCarousel(
                context = context,
                state = state,
                config = config
            )
            return buildRemoteViewsWithBitmap(context, state, carouselBitmap, layoutRes)
        }

        private fun buildRemoteViewsWithBitmap(
            context: Context,
            state: PlaybackUiState,
            carouselBitmap: Bitmap,
            layoutRes: Int
        ): RemoteViews {
            val views = RemoteViews(context.packageName, layoutRes)

            views.setImageViewBitmap(R.id.widget_carousel_canvas, carouselBitmap)

            views.setTextViewText(
                R.id.widget_current_title,
                state.currentTrack.title.ifBlank { DEFAULT_UNKNOWN_TITLE }
            )
            views.setTextViewText(
                R.id.widget_current_artist,
                state.currentTrack.artist.ifBlank { DEFAULT_UNKNOWN_ARTIST }
            )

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
