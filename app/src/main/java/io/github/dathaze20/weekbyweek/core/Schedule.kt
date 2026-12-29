package io.github.dathaze20.weekbyweek.core

import io.github.dathaze20.weekbyweek.data.AppData
import io.github.dathaze20.weekbyweek.data.DoseLog
import io.github.dathaze20.weekbyweek.data.Medicine
import io.github.dathaze20.weekbyweek.data.Pause
import io.github.dathaze20.weekbyweek.data.PlanStep
import io.github.dathaze20.weekbyweek.data.ScheduleRule
import io.github.dathaze20.weekbyweek.data.SupplyEvent
import kotlin.math.max

enum class SlotState { TAKEN, SKIPPED, UPCOMING, DUE, LATE, MISSED }

data class Slot(val day: Long, val state: SlotState, val log: DoseLog? = null)

data class Adherence(val taken: Int, val expected: Int, val onTime: Int, val streak: Int) {
    val percent: Int? get() = if (expected == 0) null else Math.round(taken * 100f / expected)
    val onTimePercent: Int? get() = if (taken == 0) null else Math.round(onTime * 100f / taken)
}

object Schedule {

    /** Every scheduled day from [from] to [to], with planned pauses taken out. */
    fun slotDays(rules: List<ScheduleRule>, pauses: List<Pause>, from: Long, to: Long): List<Long> {
        val sorted = rules.sortedWith(compareBy({ it.fromDay }, { it.id }))
        val out = ArrayList<Long>()
        sorted.forEachIndexed { i, rule ->
            val end = minOf(to, (sorted.getOrNull(i + 1)?.fromDay ?: Long.MAX_VALUE) - 1)
            val start = maxOf(from, rule.fromDay, rule.anchorDay)
            val every = max(1, rule.everyDays).toLong()
            var day = rule.anchorDay - Math.floorDiv(rule.anchorDay - start, every) * every
            while (day <= end) {
                if (pauses.none { day >= it.fromDay && (it.toDay == null || day <= it.toDay) }) out += day
                day += every
            }
        }
        return out
    }

    /** Whether a dose missed on [slot] may still be taken on [today] by the label's rule. */
    fun lateIsOpen(rule: MissedRule, slot: Long, next: Long?, today: Long): Boolean {
        val late = today - slot
        if (late <= 0) return true
        if (next != null && today >= next) return false
        return when (rule) {
            is MissedRule.WithinDays -> late <= rule.days
            is MissedRule.DaysBeforeNext -> next == null || next - today >= rule.days + if (rule.moreThan) 1 else 0
            MissedRule.SkipToNext -> false
            MissedRule.SoonAsPossible, MissedRule.AskLabel -> true
        }
    }

    /**
     * Which scheduled day a dose taken on [day] belongs to. The one just passed if it is still empty,
     * or the coming one when it is close. Null means it is an extra entry.
     */
    fun slotFor(day: Long, slots: List<Long>, filled: Set<Long>, everyDays: Int, rule: MissedRule): Long? {
        val previous = slots.lastOrNull { it <= day }
        val next = slots.firstOrNull { it > day }
        if (previous != null && previous !in filled && lateIsOpen(rule, previous, next, day)) return previous
        if (next != null && next !in filled && next - day <= everyDays / 2) return next
        return previous?.takeIf { it !in filled }
    }

    fun doseOn(steps: List<PlanStep>, day: Long): Double? {
        val sorted = steps.sortedWith(compareBy({ it.fromDay }, { it.id }))
        return (sorted.lastOrNull { it.fromDay <= day } ?: sorted.firstOrNull())?.mg
    }

    /** Stay on the dose of [today] for [days] more: every later step moves by the same amount. */
    fun hold(steps: List<PlanStep>, today: Long, days: Int): List<PlanStep> =
        steps.map { if (it.fromDay > today) it.copy(fromDay = it.fromDay + days) else it }

    /** Go back to [mg] from [fromDay] for [days], then pick the plan up where it was. */
    fun stepBack(steps: List<PlanStep>, medicineId: Long, fromDay: Long, mg: Double, days: Int): List<PlanStep> {
        val current = doseOn(steps, fromDay) ?: mg
        val before = steps.filter { it.fromDay < fromDay }
        val after = steps.filter { it.fromDay > fromDay }.map { it.copy(fromDay = it.fromDay + days) }
        return before + PlanStep(medicineId = medicineId, fromDay = fromDay, mg = mg) +
            PlanStep(medicineId = medicineId, fromDay = fromDay + days, mg = current) + after
    }

    /** The label's usual steps from [mg] on, starting [startDay]. Just the one dose if the label has no more. */
    fun labelPlan(known: KnownMedicine, medicineId: Long, mg: Double, startDay: Long): List<PlanStep> {
        val at = known.steps.indexOfFirst { it.mg == mg }
        if (at < 0) return listOf(PlanStep(medicineId = medicineId, fromDay = startDay, mg = mg))
        var day = startDay
        return known.steps.drop(at).map { step ->
            PlanStep(medicineId = medicineId, fromDay = day, mg = step.mg).also { day += step.days }
        }
    }
}

