package com.groupalarm.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

/** Сервис, который звонит: мелодия + вибрация + полноэкранное уведомление. */
class AlarmService : Service() {

    companion object {
        const val ACTION_START = "com.groupalarm.app.START"
        const val ACTION_SNOOZE = "com.groupalarm.app.SNOOZE"
        const val ACTION_DISMISS = "com.groupalarm.app.DISMISS"
        const val ACTION_STOPPED = "com.groupalarm.app.STOPPED"
        private const val CHANNEL = "alarm_ringing"
        private const val NOTIF_ID = 42
        private const val RING_TIMEOUT_MS = 10 * 60_000L

        @Volatile
        var currentId: Long = -1L

        fun start(ctx: Context, id: Long) {
            val i = Intent(ctx, AlarmService::class.java)
                .setAction(ACTION_START)
                .putExtra(Scheduler.EXTRA_ID, id)
            ContextCompat.startForegroundService(ctx, i)
        }

        fun intent(ctx: Context, action: String): Intent =
            Intent(ctx, AlarmService::class.java).setAction(action)
    }

    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private val handler = Handler(Looper.getMainLooper())
    /** Если никто не ответил 10 минут: с задачкой — откладываем (позвонит снова), без — выключаем. */
    private var currentChallenge = false
    private val timeout = Runnable { stopRinging(snooze = currentChallenge) }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val id = intent.getLongExtra(Scheduler.EXTRA_ID, -1L)
                val a = Store.load(this).alarm(id)
                stopPlayback()
                currentId = if (a != null) id else -1L
                // startForeground нужно вызвать в любом случае, иначе система уронит приложение
                startInForeground(a)
                if (a == null) {
                    finishService()
                } else {
                    currentChallenge = a.mathChallenge
                    acquireWakeLock()
                    play(a)
                    handler.postDelayed(timeout, RING_TIMEOUT_MS)
                }
            }
            ACTION_SNOOZE -> stopRinging(snooze = true)
            ACTION_DISMISS -> stopRinging(snooze = false)
            else -> if (currentId == -1L) stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun createChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            val ch = NotificationChannel(
                CHANNEL, getString(R.string.channel_name), NotificationManager.IMPORTANCE_HIGH
            )
            ch.setSound(null, null)
            ch.enableVibration(false)
            ch.lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            nm.createNotificationChannel(ch)
        }
    }

    private fun startInForeground(a: Alarm?) {
        createChannel()
        val full = Intent(this, RingActivity::class.java)
            .putExtra(Scheduler.EXTRA_ID, a?.id ?: -1L)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val fullPi = PendingIntent.getActivity(this, 1, full, flags)
        val snoozePi = PendingIntent.getService(this, 2, intent(this, ACTION_SNOOZE), flags)
        val dismissPi = PendingIntent.getService(this, 3, intent(this, ACTION_DISMISS), flags)

        val title = if (a != null) Fmt.time(this, a.hour, a.minute) else getString(R.string.app_name)
        val challenge = a?.mathChallenge ?: false
        val text = if (challenge) {
            getString(R.string.math_notification)
        } else {
            a?.label?.takeIf { it.isNotBlank() } ?: getString(R.string.alarm_ringing)
        }

        val b = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_alarm)
            .setContentTitle(title)
            .setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setFullScreenIntent(fullPi, true)
            .setContentIntent(fullPi)
            .addAction(0, getString(R.string.snooze), snoozePi)
        // С «Точно проснуться» выключить можно только на экране будильника, решив пример
        if (!challenge) b.addAction(0, getString(R.string.dismiss), dismissPi)
        val n = b.build()

        val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0
        ServiceCompat.startForeground(this, NOTIF_ID, n, type)
    }

    private fun acquireWakeLock() {
        val pm = getSystemService(PowerManager::class.java)
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "GroupAlarm:ring").apply {
            acquire(RING_TIMEOUT_MS + 10_000L)
        }
    }

    @Suppress("DEPRECATION")
    private fun play(a: Alarm) {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val candidates = listOf(
            a.ringtone?.let { Uri.parse(it) },
            RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
        )
        for (uri in candidates) {
            if (uri == null) continue
            player = tryPlay(uri, attrs)
            if (player != null) break
        }

        if (a.vibrate) {
            val v: Vibrator = if (Build.VERSION.SDK_INT >= 31) {
                getSystemService(VibratorManager::class.java).defaultVibrator
            } else {
                getSystemService(Vibrator::class.java)
            }
            vibrator = v
            v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 800, 600), 0), attrs)
        }
    }

    private fun tryPlay(uri: Uri, attrs: AudioAttributes): MediaPlayer? {
        val mp = MediaPlayer()
        return try {
            mp.setAudioAttributes(attrs)
            mp.setDataSource(this, uri)
            mp.isLooping = true
            mp.prepare()
            mp.start()
            mp
        } catch (e: Exception) {
            mp.release()
            null
        }
    }

    private fun stopPlayback() {
        handler.removeCallbacks(timeout)
        player?.let {
            try {
                it.stop()
            } catch (_: Exception) {
            }
            it.release()
        }
        player = null
        vibrator?.cancel()
        vibrator = null
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }

    private fun stopRinging(snooze: Boolean) {
        val id = currentId
        if (snooze && id != -1L) {
            Store.load(this).alarm(id)?.let {
                val at = Scheduler.snooze(this, it)
                // Уведомление «Отложено до …» остаётся в шторке, пока будильник не зазвонит снова
                SnoozeNotifier.show(this, it, at)
            }
        }
        stopPlayback()
        finishService()
    }

    private fun finishService() {
        currentId = -1L
        sendBroadcast(Intent(ACTION_STOPPED).setPackage(packageName))
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        stopPlayback()
        currentId = -1L
        super.onDestroy()
    }
}
