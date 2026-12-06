package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * Procedural, royalty-free cinematic ambient drone synthesizer using Android AudioTrack
 * (equivalent to Web Audio API oscillator + LFO synthesis).
 */
class AmbientDroneEngine {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var renderJob: Job? = null

    @Volatile
    private var targetVolume: Float = 0.35f

    @Volatile
    private var currentGain: Float = 0f

    @Volatile
    private var isRunning: Boolean = false

    fun setVolume(volume: Float) {
        targetVolume = volume.coerceIn(0f, 1f)
    }

    fun start(volume: Float) {
        targetVolume = volume.coerceIn(0f, 1f)
        if (isRunning) return
        isRunning = true

        renderJob = scope.launch {
            val sampleRate = 22050
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(4096)

            val track = AudioTrack.Builder()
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

            val chunkSamples = 1024
            val buffer = ShortArray(chunkSamples)

            // Warm D2-A2-D3 cinematic drone frequencies
            var phaseRoot = 0.0
            var phaseFifth = 0.0
            var phaseOctave = 0.0
            var phaseShimmer = 0.0
            var phaseLfo = 0.0
            var brownNoise = 0.0

            val twoPi = 2.0 * PI
            val incRoot = twoPi * 73.42 / sampleRate
            val incFifth = twoPi * 110.00 / sampleRate
            val incOctave = twoPi * 146.83 / sampleRate
            val incShimmer = twoPi * 147.22 / sampleRate
            val incLfo = twoPi * 0.075 / sampleRate

            try {
                track.play()
                while (isActive && isRunning) {
                    val goal = targetVolume * 0.22f
                    for (i in 0 until chunkSamples) {
                        currentGain += (goal - currentGain) * 0.0008f

                        val lfo = 0.72 + 0.28 * sin(phaseLfo)
                        val sRoot = sin(phaseRoot) * 0.45
                        val sFifth = sin(phaseFifth) * 0.28 * lfo
                        val sOctave = sin(phaseOctave) * 0.16
                        val sShimmer = sin(phaseShimmer) * 0.11 * (1.0 - 0.3 * sin(phaseLfo * 0.7))

                        // Ultra-soft filtered brown noise breath
                        val white = (Random.nextDouble() * 2.0 - 1.0) * 0.02
                        brownNoise = (brownNoise + white) * 0.985

                        val mixed = (sRoot + sFifth + sOctave + sShimmer + brownNoise) * currentGain
                        val sample = (mixed.coerceIn(-0.98, 0.98) * Short.MAX_VALUE).toInt().toShort()
                        buffer[i] = sample

                        phaseRoot = (phaseRoot + incRoot) % twoPi
                        phaseFifth = (phaseFifth + incFifth) % twoPi
                        phaseOctave = (phaseOctave + incOctave) % twoPi
                        phaseShimmer = (phaseShimmer + incShimmer) % twoPi
                        phaseLfo = (phaseLfo + incLfo) % twoPi
                    }
                    track.write(buffer, 0, chunkSamples)
                }

                // Gentle fade-out on stop
                for (fadeStep in 0 until 6) {
                    for (i in 0 until chunkSamples) {
                        currentGain *= 0.996f
                        val sRoot = sin(phaseRoot) * 0.45
                        val sFifth = sin(phaseFifth) * 0.28
                        val sample = ((sRoot + sFifth) * currentGain * Short.MAX_VALUE)
                            .toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                        buffer[i] = sample
                        phaseRoot = (phaseRoot + incRoot) % twoPi
                        phaseFifth = (phaseFifth + incFifth) % twoPi
                    }
                    track.write(buffer, 0, chunkSamples)
                }
            } catch (_: Throwable) {
                // Ignore audio track teardown exceptions
            } finally {
                runCatching {
                    track.pause()
                    track.flush()
                    track.release()
                }
            }
        }
    }

    fun stop() {
        isRunning = false
        currentGain = 0f
        renderJob?.cancel()
        renderJob = null
    }
}
