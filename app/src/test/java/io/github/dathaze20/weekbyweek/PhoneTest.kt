package io.github.dathaze20.weekbyweek

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Intent
import android.os.Looper
import android.widget.FrameLayout
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.dathaze20.weekbyweek.core.Form
import io.github.dathaze20.weekbyweek.core.ReminderKind
import io.github.dathaze20.weekbyweek.data.*
import io.github.dathaze20.weekbyweek.notify.AlarmReceiver
import io.github.dathaze20.weekbyweek.notify.Alarms
import io.github.dathaze20.weekbyweek.widget.DoseWidget
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.ZonedDateTime

/** The real app from the manifest, with its real database file, alarms, notifications and widget. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 33, 36])
class PhoneTest {
    private val app = ApplicationProvider.getApplicationContext<App>()
    private val alarms = shadowOf(app.getSystemService(AlarmManager::class.java))
    private val notes = shadowOf(app.getSystemService(NotificationManager::class.java))
    private val today = ZonedDateTime.now().toLocalDate().toEpochDay()

    private fun until(what: String, check: () -> Boolean) {
        repeat(200) { shadowOf(Looper.getMainLooper()).idle(); if (check()) return; Thread.sleep(25) }
        throw AssertionError("Never happened: $what")
    }
    private fun add(first: Long): Long = runBlocking {
        app.repo.settings { it.copy(setupDone = true) }
        app.repo.add(NewMedicine(Medicine(known = "ozempic", name = "Ozempic", generic = "Semaglutide", form = Form.PEN.name, startDay = first), first, 7, listOf(PlanStep(medicineId = 0, fromDay = first, mg = 0.25)), 4))
    }

    @Test fun `the app opens`() {
        ActivityScenario.launch(MainActivity::class.java).use { s ->
            shadowOf(Looper.getMainLooper()).idle()
            s.onActivity { assertFalse(it.isFinishing) }
        }
    }

    @Test fun `saving a medicine sets alarms and a reminder shows only while it is needed`() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val id = add(today)
        until("alarms set") { alarms.scheduledAlarms.isNotEmpty() }
        val ring = Intent(app, AlarmReceiver::class.java).setAction(Alarms.RING).putExtra("kind", ReminderKind.DOSE.name).putExtra("medicine", id).putExtra("title", "Time for your shot").putExtra("text", "x")
        app.sendBroadcast(ring); until("reminder shown") { notes.size() == 1 }
        runBlocking { app.repo.saveDose(DoseLog(medicineId = id, at = System.currentTimeMillis(), day = today, minute = 600, slotDay = today, mg = 0.25)) }
        Alarms.clearDose(app, id); assertEquals(0, notes.size())
        app.sendBroadcast(ring); repeat(20) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(25) }
        assertEquals("logged already, so it must stay quiet", 0, notes.size())
    }

    @Test fun `a restart sets the alarms again`() {
        add(today + 2)
        until("set once") { alarms.scheduledAlarms.isNotEmpty() }
        alarms.scheduledAlarms.toList().forEach { it.operation?.let(app.getSystemService(AlarmManager::class.java)::cancel) }
        AlarmReceiver().onReceive(app, Intent(Intent.ACTION_BOOT_COMPLETED))
        until("set again") { alarms.scheduledAlarms.isNotEmpty() }
    }

    @Test fun `the widget draws and keeps the name private`() {
        add(today + 3)
        val face = DoseWidget.face(runBlocking { app.repo.read() }, ZonedDateTime.now())
        assertEquals("In 3 days", face.main); assertEquals("Next dose", face.label); assertFalse("mg" in face.detail)
        val view = DoseWidget.views(app, face).apply(app, FrameLayout(app))
        assertEquals("In 3 days", view.findViewById<TextView>(R.id.widget_when).text.toString())
    }
}
