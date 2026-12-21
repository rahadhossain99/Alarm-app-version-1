package com.rahat.glassalarm.engine

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh
import kotlin.random.Random

enum class ToneCategory(val labelBn: String) {
    ALL("সব"),
    MELODY("মেলোডি"),
    CALM("শান্ত"),
    CLASSIC("ক্লাসিক"),
    DEVICE("ফোন")
}

data class BuiltInToneSpec(
    val id: String,
    val titleBn: String,
    val moodBn: String,
    val durationLabelBn: String,
    val category: ToneCategory,
    val accentHex: Long,
    val badgeBgHex: Long
) {
    val uriString: String get() = "glassalarm://tone/$id"
}

object AlarmToneCatalog {
    const val SCHEME = "glassalarm"
    const val HOST = "tone"
    const val CACHE_VERSION = 1

    val builtInTones: List<BuiltInToneSpec> = listOf(
        BuiltInToneSpec("sunrise_chimes", "ভোরের ঘণ্টা", "স্নিগ্ধ সকাল ও উজ্জ্বল ঘণ্টাধ্বনি", "১০ সে. • লুপ", ToneCategory.MELODY, 0xFFF5B942, 0x26F5B942),
        BuiltInToneSpec("soft_piano", "শান্ত পিয়ানো", "নরম ও উষ্ণ পিয়ানো আর্পেজিও", "১২ সে. • লুপ", ToneCategory.MELODY, 0xFF60A5FA, 0x2660A5FA),
        BuiltInToneSpec("crystal_drops", "ক্রিস্টাল ড্রপ", "স্বচ্ছ ও প্রশান্ত জলবিন্দুর সুর", "১০ সে. • লুপ", ToneCategory.CALM, 0xFF2DD4BF, 0x262DD4BF),
        BuiltInToneSpec("gentle_breeze", "মৃদু বাতাস", "হালকা বাতাসের মতো কোমল প্যাড", "১২ সে. • লুপ", ToneCategory.CALM, 0xFF34D399, 0x2634D399),
        BuiltInToneSpec("morning_acoustic", "সকালের সুর", "আকুস্টিক গিটারের প্রাণবন্ত সুর", "৯.৬ সে. • লুপ", ToneCategory.MELODY, 0xFFFB923C, 0x26FB923C),
        BuiltInToneSpec("warm_classic", "ক্লাসিক সোনালি", "আধুনিক ও আরামদায়ক ক্লাসিক অ্যালার্ম", "৪ সে. • লুপ", ToneCategory.CLASSIC, 0xFFA78BFA, 0x26A78BFA),
        // v2.5.0 additions. One restrained accent for all of them: iOS Clock
        // orange #FF9500 (badge at the same 15% alpha as the older tones),
        // no per-tone pastel colours.
        BuiltInToneSpec("dawn_light", "ভোরের আলো", "নরম উঠতি আর্পেজিওতে ধীরে জাগা সকাল", "১২ সে. • লুপ", ToneCategory.MELODY, 0xFFFF9500, 0x26FF9500),
        BuiltInToneSpec("dew_drops", "শিশির", "পাতায় ঝরে পড়া হালকা ঘণ্টা-বিন্দুর সুর", "১০ সে. • লুপ", ToneCategory.CALM, 0xFFFF9500, 0x26FF9500),
        BuiltInToneSpec("river_flow", "নদীর স্রোত", "শান্ত প্যাড আর ঢেউয়ের মতো বয়ে চলা সুর", "১২ সে. • লুপ", ToneCategory.CALM, 0xFFFF9500, 0x26FF9500),
        BuiltInToneSpec("dawn_bell", "প্রভাতী ঘণ্টা", "গভীর ও গম্ভীর ঘণ্টার দীর্ঘ অনুরণন", "১২ সে. • লুপ", ToneCategory.CLASSIC, 0xFFFF9500, 0x26FF9500),
        BuiltInToneSpec("bird_song", "পাখির ডাক", "ভোরের পাখির হালকা ও মিষ্টি ডাক", "১০ সে. • লুপ", ToneCategory.MELODY, 0xFFFF9500, 0x26FF9500)
    )

    val defaultTone: BuiltInToneSpec = builtInTones.first()

