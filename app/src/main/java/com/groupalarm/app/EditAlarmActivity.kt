package com.groupalarm.app

import android.content.ActivityNotFoundException
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.format.DateFormat
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.Spinner
import android.widget.TextView
import android.widget.TimePicker
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.IntentCompat
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import java.util.Calendar

class EditAlarmActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_ID = "id"
        const val EXTRA_GROUP = "group"
    }

    private var alarm: Alarm? = null
    private var ringtone: String? = null

    private lateinit var timePicker: TimePicker
    private lateinit var label: EditText
    private lateinit var groupSpinner: Spinner
    private lateinit var snoozeSpinner: Spinner
    private lateinit var vibrate: MaterialSwitch
    private lateinit var math: MaterialSwitch
    private lateinit var soundName: TextView
    private val chips = mutableListOf<Chip>()
    private val snoozeValues = intArrayOf(5, 10, 15, 20, 30)

    private val pickRingtone =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
            val data = res.data
            if (res.resultCode == RESULT_OK && data != null) {
                val uri = IntentCompat.getParcelableExtra(
                    data, RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java
                )
                ringtone = uri?.toString()
                updateSoundName()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_edit)
        val s = Store.load(this)

        val id = intent.getLongExtra(EXTRA_ID, -1L)
        alarm = if (id >= 0) s.alarm(id) else null
        val a = alarm

        val toolbar = findViewById<MaterialToolbar>(R.id.toolbar)
        toolbar.setTitle(if (a == null) R.string.new_alarm else R.string.edit_alarm)
        toolbar.setNavigationOnClickListener { finish() }
        if (a != null) {
            toolbar.inflateMenu(R.menu.menu_edit)
            toolbar.setOnMenuItemClickListener { item ->
                if (item.itemId == R.id.action_delete) {
                    delete()
                    true
                } else {
                    false
                }
            }
        }

        // Время
        timePicker = findViewById(R.id.timePicker)
        timePicker.setIs24HourView(DateFormat.is24HourFormat(this))
        val now = Calendar.getInstance()
        timePicker.hour = a?.hour ?: now.get(Calendar.HOUR_OF_DAY)
        timePicker.minute = a?.minute ?: now.get(Calendar.MINUTE)

        // Дни недели
        val chipGroup = findViewById<ChipGroup>(R.id.days)
        val names = resources.getStringArray(R.array.days_short)
        for (i in 0..6) {
            val chip = layoutInflater.inflate(R.layout.item_day_chip, chipGroup, false) as Chip
            chip.text = names[i]
            chip.isChecked = a?.hasDay(i) ?: false
            chipGroup.addView(chip)
            chips.add(chip)
        }

        // Название
        label = findViewById(R.id.label)
        label.setText(a?.label ?: "")

        // Группа
        groupSpinner = findViewById(R.id.group)
        val groupNames = listOf(getString(R.string.no_group)) + s.groups.map { it.name }
        groupSpinner.adapter =
            ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, groupNames)
        val presetGroup: Long? = a?.groupId
            ?: intent.getLongExtra(EXTRA_GROUP, -1L).takeIf { it >= 0 }
        val gi = s.groups.indexOfFirst { it.id == presetGroup }
        groupSpinner.setSelection(if (gi >= 0) gi + 1 else 0)

        // Мелодия
        ringtone = a?.ringtone
        soundName = findViewById(R.id.soundName)
        updateSoundName()
        findViewById<View>(R.id.soundRow).setOnClickListener { pickSound() }

        // Вибрация
        vibrate = findViewById(R.id.vibrate)
        vibrate.isChecked = a?.vibrate ?: true

        // «Точно проснуться» — по умолчанию выключено
        math = findViewById(R.id.math)
        math.isChecked = a?.mathChallenge ?: false

        // Строка группы видна, только если группы включены в меню
        if (!s.groupsEnabled) findViewById<View>(R.id.groupRow).visibility = View.GONE

        // Интервал повтора
        snoozeSpinner = findViewById(R.id.snooze)
        snoozeSpinner.adapter = ArrayAdapter(
            this, android.R.layout.simple_spinner_dropdown_item,
            snoozeValues.map { getString(R.string.minutes_n, it) }
        )
        val si = snoozeValues.indexOf(a?.snoozeMinutes ?: 5)
        snoozeSpinner.setSelection(if (si >= 0) si else 0)

        findViewById<Button>(R.id.save).setOnClickListener { save() }
    }

    private fun save() {
        val s = Store.load(this)
        var days = 0
        chips.forEachIndexed { i, c -> if (c.isChecked) days = days or (1 shl i) }
        val gPos = groupSpinner.selectedItemPosition
        val groupId = if (!s.groupsEnabled) alarm?.groupId
            else if (gPos > 0 && gPos - 1 < s.groups.size) s.groups[gPos - 1].id else null

        val a = alarm ?: Alarm(s.newId()).also { s.alarms.add(it) }
        a.hour = timePicker.hour
        a.minute = timePicker.minute
        a.days = days
        a.label = label.text.toString().trim()
        a.groupId = groupId
        a.vibrate = vibrate.isChecked
        a.mathChallenge = math.isChecked
        a.ringtone = ringtone
        a.snoozeMinutes = snoozeValues[snoozeSpinner.selectedItemPosition.coerceIn(0, snoozeValues.size - 1)]
        a.enabled = true

        Scheduler.cancelSnooze(this, a.id)
        s.commit(this)
        Toast.makeText(
            this,
            getString(R.string.will_ring, Fmt.until(this, Scheduler.nextTime(a))),
            Toast.LENGTH_SHORT
        ).show()
        finish()
    }

    private fun delete() {
        val a = alarm ?: return
        MaterialAlertDialogBuilder(this)
            .setMessage(R.string.delete_alarm_q)
            .setPositiveButton(R.string.delete) { _, _ ->
                Store.load(this).deleteAlarms(this, listOf(a.id))
                finish()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun pickSound() {
        val current: Uri = ringtone?.let { Uri.parse(it) } ?: Settings.System.DEFAULT_ALARM_ALERT_URI
        val i = Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI, Settings.System.DEFAULT_ALARM_ALERT_URI)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, current)
        try {
            pickRingtone.launch(i)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, R.string.no_picker, Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateSoundName() {
        val r = ringtone
        soundName.text = if (r == null) {
            getString(R.string.sound_default)
        } else {
            try {
                RingtoneManager.getRingtone(this, Uri.parse(r))?.getTitle(this)
                    ?: getString(R.string.sound_custom)
            } catch (e: Exception) {
                getString(R.string.sound_custom)
            }
        }
    }
}
