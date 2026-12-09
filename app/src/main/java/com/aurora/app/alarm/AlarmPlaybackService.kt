package com.aurora.app.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.net.Uri
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import kotlin.math.min

class AlarmPlaybackService : Service() {
    private var player: MediaPlayer? = null
    private var audioManager: AudioManager? = null
    private var focusRequest: AudioFocusRequest? = null
    private var vibrator: Vibrator? = null
    private val handler = Handler(Looper.getMainLooper())
    private var rampStartedAt = 0L

    private val volumeRamp = object : Runnable {
        override fun run() {
            val store = AlarmStore(this@AlarmPlaybackService)
            val duration = store.sunriseDurationMinutes * 60 * 1000L
            val progress = ((System.currentTimeMillis() - rampStartedAt).toFloat() /
                duration.coerceAtLeast(1L)).coerceIn(0f, 1f)
            val maximum = store.alarmMaxVolume
            val volume = min(maximum, 0.025f + progress * (maximum - 0.025f))
            runCatching { player?.setVolume(volume, volume) }
            if (progress < 1f && player?.isPlaying == true) handler.postDelayed(this, 1_000L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Son du réveil", NotificationManager.IMPORTANCE_LOW)
            )
        }
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopAlarm()
            return START_NOT_STICKY
        }
        val testMode = intent?.action == ACTION_TEST
        startForeground(NOTIFICATION_ID, buildNotification())
        if (player == null) {
            requestAudioFocus()
            startAlarmSound()
            startVibration()
        }
        if (testMode) {
            handler.removeCallbacks(testStop)
            handler.postDelayed(testStop, 15_000L)
        }
        return START_NOT_STICKY
    }

    private val testStop = Runnable { stopAlarm() }

    private fun requestAudioFocus() {
        val manager = audioManager ?: return
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(attributes)
                .setWillPauseWhenDucked(false)
                .setOnAudioFocusChangeListener { change ->
                    when (change) {
                        AudioManager.AUDIOFOCUS_GAIN -> runCatching { if (player?.isPlaying == false) player?.start() }
                        AudioManager.AUDIOFOCUS_LOSS,
                        AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
                        AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> runCatching { player?.pause() }
                    }
                }
                .build()
            focusRequest = request
            manager.requestAudioFocus(request)
        } else {
            @Suppress("DEPRECATION")
            manager.requestAudioFocus(null, AudioManager.STREAM_ALARM, AudioManager.AUDIOFOCUS_GAIN)
        }
    }

    private fun startAlarmSound() {
        val store = AlarmStore(this)
        val selected = store.alarmSoundUri?.let { runCatching { Uri.parse(it) }.getOrNull() }
        val uri = selected
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ?: return
        try {
            player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(applicationContext, uri)
                isLooping = true
                setVolume(0.025f, 0.025f)
                prepare()
                start()
            }
            rampStartedAt = System.currentTimeMillis()
            handler.removeCallbacks(volumeRamp)
            handler.post(volumeRamp)
        } catch (_: Exception) {
            player?.release()
            player = null
        }
    }

    private fun startVibration() {
        val target = vibrator ?: return
        if (!target.hasVibrator()) return
        val pattern = longArrayOf(0, 450, 650, 450, 1_200)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                target.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                @Suppress("DEPRECATION")
                target.vibrate(pattern, 0)
            }
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 4108, Intent(this, WakeActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this, 4109, Intent(this, AlarmPlaybackService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("AURORA · Réveil en cours")
            .setContentText("Le son et la lumière augmentent progressivement.")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(true)
            .setContentIntent(openIntent)
            .setOnlyAlertOnce(true)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Arrêter", stopIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun stopAlarm() {
        handler.removeCallbacks(volumeRamp)
        handler.removeCallbacks(testStop)
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        runCatching { vibrator?.cancel() }
        audioManager?.let { manager ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                focusRequest?.let { manager.abandonAudioFocusRequest(it) }
            } else {
                @Suppress("DEPRECATION")
                manager.abandonAudioFocus(null)
            }
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(ALARM_NOTIFICATION_ID)
        stopSelf()
    }

    override fun onDestroy() {
        handler.removeCallbacks(volumeRamp)
        handler.removeCallbacks(testStop)
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        runCatching { vibrator?.cancel() }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "aurora_alarm_playback"
        private const val NOTIFICATION_ID = 4106
        private const val ALARM_NOTIFICATION_ID = 4107
        const val ACTION_STOP = "com.aurora.app.alarm.STOP_PLAYBACK"
        const val ACTION_TEST = "com.aurora.app.alarm.TEST_PLAYBACK"

        fun stop(context: Context) {
            context.startService(Intent(context, AlarmPlaybackService::class.java).setAction(ACTION_STOP))
        }

        fun test(context: Context) {
            val intent = Intent(context, AlarmPlaybackService::class.java).setAction(ACTION_TEST)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(intent)
            else context.startService(intent)
        }
    }
}
