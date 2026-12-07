package com.groupalarm.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/** Виджет группы: нажатие включает/выключает все будильники группы. */
class GroupWidget : AppWidgetProvider() {

    companion object {
        const val ACTION_TOGGLE = "com.groupalarm.app.WIDGET_TOGGLE"
        private const val PREFS = "widgets"

        fun setGroup(ctx: Context, widgetId: Int, groupId: Long) {
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putLong("w$widgetId", groupId).commit()
        }

        private fun groupFor(ctx: Context, widgetId: Int): Long? =
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getLong("w$widgetId", -1L).takeIf { it >= 0 }

        fun updateAll(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, GroupWidget::class.java))
            for (id in ids) render(ctx, mgr, id)
        }

        fun render(ctx: Context, mgr: AppWidgetManager, widgetId: Int) {
            val views = RemoteViews(ctx.packageName, R.layout.widget_group)
            val s = Store.load(ctx)
            val g = s.group(groupFor(ctx, widgetId))
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            if (g == null) {
                views.setTextViewText(R.id.wName, ctx.getString(R.string.widget_no_group))
                views.setTextViewText(R.id.wTimes, ctx.getString(R.string.widget_tap_to_open))
                views.setViewVisibility(R.id.wOn, View.GONE)
                views.setViewVisibility(R.id.wOff, View.GONE)
                val open = PendingIntent.getActivity(
                    ctx, widgetId, Intent(ctx, MainActivity::class.java), flags
                )
                views.setOnClickPendingIntent(R.id.wRoot, open)
            } else {
                val alarms = s.alarmsIn(g.id)
                val on = alarms.any { it.enabled }
                views.setTextViewText(R.id.wName, g.name)
                views.setTextViewText(
                    R.id.wTimes,
                    if (alarms.isEmpty()) ctx.getString(R.string.group_no_alarms)
                    else alarms.joinToString("  ") { Fmt.time(ctx, it.hour, it.minute) }
                )
                views.setViewVisibility(R.id.wOn, if (on) View.VISIBLE else View.GONE)
                views.setViewVisibility(R.id.wOff, if (on) View.GONE else View.VISIBLE)
                val toggle = Intent(ctx, GroupWidget::class.java)
                    .setAction(ACTION_TOGGLE)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                views.setOnClickPendingIntent(R.id.wRoot, PendingIntent.getBroadcast(ctx, widgetId, toggle, flags))
            }
            mgr.updateAppWidget(widgetId, views)
        }
    }

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) render(ctx, mgr, id)
    }

    override fun onDeleted(ctx: Context, appWidgetIds: IntArray) {
        val e = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        for (id in appWidgetIds) e.remove("w$id")
        e.commit()
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        super.onReceive(ctx, intent)
        if (intent.action != ACTION_TOGGLE) return
        val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val s = Store.load(ctx)
        val g = s.group(groupFor(ctx, widgetId)) ?: return
        val items = s.alarmsIn(g.id)
        if (items.isEmpty()) return
        val turnOn = items.none { it.enabled }
        s.setAll(ctx, items, turnOn)
        Dialogs.toast(ctx, ctx.getString(if (turnOn) R.string.widget_turned_on else R.string.widget_turned_off, g.name))
    }
}

/** Выбор группы при добавлении виджета на рабочий стол. */
class GroupWidgetConfigActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)
        val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        val groups = Store.load(this).groups.toList()
        if (groups.isEmpty()) {
            Dialogs.toast(this, getString(R.string.widget_need_group))
            finish()
            return
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.widget_pick_group)
            .setItems(groups.map { it.name }.toTypedArray()) { _, which ->
                GroupWidget.setGroup(this, widgetId, groups[which].id)
                GroupWidget.render(this, AppWidgetManager.getInstance(this), widgetId)
                setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
                finish()
            }
            .setOnCancelListener { finish() }
            .show()
    }
}