    fun findBuiltIn(uriString: String?): BuiltInToneSpec? {
        if (uriString.isNullOrBlank()) return null
        val uri = Uri.parse(uriString)
        if (uri.scheme != SCHEME || uri.host != HOST) return null
        val id = uri.lastPathSegment ?: return null
        return builtInTones.firstOrNull { it.id == id }
    }
}

/**
 * Pure Kotlin offline 44.1 kHz 16-bit mono PCM WAV synthesizer.
 * Stores WAV files in Device-Protected filesDir/tones/ (survives OS cache clears AND Direct Boot!).
 */
object ProceduralToneGenerator {
    const val SAMPLE_RATE = 44_100
    private const val TWO_PI = 2.0 * PI
    private val cacheMutex = Mutex()

    private fun tonesDir(context: Context): File {
        val deCtx = context.applicationContext.createDeviceProtectedStorageContext()
        return File(deCtx.filesDir, "tones").apply { mkdirs() }
    }

    fun getOrCreateWavFileBlocking(context: Context, toneId: String): File {
        val safeId = toneId.replace(Regex("[^a-zA-Z0-9_-]"), "")
        val dir = tonesDir(context)
        val target = File(dir, "${safeId}_v${AlarmToneCatalog.CACHE_VERSION}.wav")
        if (target.exists() && target.length() > 44L) return target
        val samples = synthesize(safeId)
        finalizeBuffer(samples, 0.88)
        val tmp = File(dir, "$safeId.tmp")
        writeWav16BitMono(tmp, samples, SAMPLE_RATE)
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
        return target
    }

    suspend fun getOrCreateWavFile(context: Context, toneId: String): File =
        withContext(Dispatchers.IO) {
            cacheMutex.withLock { getOrCreateWavFileBlocking(context, toneId) }
        }

    private fun synthesize(toneId: String): DoubleArray = when (toneId) {
        "sunrise_chimes" -> genSunriseChimes()
        "soft_piano" -> genSoftPiano()
        "crystal_drops" -> genCrystalDrops()
        "gentle_breeze" -> genGentleBreeze()
        "morning_acoustic" -> genMorningAcoustic()
        "warm_classic" -> genWarmClassic()
        "dawn_light" -> genDawnLight()
        "dew_drops" -> genDewDrops()
        "river_flow" -> genRiverFlow()
        "dawn_bell" -> genDawnBell()
        "bird_song" -> genBirdSong()
        else -> genSunriseChimes()
    }

    private fun genSunriseChimes(): DoubleArray {
        val total = (10.0 * SAMPLE_RATE).toInt()
        val buf = DoubleArray(total)
        val beat = 0.625
        val notes = listOf(
            0.0 to 587.33, 1.0 to 739.99, 2.0 to 880.00, 3.0 to 1174.66, 3.5 to 987.77,
            4.0 to 392.00, 5.0 to 493.88, 6.0 to 587.33, 7.0 to 880.00, 7.5 to 739.99,
            8.0 to 493.88, 9.0 to 587.33, 10.0 to 739.99, 11.0 to 987.77,
            12.0 to 440.00, 13.0 to 659.25, 14.0 to 739.99, 15.0 to 880.00
        )
        for ((b, f) in notes) {
            val start = (b * beat * SAMPLE_RATE).toInt()
            val dur = (3.8 * SAMPLE_RATE).toInt()
            for (i in 0 until dur) {
                val t = i.toDouble() / SAMPLE_RATE
                val att = (t / 0.004).coerceIn(0.0, 1.0)
                val vib = if (t > 0.15) 1.5 * sin(TWO_PI * 5.2 * t) else 0.0
                val s = 0.55 * sin(TWO_PI * (f + vib) * t) * exp(-t / 1.60) +
                    0.25 * sin(TWO_PI * (f * 2.002) * t) * exp(-t / 0.90) +
                    0.13 * sin(TWO_PI * (f * 2.756) * t) * exp(-t / 0.45) +
                    0.07 * sin(TWO_PI * (f * 4.070) * t) * exp(-t / 0.22)
                buf[(start + i) % total] += 0.38 * att * s
            }
        }
        applyCircularDelay(buf, (0.28 * SAMPLE_RATE).toInt(), 0.20)
        return buf
    }

