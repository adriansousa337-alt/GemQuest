package com.gemquest.game

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import android.os.Handler
import android.os.Looper
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.sin

/**
 * Original fantasy audio. Expensive WAV synthesis runs off the UI thread.
 * MediaPlayer uses prepareAsync so the first screen is never blocked by audio.
 */
internal class GameAudio(context: Context) {
    private val appContext = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val soundPool = SoundPool.Builder()
        .setMaxStreams(6)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        ).build()
    private val sounds = mutableMapOf<String, Int>()
    private val loadedSounds = mutableSetOf<Int>()
    private val queuedEffects = ArrayDeque<String>()
    private var musicPlayer: MediaPlayer? = null
    private var musicScene = "menu"
    @Volatile private var musicEnabled = true
    @Volatile private var effectsEnabled = true
    @Volatile private var foreground = true
    @Volatile private var released = false
    private var audioFilesReady = false

    init {
        soundPool.setOnLoadCompleteListener { pool, sampleId, status ->
            if (status == 0 && !released) {
                loadedSounds.add(sampleId)
                val name = sounds.entries.firstOrNull { it.value == sampleId }?.key
                if (name != null) {
                    val queued = synchronized(queuedEffects) { queuedEffects.remove(name) }
                    if (queued && effectsEnabled && foreground) playLoaded(sampleId, name)
                }
            }
        }
        worker.execute {
            val dir = File(appContext.cacheDir, "gemquest_audio_v4").apply { mkdirs() }
            val effects = mapOf(
                "select" to listOf(659.25, 987.77),
                "swap" to listOf(392.00, 523.25, 659.25),
                "match" to listOf(523.25, 659.25, 783.99, 1046.50),
                "cascade" to listOf(523.25, 659.25, 783.99, 987.77, 1174.66, 1396.91),
                "special" to listOf(392.00, 523.25, 659.25, 783.99, 987.77, 1174.66, 1567.98),
                "win" to listOf(523.25, 659.25, 783.99, 987.77, 1174.66, 1318.51, 1567.98),
                "lose" to listOf(392.00, 349.23, 293.66)
            )
            effects.forEach { (name, notes) ->
                val file = File(dir, "${name}_fantasy_v4.wav")
                if (!file.exists()) writeEffect(file, notes, if (name == "select") .075 else .105)
            }
            val scenes = listOf("menu", "game", "victory")
            scenes.forEachIndexed { index, scene ->
                val track = File(dir, "gemquest_${scene}_orchestral_v4.wav")
                if (!track.exists()) writeMusic(track, index)
            }
            if (!released) main.post {
                if (released) return@post
                audioFilesReady = true
                effects.forEach { (name, _) ->
                    val file = File(dir, "${name}_fantasy_v4.wav")
                    sounds[name] = soundPool.load(file.absolutePath, 1)
                }
                loadSceneMusic(dir, musicScene)
            }
        }
    }

    fun setScene(scene: String) {
        val next = if (scene == "game" || scene == "victory") scene else "menu"
        if (next == musicScene) return
        musicScene = next
        if (audioFilesReady && !released) {
            val dir = File(appContext.cacheDir, "gemquest_audio_v4")
            loadSceneMusic(dir, musicScene)
        }
    }

    private fun loadSceneMusic(dir: File, scene: String) {
        if (released) return
        val track = File(dir, "gemquest_${scene}_orchestral_v4.wav")
        runCatching {
            musicPlayer?.setOnPreparedListener(null)
            musicPlayer?.release()
            musicPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
                )
                setDataSource(track.absolutePath)
                isLooping = true
                setVolume(.24f, .24f)
                setOnPreparedListener { player ->
                    if (released) player.release()
                    else if (foreground && musicEnabled) runCatching { player.start() }
                }
                setOnErrorListener { player, _, _ ->
                    runCatching { player.release() }
                    if (musicPlayer === player) musicPlayer = null
                    true
                }
                prepareAsync()
            }
        }
    }

    fun setMusicEnabled(enabled: Boolean) {
        musicEnabled = enabled
        updateMusic()
    }

    fun setEffectsEnabled(enabled: Boolean) {
        effectsEnabled = enabled
        if (!enabled) synchronized(queuedEffects) { queuedEffects.clear() }
    }

    fun play(name: String) {
        if (released || !foreground || !effectsEnabled) return
        val id = sounds[name] ?: return
        if (id in loadedSounds) playLoaded(id, name)
        else synchronized(queuedEffects) {
            if (queuedEffects.size < 2 && name !in queuedEffects) queuedEffects.addLast(name)
        }
    }

    private fun playLoaded(id: Int, name: String) {
        if (released || !foreground || !effectsEnabled) return
        val volume = when (name) {
            "select" -> .12f
            "swap" -> .22f
            "match" -> .30f
            "cascade" -> .34f
            "special", "win" -> .40f
            else -> .22f
        }
        runCatching { soundPool.play(id, volume, volume, 1, 0, 1f) }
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
        worker.shutdownNow()
        main.removeCallbacksAndMessages(null)
        runCatching { musicPlayer?.stop() }
        runCatching { musicPlayer?.release() }
        musicPlayer = null
        runCatching { soundPool.release() }
    }

    private fun writeEffect(file: File, notes: List<Double>, noteSeconds: Double) {
        val rate = 22050
        val samples = mutableListOf<Short>()
        notes.forEachIndexed { index, frequency ->
            val count = (rate * noteSeconds).toInt()
            repeat(count) { i ->
                val t = i.toDouble() / rate
                val attack = minOf(1.0, i / (rate * .004).toDouble())
                val decay = kotlin.math.exp(-t * 8.0)
                val fundamental = sin(2.0 * PI * frequency * t)
                val second = sin(2.0 * PI * frequency * 2.01 * t) * .28
                val third = sin(2.0 * PI * frequency * 3.98 * t) * .10
                val shimmer = sin(2.0 * PI * frequency * 5.02 * t) * .045
                val body = (fundamental + second + third + shimmer) * attack * decay
                samples.add((body * 4700.0).toInt().toShort())
            }
            if (index != notes.lastIndex) repeat((rate * .018).toInt()) { samples.add(0) }
        }
        writeWav(file, samples.toShortArray(), rate)
    }

    private fun writeMusic(file: File, style: Int) {
        val rate = 22050
        val seconds = 32
        val samples = ShortArray(rate * seconds)
        val chords = when (style) {
            1 -> arrayOf(
                doubleArrayOf(220.00, 261.63, 329.63), doubleArrayOf(196.00, 246.94, 293.66),
                doubleArrayOf(174.61, 220.00, 261.63), doubleArrayOf(196.00, 246.94, 293.66)
            )
            2 -> arrayOf(
                doubleArrayOf(261.63, 329.63, 392.00), doubleArrayOf(293.66, 369.99, 440.00),
                doubleArrayOf(329.63, 392.00, 493.88), doubleArrayOf(392.00, 493.88, 587.33)
            )
            else -> arrayOf(
                doubleArrayOf(261.63, 329.63, 392.00), doubleArrayOf(220.00, 261.63, 329.63),
                doubleArrayOf(174.61, 220.00, 261.63), doubleArrayOf(196.00, 246.94, 293.66)
            )
        }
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
        val beat = if (style == 1) .82 else if (style == 2) .72 else 1.08
        for (i in samples.indices) {
            val t = i.toDouble() / rate
            val chord = chords[((t / 8.0).toInt() % chords.size)]
            val localBeat = (t % beat) / beat
            val note = melody[((t / beat).toInt() % melody.size)]
            val attack = minOf(1.0, localBeat * 5.0)
            val release = minOf(1.0, (1.0 - localBeat) * 3.0)
            val pluckEnvelope = attack * release
            val pluck = (sin(2.0 * PI * note * t) * .042 +
                sin(2.0 * PI * note * 2.0 * t) * .012 +
                sin(2.0 * PI * note * 3.0 * t) * .004) * pluckEnvelope
            val pad = chord.sumOf { frequency ->
                sin(2.0 * PI * frequency * t) * .024 +
                    sin(2.0 * PI * frequency * .5 * t) * .009
            } / 3.0
            val bass = sin(2.0 * PI * chord[0] / 2.0 * t) * .022
            val bell = sin(2.0 * PI * melody[((t / (beat * 2.0)).toInt() % melody.size)] * 2.0 * t) *
                .008 * minOf(1.0, localBeat * 4.0)
            val fade = minOf(1.0, t / 1.5, (seconds - t) / 1.5)
            samples[i] = ((pluck + pad + bass + bell) * fade * 12000.0)
                .toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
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
