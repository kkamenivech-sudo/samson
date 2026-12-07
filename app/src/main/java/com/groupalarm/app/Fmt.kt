package com.groupalarm.app

import android.content.Context
import android.text.format.DateFormat
import java.util.Calendar

object Fmt {
    fun time(ctx: Context, h: Int, m: Int): String {
        val c = Calendar.getInstance()
        c.set(Calendar.HOUR_OF_DAY, h)
        c.set(Calendar.MINUTE, m)
        return DateFormat.getTimeFormat(ctx).format(c.time)
    }

    fun timeOf(ctx: Context, millis: Long): String =
        DateFormat.getTimeFormat(ctx).format(java.util.Date(millis))

    fun days(ctx: Context, a: Alarm): String {
        val names = ctx.resources.getStringArray(R.array.days_short)
        return when (a.days) {
            0 -> ctx.getString(R.string.once)
            0b1111111 -> ctx.getString(R.string.every_day)
            0b0011111 -> ctx.getString(R.string.weekdays)
            0b1100000 -> ctx.getString(R.string.weekends)
            else -> (0..6).filter { a.hasDay(it) }.joinToString(", ") { names[it] }
        }
    }

    fun until(ctx: Context, time: Long): String {
        val mins = ((time - System.currentTimeMillis() + 59_999L) / 60_000L).coerceAtLeast(0L)
        val d = mins / 1440L
        val h = (mins % 1440L) / 60L
        val m = mins % 60L
        return when {
            d > 0 -> ctx.getString(R.string.in_dh, d, h)
            h > 0 -> ctx.getString(R.string.in_hm, h, m)
            m > 0 -> ctx.getString(R.string.in_m, m)
            else -> ctx.getString(R.string.in_less_min)
        }
    }

    fun alarmLine(ctx: Context, a: Alarm): String {
        val parts = mutableListOf(time(ctx, a.hour, a.minute), days(ctx, a))
        if (a.label.isNotBlank()) parts.add(a.label)
        return parts.joinToString(" · ")
    }
}
