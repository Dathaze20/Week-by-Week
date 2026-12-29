package io.github.dathaze20.weekbyweek.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.dathaze20.weekbyweek.core.Days
import io.github.dathaze20.weekbyweek.core.Form
import io.github.dathaze20.weekbyweek.core.Say
import io.github.dathaze20.weekbyweek.core.Site
import io.github.dathaze20.weekbyweek.core.Sites
import io.github.dathaze20.weekbyweek.core.Units
import io.github.dathaze20.weekbyweek.core.Weights
import io.github.dathaze20.weekbyweek.data.AppData
import io.github.dathaze20.weekbyweek.data.BloodSugarLog
import io.github.dathaze20.weekbyweek.data.CheckIn
import io.github.dathaze20.weekbyweek.data.Intake
import io.github.dathaze20.weekbyweek.data.MeasureLog
import io.github.dathaze20.weekbyweek.data.SideEffectLog
import io.github.dathaze20.weekbyweek.data.WeightLog

@Composable
fun SheetBody(vm: AppViewModel, data: AppData, sheet: Sheet) = when (sheet) {
    Sheet.Menu -> LogMenu(vm, data)
    is Sheet.Dose -> DoseSheet(vm, data, sheet)
    is Sheet.Weight -> WeightSheet(vm, data, sheet.log)
    is Sheet.Check -> CheckSheet(vm, data, sheet.day)
    is Sheet.Effect -> EffectSheet(vm, data, sheet.log)
    is Sheet.Amount -> AmountSheet(vm, data, sheet.kind)
    is Sheet.Measure -> MeasureSheet(vm, data, sheet.log)
    is Sheet.Sugar -> SugarSheet(vm, sheet.log)
    is Sheet.Supply -> SupplySheet(vm, data, sheet.medicineId)
}

@Composable
private fun Frame(title: String, note: String? = null, content: @Composable () -> Unit) = Column(
    Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
) {
    Column { Text(title, Modifier.semantics { heading() }, look.ink, style = Type.title); if (note != null) Quiet(note) }
    content()
}

@Composable private fun Small(text: String) = Text(text, color = look.ink, style = Type.strong)

/** Delete is always a second tap away from being final, and can be undone after that too. */
@Composable
private fun DeleteLink(what: String, onDelete: () -> Unit) = Box(Modifier.fillMaxWidth(), Alignment.Center) { Link("Delete this $what", color = look.bad, onClick = onDelete) }

