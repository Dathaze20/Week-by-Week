package io.github.dathaze20.weekbyweek.core

import io.github.dathaze20.weekbyweek.data.DoseLog
import kotlin.math.exp
import kotlin.math.ln

/**
 * A rough picture of how much medicine is in the body, added up from the logged doses. One compartment,
 * first-order in and out. It is not a blood test and never says too low or too high.
 */
object Levels {
    const val NOTE = "Estimate from your logged shots. Not a blood test. Do not use it to change your dose."
    private const val DAY_MS = 86_400_000.0

    fun single(model: LevelModel, mg: Double, days: Double): Double {
        if (days <= 0) return 0.0
        val ke = ln(2.0) / model.halfLifeDays
        val ka = model.kaPerDay
        return model.bioavailability * mg * ka / (ka - ke) * (exp(-ke * days) - exp(-ka * days))
    }

    fun at(model: LevelModel, doses: List<DoseLog>, atMs: Long): Double =
        doses.sumOf { if (it.skipped || it.at > atMs) 0.0 else single(model, it.mg, (atMs - it.at) / DAY_MS) }

    /** Evenly spaced points. Uses exact time, so clock changes leave no step in the curve. */
    fun curve(model: LevelModel, doses: List<DoseLog>, fromMs: Long, toMs: Long, points: Int = 120): List<Pair<Long, Double>> =
        (0..points).map { i ->
            val t = fromMs + (toMs - fromMs) * i / points
            t to at(model, doses, t)
        }

    fun word(model: LevelModel, doses: List<DoseLog>, atMs: Long): String {
        val now = at(model, doses, atMs)
        if (now < 0.005) return "Almost gone"
        val soon = at(model, doses, atMs + 6 * 3_600_000L)
        val change = (soon - now) / now
        return when {
            change > 0.01 -> "Rising"
            change > -0.012 -> "Around its high point"
            else -> "Easing off"
        }
    }
}
