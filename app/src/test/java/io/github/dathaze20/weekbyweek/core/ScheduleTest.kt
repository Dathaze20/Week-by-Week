package io.github.dathaze20.weekbyweek.core

import io.github.dathaze20.weekbyweek.data.AppData
import io.github.dathaze20.weekbyweek.data.DoseLog
import io.github.dathaze20.weekbyweek.data.Medicine
import io.github.dathaze20.weekbyweek.data.Pause
import io.github.dathaze20.weekbyweek.data.PlanStep
import io.github.dathaze20.weekbyweek.data.ScheduleRule
import io.github.dathaze20.weekbyweek.data.SupplyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val DAY = 86_400_000L

/** Made-up person, made-up numbers. Day 1000 is the first shot. */
fun sample(
    known: String = "ozempic", every: Int = 7, steps: List<Pair<Long, Double>> = listOf(1000L to 0.25), doses: List<DoseLog> = emptyList(),
    pauses: List<Pause> = emptyList(), supply: List<SupplyEvent> = emptyList(), rules: List<ScheduleRule>? = null, opened: Long? = null,
) = AppData(
    medicines = listOf(Medicine(id = 1, known = known, name = Medicines.find(known).brand, generic = "", form = Form.PEN.name, startDay = 1000, discardDays = 56, openedDay = opened)),
    rules = rules ?: listOf(ScheduleRule(1, 1, 1000, 1000, every)),
    steps = steps.mapIndexed { i, (d, mg) -> PlanStep(i + 1L, 1, d, mg) }, doses = doses, pauses = pauses, supply = supply,
)

fun shot(day: Long, slot: Long? = day, mg: Double = 0.25, skipped: Boolean = false, site: Site? = null, id: Long = day) =
    DoseLog(id = id, medicineId = 1, at = day * DAY, day = day, minute = 540, slotDay = slot, mg = mg, skipped = skipped, site = site?.name)

private fun AppData.on(day: Long) = MedicineState(this, medicines.first(), day)

class ScheduleTest {
    @Test fun `weekly slots land on the same weekday`() =
        assertEquals(listOf(1000L, 1007L, 1014L), sample().on(1000).slots.take(3).map { it.day })

    @Test fun `nothing is logged by itself`() {
        val s = sample().on(1000)
        assertEquals(SlotState.DUE, s.next!!.state)
        assertNull(s.lastTaken)
        assertNull(s.daysSinceLast)
    }

    @Test fun `ozempic can be late for five days and not six`() {
        assertEquals(SlotState.LATE, sample().on(1005).slots.first().state)
        assertEquals(SlotState.MISSED, sample().on(1006).slots.first().state)
        assertEquals(1007L, sample().on(1006).next!!.day)
    }

    @Test fun `mounjaro can be late for four days`() {
        assertEquals(SlotState.LATE, sample("mounjaro").on(1004).slots.first().state)
        assertEquals(SlotState.MISSED, sample("mounjaro").on(1005).slots.first().state)
    }

    @Test fun `wegovy needs more than two days and trulicity at least three`() {
        assertEquals(SlotState.LATE, sample("wegovy").on(1004).slots.first().state)
        assertEquals(SlotState.MISSED, sample("wegovy").on(1005).slots.first().state)
        assertEquals(SlotState.LATE, sample("trulicity").on(1004).slots.first().state)
        assertEquals(SlotState.MISSED, sample("trulicity").on(1005).slots.first().state)
    }

    @Test fun `a daily medicine missed yesterday is simply missed`() =
        assertEquals(SlotState.MISSED, sample("saxenda", every = 1).on(1001).slots.first().state)

    @Test fun `a late shot fills its own week and an early one the next`() {
        val late = sample().on(1003)
        assertEquals(1000L, late.slotForDay(1003))
        val taken = sample(doses = listOf(shot(1000))).on(1005)
        assertEquals(1007L, taken.slotForDay(1005))
        assertNull(taken.slotForDay(1002))
    }

    @Test fun `past shots added before tracking started are extra`() =
        assertNull(sample().on(1001).slotForDay(980))

    @Test fun `moving the day keeps the old weeks where they were`() {
        val rules = listOf(ScheduleRule(1, 1, 1000, 1000, 7), ScheduleRule(2, 1, 1008, 1010, 7))
        assertEquals(listOf(1000L, 1007L, 1010L, 1017L), sample(rules = rules).on(1000).slots.take(4).map { it.day })
    }

