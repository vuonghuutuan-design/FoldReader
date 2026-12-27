package com.foldreader.app.tts

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * Generates a subtle synthesized paper-rustle sound with zero bundled audio files.
 * Automatically stays silent when Media volume is 0 or TTS is speaking.
 */
object PageTurnSound {
    @Volatile
    private var cachedPcm: ShortArray? = null

    suspend fun play(context: Context, isTtsSpeaking: Boolean) {
        if (isTtsSpeaking) return
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        if (audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) <= 0) return

        withContext(Dispatchers.IO) {
            runCatching {
                val sampleRate = 22_050
                val samples = cachedPcm ?: synthesizePaperRustle(sampleRate).also { cachedPcm = it }
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(samples.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(samples, 0, samples.size)
                track.play()
                Thread.sleep(110)
                track.release()
            }
        }
    }

    private fun synthesizePaperRustle(sampleRate: Int): ShortArray {
        val count = (sampleRate * 0.095).toInt()
        val data = ShortArray(count)
        val rng = Random(42)
        var prev = 0.0
        for (i in 0 until count) {
            val t = i.toDouble() / count
            val envelope = sin(PI * t) * (1.0 - t * 0.35)
            // Softly band-limited noise mimicking crisp paper slide
            val white = rng.nextDouble(-1.0, 1.0)
            val filtered = white - 0.82 * prev
            prev = white
            data[i] = (filtered * envelope * 4200.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return data
    }
}
