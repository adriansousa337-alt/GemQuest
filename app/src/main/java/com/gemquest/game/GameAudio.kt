package com.gemquest.game

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.sin

/**
 * Procedural, original chiptune-style audio. WAV files are generated locally at
 * runtime, so the game does not depend on copyrighted or remotely hosted assets.
 */
internal class GameAudio(context: Context) {
    private val appContext = context.applicationContext
    private val soundPool = SoundPool.Builder()
        .setMaxStreams(4)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        ).build()
    private val sounds = mutableMapOf<String, Int>()
    private val loadedSounds = mutableSetOf<Int>()
    private val queuedPlays = mutableMapOf<Int, Int>()
    private var musicPlayer: MediaPlayer? = null
    private var musicScene = "menu"
    private var musicEnabled = true
    private var effectsEnabled = true
    private var foreground = true
    private var released = false

    init {
        soundPool.setOnLoadCompleteListener { pool, sampleId, status ->
            if (status == 0) {
                loadedSounds.add(sampleId)
                val queued = queuedPlays.remove(sampleId) ?: 0
                if (queued > 0) pool.play(sampleId, 0.16f, 0.16f, 1, 0, 1f)
            }
        }
        val dir = File(appContext.cacheDir, "gemquest_audio").apply { mkdirs() }
        val effects = mapOf(
            "select" to listOf(659.25),
            "swap" to listOf(392.0, 523.25),
            "match" to listOf(523.25, 659.25, 783.99),
            "cascade" to listOf(523.25, 659.25, 783.99, 987.77, 1174.66),
            "special" to listOf(392.0, 523.25, 659.25, 783.99, 987.77, 1174.66),
            "win" to listOf(523.25, 659.25, 783.99, 987.77, 1174.66, 1318.51),
            "lose" to listOf(392.0, 349.23, 293.66)
        )
        effects.forEach { (name, notes) ->
            val file = File(dir, "${name}_soft_v3.wav")
            if (!file.exists()) writeTone(file, notes, 0.072)
            sounds[name] = soundPool.load(file.absolutePath, 1)
        }
        val scenes = listOf("menu", "game", "victory")
        scenes.forEachIndexed { index, scene ->
            val track = File(dir, "gemquest_" + scene + "_calm_v3.wav")
            if (!track.exists()) writeMusic(track, index)
        }
        loadSceneMusic(dir, musicScene)
    }

    fun setScene(scene: String) {
        val next = if (scene == "game" || scene == "victory") scene else "menu"
        if (next == musicScene) return
        musicScene = next
        val dir = File(appContext.cacheDir, "gemquest_audio")
        runCatching { musicPlayer?.stop(); musicPlayer?.release(); musicPlayer = null }
        loadSceneMusic(dir, musicScene)
    }

    private fun loadSceneMusic(dir: File, scene: String) {
        val track = File(dir, "gemquest_" + scene + "_calm_v2.wav")
        runCatching {
            musicPlayer = MediaPlayer().apply {
                setDataSource(track.absolutePath)
                isLooping = true
                setVolume(0.085f, 0.085f)
                prepare()
            }
        }
        updateMusic()
    }

    fun setMusicEnabled(enabled: Boolean) {
        musicEnabled = enabled
        updateMusic()
    }

    fun setEffectsEnabled(enabled: Boolean) {
        effectsEnabled = enabled
    }

    fun play(name: String) {
        if (released || !foreground || !effectsEnabled) return
        val id = sounds[name] ?: return
        if (id in loadedSounds) soundPool.play(id, 0.16f, 0.16f, 1, 0, 1f)
        else queuedPlays[id] = 1
    }

    fun onForeground() {
        foreground = true
        updateMusic()
    }

    fun onBackground() {
        foreground = false
        runCatching { musicPlayer?.pause() }
    }

    private fun updateMusic() {
        if (released) return
        runCatching {
            if (foreground && musicEnabled) {
                if (musicPlayer?.isPlaying == false) musicPlayer?.start()
            } else musicPlayer?.pause()
        }
    }

    fun release() {
        if (released) return
        released = true
        runCatching { musicPlayer?.stop() }
        runCatching { musicPlayer?.release() }
        musicPlayer = null
        soundPool.release()
    }

    private fun writeTone(file: File, notes: List<Double>, noteSeconds: Double) {
        val rate = 22050
        val samples = mutableListOf<Short>()
        notes.forEachIndexed { index, frequency ->
            val count = (rate * noteSeconds).toInt()
            repeat(count) { i ->
                val t = i.toDouble() / rate
                val fade = minOf(1.0, i / (rate * 0.012).toDouble(), (count - i) / (rate * 0.025).toDouble())
                val vibrato = 1.0 + 0.004 * sin(2.0 * PI * 5.0 * t)
                val fundamental = sin(2.0 * PI * frequency * vibrato * t)
                val overtone = sin(2.0 * PI * frequency * 2.0 * t) * 0.16
                val shimmer = sin(2.0 * PI * frequency * 3.0 * t) * 0.055
                samples.add(((fundamental + overtone + shimmer) * fade * 2500.0).toInt().toShort())
            }
            if (index != notes.lastIndex) repeat((rate * 0.012).toInt()) { samples.add(0) }
        }
        writeWav(file, samples.toShortArray(), rate)
    }

    private fun writeMusic(file: File, style: Int) {
        val rate = 22050
        val seconds = 40
        val samples = ShortArray(rate * seconds)
        // Original, calm fantasy soundtrack: warm chords, soft plucks and a gentle bass.
        // A slower four-chord progression avoids the sharp, repetitive chiptune feel.
        val chords = if (style == 1) arrayOf(
            doubleArrayOf(220.00, 261.63, 329.63), doubleArrayOf(196.00, 246.94, 293.66),
            doubleArrayOf(174.61, 220.00, 261.63), doubleArrayOf(196.00, 246.94, 293.66)
        ) else if (style == 2) arrayOf(
            doubleArrayOf(261.63, 329.63, 392.00), doubleArrayOf(293.66, 369.99, 440.00),
            doubleArrayOf(329.63, 392.00, 493.88), doubleArrayOf(392.00, 493.88, 587.33)
        ) else arrayOf(
            doubleArrayOf(261.63, 329.63, 392.00), doubleArrayOf(220.00, 261.63, 329.63),
            doubleArrayOf(174.61, 220.00, 261.63), doubleArrayOf(196.00, 246.94, 293.66)
        )
        val melody = if (style == 1) doubleArrayOf(
            440.00, 523.25, 659.25, 523.25, 392.00, 440.00, 523.25, 392.00,
            349.23, 440.00, 523.25, 440.00, 392.00, 349.23, 329.63, 392.00
        ) else if (style == 2) doubleArrayOf(
            523.25, 659.25, 784.00, 1046.50, 987.77, 784.00, 880.00, 1046.50,
            1174.66, 1046.50, 987.77, 784.00, 880.00, 1046.50, 1318.51, 1568.00
        ) else doubleArrayOf(
            523.25, 392.00, 440.00, 329.63, 392.00, 329.63, 293.66, 261.63,
            349.23, 440.00, 392.00, 329.63, 293.66, 392.00, 329.63, 261.63
        )
        val beat = if (style == 1) 0.82 else if (style == 2) 0.72 else 1.08
        for (i in samples.indices) {
            val t = i.toDouble() / rate
            val chordIndex = ((t / 8.0).toInt() % chords.size)
            val chord = chords[chordIndex]
            val localBeat = (t % beat) / beat
            val noteIndex = ((t / beat).toInt() % melody.size)
            val note = melody[noteIndex]
            val attack = minOf(1.0, localBeat * 5.0)
            val release = minOf(1.0, (1.0 - localBeat) * 3.0)
            val pluckEnvelope = attack * release
            val pluck = (sin(2.0 * PI * note * t) * 0.038 +
                sin(2.0 * PI * note * 2.0 * t) * 0.006) * pluckEnvelope
            val pad = chord.sumOf { frequency ->
                sin(2.0 * PI * frequency * t) * 0.020 +
                    sin(2.0 * PI * frequency * 0.5 * t) * 0.008
            } / 3.0
            val bassFrequency = chord[0] / 2.0
            val bass = sin(2.0 * PI * bassFrequency * t) * 0.025
            val fadeIn = minOf(1.0, t / 2.0)
            val fadeOut = minOf(1.0, (seconds - t) / 2.0)
            val loopFade = minOf(fadeIn, fadeOut)
            samples[i] = ((pluck + pad + bass) * loopFade * 11500.0).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        writeWav(file, samples, rate)
    }

    private fun writeWav(file: File, samples: ShortArray, sampleRate: Int) {
        val dataSize = samples.size * 2
        FileOutputStream(file).use { out ->
            fun ascii(value: String) = out.write(value.toByteArray(Charsets.US_ASCII))
            fun littleInt(value: Int) {
                out.write(value and 0xff); out.write((value shr 8) and 0xff)
                out.write((value shr 16) and 0xff); out.write((value shr 24) and 0xff)
            }
            fun littleShort(value: Int) { out.write(value and 0xff); out.write((value shr 8) and 0xff) }
            ascii("RIFF"); littleInt(36 + dataSize); ascii("WAVE")
            ascii("fmt "); littleInt(16); littleShort(1); littleShort(1)
            littleInt(sampleRate); littleInt(sampleRate * 2); littleShort(2); littleShort(16)
            ascii("data"); littleInt(dataSize)
            samples.forEach { sample ->
                val value = sample.toInt()
                out.write(value and 0xff); out.write((value shr 8) and 0xff)
            }
        }
    }
}
