package io.github.dathaze20.weekbyweek.core

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Dates, times and rules in plain words. */
object Say {
    private fun f(pattern: String) = DateTimeFormatter.ofPattern(pattern, Locale.US)

    fun date(day: Long): String = LocalDate.ofEpochDay(day).format(f("MMM d"))
    fun fullDate(day: Long): String = LocalDate.ofEpochDay(day).format(f("MMM d, yyyy"))
    fun weekday(day: Long): String = LocalDate.ofEpochDay(day).format(f("EEEE"))
    fun shortWeekday(day: Long): String = LocalDate.ofEpochDay(day).format(f("EEE"))
    fun month(day: Long): String = LocalDate.ofEpochDay(day).format(f("MMMM yyyy"))

    fun day(day: Long, today: Long): String = when (day) {
        today -> "Today"
        today + 1 -> "Tomorrow"
        today - 1 -> "Yesterday"
        else -> LocalDate.ofEpochDay(day).format(f(if (LocalDate.ofEpochDay(day).year == LocalDate.ofEpochDay(today).year) "EEE, MMM d" else "EEE, MMM d, yyyy"))
    }

    fun inDays(days: Long): String = when {
        days == 0L -> "Today"
        days == 1L -> "Tomorrow"
        days > 1 -> "In $days days"
        days == -1L -> "1 day late"
        else -> "${-days} days late"
    }

    fun ago(days: Long): String = when (days) { 0L -> "Today"; 1L -> "Yesterday"; else -> "$days days ago" }

    fun time(minute: Int): String = LocalTime.of(minute / 60, minute % 60).format(f("h:mm a"))
    fun atMs(ms: Long, zone: ZoneId): String = Instant.ofEpochMilli(ms).atZone(zone).format(f("MMM d, yyyy 'at' h:mm a"))

    fun every(days: Int): String = when (days) { 1 -> "Every day"; 7 -> "Every week"; 14 -> "Every 2 weeks"; else -> "Every $days days" }

    fun count(n: Int, one: String, many: String = one + "s") = "$n ${if (n == 1) one else many}"

    /** What the label says about a missed dose, reworded. */
    fun missedRule(known: KnownMedicine): String = when (val rule = known.missed) {
        is MissedRule.WithinDays -> "The ${known.brand} label says a missed dose can be taken within ${rule.days} days. After that, skip it and take the next one on your usual day."
        is MissedRule.DaysBeforeNext ->
            if (rule.moreThan) "The ${known.brand} label says to take a missed dose if the next one is more than ${rule.days} days away. If it is closer than that, skip it."
            else "The ${known.brand} label says to take a missed dose only if the next one is at least ${rule.days} days away. Otherwise skip it."
        MissedRule.SkipToNext -> "The ${known.brand} label says to skip a missed dose and take the next one at your usual time. Do not take extra to make up for it."
        MissedRule.SoonAsPossible -> "The ${known.brand} label says to take a missed dose as soon as you can. Never take two at once."
        MissedRule.AskLabel -> "Check the instructions that came with this medicine, or ask your pharmacist, before taking a late dose."
    }

    /** Extra line for the longer gaps some labels name. */
    fun longGap(known: KnownMedicine, missedInARow: Int, daysSinceLast: Long?): String? = when {
        known.key == "wegovy" && missedInARow >= 2 -> "You have missed 2 or more in a row. The label says to talk with your prescriber about how to start again."
        known.key in setOf("victoza", "saxenda") && (daysSinceLast ?: 0) > 3 -> "It has been more than 3 days since your last dose. The label says to ask your prescriber how to start again."
        known.key == "foundayo" && missedInARow >= 7 -> "You have missed 7 or more days. The label says to ask your prescriber how to start again."
        missedInARow >= 3 -> "You have missed several in a row. Ask your prescriber before you start again."
        else -> null
    }
}
