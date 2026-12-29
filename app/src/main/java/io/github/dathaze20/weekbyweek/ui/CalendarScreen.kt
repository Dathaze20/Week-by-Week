package io.github.dathaze20.weekbyweek.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.dathaze20.weekbyweek.core.Days
import io.github.dathaze20.weekbyweek.core.Say
import io.github.dathaze20.weekbyweek.core.SlotState
import io.github.dathaze20.weekbyweek.core.Units
import io.github.dathaze20.weekbyweek.data.AppData
import io.github.dathaze20.weekbyweek.data.Intake
import java.time.LocalDate

@Composable
fun CalendarPage(vm: AppViewModel, data: AppData) {
    val today = vm.today
    val states = vm.states(data)
    val day = vm.calendarDay ?: today
    var month by rememberSaveable { mutableLongStateOf(LocalDate.ofEpochDay(day).withDayOfMonth(1).toEpochDay()) }
    val first = LocalDate.ofEpochDay(month)
    Card {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            RoundButton(Ico.PREV, "Month before") { month = first.minusMonths(1).toEpochDay() }
            FitText(Say.month(month), Type.heading, Modifier.weight(1f).padding(horizontal = 8.dp), align = TextAlign.Center)
            RoundButton(Ico.NEXT, "Month after") { month = first.plusMonths(1).toEpochDay() }
        }
        Row(Modifier.fillMaxWidth()) { listOf("S", "M", "T", "W", "T", "F", "S").forEach { FitText(it, Type.label, Modifier.weight(1f), look.quiet, align = TextAlign.Center) } }
        val lead = first.dayOfWeek.value % 7
        val cells = List(lead) { null } + (0 until first.lengthOfMonth()).map { month + it }
        cells.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(3.dp)) {
                week.forEach { d -> if (d == null) Spacer(Modifier.weight(1f)) else DayCell(d, today, null, data, states, Modifier.weight(1f), chosen = d == day) { vm.calendarDay = d } }
                repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Legend()
    }
    Card {
        CardTitle(Say.day(day, today))
        states.forEach { s ->
            s.slots.firstOrNull { it.day == day && it.state in setOf(SlotState.UPCOMING, SlotState.DUE, SlotState.LATE, SlotState.MISSED) }?.let {
                Body("${s.medicine.name}${s.doseOn(day)?.let { mg -> ", ${Units.mg(mg)}" } ?: ""}: " + when (it.state) { SlotState.UPCOMING -> "planned"; SlotState.DUE -> "due today"; else -> "not logged" })
            }
        }
        val metric = data.settings.metric
        val totals = Intake.entries.mapNotNull { k -> Days.total(data.intake, day, k).takeIf { it > 0 }?.let { "${k.label} ${k.shown(it, data.settings.waterMl)} ${k.unit(data.settings.waterMl)}" } }
        if (totals.isNotEmpty()) Body(totals.joinToString(" · "), color = look.quiet)
        if (!Days.logged(data, day) && totals.isEmpty()) Quiet(if (day > today) "This day has not come yet." else "Nothing logged.")
        if (day <= today) Wrap {
            data.activeMedicines.forEach { m -> SoftChip("+ ${if (data.activeMedicines.size == 1) "Dose" else m.name}") { vm.sheet = Sheet.Dose(m.id, day = day) } }
            SoftChip(if (data.checkIns.any { it.day == day }) "Edit check-in" else "+ Check-in") { vm.sheet = Sheet.Check(day) }
        }
        data.doses.filter { it.day == day }.forEach { DoseRow(vm, it) }
        data.weights.filter { it.day == day }.forEach { r -> LogRow(Units.weight(r.kg, metric), "Weight", Ico.SCALE) { vm.sheet = Sheet.Weight(r) } }
        data.checkIns.firstOrNull { it.day == day }?.let { r -> LogRow("Felt ${Feelings.first { it.first == r.feeling }.second.lowercase()}", r.note, Ico.FACE) { vm.sheet = Sheet.Check(day) } }
        data.sideEffects.filter { it.day == day }.forEach { r -> LogRow("${r.name}, ${r.severity} of 10", r.note, Ico.HEART) { vm.sheet = Sheet.Effect(r) } }
        data.measures.filter { it.day == day }.forEach { r -> LogRow("Waist and hips", "", Ico.RULER) { vm.sheet = Sheet.Measure(r) } }
        data.bloodSugar.filter { it.day == day }.forEach { r -> LogRow("${Units.trim(r.mgDl, 0)} mg/dL", r.moment, Ico.DROP) { vm.sheet = Sheet.Sugar(r) } }
    }
}
