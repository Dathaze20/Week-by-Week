package io.github.dathaze20.weekbyweek.data

import androidx.room.withTransaction
import io.github.dathaze20.weekbyweek.core.Units
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.map
import java.time.ZonedDateTime

/** What the person filled in to add a medicine. */
data class NewMedicine(
    val medicine: Medicine,
    val firstDay: Long,
    val everyDays: Int,
    val steps: List<PlanStep>,
    val dosesOnHand: Int? = null,
)

/** The only place that writes. Every write is one transaction, so nothing is ever half saved. */
class Repo(val db: Db, private val photos: Photos, val now: () -> ZonedDateTime = { ZonedDateTime.now() }) {
    private val store = db.store()

    private val tables = arrayOf(
        "Medicine", "ScheduleRule", "PlanStep", "Pause", "DoseChange", "DoseLog", "SupplyEvent", "WeightLog", "MeasureLog",
        "CheckIn", "SideEffectLog", "IntakeLog", "BloodSugarLog", "ProgressPhoto", "SettingsRow",
    )
    val data: Flow<AppData> = db.invalidationTracker.createFlow(*tables).conflate().map { store.everything() }

    suspend fun read(): AppData = store.everything()

    private fun nowMs() = now().toInstant().toEpochMilli()
    private fun today() = now().toLocalDate().toEpochDay()

    suspend fun settings(change: (AppSettings) -> AppSettings) = db.withTransaction {
        val old = store.settings()?.let { AppSettings.fromJson(it.json) } ?: AppSettings()
        store.save(SettingsRow(json = change(old).toJson()))
    }

    // ---- medicines and plan

    suspend fun add(new: NewMedicine): Long = db.withTransaction {
        val id = store.save(new.medicine.copy(id = 0))
        store.save(ScheduleRule(medicineId = id, fromDay = new.firstDay, anchorDay = new.firstDay, everyDays = new.everyDays))
        store.saveSteps(new.steps.map { it.copy(id = 0, medicineId = id) })
        new.dosesOnHand?.let { store.save(SupplyEvent(medicineId = id, at = nowMs(), day = today(), kind = "SET", amount = it)) }
        history(id, "Added ${new.medicine.name} at ${Units.mg(new.steps.first().mg)}", "")
        id
    }

    private suspend fun history(medicineId: Long, what: String, note: String) =
        store.save(DoseChange(medicineId = medicineId, at = nowMs(), day = today(), what = what, note = note))

    suspend fun save(medicine: Medicine) { store.save(medicine) }

    /** Doses fall every [everyDays] days starting on [anchorDay]. Days before that keep the old schedule. */
    suspend fun reschedule(medicineId: Long, anchorDay: Long, everyDays: Int, what: String) = db.withTransaction {
        store.clearRulesFrom(medicineId, minOf(anchorDay, today()))
        store.save(ScheduleRule(medicineId = medicineId, fromDay = minOf(anchorDay, today()), anchorDay = anchorDay, everyDays = everyDays))
        history(medicineId, what, "")
    }

    suspend fun setPlan(medicineId: Long, steps: List<PlanStep>, what: String, note: String = "") = db.withTransaction {
        // Two steps on one day would be ambiguous; the last one the person set wins.
        val clean = steps.groupBy { it.fromDay }.map { it.value.last().copy(id = 0, medicineId = medicineId) }
        store.clearSteps(medicineId)
        store.saveSteps(clean.sortedBy { it.fromDay })
        history(medicineId, what, note)
    }

    suspend fun pause(medicineId: Long, fromDay: Long, toDay: Long?, byPrescriber: Boolean, note: String) = db.withTransaction {
        store.save(Pause(medicineId = medicineId, fromDay = fromDay, toDay = toDay, byPrescriber = byPrescriber, note = note))
        history(medicineId, if (byPrescriber) "Paused by my prescriber" else "Paused", note)
    }

    suspend fun resume(pause: Pause) = db.withTransaction {
        if (pause.fromDay >= today()) store.deletePause(pause.id) else store.save(pause.copy(toDay = today() - 1))
        history(pause.medicineId, "Started again", "")
    }

    // ---- logs

    /** Saves a new or edited dose. [newPen] records that this dose came from a freshly opened pen. */
    suspend fun saveDose(log: DoseLog, newPen: Boolean = false): Long = db.withTransaction {
        if (newPen) store.medicines().firstOrNull { it.id == log.medicineId }?.let { store.save(it.copy(openedDay = log.day)) }
        val id = store.save(log)
        if (log.id != 0L) log.id else id
    }

    suspend fun deleteDose(id: Long) = store.deleteDose(id)

    suspend fun supplySet(medicineId: Long, count: Int) =
        store.save(SupplyEvent(medicineId = medicineId, at = nowMs(), day = today(), kind = "SET", amount = count))

    suspend fun supplyRefill(medicineId: Long, count: Int) =
        store.save(SupplyEvent(medicineId = medicineId, at = nowMs(), day = today(), kind = "REFILL", amount = count))

    suspend fun save(row: SupplyEvent) = store.save(row)
    suspend fun deleteSupply(id: Long) = store.deleteSupply(id)

    suspend fun save(row: WeightLog) = store.save(row)
    suspend fun deleteWeight(row: WeightLog) = db.withTransaction {
        store.deleteWeight(row.id)
        row.externalId?.let { id -> settings { it.copy(ignoredHealthIds = it.ignoredHealthIds + id) } }
        Unit
    }

    suspend fun save(row: MeasureLog) = store.save(row)
    suspend fun deleteMeasure(id: Long) = store.deleteMeasure(id)
    suspend fun save(row: CheckIn) = store.save(row)
    suspend fun deleteCheckIn(day: Long) = store.deleteCheckIn(day)
    suspend fun save(row: SideEffectLog) = store.save(row)
    suspend fun deleteSideEffect(id: Long) = store.deleteSideEffect(id)
    suspend fun save(row: IntakeLog) = store.save(row)
    suspend fun deleteIntake(id: Long) = store.deleteIntake(id)
    suspend fun save(row: BloodSugarLog) = store.save(row)
    suspend fun deleteBloodSugar(id: Long) = store.deleteBloodSugar(id)
    suspend fun save(row: ProgressPhoto) = store.save(row)
    suspend fun deletePhoto(row: ProgressPhoto) {
        store.deletePhoto(row.id)
        photos.delete(row.file)
    }

    /** Puts readings from Health Connect in. Running it twice changes nothing. */
    suspend fun importHealth(readings: HealthReadings) = db.withTransaction {
        val ignored = (store.settings()?.let { AppSettings.fromJson(it.json) } ?: AppSettings()).ignoredHealthIds
        val known = store.weights().filter { it.externalId != null }.associateBy { it.externalId }
        readings.weights.filter { it.externalId !in ignored }.forEach { store.save(it.copy(id = known[it.externalId]?.id ?: 0)) }
        readings.totals.forEach { total ->
            store.clearHealthIntake(total.day, total.kind.name)
            if (total.amount > 0) store.save(IntakeLog(at = total.at, day = total.day, kind = total.kind.name, amount = total.amount, fromHealthConnect = true))
        }
    }

    /** Erases every record, setting and photo. */
    suspend fun deleteEverything() {
        db.withTransaction { Backup.clearAll(db) }
        photos.keepOnly(emptySet())
    }
}

data class DayTotal(val day: Long, val kind: Intake, val amount: Double, val at: Long)
data class HealthReadings(val weights: List<WeightLog>, val totals: List<DayTotal>)
