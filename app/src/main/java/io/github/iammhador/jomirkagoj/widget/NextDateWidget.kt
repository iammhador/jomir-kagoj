package io.github.iammhador.jomirkagoj.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import io.github.iammhador.jomirkagoj.App
import io.github.iammhador.jomirkagoj.MainActivity
import io.github.iammhador.jomirkagoj.R
import io.github.iammhador.jomirkagoj.domain.daysLeft
import io.github.iammhador.jomirkagoj.reminders.Reminders
import io.github.iammhador.jomirkagoj.reminders.upcoming
import kotlinx.coroutines.*
import java.time.LocalDate

/** Shows days only, and no property name, because anyone can see a home screen. */
class NextDateWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val done = goAsync()
        CoroutineScope(Dispatchers.Default).launch { try { refresh(context.applicationContext as App) } finally { done.finish() } }
    }

    companion object {
        suspend fun refresh(app: App) {
            val m = AppWidgetManager.getInstance(app) ?: return
            val ids = m.getAppWidgetIds(ComponentName(app, NextDateWidget::class.java))
            if (ids.isEmpty()) return
            Reminders.refreshWidgetAtMidnight(app)
            val c = ContextCompat.getContextForLanguage(app)
            val r = app.db.dao().remindersNow().filter { it.remind && !it.done }.map { it.upcoming(LocalDate.now(), app.settings.now.offsets) }.minByOrNull { it.due }
            val v = RemoteViews(app.packageName, R.layout.widget_next)
            v.setTextViewText(R.id.title, if (r == null) c.getString(R.string.no_reminders) else Reminders.daysText(c, daysLeft(r.due, LocalDate.now())))
            v.setTextViewText(R.id.detail, r?.title ?: c.getString(R.string.app_name))
            v.setOnClickPendingIntent(R.id.root, PendingIntent.getActivity(app, 3, Intent(app, MainActivity::class.java).putExtra(Reminders.PLACE, "reminders"), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            m.updateAppWidget(ids, v)
        }
    }
}
