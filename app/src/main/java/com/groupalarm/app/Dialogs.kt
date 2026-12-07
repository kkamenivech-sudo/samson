package com.groupalarm.app

import android.app.Activity
import android.content.Context
import android.view.WindowManager
import android.widget.EditText
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/** Общие диалоги для главного экрана и экрана группы. */
object Dialogs {

    fun name(act: Activity, titleRes: Int, initial: String, onOk: (String) -> Unit) {
        val view = act.layoutInflater.inflate(R.layout.dialog_name, null)
        val input = view.findViewById<EditText>(R.id.input)
        input.setText(initial)
        input.setSelection(initial.length)
        val dialog = MaterialAlertDialogBuilder(act)
            .setTitle(titleRes)
            .setView(view)
            .setPositiveButton(R.string.add_ok) { _, _ ->
                val name = input.text.toString().trim()
                onOk(name.ifEmpty { act.getString(R.string.group_default_name) })
            }
            .setNegativeButton(R.string.cancel, null)
            .create()
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
        dialog.setOnShowListener { input.requestFocus() }
        dialog.show()
    }

    /** Создать новую группу; при желании сразу положить в неё будильники. */
    fun createGroup(act: Activity, alarmIds: Collection<Long>, onDone: (AlarmGroup) -> Unit) {
        name(act, R.string.new_group, "") { title ->
            val s = Store.load(act)
            val g = AlarmGroup(s.newId(), title)
            s.groups.add(g)
            s.alarms.filter { it.id in alarmIds }.forEach { it.groupId = g.id }
            s.commit(act)
            onDone(g)
        }
    }

    /** «Группа» в режиме выбора: в существующую группу или в новую. */
    fun moveToGroup(act: Activity, alarmIds: Collection<Long>, onDone: () -> Unit) {
        val s = Store.load(act)
        if (s.groups.isEmpty()) {
            createGroup(act, alarmIds) { toast(act, act.getString(R.string.moved_to, it.name)); onDone() }
            return
        }
        val names = s.groups.map { it.name } + act.getString(R.string.new_group_item)
        MaterialAlertDialogBuilder(act)
            .setTitle(R.string.to_group)
            .setItems(names.toTypedArray()) { _, which ->
                if (which < s.groups.size) {
                    val g = s.groups[which]
                    s.alarms.filter { it.id in alarmIds }.forEach { it.groupId = g.id }
                    s.commit(act)
                    toast(act, act.getString(R.string.moved_to, g.name))
                    onDone()
                } else {
                    createGroup(act, alarmIds) { toast(act, act.getString(R.string.moved_to, it.name)); onDone() }
                }
            }
            .show()
    }

    /** «Добавить существующий будильник» (как в One UI 8). */
    fun addExisting(act: Activity, g: AlarmGroup, onDone: () -> Unit) {
        val s = Store.load(act)
        val candidates = s.sortedAll().filter { it.groupId != g.id }
        if (candidates.isEmpty()) {
            toast(act, act.getString(R.string.no_other_alarms))
            return
        }
        val labels = candidates.map { a ->
            val other = s.group(a.groupId)
            Fmt.alarmLine(act, a) + (if (other != null) "  [${other.name}]" else "")
        }.toTypedArray()
        val checked = BooleanArray(candidates.size)
        MaterialAlertDialogBuilder(act)
            .setTitle(act.getString(R.string.add_to_group, g.name))
            .setMultiChoiceItems(labels, checked) { _, i, c -> checked[i] = c }
            .setPositiveButton(R.string.add_ok) { _, _ ->
                candidates.forEachIndexed { i, a -> if (checked[i]) a.groupId = g.id }
                s.commit(act)
                onDone()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    fun deleteGroup(act: Activity, g: AlarmGroup, onDone: () -> Unit) {
        val s = Store.load(act)
        val items = s.alarmsIn(g.id)
        if (items.isEmpty()) {
            s.groups.remove(g)
            s.commit(act)
            onDone()
            return
        }
        MaterialAlertDialogBuilder(act)
            .setTitle(act.getString(R.string.delete_group_q, g.name))
            .setMessage(R.string.delete_group_msg)
            .setPositiveButton(R.string.keep_alarms) { _, _ ->
                items.forEach { it.groupId = null }
                s.groups.remove(g)
                s.commit(act)
                onDone()
            }
            .setNegativeButton(R.string.delete_with_alarms) { _, _ ->
                s.groups.remove(g)
                s.deleteAlarms(act, items.map { it.id })
                onDone()
            }
            .setNeutralButton(R.string.cancel, null)
            .show()
    }

    fun confirmDelete(act: Activity, ids: Collection<Long>, onDone: () -> Unit) {
        if (ids.isEmpty()) return
        MaterialAlertDialogBuilder(act)
            .setMessage(act.getString(R.string.delete_alarms_q, ids.size))
            .setPositiveButton(R.string.delete) { _, _ ->
                Store.load(act).deleteAlarms(act, ids.toList())
                onDone()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    fun toast(ctx: Context, text: String) = Toast.makeText(ctx, text, Toast.LENGTH_SHORT).show()
}

object Palette {
    private val groupColors = intArrayOf(
        R.color.pastel_pink, R.color.pastel_lavender, R.color.pastel_mint,
        R.color.pastel_sky, R.color.pastel_peach,
    )

    fun group(ctx: Context, g: AlarmGroup): Int {
        val i = ((g.id % groupColors.size).toInt() + groupColors.size) % groupColors.size
        return ContextCompat.getColor(ctx, groupColors[i])
    }
}
