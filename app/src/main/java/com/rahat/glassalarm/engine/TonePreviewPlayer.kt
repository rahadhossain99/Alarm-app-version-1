package com.rahat.glassalarm.engine

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import com.rahat.glassalarm.data.ToneOption

/**
 * Queries real device alarm tones and plays previews strictly through USAGE_ALARM (STREAM_ALARM)
 * so physical volume buttons control alarm volume directly.
 */
object TonePreviewPlayer {
    private var previewPlayer: MediaPlayer? = null
    private var playingUri: String? = null

    fun loadDeviceAlarmTones(context: Context): List<ToneOption> {
        val list = mutableListOf<ToneOption>()
        val defaultUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        if (defaultUri != null) {
            list.add(ToneOption("ডিফল্ট অ্যালার্ম টোন", defaultUri.toString(), "সিস্টেম অ্যালার্ম"))
        }
        runCatching {
            val rm = RingtoneManager(context).apply { setType(RingtoneManager.TYPE_ALARM) }
            val cursor = rm.cursor
            var count = 0
            while (cursor.moveToNext() && count < 18) {
                val title = cursor.getString(RingtoneManager.TITLE_COLUMN_INDEX) ?: continue
                val uri = rm.getRingtoneUri(cursor.position)?.toString() ?: continue
                if (list.none { it.uriString == uri }) {
                    list.add(ToneOption(title, uri, "অ্যালার্ম সাউন্ড"))
                    count++
                }
            }
            cursor.close()
        }
        if (list.isEmpty()) {
            val fallback = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)?.toString() ?: ""
            list.add(ToneOption("সকালের নরম ঘণ্টা", fallback, "ডিফল্ট"))
        }
        return list
    }

    fun isPlaying(uriString: String): Boolean = playingUri == uriString && previewPlayer?.isPlaying == true

    fun playPreview(context: Context, uriString: String, onFinished: () -> Unit = {}) {
        stop()
        if (uriString.isBlank()) return
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        runCatching {
            val mp = MediaPlayer().apply {
                setAudioAttributes(attrs)
                setDataSource(context, Uri.parse(uriString))
                isLooping = false
                setOnCompletionListener {
                    playingUri = null
                    onFinished()
                }
                prepare()
                start()
            }
            previewPlayer = mp
            playingUri = uriString
        }
    }

    fun stop() {
        runCatching {
            previewPlayer?.stop()
            previewPlayer?.release()
        }
        previewPlayer = null
        playingUri = null
    }
}
