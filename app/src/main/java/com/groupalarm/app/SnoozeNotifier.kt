package com.groupalarm.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat

/** Уведомление «Будильник отложен до ЧЧ:ММ», которое висит в шторке до повторного звонка. */
object SnoozeNotifier {
    const val ACTION_CANCEL = "com.groupalarm.app.CANCEL_SNOOZE"
    private const val CHANNEL = "alarm_snoozed"

    private fun notifId(alarmId: Long): Int = 100_000 + (alarmId % 100_000L).toInt()

    fun show(ctx: Context, a: Alarm, at: Long) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, ctx.getString(R.string.channel_snoozed), NotificationManager.IMPORTANCE_LOW)
            )
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val open = PendingIntent.getActivity(ctx, notifId(a.id), Intent(ctx, MainActivity::class.java), flags)
        val text = when {
            a.mathChallenge -> ctx.getString(R.string.snoozed_math)
            a.label.isNotBlank() -> a.label
            else -> ctx.getString(R.string.alarm_ringing)
        }
        val b = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_alarm)
            .setContentTitle(ctx.getString(R.string.snoozed_title, Fmt.timeOf(ctx, at)))
            .setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(true)
            .setShowWhen(false)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
        if (!a.mathChallenge) {
            val cancel = Intent(ctx, AlarmReceiver::class.java)
                .setAction(ACTION_CANCEL)
                .putExtra(Scheduler.EXTRA_ID, a.id)
            b.addAction(0, ctx.getString(R.string.dismiss), PendingIntent.getBroadcast(ctx, notifId(a.id), cancel, flags))
        }
        try {
            nm.notify(notifId(a.id), b.build())
        } catch (e: SecurityException) {
            // нет разрешения на уведомления — будильник всё равно зазвонит
        }
    }

    fun hide(ctx: Context, alarmId: Long) {
        ctx.getSystemService(NotificationManager::class.java).cancel(notifId(alarmId))
    }
}
