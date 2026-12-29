package io.github.dathaze20.weekbyweek.core

import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

/** Everything is stored in kilograms, centimeters and milliliters; these are only for showing and typing. */
object Units {
    const val LB_PER_KG = 2.2046226218
    const val CM_PER_IN = 2.54
    const val ML_PER_FL_OZ = 29.5735295625

    fun kgToShown(kg: Double, metric: Boolean) = if (metric) kg else kg * LB_PER_KG
    fun shownToKg(value: Double, metric: Boolean) = if (metric) value else value / LB_PER_KG
    fun cmToShown(cm: Double, metric: Boolean) = if (metric) cm else cm / CM_PER_IN
    fun shownToCm(value: Double, metric: Boolean) = if (metric) value else value * CM_PER_IN
    fun mlToShown(ml: Double, useMl: Boolean) = if (useMl) ml else ml / ML_PER_FL_OZ
    fun shownToMl(value: Double, useMl: Boolean) = if (useMl) value else value * ML_PER_FL_OZ

    fun weightUnit(metric: Boolean) = if (metric) "kg" else "lb"
    fun lengthUnit(metric: Boolean) = if (metric) "cm" else "in"
    fun waterUnit(useMl: Boolean) = if (useMl) "mL" else "fl oz"

    /** One decimal, always shown: 180.4 */
    fun one(value: Double): String = String.format(Locale.US, "%.1f", if (abs(value) < 0.05) 0.0 else value)

    /** Up to [places] decimals with no trailing zeros: 2, 0.25, 7.5 */
    fun trim(value: Double, places: Int = 2): String =
        String.format(Locale.US, "%.${places}f", value).let { if ('.' in it) it.trimEnd('0').trimEnd('.') else it }
            .let { if (it == "-0") "0" else it }

    fun whole(value: Double): String = String.format(Locale.US, "%,d", Math.round(value))

    fun weight(kg: Double, metric: Boolean) = "${one(kgToShown(kg, metric))} ${weightUnit(metric)}"
    fun water(ml: Double, useMl: Boolean) = "${whole(mlToShown(ml, useMl))} ${waterUnit(useMl)}"
    fun mg(value: Double) = "${trim(value)} mg"

    fun feetInches(cm: Double): Pair<Int, Double> {
        val total = (cm / CM_PER_IN * 10).roundToInt() / 10.0
        val feet = floor(total / 12).toInt()
        return feet to ((total - feet * 12) * 10).roundToInt() / 10.0
    }

    fun height(cm: Double, metric: Boolean): String =
        if (metric) "${trim(cm, 0)} cm" else feetInches(cm).let { (f, i) -> "$f ft ${trim(i, 1)} in" }

    /** Reads what a person typed. Accepts a comma as the decimal mark. Null when it is not a number. */
    fun parse(text: String): Double? {
        val clean = text.trim().replace(" ", "").let {
            // "1,200" is a thousand separator; "1,5" is a decimal comma.
            if (Regex("""^\d{1,3}(,\d{3})+(\.\d+)?$""").matches(it)) it.replace(",", "") else it.replace(',', '.')
        }
        if (!Regex("""^\d*\.?\d+$|^\d+\.$""").matches(clean)) return null
        return clean.toDoubleOrNull()?.takeIf { it.isFinite() }
    }

    /** 703 x lb / in², which is the same as kg / m². */
    fun bmi(kg: Double, cm: Double): Double = kg / ((cm / 100) * (cm / 100))

    /** Units marked on a U-100 insulin syringe: 100 units is 1 mL. */
    fun syringeUnits(doseMg: Double, mgPerMl: Double): Double = doseMg / mgPerMl * 100
    fun mgFromUnits(units: Double, mgPerMl: Double): Double = units / 100 * mgPerMl
}