    @Test fun `a planned pause is not a missed shot`() {
        val d = sample(doses = listOf(shot(1000), shot(1021)), pauses = listOf(Pause(1, 1, 1005, 1018)))
        val s = d.on(1022)
        assertEquals(listOf(1000L, 1021L), s.slots.filter { it.day <= 1022 }.map { it.day })
        assertEquals(100, s.adherence.percent)
        assertEquals("Paused", d.on(1010).phase)
    }

    @Test fun `adherence counts missed and skipped but not the open week`() {
        val a = sample(doses = listOf(shot(1000), shot(1009, slot = 1007), shot(1014, skipped = true), shot(1028))).on(1036).adherence
        assertEquals(3, a.taken); assertEquals(5, a.expected); assertEquals(2, a.onTime); assertEquals(1, a.streak)
        assertNull(sample().on(1000).adherence.percent)
    }

    @Test fun `deleting a shot opens its week again`() {
        assertEquals(1007L, sample(doses = listOf(shot(1000))).on(1001).next!!.day)
        assertEquals(1000L, sample().on(1001).next!!.day)
    }

    @Test fun `the label plan steps up only as far as the label goes by itself`() {
        val plan = Schedule.labelPlan(Medicines.find("ozempic"), 1, 0.25, 1000)
        assertEquals(listOf(1000L to 0.25, 1028L to 0.5), plan.map { it.fromDay to it.mg })
        assertEquals(1, Schedule.labelPlan(Medicines.find("ozempic"), 1, 2.0, 1000).size)
    }

    @Test fun `staying longer moves every later step`() {
        val steps = listOf(PlanStep(1, 1, 1000, 0.25), PlanStep(2, 1, 1028, 0.5), PlanStep(3, 1, 1056, 1.0))
        assertEquals(listOf(1000L, 1028L, 1070L), Schedule.hold(steps, 1030, 14).map { it.fromDay })
    }

    @Test fun `stepping back returns to the plan after`() {
        val steps = listOf(PlanStep(1, 1, 1000, 0.25), PlanStep(2, 1, 1028, 0.5), PlanStep(3, 1, 1056, 1.0))
        val back = Schedule.stepBack(steps, 1, 1035, 0.25, 14)
        assertEquals(0.25, Schedule.doseOn(back, 1036)!!, 0.0)
        assertEquals(0.5, Schedule.doseOn(back, 1049)!!, 0.0)
        assertEquals(1.0, Schedule.doseOn(back, 1070)!!, 0.0)
    }

    @Test fun `supply follows edits and deletes`() {
        val supply = listOf(SupplyEvent(1, 1, 1000 * DAY - 1, 999, "SET", 4), SupplyEvent(2, 1, 1010 * DAY, 1010, "REFILL", 4))
        assertEquals(6, sample(doses = listOf(shot(1000), shot(1007)), supply = supply).on(1011).dosesLeft)
        assertEquals(7, sample(doses = listOf(shot(1000)), supply = supply).on(1011).dosesLeft)
        assertEquals(7, sample(doses = listOf(shot(1000), shot(1007, skipped = true)), supply = supply).on(1011).dosesLeft)
        assertNull(sample().on(1011).dosesLeft)
    }

    @Test fun `running out is the first week with nothing left`() {
        val d = sample(doses = listOf(shot(1000)), supply = listOf(SupplyEvent(1, 1, 1001 * DAY, 1001, "SET", 2)))
        assertEquals(1021L, d.on(1002).runsOutDay)
    }

    @Test fun `an open pen has its own end date`() = assertEquals(1056L, sample(opened = 1000).on(1001).discardDay)

    @Test fun `a second shot too soon is caught`() {
        val s = sample(doses = listOf(shot(1000))).on(1001)
        assertNotNull(s.possibleDouble(1001 * DAY))
        assertNull(s.possibleDouble(1007 * DAY))
        assertNull(s.possibleDouble(1000 * DAY, ignoring = 1000))
    }

    @Test fun `sites rotate through all eight before repeating`() {
        val taken = ArrayList<DoseLog>()
        repeat(8) { i -> val d = 1000L + i * 7; taken += shot(d, site = Sites.suggest(taken, d, 7)) }
        assertEquals(8, taken.map { it.site }.toSet().size)
        assertEquals(taken.first().site, Sites.suggest(taken, 1056, 7).name)
        assertTrue(Sites.status(taken, 1056, 7).first { it.site.name == taken.last().site }.resting)
        assertFalse(Sites.status(taken, 1056, 7).first { it.site.name == taken.first().site }.resting)
    }
}
