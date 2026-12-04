package com.example.pspxmb

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.media.ToneGenerator
import android.media.AudioManager
import java.io.File

class SoundManager(private val context: Context) {
    private val pool = SoundPool.Builder()
        .setMaxStreams(3)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        ).build()

    private val loaded = mutableMapOf<String, Int>()
    private val tone = ToneGenerator(AudioManager.STREAM_SYSTEM, 35)
    var enabled: Boolean = true

    fun clearCustom() {
        loaded.values.forEach { runCatching { pool.unload(it) } }
        loaded.clear()
    }

    fun loadCustom(key: String, file: File?) {
        if (file == null || !file.isFile) return
        runCatching { loaded[key] = pool.load(file.absolutePath, 1) }
    }

    fun play(key: String) {
        if (!enabled) return
        val soundId = loaded[key]
        if (soundId != null) {
            pool.play(soundId, 0.35f, 0.35f, 1, 0, 1f)
        } else {
            // Original lightweight UI tones, not copied PSP firmware audio.
            val toneType = when (key) {
                "select" -> ToneGenerator.TONE_PROP_ACK
                "back" -> ToneGenerator.TONE_PROP_NACK
                else -> ToneGenerator.TONE_PROP_BEEP
            }
            tone.startTone(toneType, 45)
        }
    }

    fun release() {
        pool.release()
        tone.release()
    }
}
