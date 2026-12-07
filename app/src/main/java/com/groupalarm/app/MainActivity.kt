package com.groupalarm.app

import android.Manifest
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import android.widget.ImageView
import androidx.core.content.ContextCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder

class MainActivity : BaseListActivity() {

    private lateinit var nextText: TextView
    private lateinit var emptyView: View
    private lateinit var btnGroup: Button
    private lateinit var headerArt: ImageView
    private lateinit var headerPicture: ImageView

    private val handler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            updateNext()
            handler.postDelayed(this, 30_000L)
        }
    }

    private val pickPicture =
        registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) {
                if (CustomPicture.save(this, uri)) {
                    Dialogs.toast(this, getString(R.string.picture_set))
                } else {
                    Dialogs.toast(this, getString(R.string.picture_failed))
                }
                updatePicture()
                setNormalToolbar()
            }
        }

    private val notifPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { checkSpecialPermissions() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        setupList()
        nextText = findViewById(R.id.nextAlarm)
        emptyView = findViewById(R.id.empty)
        btnGroup = findViewById(R.id.btnGroup)
        headerArt = findViewById(R.id.headerArt)
        headerPicture = findViewById(R.id.headerPicture)
        updatePicture()

        fab.setOnClickListener { openEditor(null, null) }

        btnGroup.setOnClickListener {
            val ids = selectedIds()
            if (ids.isNotEmpty()) Dialogs.moveToGroup(this, ids) { exitSelection() }
        }
        findViewById<Button>(R.id.btnOn).setOnClickListener { setSelected(true) }
        findViewById<Button>(R.id.btnOff).setOnClickListener { setSelected(false) }
        findViewById<Button>(R.id.btnDelete).setOnClickListener {
            Dialogs.confirmDelete(this, selectedIds()) { exitSelection() }
        }

        setNormalToolbar()
        if (savedInstanceState == null) askPermissions()
    }

    override fun onResume() {
        super.onResume()
        refresh()
        handler.removeCallbacks(ticker)
        handler.postDelayed(ticker, 30_000L)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(ticker)
    }

    // ---------- Тулбар ----------

    override fun normalTitle(): CharSequence = getString(R.string.app_name)
    override fun normalMenu(): Int = R.menu.menu_main

    override fun onMenuReady() {
        val groupsOn = store().groupsEnabled
        toolbar.menu.findItem(R.id.action_groups_toggle)?.isChecked = groupsOn
        toolbar.menu.findItem(R.id.action_new_group)?.isVisible = groupsOn
        toolbar.menu.findItem(R.id.action_clear_picture)?.isVisible = CustomPicture.exists(this)
    }

    override fun onNormalMenu(itemId: Int): Boolean {
        when (itemId) {
            R.id.action_new_group -> Dialogs.createGroup(this, emptyList()) { openGroup(it) }
            R.id.action_groups_toggle -> {
                val s = store()
                s.groupsEnabled = !s.groupsEnabled
                s.commit(this)
                setNormalToolbar()
                refresh()
            }
            R.id.action_picture -> pickPicture.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
            R.id.action_clear_picture -> {
                CustomPicture.clear(this)
                updatePicture()
                setNormalToolbar()
            }
            R.id.action_permissions -> checkSpecialPermissions(force = true)
            R.id.action_battery -> openBatterySettings()
            else -> return false
        }
        return true
    }

    override fun onSelectionChanged(count: Int) {
        btnGroup.visibility = if (store().groupsEnabled) View.VISIBLE else View.GONE
    }

    private fun setSelected(on: Boolean) {
        val ids = selectedIds()
        val s = store()
        s.setAll(this, s.alarms.filter { it.id in ids }, on)
        exitSelection()
    }

    // ---------- Список ----------

    override fun refresh() {
        val s = store()
        val rows = mutableListOf<Row>()
        if (s.groupsEnabled) {
            for (g in s.groups) rows.add(Row.GroupCard(g, s.alarmsIn(g.id)))
            val loose = s.ungrouped()
            if (s.groups.isNotEmpty() && loose.isNotEmpty()) {
                rows.add(Row.Header(getString(R.string.alarms_header)))
            }
            loose.forEach { rows.add(Row.AlarmRow(it)) }
        } else {
            s.sortedAll().forEach { rows.add(Row.AlarmRow(it)) }
        }
        adapter.submit(rows)
        emptyView.visibility = if (rows.isEmpty()) View.VISIBLE else View.GONE
        updateNext()
    }

    private fun updatePicture() {
        val bmp = CustomPicture.load(this)
        if (bmp != null) {
            headerPicture.setImageBitmap(bmp)
            headerPicture.visibility = View.VISIBLE
            headerArt.visibility = View.GONE
        } else {
            headerPicture.visibility = View.GONE
            headerArt.visibility = View.VISIBLE
        }
    }

    private fun updateNext() {
        val n = Scheduler.next(store())
        nextText.text = if (n == null) {
            getString(R.string.no_active)
        } else {
            getString(R.string.next_alarm, Fmt.until(this, n.second))
        }
    }

    // ---------- Группы ----------

    private fun openGroup(g: AlarmGroup) {
        startActivity(Intent(this, GroupActivity::class.java).putExtra(GroupActivity.EXTRA_GROUP, g.id))
    }

    override fun onGroupClick(g: AlarmGroup) = openGroup(g)

    override fun onGroupToggle(g: AlarmGroup, on: Boolean) {
        val s = store()
        val items = s.alarmsIn(g.id)
        if (items.isNotEmpty()) {
            s.setAll(this, items, on)
            if (on) items.minOfOrNull { Scheduler.nextTime(it) }?.let { toastUntil(it) }
        }
        list.post { refresh() }
    }

    // ---------- Разрешения ----------

    private fun askPermissions() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            checkSpecialPermissions()
        }
    }

    private fun checkSpecialPermissions(force: Boolean = false) {
        if (Build.VERSION.SDK_INT >= 31 && !Scheduler.canExact(this)) {
            explain(R.string.perm_exact) {
                openSettings(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
            }
            return
        }
        if (Build.VERSION.SDK_INT >= 34 &&
            !getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
        ) {
            explain(R.string.perm_fullscreen) {
                openSettings(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:$packageName")))
            }
            return
        }
        if (force) Dialogs.toast(this, getString(R.string.perm_all_ok))
    }

    private fun explain(msgRes: Int, action: () -> Unit) {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.perm_title)
            .setMessage(msgRes)
            .setPositiveButton(R.string.open_settings) { _, _ -> action() }
            .setNegativeButton(R.string.later, null)
            .show()
    }

    private fun openSettings(i: Intent) {
        try {
            startActivity(i)
        } catch (e: ActivityNotFoundException) {
            try {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
            } catch (_: ActivityNotFoundException) {
            }
        }
    }

    private fun openBatterySettings() {
        try {
            startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
        } catch (e: Exception) {
            openSettings(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }
}
