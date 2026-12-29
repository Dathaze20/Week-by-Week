package io.github.dathaze20.weekbyweek.core

import io.github.dathaze20.weekbyweek.data.AppData
import io.github.dathaze20.weekbyweek.data.AppSettings
import io.github.dathaze20.weekbyweek.data.CheckIn
import io.github.dathaze20.weekbyweek.data.DoseLog
import io.github.dathaze20.weekbyweek.data.Intake
import io.github.dathaze20.weekbyweek.data.IntakeLog
import io.github.dathaze20.weekbyweek.data.SideEffectLog
import io.github.dathaze20.weekbyweek.data.WeightLog
import kotlin.math.abs
import kotlin.math.ceil

data class DayWeight(val day: Long, val kg: Double)

data class GoalProgress(val startKg: Double, val nowKg: Double, val goalKg: Double) {
    val changeKg get() = nowKg - startKg
    val toGoKg get() = abs(nowKg - goalKg)
    /** 0 at the start, 1 at the goal. Works in either direction. */
    val fraction: Double get() = if (startKg == goalKg) 1.0 else ((startKg - nowKg) / (startKg - goalKg)).coerceIn(0.0, 1.0)
    val reached get() = if (goalKg <= startKg) nowKg <= goalKg else nowKg >= goalKg
}

data class StepLoss(val mg: Double, val fromDay: Long, val toDay: Long, val changeKg: Double)

object Weights {
    /** One value a day: the last weigh-in of that day. */
    fun daily(logs: List<WeightLog>): List<DayWeight> =
        logs.groupBy { it.day }.map { (day, list) -> DayWeight(day, list.maxBy { it.at }.kg) }.sortedBy { it.day }

    /** The average of each day and the six days before it, to smooth out water weight. */
    fun average(days: List<DayWeight>): List<DayWeight> = days.map { d ->
        DayWeight(d.day, days.filter { it.day in (d.day - 6)..d.day }.map { it.kg }.average())
    }

    /** Kilograms a week over the last 28 days. Null until there are 4 weigh-ins at least 14 days apart. */
    fun weeklyPace(days: List<DayWeight>, today: Long): Double? {
        val recent = days.filter { it.day in (today - 28)..today }
        if (recent.size < 4) return null
        val span = recent.last().day - recent.first().day
        if (span < 14) return null
        return (recent.last().kg - recent.first().kg) / span * 7
    }

    /** The day the goal is reached at [weekly] kilograms a week. Null when not heading there or too far off to say. */
    fun finishDay(nowKg: Double, goalKg: Double, weekly: Double, today: Long): Long? {
        val left = goalKg - nowKg
        if (left == 0.0) return today
        if (abs(weekly) < 0.05 || (left > 0) != (weekly > 0)) return null
        val days = ceil(left / weekly * 7).toLong()
        return if (days > 3 * 365) null else today + days
    }

    fun progress(settings: AppSettings, days: List<DayWeight>): GoalProgress? {
        val goal = settings.goalKg ?: return null
        val now = days.lastOrNull()?.kg ?: settings.startKg ?: return null
        return GoalProgress(settings.startKg ?: days.first().kg, now, goal)
    }

    /** Where the chosen pace says the weight would be on [day]. */
    fun planned(startKg: Double, startDay: Long, goalKg: Double, paceKg: Double, day: Long): Double {
        val moved = paceKg * (day - startDay).coerceAtLeast(0) / 7.0
        return if (goalKg < startKg) maxOf(goalKg, startKg - moved) else minOf(goalKg, startKg + moved)
    }

    /** Weight change during each dose, from the doses actually taken. Needs two weigh-ins a week apart. */
    fun byDose(taken: List<DoseLog>, days: List<DayWeight>, today: Long): List<StepLoss> {
        val runs = ArrayList<Triple<Double, Long, Long>>()
        taken.sortedBy { it.at }.forEach { dose ->
            val last = runs.lastOrNull()
            if (last == null || last.first != dose.mg) {
                if (last != null) runs[runs.lastIndex] = last.copy(third = dose.day)
                runs += Triple(dose.mg, dose.day, today)
            }
        }
        return runs.mapNotNull { (mg, from, to) ->
            val inside = days.filter { it.day in from..to }
            if (inside.size < 2 || inside.last().day - inside.first().day < 7) null
            else StepLoss(mg, from, to, inside.last().kg - inside.first().kg)
        }
    }

    fun bmiWord(bmi: Double) = when {
        bmi < 18.5 -> "Under 18.5"
        bmi < 25 -> "18.5 to 24.9"
        bmi < 30 -> "25 to 29.9"
        else -> "30 and up"
    }
}

object Days {
    fun total(intake: List<IntakeLog>, day: Long, kind: Intake): Double =
        intake.filter { it.day == day && it.kind == kind.name }.sumOf { it.amount }

