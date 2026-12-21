package com.rahat.glassalarm.engine

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.rahat.glassalarm.AlarmRingActivity
import com.rahat.glassalarm.data.AlarmFormatters
import com.rahat.glassalarm.data.AlarmStore
import com.rahat.glassalarm.data.PowerButtonAction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.FileInputStream

class AlarmRingingService : Service() {

    companion object {
        const val CHANNEL_ALARM = "glass_alarm_ring_channel_v2"
        const val CHANNEL_MISSED = "glass_alarm_missed_channel_v2"
        const val NOTIFICATION_ID = 9001
        private const val MISSED_BASE_ID = 9500

        const val ACTION_START = "com.rahat.glassalarm.SERVICE_START"
        const val ACTION_DISMISS = "com.rahat.glassalarm.SERVICE_DISMISS"
        const val ACTION_SNOOZE = "com.rahat.glassalarm.SERVICE_SNOOZE"
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var volumeRampJob: Job? = null
    private var autoStopJob: Job? = null
    private var isScreenOffRegistered = false
    private var ringStartedAtMs = 0L

    private var currentAlarmId = -1
    private var currentLabel = "অ্যালার্ম"
    private var currentTime = ""
    private var currentSnoozeMinutes = 30
    private var currentRingDuration = 5
    private var currentVibrate = true

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != Intent.ACTION_SCREEN_OFF) return
            // Guard against spurious dimming right when alarm begins
            if (System.currentTimeMillis() - ringStartedAtMs < 1500L) return
            val settings = AlarmStore.loadSettings(this@AlarmRingingService)
            when (settings.powerButtonAction) {
                PowerButtonAction.SNOOZE -> performSnooze(currentSnoozeMinutes)
                PowerButtonAction.DISMISS -> stopRinging()
                PowerButtonAction.NONE -> Unit
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannels()
        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_DISMISS -> {
                stopRinging()
                return START_NOT_STICKY
            }
            ACTION_SNOOZE -> {
                val mins = intent.getIntExtra(AlarmScheduler.EXTRA_SNOOZE_MINUTES, currentSnoozeMinutes)
                performSnooze(mins)
                return START_NOT_STICKY
            }
        }

        TonePreviewPlayer.stop()
        val settings = AlarmStore.loadSettings(this)
        currentAlarmId = intent?.getIntExtra(AlarmScheduler.EXTRA_ALARM_ID, -1) ?: -1
        currentLabel = intent?.getStringExtra(AlarmScheduler.EXTRA_ALARM_LABEL) ?: "অ্যালার্ম"
        currentTime = intent?.getStringExtra(AlarmScheduler.EXTRA_ALARM_TIME) ?: ""
        currentSnoozeMinutes = (intent?.getIntExtra(AlarmScheduler.EXTRA_SNOOZE_MINUTES, settings.primarySnoozeMinutes) ?: settings.primarySnoozeMinutes).coerceIn(1, 180)
        currentRingDuration = (intent?.getIntExtra(AlarmScheduler.EXTRA_RING_DURATION, settings.ringDurationMinutes) ?: settings.ringDurationMinutes).coerceIn(1, 30)
        currentVibrate = intent?.getBooleanExtra(AlarmScheduler.EXTRA_VIBRATE, true) ?: true
        ringStartedAtMs = System.currentTimeMillis()

