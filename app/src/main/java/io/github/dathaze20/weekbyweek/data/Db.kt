package io.github.dathaze20.weekbyweek.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert

@Dao
interface Store {
    @Upsert suspend fun save(row: Medicine): Long
    @Upsert suspend fun save(row: ScheduleRule)
    @Upsert suspend fun saveSteps(rows: List<PlanStep>)
    @Upsert suspend fun save(row: Pause)
    @Upsert suspend fun save(row: DoseChange)
    @Upsert suspend fun save(row: DoseLog): Long
    @Upsert suspend fun save(row: SupplyEvent)
    @Upsert suspend fun save(row: WeightLog)
    @Upsert suspend fun save(row: MeasureLog)
    @Upsert suspend fun save(row: CheckIn)
    @Upsert suspend fun save(row: SideEffectLog)
    @Upsert suspend fun save(row: IntakeLog)
    @Upsert suspend fun save(row: BloodSugarLog)
    @Upsert suspend fun save(row: ProgressPhoto)
    @Upsert suspend fun save(row: SettingsRow)

    @Query("DELETE FROM PlanStep WHERE medicineId = :medicineId") suspend fun clearSteps(medicineId: Long)
    @Query("DELETE FROM ScheduleRule WHERE medicineId = :medicineId AND fromDay >= :day") suspend fun clearRulesFrom(medicineId: Long, day: Long)
    @Query("DELETE FROM Pause WHERE id = :id") suspend fun deletePause(id: Long)
    @Query("DELETE FROM DoseLog WHERE id = :id") suspend fun deleteDose(id: Long)
    @Query("DELETE FROM SupplyEvent WHERE id = :id") suspend fun deleteSupply(id: Long)
    @Query("DELETE FROM WeightLog WHERE id = :id") suspend fun deleteWeight(id: Long)
    @Query("DELETE FROM MeasureLog WHERE id = :id") suspend fun deleteMeasure(id: Long)
    @Query("DELETE FROM CheckIn WHERE day = :day") suspend fun deleteCheckIn(day: Long)
    @Query("DELETE FROM SideEffectLog WHERE id = :id") suspend fun deleteSideEffect(id: Long)
    @Query("DELETE FROM IntakeLog WHERE id = :id") suspend fun deleteIntake(id: Long)
    @Query("DELETE FROM IntakeLog WHERE fromHealthConnect = 1 AND day = :day AND kind = :kind") suspend fun clearHealthIntake(day: Long, kind: String)
    @Query("DELETE FROM BloodSugarLog WHERE id = :id") suspend fun deleteBloodSugar(id: Long)
    @Query("DELETE FROM ProgressPhoto WHERE id = :id") suspend fun deletePhoto(id: Long)

    @Query("SELECT * FROM SettingsRow WHERE id = 1") suspend fun settings(): SettingsRow?
    @Query("SELECT * FROM Medicine ORDER BY id") suspend fun medicines(): List<Medicine>
    @Query("SELECT * FROM ScheduleRule ORDER BY fromDay, id") suspend fun rules(): List<ScheduleRule>
    @Query("SELECT * FROM PlanStep ORDER BY fromDay, id") suspend fun steps(): List<PlanStep>
    @Query("SELECT * FROM Pause ORDER BY fromDay") suspend fun pauses(): List<Pause>
    @Query("SELECT * FROM DoseChange ORDER BY at DESC, id DESC") suspend fun changes(): List<DoseChange>
    @Query("SELECT * FROM DoseLog ORDER BY at DESC, id DESC") suspend fun doses(): List<DoseLog>
    @Query("SELECT * FROM SupplyEvent ORDER BY at, id") suspend fun supply(): List<SupplyEvent>
    @Query("SELECT * FROM WeightLog ORDER BY at") suspend fun weights(): List<WeightLog>
    @Query("SELECT * FROM MeasureLog ORDER BY at") suspend fun measures(): List<MeasureLog>
    @Query("SELECT * FROM CheckIn ORDER BY day") suspend fun checkIns(): List<CheckIn>
    @Query("SELECT * FROM SideEffectLog ORDER BY at DESC") suspend fun sideEffects(): List<SideEffectLog>
    @Query("SELECT * FROM IntakeLog ORDER BY at") suspend fun intake(): List<IntakeLog>
    @Query("SELECT * FROM BloodSugarLog ORDER BY at DESC") suspend fun bloodSugar(): List<BloodSugarLog>
    @Query("SELECT * FROM ProgressPhoto ORDER BY at") suspend fun photos(): List<ProgressPhoto>

    @Transaction
    suspend fun everything() = AppData(
        settings = settings()?.let { AppSettings.fromJson(it.json) } ?: AppSettings(),
        medicines = medicines(), rules = rules(), steps = steps(), pauses = pauses(), changes = changes(), doses = doses(),
        supply = supply(), weights = weights(), measures = measures(), checkIns = checkIns(), sideEffects = sideEffects(),
        intake = intake(), bloodSugar = bloodSugar(), photos = photos(),
    )
}

@Database(
    version = 1,
    entities = [
        Medicine::class, ScheduleRule::class, PlanStep::class, Pause::class, DoseChange::class, DoseLog::class, SupplyEvent::class,
        WeightLog::class, MeasureLog::class, CheckIn::class, SideEffectLog::class, IntakeLog::class, BloodSugarLog::class,
        ProgressPhoto::class, SettingsRow::class,
    ],
)
abstract class Db : RoomDatabase() {
    abstract fun store(): Store

    companion object {
        /**
         * The version can only go up, with a migration for each step. There is no "wipe and start over" fallback on
         * purpose: an update that cannot read the old data must fail loudly, never erase someone's history.
         */
        fun open(context: Context) = Room.databaseBuilder(context, Db::class.java, "weekbyweek.db").build()
        fun inMemory(context: Context) = Room.inMemoryDatabaseBuilder(context, Db::class.java).build()
    }
}
