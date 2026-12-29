package io.github.dathaze20.weekbyweek.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.dathaze20.weekbyweek.core.Days
import io.github.dathaze20.weekbyweek.core.Form
import io.github.dathaze20.weekbyweek.core.Levels
import io.github.dathaze20.weekbyweek.core.MedicineState
import io.github.dathaze20.weekbyweek.core.Say
import io.github.dathaze20.weekbyweek.core.Sites
import io.github.dathaze20.weekbyweek.core.SlotState
import io.github.dathaze20.weekbyweek.core.Units
import io.github.dathaze20.weekbyweek.core.Weights
import io.github.dathaze20.weekbyweek.data.AppData
import io.github.dathaze20.weekbyweek.data.CheckIn
import io.github.dathaze20.weekbyweek.data.Intake

@Composable
fun TodayScreen(vm: AppViewModel, data: AppData) {
    val states = vm.states(data)
    WeekStrip(vm, data, states)
    if (!data.settings.tourDone) Tour(vm)
    if (states.isEmpty()) Card {
        CardTitle("Add your medicine", icon = Ico.SHOT)
        Body("Then this card counts down to your next dose.", color = look.quiet)
        BigButton("Add medicine", icon = Ico.PLUS) { vm.open(Page.AddMedicine) }
    }
    states.sortedBy { it.next?.day ?: Long.MAX_VALUE }.forEach { NextDose(vm, it) }
    FeelingCard(vm, data)
    WeightCard(vm, data)
    val kinds = Intake.entries.filter { it.tile !in data.settings.hiddenTiles }
    if (kinds.isNotEmpty()) {
        CardTitle("Today's targets", "Edit") { vm.open(Page.Targets) }
        kinds.chunked(if (bigText) 1 else 2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { row.forEach { Tile(vm, data, it, Modifier.weight(1f)) }; if (row.size == 1 && !bigText) Spacer(Modifier.weight(1f)) }
        }
    }
}

/** Seven days, today marked. Tap any of them to see or add what happened. */
@Composable
private fun WeekStrip(vm: AppViewModel, data: AppData, states: List<MedicineState>) {
    val today = vm.today
    val start = today - (java.time.LocalDate.ofEpochDay(today).dayOfWeek.value % 7)
    Card {
        CardTitle("${Say.date(start)} to ${Say.date(start + 6)}", "Calendar") { vm.open(Page.Calendar) }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
            (start..start + 6).forEach { day -> DayCell(day, today, Say.shortWeekday(day).take(if (bigText) 2 else 3), data, states, Modifier.weight(1f)) { vm.calendarDay = day; vm.open(Page.Calendar) } }
        }
        Legend()
    }
}

@Composable
fun Legend() = Wrap(gap = 14.dp) {
    @Composable fun item(icon: Ico, color: androidx.compose.ui.graphics.Color, text: String) = Row(verticalAlignment = Alignment.CenterVertically) { Pic(icon, tint = color, size = 16.dp); Spacer(Modifier.width(5.dp)); Quiet(text) }
    item(Ico.SHOT, look.accent, "Dose day"); item(Ico.CHECK, look.good, "Dose taken")
    Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(7.dp).clip(CircleShape).background(look.line1)); Spacer(Modifier.width(6.dp)); Quiet("Something logged") }
}

@Composable
fun DayCell(day: Long, today: Long, top: String?, data: AppData, states: List<MedicineState>, modifier: Modifier = Modifier, chosen: Boolean = false, onClick: () -> Unit) {
    val taken = data.doses.any { it.day == day && !it.skipped }
    val due = !taken && states.any { s -> s.slots.any { it.day == day && it.state != SlotState.TAKEN && it.state != SlotState.SKIPPED } }
    val logged = Days.logged(data, day)
    val on = day == today
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier.clip(shape).background(if (on) look.brand else if (chosen) look.brandSoft else look.card).then(if (chosen) Modifier.border(2.dp, look.brand, shape) else Modifier)
            .clickable(role = Role.Button, onClick = onClick).heightIn(min = 52.dp).padding(vertical = 7.dp)
            .semantics(mergeDescendants = true) { contentDescription = "${Say.day(day, today)}${if (taken) ", dose taken" else if (due) ", dose day" else ""}${if (logged) ", logged" else ""}" },
        Arrangement.spacedBy(2.dp), Alignment.CenterHorizontally,
    ) {
        val ink = if (on) look.onBrand else look.ink
        if (top != null) FitText(top, Type.label, color = if (on) look.onBrand else look.quiet)
        FitText("${java.time.LocalDate.ofEpochDay(day).dayOfMonth}", Type.strong, color = ink)
        Box(Modifier.size(18.dp), Alignment.Center) {
            when {
                taken -> Pic(Ico.CHECK, tint = if (on) look.onBrand else look.good, size = 18.dp)
                due -> Pic(Ico.SHOT, tint = if (on) look.onBrand else look.accent, size = 17.dp)
                logged -> Box(Modifier.size(7.dp).clip(CircleShape).background(if (on) look.onBrand else look.line1))
            }
        }
    }
}