        val notification = buildRingingNotification()
        val baseType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        } else 0
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            AlarmScheduler.canScheduleExact(this)
        ) {
            baseType or ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED
        } else baseType

        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
        } catch (_: SecurityException) {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, baseType)
        }

        if (!isScreenOffRegistered && settings.powerButtonAction != PowerButtonAction.NONE) {
            ContextCompat.registerReceiver(
                this,
                screenOffReceiver,
                IntentFilter(Intent.ACTION_SCREEN_OFF),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            isScreenOffRegistered = true
        }

        startAlarmAudio(settings.selectedRingtoneUri, settings.gradualVolume)
        if (currentVibrate) startVibration()
        scheduleAutoStop()

        return START_NOT_STICKY
    }

    private fun buildRingingNotification(): Notification {
        val fullScreenIntent = Intent(this, AlarmRingActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(AlarmScheduler.EXTRA_ALARM_ID, currentAlarmId)
            putExtra(AlarmScheduler.EXTRA_ALARM_LABEL, currentLabel)
            putExtra(AlarmScheduler.EXTRA_ALARM_TIME, currentTime)
            putExtra(AlarmScheduler.EXTRA_SNOOZE_MINUTES, currentSnoozeMinutes)
        }
        val fullScreenPending = PendingIntent.getActivity(
            this,
            10,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissPending = PendingIntent.getService(
            this,
            11,
            Intent(this, AlarmRingingService::class.java).apply { action = ACTION_DISMISS },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Single dynamic snooze button matching the user's selected interval!
        val snoozePending = PendingIntent.getService(
            this,
            12,
            Intent(this, AlarmRingingService::class.java).apply {
                action = ACTION_SNOOZE
                putExtra(AlarmScheduler.EXTRA_SNOOZE_MINUTES, currentSnoozeMinutes)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val contentText = buildString {
            if (currentTime.isNotBlank()) append("$currentTime • ")
            append("বাজবে ${AlarmFormatters.formatMinutesBn(currentRingDuration)}")
        }

        return NotificationCompat.Builder(this, CHANNEL_ALARM)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(currentLabel)
            .setContentText(contentText)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setFullScreenIntent(fullScreenPending, true)
            .setContentIntent(fullScreenPending)
            .addAction(0, "বন্ধ করুন", dismissPending)
            .addAction(0, AlarmFormatters.formatSnoozeActionLabel(currentSnoozeMinutes), snoozePending)
            .build()
    }

    private fun startAlarmAudio(toneUriStr: String, gradual: Boolean) {
        stopAudio()
        val audioAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val builtIn = AlarmToneCatalog.findBuiltIn(toneUriStr)
        val builtInWav = builtIn?.let { runCatching { ProceduralToneGenerator.getOrCreateWavFileBlocking(this, it.id) }.getOrNull() }
        val fallbackUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        val player = MediaPlayer()
        var preparedOk = false
        runCatching {
            player.setAudioAttributes(audioAttrs)
            if (builtInWav != null && builtInWav.exists()) {
                FileInputStream(builtInWav).use { player.setDataSource(it.fd) }
            } else if (toneUriStr.isNotBlank() && builtIn == null) {
                player.setDataSource(this, Uri.parse(toneUriStr))
            } else {
                player.setDataSource(this, fallbackUri)
            }
            player.isLooping = true
            player.prepare()
            preparedOk = true
        }.onFailure {
            runCatching {
                player.reset()
                player.setAudioAttributes(audioAttrs)
                player.setDataSource(this, fallbackUri)
                player.isLooping = true
                player.prepare()
                preparedOk = true
            }
        }

        if (!preparedOk) {
            runCatching { player.release() }
            return
        }

        mediaPlayer = player
        if (gradual) {
            runCatching {
                player.setVolume(0.18f, 0.18f)
                player.start()
            }.onFailure { return }
            volumeRampJob?.cancel()
            volumeRampJob = serviceScope.launch {
                val steps = 16
                for (i in 1..steps) {
                    delay(1200L)
                    val v = 0.18f + (0.82f * i / steps)
                    runCatching { mediaPlayer?.setVolume(v, v) }
                }
            }
        } else {
            runCatching {
                player.setVolume(1f, 1f)
                player.start()
            }
        }
    }

    private fun startVibration() {
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return
        val pattern = longArrayOf(0, 500, 400, 500, 600)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
            @Suppress("DEPRECATION")
            vib.vibrate(VibrationEffect.createWaveform(pattern, 0), attrs)
        } else {
            @Suppress("DEPRECATION")
            vib.vibrate(pattern, 0)
        }
    }

    private fun scheduleAutoStop() {
        autoStopJob?.cancel()
        autoStopJob = serviceScope.launch {
            delay(currentRingDuration.coerceIn(1, 30) * 60_000L)
            postMissedNotification()
            stopRinging()
        }
    }

    private fun postMissedNotification() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val notif = NotificationCompat.Builder(this, CHANNEL_MISSED)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("মিসড অ্যালার্ম")
            .setContentText("$currentTime • $currentLabel")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        nm.notify(MISSED_BASE_ID + (currentAlarmId and 0xFF), notif)
    }

    private fun performSnooze(minutes: Int) {
        AlarmScheduler.scheduleSnooze(
            context = this,
            alarmId = currentAlarmId,
            label = currentLabel,
            snoozeMinutes = minutes,
            ringDurationMinutes = currentRingDuration,
            vibrate = currentVibrate
        )
        stopRinging()
    }

    private fun stopAudio() {
        volumeRampJob?.cancel()
        volumeRampJob = null
        mediaPlayer?.let { p ->
            runCatching { if (p.isPlaying) p.stop() }
            runCatching { p.release() }
        }
        mediaPlayer = null
    }

    private fun stopRinging() {
        autoStopJob?.cancel()
        autoStopJob = null
        stopAudio()
        runCatching { vibrator?.cancel() }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        if (isScreenOffRegistered) {
            runCatching { unregisterReceiver(screenOffReceiver) }
            isScreenOffRegistered = false
        }
        stopAudio()
        runCatching { vibrator?.cancel() }
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun ensureChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            val ringChannel = NotificationChannel(
                CHANNEL_ALARM,
                "গ্লাস অ্যালার্ম রিংগিং",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "অ্যালার্ম বাজার সময় হাই-প্রায়োরিটি নোটিফিকেশন"
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            val missedChannel = NotificationChannel(
                CHANNEL_MISSED,
                "মিসড অ্যালার্ম",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "অটো-স্টপ হওয়ার পর মিসড অ্যালার্ম সতর্কতা"
            }
            nm.createNotificationChannel(ringChannel)
            nm.createNotificationChannel(missedChannel)
        }
    }
}
