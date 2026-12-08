package com.disiplin.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import java.time.LocalDate

class StreakWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) {
        Store.init(c)
        ids.forEach { m.updateAppWidget(it, build(c)) }
    }

    companion object {
        fun build(c: Context): RemoteViews {
            val v = RemoteViews(c.packageName, R.layout.widget)
            val today = LocalDate.now().toEpochDay()
            val ts = Store.tasks()
            v.setTextViewText(R.id.w_days, "${Store.days()}")
            v.setTextViewText(R.id.w_tasks, "Bugün ${ts.count { Store.isDone(today, it.id) }}/${ts.size} görev")
            v.setTextViewText(R.id.w_quote, Coach.quoteOfDay(today))
            v.setOnClickPendingIntent(
                R.id.root,
                PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            )
            return v
        }

        fun refresh(c: Context) {
            AppWidgetManager.getInstance(c).updateAppWidget(ComponentName(c, StreakWidget::class.java), build(c))
        }
    }
}
