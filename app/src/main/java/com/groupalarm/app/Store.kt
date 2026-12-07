package com.groupalarm.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Простое хранилище: всё лежит одним JSON в SharedPreferences. */
object Store {
    private const val PREFS = "alarm_data"
    private const val KEY = "json"

    val groups = mutableListOf<AlarmGroup>()
    val alarms = mutableListOf<Alarm>()

    /** Переключатель «Группы будильников» в меню (как в часах Samsung). */
    var groupsEnabled = true

    private var nextId = 1L
    private var loaded = false

    private val byTime = compareBy<Alarm>({ it.hour }, { it.minute })

    @Synchronized
    fun load(ctx: Context): Store {
        if (loaded) return this
        val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        if (raw != null) {
            try {
                val o = JSONObject(raw)
                nextId = o.optLong("nextId", 1L)
                groupsEnabled = o.optBoolean("groupsEnabled", true)
                val ga = o.optJSONArray("groups") ?: JSONArray()
                for (i in 0 until ga.length()) groups.add(AlarmGroup.fromJson(ga.getJSONObject(i)))
                val aa = o.optJSONArray("alarms") ?: JSONArray()
                for (i in 0 until aa.length()) alarms.add(Alarm.fromJson(aa.getJSONObject(i)))
            } catch (e: Exception) {
                groups.clear()
                alarms.clear()
            }
        }
        loaded = true
        return this
    }

    @Synchronized
    fun save(ctx: Context) {
        val ga = JSONArray()
        groups.forEach { ga.put(it.toJson()) }
        val aa = JSONArray()
        alarms.forEach { aa.put(it.toJson()) }
        val o = JSONObject()
            .put("nextId", nextId)
            .put("groupsEnabled", groupsEnabled)
            .put("groups", ga)
            .put("alarms", aa)
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY, o.toString())
            .commit()
    }

    /** Сохранить, переставить системные будильники и обновить виджеты. */
    fun commit(ctx: Context) {
        save(ctx)
        Scheduler.rescheduleAll(ctx)
        GroupWidget.updateAll(ctx)
    }

    fun newId(): Long = nextId++

    fun alarm(id: Long): Alarm? = alarms.firstOrNull { it.id == id }

    fun group(id: Long?): AlarmGroup? = if (id == null) null else groups.firstOrNull { it.id == id }

    fun alarmsIn(groupId: Long): List<Alarm> =
        alarms.filter { it.groupId == groupId }.sortedWith(byTime)

    fun ungrouped(): List<Alarm> =
        alarms.filter { group(it.groupId) == null }.sortedWith(byTime)

    fun sortedAll(): List<Alarm> = alarms.sortedWith(byTime)

    fun setAll(ctx: Context, items: List<Alarm>, on: Boolean) {
        items.forEach {
            it.enabled = on
            if (!on) Scheduler.cancelSnooze(ctx, it.id)
        }
        commit(ctx)
    }

    fun deleteAlarms(ctx: Context, ids: Collection<Long>) {
        ids.forEach { Scheduler.cancel(ctx, it) }
        alarms.removeAll { it.id in ids }
        commit(ctx)
    }
}
