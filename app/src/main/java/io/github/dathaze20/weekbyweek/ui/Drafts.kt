package io.github.dathaze20.weekbyweek.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.dathaze20.weekbyweek.core.Form
import io.github.dathaze20.weekbyweek.core.KnownMedicine
import io.github.dathaze20.weekbyweek.core.Medicines
import io.github.dathaze20.weekbyweek.core.Say
import io.github.dathaze20.weekbyweek.core.Schedule
import io.github.dathaze20.weekbyweek.core.Units
import io.github.dathaze20.weekbyweek.data.Medicine
import io.github.dathaze20.weekbyweek.data.NewMedicine
import io.github.dathaze20.weekbyweek.data.PlanStep

/** What has been typed so far. Nothing is saved until the last step, and leaving a box empty is fine. */
class Draft {
    var step by mutableIntStateOf(0)
    var name by mutableStateOf("")
    var avatar by mutableStateOf<String?>(null)
    var metric by mutableStateOf(false)
    var feet by mutableStateOf("")
    var inches by mutableStateOf("")
    var cm by mutableStateOf("")
    var start by mutableStateOf("")
    var goal by mutableStateOf("")
    var addMedicine by mutableStateOf(true)
    var reminders by mutableStateOf(true)
    val medicine = MedicineDraft()

    fun heightCm(): Double? = readHeight(metric, feet, inches, cm)
    fun startKg(): Double? = readWeight(start, metric)
    fun goalKg(): Double? = readWeight(goal, metric)
}

fun readHeight(metric: Boolean, feet: String, inches: String, cm: String): Double? =
    (if (metric) Units.parse(cm) else Units.parse(feet)?.let { it * 12 * Units.CM_PER_IN + (Units.parse(inches) ?: 0.0) * Units.CM_PER_IN })?.takeIf { it in 90.0..250.0 }

fun readWeight(text: String, metric: Boolean): Double? = Units.parse(text)?.let { Units.shownToKg(it, metric) }?.takeIf { it in 25.0..400.0 }

/** Says what is wrong with a box, or null when it is empty or fine. */
fun weightError(text: String, metric: Boolean): String? = if (text.isBlank() || readWeight(text, metric) != null) null else "Check this number"

class MedicineDraft {
    var known by mutableStateOf<KnownMedicine?>(null); private set
    var name by mutableStateOf("")
    var form by mutableStateOf(Form.PEN)
    var mg by mutableStateOf("")
    var every by mutableIntStateOf(7)
    var nextDay by mutableStateOf<Long?>(null)
    var startDay by mutableStateOf<Long?>(null)
    var minute by mutableIntStateOf(9 * 60)
    var labelSteps by mutableStateOf(false)
    var mgPerMl by mutableStateOf("")
    var onHand by mutableStateOf("")

    fun choose(medicine: KnownMedicine) {
        known = medicine; name = if (medicine.key == "other") "" else medicine.brand; form = medicine.forms.first(); every = medicine.everyDays; mg = ""; labelSteps = false
    }

    val dose: Double? get() = Units.parse(mg)?.takeIf { it > 0 && it < 1000 }
    fun plan(today: Long): List<PlanStep> = known?.let { k -> dose?.let { d -> Schedule.labelPlan(k, 0, d, nextDay ?: today) } }.orEmpty()

    /** What is still missing, in words, or null when it is ready. */
    fun missing(): String? = when {
        known == null -> "Choose your medicine"
        name.isBlank() -> "Type the name of your medicine"
        dose == null -> "Choose your dose"
        nextDay == null -> "Choose the day of your next dose"
        else -> null
    }

    /** A start date closer to the next dose than two doses can be is most likely a mix-up with the last shot. */
    fun dateDoubt(): String? {
        val gap = (nextDay ?: return null) - (startDay ?: return null)
        return if (gap in 1 until every) "That is only ${Say.count(gap.toInt(), "day")} before your next dose. Pick the day you took your very first dose of this medicine, even if it was months ago." else null
    }

    fun build(today: Long): NewMedicine? {
        val k = known ?: return null
        if (missing() != null) return null
        val next = nextDay!!
        return NewMedicine(
            Medicine(
                known = k.key, name = name.trim(), generic = k.generic, form = form.name, startDay = minOf(startDay ?: next, next), timeMinute = minute,
                mgPerMl = Units.parse(mgPerMl)?.takeIf { form == Form.VIAL && it > 0 }, dosesPerBox = if (form == Form.TABLET) 30 else 4,
                discardDays = if (form == Form.PEN || form == Form.VIAL) k.discardDays else null,
            ),
            next, every, if (labelSteps) plan(today) else listOf(PlanStep(medicineId = 0, fromDay = next, mg = dose!!)),
            Units.parse(onHand)?.toInt()?.takeIf { it in 0..999 },
        )
    }
}