    private fun genSoftPiano(): DoubleArray {
        val total = (12.0 * SAMPLE_RATE).toInt()
        val buf = DoubleArray(total)
        val beat = 0.75
        val chords = listOf(
            0.0 to doubleArrayOf(261.63, 392.00, 493.88, 659.25, 392.00, 659.25),
            4.0 to doubleArrayOf(220.00, 329.63, 392.00, 523.25, 329.63, 523.25),
            8.0 to doubleArrayOf(174.61, 261.63, 329.63, 440.00, 261.63, 440.00),
            12.0 to doubleArrayOf(196.00, 293.66, 329.63, 493.88, 293.66, 392.00)
        )
        val stiffness = 0.00035
        for ((barBeat, freqs) in chords) {
            freqs.forEachIndexed { idx, f0 ->
                val step = if (idx == 0) 0.0 else idx * 0.5
                val start = ((barBeat + step) * beat * SAMPLE_RATE).toInt()
                val dur = (3.6 * SAMPLE_RATE).toInt()
                val amp = if (idx == 0) 0.42 else 0.30
                for (i in 0 until dur) {
                    val t = i.toDouble() / SAMPLE_RATE
                    val att = (t / 0.008).coerceIn(0.0, 1.0)
                    var s = 0.0
                    for (k in 1..6) {
                        val fk = k * f0 * sqrt(1.0 + stiffness * k * k)
                        val ak = 1.0 / k.toDouble().pow(1.55)
                        val tau = 2.2 / (1.0 + 0.55 * (k - 1))
                        s += ak * sin(TWO_PI * fk * t) * exp(-t / tau)
                    }
                    val unison = 0.18 * sin(TWO_PI * (f0 + 0.35) * t) * exp(-t / 2.0)
                    buf[(start + i) % total] += amp * att * (s * 0.72 + unison)
                }
            }
        }
        applyCircularDelay(buf, (0.173 * SAMPLE_RATE).toInt(), 0.15)
        return buf
    }

    private fun genCrystalDrops(): DoubleArray {
        val total = (10.0 * SAMPLE_RATE).toInt()
        val buf = DoubleArray(total)
        val beat = 0.625
        val pattern = listOf(
            0.0 to 698.46, 0.75 to 880.00, 1.5 to 1046.50, 2.5 to 1174.66,
            4.0 to 783.99, 5.0 to 1046.50, 6.25 to 880.00, 7.0 to 659.25,
            8.0 to 523.25, 9.0 to 698.46, 10.0 to 880.00, 11.25 to 1046.50,
            12.0 to 1174.66, 13.0 to 1046.50, 14.0 to 783.99, 15.0 to 659.25
        )
        for ((b, f0) in pattern) {
            val start = (b * beat * SAMPLE_RATE).toInt()
            val dur = (2.0 * SAMPLE_RATE).toInt()
            for (i in 0 until dur) {
                val t = i.toDouble() / SAMPLE_RATE
                val att = (t / 0.003).coerceIn(0.0, 1.0)
                val phase = TWO_PI * f0 * (t + 0.06 * 0.018 * (exp(-t / 0.018) - 1.0))
                val s = sin(phase) * exp(-t / 0.65) +
                    0.18 * sin(2.0 * phase) * exp(-t / 0.35) +
                    0.12 * sin(3.0 * phase) * exp(-t / 0.09)
                buf[(start + i) % total] += 0.36 * att * s
            }
        }
        applyCircularDelay(buf, (0.234 * SAMPLE_RATE).toInt(), 0.30)
        applyCircularDelay(buf, (0.468 * SAMPLE_RATE).toInt(), 0.16)
        return buf
    }

