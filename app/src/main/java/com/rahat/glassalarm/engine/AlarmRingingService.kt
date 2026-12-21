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
import com.rahat.glassalarm.data.AlarmSettings
import com.rahat.glassalarm.data.AlarmStore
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

        /**
         * Fixed primary snooze: power button, volume keys, the notification
         * action and the main ringing-screen button always snooze exactly
         * this long, whatever older saved settings say.
         */
        const val FIXED_SNOOZE_MINUTES = 5

        /** The only snooze lengths the engine accepts (5 primary, 10/20/30 ringing-screen choices). */
        val ALLOWED_SNOOZE_MINUTES = setOf(5, 10, 20, 30)
    }

    /** Everything needed to ring one alarm; queued alarms wait in this form. */
    private data class RingRequest(
        val alarmId: Int,
        val label: String,
        val time: String,
        val ringDurationMinutes: Int,
        val vibrate: Boolean,
        val snoozeCount: Int
    )

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var volumeRampJob: Job? = null
    private var vibrationJob: Job? = null
    private var autoStopJob: Job? = null
    private var isScreenOffRegistered = false
    private var ringStartedAtMs = 0L

    private var isRinging = false
    private var currentAlarmId = -1
    private var currentLabel = "অ্যালার্ম"
    private var currentTime = ""
    private var currentRingDuration = 5
    private var currentVibrate = true
    private var currentSnoozeCount = 0
    private var currentMaxSnoozeCount = 3

    // Alarms that fired while another was already ringing; they ring in
    // arrival order once the current one is dismissed, snoozed or auto-stops,
    // so a second alarm at the same minute is never silently lost.
    private val ringQueue = mutableListOf<RingRequest>()

    /**
     * Power button while ringing: the screen going off always snoozes for
     * the fixed [FIXED_SNOOZE_MINUTES] minutes — this is fixed behaviour,
     * not a setting. Full dismissal is the slide-to-stop on screen (or the
     * notification's dismiss action). If the snooze limit is already
     * reached, [performSnooze] refuses and the alarm keeps ringing.
     */
    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != Intent.ACTION_SCREEN_OFF) return
            // Guard against spurious dimming right when alarm begins
            if (System.currentTimeMillis() - ringStartedAtMs < 1500L) return
            performSnooze(FIXED_SNOOZE_MINUTES)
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
                if (isRinging) dismissCurrent() else stopRingingService()
                return START_NOT_STICKY
            }
            ACTION_SNOOZE -> {
                if (isRinging) {
                    // Default (power/volume/notification) is the fixed 5;
                    // only the ringing screen's 10/20/30 choices (and the
                    // notification's 30) pass more.
                    val mins = intent.getIntExtra(
                        AlarmScheduler.EXTRA_SNOOZE_MINUTES,
                        FIXED_SNOOZE_MINUTES
                    )
                    performSnooze(mins)
                }
                return START_NOT_STICKY
            }
        }

        if (intent == null) return START_NOT_STICKY

        val settings = AlarmStore.loadSettings(this)
        val request = RingRequest(
            alarmId = intent.getIntExtra(AlarmScheduler.EXTRA_ALARM_ID, -1),
            label = AlarmScheduler.stripSnoozeSuffix(
                intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_LABEL) ?: "অ্যালার্ম"
            ),
            time = intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_TIME) ?: "",
            // Any snooze-minutes extra on the trigger is ignored: the next
            // snooze length is decided when the user snoozes (fixed 5, or
            // the ringing screen's 10/20/30 choice), never by a saved value.
            ringDurationMinutes = intent.getIntExtra(
                AlarmScheduler.EXTRA_RING_DURATION,
                settings.ringDurationMinutes
            ).coerceIn(1, 30),
            vibrate = intent.getBooleanExtra(AlarmScheduler.EXTRA_VIBRATE, true),
            snoozeCount = intent.getIntExtra(AlarmScheduler.EXTRA_SNOOZE_COUNT, 0).coerceAtLeast(0)
        )

        if (isRinging) {
            // Another alarm fired while this one is ringing: queue it instead
            // of replacing (and losing) either alarm. A duplicate start for
            // the alarm already ringing is ignored.
            if (request.alarmId != currentAlarmId) {
                ringQueue.removeAll { it.alarmId == request.alarmId }
                ringQueue.add(request)
                refreshRingingNotification()
            }
            return START_NOT_STICKY
        }

        startRinging(request, settings)
        return START_NOT_STICKY
    }

    private fun startRinging(request: RingRequest, settings: AlarmSettings) {
        TonePreviewPlayer.stop()
        currentAlarmId = request.alarmId
        currentLabel = request.label
        currentTime = request.time
        currentRingDuration = request.ringDurationMinutes
        currentVibrate = request.vibrate
        currentSnoozeCount = request.snoozeCount
        currentMaxSnoozeCount = settings.maxSnoozeCount.coerceAtLeast(0)
        ringStartedAtMs = System.currentTimeMillis()
        isRinging = true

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

        // Power button always snoozes (fixed), so the screen-off receiver
        // is always registered while ringing.
        if (!isScreenOffRegistered) {
            ContextCompat.registerReceiver(
                this,
                screenOffReceiver,
                IntentFilter(Intent.ACTION_SCREEN_OFF),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            isScreenOffRegistered = true
        }

        // Gradual volume is always on (fixed behaviour).
        startAlarmAudio(settings.selectedRingtoneUri)
        // Vibration is on by default; the per-alarm flag is still honoured.
        if (currentVibrate) startVibration() else stopVibration()
        scheduleAutoStop()
    }

    private fun refreshRingingNotification() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        nm.notify(NOTIFICATION_ID, buildRingingNotification())
    }

    private fun buildRingingNotification(): Notification {
        val fullScreenIntent = Intent(this, AlarmRingActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(AlarmScheduler.EXTRA_ALARM_ID, currentAlarmId)
            putExtra(AlarmScheduler.EXTRA_ALARM_LABEL, currentLabel)
            putExtra(AlarmScheduler.EXTRA_ALARM_TIME, currentTime)
            putExtra(AlarmScheduler.EXTRA_SNOOZE_MINUTES, FIXED_SNOOZE_MINUTES)
            putExtra("snoozeCount", currentSnoozeCount)
            putExtra("maxSnoozeCount", currentMaxSnoozeCount)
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

        val contentText = buildString {
            if (currentTime.isNotBlank()) append("$currentTime • ")
            append("বাজবে ${AlarmFormatters.formatMinutesBn(currentRingDuration)}")
            if (ringQueue.isNotEmpty()) {
                append(" • অপেক্ষমাণ: ")
                append(ringQueue.joinToString(", ") { it.label })
            }
        }

        val builder = NotificationCompat.Builder(this, CHANNEL_ALARM)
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

        // Snooze actions, hidden once the snooze limit for this alarm has
        // been reached (then only dismiss remains). Android shows at most
        // three notification actions, so the notification carries the most
        // useful three — 5-minute snooze, 30-minute snooze, dismiss — while
        // the ringing screen offers all four (5/10/20/30).
        if (currentSnoozeCount < currentMaxSnoozeCount) {
            val snoozePending = PendingIntent.getService(
                this,
                12,
                Intent(this, AlarmRingingService::class.java).apply {
                    action = ACTION_SNOOZE
                    putExtra(AlarmScheduler.EXTRA_SNOOZE_MINUTES, FIXED_SNOOZE_MINUTES)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "৫ মিনিট স্নুজ", snoozePending)
            val longSnoozePending = PendingIntent.getService(
                this,
                13,
                Intent(this, AlarmRingingService::class.java).apply {
                    action = ACTION_SNOOZE
                    putExtra(AlarmScheduler.EXTRA_SNOOZE_MINUTES, 30)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "৩০ মিনিট স্নুজ", longSnoozePending)
        }
        builder.addAction(0, "বন্ধ করুন", dismissPending)

        return builder.build()
    }

    /**
     * Gradual volume is always on: playback starts gentle (~0.15) and eases
     * up to full volume over ~40 seconds, then stays at maximum.
     */
    private fun startAlarmAudio(toneUriStr: String) {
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
        val startVolume = 0.15f
        runCatching {
            player.setVolume(startVolume, startVolume)
            player.start()
        }.onFailure { return }
        volumeRampJob?.cancel()
        volumeRampJob = serviceScope.launch {
            // 40 one-second steps: 0.15 → 1.0 in ~40s, quadratic ease-in so
            // the first half stays gentle (~0.36 at 20s) and full volume is
            // only reached at the end, where it then stays.
            val steps = 40
            for (i in 1..steps) {
                delay(1000L)
                if (mediaPlayer !== player) return@launch
                val fraction = i.toFloat() / steps
                val v = startVolume + (1f - startVolume) * fraction * fraction
                runCatching { player.setVolume(v, v) }
            }
        }
    }

    /**
     * Vibration is on by default (the per-alarm flag can still turn it off).
     * It starts gentle and steps up roughly every 20 seconds, mirroring the
     * gradual volume: amplitudes ~80/120, then ~160/200, then full 255.
     * Devices without amplitude control fall back to the same timing pattern
     * at default strength.
     */
    private fun startVibration() {
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return
        stopVibration()
        // One ~2s cycle: buzz, pause, buzz, longer pause; repeats (index 0).
        val timings = longArrayOf(0, 400, 300, 400, 900)
        val phases = listOf(
            intArrayOf(0, 80, 0, 120, 0),
            intArrayOf(0, 160, 0, 200, 0),
            intArrayOf(0, 255, 0, 255, 0)
        )
        vibrationJob = serviceScope.launch {
            phases.forEachIndexed { index, amplitudes ->
                if (index > 0) delay(20_000L)
                if (!isRinging) return@launch
                vibrateWaveform(vib, timings, amplitudes)
            }
        }
    }

    private fun vibrateWaveform(vib: Vibrator, timings: LongArray, amplitudes: IntArray) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
            val effect = if (vib.hasAmplitudeControl()) {
                VibrationEffect.createWaveform(timings, amplitudes, 0)
            } else {
                // No amplitude control: same rhythm, default strength.
                VibrationEffect.createWaveform(timings, 0)
            }
            @Suppress("DEPRECATION")
            runCatching { vib.vibrate(effect, attrs) }
        } else {
            @Suppress("DEPRECATION")
            runCatching { vib.vibrate(timings, 0) }
        }
    }

    private fun stopVibration() {
        vibrationJob?.cancel()
        vibrationJob = null
        runCatching { vibrator?.cancel() }
    }

    private fun scheduleAutoStop() {
        autoStopJob?.cancel()
        autoStopJob = serviceScope.launch {
            delay(currentRingDuration.coerceIn(1, 30) * 60_000L)
            postMissedNotification()
            finishCurrentAlarm()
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

    /**
     * The single snooze path for every trigger (power button, volume keys,
     * notification, ringing-screen buttons), so the snooze limit applies to
     * all of them equally. Only 5 (fixed primary), 10, 20 and 30 minutes are
     * accepted; anything else falls back to the fixed 5.
     */
    private fun performSnooze(minutes: Int) {
        if (!isRinging) return
        // Snooze limit reached: refuse the snooze and keep ringing; the alarm
        // must not silence itself. Dismissal (slide-to-stop / notification)
        // remains available.
        if (currentSnoozeCount >= currentMaxSnoozeCount) return
        val safeMinutes = if (minutes in ALLOWED_SNOOZE_MINUTES) minutes else FIXED_SNOOZE_MINUTES
        val scheduled = AlarmScheduler.scheduleSnooze(
            context = this,
            alarmId = currentAlarmId,
            label = currentLabel,
            snoozeMinutes = safeMinutes,
            ringDurationMinutes = currentRingDuration,
            vibrate = currentVibrate,
            snoozeCount = currentSnoozeCount + 1
        )
        // If the snooze could not be scheduled (e.g. exact-alarm permission
        // revoked), keep ringing rather than going silent with no re-ring.
        if (scheduled) finishCurrentAlarm()
    }

    private fun dismissCurrent() {
        if (!isRinging) return
        AlarmScheduler.clearPendingSnooze(this, currentAlarmId)
        finishCurrentAlarm()
    }

    /** Ends the current alarm and immediately starts the next queued one, if any. */
    private fun finishCurrentAlarm() {
        autoStopJob?.cancel()
        autoStopJob = null
        if (ringQueue.isNotEmpty()) {
            val next = ringQueue.removeAt(0)
            startRinging(next, AlarmStore.loadSettings(this))
        } else {
            stopRingingService()
        }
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

    private fun stopRingingService() {
        autoStopJob?.cancel()
        autoStopJob = null
        isRinging = false
        ringQueue.clear()
        stopAudio()
        stopVibration()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        if (isScreenOffRegistered) {
            runCatching { unregisterReceiver(screenOffReceiver) }
            isScreenOffRegistered = false
        }
        isRinging = false
        ringQueue.clear()
        stopAudio()
        stopVibration()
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