@Composable
fun LogMenu(vm: AppViewModel, data: AppData) = Frame("What do you want to log?") {
    val medicines = data.activeMedicines
    val items = buildList<Triple<Ico, String, () -> Unit>> {
        medicines.forEach { m -> add(Triple(Ico.SHOT, if (medicines.size == 1) (if (m.form == Form.TABLET.name) "Tablet" else "Shot") else m.name) { vm.sheet = Sheet.Dose(m.id) }) }
        if (medicines.isEmpty()) add(Triple(Ico.SHOT, "Add medicine") { vm.sheet = null; vm.open(Page.AddMedicine) })
        add(Triple(Ico.SCALE, "Weight") { vm.sheet = Sheet.Weight() })
        add(Triple(Ico.FACE, "How I feel") { vm.sheet = Sheet.Check(vm.today) })
        add(Triple(Ico.HEART, "Side effect") { vm.sheet = Sheet.Effect() })
        Intake.entries.filter { it.tile !in data.settings.hiddenTiles }.forEach { kind -> add(Triple(kind.icon, kind.label) { vm.sheet = Sheet.Amount(kind) }) }
        add(Triple(Ico.RULER, "Waist and hips") { vm.sheet = Sheet.Measure() })
        if (data.settings.bloodSugar) add(Triple(Ico.DROP, "Blood sugar") { vm.sheet = Sheet.Sugar() })
        add(Triple(Ico.CAMERA, "Photo") { vm.sheet = null; vm.open(Page.PhotosPage) })
    }
    val across = if (bigText) 2 else 3
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items.chunked(across).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { (icon, name, go) ->
                    Column(
                        Modifier.weight(1f).heightIn(min = 92.dp).clip(RoundedCornerShape(20.dp)).background(look.soft).clickable(role = Role.Button, onClick = go).padding(8.dp),
                        Arrangement.spacedBy(6.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
                    ) { Pic(icon, tint = look.brand, size = 26.dp); FitText(name, Type.strong, maxLines = 2, align = TextAlign.Center) }
                }
                repeat(across - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
fun DoseSheet(vm: AppViewModel, data: AppData, sheet: Sheet.Dose) {
    val state = vm.state(data, sheet.medicineId) ?: return
    val old = sheet.log
    val m = state.medicine
    val today = vm.today
    val tablet = m.form == Form.TABLET.name
    val word = if (tablet) "dose" else "shot"
    val startDay = old?.day ?: sheet.day ?: today
    val planned = state.doseOn(startDay)
    var day by rememberSaveable(sheet) { mutableLongStateOf(startDay) }
    var minute by rememberSaveable(sheet) { mutableIntStateOf(old?.minute ?: if (startDay == today) vm.minuteNow() else m.timeMinute) }
    var mg by rememberSaveable(sheet) { mutableStateOf((old?.mg ?: planned)?.let { Units.trim(it) } ?: "") }
    val suggested = Sites.suggest(state.taken.filter { it.id != old?.id }, day, state.everyDays)
    var site by rememberSaveable(sheet) { mutableStateOf(if (old != null) old.site else if (tablet) null else suggested.name) }
    var note by rememberSaveable(sheet) { mutableStateOf(old?.note ?: "") }
    var newPen by rememberSaveable(sheet) { mutableStateOf(false) }
    var sure by rememberSaveable(sheet) { mutableStateOf(false) }
    var more by rememberSaveable(sheet) { mutableStateOf(old != null) }
    val value = Units.parse(mg)?.takeIf { it > 0 && it < 1000 }

    val warnings = buildList {
        val at = java.time.LocalDate.ofEpochDay(day).atTime(minute / 60, minute % 60).atZone(vm.now.zone).toInstant().toEpochMilli()
        if (old?.skipped != true) state.possibleDouble(at, old?.id)?.let { add("You already logged ${Units.mg(it.mg)} on ${Say.day(it.day, today)} at ${Say.time(it.minute)}. Is this really another dose?") }
        val max = state.known.maxMg
        if (value != null && max != null && value > max) add("The highest dose on the ${state.known.brand} label is ${Units.mg(max)}. Check the number you typed.")
        else if (value != null && planned != null && value != state.doseOn(day)) add("Your plan says ${Units.mg(state.doseOn(day)!!)} for this day. Check that ${Units.mg(value)} is what you took.")
    }
    val future = day > today || (day == today && minute > vm.minuteNow() + 5)

    Frame(if (old != null) "Edit $word" else "Log $word", "${m.name}${m.generic.takeIf { it.isNotBlank() && it != m.name }?.let { " · $it" } ?: ""}") {
        if (state.activePause != null && old == null) Notice("This medicine is paused. You can still log a dose if you took one.")
        Small("Dose")
        val options = (state.known.doses + listOfNotNull(planned, old?.mg)).distinct().sorted()
        if (options.isNotEmpty()) Choices(options.map { it to Units.mg(it) }, value) { mg = Units.trim(it); sure = false }
        if (options.size < 2 || more) NumberBox("Amount", mg, "mg") { mg = it; sure = false }
        m.mgPerMl?.let { strength -> value?.let { Quiet("${Units.mg(it)} is ${Units.trim(Units.syringeUnits(it, strength), 1)} units on a U-100 syringe, at ${Units.trim(strength)} mg per mL. Always go by your pharmacy label.") } }

        Pair2({ DayField("Day", day, today, it, max = today) { d -> day = d; sure = false } }, { TimeField("Time", minute, it) { t -> minute = t; sure = false } })

        if (!tablet) {
            Small("Where")
            val status = Sites.status(state.taken.filter { it.id != old?.id }, day, state.everyDays)
            BodyMap(status, Site.of(site), suggested) { site = if (site == it.name) null else it.name }
            val picked = Site.of(site)
            Quiet(
                when {
                    picked == null -> "No spot chosen. That is fine."
                    status.first { it.site == picked }.resting -> "${picked.label}. Last used ${Say.day(status.first { it.site == picked }.lastDay!!, today)}. The app suggests giving it a longer rest."
                    picked == suggested && old == null -> "${picked.label}. Next in your rotation."
                    else -> picked.label
                },
            )
            Choices(Site.entries.map { it.name to it.short }, site) { site = if (site == it) null else it }
        }
        if (old == null && m.discardDays != null) SwitchRow(if (m.form == Form.VIAL.name) "I opened a new vial" else "I opened a new pen", "Starts its ${m.discardDays} day countdown", newPen) { newPen = it }
        if (more || note.isNotBlank()) TextBox("Note", note, lines = 2) { note = it } else Link("Add a note or a different amount") { more = true }

        if (future) Notice("That time has not come yet. Pick when you took it.", warn = true)
        warnings.forEach { Notice(it, warn = true) }
        if (warnings.isNotEmpty() && !future) SwitchRow("Yes, this is right", on = sure) { sure = it }
        BigButton(if (old != null) "Save" else "Log $word", icon = Ico.CHECK, enabled = value != null && !future && (warnings.isEmpty() || sure)) {
            vm.saveDose(old, m.id, day, minute, value!!, site, note, false, newPen)
        }
        if (old != null) DeleteLink(word) { vm.deleteDose(old) }
        else state.next?.takeIf { it.day <= today }?.let { next ->
            Box(Modifier.fillMaxWidth(), Alignment.Center) { Link("I am skipping ${if (next.day == today) "today's" else Say.weekday(next.day) + "'s"} $word", color = look.quiet) { vm.saveDose(null, m.id, today, vm.minuteNow(), planned ?: value ?: 0.0, null, note, true, false) } }
        }
    }
}

@Composable
fun WeightSheet(vm: AppViewModel, data: AppData, old: WeightLog?) {
    val metric = data.settings.metric
    val last = Weights.daily(data.weights).lastOrNull()
    val first = (old?.kg ?: last?.kg ?: data.settings.startKg)?.let { Units.one(Units.kgToShown(it, metric)) } ?: ""
    var text by rememberSaveable(old) { mutableStateOf(first) }
    var day by rememberSaveable(old) { mutableLongStateOf(old?.day ?: vm.today) }
    var sure by rememberSaveable(old) { mutableStateOf(false) }
    // An untouched edit keeps the exact stored weight, so changing units back and forth never drifts.
    val kg = if (old != null && text == first) old.kg else readWeight(text, metric)
    val jump = if (kg != null && last != null && old == null) kotlin.math.abs(kg - last.kg) / last.kg > 0.08 else false
    Frame(if (old == null) "Log weight" else "Edit weight", last?.takeIf { old == null }?.let { "Last time: ${Units.weight(it.kg, metric)}, ${Say.day(it.day, vm.today)}" }) {
        Row(Modifier.fillMaxWidth(), Arrangement.Center, Alignment.CenterVertically) {
            RoundButton(Ico.MINUS, "Less", size = 56.dp, enabled = kg != null) { text = Units.one(Units.parse(text)!! - 0.2) }
            Spacer(Modifier.width(12.dp))
            NumberBox("Weight", text, Units.weightUnit(metric), Modifier.width(if (bigText) 150.dp else 170.dp), weightError(text, metric)) { text = it; sure = false }
            Spacer(Modifier.width(12.dp))
            RoundButton(Ico.PLUS, "More", size = 56.dp, enabled = kg != null) { text = Units.one(Units.parse(text)!! + 0.2) }
        }
        DayField("Day", day, vm.today, max = vm.today) { day = it }
        if (jump) { Notice("That is a big change from last time. Check the number.", warn = true); SwitchRow("Yes, this is right", on = sure) { sure = it } }
        BigButton(if (old == null) "Log weight" else "Save", icon = Ico.CHECK, enabled = kg != null && (!jump || sure)) { vm.saveWeight(old, day, kg!!) }
        if (old != null) DeleteLink("weigh-in") { vm.delete(old) }
    }
}

val Feelings = listOf(3 to "Good", 2 to "Okay", 1 to "Rough")

@Composable
fun CheckSheet(vm: AppViewModel, data: AppData, day: Long) {
    val old = data.checkIns.firstOrNull { it.day == day }
    var feeling by rememberSaveable(day) { mutableStateOf(old?.feeling) }
    var energy by rememberSaveable(day) { mutableStateOf(old?.energy) }
    var appetite by rememberSaveable(day) { mutableStateOf(old?.appetite) }
    var sleep by rememberSaveable(day) { mutableStateOf(old?.sleepHours?.let { Units.trim(it, 1) } ?: "") }
    var note by rememberSaveable(day) { mutableStateOf(old?.note ?: "") }
    val hours = Units.parse(sleep)
    val badSleep = sleep.isNotBlank() && (hours == null || hours > 24)
    Frame("How do you feel?", "${Say.day(day, vm.today)}. Only the first answer is needed.") {
        Choices(Feelings, feeling) { feeling = it }
        Small("Energy"); Quiet("1 is worn out, 5 is full of energy"); Scale(1..5, energy, "Energy") { energy = if (energy == it) null else it }
        Small("Appetite"); Quiet("1 is hardly hungry, 5 is very hungry"); Scale(1..5, appetite, "Appetite") { appetite = if (appetite == it) null else it }
        NumberBox("Sleep last night", sleep, "hours", error = if (badSleep) "Check this number" else null) { sleep = it }
        TextBox("Note", note, lines = 2) { note = it }
        BigButton("Save", icon = Ico.CHECK, enabled = feeling != null && !badSleep) { vm.saveCheckIn(CheckIn(day, 0, feeling!!, energy, hours, appetite, note.trim()), old) }
        if (old != null) DeleteLink("check-in") { vm.deleteCheckIn(old) }
    }
}

val CommonEffects = listOf("Nausea", "Vomiting", "Diarrhea", "Constipation", "Stomach pain", "Heartburn", "Burping", "Tiredness", "Headache", "Dizziness", "Sore injection spot")

@Composable
fun EffectSheet(vm: AppViewModel, data: AppData, old: SideEffectLog?) {
    var name by rememberSaveable(old) { mutableStateOf(old?.name ?: "") }
    var severity by rememberSaveable(old) { mutableStateOf(old?.severity) }
    var day by rememberSaveable(old) { mutableLongStateOf(old?.day ?: vm.today) }
    var minute by rememberSaveable(old) { mutableIntStateOf(old?.minute ?: vm.minuteNow()) }
    var note by rememberSaveable(old) { mutableStateOf(old?.note ?: "") }
    val names = (CommonEffects + data.sideEffects.map { it.name }).distinct()
    var other by rememberSaveable(old) { mutableStateOf(old != null && old.name !in names) }
    Frame(if (old == null) "Log a side effect" else "Edit side effect") {
        Choices(names.map { it to it } + ("other" to "Something else"), if (other) "other" else name) { if (it == "other") { other = true; name = "" } else { other = false; name = it } }
        if (other) TextBox("What was it?", name) { name = it }
        Small("How bad was it?"); Quiet("0 is none, 10 is the worst you can imagine")
        Scale(0..10, severity, "Severity") { severity = it }
        Pair2({ DayField("Day", day, vm.today, it, max = vm.today) { d -> day = d } }, { TimeField("Time", minute, it) { t -> minute = t } })
        TextBox("Note", note, lines = 2) { note = it }
        if ((severity ?: 0) >= 7) Notice("If this feels serious or will not go away, call your prescriber. For trouble breathing, swelling of your face or throat, or severe stomach pain that does not stop, get medical help right away.", warn = true, action = "Warning signs to know") { vm.sheet = null; vm.open(Page.Safety) }
        BigButton("Save", icon = Ico.CHECK, enabled = name.isNotBlank() && severity != null) { vm.saveEffect(old, day, minute, name, severity!!, note) }
        if (old != null) DeleteLink("entry") { vm.delete(old) }
    }
}

val Intake.icon get() = when (this) { Intake.WATER -> Ico.WATER; Intake.CALORIES -> Ico.CALORIES; Intake.FIBER -> Ico.FIBER; Intake.PROTEIN -> Ico.PROTEIN; Intake.STEPS -> Ico.STEPS; Intake.EXERCISE -> Ico.EXERCISE }
fun Intake.unit(ml: Boolean) = when (this) { Intake.WATER -> Units.waterUnit(ml); Intake.CALORIES -> "cal"; Intake.FIBER, Intake.PROTEIN -> "g"; Intake.STEPS -> "steps"; Intake.EXERCISE -> "min" }
fun Intake.shown(value: Double, ml: Boolean) = Units.whole(if (this == Intake.WATER) Units.mlToShown(value, ml) else value)
fun Intake.quick(ml: Boolean): List<Double> = when (this) {
    Intake.WATER -> if (ml) listOf(250.0, 500.0, 750.0) else listOf(8.0, 12.0, 16.0, 20.0)
    Intake.CALORIES -> listOf(100.0, 250.0, 400.0, 600.0); Intake.FIBER -> listOf(2.0, 5.0, 8.0); Intake.PROTEIN -> listOf(10.0, 20.0, 30.0)
    Intake.STEPS -> listOf(1000.0, 2500.0, 5000.0); Intake.EXERCISE -> listOf(10.0, 20.0, 30.0)
}

@Composable
fun AmountSheet(vm: AppViewModel, data: AppData, kind: Intake) {
    val ml = data.settings.waterMl
    val today = vm.today
    var day by rememberSaveable(kind) { mutableLongStateOf(today) }
    var text by rememberSaveable(kind) { mutableStateOf("") }
    val total = Days.total(data.intake, day, kind)
    val target = kind.target(data.settings)
    val unit = kind.unit(ml)
    fun stored(v: Double) = if (kind == Intake.WATER) Units.shownToMl(v, ml) else v
    val typed = Units.parse(text)?.takeIf { it > 0 && it < 200_000 }
    Frame(kind.label, Say.day(day, today)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Ring(if (target != null) (total / target).toFloat() else 0f, kind.icon, 72.dp); Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                FitText("${kind.shown(total, ml)} $unit", Type.title)
                if (target != null) Quiet("of ${kind.shown(target, ml)} $unit") else Link("Set a target") { vm.sheet = null; vm.open(Page.Targets) }
            }
        }
        Wrap { kind.quick(ml).forEach { q -> SoftChip("+ ${Units.whole(q)} $unit") { vm.addIntake(kind, stored(q), day) } } }
        NumberBox("Other amount", text, unit) { text = it }
        BigButton("Add", icon = Ico.PLUS, enabled = typed != null) { vm.addIntake(kind, stored(typed!!), day); text = "" }
        DayField("Day", day, today, max = today) { day = it }
        val entries = data.intake.filter { it.day == day && it.kind == kind.name }
        entries.sortedByDescending { it.at }.forEach { e ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Body("${kind.shown(e.amount, ml)} $unit" + if (e.fromHealthConnect) " from Health Connect" else "", Modifier.weight(1f))
                if (!e.fromHealthConnect) RoundButton(Ico.TRASH, "Delete ${kind.shown(e.amount, ml)} $unit", size = 44.dp, tint = look.bad) { vm.delete(e) }
            }
        }
    }
}