    private fun genGentleBreeze(): DoubleArray {
        val total = (12.0 * SAMPLE_RATE).toInt()
        val buf = DoubleArray(total)
        val rng = Random(2026)
        val chords = listOf(
            0.0 to doubleArrayOf(174.61, 220.00, 261.63, 329.63, 392.00),
            6.0 to doubleArrayOf(130.81, 196.00, 246.94, 293.66, 329.63)
        )
        val detunes = doubleArrayOf(-0.0023, 0.0, 0.0023)
        for ((startSec, freqs) in chords) {
            val start = (startSec * SAMPLE_RATE).toInt()
            val len = (8.0 * SAMPLE_RATE).toInt()
            for (i in 0 until len) {
                val u = i.toDouble() / len
                val env = 0.5 * (1.0 - cos(TWO_PI * u))
                val t = i.toDouble() / SAMPLE_RATE
                var sum = 0.0
                for (f in freqs) {
                    for (d in detunes) {
                        val fd = f * (1.0 + d)
                        sum += sin(TWO_PI * fd * t) + 0.25 * sin(TWO_PI * 2.0 * fd * t) + 0.08 * sin(TWO_PI * 3.0 * fd * t)
                    }
                }
                buf[(start + i) % total] += 0.055 * env * sum
            }
        }
        var lp = 0.0
        for (i in 0 until total) {
            val t = i.toDouble() / SAMPLE_RATE
            val white = rng.nextDouble() * 2.0 - 1.0
            lp += 0.032 * (white - lp)
            val lfo = 0.55 + 0.45 * sin(TWO_PI * (2.0 / 12.0) * t)
            buf[i] += 0.065 * lp * lfo
        }
        return buf
    }

    private fun genMorningAcoustic(): DoubleArray {
        val total = (9.6 * SAMPLE_RATE).toInt()
        val buf = DoubleArray(total)
        val beat = 0.6
        val rng = Random(777)
        val pattern = listOf(
            0.0 to 196.00, 0.5 to 293.66, 1.0 to 392.00, 1.5 to 493.88, 2.0 to 392.00, 2.5 to 587.33, 3.0 to 493.88, 3.5 to 293.66,
            4.0 to 164.81, 4.5 to 246.94, 5.0 to 392.00, 5.5 to 493.88, 6.0 to 293.66, 6.5 to 493.88, 7.0 to 392.00, 7.5 to 246.94,
            8.0 to 130.81, 8.5 to 261.63, 9.0 to 329.63, 9.5 to 493.88, 10.0 to 392.00, 10.5 to 493.88, 11.0 to 329.63, 11.5 to 261.63,
            12.0 to 146.83, 12.5 to 293.66, 13.0 to 392.00, 13.5 to 440.00, 14.0 to 369.99, 14.5 to 440.00, 15.0 to 587.33, 15.5 to 440.00
        )
        for ((b, f0) in pattern) {
            val start = (b * beat * SAMPLE_RATE).toInt()
            val nDelay = (SAMPLE_RATE / f0).roundToInt().coerceAtLeast(2)
            val delayLine = DoubleArray(nDelay)
            var prev = 0.0
            for (k in 0 until nDelay) {
                val x = rng.nextDouble() * 2.0 - 1.0
                prev = 0.45 * x + 0.55 * prev
                delayLine[k] = prev
            }
            val dur = (2.2 * SAMPLE_RATE).toInt()
            val damping = if (f0 < 220.0) 0.9965 else 0.9945
            var ptr = 0
            var bodyLp = 0.0
            for (i in 0 until dur) {
                val curr = delayLine[ptr]
                val next = delayLine[(ptr + 1) % nDelay]
                delayLine[ptr] = damping * 0.5 * (curr + next)
                ptr = (ptr + 1) % nDelay
                bodyLp += 0.32 * (curr - bodyLp)
                val att = (i / (0.0025 * SAMPLE_RATE)).coerceIn(0.0, 1.0)
                buf[(start + i) % total] += 0.45 * att * bodyLp
            }
        }
        return buf
    }

    private fun genWarmClassic(): DoubleArray {
        val total = (4.0 * SAMPLE_RATE).toInt()
        val buf = DoubleArray(total)
        val beat = 0.5
        val hits = listOf(0.0 to 440.00, 0.45 to 554.37, 0.90 to 659.25, 4.0 to 440.00, 4.45 to 554.37, 4.90 to 880.00)
        for ((b, f) in hits) {
            val start = (b * beat * SAMPLE_RATE).toInt()
            val dur = (0.85 * SAMPLE_RATE).toInt()
            for (i in 0 until dur) {
                val t = i.toDouble() / SAMPLE_RATE
                val att = (t / 0.005).coerceIn(0.0, 1.0)
                val s = (0.72 * sin(TWO_PI * f * t) + 0.19 * sin(TWO_PI * 2.0 * f * t) * exp(-t / 0.22) + 0.09 * sin(TWO_PI * 3.0 * f * t) * exp(-t / 0.14)) * exp(-t / 0.28)
                buf[(start + i) % total] += 0.52 * att * s
            }
        }
        applyCircularDelay(buf, (0.14 * SAMPLE_RATE).toInt(), 0.12)
        return buf
    }

