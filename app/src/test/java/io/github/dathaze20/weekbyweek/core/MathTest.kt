package io.github.dathaze20.weekbyweek.core

import io.github.dathaze20.weekbyweek.data.AppData
import io.github.dathaze20.weekbyweek.data.AppSettings
import io.github.dathaze20.weekbyweek.data.SideEffectLog
import io.github.dathaze20.weekbyweek.data.WeightLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MathTest {
    private val sema = Medicines.find("ozempic").level!!

    @Test fun `semaglutide level matches the checked values`() {
        // 0.5 mg a week for a year. Checked against a separate calculation.
        val doses = (0..51).map { shot(it * 7L, mg = 0.5) }
        fun on(day: Int) = Levels.at(sema, doses, (51 * 7L + day) * 86_400_000L)
        assertEquals(0.516, on(0), 0.002); assertEquals(0.678, on(1), 0.002); assertEquals(0.720, on(2), 0.002)
        assertEquals(0.706, on(3), 0.002); assertEquals(0.516, on(7), 0.002)
    }

    @Test fun `level is zero before any shot and skipped shots add nothing`() {
        assertEquals(0.0, Levels.at(sema, emptyList(), 1), 0.0)
        assertEquals(0.0, Levels.at(sema, listOf(shot(1, skipped = true)), 5 * 86_400_000L), 0.0)
    }

    @Test fun `medicines without a checked model have no curve`() = listOf("trulicity", "saxenda", "rybelsus", "foundayo").forEach { assertNull(Medicines.find(it).level) }

    @Test fun `every known dose is within its label maximum`() = Medicines.all.filter { it.maxMg != null }.forEach { m ->
        assertTrue(m.brand, m.doses.isNotEmpty() && m.doses.all { it <= m.maxMg!! } && m.steps.all { it.mg in m.doses } && m.setId != null)
        assertEquals(m.brand, m.doses.sorted(), m.doses)
    }

    @Test fun `units convert and read what people type`() {
        assertEquals(180.0, Units.kgToShown(Units.shownToKg(180.0, false), false), 1e-9)
        assertEquals(180.5, Units.parse("180.5")!!, 0.0); assertEquals(180.5, Units.parse("180,5")!!, 0.0)
        assertEquals(1200.0, Units.parse("1,200")!!, 0.0); assertEquals(5.0, Units.parse("5.")!!, 0.0)
        listOf("", "-4", "abc", "1.2.3", "NaN", "1e9").forEach { assertNull(it, Units.parse(it)) }
        assertEquals("0.25 mg", Units.mg(0.25)); assertEquals("15 mg", Units.mg(15.0)); assertEquals("5 ft 6 in", Units.height(167.64, false))
        assertEquals("6 ft 0 in", Units.height(182.88, false))
    }

    @Test fun `syringe units`() {
        assertEquals(10.0, Units.syringeUnits(0.25, 2.5), 1e-9)
        assertEquals(0.25, Units.mgFromUnits(10.0, 2.5), 1e-9)
    }

    private fun weight(day: Long, kg: Double, at: Long = day * 1000) = WeightLog(at = at, day = day, kg = kg)

    @Test fun `the last weigh in of a day wins`() =
        assertEquals(79.0, Weights.daily(listOf(weight(1, 80.0, 1), weight(1, 79.0, 2))).single().kg, 0.0)

    @Test fun `pace waits for enough weigh ins`() {
        val days = Weights.daily(listOf(weight(1, 90.0), weight(8, 89.5), weight(15, 89.0)))
        assertNull(Weights.weeklyPace(days, 20))
        assertEquals(-0.5, Weights.weeklyPace(days + DayWeight(22, 88.5), 22)!!, 1e-9)
    }

    @Test fun `a finish date is only given when heading there`() {
        assertEquals(170L, Weights.finishDay(90.0, 80.0, -1.0, 100))
        assertNull(Weights.finishDay(90.0, 80.0, 0.5, 100))
        assertNull(Weights.finishDay(90.0, 80.0, 0.0, 100))
    }

    @Test fun `goal progress works down and up`() {
        assertEquals(0.5, GoalProgress(100.0, 90.0, 80.0).fraction, 1e-9)
        assertEquals(0.5, GoalProgress(50.0, 55.0, 60.0).fraction, 1e-9)
        assertEquals(0.0, GoalProgress(100.0, 103.0, 80.0).fraction, 1e-9)
        assertTrue(GoalProgress(100.0, 79.0, 80.0).reached)
    }

    @Test fun `loss by dose uses the doses really taken`() {
        val taken = listOf(shot(0, mg = 0.25), shot(7, mg = 0.25), shot(14, mg = 0.5), shot(21, mg = 0.5))
        val days = listOf(DayWeight(0, 90.0), DayWeight(14, 89.0), DayWeight(28, 87.0))
        assertEquals(listOf(0.25 to -1.0, 0.5 to -2.0), Weights.byDose(taken, days, 30).map { it.mg to it.changeKg })
    }

    @Test fun `a side effect pattern needs three different shots`() {
        val taken = listOf(shot(0), shot(7), shot(14))
        fun nausea(day: Long) = SideEffectLog(at = day, day = day, minute = 0, name = "Nausea", severity = 4)
        assertNull(Insights.sideEffect(listOf(nausea(1), nausea(1), nausea(2)), taken))
        val found = Insights.sideEffect(listOf(nausea(1), nausea(8), nausea(15)), taken)
        assertNotNull(found); assertTrue(found!!.text.contains("the day after your shot"))
    }

    @Test fun `no advice about changing a dose anywhere in the wording`() {
        val words = Medicines.all.map(Say::missedRule) + Levels.NOTE
        words.forEach { w -> listOf("increase your dose", "raise your dose", "lower your dose", "too low", "too high").forEach { assertTrue(it !in w.lowercase()) } }
    }

    @Test fun `calories and protein start empty and the rest have a starting number`() {
        val s = AppSettings()
        assertNull(s.caloriesTarget); assertNull(s.proteinTargetG)
        listOf(s.waterTargetMl, s.fiberTargetG, s.stepsTarget, s.exerciseTargetMin).forEach { assertNotNull(it) }
    }

    @Test fun `settings from an older version still open`() {
        assertEquals("Sam", AppSettings.fromJson("""{"name":"Sam","something_old":1}""").name)
        assertTrue(Insights.all(AppData(), emptyList(), 1).isEmpty())
    }
}