@Composable
fun SoftChip(text: String, onClick: () -> Unit) {
    val haptics = LocalHaptics.current
    Box(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(50)).background(look.brandSoft).clickable(role = Role.Button) { haptics?.tap(); onClick() }.padding(horizontal = 18.dp, vertical = 10.dp), Alignment.Center) {
        Text(text, color = look.ink, style = Type.strong)
    }
}

@Composable
fun MeasureSheet(vm: AppViewModel, data: AppData, old: MeasureLog?) {
    val metric = data.settings.metric
    fun shown(cm: Double?) = cm?.let { Units.trim(Units.cmToShown(it, metric), 1) } ?: ""
    val waist0 = shown(old?.waistCm); val hips0 = shown(old?.hipsCm)
    var waist by rememberSaveable(old) { mutableStateOf(waist0) }
    var hips by rememberSaveable(old) { mutableStateOf(hips0) }
    var day by rememberSaveable(old) { mutableLongStateOf(old?.day ?: vm.today) }
    fun read(text: String, before: String, kept: Double?) = if (text == before) kept else Units.parse(text)?.let { Units.shownToCm(it, metric) }?.takeIf { it in 30.0..300.0 }
    val w = read(waist, waist0, old?.waistCm); val h = read(hips, hips0, old?.hipsCm)
    val badWaist = waist.isNotBlank() && w == null; val badHips = hips.isNotBlank() && h == null
    Frame(if (old == null) "Waist and hips" else "Edit measurements", "Measure in the same place each time. One is enough.") {
        NumberBox("Waist", waist, Units.lengthUnit(metric), error = if (badWaist) "Check this number" else null) { waist = it }
        NumberBox("Hips", hips, Units.lengthUnit(metric), error = if (badHips) "Check this number" else null) { hips = it }
        DayField("Day", day, vm.today, max = vm.today) { day = it }
        BigButton("Save", icon = Ico.CHECK, enabled = (w != null || h != null) && !badWaist && !badHips) { vm.saveMeasure(old, day, w, h) }
        if (old != null) DeleteLink("entry") { vm.delete(old) }
    }
}

