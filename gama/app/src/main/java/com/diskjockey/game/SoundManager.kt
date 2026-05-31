package com.diskjockey.game

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.sin

class SoundManager {
    private val executor: ExecutorService = Executors.newSingleThreadExecutor()
    private val sampleRate = 22050 // 22.05 kHz is sufficient for retro beeps

    var isSoundEnabled = true
    var isMusicEnabled = true

    // Music thread / state
    private var musicTrack: AudioTrack? = null
    private var isPlayingMusic = false
    private var musicThread: Thread? = null

    // Generates a simple sine wave buffer
    private fun generateSineWave(frequency: Float, durationMs: Int, volume: Float = 0.5f): ShortArray {
        val numSamples = (sampleRate * (durationMs / 1000.0)).toInt()
        val buffer = ShortArray(numSamples)
        val angularFrequency = 2.0 * Math.PI * frequency / sampleRate

        for (i in 0 until numSamples) {
            // Apply a quick fade out at the end to prevent clicking sounds
            val fadeOutThreshold = (numSamples * 0.85).toInt()
            var fadeMultiplier = 1.0f
            if (i > fadeOutThreshold) {
                fadeMultiplier = 1.0f - ((i - fadeOutThreshold).toFloat() / (numSamples - fadeOutThreshold))
            }
            // Linear fade in at start (first 5%)
            val fadeInThreshold = (numSamples * 0.05).toInt()
            if (i < fadeInThreshold) {
                fadeMultiplier *= (i.toFloat() / fadeInThreshold)
            }

            val sampleVal = (sin(i * angularFrequency) * Short.MAX_VALUE * volume * fadeMultiplier).toInt()
            buffer[i] = sampleVal.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return buffer
    }

    // Generates a frequency sweep buffer (for goals or wins)
    private fun generateSweepWave(startFreq: Float, endFreq: Float, durationMs: Int, volume: Float = 0.5f): ShortArray {
        val numSamples = (sampleRate * (durationMs / 1000.0)).toInt()
        val buffer = ShortArray(numSamples)

        for (i in 0 until numSamples) {
            val progress = i.toFloat() / numSamples
            val currentFreq = startFreq + (endFreq - startFreq) * progress
            val phase = 2.0 * Math.PI * currentFreq * i / sampleRate
            
            // Fade out
            val fadeOutThreshold = (numSamples * 0.85).toInt()
            var fadeMultiplier = 1.0f
            if (i > fadeOutThreshold) {
                fadeMultiplier = 1.0f - ((i - fadeOutThreshold).toFloat() / (numSamples - fadeOutThreshold))
            }
            val fadeInThreshold = (numSamples * 0.05).toInt()
            if (i < fadeInThreshold) {
                fadeMultiplier *= (i.toFloat() / fadeInThreshold)
            }

            val sampleVal = (sin(phase) * Short.MAX_VALUE * volume * fadeMultiplier).toInt()
            buffer[i] = sampleVal.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return buffer
    }

    // Play a generated buffer using AudioTrack
    private fun playToneBuffer(buffer: ShortArray) {
        if (!isSoundEnabled) return
        executor.execute {
            try {
                val minBufferSize = AudioTrack.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
                val writeSize = buffer.size
                val trackBufferSize = if (writeSize > minBufferSize) writeSize else minBufferSize

                val audioTrack = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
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
                    .setBufferSizeInBytes(trackBufferSize * 2)
                    .build()

                audioTrack.write(buffer, 0, writeSize)
                audioTrack.play()
                
                val durationMs = (writeSize.toFloat() / sampleRate * 1000).toLong()
                Thread.sleep(durationMs + 50)
                audioTrack.stop()
                audioTrack.release()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun playWallHit() {
        val buffer = generateSineWave(350f, 60, 0.3f)
        playToneBuffer(buffer)
    }

    fun playPaddleHit() {
        val buffer = generateSineWave(550f, 80, 0.5f)
        playToneBuffer(buffer)
    }

    fun playGoalScored() {
        val buffer = generateSweepWave(600f, 1200f, 250, 0.5f)
        playToneBuffer(buffer)
    }

    fun playWin() {
        executor.execute {
            try {
                val b1 = generateSweepWave(523.25f, 659.25f, 120, 0.4f) // C5 to E5
                val b2 = generateSweepWave(659.25f, 783.99f, 120, 0.4f) // E5 to G5
                val b3 = generateSweepWave(783.99f, 1046.50f, 250, 0.5f) // G5 to C6
                playToneBuffer(b1)
                Thread.sleep(120)
                playToneBuffer(b2)
                Thread.sleep(120)
                playToneBuffer(b3)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun playLose() {
        executor.execute {
            try {
                val b1 = generateSweepWave(440f, 349.23f, 180, 0.4f) // A4 to F4
                val b2 = generateSweepWave(349.23f, 293.66f, 180, 0.4f) // F4 to D4
                val b3 = generateSweepWave(293.66f, 220f, 300, 0.5f) // D4 to A3
                playToneBuffer(b1)
                Thread.sleep(180)
                playToneBuffer(b2)
                Thread.sleep(180)
                playToneBuffer(b3)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun startMusic() {
        if (isPlayingMusic) return
        isPlayingMusic = true
        musicThread = Thread {
            try {
                // Synthwave baseline notes: A2, C3, G2, F2
                val notes = floatArrayOf(110.0f, 130.81f, 98.0f, 87.31f)
                var noteIndex = 0

                val bufferSize = AudioTrack.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
                
                musicTrack = AudioTrack.Builder()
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
                    .setBufferSizeInBytes(bufferSize)
                    .build()

                musicTrack?.play()

                val noteDurationMs = 280
                val samplesPerNote = sampleRate * noteDurationMs / 1000
                val writeBuffer = ShortArray(samplesPerNote)

                while (isPlayingMusic) {
                    if (!isMusicEnabled) {
                        Thread.sleep(100)
                        continue
                    }

                    val freq = notes[noteIndex]
                    val angularFreq = 2.0 * Math.PI * freq / sampleRate
                    
                    for (i in 0 until samplesPerNote) {
                        val progress = i.toFloat() / samplesPerNote
                        val envelope = if (progress < 0.08f) {
                            progress / 0.08f
                        } else {
                            1.0f - (progress - 0.08f) / 0.92f * 0.85f
                        }
                        
                        val primary = sin(i * angularFreq)
                        val harmonic = sin(i * angularFreq * 2.0) * 0.25
                        val sampleVal = ((primary + harmonic) * Short.MAX_VALUE * 0.12f * envelope).toInt()
                        
                        writeBuffer[i] = sampleVal.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                    }

                    musicTrack?.write(writeBuffer, 0, samplesPerNote)
                    noteIndex = (noteIndex + 1) % notes.size
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        musicThread?.start()
    }

    fun stopMusic() {
        isPlayingMusic = false
        try {
            musicTrack?.stop()
            musicTrack?.release()
            musicTrack = null
            musicThread?.join(500)
            musicThread = null
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun release() {
        stopMusic()
        executor.shutdown()
    }
}
