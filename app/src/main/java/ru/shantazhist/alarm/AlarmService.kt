package ru.shantazhist.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

/**
 * Звонит будильник. Работает как служба переднего плана, поэтому звук идёт при заблокированном экране.
 * Звук воспроизводится через поток будильника (USAGE_ALARM): громкость не зависит от громкости медиа.
 */
class AlarmService : Service() {

    companion object {
        const val CHANNEL_ID = "alarm_ring"
        const val NOTIF_ID = 4107
        private const val TIMEOUT_MS = 30L * 60L * 1000L

        @Volatile
        var running: Boolean = false

        fun start(c: Context, test: Boolean) {
            Prefs.setTest(c, test)
            if (!Prefs.ringing(c)) {
                Prefs.startRing(c, System.currentTimeMillis(), Tasks.random(Prefs.lastTask(c)).id)
            }
            ContextCompat.startForegroundService(c, Intent(c, AlarmService::class.java))
        }

        fun stop(c: Context) {
            c.stopService(Intent(c, AlarmService::class.java))
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var prevVolume = -1
    private var started = false
    private var rampStep = 0

    private val rampRunnable = object : Runnable {
        override fun run() {
            rampStep += 1
            val v = minOf(1f, 0.3f + rampStep * 0.035f)
            try {
                player?.setVolume(v, v)
            } catch (e: Exception) {
            }
            if (v < 1f) handler.postDelayed(this, 1000L)
        }
    }

    private val timeoutRunnable = Runnable {
        Ring.finish(this, "timeout")
        stopSelf()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        running = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (started) return START_STICKY
        started = true

        createChannel()
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(NOTIF_ID, notification)
        }

        // Если служба перезапущена системой, состояние звонка уже сохранено в Prefs.
        if (!Prefs.ringing(this)) {
            Prefs.startRing(this, System.currentTimeMillis(), Tasks.random(Prefs.lastTask(this)).id)
        }

        acquireWakeLock()
        startSound()
        startVibration()
        handler.postDelayed(timeoutRunnable, TIMEOUT_MS)
        return START_STICKY
    }

    private fun createChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        val ch = NotificationChannel(CHANNEL_ID, "Будильник", NotificationManager.IMPORTANCE_HIGH)
        ch.setSound(null, null)
        ch.enableVibration(false)
        ch.lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        nm.createNotificationChannel(ch)
    }

    private fun buildNotification(): Notification {
        val open = Intent(this, AlarmActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pi = PendingIntent.getActivity(
            this, 3, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_alarm)
            .setContentTitle("Подъём!")
            .setContentText("Выполни задание, чтобы выключить будильник")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true)
            .setAutoCancel(false)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(pi)
            .setFullScreenIntent(pi, true)
            .build()
    }

    private fun acquireWakeLock() {
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            val wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "blackmail:ring")
            wl.acquire(TIMEOUT_MS + 60000L)
            wakeLock = wl
        } catch (e: Exception) {
        }
    }

    private fun startSound() {
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        try {
            prevVolume = am.getStreamVolume(AudioManager.STREAM_ALARM)
            val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            val target = maxOf(1, Math.round(maxVol * Prefs.volume(this) / 100f))
            am.setStreamVolume(AudioManager.STREAM_ALARM, target, 0)
        } catch (e: Exception) {
        }

        val melody = Sounds.get(Prefs.melody(this))
        try {
            val mp = MediaPlayer()
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            val afd = resources.openRawResourceFd(melody.resId)
            mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            afd.close()
            mp.isLooping = true
            mp.setVolume(0.3f, 0.3f)
            mp.prepare()
            mp.start()
            player = mp
            rampStep = 0
            handler.postDelayed(rampRunnable, 1000L)
        } catch (e: Exception) {
        }
    }

    private fun legacyVibrator(): Vibrator =
        getSystemService(Context.VIBRATOR_SERVICE) as Vibrator

    private fun startVibration() {
        try {
            val v: Vibrator = if (Build.VERSION.SDK_INT >= 31) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator
            } else {
                legacyVibrator()
            }
            vibrator = v
            v.vibrate(VibrationEffect.createWaveform(longArrayOf(0L, 700L, 500L), 0))
        } catch (e: Exception) {
        }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        try {
            player?.stop()
        } catch (e: Exception) {
        }
        try {
            player?.release()
        } catch (e: Exception) {
        }
        player = null
        try {
            vibrator?.cancel()
        } catch (e: Exception) {
        }
        if (prevVolume >= 0) {
            try {
                val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
                am.setStreamVolume(AudioManager.STREAM_ALARM, prevVolume, 0)
            } catch (e: Exception) {
            }
        }
        try {
            val wl = wakeLock
            if (wl != null && wl.isHeld) wl.release()
        } catch (e: Exception) {
        }
        wakeLock = null
        stopForeground(Service.STOP_FOREGROUND_REMOVE)
        running = false
        super.onDestroy()
    }
}
