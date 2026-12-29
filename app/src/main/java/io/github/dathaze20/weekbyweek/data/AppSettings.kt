package io.github.dathaze20.weekbyweek.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Everything the person chose. New fields need a default so older saves and backups still open. */
@Serializable
data class AppSettings(
    val setupDone: Boolean = false,
    val tourDone: Boolean = false,
    val name: String = "",
    /** "emoji:🌿" or "photo:<file name>". Null shows the first letter of the name. */
    val avatar: String? = null,
    val metric: Boolean = false,
    val waterMl: Boolean = false,
    val heightCm: Double? = null,
    val startKg: Double? = null,
    val startDay: Long? = null,
    val goalKg: Double? = null,
    /** Kilograms a week the person chose to aim for. */
    val paceKg: Double = 0.45,

    // Common starting points the person can change. Calories and protein stay empty on purpose:
    // those come from the person's own doctor or dietitian, never from this app.
    val waterTargetMl: Double? = SUGGESTED_WATER_ML,
    val fiberTargetG: Double? = SUGGESTED_FIBER_G,
    val stepsTarget: Double? = SUGGESTED_STEPS,
    val exerciseTargetMin: Double? = SUGGESTED_EXERCISE_MIN,
    val caloriesTarget: Double? = null,
    val proteinTargetG: Double? = null,

    val doseReminders: Boolean = true,
    val followUpReminder: Boolean = true,
    val supplyReminder: Boolean = true,
    val supplyWarnDays: Int = 10,
    val penReminder: Boolean = true,
    val weighInReminder: Boolean = false,
    val weighInWeekday: Int = 1,
    val checkInReminder: Boolean = false,
    val checkInMinute: Int = 20 * 60,
    val hideMedicineName: Boolean = true,

    val hiddenTiles: Set<String> = emptySet(),
    val bloodSugar: Boolean = false,
    val appLock: Boolean = false,
    val healthConnect: Boolean = false,
    /** Imported weigh-ins the person deleted, so the next sync does not bring them back. */
    val ignoredHealthIds: Set<String> = emptySet(),
    val lastBackupAt: Long? = null,
    val haptics: Boolean = true,
    val lookMode: String = "system",
) {
    fun toJson(): String = json.encodeToString(serializer(), this)

    companion object {
        const val SUGGESTED_WATER_ML = 1892.7 // 64 fl oz
        const val SUGGESTED_FIBER_G = 28.0 // FDA Daily Value
        const val SUGGESTED_STEPS = 7000.0
        const val SUGGESTED_EXERCISE_MIN = 30.0 // 150 minutes a week, over five days

        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        fun fromJson(text: String): AppSettings = json.decodeFromString(serializer(), text)
    }
}

enum class Intake(val label: String, val tile: String) {
    WATER("Water", "water"), CALORIES("Calories", "calories"), FIBER("Fiber", "fiber"),
    PROTEIN("Protein", "protein"), STEPS("Steps", "steps"), EXERCISE("Exercise", "exercise");

    fun target(s: AppSettings): Double? = when (this) {
        WATER -> s.waterTargetMl
        CALORIES -> s.caloriesTarget
        FIBER -> s.fiberTargetG
        PROTEIN -> s.proteinTargetG
        STEPS -> s.stepsTarget
        EXERCISE -> s.exerciseTargetMin
    }

    fun withTarget(s: AppSettings, value: Double?): AppSettings = when (this) {
        WATER -> s.copy(waterTargetMl = value)
        CALORIES -> s.copy(caloriesTarget = value)
        FIBER -> s.copy(fiberTargetG = value)
        PROTEIN -> s.copy(proteinTargetG = value)
        STEPS -> s.copy(stepsTarget = value)
        EXERCISE -> s.copy(exerciseTargetMin = value)
    }
}

/** Everything in the database, read together so one screen never mixes old and new. */
data class AppData(
    val settings: AppSettings = AppSettings(),
    val medicines: List<Medicine> = emptyList(),
    val rules: List<ScheduleRule> = emptyList(),
    val steps: List<PlanStep> = emptyList(),
    val pauses: List<Pause> = emptyList(),
    val changes: List<DoseChange> = emptyList(),
    val doses: List<DoseLog> = emptyList(),
    val supply: List<SupplyEvent> = emptyList(),
    val weights: List<WeightLog> = emptyList(),
    val measures: List<MeasureLog> = emptyList(),
    val checkIns: List<CheckIn> = emptyList(),
    val sideEffects: List<SideEffectLog> = emptyList(),
    val intake: List<IntakeLog> = emptyList(),
    val bloodSugar: List<BloodSugarLog> = emptyList(),
    val photos: List<ProgressPhoto> = emptyList(),
) {
    val activeMedicines get() = medicines.filter { !it.archived }
}
