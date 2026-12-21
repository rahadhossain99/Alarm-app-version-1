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

class AlarmRingingService : Service() {

    companion object {
        const val CHANNEL_ID = "glass_alarm_ringing_channel"
        const val NOTIFICATION_ID = 4091
        const val STATUS_NOTIFICATION_ID = 4092
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var autoStopJob: Job? = null
    private var volumeFadeJob: Job? = null
    private var screenOffReceiver: BroadcastReceiver? = null

    private var currentAlarmId: Int = 101
    private var currentLabel: String = "অ্যালার্ম"
    private var currentSnoozeMin: Int = 30
    private var currentDurationMin: Int = 5
    private var currentVibrate: Boolean = true

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val settings = AlarmStore.loadSettings(this)
        currentAlarmId = intent?.getIntExtra(AlarmScheduler.EXTRA_ALARM_ID, 101) ?: 101
        currentLabel = intent?.getStringExtra(AlarmScheduler.EXTRA_ALARM_LABEL) ?: "অ্যালার্ম"
        val timeText = intent?.getStringExtra(AlarmScheduler.EXTRA_ALARM_TIME) ?: ""
        currentSnoozeMin = intent?.getIntExtra(AlarmScheduler.EXTRA_SNOOZE_MINUTES, settings.primarySnoozeMinutes)
            ?: settings.primarySnoozeMinutes
        currentDurationMin = intent?.getIntExtra(AlarmScheduler.EXTRA_RING_DURATION, settings.ringDurationMinutes)
            ?: settings.ringDurationMinutes
        currentVibrate = intent?.getBooleanExtra(AlarmScheduler.EXTRA_VIBRATE, true) ?: true

        createChannel()
        val notification = buildRingingNotification(
            timeText = timeText,
            label = currentLabel,
            primarySnoozeMin = currentSnoozeMin,
            secondarySnoozeMin = settings.secondarySnoozeMinutes,
            ringDurationMin = currentDurationMin
        )
        startForeground(NOTIFICATION_ID, notification)

        startAlarmAudio(settings.selectedRingtoneUri, settings.gradualVolume)
        if (currentVibrate) startVibration()
        registerPowerButtonHandler(settings.powerButtonAction)

        // Auto-stop cleanly after configured ring duration
        autoStopJob?.cancel()
        autoStopJob = serviceScope.launch {
            delay(currentDurationMin.coerceIn(1, 30) * 60_000L)
            stopSelf()
        }

        // Launch clean pure-white full-screen ringing UI
        val ringIntent = Intent(this, AlarmRingActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(AlarmScheduler.EXTRA_ALARM_ID, currentAlarmId)
            putExtra(AlarmScheduler.EXTRA_ALARM_LABEL, currentLabel)
            putExtra(AlarmScheduler.EXTRA_ALARM_TIME, timeText)
            putExtra(AlarmScheduler.EXTRA_SNOOZE_MINUTES, currentSnoozeMin)
            putExtra(AlarmScheduler.EXTRA_RING_DURATION, currentDurationMin)
            putExtra(AlarmScheduler.EXTRA_VIBRATE, currentVibrate)
        }
        runCatching { startActivity(ringIntent) }

        return START_NOT_STICKY
    }

