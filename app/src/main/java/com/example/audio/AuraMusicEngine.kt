package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Process
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Click-free, phase-continuous procedural Dark Cyber-Phonk / Aura Synth loop engine.
 * Runs on a dedicated low-overhead audio thread using static looping buffer when available,
 * with zero Coroutines thread-pool starvation and zero phase-jump clicks.
 */
object AuraMusicEngine {
    private const val SAMPLE_RATE = 44100

    private val playingFlag = AtomicBoolean(false)
    private var audioThread: Thread? = null

    @Volatile
    private var activeTrack: AudioTrack? = null

    private val loopPcm: ShortArray by lazy { synthesizeSmoothAuraLoop() }

    fun setEnabled(enabled: Boolean) {
        if (enabled) start() else stop()
    }

    @Synchronized
    fun start() {
        if (playingFlag.get()) return
        playingFlag.set(true)
        val worker = Thread({
            try {
                Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
            } catch (_: Throwable) {
            }
            playLoop()
        }, "AuraMusicThread").apply {
            isDaemon = true
        }
        audioThread = worker
        worker.start()
    }

    @Synchronized
    fun stop() {
        playingFlag.set(false)
        val track = activeTrack
        activeTrack = null
        try {
            track?.pause()
            track?.flush()
            track?.stop()
            track?.release()
        } catch (_: Throwable) {
        }
        audioThread?.interrupt()
        audioThread = null
    }

    private fun playLoop() {
        val pcm = loopPcm
        if (!playingFlag.get() || pcm.isEmpty()) return

        // Prefer MODE_STATIC with hardware loop points for zero-underrun playback
        if (tryPlayStaticLoop(pcm)) return

        // Fallback to large-buffer MODE_STREAM
        var track: AudioTrack? = null
        try {
            val minBuf = AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            val bufBytes = maxOf(if (minBuf > 0) minBuf * 4 else 16384, 32768)
            track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setBufferSizeInBytes(bufBytes)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            activeTrack = track
            track.play()

            val chunkSize = 4096
            var offset = 0
            while (playingFlag.get() && !Thread.currentThread().isInterrupted) {
                val toWrite = minOf(chunkSize, pcm.size - offset)
                val written = track.write(pcm, offset, toWrite)
                if (written <= 0) break
                offset += written
                if (offset >= pcm.size) offset = 0
            }
        } catch (_: Throwable) {
        } finally {
            activeTrack = null
            try {
                track?.pause()
                track?.flush()
                track?.stop()
                track?.release()
            } catch (_: Throwable) {
            }
        }
    }

    private fun tryPlayStaticLoop(pcm: ShortArray): Boolean {
        var track: AudioTrack? = null
        return try {
            val byteSize = pcm.size * 2
            track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setBufferSizeInBytes(byteSize)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()

            val written = track.write(pcm, 0, pcm.size)
            if (written != pcm.size) {
                track.release()
                return false
            }
            val loopResult = track.setLoopPoints(0, pcm.size, -1)
            if (loopResult != AudioTrack.SUCCESS) {
                track.release()
                return false
            }
            activeTrack = track
            track.play()
            while (playingFlag.get() && !Thread.currentThread().isInterrupted) {
                Thread.sleep(250L)
            }
            true
        } catch (_: Throwable) {
            try {
                track?.release()
            } catch (_: Throwable) {
            }
            false
        } finally {
            if (activeTrack === track) activeTrack = null
            try {
                track?.pause()
                track?.stop()
                track?.release()
            } catch (_: Throwable) {
            }
        }
    }