@Composable
fun SugarSheet(vm: AppViewModel, old: BloodSugarLog?) {
    var text by rememberSaveable(old) { mutableStateOf(old?.mgDl?.let { Units.trim(it, 0) } ?: "") }
    var moment by rememberSaveable(old) { mutableStateOf(old?.moment ?: "Fasting") }
    var day by rememberSaveable(old) { mutableLongStateOf(old?.day ?: vm.today) }
    var minute by rememberSaveable(old) { mutableIntStateOf(old?.minute ?: vm.minuteNow()) }
    var note by rememberSaveable(old) { mutableStateOf(old?.note ?: "") }
    val value = Units.parse(text)?.takeIf { it in 10.0..1000.0 }
    Frame(if (old == null) "Blood sugar" else "Edit blood sugar") {
        NumberBox("Reading", text, "mg/dL", error = if (text.length > 1 && value == null) "Check this number" else null) { text = it }
        Choices(listOf("Fasting", "Before eating", "After eating", "Bedtime", "Other").map { it to it }, moment) { moment = it }
        Pair2({ DayField("Day", day, vm.today, it, max = vm.today) { d -> day = d } }, { TimeField("Time", minute, it) { t -> minute = t } })
        TextBox("Note", note) { note = it }
        if (value != null && value < 70) Notice("Under 70 is usually called low blood sugar. Follow the plan your care team gave you. If you feel confused or faint, get help right away.", warn = true)
        BigButton("Save", icon = Ico.CHECK, enabled = value != null) { vm.saveSugar(old, day, minute, value!!, moment, note) }
        if (old != null) DeleteLink("reading") { vm.delete(old) }
    }
}

