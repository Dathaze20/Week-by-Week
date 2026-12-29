package io.github.dathaze20.weekbyweek.core

import io.github.dathaze20.weekbyweek.data.AppData
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

enum class ReminderKind { DOSE, FOLLOW_UP, LATE, SUPPLY, PEN, WEIGH_IN, CHECK_IN }

data class Reminder(val kind: ReminderKind, val medicineId: Long, val at: ZonedDateTime, val title: String, val text: String) {
    /** Stable for one kind of reminder about one medicine, so a new plan replaces the old alarm. */
    val key: Int get() = kind.ordinal * 100_000 + (medicineId % 100_000).toInt()
}

/**
 * Decides the next time each reminder should ring. No Android in here, so clock changes, time zones and
 * "already logged" can be tested directly. At most one dose reminder, one follow-up and one late notice
 * per dose: enough to help, not enough to nag.
 */
object ReminderPlanner {
    private const val FOLLOW_UP_HOURS = 3L
    private val MORNING = LocalTime.of(9, 0)

    fun plan(data: AppData, now: ZonedDateTime): List<Reminder> {
        val s = data.settings
        val today = now.toLocalDate()
        val out = ArrayList<Reminder>()
        fun at(day: Long, time: LocalTime) = ZonedDateTime.of(LocalDate.ofEpochDay(day), time, now.zone)
        fun name(state: MedicineState) = if (s.hideMedicineName) "your medicine" else state.medicine.name

        data.activeMedicines.forEach { medicine ->
            val state = MedicineState(data, medicine, today.toEpochDay())
            val time = LocalTime.of(medicine.timeMinute / 60, medicine.timeMinute % 60)
            val word = if (medicine.form == Form.TABLET.name) "tablet" else "shot"
            if (s.doseReminders) {
                val open = state.slots.filter { it.state == SlotState.DUE || it.state == SlotState.UPCOMING }
                open.map { at(it.day, time) }.firstOrNull { it.isAfter(now) }?.let {
                    out += Reminder(ReminderKind.DOSE, medicine.id, it, "Time for your $word", "Today is the day for ${name(state)}. Tap to log it.")
                }
                if (s.followUpReminder) {
                    open.map { at(it.day, time).plusHours(FOLLOW_UP_HOURS) }.firstOrNull { it.isAfter(now) }?.let {
                        out += Reminder(ReminderKind.FOLLOW_UP, medicine.id, it, "Did you take your $word?", "It is not logged yet. Tap to log it, or skip it.")
                    }
                    // The morning after, and only if the label still allows a late dose.
                    if (state.weekly) {
                        val late = state.slots.filter { it.state == SlotState.LATE || it.state == SlotState.DUE || it.state == SlotState.UPCOMING }
                        late.map { at(it.day + 1, time) }.firstOrNull { it.isAfter(now) }?.let {
                            out += Reminder(ReminderKind.LATE, medicine.id, it, "Yesterday's $word is not logged", "Open the app to see what the label says about a late dose.")
                        }
                    }
                }
            }
            if (s.supplyReminder) state.runsOutDay?.let { empty ->
                listOf(s.supplyWarnDays.toLong(), 3L).distinct().map { at(empty - it, MORNING) }.sorted().firstOrNull { it.isAfter(now) }?.let {
                    out += Reminder(ReminderKind.SUPPLY, medicine.id, it, "Supply is running low", "Time to think about a refill. Tap to see how many doses are left.")
                }
            }
            if (s.penReminder) state.discardDay?.let { day ->
                listOf(at(day - 1, MORNING) to "Tomorrow is", at(day, MORNING) to "Today is").firstOrNull { it.first.isAfter(now) }?.let { (t, lead) ->
                    out += Reminder(ReminderKind.PEN, medicine.id, t, "Your open pen is expiring", "$lead the last day to keep it, even if some is left.")
                }
            }
        }
        if (s.weighInReminder) {
            var day = today
            while (day.dayOfWeek != DayOfWeek.of(s.weighInWeekday) || !at(day.toEpochDay(), LocalTime.of(8, 0)).isAfter(now)) day = day.plusDays(1)
            out += Reminder(ReminderKind.WEIGH_IN, 0, at(day.toEpochDay(), LocalTime.of(8, 0)), "Weekly weigh-in", "A quick weigh-in keeps your trend going.")
        }
        if (s.checkInReminder) {
            val time = LocalTime.of(s.checkInMinute / 60, s.checkInMinute % 60)
            val done = data.checkIns.any { it.day == today.toEpochDay() }
            val first = at(today.toEpochDay(), time)
            out += Reminder(ReminderKind.CHECK_IN, 0, if (!done && first.isAfter(now)) first else at(today.toEpochDay() + 1, time), "How was today?", "One tap logs your day.")
        }
        return out
    }

    /** Checked again when an alarm rings, in case the dose was logged after the alarm was set. */
    fun stillNeeded(kind: ReminderKind, medicineId: Long, data: AppData, today: Long): Boolean {
        if (kind == ReminderKind.WEIGH_IN) return data.weights.none { it.day == today }
        if (kind == ReminderKind.CHECK_IN) return data.checkIns.none { it.day == today }
        val medicine = data.activeMedicines.firstOrNull { it.id == medicineId } ?: return false
        val state = MedicineState(data, medicine, today)
        return when (kind) {
            ReminderKind.DOSE, ReminderKind.FOLLOW_UP -> state.slots.any { it.day == today && it.state == SlotState.DUE }
            ReminderKind.LATE -> state.slots.any { it.day == today - 1 && it.state == SlotState.LATE }
            ReminderKind.SUPPLY -> state.runsOutDay != null
            else -> state.discardDay != null
        }
    }
}
