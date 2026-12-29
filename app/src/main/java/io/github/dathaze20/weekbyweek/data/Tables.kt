package io.github.dathaze20.weekbyweek.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/*
 * Dates: `at` is the exact moment (epoch milliseconds). `day` is the calendar day on the phone when it
 * was logged (epoch day) and `minute` the time of day. Keeping the local day means a trip across time
 * zones, or a clock change, never moves an old entry to a different date.
 *
 * Backup copies every table here by itself (see Backup.kt). A new column needs a default value so that
 * older backups can still be restored.
 */

@Entity
data class Medicine(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Key into [io.github.dathaze20.weekbyweek.core.Medicines]. */
    val known: String,
    val name: String,
    val generic: String,
    val form: String,
    /** When the person first took it. Doses are only expected from the first [ScheduleRule] on. */
    val startDay: Long,
    val timeMinute: Int = 9 * 60,
    val mgPerMl: Double? = null,
    val dosesPerBox: Int = 4,
    val discardDays: Int? = null,
    val openedDay: Long? = null,
    val planConfirmed: Boolean = false,
    val archived: Boolean = false,
)

/** From [fromDay] on, doses fall every [everyDays] days counted from [anchorDay]. */
@Entity
data class ScheduleRule(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val medicineId: Long,
    val fromDay: Long,
    val anchorDay: Long,
    val everyDays: Int,
)

@Entity
data class PlanStep(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val medicineId: Long,
    val fromDay: Long,
    val mg: Double,
)

/** A planned stop. Doses inside it are not expected, so they are never counted as missed. */
@Entity
data class Pause(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val medicineId: Long,
    val fromDay: Long,
    val toDay: Long? = null,
    val byPrescriber: Boolean = true,
    val note: String = "",
)

/** What changed on the prescription, and when. */
@Entity
data class DoseChange(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val medicineId: Long,
    val at: Long,
    val day: Long,
    val what: String,
    val note: String = "",
)

@Entity
data class DoseLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val medicineId: Long,
    val at: Long,
    val day: Long,
    val minute: Int,
    /** The scheduled day this dose covers. Null for an extra entry. */
    val slotDay: Long?,
    val mg: Double,
    val site: String? = null,
    val note: String = "",
    val skipped: Boolean = false,
)

/** [kind] is SET (the count is now [amount]) or REFILL ([amount] was added). */
@Entity
data class SupplyEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val medicineId: Long,
    val at: Long,
    val day: Long,
    val kind: String,
    val amount: Int,
)

@Entity
data class WeightLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val at: Long,
    val day: Long,
    val kg: Double,
    val externalId: String? = null,
)

@Entity
data class MeasureLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val at: Long,
    val day: Long,
    val waistCm: Double? = null,
    val hipsCm: Double? = null,
)

/** One a day. [feeling] is 1 rough, 2 okay, 3 good. */
@Entity
data class CheckIn(
    @PrimaryKey val day: Long,
    val at: Long,
    val feeling: Int,
    val energy: Int? = null,
    val sleepHours: Double? = null,
    val appetite: Int? = null,
    val note: String = "",
)

@Entity
data class SideEffectLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val at: Long,
    val day: Long,
    val minute: Int,
    val name: String,
    val severity: Int,
    val note: String = "",
)

/** Water (mL), calories, fiber (g), protein (g), steps, exercise (minutes). */
@Entity
data class IntakeLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val at: Long,
    val day: Long,
    val kind: String,
    val amount: Double,
    val fromHealthConnect: Boolean = false,
)

@Entity
data class BloodSugarLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val at: Long,
    val day: Long,
    val minute: Int,
    val mgDl: Double,
    val moment: String,
    val note: String = "",
)

@Entity
data class ProgressPhoto(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val at: Long,
    val day: Long,
    val file: String,
)

@Entity
data class SettingsRow(@PrimaryKey val id: Int = 1, val json: String)
