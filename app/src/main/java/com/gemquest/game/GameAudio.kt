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
        .setMaxStreams(8)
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
    private var musicEnabled = true
    private var effectsEnabled = true
    private var foreground = true
    private var released = false

    init {
        soundPool.setOnLoadCompleteListener { pool, sampleId, status ->
            if (status == 0) {
                loadedSounds.add(sampleId)
                val queued = queuedPlays.remove(sampleId) ?: 0
                repeat(queued.coerceAtMost(3)) { pool.play(sampleId, 0.85f, 0.85f, 1, 0, 1f) }
            }
        }
        val dir = File(appContext.cacheDir, "gemquest_audio").apply { mkdirs() }
        val effects = mapOf(
            "swap" to listOf(520.0, 660.0),
            "match" to listOf(660.0, 880.0, 1046.0),
            "cascade" to listOf(523.0, 659.0, 784.0, 988.0, 1174.0),
            "special" to listOf(392.0, 587.0, 784.0, 1174.0),
            "win" to listOf(523.0, 659.0, 784.0, 1046.0, 1318.0),
            "lose" to listOf(440.0, 370.0, 294.0)
        )
        effects.forEach { (name, notes) ->
            val file = File(dir, "$name.wav")
            if (!file.exists()) writeTone(file, notes, 0.105)
            sounds[name] = soundPool.load(file.absolutePath, 1)
        }
        val music = File(dir, "magic_loop.wav")
        if (!music.exists()) writeMusic(music)
        runCatching {
            musicPlayer = MediaPlayer().apply {
                setDataSource(music.absolutePath)
                isLooping = true
                setVolume(0.34f, 0.34f)
                prepare()
            }
        }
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
        if (id in loadedSounds) soundPool.play(id, 0.85f, 0.85f, 1, 0, 1f)
        else queuedPlays[id] = ((queuedPlays[id] ?: 0) + 1).coerceAtMost(3)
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
                val overtone = sin(2.0 * PI * frequency * 2.0 * t) * 0.22
                samples.add(((fundamental + overtone) * fade * 6500.0).toInt().toShort())
            }
            if (index != notes.lastIndex) repeat((rate * 0.012).toInt()) { samples.add(0) }
        }
        writeWav(file, samples.toShortArray(), rate)
    }

    private fun writeMusic(file: File) {
        val rate = 22050
        val seconds = 24
        val samples = ShortArray(rate * seconds)
        // Original, gentle magical arpeggio with a soft bass pulse.
        val melody = doubleArrayOf(523.25, 659.25, 783.99, 659.25, 587.33, 698.46, 880.0, 698.46,
            493.88, 587.33, 739.99, 587.33, 440.0, 554.37, 659.25, 554.37)
        val beat = 0.375
        for (i in samples.indices) {
            val t = i.toDouble() / rate
            val step = ((t / beat).toInt()) % melody.size
            val local = (t % beat) / beat
            val note = melody[step]
            val attack = minOf(1.0, local * 12.0)
            val release = minOf(1.0, (1.0 - local) * 5.0)
            val envelope = attack * release
            val lead = sin(2.0 * PI * note * t) * 0.19 +
                sin(2.0 * PI * note * 2.0 * t) * 0.055
            val bassFreq = note / 4.0
            val bass = sin(2.0 * PI * bassFreq * t) * 0.13
            val pad = sin(2.0 * PI * (note * 1.5) * t) * 0.035
            val fade = minOf(1.0, t / 1.5, (seconds - t) / 1.5)
            samples[i] = ((lead * envelope + bass + pad) * fade * 12500.0).toInt().toShort()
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
