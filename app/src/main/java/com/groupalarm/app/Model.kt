package com.groupalarm.app

import org.json.JSONObject

data class AlarmGroup(
    val id: Long,
    var name: String,
    var expanded: Boolean = true,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("name", name)
        .put("expanded", expanded)

    companion object {
        fun fromJson(o: JSONObject) = AlarmGroup(
            id = o.getLong("id"),
            name = o.optString("name"),
            expanded = o.optBoolean("expanded", true),
        )
    }
}

/** days — битовая маска: бит 0 = Пн, ... бит 6 = Вс. 0 — разовый будильник. */
data class Alarm(
    val id: Long,
    var hour: Int = 7,
    var minute: Int = 0,
    var days: Int = 0,
    var label: String = "",
    var enabled: Boolean = true,
    var groupId: Long? = null,
    var vibrate: Boolean = true,
    var ringtone: String? = null,
    var snoozeMinutes: Int = 5,
    /** «Точно проснуться»: выключить можно только решив пример. */
    var mathChallenge: Boolean = false,
) {
    fun isRepeating(): Boolean = days != 0
    fun hasDay(i: Int): Boolean = (days and (1 shl i)) != 0

    fun toJson(): JSONObject {
        val o = JSONObject()
        o.put("id", id)
        o.put("hour", hour)
        o.put("minute", minute)
        o.put("days", days)
        o.put("label", label)
        o.put("enabled", enabled)
        groupId?.let { o.put("groupId", it) }
        o.put("vibrate", vibrate)
        ringtone?.let { o.put("ringtone", it) }
        o.put("snooze", snoozeMinutes)
        o.put("math", mathChallenge)
        return o
    }

    companion object {
        fun fromJson(o: JSONObject) = Alarm(
            id = o.getLong("id"),
            hour = o.optInt("hour", 7),
            minute = o.optInt("minute", 0),
            days = o.optInt("days", 0),
            label = o.optString("label", ""),
            enabled = o.optBoolean("enabled", true),
            groupId = if (o.has("groupId")) o.getLong("groupId") else null,
            vibrate = o.optBoolean("vibrate", true),
            ringtone = if (o.has("ringtone")) o.getString("ringtone") else null,
            snoozeMinutes = o.optInt("snooze", 5),
            mathChallenge = o.optBoolean("math", false),
        )
    }
}
