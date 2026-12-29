package io.github.dathaze20.weekbyweek.ui

import io.github.dathaze20.weekbyweek.App
import io.github.dathaze20.weekbyweek.core.Form
import io.github.dathaze20.weekbyweek.core.Site
import io.github.dathaze20.weekbyweek.data.*
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** The real app with its database in memory, a clock that stands still, and no alarms or updates. */
class TestApp : App() {
    var clock: ZonedDateTime = ZonedDateTime.of(2027, 3, 10, 9, 30, 0, 0, ZoneId.of("America/New_York")) // a Wednesday
    override val db by lazy { Db.inMemory(this) }
    override val repo by lazy { Repo(db, photos) { clock } }
    override fun start() {}
}

fun ZonedDateTime.plusDaysMs(days: Long, hour: Int = 9): Long = toLocalDate().plusDays(days).atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

/** A made-up person with ten weeks of made-up entries. */
suspend fun TestApp.fill(name: String = "Sam", known: String = "ozempic") {
    val today = clock.toLocalDate().toEpochDay()
    val first = today - 70
    repo.settings { it.copy(setupDone = true, tourDone = true, name = name, avatar = "emoji:🌿", heightCm = 170.0, startKg = 95.0, startDay = first, goalKg = 80.0, caloriesTarget = 1800.0, proteinTargetG = 90.0, bloodSugar = true) }
    val id = repo.add(NewMedicine(
        Medicine(known = known, name = "Ozempic", generic = "Semaglutide", form = Form.PEN.name, startDay = first, discardDays = 56, openedDay = today - 21), first, 7,
        listOf(first to 0.25, first + 28 to 0.5, today + 14 to 1.0).map { (d, mg) -> PlanStep(medicineId = 0, fromDay = d, mg = mg) }, 4,
    ))
    (0..9).filter { it != 5 }.forEach { w ->
        val day = first + w * 7L + if (w == 3) 1 else 0
        repo.saveDose(DoseLog(medicineId = id, at = clock.plusDaysMs(day - today), day = day, minute = 540, slotDay = first + w * 7L, mg = if (w < 4) 0.25 else 0.5, site = Site.entries[w % 8].name))
        repo.save(SideEffectLog(at = clock.plusDaysMs(day + 1 - today), day = day + 1, minute = 600, name = "Nausea", severity = 5 - w / 3))
    }
    repo.supplySet(id, 2)
    (0..69 step 3).forEach { d -> repo.save(WeightLog(at = clock.plusDaysMs(d - 70L), day = first + d, kg = 95.0 - d * 0.075 + if (d % 2 == 0) 0.3 else -0.2)) }
    (0..69).filter { it % 7 != 6 }.forEach { d -> repo.save(CheckIn(first + d, clock.plusDaysMs(d - 70L), feeling = if (d % 7 in 1..2) 1 else 3, energy = 2 + d % 3, sleepHours = if (d % 3 == 0) 6.0 else 8.0, appetite = if (d % 7 < 4) 2 else 4)) }
    repo.save(MeasureLog(at = 1, day = first, waistCm = 104.0, hipsCm = 112.0)); repo.save(MeasureLog(at = 2, day = today - 3, waistCm = 99.0, hipsCm = 109.0))
    repo.save(IntakeLog(at = 1, day = today, kind = Intake.WATER.name, amount = 710.0)); repo.save(IntakeLog(at = 2, day = today, kind = Intake.PROTEIN.name, amount = 95.0)); repo.save(IntakeLog(at = 3, day = today, kind = Intake.STEPS.name, amount = 3200.0))
    (0..6).forEach { repo.save(BloodSugarLog(at = clock.plusDaysMs(-it * 3L), day = today - it * 3, minute = 480, mgDl = 98.0 + it * 2, moment = "Fasting")) }
}

/** Someone who just finished setup: a first shot planned in two days, one weight, nothing logged. */
suspend fun TestApp.fresh() {
    val today = clock.toLocalDate().toEpochDay()
    repo.settings { it.copy(setupDone = true, name = "Sam", heightCm = 170.0, startKg = 95.0, startDay = today, goalKg = 80.0) }
    repo.add(NewMedicine(Medicine(known = "ozempic", name = "Ozempic", generic = "Semaglutide", form = Form.PEN.name, startDay = today + 2), today + 2, 7,
        listOf(today + 2 to 0.25, today + 30 to 0.5).map { (d, mg) -> PlanStep(medicineId = 0, fromDay = d, mg = mg) }, 4))
}