    private fun synthesizeSmoothAuraLoop(): ShortArray {
        // 8-beat dark minor cyber-phonk aura loop at 108 BPM using continuous phase accumulation
        val bpm = 108.0
        val beatSec = 60.0 / bpm
        val totalBeats = 8
        val totalSamples = (SAMPLE_RATE * beatSec * totalBeats).toInt()
        val out = ShortArray(totalSamples)

        // Root bass frequencies (D2 -> Bb1 -> C2 -> A1)
        val bassRoots = doubleArrayOf(73.42, 73.42, 58.27, 58.27, 65.41, 65.41, 55.00, 61.74)
        // Smooth minor aura pluck notes (D4 minor pentatonic / harmonic minor)
        val arpFreqs = doubleArrayOf(
            293.66, 349.23, 440.00, 523.25,
            293.66, 440.00, 587.33, 440.00,
            233.08, 293.66, 349.23, 466.16,
            233.08, 349.23, 466.16, 349.23,
            261.63, 329.63, 392.00, 523.25,
            261.63, 392.00, 523.25, 392.00,
            220.00, 277.18, 329.63, 440.00,
            220.00, 329.63, 440.00, 554.37,
        )

        val beatSamples = SAMPLE_RATE * beatSec
        val sixteenthSamples = beatSamples / 4.0
        val twoPiOverSr = (2.0 * PI) / SAMPLE_RATE

        var bassPhase = 0.0
        var bassHarmPhase = 0.0
        var padPhase1 = 0.0
        var padPhase2 = 0.0
        var arpPhase = 0.0
        var arpHarmPhase = 0.0
        var currentArpFreq = arpFreqs[0]
        var currentBassFreq = bassRoots[0]

        val fadeSamples = 1200

        for (i in 0 until totalSamples) {
            val beatIdx = ((i / beatSamples).toInt()).coerceIn(0, bassRoots.lastIndex)
            val beatLocalT = (i % beatSamples) / SAMPLE_RATE

            val stepIdx = ((i / sixteenthSamples).toInt()).coerceIn(0, arpFreqs.lastIndex)
            val stepLocalT = (i % sixteenthSamples) / SAMPLE_RATE

            // Smoothly glide note frequencies (portamento) so oscillator phase never snaps
            val targetBass = bassRoots[beatIdx]
            currentBassFreq += (targetBass - currentBassFreq) * 0.015

            val targetArp = arpFreqs[stepIdx]
            currentArpFreq += (targetArp - currentArpFreq) * 0.06

            // Smooth 808 pitch-drop kick only on beats 0, 2, 4, 6
            val kickLift = if (beatIdx % 2 == 0) exp(-beatLocalT * 28.0) * 52.0 else 0.0
            val instBassFreq = currentBassFreq + kickLift

            bassPhase += instBassFreq * twoPiOverSr
            bassHarmPhase += (instBassFreq * 2.0) * twoPiOverSr
            padPhase1 += (currentBassFreq * 2.0) * twoPiOverSr
            padPhase2 += (currentBassFreq * 3.0) * twoPiOverSr
            arpPhase += currentArpFreq * twoPiOverSr
            arpHarmPhase += (currentArpFreq * 2.0) * twoPiOverSr

            if (bassPhase > 2.0 * PI) bassPhase -= 2.0 * PI
            if (bassHarmPhase > 2.0 * PI) bassHarmPhase -= 2.0 * PI
            if (padPhase1 > 2.0 * PI) padPhase1 -= 2.0 * PI
            if (padPhase2 > 2.0 * PI) padPhase2 -= 2.0 * PI
            if (arpPhase > 2.0 * PI) arpPhase -= 2.0 * PI
            if (arpHarmPhase > 2.0 * PI) arpHarmPhase -= 2.0 * PI

            // Soft attack + smooth decay envelopes (no hard clicks)
            val beatAttack = 1.0 - exp(-beatLocalT * 95.0)
            val bassEnv = beatAttack * exp(-beatLocalT * 2.0)
            val subBass = (sin(bassPhase) * 0.44 + sin(bassHarmPhase) * 0.12) * bassEnv

            val padLfo = 0.72 + 0.28 * sin(2.0 * PI * (i.toDouble() / totalSamples))
            val pad = (sin(padPhase1) * 0.09 + sin(padPhase2) * 0.06) * padLfo

            val arpAttack = 1.0 - exp(-stepLocalT * 180.0)
            val arpEnv = arpAttack * exp(-stepLocalT * 9.5)
            val arp = (sin(arpPhase) * 0.14 + sin(arpHarmPhase) * 0.04) * arpEnv

            // Smooth crossfade at loop boundaries
            val loopFade = when {
                i < fadeSamples -> i.toDouble() / fadeSamples
                i > totalSamples - fadeSamples -> (totalSamples - i).toDouble() / fadeSamples
                else -> 1.0
            }

            val mixed = tanh((subBass + pad + arp) * 1.1) * 0.48 * loopFade
            out[i] = (mixed * Short.MAX_VALUE).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
        return out
    }
}