    /**
     * ভোরের আলো — a slow rising arpeggio (Cmaj9 → Am9 → Fmaj9 → Gadd9),
     * each bar climbing a little higher than the last, over a soft root.
     * Warm sine harmonics only, so it stays distinct from the piano's stiff
     * string partials and the chimes' inharmonic bell partials. Note tails
     * wrap around the loop point, so the seam has no click.
     */
    private fun genDawnLight(): DoubleArray {
        val total = (12.0 * SAMPLE_RATE).toInt()
        val buf = DoubleArray(total)
        val beat = 0.75
        val roots = listOf(0.0 to 130.81, 4.0 to 110.00, 8.0 to 174.61, 12.0 to 196.00)
        val arpeggio = listOf(
            0.0 to 329.63, 1.0 to 392.00, 2.0 to 493.88, 3.0 to 587.33,
            4.0 to 329.63, 5.0 to 440.00, 6.0 to 523.25, 7.0 to 659.25,
            8.0 to 349.23, 9.0 to 440.00, 10.0 to 523.25, 11.0 to 698.46,
            12.0 to 392.00, 13.0 to 493.88, 14.0 to 587.33, 15.0 to 783.99
        )
        for ((b, f) in roots) {
            val start = (b * beat * SAMPLE_RATE).toInt()
            val dur = (3.4 * SAMPLE_RATE).toInt()
            for (i in 0 until dur) {
                val t = i.toDouble() / SAMPLE_RATE
                val att = (t / 0.020).coerceIn(0.0, 1.0)
                val s = sin(TWO_PI * f * t) * exp(-t / 1.90) +
                    0.30 * sin(TWO_PI * 2.0 * f * t) * exp(-t / 1.10)
                buf[(start + i) % total] += 0.20 * att * s
            }
        }
        for ((b, f) in arpeggio) {
            val start = (b * beat * SAMPLE_RATE).toInt()
            val dur = (3.0 * SAMPLE_RATE).toInt()
            for (i in 0 until dur) {
                val t = i.toDouble() / SAMPLE_RATE
                val att = (t / 0.012).coerceIn(0.0, 1.0)
                val s = sin(TWO_PI * f * t) * exp(-t / 1.40) +
                    0.32 * sin(TWO_PI * 2.0 * f * t) * exp(-t / 0.80) +
                    0.10 * sin(TWO_PI * 3.0 * f * t) * exp(-t / 0.45)
                buf[(start + i) % total] += 0.32 * att * s
            }
        }
        applyCircularDelay(buf, (0.375 * SAMPLE_RATE).toInt(), 0.14)
        return buf
    }

    /**
     * শিশির — sparse dew droplets: only seven soft bell drops in ten
     * seconds, each pitch gliding gently upward as it lands (the phase
     * integral of a decaying frequency offset), with a quiet octave below
     * for body so the peak-normalised drops never sound piercing.
     */
    private fun genDewDrops(): DoubleArray {
        val total = (10.0 * SAMPLE_RATE).toInt()
        val buf = DoubleArray(total)
        val drops = listOf(
            0.0 to 1046.50, 1.3 to 1318.51, 2.7 to 987.77, 4.1 to 1396.91,
            5.6 to 1174.66, 7.0 to 1318.51, 8.4 to 880.00
        )
        for ((startSec, f0) in drops) {
            val start = (startSec * SAMPLE_RATE).toInt()
            val dur = (2.4 * SAMPLE_RATE).toInt()
            for (i in 0 until dur) {
                val t = i.toDouble() / SAMPLE_RATE
                val att = (t / 0.006).coerceIn(0.0, 1.0)
                // Frequency starts 5% low and settles up to f0 within ~40 ms.
                val phase = TWO_PI * f0 * (t + 0.05 * 0.04 * (exp(-t / 0.04) - 1.0))
                val s = sin(phase) * exp(-t / 0.60) +
                    0.35 * sin(0.5 * phase) * exp(-t / 0.85) +
                    0.08 * sin(2.0 * phase) * exp(-t / 0.30) +
                    0.05 * sin(2.756 * phase) * exp(-t / 0.18)
                buf[(start + i) % total] += 0.34 * att * s
            }
        }
        applyCircularDelay(buf, (0.31 * SAMPLE_RATE).toInt(), 0.16)
        return buf
    }

