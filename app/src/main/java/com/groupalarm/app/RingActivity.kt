package com.groupalarm.app

import android.animation.ObjectAnimator
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import java.util.Calendar

/** Экран звонящего будильника (поверх экрана блокировки) с задачкой «Точно проснуться». */
class RingActivity : AppCompatActivity() {

    private val stopReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            finish()
        }
    }

    private var taskIndex = -1
    private var typed = ""
    private lateinit var problem: TextView
    private lateinit var answer: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_ring)

        ContextCompat.registerReceiver(
            this, stopReceiver, IntentFilter(AlarmService.ACTION_STOPPED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { /* назад не выключает будильник */ }
        })

        problem = findViewById(R.id.problem)
        answer = findViewById(R.id.answer)
        taskIndex = savedInstanceState?.getInt("task", -1) ?: -1
        typed = savedInstanceState?.getString("typed") ?: ""
        buildKeypad()
        val bmp = CustomPicture.load(this)
        if (bmp != null) {
            findViewById<ImageView>(R.id.ringPicture).apply {
                setImageBitmap(bmp)
                visibility = View.VISIBLE
            }
            findViewById<View>(R.id.ringArt).visibility = View.GONE
        }

        findViewById<Button>(R.id.btnSnooze).setOnClickListener { send(AlarmService.ACTION_SNOOZE) }
        findViewById<Button>(R.id.btnDismiss).setOnClickListener { send(AlarmService.ACTION_DISMISS) }
        bind()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("task", taskIndex)
        outState.putString("typed", typed)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        bind()
    }

    private fun bind() {
        val id = AlarmService.currentId
        if (id == -1L) {
            finish()
            return
        }
        val a = Store.load(this).alarm(id)
        val now = Calendar.getInstance()
        findViewById<TextView>(R.id.time).text =
            Fmt.time(this, now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE))
        findViewById<TextView>(R.id.label).text =
            a?.label?.takeIf { it.isNotBlank() } ?: getString(R.string.good_morning)
        findViewById<Button>(R.id.btnSnooze).text =
            getString(R.string.snooze_n, a?.snoozeMinutes ?: 5)

        val challenge = a?.mathChallenge ?: false
        findViewById<View>(R.id.mathCard).visibility = if (challenge) View.VISIBLE else View.GONE
        findViewById<View>(R.id.btnDismiss).visibility = if (challenge) View.GONE else View.VISIBLE
        if (challenge) {
            if (taskIndex !in MathTasks.all.indices) taskIndex = MathTasks.randomIndex()
            showTask()
        }
    }

    private fun showTask() {
        problem.text = getString(R.string.math_question, MathTasks.all[taskIndex].question)
        answer.text = typed.ifEmpty { "?" }
        answer.setTextColor(ContextCompat.getColor(this, R.color.ink))
    }

    private fun buildKeypad() {
        val grid = findViewById<GridLayout>(R.id.keypad)
        val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "⌫", "0", "✓")
        val margin = (3 * resources.displayMetrics.density).toInt()
        keys.forEachIndexed { i, key ->
            val b = layoutInflater.inflate(R.layout.item_key, grid, false) as MaterialButton
            b.text = key
            val lp = GridLayout.LayoutParams(
                GridLayout.spec(i / 3, 1f),
                GridLayout.spec(i % 3, 1f),
            )
            lp.width = 0
            lp.setMargins(margin, margin, margin, margin)
            b.layoutParams = lp
            b.setOnClickListener { onKey(key) }
            grid.addView(b)
        }
    }

    private fun onKey(key: String) {
        when (key) {
            "⌫" -> typed = typed.dropLast(1)
            "✓" -> {
                check()
                return
            }
            else -> if (typed.length < 4) typed += key
        }
        showTask()
    }

    private fun check() {
        val value = typed.toIntOrNull()
        if (value != null && value == MathTasks.all[taskIndex].answer) {
            send(AlarmService.ACTION_DISMISS)
            return
        }
        // Неверно: трясём, показываем ошибку и даём новый пример
        answer.setTextColor(ContextCompat.getColor(this, R.color.error_red))
        ObjectAnimator.ofFloat(answer, "translationX", 0f, 28f, -28f, 18f, -18f, 8f, 0f)
            .setDuration(450)
            .start()
        Dialogs.toast(this, getString(R.string.math_wrong))
        answer.postDelayed({
            typed = ""
            taskIndex = MathTasks.randomIndex(taskIndex)
            showTask()
        }, 700)
    }

    private fun send(action: String) {
        startService(AlarmService.intent(this, action))
        finish()
    }

    override fun onDestroy() {
        unregisterReceiver(stopReceiver)
        super.onDestroy()
    }
}
