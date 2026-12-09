package com.aurora.app.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import kotlin.math.min

class AlarmPlaybackService : Service() {
    private var player: MediaPlayer? = null
    private val handler = Handler(Looper.getMainLooper())
    private var rampStartedAt = 0L
    private val volumeRamp = object : Runnable {
        override fun run() {
            val elapsed = System.currentTimeMillis() - rampStartedAt
            val duration = AlarmStore(this@AlarmPlaybackService).sunriseDurationMinutes * 60 * 1000L
            val progress = (elapsed.toFloat() / duration.coerceAtLeast(1L)).coerceIn(0f, 1f)
            val maximum = AlarmStore(this@AlarmPlaybackService).alarmMaxVolume
            val volume = min(maximum, 0.025f + progress * (maximum - 0.025f))
            player?.setVolume(volume, volume)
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
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopAlarm()
            return START_NOT_STICKY
        }
        startForeground(NOTIFICATION_ID, buildNotification())
        if (player == null) startAlarmSound()
        return START_STICKY
    }

    private fun startAlarmSound() {
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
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

    private fun buildNotification(): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("AURORA · Réveil en cours")
            .setContentText("Le son augmente progressivement.")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

    private fun stopAlarm() {
        handler.removeCallbacks(volumeRamp)
        player?.runCatching { stop(); release() }
        player = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(ALARM_NOTIFICATION_ID)
        stopSelf()
    }

    override fun onDestroy() {
        handler.removeCallbacks(volumeRamp)
        player?.runCatching { if (isPlaying) stop(); release() }
        player = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "aurora_alarm_playback"
        private const val NOTIFICATION_ID = 4106
        private const val ALARM_NOTIFICATION_ID = 4107
        private const val RAMP_DURATION_MS_FALLBACK = 30 * 60 * 1000L
        const val ACTION_STOP = "com.aurora.app.alarm.STOP_PLAYBACK"

        fun stop(context: Context) {
            val intent = Intent(context, AlarmPlaybackService::class.java).setAction(ACTION_STOP)
            context.startService(intent)
        }
    }
}
