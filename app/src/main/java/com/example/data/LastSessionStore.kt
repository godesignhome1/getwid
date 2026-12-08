package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.example.model.DEFAULT_UNKNOWN_ARTIST
import com.example.model.DEFAULT_UNKNOWN_TITLE
import com.example.model.TrackItem
import java.io.File
import java.io.FileOutputStream

/**
 * Persists the last connected system MediaSession (current, previous, and next tracks,
 * active player package/label, and cached cover bitmaps) on device storage so the carousel
 * keeps the real session intact even after the player app is closed or Android restarts the process.
 */
class LastSessionStore(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val coverDir = File(appContext.filesDir, "session_covers")

    data class SavedSession(
        val currentTrack: TrackItem,
        val previousTrack: TrackItem,
        val nextTrack: TrackItem,
        val packageName: String?,
        val appLabel: String?
    )

    fun saveSession(
        current: TrackItem,
        previous: TrackItem,
        next: TrackItem,
        packageName: String?,
        appLabel: String?
    ) {
        saveBitmap("current", current.coverBitmap)
        saveBitmap("previous", previous.coverBitmap)
        saveBitmap("next", next.coverBitmap)

        prefs.edit()
            .putBoolean(KEY_HAS_SESSION, true)
            .putString(KEY_PKG, packageName)
            .putString(KEY_LABEL, appLabel)
            .putString(KEY_CUR_ID, current.id)
            .putString(KEY_CUR_TITLE, current.title)
            .putString(KEY_CUR_ARTIST, current.artist)
            .putString(KEY_CUR_ALBUM, current.album)
            .putLong(KEY_CUR_DURATION, current.durationMs)
            .putString(KEY_CUR_URI, current.coverUri)
            .putString(KEY_PREV_ID, previous.id)
            .putString(KEY_PREV_TITLE, previous.title)
            .putString(KEY_PREV_ARTIST, previous.artist)
            .putString(KEY_PREV_URI, previous.coverUri)
            .putString(KEY_NEXT_ID, next.id)
            .putString(KEY_NEXT_TITLE, next.title)
            .putString(KEY_NEXT_ARTIST, next.artist)
            .putString(KEY_NEXT_URI, next.coverUri)
            .apply()
    }

    fun loadSession(): SavedSession? {
        if (!prefs.getBoolean(KEY_HAS_SESSION, false)) return null

        val pkg = prefs.getString(KEY_PKG, null)?.takeIf { it.isNotBlank() }
        val label = prefs.getString(KEY_LABEL, null)?.takeIf { it.isNotBlank() }

        val curTitle = prefs.getString(KEY_CUR_TITLE, null).orEmpty().ifBlank { DEFAULT_UNKNOWN_TITLE }
        val curArtist = prefs.getString(KEY_CUR_ARTIST, null).orEmpty().ifBlank { DEFAULT_UNKNOWN_ARTIST }
        val current = TrackItem(
            id = prefs.getString(KEY_CUR_ID, null).orEmpty().ifBlank { "saved_current" },
            title = curTitle,
            artist = curArtist,
            album = prefs.getString(KEY_CUR_ALBUM, null).orEmpty(),
            durationMs = prefs.getLong(KEY_CUR_DURATION, 0L),
            coverUri = prefs.getString(KEY_CUR_URI, null)?.takeIf { it.isNotBlank() },
            coverBitmap = loadBitmap("current"),
            coverResId = null
        )

        val prevTitle = prefs.getString(KEY_PREV_TITLE, null).orEmpty().ifBlank { DEFAULT_UNKNOWN_TITLE }
        val prevArtist = prefs.getString(KEY_PREV_ARTIST, null).orEmpty().ifBlank { DEFAULT_UNKNOWN_ARTIST }
        val previous = TrackItem(
            id = prefs.getString(KEY_PREV_ID, null).orEmpty().ifBlank { "saved_previous" },
            title = prevTitle,
            artist = prevArtist,
            coverUri = prefs.getString(KEY_PREV_URI, null)?.takeIf { it.isNotBlank() },
            coverBitmap = loadBitmap("previous"),
            coverResId = null
        )

        val nextTitle = prefs.getString(KEY_NEXT_TITLE, null).orEmpty().ifBlank { DEFAULT_UNKNOWN_TITLE }
        val nextArtist = prefs.getString(KEY_NEXT_ARTIST, null).orEmpty().ifBlank { DEFAULT_UNKNOWN_ARTIST }
        val next = TrackItem(
            id = prefs.getString(KEY_NEXT_ID, null).orEmpty().ifBlank { "saved_next" },
            title = nextTitle,
            artist = nextArtist,
            coverUri = prefs.getString(KEY_NEXT_URI, null)?.takeIf { it.isNotBlank() },
            coverBitmap = loadBitmap("next"),
            coverResId = null
        )

        return SavedSession(
            currentTrack = current,
            previousTrack = previous,
            nextTrack = next,
            packageName = pkg,
            appLabel = label
        )
    }

    fun clear() {
        prefs.edit().clear().apply()
        runCatching {
            coverDir.listFiles()?.forEach { it.delete() }
        }
    }

    private fun saveBitmap(slot: String, bitmap: Bitmap?) {
        runCatching {
            if (!coverDir.exists()) coverDir.mkdirs()
            val file = File(coverDir, "$slot.png")
            if (bitmap == null || bitmap.isRecycled) {
                if (file.exists()) file.delete()
                return
            }
            val scaled = if (bitmap.width > 320 || bitmap.height > 320) {
                val ratio = minOf(320f / bitmap.width, 320f / bitmap.height)
                Bitmap.createScaledBitmap(
                    bitmap,
                    (bitmap.width * ratio).toInt().coerceAtLeast(1),
                    (bitmap.height * ratio).toInt().coerceAtLeast(1),
                    true
                )
            } else {
                bitmap
            }
            FileOutputStream(file).use { out ->
                scaled.compress(Bitmap.CompressFormat.PNG, 92, out)
            }
        }
    }

    private fun loadBitmap(slot: String): Bitmap? {
        return runCatching {
            val file = File(coverDir, "$slot.png")
            if (file.exists()) BitmapFactory.decodeFile(file.absolutePath) else null
        }.getOrNull()
    }

    companion object {
        private const val PREFS_NAME = "frameplay_last_session"
        private const val KEY_HAS_SESSION = "has_session"
        private const val KEY_PKG = "pkg"
        private const val KEY_LABEL = "label"
        private const val KEY_CUR_ID = "cur_id"
        private const val KEY_CUR_TITLE = "cur_title"
        private const val KEY_CUR_ARTIST = "cur_artist"
        private const val KEY_CUR_ALBUM = "cur_album"
        private const val KEY_CUR_DURATION = "cur_duration"
        private const val KEY_CUR_URI = "cur_uri"
        private const val KEY_PREV_ID = "prev_id"
        private const val KEY_PREV_TITLE = "prev_title"
        private const val KEY_PREV_ARTIST = "prev_artist"
        private const val KEY_PREV_URI = "prev_uri"
        private const val KEY_NEXT_ID = "next_id"
        private const val KEY_NEXT_TITLE = "next_title"
        private const val KEY_NEXT_ARTIST = "next_artist"
        private const val KEY_NEXT_URI = "next_uri"
    }
}