    /** True when anything at all was logged that day. */
    fun logged(data: AppData, day: Long): Boolean =
        data.doses.any { it.day == day } || data.weights.any { it.day == day } || data.checkIns.any { it.day == day } ||
            data.sideEffects.any { it.day == day } || data.measures.any { it.day == day } || data.bloodSugar.any { it.day == day } ||
            data.intake.any { it.day == day && !it.fromHealthConnect }
}

data class Insight(val title: String, val text: String)

/** Patterns in the person's own logs. Says what was logged, never what to do about a dose. */
object Insights {
    const val CHECK_INS_NEEDED = 5

    fun all(data: AppData, taken: List<DoseLog>, today: Long): List<Insight> = listOfNotNull(
        sideEffect(data.sideEffects, taken),
        feelingAfterShot(data.checkIns, taken),
        sleep(data.checkIns),
        appetite(data.checkIns, taken),
        water(data, today),
    )

    /** Days since the last dose before [day]: 0 is shot day. */
    fun sinceShot(taken: List<DoseLog>, day: Long): Int? =
        taken.filter { it.day <= day }.maxOfOrNull { it.day }?.let { (day - it).toInt() }?.takeIf { it <= 7 }

    fun sideEffect(logs: List<SideEffectLog>, taken: List<DoseLog>): Insight? {
        val (name, entries) = logs.filter { it.severity > 0 }.groupBy { it.name }.maxByOrNull { it.value.size } ?: return null
        val placed = entries.mapNotNull { e -> sinceShot(taken, e.day)?.let { it to e } }
        // The same symptom after at least three different shots, or it is not a pattern yet.
        val shots = placed.map { (_, e) -> taken.filter { it.day <= e.day }.maxOf { it.day } }.distinct().size
        if (placed.size < 3 || shots < 3) return null
        val byDay = placed.groupBy({ it.first }, { it.second.severity })
        val peak = byDay.maxWith(compareBy({ it.value.sum() }, { -it.key })).key
        val whenText = when (peak) { 0 -> "on shot day"; 1 -> "the day after your shot"; else -> "about $peak days after your shot" }
        return Insight("$name after your shot", "You log ${name.lowercase()} most $whenText. That is from ${placed.size} entries across $shots shots.")
    }

    fun feelingAfterShot(checkIns: List<CheckIn>, taken: List<DoseLog>): Insight? {
        val placed = checkIns.mapNotNull { c -> sinceShot(taken, c.day)?.let { it to c.feeling } }
        val by = placed.groupBy({ it.first }, { it.second }).filter { it.value.size >= 2 }
        if (by.size < 3) return null
        val best = by.maxBy { it.value.average() }
        val worst = by.minBy { it.value.average() }
        if (best.value.average() - worst.value.average() < 0.5) return Insight("Steady through the week", "Your days feel about the same all week long, whatever the day after your shot.")
        fun name(d: Int) = if (d == 0) "on shot day" else if (d == 1) "the day after your shot" else "$d days after your shot"
        return Insight("Best and hardest days", "You feel best ${name(best.key)}. Your hardest days come ${name(worst.key)}.")
    }

    fun sleep(checkIns: List<CheckIn>): Insight? {
        val (long, short) = checkIns.filter { it.sleepHours != null }.partition { it.sleepHours!! >= 7 }
        if (long.size < 3 || short.size < 3) return null
        val gap = long.map { it.feeling }.average() - short.map { it.feeling }.average()
        if (abs(gap) < 0.4) return null
        return if (gap > 0) Insight("Sleep and how you feel", "You rate your days higher after 7 or more hours of sleep.")
        else Insight("Sleep and how you feel", "Your shorter nights have not come with harder days so far.")
    }

    fun appetite(checkIns: List<CheckIn>, taken: List<DoseLog>): Insight? {
        val placed = checkIns.filter { it.appetite != null }.mapNotNull { c -> sinceShot(taken, c.day)?.let { it to c.appetite!! } }
        val early = placed.filter { it.first in 1..3 }.map { it.second }
        val late = placed.filter { it.first in 5..7 }.map { it.second }
        if (early.size < 3 || late.size < 3 || late.average() - early.average() < 1) return null
        return Insight("Appetite through the week", "Your appetite is lower in the first days after your shot and comes back toward the end of the week.")
    }

    fun water(data: AppData, today: Long): Insight? {
        val target = data.settings.waterTargetMl ?: return null
        val days = data.intake.filter { it.kind == Intake.WATER.name && it.day in (today - 14) until today }.groupBy { it.day }
        if (days.size < 7) return null
        val hit = days.count { (_, list) -> list.sumOf { it.amount } >= target }
        return Insight("Water", "You reached your water target on $hit of the ${days.size} days you logged in the last two weeks.")
    }
}