/** The card people open the app for: when, how much, where, and one big button. */
@Composable
fun NextDose(vm: AppViewModel, s: MedicineState) {
    val today = vm.today
    val tablet = s.medicine.form == Form.TABLET.name
    val word = if (tablet) "dose" else "shot"
    val next = s.next
    val urgent = next != null && (next.state == SlotState.DUE || next.state == SlotState.LATE)
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Quiet(s.medicine.name)
                FitText(
                    when { s.activePause != null -> "Paused"; next == null -> "Nothing planned"; next.state == SlotState.LATE -> "Not logged yet"; next.state == SlotState.DUE -> "Today"; else -> Say.inDays(next.day - today) },
                    Type.huge, color = if (next?.state == SlotState.LATE) look.accent else look.ink,
                )
            }
            Spacer(Modifier.width(12.dp))
            Ring(s.cycleFraction, Ico.SHOT, 64.dp, if (urgent) look.line2 else look.line1)
        }
        s.activePause?.let { p -> Body((if (p.byPrescriber) "Paused by your prescriber" else "Paused") + (p.toDay?.let { " until ${Say.day(it, today)}" } ?: "") + ". Paused doses are not counted as missed.") }
        if (next != null) {
            Wrap {
                Badge(Say.day(next.day, today), icon = Ico.TODAY)
                s.nextMg?.let { Badge(Units.mg(it), icon = Ico.SHOT) }
                if (!tablet) Badge(Sites.suggest(s.taken, today, s.everyDays).label, icon = Ico.BODY)
            }
            if (s.weekly) s.daysSinceLast?.let { Quiet("Last $word: ${Say.ago(it.toLong()).replaceFirstChar { c -> c.lowercase() }}") }
        }
        if (next?.state == SlotState.LATE) Notice("Your $word for ${Say.day(next.day, today)} is not logged. ${Say.missedRule(s.known)}", warn = true, action = "Late dose rules") { vm.open(Page.Safety) }
        else s.recentlyMissed?.let { missed ->
            val inRow = s.slots.filter { it.day < today }.asReversed().takeWhile { it.state == SlotState.MISSED }.size
            Notice("Your $word for ${Say.day(missed.day, today)} was not logged. If you took it, add it now. ${Say.longGap(s.known, inRow, s.lastTaken?.let { today - it.day }) ?: "Your next one is ${next?.let { Say.day(it.day, today) } ?: "not planned"}."}", action = "I took it") { vm.sheet = Sheet.Dose(s.medicine.id, day = missed.day) }
        }
        if (urgent) BigButton("Log $word", icon = Ico.CHECK) { vm.sheet = Sheet.Dose(s.medicine.id) }
        else SoftButton("Log $word", icon = Ico.PLUS) { vm.sheet = Sheet.Dose(s.medicine.id) }
        val warn = s.dosesLeft?.takeIf { it <= 1 && s.weekly }
        if (warn != null) Link(if (warn == 0) "No doses left. Add a refill" else "1 dose left. Add a refill", color = look.accent) { vm.sheet = Sheet.Supply(s.medicine.id) }
        s.known.level?.takeIf { s.taken.isNotEmpty() }?.let { model ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(look.soft).clickable(role = Role.Button) { vm.chosenMedicine = s.medicine.id; vm.tab = Tab.DOSE }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Pic(Ico.CHART, tint = look.brand, size = 22.dp); Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) { Text("Estimated level: ${Levels.word(model, s.taken, vm.now.toInstant().toEpochMilli()).lowercase()}", color = look.ink, style = Type.strong); Quiet("From your logged shots. Not a blood test.") }
            }
        }
    }
}

