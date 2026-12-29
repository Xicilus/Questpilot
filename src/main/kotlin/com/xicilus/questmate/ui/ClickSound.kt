package com.xicilus.questmate.ui

import java.util.concurrent.Executors
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.Clip
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** The small tick heard when a sliding pill reaches another tab. Made in code, so there is no sound file. */
object ClickSound {
    private const val Rate = 44100

    // Off the UI thread, so opening the sound device never makes a slide stutter.
    private val player = Executors.newSingleThreadExecutor { task -> Thread(task, "click-sound").apply { isDaemon = true } }

    private val clip: Clip? by lazy {
        runCatching {
            // A few milliseconds of tone, then silence: Windows can swallow very short clips.
            val samples = Rate * 70 / 1000
            val data = ByteArray(samples * 2)
            for (i in 0 until samples) {
                val t = i.toDouble() / Rate
                val value = (sin(2 * PI * 1900 * t) * exp(-t * 420) * 0.22 * Short.MAX_VALUE).toInt()
                data[i * 2] = value.toByte()
                data[i * 2 + 1] = (value shr 8).toByte()
            }
            AudioSystem.getClip().apply { open(AudioFormat(Rate.toFloat(), 16, 1, true, false), data, 0, data.size) }
        }.getOrNull()
    }

    fun play() {
        player.execute {
            runCatching {
                clip?.let {
                    it.stop()
                    it.framePosition = 0
                    it.start()
                }
            }
        }
    }
}