    private fun createChannel() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "অ্যালার্ম নোটিফিকেশন",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "অ্যালার্ম বাজলে নোটিফিকেশন ও কুইক স্নুজ বাটন দেখাবে"
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setSound(null, null) // Audio handled by STREAM_ALARM MediaPlayer
            enableVibration(false)
        }
        nm.createNotificationChannel(channel)
    }

    private fun buildRingingNotification(
        timeText: String,
        label: String,
        primarySnoozeMin: Int,
        secondarySnoozeMin: Int,
        ringDurationMin: Int
    ): Notification {
        val fullScreenIntent = Intent(this, AlarmRingActivity::class.java).apply {
            putExtra(AlarmScheduler.EXTRA_ALARM_ID, currentAlarmId)
            putExtra(AlarmScheduler.EXTRA_ALARM_LABEL, label)
            putExtra(AlarmScheduler.EXTRA_ALARM_TIME, timeText)
            putExtra(AlarmScheduler.EXTRA_SNOOZE_MINUTES, primarySnoozeMin)
            putExtra(AlarmScheduler.EXTRA_RING_DURATION, ringDurationMin)
            putExtra(AlarmScheduler.EXTRA_VIBRATE, currentVibrate)
        }
        val fullScreenPi = PendingIntent.getActivity(
            this,
            9001,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissPi = PendingIntent.getBroadcast(
            this,
            9002,
            Intent(this, AlarmReceiver::class.java).apply {
                action = AlarmScheduler.ACTION_DISMISS_ALARM
                putExtra(AlarmScheduler.EXTRA_ALARM_ID, currentAlarmId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val primarySnoozePi = PendingIntent.getBroadcast(
            this,
            9003,
            Intent(this, AlarmReceiver::class.java).apply {
                action = AlarmScheduler.ACTION_SNOOZE_PRIMARY
                putExtra(AlarmScheduler.EXTRA_ALARM_ID, currentAlarmId)
                putExtra(AlarmScheduler.EXTRA_ALARM_LABEL, label)
                putExtra(AlarmScheduler.EXTRA_SNOOZE_MINUTES, primarySnoozeMin)
                putExtra(AlarmScheduler.EXTRA_RING_DURATION, ringDurationMin)
                putExtra(AlarmScheduler.EXTRA_VIBRATE, currentVibrate)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val secondarySnoozePi = PendingIntent.getBroadcast(
            this,
            9004,
            Intent(this, AlarmReceiver::class.java).apply {
                action = AlarmScheduler.ACTION_SNOOZE_SECONDARY
                putExtra(AlarmScheduler.EXTRA_ALARM_ID, currentAlarmId)
                putExtra(AlarmScheduler.EXTRA_ALARM_LABEL, label)
                putExtra(AlarmScheduler.EXTRA_SNOOZE_MINUTES, secondarySnoozeMin)
                putExtra(AlarmScheduler.EXTRA_RING_DURATION, ringDurationMin)
                putExtra(AlarmScheduler.EXTRA_VIBRATE, currentVibrate)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(if (timeText.isNotBlank()) "$timeText • $label" else label)
            .setContentText("${AlarmFormatters.formatMinutesBn(ringDurationMin)} ধরে বাজবে • নিচে থেকে বন্ধ বা স্নুজ করুন")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setFullScreenIntent(fullScreenPi, true)
            .addAction(0, "বন্ধ করুন", dismissPi)
            .addAction(0, AlarmFormatters.formatSnoozeActionLabel(primarySnoozeMin), primarySnoozePi)

        if (secondarySnoozeMin != primarySnoozeMin) {
            builder.addAction(0, AlarmFormatters.formatSnoozeActionLabel(secondarySnoozeMin), secondarySnoozePi)
        }
        return builder.build()
    }

    private fun startAlarmAudio(uriString: String, gradual: Boolean) {
        stopAudio()
        val uri: Uri = if (uriString.isNotBlank()) {
            Uri.parse(uriString)
        } else {
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        }

        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        runCatching {
            val mp = MediaPlayer().apply {
                setAudioAttributes(attrs)
                setDataSource(this@AlarmRingingService, uri)
                isLooping = true
                prepare()
                if (gradual) setVolume(0.15f, 0.15f) else setVolume(1f, 1f)
                start()
            }
            mediaPlayer = mp
            if (gradual) {
                volumeFadeJob?.cancel()
                volumeFadeJob = serviceScope.launch {
                    for (step in 2..10) {
                        delay(1500L)
                        val v = step / 10f
                        runCatching { mediaPlayer?.setVolume(v, v) }
                    }
                }
            }
        }
    }

    private fun startVibration() {
        vibrator = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        }.getOrNull()

        val pattern = longArrayOf(0L, 450L, 350L, 450L, 900L)
        runCatching {
            vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
        }
    }

    private fun registerPowerButtonHandler(action: PowerButtonAction) {
        if (action == PowerButtonAction.NONE) return
        val rx = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action == Intent.ACTION_SCREEN_OFF) {
                    val broadcastAction = if (action == PowerButtonAction.SNOOZE) {
                        AlarmScheduler.ACTION_SNOOZE_PRIMARY
                    } else {
                        AlarmScheduler.ACTION_DISMISS_ALARM
                    }
                    sendBroadcast(
                        Intent(this@AlarmRingingService, AlarmReceiver::class.java).apply {
                            this.action = broadcastAction
                            putExtra(AlarmScheduler.EXTRA_ALARM_ID, currentAlarmId)
                            putExtra(AlarmScheduler.EXTRA_ALARM_LABEL, currentLabel)
                            putExtra(AlarmScheduler.EXTRA_SNOOZE_MINUTES, currentSnoozeMin)
                            putExtra(AlarmScheduler.EXTRA_RING_DURATION, currentDurationMin)
                            putExtra(AlarmScheduler.EXTRA_VIBRATE, currentVibrate)
                        }
                    )
                }
            }
        }
        screenOffReceiver = rx
        registerReceiver(rx, IntentFilter(Intent.ACTION_SCREEN_OFF))
    }

    private fun stopAudio() {
        volumeFadeJob?.cancel()
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
    }

    override fun onDestroy() {
        autoStopJob?.cancel()
        stopAudio()
        runCatching { vibrator?.cancel() }
        screenOffReceiver?.let { runCatching { unregisterReceiver(it) } }
        serviceScope.cancel()
        super.onDestroy()
    }
}
