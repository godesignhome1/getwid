package com.example.media

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

/**
 * Dual-mode audio engine:
 * 1) Plays real user-imported local audio files via Android MediaPlayer.
 * 2) Synthesizes warm, studio-grade ambient chord pads via AudioTrack for built-in test tracks
 *    so playback controls and live scrubbing immediately produce real audio feedback.
 */
class AmbientAudioEngine(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var mediaPlayer: MediaPlayer? = null
    private var synthJob: Job? = null
    private var audioTrack: AudioTrack? = null

    @Volatile
    private var activeUri: String? = null

    @Volatile
    private var activePreset: Int = 0

    @Volatile
    private var isPlayingInternal: Boolean = false

    fun playLocalAudio(uriString: String, startPositionMs: Long, onCompletion: () -> Unit) {
        stopAll()
        activeUri = uriString
        try {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(context, Uri.parse(uriString))
                prepare()
                if (startPositionMs > 0L && startPositionMs < duration) {
                    seekTo(startPositionMs.toInt())
                }
                setOnCompletionListener {
                    isPlayingInternal = false
                    onCompletion()
                }
                start()
            }
            mediaPlayer = mp
            isPlayingInternal = true
        } catch (_: Exception) {
            isPlayingInternal = false
        }
    }

    fun playSynthPreset(presetIndex: Int) {
        stopAll()
        activeUri = null
        activePreset = presetIndex
        isPlayingInternal = true

        synthJob = scope.launch {
            val sampleRate = 22050
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(2048)

            val track = try {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf * 2)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            } catch (_: Exception) {
                return@launch
            }

            audioTrack = track
            try {
                track.play()
                val buffer = ShortArray(1024)
                val chords = when (presetIndex % 3) {
                    0 -> listOf(
                        doubleArrayOf(220.0, 261.63, 329.63, 392.00), // Am7
                        doubleArrayOf(174.61, 220.0, 261.63, 329.63), // Fmaj7
                        doubleArrayOf(196.0, 246.94, 293.66, 392.00), // G6
                        doubleArrayOf(164.81, 196.0, 246.94, 293.66)  // Em7
                    )
                    1 -> listOf(
                        doubleArrayOf(196.0, 233.08, 293.66, 349.23), // Gm7
                        doubleArrayOf(155.56, 196.0, 233.08, 293.66), // Ebmaj7
                        doubleArrayOf(130.81, 196.0, 233.08, 293.66), // Cm9
                        doubleArrayOf(146.83, 185.0, 220.0, 261.63)   // D7
                    )
                    else -> listOf(
                        doubleArrayOf(261.63, 329.63, 392.0, 493.88), // Cmaj7
                        doubleArrayOf(220.0, 261.63, 329.63, 392.0),  // Am7
                        doubleArrayOf(146.83, 220.0, 261.63, 329.63), // Dm9
                        doubleArrayOf(196.0, 246.94, 293.66, 349.23)  // G7
                    )
                }

                var sampleIndex = 0L
                val samplesPerChord = sampleRate * 3L // smooth 3s warm pad progression
                while (isActive && isPlayingInternal) {
                    for (i in buffer.indices) {
                        val chordIdx = ((sampleIndex / samplesPerChord) % chords.size).toInt()
                        val posInChord = (sampleIndex % samplesPerChord).toDouble() / samplesPerChord
                        val env = sin(posInChord * PI).coerceIn(0.15, 1.0)
                        val t = sampleIndex.toDouble() / sampleRate
                        val notes = chords[chordIdx]
                        var sample = 0.0
                        for (n in notes.indices) {
                            val freq = notes[n]
                            // Gentle Rhodes-like fundamental + soft 2nd harmonic shimmer
                            sample += sin(2.0 * PI * freq * t) * 0.16
                            sample += sin(2.0 * PI * (freq * 2.0) * t) * 0.03 * env
                        }
                        val tremolo = 0.85 + 0.15 * sin(2.0 * PI * 0.45 * t)
                        val value = (sample * env * tremolo * 14000.0).toInt()
                            .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                        buffer[i] = value.toShort()
                        sampleIndex++
                    }
                    track.write(buffer, 0, buffer.size)
                }
            } catch (_: Exception) {
                // Gracefully exit on stop
            } finally {
                runCatching {
                    track.pause()
                    track.flush()
                    track.release()
                }
                if (audioTrack === track) {
                    audioTrack = null
                }
            }
        }
    }

    fun seekLocalTo(positionMs: Long) {
        runCatching {
            mediaPlayer?.let { mp ->
                if (mp.duration > 0) {
                    mp.seekTo(positionMs.coerceIn(0L, mp.duration.toLong()).toInt())
                }
            }
        }
    }

    fun currentLocalPositionMs(): Long? {
        return runCatching {
            mediaPlayer?.takeIf { isPlayingInternal }?.currentPosition?.toLong()
        }.getOrNull()
    }

    fun stopAll() {
        isPlayingInternal = false
        synthJob?.cancel()
        synthJob = null
        runCatching {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.release()
        }
        audioTrack = null
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
    }
}