@Composable
private fun FeelingCard(vm: AppViewModel, data: AppData) {
    val today = vm.today
    val old = data.checkIns.firstOrNull { it.day == today }
    Card {
        CardTitle("How do you feel today?", if (old != null) "Add details" else null, Ico.FACE) { vm.sheet = Sheet.Check(today) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Feelings.forEach { (value, name) ->
                val on = old?.feeling == value
                Box(
                    Modifier.weight(1f).heightIn(min = 50.dp).clip(RoundedCornerShape(16.dp)).background(if (on) look.brand else look.soft)
                        .clickable(role = Role.Button) { vm.saveCheckIn((old ?: CheckIn(today, 0, value)).copy(feeling = value), old) }.padding(6.dp),
                    Alignment.Center,
                ) { FitText(name, Type.strong, color = if (on) look.onBrand else look.ink, align = TextAlign.Center) }
            }
        }
        if (old != null) {
            val extra = listOfNotNull(old.energy?.let { "Energy $it of 5" }, old.appetite?.let { "Appetite $it of 5" }, old.sleepHours?.let { "${Units.trim(it, 1)} hours of sleep" })
            if (extra.isNotEmpty()) Quiet(extra.joinToString(" · "))
        }
        Link("Log a side effect") { vm.sheet = Sheet.Effect() }
    }
}

@Composable
private fun WeightCard(vm: AppViewModel, data: AppData) {
    val days = Weights.daily(data.weights)
    val metric = data.settings.metric
    val last = days.lastOrNull()
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Quiet(if (last == null) "Weight" else "Weight · ${Say.day(last.day, vm.today)}")
                FitText(last?.let { Units.weight(it.kg, metric) } ?: "Not logged yet", Type.title)
                data.settings.startKg?.let { start -> last?.let { Quiet("${change(it.kg - start, metric)} since you started") } }
            }
            Spacer(Modifier.width(10.dp))
            RoundButton(Ico.PLUS, "Log weight", size = 54.dp, color = look.brandSoft) { vm.sheet = Sheet.Weight() }
        }
        val s = days.takeLast(12)
        if (s.size >= 2) MiniLine(s.map { it.kg.toFloat() })
    }
}

fun change(kg: Double, metric: Boolean): String {
    val shown = Units.one(kotlin.math.abs(Units.kgToShown(kg, metric)))
    return if (shown == "0.0") "No change" else "${if (kg < 0) "Down" else "Up"} $shown ${Units.weightUnit(metric)}"
}

@Composable
private fun Tile(vm: AppViewModel, data: AppData, kind: Intake, modifier: Modifier) {
    val ml = data.settings.waterMl
    val total = Days.total(data.intake, vm.today, kind)
    val target = kind.target(data.settings)
    Card(modifier, onClick = { vm.sheet = Sheet.Amount(kind) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Ring(if (target != null && target > 0) (total / target).toFloat() else 0f, kind.icon); Spacer(Modifier.width(10.dp))
            FitText(kind.label, Type.strong, Modifier.weight(1f))
        }
        FitText("${kind.shown(total, ml)} ${kind.unit(ml)}", Type.heading)
        Quiet(if (target != null) "of ${kind.shown(target, ml)}" else "No target set")
    }
}

/** A short welcome that can be replayed from settings. */
@Composable
private fun Tour(vm: AppViewModel) = Card(color = look.brandSoft) {
    CardTitle("Quick tour", icon = Ico.HELP)
    listOf(Ico.PLUS to "The round + button logs anything.", Ico.TODAY to "Tap a day above to see it or fix it.", Ico.SHOT to "Dose has your plan, sites and supply.", Ico.CHART to "Progress has your trends. Slide a finger along a chart to read it.", Ico.SETTINGS to "Settings, at the top, has reminders and backups.").forEach { (icon, text) ->
        Row(verticalAlignment = Alignment.CenterVertically) { Pic(icon, tint = look.brand, size = 22.dp); Spacer(Modifier.width(12.dp)); Body(text) }
    }
    BigButton("Got it") { vm.settings { it.copy(tourDone = true) } }
}
