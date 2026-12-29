package io.github.dathaze20.weekbyweek.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import io.github.dathaze20.weekbyweek.App
import io.github.dathaze20.weekbyweek.MainActivity
import io.github.dathaze20.weekbyweek.R
import io.github.dathaze20.weekbyweek.core.MedicineState
import io.github.dathaze20.weekbyweek.core.Say
import io.github.dathaze20.weekbyweek.core.SlotState
import io.github.dathaze20.weekbyweek.core.Units
import io.github.dathaze20.weekbyweek.data.AppData
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.ZonedDateTime

/** The next dose on the home screen. */
class DoseWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val app = context.applicationContext as App
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try { updateAll(app, app.repo.read(), app.repo.now()) } finally { pending?.finish() }
        }
    }

    data class Face(val label: String, val main: String, val detail: String, val percent: Int)

    companion object {
        fun face(data: AppData, now: ZonedDateTime): Face {
            val today = now.toLocalDate().toEpochDay()
            val state = data.activeMedicines.map { MedicineState(data, it, today) }.filter { it.next != null }.minByOrNull { it.next!!.day }
                ?: return Face("Week by Week", if (data.settings.setupDone) "Nothing planned" else "Tap to set up", "", 0)
            val next = state.next!!
            // A name on the home screen is a name anyone can read, so it follows the same privacy switch as reminders.
            val hide = data.settings.hideMedicineName || data.settings.appLock
            val main = when (next.state) {
                SlotState.LATE -> "Not logged"
                SlotState.DUE -> "Today"
                else -> Say.inDays(next.day - today)
            }
            val dose = state.nextMg?.let { ", ${Units.mg(it)}" }.orEmpty()
            return Face(
                label = if (hide) "Next dose" else state.medicine.name,
                main = main,
                detail = Say.day(next.day, today) + if (hide) "" else dose,
                percent = (state.cycleFraction * 100).toInt(),
            )
        }

        fun views(context: Context, face: Face): RemoteViews = RemoteViews(context.packageName, R.layout.dose_widget).apply {
            setTextViewText(R.id.widget_label, face.label)
            setTextViewText(R.id.widget_when, face.main)
            setTextViewText(R.id.widget_detail, face.detail)
            setProgressBar(R.id.widget_bar, 100, face.percent, false)
            val open = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            setOnClickPendingIntent(R.id.widget, PendingIntent.getActivity(context, 7, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        }

        fun updateAll(context: Context, data: AppData, now: ZonedDateTime) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, DoseWidget::class.java))
            if (ids.isNotEmpty()) manager.updateAppWidget(ids, views(context, face(data, now)))
        }

        /** False when the home screen cannot take a widget this way. */
        fun offer(context: Context): Boolean {
            val manager = AppWidgetManager.getInstance(context) ?: return false
            return manager.isRequestPinAppWidgetSupported && manager.requestPinAppWidget(ComponentName(context, DoseWidget::class.java), null, null)
        }
    }
}
