package io.github.dathaze20.weekbyweek.data

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HydrationRecord
import androidx.health.connect.client.records.NutritionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.LocalDate
import java.time.LocalTime
import java.time.Period
import java.time.ZoneId

/** Reads the last 30 days from Health Connect. It never writes anything there. */
object HealthSync {
    val permissions: Set<String> = setOf(
        HealthPermission.getReadPermission(WeightRecord::class),
        HealthPermission.getReadPermission(StepsRecord::class),
        HealthPermission.getReadPermission(HydrationRecord::class),
        HealthPermission.getReadPermission(NutritionRecord::class),
        HealthPermission.getReadPermission(ExerciseSessionRecord::class),
    )

    fun available(context: Context) = HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE

    suspend fun granted(context: Context): Set<String> =
        HealthConnectClient.getOrCreate(context).permissionController.getGrantedPermissions().intersect(permissions)

    suspend fun read(context: Context, today: LocalDate, zone: ZoneId): HealthReadings {
        val client = HealthConnectClient.getOrCreate(context)
        val granted = granted(context)
        fun may(type: kotlin.reflect.KClass<out androidx.health.connect.client.records.Record>) = HealthPermission.getReadPermission(type) in granted
        val from = today.minusDays(29)
        val range = TimeRangeFilter.between(from.atStartOfDay(), today.plusDays(1).atTime(LocalTime.MIDNIGHT))

        val weights = ArrayList<WeightLog>()
        if (may(WeightRecord::class)) {
            var page: String? = null
            do {
                val answer = client.readRecords(ReadRecordsRequest(WeightRecord::class, range, pageToken = page))
                answer.records.forEach {
                    val day = it.time.atZone(it.zoneOffset ?: zone).toLocalDate().toEpochDay()
                    weights += WeightLog(at = it.time.toEpochMilli(), day = day, kg = it.weight.inKilograms, externalId = it.metadata.id)
                }
                page = answer.pageToken
            } while (!page.isNullOrEmpty())
        }

        val metrics = buildSet {
            if (may(StepsRecord::class)) add(StepsRecord.COUNT_TOTAL)
            if (may(HydrationRecord::class)) add(HydrationRecord.VOLUME_TOTAL)
            if (may(ExerciseSessionRecord::class)) add(ExerciseSessionRecord.EXERCISE_DURATION_TOTAL)
            if (may(NutritionRecord::class)) {
                add(NutritionRecord.ENERGY_TOTAL); add(NutritionRecord.PROTEIN_TOTAL); add(NutritionRecord.DIETARY_FIBER_TOTAL)
            }
        }
        val totals = ArrayList<DayTotal>()
        if (metrics.isNotEmpty()) client.aggregateGroupByPeriod(AggregateGroupByPeriodRequest(metrics, range, Period.ofDays(1))).forEach { group ->
            val day = group.startTime.toLocalDate()
            val at = day.atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
            fun put(kind: Intake, amount: Double?) { amount?.let { totals += DayTotal(day.toEpochDay(), kind, it, at) } }
            put(Intake.STEPS, group.result[StepsRecord.COUNT_TOTAL]?.toDouble())
            put(Intake.WATER, group.result[HydrationRecord.VOLUME_TOTAL]?.inMilliliters)
            put(Intake.EXERCISE, group.result[ExerciseSessionRecord.EXERCISE_DURATION_TOTAL]?.toMinutes()?.toDouble())
            put(Intake.CALORIES, group.result[NutritionRecord.ENERGY_TOTAL]?.inKilocalories)
            put(Intake.PROTEIN, group.result[NutritionRecord.PROTEIN_TOTAL]?.inGrams)
            put(Intake.FIBER, group.result[NutritionRecord.DIETARY_FIBER_TOTAL]?.inGrams)
        }
        return HealthReadings(weights, totals)
    }
}
