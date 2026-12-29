package io.github.dathaze20.weekbyweek.notify

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.net.toUri
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.dathaze20.weekbyweek.App
import io.github.dathaze20.weekbyweek.MainActivity
import io.github.dathaze20.weekbyweek.R
import io.github.dathaze20.weekbyweek.core.ReminderKind
import io.github.dathaze20.weekbyweek.core.ReminderPlanner
import io.github.dathaze20.weekbyweek.data.AppData
import io.github.dathaze20.weekbyweek.widget.DoseWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

/** Sets the phone's alarms to match [ReminderPlanner]. Safe to run as often as anything changes. */
object Alarms {
    private const val DOSES = "doses"
    private const val OTHER = "other"
    const val RING = "io.github.dathaze20.weekbyweek.RING"
    private const val MAX_MEDICINES = 40

    fun channels(context: Context) {
        context.getSystemService(NotificationManager::class.java).createNotificationChannels(
            listOf(
                NotificationChannel(DOSES, "Dose reminders", NotificationManager.IMPORTANCE_HIGH).apply { description = "When a dose is due, or was not logged" },
                NotificationChannel(OTHER, "Other reminders", NotificationManager.IMPORTANCE_DEFAULT).apply { description = "Supply, open pens, weigh-ins and check-ins" },
            ),
        )
    }

    fun mayNotify(context: Context): Boolean =
        (Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()

    fun mayBeExact(context: Context): Boolean =
        Build.VERSION.SDK_INT < 31 || context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    fun exactSettings(context: Context): Intent? =
        if (Build.VERSION.SDK_INT < 31) null else Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, "package:${context.packageName}".toUri())

    fun reschedule(context: Context, data: AppData, now: ZonedDateTime) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val wanted = ReminderPlanner.plan(data, now).associateBy { it.key }
        // Turn off everything that could have been set before and is no longer wanted.
        val ids = listOf(0L) + data.medicines.map { it.id } + (1L..MAX_MEDICINES)
        ReminderKind.entries.forEach { kind ->
            ids.distinct().map { kind.ordinal * 100_000 + (it % 100_000).toInt() }.filter { it !in wanted }.forEach { key ->
                PendingIntent.getBroadcast(context, key, ring(context), PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)?.let { alarms.cancel(it); it.cancel() }
            }
        }
        wanted.values.forEach { r ->
            val intent = ring(context).putExtra("kind", r.kind.name).putExtra("medicine", r.medicineId).putExtra("title", r.title).putExtra("text", r.text)
            val pending = PendingIntent.getBroadcast(context, r.key, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val at = r.at.toInstant().toEpochMilli()
            if (mayBeExact(context)) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
            else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
        }
    }

    private fun ring(context: Context) = Intent(context, AlarmReceiver::class.java).setAction(RING)

    fun show(context: Context, kind: ReminderKind, medicineId: Long, title: String, text: String) {
        if (!mayNotify(context)) return
        val dose = kind == ReminderKind.DOSE || kind == ReminderKind.FOLLOW_UP || kind == ReminderKind.LATE
        // A follow-up takes the place of the first reminder instead of piling up next to it.
        val id = (if (dose) 0 else kind.ordinal) * 100_000 + (medicineId % 100_000).toInt()
        val open = Intent(context, MainActivity::class.java).putExtra("open", kind.name).putExtra("medicine", medicineId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val note = Notification.Builder(context, if (dose) DOSES else OTHER)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(context.getColor(R.color.brand))
            .setContentTitle(title).setContentText(text).setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(PendingIntent.getActivity(context, id, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            .setAutoCancel(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .build()
        context.getSystemService(NotificationManager::class.java).notify(id, note)
    }

    fun clearDose(context: Context, medicineId: Long) =
        context.getSystemService(NotificationManager::class.java).cancel((medicineId % 100_000).toInt())

    /** A second line of defense twice a day, in case the phone drops an alarm. */
    fun safetyNet(context: Context) = WorkManager.getInstance(context).enqueueUniquePeriodicWork(
        "rearm", ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<RearmWorker>(12, TimeUnit.HOURS).build(),
    )

    suspend fun refresh(context: Context) {
        val app = context.applicationContext as App
        val data = app.repo.read()
        reschedule(app, data, app.repo.now())
        DoseWidget.updateAll(app, data, app.repo.now())
    }
}

class RearmWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result { Alarms.refresh(applicationContext); return Result.success() }
}

/** Rings, and sets everything again after a restart, an update, or a change of clock or time zone. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as App
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (intent.action == Alarms.RING) {
                    val kind = ReminderKind.entries.firstOrNull { it.name == intent.getStringExtra("kind") }
                    val medicine = intent.getLongExtra("medicine", 0)
                    if (kind != null && ReminderPlanner.stillNeeded(kind, medicine, app.repo.read(), app.repo.now().toLocalDate().toEpochDay()))
                        Alarms.show(app, kind, medicine, intent.getStringExtra("title").orEmpty(), intent.getStringExtra("text").orEmpty())
                }
                Alarms.refresh(app)
            } finally {
                pending?.finish()
            }
        }
    }
}