    /**
     * নদীর স্রোত — a calm pad (Dmaj9 → Gmaj9) whose voices swell at
     * different rates, over a low filtered-noise "current". Every LFO runs
     * a whole number of cycles per loop and the noise is low-passed around
     * the ring until it is periodic, so the loop seam is seamless. The
     * raised-cosine chord swells keep the crest factor in the same range
     * as the other tones, so peak normalisation does not make it louder.
     */
    private fun genRiverFlow(): DoubleArray {
        val total = (12.0 * SAMPLE_RATE).toInt()
        val buf = DoubleArray(total)
        val chords = listOf(
            0.0 to doubleArrayOf(146.83, 220.00, 329.63, 369.99, 277.18),
            6.0 to doubleArrayOf(196.00, 246.94, 293.66, 440.00, 369.99)
        )
        for ((startSec, freqs) in chords) {
            val start = (startSec * SAMPLE_RATE).toInt()
            val len = (8.0 * SAMPLE_RATE).toInt()
            freqs.forEachIndexed { idx, f ->
                val cycles = 2.0 + idx
                for (i in 0 until len) {
                    val u = i.toDouble() / len
                    val chordEnv = 0.5 * (1.0 - cos(TWO_PI * u))
                    val pos = (start + i) % total
                    val globalT = pos.toDouble() / SAMPLE_RATE
                    val swell = 0.78 + 0.22 * sin(TWO_PI * cycles * globalT / 12.0 + idx * 1.3)
                    val t = i.toDouble() / SAMPLE_RATE
                    val s = sin(TWO_PI * f * t) + 0.18 * sin(TWO_PI * 2.0 * f * t)
                    buf[pos] += 0.085 * chordEnv * swell * s
                }
            }
        }
        val rng = Random(4242)
        val raw = DoubleArray(total) { rng.nextDouble() * 2.0 - 1.0 }
        val noise = DoubleArray(total)
        var lp = 0.0
        repeat(3) {
            for (i in 0 until total) {
                lp += 0.025 * (raw[i] - lp)
                noise[i] = lp
            }
        }
        for (i in 0 until total) {
            val t = i.toDouble() / SAMPLE_RATE
            val wave = 0.60 + 0.40 * sin(TWO_PI * 2.0 * t / 12.0 - PI / 2.0)
            buf[i] += 0.10 * noise[i] * wave
        }
        return buf
    }

    /**
     * প্রভাতী ঘণ্টা — three deep bell strikes (G3 → A3 → B3) with true bell
     * partials: hum, prime, minor-third tierce, quint and nominal, each
     * decaying at its own rate. Long tails wrap around the loop point.
     */
    private fun genDawnBell(): DoubleArray {
        val total = (12.0 * SAMPLE_RATE).toInt()
        val buf = DoubleArray(total)
        val strikes = listOf(0.0 to 196.00, 4.0 to 220.00, 8.0 to 246.94)
        // ratio, amplitude, decay tau (seconds)
        val partials = listOf(
            doubleArrayOf(0.50, 0.55, 3.20),
            doubleArrayOf(1.00, 1.00, 2.60),
            doubleArrayOf(1.19, 0.42, 1.70),
            doubleArrayOf(1.50, 0.30, 1.30),
            doubleArrayOf(2.00, 0.48, 1.10),
            doubleArrayOf(2.74, 0.20, 0.55),
            doubleArrayOf(3.76, 0.11, 0.32),
            doubleArrayOf(5.43, 0.05, 0.16)
        )
        for ((startSec, f0) in strikes) {
            val start = (startSec * SAMPLE_RATE).toInt()
            val dur = (5.0 * SAMPLE_RATE).toInt()
            for (i in 0 until dur) {
                val t = i.toDouble() / SAMPLE_RATE
                val att = (t / 0.003).coerceIn(0.0, 1.0)
                var s = 0.0
                for (p in partials) {
                    s += p[1] * sin(TWO_PI * p[0] * f0 * t) * exp(-t / p[2])
                }
                buf[(start + i) % total] += 0.34 * att * s
            }
        }
        applyCircularDelay(buf, (0.42 * SAMPLE_RATE).toInt(), 0.08)
        return buf
    }

