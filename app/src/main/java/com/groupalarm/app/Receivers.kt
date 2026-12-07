package com.groupalarm.app

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class App : Application()

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val id = intent.getLongExtra(Scheduler.EXTRA_ID, -1L)
        if (intent.action == SnoozeNotifier.ACTION_CANCEL) {
            // «Выключить» в уведомлении об отложенном будильнике (только без задачки)
            val a = Store.load(ctx).alarm(id)
            if (a == null || !a.mathChallenge) Scheduler.cancelSnooze(ctx, id)
            return
        }
        val snooze = intent.getBooleanExtra(Scheduler.EXTRA_SNOOZE, false)
        if (snooze) SnoozeNotifier.hide(ctx, id)
        val s = Store.load(ctx)
        val a = s.alarm(id) ?: return
        if (!snooze && !a.enabled) {
            Scheduler.rescheduleAll(ctx)
            return
        }
        if (!snooze && !a.isRepeating()) {
            // Разовый будильник после срабатывания выключается
            a.enabled = false
        }
        AlarmService.start(ctx, id)
        s.commit(ctx)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Scheduler.rescheduleAll(ctx)
        GroupWidget.updateAll(ctx)
    }
}
