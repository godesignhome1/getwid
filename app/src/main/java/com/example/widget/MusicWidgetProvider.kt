package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.RemoteViews
import com.example.R
import com.example.media.MusicStateHolder
import com.example.model.DEFAULT_UNKNOWN_ARTIST
import com.example.model.DEFAULT_UNKNOWN_TITLE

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
            ACTION_NEXT -> MusicStateHolder.skipToNext(context)
            ACTION_PREV -> MusicStateHolder.skipToPrevious(context)
            ACTION_OPEN_PLAYER -> MusicStateHolder.openActivePlayer(context)
        }
    }

    companion object {
        const val ACTION_PLAY_PAUSE = "com.example.widget.ACTION_PLAY_PAUSE"
        const val ACTION_NEXT = "com.example.widget.ACTION_NEXT"
        const val ACTION_PREV = "com.example.widget.ACTION_PREV"
        const val ACTION_OPEN_PLAYER = "com.example.widget.ACTION_OPEN_PLAYER"

        private val mainHandler = Handler(Looper.getMainLooper())
        private val pendingCascadeCallbacks = mutableListOf<Runnable>()

        fun updateAllWidgets(context: Context) {
            cancelPendingCascade()
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, MusicWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return
            val views = buildRemoteViews(context)
            for (id in ids) {
                manager.updateAppWidget(id, views)
            }
        }

        /**
         * Updates the 3 cards on the Home Screen widget in a staggered 3-step cascade wave
         * (0ms -> 85ms -> 170ms) flowing in the direction of the track change using
         * AppWidgetManager.partiallyUpdateAppWidget (100% safe across all Android launchers).
         */
        fun updateAllWidgetsCascade(context: Context, direction: Int) {
            cancelPendingCascade()
            val appCtx = context.applicationContext
            val manager = AppWidgetManager.getInstance(appCtx)
            val component = ComponentName(appCtx, MusicWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return

            val state = MusicStateHolder.playbackState.value
            val config = MusicStateHolder.widgetConfig.value

            val prevBitmap = CarouselWidgetRenderer.renderSideFlatCard(
                context = appCtx,
                track = state.previousTrack,
                config = config
            )
            val centerBitmap = CarouselWidgetRenderer.renderCenterCardBackdrop(
                context = appCtx,
                track = state.currentTrack,
                config = config
            )
            val nextBitmap = CarouselWidgetRenderer.renderSideFlatCard(
                context = appCtx,
                track = state.nextTrack,
                config = config
            )

            val prevViews = RemoteViews(appCtx.packageName, R.layout.widget_carousel_3card).apply {
                setImageViewBitmap(R.id.widget_card_prev, prevBitmap)
                setOnClickPendingIntent(R.id.widget_card_prev, actionPendingIntent(appCtx, ACTION_PREV, 201))
            }
            val centerViews = RemoteViews(appCtx.packageName, R.layout.widget_carousel_3card).apply {
                setImageViewBitmap(R.id.widget_current_backdrop, centerBitmap)
                setTextViewText(
                    R.id.widget_current_title,
                    state.currentTrack.title.ifBlank { DEFAULT_UNKNOWN_TITLE }
                )
                setTextViewText(
                    R.id.widget_current_artist,
                    state.currentTrack.artist.ifBlank { DEFAULT_UNKNOWN_ARTIST }
                )
                setImageViewResource(
                    R.id.widget_btn_play_pause,
                    if (state.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
                )
                setOnClickPendingIntent(R.id.widget_current_backdrop, actionPendingIntent(appCtx, ACTION_OPEN_PLAYER, 203))
                setOnClickPendingIntent(R.id.widget_btn_play_pause, actionPendingIntent(appCtx, ACTION_PLAY_PAUSE, 204))
                setOnClickPendingIntent(R.id.widget_current_text_area, actionPendingIntent(appCtx, ACTION_OPEN_PLAYER, 205))
            }
            val nextViews = RemoteViews(appCtx.packageName, R.layout.widget_carousel_3card).apply {
                setImageViewBitmap(R.id.widget_card_next, nextBitmap)
                setOnClickPendingIntent(R.id.widget_card_next, actionPendingIntent(appCtx, ACTION_NEXT, 202))
            }

            // Direction >= 0 (next): Right -> Center -> Left; Direction < 0 (prev): Left -> Center -> Right
            val orderedSteps = if (direction >= 0) {
                listOf(nextViews, centerViews, prevViews)
            } else {
                listOf(prevViews, centerViews, nextViews)
            }

            orderedSteps.forEachIndexed { stepIndex, stepViews ->
                val delayMs = stepIndex * 85L
                if (delayMs == 0L) {
                    manager.partiallyUpdateAppWidget(ids, stepViews)
                } else {
                    val runnable = Runnable {
                        manager.partiallyUpdateAppWidget(ids, stepViews)
                    }
                    pendingCascadeCallbacks.add(runnable)
                    mainHandler.postDelayed(runnable, delayMs)
                }
            }
        }

        private fun cancelPendingCascade() {
            pendingCascadeCallbacks.forEach { mainHandler.removeCallbacks(it) }
            pendingCascadeCallbacks.clear()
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

            val views = RemoteViews(context.packageName, R.layout.widget_carousel_3card)

            // 1. Left Card (Previous Track, flat/upright at 50% opacity, exact 1:1 art)
            val prevBitmap = CarouselWidgetRenderer.renderSideFlatCard(
                context = context,
                track = state.previousTrack,
                config = config
            )
            views.setImageViewBitmap(R.id.widget_card_prev, prevBitmap)

            // 2. Right Card (Next Track, flat/upright at 50% opacity, exact 1:1 art)
            val nextBitmap = CarouselWidgetRenderer.renderSideFlatCard(
                context = context,
                track = state.nextTrack,
                config = config
            )
            views.setImageViewBitmap(R.id.widget_card_next, nextBitmap)

            // 3. Center Card (Current Track, cover-blurred light frosted card + exact 1:1 art)
            val centerBitmap = CarouselWidgetRenderer.renderCenterCardBackdrop(
                context = context,
                track = state.currentTrack,
                config = config
            )
            views.setImageViewBitmap(R.id.widget_current_backdrop, centerBitmap)

            // Left-aligned Title (larger) & Artist (smaller)
            views.setTextViewText(
                R.id.widget_current_title,
                state.currentTrack.title.ifBlank { DEFAULT_UNKNOWN_TITLE }
            )
            views.setTextViewText(
                R.id.widget_current_artist,
                state.currentTrack.artist.ifBlank { DEFAULT_UNKNOWN_ARTIST }
            )

            // Right-aligned Play / Pause button
            views.setImageViewResource(
                R.id.widget_btn_play_pause,
                if (state.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
            )

            // Interactive PendingIntents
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