    /**
     * পাখির ডাক — short bird chirps in little phrases with rests between
     * them. Each chirp is a linear frequency sweep integrated into phase
     * (so there are no phase jumps) under a sin² envelope that starts and
     * ends at exactly zero, which keeps every chirp and the loop click-free.
     * The range stays under 3 kHz so it reads as gentle, not shrill.
     */
    private fun genBirdSong(): DoubleArray {
        val total = (10.0 * SAMPLE_RATE).toInt()
        val buf = DoubleArray(total)
        // start (s), from Hz, to Hz, duration (s)
        val chirps = listOf(
            doubleArrayOf(0.00, 2050.0, 2750.0, 0.18),
            doubleArrayOf(0.28, 2550.0, 2250.0, 0.14),
            doubleArrayOf(0.55, 2100.0, 2950.0, 0.22),
            doubleArrayOf(1.45, 1850.0, 2450.0, 0.16),
            doubleArrayOf(1.73, 2450.0, 2100.0, 0.12),
            doubleArrayOf(1.97, 2300.0, 2900.0, 0.20),
            doubleArrayOf(3.25, 2000.0, 2700.0, 0.18),
            doubleArrayOf(3.55, 2700.0, 2350.0, 0.14),
            doubleArrayOf(4.85, 1800.0, 2400.0, 0.16),
            doubleArrayOf(5.13, 2400.0, 2850.0, 0.18),
            doubleArrayOf(5.43, 2850.0, 2550.0, 0.14),
            doubleArrayOf(6.85, 2100.0, 2750.0, 0.18),
            doubleArrayOf(7.15, 2550.0, 2200.0, 0.12),
            doubleArrayOf(8.35, 1950.0, 2600.0, 0.20),
            doubleArrayOf(8.67, 2600.0, 2300.0, 0.16)
        )
        for (c in chirps) {
            val start = (c[0] * SAMPLE_RATE).toInt()
            val durSec = c[3]
            val dur = (durSec * SAMPLE_RATE).toInt()
            for (i in 0 until dur) {
                val t = i.toDouble() / SAMPLE_RATE
                val u = i.toDouble() / dur
                val env = sin(PI * u)
                val phase = TWO_PI * (c[1] * t + 0.5 * (c[2] - c[1]) * t * t / durSec)
                val s = sin(phase) + 0.14 * sin(2.0 * phase)
                buf[(start + i) % total] += 0.42 * env * env * s
            }
        }
        applyCircularDelay(buf, (0.24 * SAMPLE_RATE).toInt(), 0.12)
        return buf
    }

    private fun applyCircularDelay(buf: DoubleArray, delaySamples: Int, gain: Double) {
        val n = buf.size
        val copy = buf.copyOf()
        for (i in 0 until n) {
            buf[i] += gain * copy[(i - delaySamples + n) % n]
        }
    }

    private fun finalizeBuffer(buf: DoubleArray, targetPeak: Double) {
        val mean = buf.average()
        val drive = 1.35
        val normDrive = tanh(drive)
        var maxAbs = 1e-9
        for (i in buf.indices) {
            val v = tanh((buf[i] - mean) * drive) / normDrive
            buf[i] = v
            val a = abs(v)
            if (a > maxAbs) maxAbs = a
        }
        val scale = targetPeak / maxAbs
        for (i in buf.indices) buf[i] = (buf[i] * scale).coerceIn(-1.0, 1.0)
    }

    private fun writeWav16BitMono(file: File, samples: DoubleArray, sampleRate: Int) {
        val dataSize = samples.size * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray())
            putInt(36 + dataSize)
            put("WAVE".toByteArray())
            put("fmt ".toByteArray())
            putInt(16)
            putShort(1)
            putShort(1)
            putInt(sampleRate)
            putInt(sampleRate * 2)
            putShort(2)
            putShort(16)
            put("data".toByteArray())
            putInt(dataSize)
        }.array()

        BufferedOutputStream(FileOutputStream(file), 65_536).use { out ->
            out.write(header)
            val pcm = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN)
            for (s in samples) pcm.putShort((s * Short.MAX_VALUE).roundToInt().toShort())
            out.write(pcm.array())
        }
    }
}
