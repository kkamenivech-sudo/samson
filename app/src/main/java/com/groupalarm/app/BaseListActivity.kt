package com.groupalarm.app

import android.content.Intent
import android.view.View
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.floatingactionbutton.FloatingActionButton

/** Общая логика списков: клик, переключатель, режим выбора по долгому нажатию. */
abstract class BaseListActivity : AppCompatActivity(), AlarmAdapter.Listener {

    protected lateinit var toolbar: MaterialToolbar
    protected lateinit var adapter: AlarmAdapter
    protected lateinit var list: RecyclerView
    protected lateinit var fab: FloatingActionButton
    protected lateinit var selectionBar: View

    private val backCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            exitSelection()
        }
    }

    abstract fun refresh()
    abstract fun normalTitle(): CharSequence
    abstract fun normalMenu(): Int
    abstract fun onNormalMenu(itemId: Int): Boolean
    open fun normalNavigation() {}
    open fun onMenuReady() {}
    open fun onSelectionChanged(count: Int) {}

    protected fun store(): Store = Store.load(this)

    /** Вызывать сразу после setContentView. */
    protected fun setupList() {
        toolbar = findViewById(R.id.toolbar)
        list = findViewById(R.id.list)
        fab = findViewById(R.id.fab)
        selectionBar = findViewById(R.id.selectionBar)
        list.layoutManager = LinearLayoutManager(this)
        adapter = AlarmAdapter(this)
        list.adapter = adapter
        onBackPressedDispatcher.addCallback(this, backCallback)
    }

    protected fun setNormalToolbar() {
        toolbar.title = normalTitle()
        toolbar.menu.clear()
        toolbar.inflateMenu(normalMenu())
        toolbar.setOnMenuItemClickListener { onNormalMenu(it.itemId) }
        toolbar.navigationIcon = null
        normalNavigation()
        onMenuReady()
    }

    fun openEditor(alarmId: Long?, groupId: Long?) {
        val i = Intent(this, EditAlarmActivity::class.java)
        if (alarmId != null) i.putExtra(EditAlarmActivity.EXTRA_ID, alarmId)
        if (groupId != null) i.putExtra(EditAlarmActivity.EXTRA_GROUP, groupId)
        startActivity(i)
    }

    fun toastUntil(time: Long) {
        Dialogs.toast(this, getString(R.string.will_ring, Fmt.until(this, time)))
    }

    // ---------- Будильники ----------

    override fun onAlarmClick(a: Alarm) {
        if (adapter.selecting) toggleSelected(a.id) else openEditor(a.id, null)
    }

    override fun onAlarmLongClick(a: Alarm) {
        if (adapter.selecting) toggleSelected(a.id) else enterSelection(a.id)
    }

    override fun onAlarmToggle(a: Alarm, on: Boolean) {
        a.enabled = on
        if (!on) Scheduler.cancelSnooze(this, a.id)
        store().commit(this)
        list.post { refresh() }
        if (on) toastUntil(Scheduler.nextTime(a))
    }

    // ---------- Режим выбора ----------

    protected fun enterSelection(firstId: Long) {
        adapter.selecting = true
        adapter.selected.clear()
        adapter.selected.add(firstId)
        backCallback.isEnabled = true
        fab.hide()
        selectionBar.visibility = View.VISIBLE
        toolbar.menu.clear()
        toolbar.inflateMenu(R.menu.menu_select)
        toolbar.setOnMenuItemClickListener {
            if (it.itemId == R.id.action_select_all) {
                selectAll()
                true
            } else {
                false
            }
        }
        toolbar.setNavigationIcon(R.drawable.ic_close)
        toolbar.setNavigationOnClickListener { exitSelection() }
        updateSelection()
    }

    protected fun exitSelection() {
        adapter.selecting = false
        adapter.selected.clear()
        backCallback.isEnabled = false
        fab.show()
        selectionBar.visibility = View.GONE
        setNormalToolbar()
        refresh()
    }

    protected fun selectedIds(): List<Long> = adapter.selected.toList()

    private fun toggleSelected(id: Long) {
        if (!adapter.selected.add(id)) adapter.selected.remove(id)
        updateSelection()
    }

    private fun selectAll() {
        val ids = adapter.alarmIds()
        if (adapter.selected.containsAll(ids)) adapter.selected.clear() else adapter.selected.addAll(ids)
        updateSelection()
    }

    private fun updateSelection() {
        toolbar.title = getString(R.string.selected_n, adapter.selected.size)
        adapter.redraw()
        onSelectionChanged(adapter.selected.size)
    }
}
