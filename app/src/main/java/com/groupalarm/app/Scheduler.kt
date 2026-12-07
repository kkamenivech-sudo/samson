package com.groupalarm.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import java.util.Calendar

object Scheduler {
    const val ACTION_FIRE = "com.groupalarm.app.FIRE"
    const val EXTRA_ID = "alarm_id"
    const val EXTRA_SNOOZE = "snooze"

    /** Пн = 0 ... Вс = 6 */
    private fun dayIndex(c: Calendar): Int = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7

    fun nextTime(a: Alarm, from: Long = System.currentTimeMillis()): Long {
        val c = Calendar.getInstance()
        c.timeInMillis = from
        c.set(Calendar.HOUR_OF_DAY, a.hour)
        c.set(Calendar.MINUTE, a.minute)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        if (c.timeInMillis <= from) c.add(Calendar.DAY_OF_YEAR, 1)
        if (a.days != 0) {
            var guard = 0
            while (!a.hasDay(dayIndex(c)) && guard < 8) {
                c.add(Calendar.DAY_OF_YEAR, 1)
                guard++
            }
        }
        return c.timeInMillis
    }

    fun next(store: Store): Pair<Alarm, Long>? =
        store.alarms.filter { it.enabled }
            .map { it to nextTime(it) }
            .minByOrNull { it.second }

    private fun pending(ctx: Context, id: Long, snooze: Boolean): PendingIntent {
        val i = Intent(ctx, AlarmReceiver::class.java)
            .setAction(ACTION_FIRE)
            .putExtra(EXTRA_ID, id)
            .putExtra(EXTRA_SNOOZE, snooze)
        val code = (id * 2 + (if (snooze) 1 else 0)).toInt()
        return PendingIntent.getBroadcast(
            ctx, code, i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun setAt(ctx: Context, time: Long, op: PendingIntent) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val show = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        try {
            am.setAlarmClock(AlarmManager.AlarmClockInfo(time, show), op)
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, op)
        }
    }

    fun canExact(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 31 ||
            ctx.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    /** Переставляет все будильники в системе по текущим данным. Отложенные (snooze) не трогает. */
    fun rescheduleAll(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val s = Store.load(ctx)
        for (a in s.alarms) {
            val op = pending(ctx, a.id, false)
            if (a.enabled) setAt(ctx, nextTime(a), op) else am.cancel(op)
        }
    }

    /** Отложить; возвращает время, когда будильник зазвонит снова. */
    fun snooze(ctx: Context, a: Alarm): Long {
        val at = System.currentTimeMillis() + a.snoozeMinutes * 60_000L
        setAt(ctx, at, pending(ctx, a.id, true))
        return at
    }

    fun cancelSnooze(ctx: Context, id: Long) {
        ctx.getSystemService(AlarmManager::class.java).cancel(pending(ctx, id, true))
        SnoozeNotifier.hide(ctx, id)
    }

    fun cancel(ctx: Context, id: Long) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        am.cancel(pending(ctx, id, false))
        am.cancel(pending(ctx, id, true))
        SnoozeNotifier.hide(ctx, id)
    }
}
