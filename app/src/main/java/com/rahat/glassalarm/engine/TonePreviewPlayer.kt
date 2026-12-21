package com.rahat.glassalarm.engine

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import com.rahat.glassalarm.data.ToneOption
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.FileInputStream

object TonePreviewPlayer {
    private val lock = Any()
    private var previewPlayer: MediaPlayer? = null
    @Volatile private var generation: Long = 0L

    fun loadAllTones(context: Context): List<ToneOption> {
        val list = mutableListOf<ToneOption>()
        // 1. 6 Gorgeous Built-in Procedural Offline Tones first!
        AlarmToneCatalog.builtInTones.forEach { spec ->
            list.add(
                ToneOption(
                    title = spec.titleBn,
                    uriString = spec.uriString,
                    subtitle = spec.moodBn,
                    category = spec.category,
                    durationLabel = spec.durationLabelBn,
                    accentHex = spec.accentHex,
                    badgeBgHex = spec.badgeBgHex,
                    isBuiltIn = true
                )
            )
        }
        // 2. Device System Alarm Ringtones
        val defaultUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        if (defaultUri != null) {
            list.add(
                ToneOption(
                    title = "ফোন ডিফল্ট অ্যালার্ম",
                    uriString = defaultUri.toString(),
                    subtitle = "সিস্টেম অ্যালার্ম টোন",
                    category = ToneCategory.DEVICE,
                    durationLabel = "সিস্টেম",
                    accentHex = 0xFF00C853,
                    badgeBgHex = 0x2200C853,
                    isBuiltIn = false
                )
            )
        }
        runCatching {
            val rm = RingtoneManager(context).apply { setType(RingtoneManager.TYPE_ALARM) }
            val cursor = rm.cursor
            var count = 0
            while (cursor.moveToNext() && count < 12) {
                val title = cursor.getString(RingtoneManager.TITLE_COLUMN_INDEX) ?: continue
                val uri = rm.getRingtoneUri(cursor.position)?.toString() ?: continue
                if (list.none { it.uriString == uri }) {
                    list.add(
                        ToneOption(
                            title = title,
                            uriString = uri,
                            subtitle = "ডিভাইস অ্যালার্ম",
                            category = ToneCategory.DEVICE,
                            durationLabel = "সিস্টেম",
                            accentHex = 0xFF64748B,
                            badgeBgHex = 0x1F64748B,
                            isBuiltIn = false
                        )
                    )
                    count++
                }
            }
            cursor.close()
        }
        return list
    }

    fun playPreview(
        context: Context,
        uriString: String,
        scope: CoroutineScope,
        onError: () -> Unit = {}
    ) {
        val myGen = synchronized(lock) {
            stopLocked()
            ++generation
        }
        if (uriString.isBlank()) return

        scope.launch(Dispatchers.IO) {
            val builtIn = AlarmToneCatalog.findBuiltIn(uriString)
            val wavFile = builtIn?.let {
                runCatching { ProceduralToneGenerator.getOrCreateWavFile(context, it.id) }.getOrNull()
            }
            withContext(Dispatchers.Main) {
                synchronized(lock) {
                    if (myGen != generation) return@synchronized
                    val attrs = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                    runCatching {
                        val mp = MediaPlayer().apply {
                            setAudioAttributes(attrs)
                            isLooping = true
                            setOnErrorListener { _, _, _ ->
                                stop()
                                onError()
                                true
                            }
                            if (wavFile != null && wavFile.exists()) {
                                FileInputStream(wavFile).use { setDataSource(it.fd) }
                            } else {
                                setDataSource(context, Uri.parse(uriString))
                            }
                            setOnPreparedListener { prepared ->
                                synchronized(lock) {
                                    if (myGen == generation) {
                                        prepared.setVolume(0.90f, 0.90f)
                                        prepared.start()
                                    } else {
                                        releaseQuietly(prepared)
                                    }
                                }
                            }
                            prepareAsync()
                        }
                        previewPlayer = mp
                    }.onFailure { onError() }
                }
            }
        }
    }

    fun stop() = synchronized(lock) { stopLocked() }

    private fun stopLocked() {
        generation++
        val mp = previewPlayer
        previewPlayer = null
        mp?.let(::releaseQuietly)
    }

    private fun releaseQuietly(mp: MediaPlayer) {
        runCatching { mp.setOnPreparedListener(null); mp.setOnErrorListener(null) }
        runCatching { if (mp.isPlaying) mp.stop() }
        runCatching { mp.reset() }
        runCatching { mp.release() }
    }
}