@Composable
fun SupplySheet(vm: AppViewModel, data: AppData, medicineId: Long) {
    val state = vm.state(data, medicineId) ?: return
    val m = state.medicine
    var count by rememberSaveable(medicineId) { mutableIntStateOf(state.dosesLeft ?: 0) }
    var refill by rememberSaveable(medicineId) { mutableIntStateOf(m.dosesPerBox) }
    Frame("Supply", m.name) {
        Fact("Doses left", state.dosesLeft?.toString() ?: "Not set")
        Card(color = look.soft) {
            Small("I picked up a refill"); Quiet("How many doses did you get?")
            Counter(refill, 1..200, "doses") { refill = it }
            BigButton("Add ${Say.count(refill, "dose")}", icon = Ico.PLUS) { vm.run("Refill added", after = { vm.sheet = null }) { vm.repo.supplyRefill(m.id, refill); if (refill != m.dosesPerBox) vm.repo.save(m.copy(dosesPerBox = refill)) } }
        }
        Card(color = look.soft) {
            Small("Fix the count"); Quiet("Count what you have. One pen can hold several doses.")
            Counter(count, 0..400, "doses") { count = it }
            SoftButton("I have ${Say.count(count, "dose")}") { vm.run("Count saved", after = { vm.sheet = null }) { vm.repo.supplySet(m.id, count) } }
        }
        if (state.supplyHistory.isNotEmpty()) Small("History")
        state.supplyHistory.take(20).forEach { e ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Body((if (e.kind == "SET") "Counted ${e.amount}" else "Refill of ${e.amount}") + ", " + Say.day(e.day, vm.today), Modifier.weight(1f))
                RoundButton(Ico.TRASH, "Delete", size = 44.dp, tint = look.bad) { vm.run("Deleted", undo = { vm.repo.save(e) }) { vm.repo.deleteSupply(e.id) } }
            }
        }
    }
}
