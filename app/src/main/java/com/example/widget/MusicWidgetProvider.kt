package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import com.example.R
import com.example.media.MusicStateHolder
import com.example.model.FrameStyle
import com.example.model.formatRemainingTime
import com.example.model.formatTrackTime

class MusicWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        MusicStateHolder.ensureInitialized(context)
        for (appWidgetId in appWidgetIds) {
            val options = appWidgetManager.getAppWidgetOptions(appWidgetId)
            updateSingleWidget(context, appWidgetManager, appWidgetId, options)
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
            ACTION_NEXT -> MusicStateHolder.skipToNext(context)
            ACTION_PREV -> MusicStateHolder.skipToPrevious(context)
            ACTION_TOGGLE_FAVORITE -> MusicStateHolder.toggleFavorite(context)
            ACTION_SHARE -> MusicStateHolder.shareCurrentTrack(context)
            ACTION_OPEN_PLAYER -> MusicStateHolder.openActivePlayer(context)
        }
    }

    companion object {
        const val ACTION_PLAY_PAUSE = "com.example.widget.ACTION_PLAY_PAUSE"
        const val ACTION_NEXT = "com.example.widget.ACTION_NEXT"
        const val ACTION_PREV = "com.example.widget.ACTION_PREV"
        const val ACTION_TOGGLE_FAVORITE = "com.example.widget.ACTION_TOGGLE_FAVORITE"
        const val ACTION_SHARE = "com.example.widget.ACTION_SHARE"
        const val ACTION_OPEN_PLAYER = "com.example.widget.ACTION_OPEN_PLAYER"

        fun updateAllWidgets(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, MusicWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return
            for (id in ids) {
                val options = manager.getAppWidgetOptions(id)
                updateSingleWidget(context, manager, id, options)
            }
        }

        fun requestPinWidget(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
            val manager = AppWidgetManager.getInstance(context)
            if (!manager.isRequestPinAppWidgetSupported) return false
            val provider = ComponentName(context, MusicWidgetProvider::class.java)
            val extras = Bundle().apply {
                putParcelable(AppWidgetManager.EXTRA_APPWIDGET_PREVIEW, buildRemoteViews(context, null))
            }
            return runCatching {
                manager.requestPinAppWidget(provider, extras, null)
            }.getOrDefault(false)
        }

        private fun updateSingleWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            options: Bundle?
        ) {
            appWidgetManager.updateAppWidget(appWidgetId, buildRemoteViews(context, options))
        }

        fun buildRemoteViews(context: Context, options: Bundle? = null): RemoteViews {
            val state = MusicStateHolder.playbackState.value
            val config = MusicStateHolder.widgetConfig.value
            val track = state.currentTrack
            val density = context.resources.displayMetrics.density

            val views = RemoteViews(context.packageName, R.layout.widget_music_2x1)

            // Enforce panoramic 2:1 aspect ratio using true current-orientation dimensions:
            // Portrait uses (MIN_WIDTH, MAX_HEIGHT); Landscape uses (MAX_WIDTH, MIN_HEIGHT).
            // Never shrink horizontally in portrait so the widget always fills the full 2:1 width.
            val isLandscape = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
            val availWidthDp = if (isLandscape) {
                options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0) ?: 0
            } else {
                options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0) ?: 0
            }
            val availHeightDp = if (isLandscape) {
                options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0) ?: 0
            } else {
                options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0) ?: 0
            }

            if (availWidthDp > 0 && availHeightDp > 0) {
                val idealHeightDp = availWidthDp / 2f
                if (availHeightDp > idealHeightDp + 4f) {
                    val vPadPx = (((availHeightDp - idealHeightDp) / 2f) * density).toInt().coerceAtLeast(0)
                    views.setViewPadding(R.id.widget_root_container, 0, vPadPx, 0, vPadPx)
                } else {
                    views.setViewPadding(R.id.widget_root_container, 0, 0, 0, 0)
                }
            } else {
                views.setViewPadding(R.id.widget_root_container, 0, 0, 0, 0)
            }

            // Outer frame style
            val outerBg = when (config.frameStyle) {
                FrameStyle.SMOKED_DARK -> R.drawable.widget_glass_outer_dark
                FrameStyle.FROSTED_LIGHT -> R.drawable.widget_glass_outer_light
                FrameStyle.FRAMELESS -> R.drawable.widget_glass_outer_none
            }
            views.setInt(R.id.widget_outer_frame, "setBackgroundResource", outerBg)
            val padPx = if (config.frameStyle == FrameStyle.FRAMELESS) {
                0
            } else {
                (7 * density).toInt()
            }
            views.setViewPadding(R.id.widget_outer_frame, padPx, padPx, padPx, padPx)

            // Rendered 2:1 cover artwork & circular artist avatar
            val coverBmp = WidgetBitmapRenderer.renderArtworkBitmap(context, state, config)
            views.setImageViewBitmap(R.id.widget_artwork_bg, coverBmp)

            if (config.showArtistAvatar) {
                views.setViewVisibility(R.id.widget_artist_avatar, View.VISIBLE)
                val avatarBmp = WidgetBitmapRenderer.renderCircularArtistAvatar(context, state, config)
                views.setImageViewBitmap(R.id.widget_artist_avatar, avatarBmp)
            } else {
                views.setViewVisibility(R.id.widget_artist_avatar, View.GONE)
            }

            // Primary & secondary labels in artist pill (artist + @handle or album)
            views.setTextViewText(R.id.widget_primary_text, track.artist)
            views.setTextViewText(
                R.id.widget_secondary_text,
                if (config.showTrackTitleFirst) track.album else track.artistHandle
            )

            // Top right glass action visibility
            views.setViewVisibility(
                R.id.widget_btn_share,
                if (config.showShareButton) View.VISIBLE else View.GONE
            )
            views.setViewVisibility(
                R.id.widget_btn_favorite,
                if (config.showFavoriteButton) View.VISIBLE else View.GONE
            )
            views.setImageViewResource(
                R.id.widget_btn_favorite,
                if (state.isCurrentFavorite) R.drawable.ic_widget_heart_filled else R.drawable.ic_widget_heart_outline
            )

            // Track title (left) + remaining/total time (right) & progress bar
            views.setTextViewText(R.id.widget_track_title, track.title)
            val rightTime = if (config.showRemainingTime) {
                formatRemainingTime(state.positionMs, state.durationMs)
            } else {
                formatTrackTime(state.durationMs)
            }
            views.setTextViewText(R.id.widget_time_remaining, rightTime)
            val progressValue = (state.progressFraction * 1000f).toInt().coerceIn(0, 1000)
            views.setProgressBar(R.id.widget_progress_bar, 1000, progressValue, false)

            // Play/Pause icon
            views.setImageViewResource(
                R.id.widget_btn_play_pause,
                if (state.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
            )

            // Clicking anywhere on the widget surface or artist pill opens the active music player
            val openPlayerPending = actionPendingIntent(context, ACTION_OPEN_PLAYER, 100)
            views.setOnClickPendingIntent(R.id.widget_artwork_bg, openPlayerPending)
            views.setOnClickPendingIntent(R.id.widget_artist_pill, openPlayerPending)
            views.setOnClickPendingIntent(
                R.id.widget_btn_play_pause,
                actionPendingIntent(context, ACTION_PLAY_PAUSE, 101)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_prev,
                actionPendingIntent(context, ACTION_PREV, 102)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_next,
                actionPendingIntent(context, ACTION_NEXT, 103)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_favorite,
                actionPendingIntent(context, ACTION_TOGGLE_FAVORITE, 104)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_share,
                actionPendingIntent(context, ACTION_SHARE, 105)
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
