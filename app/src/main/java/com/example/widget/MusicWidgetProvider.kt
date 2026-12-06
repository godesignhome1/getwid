package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.View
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

        @Volatile
        private var fwdSlot: Int = 0

        @Volatile
        private var revSlot: Int = 0

        @Volatile
        private var lastDirectionForward: Boolean = true

        fun updateAllWidgets(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, MusicWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return
            val slot = if (lastDirectionForward) fwdSlot else revSlot
            val views = buildRemoteViews(
                context = context,
                forward = lastDirectionForward,
                slot = slot,
                animateFlip = false
            )
            for (id in ids) {
                manager.updateAppWidget(id, views)
            }
        }

        /**
         * Triggers a native GPU-accelerated staggered cascade animation in the exact track-change
         * direction:
         * - direction >= 0 (Next): Right (0ms) -> Center (70ms) -> Left (140ms), sliding Right-to-Left
         * - direction < 0  (Prev): Left (0ms) -> Center (70ms) -> Right (140ms), sliding Left-to-Right
         * Sends only 3 bitmaps in ONE single atomic partiallyUpdateAppWidget call (always < 1 MB).
         */
        fun updateAllWidgetsCascade(context: Context, direction: Int) {
            val appCtx = context.applicationContext
            val manager = AppWidgetManager.getInstance(appCtx)
            val component = ComponentName(appCtx, MusicWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return

            val forward = direction >= 0
            lastDirectionForward = forward
            val targetSlot = if (forward) {
                fwdSlot = (fwdSlot + 1) % 2
                fwdSlot
            } else {
                revSlot = (revSlot + 1) % 2
                revSlot
            }

            val views = buildRemoteViews(
                context = appCtx,
                forward = forward,
                slot = targetSlot,
                animateFlip = true
            )
            manager.partiallyUpdateAppWidget(ids, views)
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
            val slot = if (lastDirectionForward) fwdSlot else revSlot
            appWidgetManager.updateAppWidget(
                appWidgetId,
                buildRemoteViews(
                    context = context,
                    forward = lastDirectionForward,
                    slot = slot,
                    animateFlip = false
                )
            )
        }

        fun buildRemoteViews(
            context: Context,
            forward: Boolean = lastDirectionForward,
            slot: Int = if (forward) fwdSlot else revSlot,
            animateFlip: Boolean = false
        ): RemoteViews {
            val state = MusicStateHolder.playbackState.value
            val config = MusicStateHolder.widgetConfig.value

            val views = RemoteViews(context.packageName, R.layout.widget_carousel_3card)

            // Toggle visibility between Forward and Reverse ViewFlipper sets
            val fwdVis = if (forward) View.VISIBLE else View.GONE
            val revVis = if (forward) View.GONE else View.VISIBLE
            views.setViewVisibility(R.id.flipper_prev_fwd, fwdVis)
            views.setViewVisibility(R.id.flipper_current_fwd, fwdVis)
            views.setViewVisibility(R.id.flipper_next_fwd, fwdVis)
            views.setViewVisibility(R.id.flipper_prev_rev, revVis)
            views.setViewVisibility(R.id.flipper_current_rev, revVis)
            views.setViewVisibility(R.id.flipper_next_rev, revVis)

            val prevId: Int
            val nextId: Int
            val backdropId: Int
            val titleId: Int
            val artistId: Int
            val playBtnId: Int
            val textAreaId: Int

            if (forward) {
                prevId = if (slot == 0) R.id.widget_prev_fwd_a else R.id.widget_prev_fwd_b
                nextId = if (slot == 0) R.id.widget_next_fwd_a else R.id.widget_next_fwd_b
                backdropId = if (slot == 0) R.id.widget_cur_fwd_bg_a else R.id.widget_cur_fwd_bg_b
                titleId = if (slot == 0) R.id.widget_cur_fwd_title_a else R.id.widget_cur_fwd_title_b
                artistId = if (slot == 0) R.id.widget_cur_fwd_artist_a else R.id.widget_cur_fwd_artist_b
                playBtnId = if (slot == 0) R.id.widget_cur_fwd_play_a else R.id.widget_cur_fwd_play_b
                textAreaId = if (slot == 0) R.id.widget_cur_fwd_text_a else R.id.widget_cur_fwd_text_b
            } else {
                prevId = if (slot == 0) R.id.widget_prev_rev_a else R.id.widget_prev_rev_b
                nextId = if (slot == 0) R.id.widget_next_rev_a else R.id.widget_next_rev_b
                backdropId = if (slot == 0) R.id.widget_cur_rev_bg_a else R.id.widget_cur_rev_bg_b
                titleId = if (slot == 0) R.id.widget_cur_rev_title_a else R.id.widget_cur_rev_title_b
                artistId = if (slot == 0) R.id.widget_cur_rev_artist_a else R.id.widget_cur_rev_artist_b
                playBtnId = if (slot == 0) R.id.widget_cur_rev_play_a else R.id.widget_cur_rev_play_b
                textAreaId = if (slot == 0) R.id.widget_cur_rev_text_a else R.id.widget_cur_rev_text_b
            }

            // 1. Left Card (Previous Track, flat/upright at 50% opacity, exact 1:1 art)
            val prevBitmap = CarouselWidgetRenderer.renderSideFlatCard(
                context = context,
                track = state.previousTrack,
                config = config
            )
            views.setImageViewBitmap(prevId, prevBitmap)

            // 2. Right Card (Next Track, flat/upright at 50% opacity, exact 1:1 art)
            val nextBitmap = CarouselWidgetRenderer.renderSideFlatCard(
                context = context,
                track = state.nextTrack,
                config = config
            )
            views.setImageViewBitmap(nextId, nextBitmap)

            // 3. Center Card (Current Track, cover-blurred light frosted card + exact 1:1 art)
            val centerBitmap = CarouselWidgetRenderer.renderCenterCardBackdrop(
                context = context,
                track = state.currentTrack,
                config = config
            )
            views.setImageViewBitmap(backdropId, centerBitmap)

            // Left-aligned Title (larger) & Artist (smaller)
            views.setTextViewText(
                titleId,
                state.currentTrack.title.ifBlank { DEFAULT_UNKNOWN_TITLE }
            )
            views.setTextViewText(
                artistId,
                state.currentTrack.artist.ifBlank { DEFAULT_UNKNOWN_ARTIST }
            )

            // Right-aligned Play / Pause button
            views.setImageViewResource(
                playBtnId,
                if (state.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
            )

            // Interactive PendingIntents on the active slot
            views.setOnClickPendingIntent(prevId, actionPendingIntent(context, ACTION_PREV, 201))
            views.setOnClickPendingIntent(nextId, actionPendingIntent(context, ACTION_NEXT, 202))
            views.setOnClickPendingIntent(backdropId, actionPendingIntent(context, ACTION_OPEN_PLAYER, 203))
            views.setOnClickPendingIntent(playBtnId, actionPendingIntent(context, ACTION_PLAY_PAUSE, 204))
            views.setOnClickPendingIntent(textAreaId, actionPendingIntent(context, ACTION_OPEN_PLAYER, 205))

            // Activate the newly populated slot on the active direction's ViewFlippers
            if (forward) {
                if (animateFlip) {
                    views.setDisplayedChild(R.id.flipper_next_fwd, slot)
                    views.setDisplayedChild(R.id.flipper_current_fwd, slot)
                    views.setDisplayedChild(R.id.flipper_prev_fwd, slot)
                } else {
                    views.setDisplayedChild(R.id.flipper_prev_fwd, slot)
                    views.setDisplayedChild(R.id.flipper_current_fwd, slot)
                    views.setDisplayedChild(R.id.flipper_next_fwd, slot)
                }
            } else {
                if (animateFlip) {
                    views.setDisplayedChild(R.id.flipper_prev_rev, slot)
                    views.setDisplayedChild(R.id.flipper_current_rev, slot)
                    views.setDisplayedChild(R.id.flipper_next_rev, slot)
                } else {
                    views.setDisplayedChild(R.id.flipper_prev_rev, slot)
                    views.setDisplayedChild(R.id.flipper_current_rev, slot)
                    views.setDisplayedChild(R.id.flipper_next_rev, slot)
                }
            }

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
