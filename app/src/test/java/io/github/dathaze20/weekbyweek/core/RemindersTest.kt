package io.github.dathaze20.weekbyweek.core

import io.github.dathaze20.weekbyweek.data.AppSettings
import io.github.dathaze20.weekbyweek.data.SupplyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class RemindersTest {
    private val ny = ZoneId.of("America/New_York")
    private fun time(day: Long, hour: Int, zone: ZoneId = ny) = ZonedDateTime.of(LocalDate.ofEpochDay(day).atTime(hour, 0), zone)
    private fun List<Reminder>.of(kind: ReminderKind) = firstOrNull { it.kind == kind }

    @Test fun `rings on shot day, then once more, then the next morning`() {
        val plan = ReminderPlanner.plan(sample(), time(1000, 7))
        assertEquals(time(1000, 9), plan.of(ReminderKind.DOSE)!!.at)
        assertEquals(time(1000, 12), plan.of(ReminderKind.FOLLOW_UP)!!.at)
        assertEquals(time(1001, 9), plan.of(ReminderKind.LATE)!!.at)
    }

    @Test fun `once logged the next reminder is next week`() {
        val plan = ReminderPlanner.plan(sample(doses = listOf(shot(1000))), time(1000, 10))
        assertEquals(time(1007, 9), plan.of(ReminderKind.DOSE)!!.at)
        assertEquals(time(1007, 12), plan.of(ReminderKind.FOLLOW_UP)!!.at)
    }

    @Test fun `an alarm that rings after logging stays quiet`() {
        assertTrue(ReminderPlanner.stillNeeded(ReminderKind.DOSE, 1, sample(), 1000))
        assertFalse(ReminderPlanner.stillNeeded(ReminderKind.DOSE, 1, sample(doses = listOf(shot(1000))), 1000))
        assertFalse(ReminderPlanner.stillNeeded(ReminderKind.FOLLOW_UP, 1, sample(doses = listOf(shot(1000, skipped = true))), 1000))
        assertFalse(ReminderPlanner.stillNeeded(ReminderKind.DOSE, 99, sample(), 1000))
    }

    @Test fun `nine in the morning stays nine across both clock changes`() {
        listOf(LocalDate.of(2027, 3, 14), LocalDate.of(2027, 11, 7)).forEach { change ->
            val first = change.toEpochDay() - 1
            val base = sample(rules = listOf(io.github.dathaze20.weekbyweek.data.ScheduleRule(1, 1, first, first, 1)), known = "saxenda")
            val before = ReminderPlanner.plan(base, time(first, 8)).of(ReminderKind.DOSE)!!.at
            val after = ReminderPlanner.plan(base, time(first + 1, 8)).of(ReminderKind.DOSE)!!.at
            assertEquals(9, before.hour); assertEquals(9, after.hour)
            assertTrue(java.time.Duration.between(before, after).toHours() != 24L)
        }
    }

    @Test fun `flying somewhere keeps the local hour and the same date`() {
        val tokyo = ZoneId.of("Asia/Tokyo")
        val at = ReminderPlanner.plan(sample(), time(1000, 7, tokyo)).of(ReminderKind.DOSE)!!.at
        assertEquals(time(1000, 9, tokyo), at)
        val state = MedicineState(sample(doses = listOf(shot(1000))), sample().medicines.first(), 1000)
        assertEquals(SlotState.TAKEN, state.slots.first().state)
    }

    @Test fun `supply and the open pen have separate reminders`() {
        val d = sample(doses = listOf(shot(1000)), supply = listOf(SupplyEvent(1, 1, 1001 * 86_400_000L, 1001, "SET", 3)), opened = 1000)
        val plan = ReminderPlanner.plan(d, time(1002, 7))
        assertEquals(time(1028 - 10, 9), plan.of(ReminderKind.SUPPLY)!!.at)
        assertEquals(time(1055, 9), plan.of(ReminderKind.PEN)!!.at)
    }

    @Test fun `the medicine name is hidden unless asked for`() {
        assertFalse(ReminderPlanner.plan(sample(), time(1000, 7)).any { "Ozempic" in it.title + it.text })
        val shown = sample().copy(settings = AppSettings(hideMedicineName = false))
        assertTrue(ReminderPlanner.plan(shown, time(1000, 7)).any { "Ozempic" in it.text })
    }

    @Test fun `turned off means off`() {
        val off = AppSettings(doseReminders = false, supplyReminder = false, penReminder = false)
        assertTrue(ReminderPlanner.plan(sample().copy(settings = off), time(1000, 7)).isEmpty())
        assertNull(ReminderPlanner.plan(sample(), time(1000, 7)).of(ReminderKind.CHECK_IN))
    }

    @Test fun `every reminder has its own number`() {
        val on = AppSettings(weighInReminder = true, checkInReminder = true)
        val plan = ReminderPlanner.plan(sample(opened = 1000).copy(settings = on), time(1000, 7))
        assertEquals(plan.size, plan.map { it.key }.toSet().size)
    }
}