/** One medicine with everything worked out for [today]. */
class MedicineState(data: AppData, val medicine: Medicine, val today: Long) {
    val known = Medicines.find(medicine.known)
    val rules = data.rules.filter { it.medicineId == medicine.id }.sortedWith(compareBy({ it.fromDay }, { it.id }))
    val steps = data.steps.filter { it.medicineId == medicine.id }.sortedWith(compareBy({ it.fromDay }, { it.id }))
    val pauses = data.pauses.filter { it.medicineId == medicine.id }.sortedBy { it.fromDay }
    val changes = data.changes.filter { it.medicineId == medicine.id }.sortedByDescending { it.at }
    val logs = data.doses.filter { it.medicineId == medicine.id }.sortedByDescending { it.at }
    val taken = logs.filter { !it.skipped }
    private val supplyEvents = data.supply.filter { it.medicineId == medicine.id }.sortedWith(compareBy({ it.at }, { it.id }))
    val supplyHistory: List<SupplyEvent> = supplyEvents.asReversed()

    val everyDays: Int = (rules.lastOrNull { it.fromDay <= today } ?: rules.firstOrNull())?.everyDays ?: known.everyDays
    val weekly get() = everyDays == 7
    val activePause: Pause? = pauses.firstOrNull { today >= it.fromDay && (it.toDay == null || today <= it.toDay) }

    private val days = Schedule.slotDays(rules, pauses, Long.MIN_VALUE, today + max(everyDays * 60, 60))
    private val bySlot = logs.filter { it.slotDay != null }.groupBy { it.slotDay }
        .mapValues { (_, list) -> list.firstOrNull { !it.skipped } ?: list.first() }

    val slots: List<Slot> = days.mapIndexed { i, day ->
        val log = bySlot[day]
        val state = when {
            log != null -> if (log.skipped) SlotState.SKIPPED else SlotState.TAKEN
            day > today -> SlotState.UPCOMING
            day == today -> SlotState.DUE
            Schedule.lateIsOpen(known.missed, day, days.getOrNull(i + 1), today) -> SlotState.LATE
            else -> SlotState.MISSED
        }
        Slot(day, state, log)
    }

    /** What to do next: a late dose that can still be taken comes before the coming one. */
    val next: Slot? = slots.firstOrNull { it.state == SlotState.LATE || it.state == SlotState.DUE || it.state == SlotState.UPCOMING }
    val following: Slot? = slots.firstOrNull { it.state == SlotState.UPCOMING && it.day != next?.day }
    val recentlyMissed: Slot? = slots.lastOrNull { it.day < today }?.takeIf { it.state == SlotState.MISSED }

    fun doseOn(day: Long): Double? = Schedule.doseOn(steps, day)
    val currentMg: Double? = doseOn(today)
    val nextMg: Double? = next?.let { doseOn(it.day) } ?: currentMg
    val futureSteps = steps.filter { it.fromDay > today }

    val phase: String = when {
        activePause != null -> "Paused"
        futureSteps.isNotEmpty() -> "Stepping up"
        else -> "Steady dose"
    }

    val lastTaken: DoseLog? = taken.firstOrNull()

    /** Day 1 is shot day. Null before the first dose. */
    val cycleDay: Int? = lastTaken?.let { (today - it.day + 1).toInt() }?.takeIf { it >= 1 }
    val cycleFraction: Float = lastTaken?.let { ((today - it.day).toFloat() / everyDays).coerceIn(0f, 1f) } ?: 0f

    fun slotForDay(day: Long, ignoring: Long? = null): Long? {
        val filled = logs.filter { it.id != ignoring }.mapNotNull { it.slotDay }.toSet()
        return Schedule.slotFor(day, days, filled, everyDays, known.missed)
    }

    val adherence: Adherence = run {
        val settled = slots.filter { it.state == SlotState.TAKEN && it.day <= today || it.state == SlotState.SKIPPED && it.day <= today || it.state == SlotState.MISSED }
        val took = settled.filter { it.state == SlotState.TAKEN }
        Adherence(
            taken = took.size,
            expected = settled.size,
            onTime = took.count { it.log?.day == it.day },
            streak = settled.asReversed().takeWhile { it.state == SlotState.TAKEN }.size,
        )
    }

    // ---- supply: worked out from the events, so editing or deleting a dose always corrects the count

    val dosesLeft: Int? = run {
        val from = supplyEvents.indexOfLast { it.kind == "SET" }
        if (supplyEvents.isEmpty()) return@run null
        val since = supplyEvents.drop(max(0, from))
        val start = since.first().at
        max(0, since.sumOf { it.amount } - taken.count { it.at > start })
    }

    /** The first scheduled day there will be no dose for. */
    val runsOutDay: Long? = dosesLeft?.let { left ->
        slots.filter { it.state == SlotState.LATE || it.state == SlotState.DUE || it.state == SlotState.UPCOMING }.getOrNull(left)?.day
    }
    val discardDay: Long? = medicine.openedDay?.let { opened -> medicine.discardDays?.let { opened + it } }

    /** A dose already logged close enough that another one looks like a double entry. */
    fun possibleDouble(at: Long, ignoring: Long? = null): DoseLog? =
        taken.filter { it.id != ignoring }.minByOrNull { kotlin.math.abs(it.at - at) }
            ?.takeIf { kotlin.math.abs(it.at - at) < known.minGapHours.coerceAtMost(everyDays * 24 - 1) * 3_600_000L }
}
