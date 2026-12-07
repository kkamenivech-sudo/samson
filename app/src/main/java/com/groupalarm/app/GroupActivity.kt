package com.groupalarm.app

import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.TextView
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/** Экран группы, как в часах Samsung: «Выключить все» / «Включить все», + (новый или существующий). */
class GroupActivity : BaseListActivity() {

    companion object {
        const val EXTRA_GROUP = "group_id"
    }

    private var groupId = -1L
    private lateinit var header: MaterialCardView
    private lateinit var summary: TextView
    private lateinit var btnAllOn: Button
    private lateinit var btnAllOff: Button
    private lateinit var emptyView: View

    private fun group(): AlarmGroup? = store().group(groupId)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_group)
        setupList()
        groupId = intent.getLongExtra(EXTRA_GROUP, -1L)
        header = findViewById(R.id.header)
        summary = findViewById(R.id.summary)
        btnAllOn = findViewById(R.id.btnAllOn)
        btnAllOff = findViewById(R.id.btnAllOff)
        emptyView = findViewById(R.id.empty)

        btnAllOn.setOnClickListener { setAll(true) }
        btnAllOff.setOnClickListener { setAll(false) }

        fab.setOnClickListener {
            val g = group() ?: return@setOnClickListener
            val items = arrayOf(getString(R.string.add_new_alarm), getString(R.string.add_existing))
            MaterialAlertDialogBuilder(this)
                .setItems(items) { _, which ->
                    if (which == 0) openEditor(null, g.id) else Dialogs.addExisting(this, g) { refresh() }
                }
                .show()
        }

        findViewById<Button>(R.id.btnRemove).setOnClickListener {
            val ids = selectedIds()
            val s = store()
            s.alarms.filter { it.id in ids }.forEach { it.groupId = null }
            s.commit(this)
            exitSelection()
        }
        findViewById<Button>(R.id.btnDelete).setOnClickListener {
            Dialogs.confirmDelete(this, selectedIds()) { exitSelection() }
        }

        setNormalToolbar()
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun normalTitle(): CharSequence = group()?.name ?: ""
    override fun normalMenu(): Int = R.menu.menu_group

    override fun normalNavigation() {
        toolbar.setNavigationIcon(R.drawable.ic_back)
        toolbar.setNavigationOnClickListener { finish() }
    }

    override fun onNormalMenu(itemId: Int): Boolean {
        val g = group() ?: return false
        when (itemId) {
            R.id.action_rename -> Dialogs.name(this, R.string.rename, g.name) {
                g.name = it
                store().commit(this)
                toolbar.title = it
            }
            R.id.action_delete_group -> Dialogs.deleteGroup(this, g) { finish() }
            else -> return false
        }
        return true
    }

    override fun refresh() {
        val g = group() ?: run {
            finish()
            return
        }
        if (!adapter.selecting) toolbar.title = g.name
        header.setCardBackgroundColor(Palette.group(this, g))
        val items = store().alarmsIn(g.id)
        val on = items.count { it.enabled }
        summary.text = if (items.isEmpty()) {
            getString(R.string.group_no_alarms)
        } else {
            getString(R.string.group_summary, on, items.size)
        }
        btnAllOff.isEnabled = on > 0
        btnAllOn.isEnabled = on < items.size
        adapter.submit(items.map { Row.AlarmRow(it) })
        emptyView.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun setAll(on: Boolean) {
        val g = group() ?: return
        val s = store()
        val items = s.alarmsIn(g.id)
        if (items.isEmpty()) return
        s.setAll(this, items, on)
        refresh()
        if (on) items.minOfOrNull { Scheduler.nextTime(it) }?.let { toastUntil(it) }
    }
}
