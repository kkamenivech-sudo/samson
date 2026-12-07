package com.groupalarm.app

import android.annotation.SuppressLint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.card.MaterialCardView
import com.google.android.material.checkbox.MaterialCheckBox
import com.google.android.material.materialswitch.MaterialSwitch

sealed class Row {
    class GroupCard(val group: AlarmGroup, val alarms: List<Alarm>) : Row()
    class AlarmRow(val alarm: Alarm) : Row()
    class Header(val text: String) : Row()
}

class AlarmAdapter(private val l: Listener) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    interface Listener {
        fun onAlarmClick(a: Alarm)
        fun onAlarmLongClick(a: Alarm)
        fun onAlarmToggle(a: Alarm, on: Boolean)
        fun onGroupClick(g: AlarmGroup) {}
        fun onGroupToggle(g: AlarmGroup, on: Boolean) {}
    }

    /** Режим выбора (долгое нажатие на будильник). */
    var selecting = false
    val selected = mutableSetOf<Long>()

    private var rows: List<Row> = emptyList()

    @SuppressLint("NotifyDataSetChanged")
    fun submit(newRows: List<Row>) {
        rows = newRows
        notifyDataSetChanged()
    }

    @SuppressLint("NotifyDataSetChanged")
    fun redraw() = notifyDataSetChanged()

    fun alarmIds(): List<Long> = rows.filterIsInstance<Row.AlarmRow>().map { it.alarm.id }

    override fun getItemCount(): Int = rows.size

    override fun getItemViewType(position: Int): Int = when (rows[position]) {
        is Row.GroupCard -> 0
        is Row.AlarmRow -> 1
        is Row.Header -> 2
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inf = LayoutInflater.from(parent.context)
        return when (viewType) {
            0 -> GroupVH(inf.inflate(R.layout.item_group, parent, false))
            1 -> AlarmVH(inf.inflate(R.layout.item_alarm, parent, false))
            else -> HeaderVH(inf.inflate(R.layout.item_section, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val r = rows[position]) {
            is Row.GroupCard -> (holder as GroupVH).bind(r)
            is Row.AlarmRow -> (holder as AlarmVH).bind(r)
            is Row.Header -> (holder as HeaderVH).bind(r)
        }
    }

    inner class GroupVH(v: View) : RecyclerView.ViewHolder(v) {
        private val card = v as MaterialCardView
        private val name: TextView = v.findViewById(R.id.name)
        private val times: TextView = v.findViewById(R.id.times)
        private val summary: TextView = v.findViewById(R.id.summary)
        private val toggle: MaterialSwitch = v.findViewById(R.id.toggle)

        fun bind(r: Row.GroupCard) {
            val ctx = itemView.context
            val g = r.group
            card.setCardBackgroundColor(Palette.group(ctx, g))
            name.text = g.name
            val on = r.alarms.count { it.enabled }
            if (r.alarms.isEmpty()) {
                times.text = ctx.getString(R.string.group_no_alarms)
                summary.text = ""
            } else {
                times.text = r.alarms.joinToString("   ") { Fmt.time(ctx, it.hour, it.minute) }
                summary.text = ctx.getString(R.string.group_summary, on, r.alarms.size)
            }
            card.alpha = if (selecting) 0.4f else 1f
            card.setOnClickListener { if (!selecting) l.onGroupClick(g) }
            toggle.setOnCheckedChangeListener(null)
            toggle.isChecked = on > 0
            toggle.isEnabled = !selecting && r.alarms.isNotEmpty()
            toggle.setOnCheckedChangeListener { _, checked -> l.onGroupToggle(g, checked) }
        }
    }

    inner class AlarmVH(v: View) : RecyclerView.ViewHolder(v) {
        private val time: TextView = v.findViewById(R.id.time)
        private val info: TextView = v.findViewById(R.id.info)
        private val toggle: MaterialSwitch = v.findViewById(R.id.toggle)
        private val check: MaterialCheckBox = v.findViewById(R.id.check)

        fun bind(r: Row.AlarmRow) {
            val ctx = itemView.context
            val a = r.alarm
            time.text = Fmt.time(ctx, a.hour, a.minute)
            val parts = mutableListOf(Fmt.days(ctx, a))
            if (a.label.isNotBlank()) parts.add(a.label)
            if (a.mathChallenge) parts.add(ctx.getString(R.string.math_badge))
            info.text = parts.joinToString(" · ")
            val alpha = if (a.enabled) 1f else 0.45f
            time.alpha = alpha
            info.alpha = alpha

            if (selecting) {
                toggle.visibility = View.GONE
                check.visibility = View.VISIBLE
                check.isChecked = a.id in selected
            } else {
                toggle.visibility = View.VISIBLE
                check.visibility = View.GONE
            }
            itemView.setOnClickListener { l.onAlarmClick(a) }
            itemView.setOnLongClickListener { l.onAlarmLongClick(a); true }
            toggle.setOnCheckedChangeListener(null)
            toggle.isChecked = a.enabled
            toggle.setOnCheckedChangeListener { _, checked -> l.onAlarmToggle(a, checked) }
        }
    }

    class HeaderVH(v: View) : RecyclerView.ViewHolder(v) {
        fun bind(r: Row.Header) {
            (itemView as TextView).text = r.text
        }
    }
}
