package io.github.dathaze20.weekbyweek.ui

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import io.github.dathaze20.weekbyweek.core.Form
import io.github.dathaze20.weekbyweek.core.Levels
import io.github.dathaze20.weekbyweek.core.MedicineState
import io.github.dathaze20.weekbyweek.core.Say
import io.github.dathaze20.weekbyweek.core.Schedule
import io.github.dathaze20.weekbyweek.core.Site
import io.github.dathaze20.weekbyweek.core.Sites
import io.github.dathaze20.weekbyweek.core.SlotState
import io.github.dathaze20.weekbyweek.core.Units
import io.github.dathaze20.weekbyweek.data.AppData
import io.github.dathaze20.weekbyweek.data.DoseLog
import io.github.dathaze20.weekbyweek.data.PlanStep

private const val DAY_MS = 86_400_000.0

@Composable
fun DoseScreen(vm: AppViewModel, data: AppData) {
    val states = vm.states(data)
    if (states.isEmpty()) {
        Card { CardTitle("No medicine yet", icon = Ico.SHOT); Body("Add one to plan doses, rotate sites and count supply.", color = look.quiet); BigButton("Add medicine", icon = Ico.PLUS) { vm.open(Page.AddMedicine) } }
        return
    }
    val s = states.firstOrNull { it.medicine.id == vm.chosenMedicine } ?: states.first()
    val m = s.medicine
    val today = vm.today
    val tablet = m.form == Form.TABLET.name
    val word = if (tablet) "dose" else "shot"

    Wrap {
        states.forEach { other -> ChoiceChip(other.medicine.name, other === s) { vm.chosenMedicine = other.medicine.id } }
        Link("Add another") { vm.open(Page.AddMedicine) }
    }
    Card {
        CardTitle("Your dose", "Details") { vm.open(Page.EditMedicine(m.id)) }
        FitText(s.currentMg?.let(Units::mg) ?: "Not set", Type.huge)
        Wrap { Badge(Form.valueOf(m.form).label); Badge(Say.every(s.everyDays) + if (s.weekly) s.next?.let { " on ${Say.weekday(it.day)}" } ?: "" else ""); Badge(s.phase) }
        s.next?.let { Fact("Next $word", if (it.state == SlotState.LATE) "Not logged, ${Say.inDays(it.day - today).lowercase()}" else Say.day(it.day, today)) }
        s.lastTaken?.let { Fact("Last $word", "${Units.mg(it.mg)}, ${Say.day(it.day, today)}") }
        Pair2({ BigButton("Log $word", it, Ico.CHECK) { vm.sheet = Sheet.Dose(m.id) } }, { SoftButton("Change day", it, Ico.TODAY) { vm.open(Page.Schedule(m.id)) } })
        s.activePause?.let { p -> SoftButton("Start again", icon = Ico.CHECK) { vm.run("Started again") { vm.repo.resume(p) } } }
    }

    LevelCard(vm, s)

    Card {
        CardTitle("Dose plan", "Edit", Ico.CHART) { vm.open(Page.Plan(m.id)) }
        val shown = s.steps
        val end = maxOf(today, shown.lastOrNull()?.fromDay ?: today) + 28
        StepChart(shown.map { it.fromDay to it.mg }, today, end, "Dose plan: " + shown.joinToString { "${Units.mg(it.mg)} from ${Say.fullDate(it.fromDay)}" }, Say::date, Units::mg)
        s.futureSteps.firstOrNull()?.let { Body("${Units.mg(it.mg)} is planned from ${Say.day(it.fromDay, today)}.") } ?: Quiet("No change is planned.")
        if (!m.planConfirmed) {
            Notice("Does this match your prescription?")
            Pair2({ SoftButton("Yes, it matches", it, Ico.CHECK) { vm.save(m.copy(planConfirmed = true)) } }, { SoftButton("No, fix it", it, Ico.EDIT) { vm.open(Page.Plan(m.id)) } })
        }
    }

    if (!tablet) SiteCard(vm, s)

    Card {
        CardTitle("Supply", if (s.dosesLeft == null) null else "Refill or fix", Ico.BOX) { vm.sheet = Sheet.Supply(m.id) }
        val left = s.dosesLeft
        if (left == null) { Body("Count what you have and the app will warn you before it runs out.", color = look.quiet); SoftButton("Count my doses") { vm.sheet = Sheet.Supply(m.id) } }
        else {
            FitText("${Say.count(left, "dose")} left", Type.title, color = if (left <= 1 && s.weekly) look.accent else look.ink)
            s.runsOutDay?.let { Body("No dose for ${Say.day(it, today)} without a refill.") }
        }
        if (m.discardDays != null) {
            val day = s.discardDay
            if (day == null) Quiet("When you open a new pen or vial, turn on \"I opened a new one\" while logging. The app then counts its ${m.discardDays} days.")
            else {
                Fact("Opened", Say.day(m.openedDay!!, today)); Fact("Throw away by", Say.day(day, today))
                if (day < today) Notice("This pen or vial is past its ${m.discardDays} days. The label says to throw it away, even if some is left.", warn = true)
                Link("Clear, it is used up") { vm.save(m.copy(openedDay = null)) }
            }
        }
    }

    Group("History") {
        s.logs.take(4).forEach { DoseRow(vm, it) ; Divide() }
        if (s.logs.isEmpty()) Quiet("Nothing logged yet.", Modifier.padding(16.dp))
        NavRow(Ico.CLOCK, "All doses and changes") { vm.open(Page.History(m.id)) }
        Divide(); NavRow(Ico.SHIELD, "Safety information", "Late doses, storage, warning signs") { vm.open(Page.Safety) }
    }
}

@Composable
fun DoseRow(vm: AppViewModel, log: DoseLog) = LogRow(
    if (log.skipped) "Skipped" else Units.mg(log.mg),
    listOfNotNull("${Say.day(log.day, vm.today)}, ${Say.time(log.minute)}", Site.of(log.site)?.label, log.note.takeIf { it.isNotBlank() }).joinToString(" · "),
    if (log.skipped) Ico.CLOSE else Ico.CHECK,
) { vm.sheet = Sheet.Dose(log.medicineId, log) }

@Composable
private fun LevelCard(vm: AppViewModel, s: MedicineState) {
    val model = s.known.level
    if (model == null || s.medicine.form == Form.TABLET.name) return
    val now = vm.now.toInstant().toEpochMilli()
    Card {
        CardTitle("Estimated level", icon = Ico.CHART)
        if (s.taken.isEmpty()) { Body("Log a shot and a curve appears here.", color = look.quiet); return@Card }
        val from = maxOf(s.taken.minOf { it.at }, now - 35 * 86_400_000L)
        val curve = remember(s.taken, vm.today) { Levels.curve(model, s.taken, from, now + 7 * 86_400_000L, 160).map { (t, v) -> t / DAY_MS to v } }
        val line = Series("Estimated", curve, look.line1, fill = true)
        fun day(x: Double) = java.time.Instant.ofEpochMilli((x * DAY_MS).toLong()).atZone(vm.now.zone).toLocalDate().toEpochDay()
        Body(Levels.word(model, s.taken, now) + ", about ${Units.trim(Levels.at(model, s.taken, now))} mg in your body")
        LineChart(
            listOf(line), "Estimated medicine level over time", zeroBased = true, xLabel = { Say.date(day(it)) }, yLabel = { Units.trim(it) },
            reading = { x, v -> "${Say.day(day(x), vm.today)}: about ${Units.trim(v.firstOrNull()?.second ?: 0.0)} mg" }, resting = "Slide along the curve to read it. The line marks now; after it is what to expect if nothing changes.", nowX = now / DAY_MS,
        )
        Quiet(Levels.NOTE)
    }
}

@Composable
private fun SiteCard(vm: AppViewModel, s: MedicineState) {
    val today = vm.today
    var chosen by rememberSaveable(s.medicine.id) { mutableStateOf<String?>(null) }
    val status = Sites.status(s.taken, today, s.everyDays)
    val next = Sites.suggest(s.taken, today, s.everyDays)
    Card {
        CardTitle("Injection sites", icon = Ico.BODY)
        Body("Next: ${next.label.lowercase()}")
        BodyMap(status, Site.of(chosen), next) { chosen = if (chosen == it.name) null else it.name }
        Site.of(chosen)?.let { site -> val last = status.first { it.site == site }.lastDay; Badge("${site.label}: ${last?.let { "last used ${Say.day(it, today)}" } ?: "not used yet"}") }
        Wrap(gap = 14.dp) { DotKey("Next", look.line2); DotKey("Ready", look.line1); DotKey("Resting", look.quiet, hollow = true) }
        Quiet("Left and right are your own. Turning to a new spot each time is on the label; how long to rest each one is this app's suggestion.")
    }
}

// ---- pages

@Composable
fun PlanPage(vm: AppViewModel, data: AppData, id: Long) {
    val s = vm.state(data, id) ?: return
    val today = vm.today
    val m = s.medicine
    val steps = remember(s.steps) { mutableStateListOf<PlanStep>().apply { addAll(s.steps) } }
    var note by rememberSaveable { mutableStateOf("") }
    var adding by rememberSaveable { mutableStateOf(false) }
    var mg by rememberSaveable { mutableStateOf("") }
    var from by rememberSaveable { mutableStateOf<Long?>(null) }
    var weeks by rememberSaveable { mutableIntStateOf(1) }
    val changed = steps.toList() != s.steps
    fun sort() { val list = steps.sortedBy { it.fromDay }; steps.clear(); steps.addAll(list) }

    Notice("Change this only to match what your prescriber told you.")
    Card {
        CardTitle("Steps")
        steps.forEachIndexed { i, step ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(Units.mg(step.mg), color = look.ink, style = Type.strong); Quiet("From ${Say.day(step.fromDay, today)}" + if (Schedule.doseOn(steps, today) == step.mg && step.fromDay <= today && (steps.getOrNull(i + 1)?.fromDay ?: Long.MAX_VALUE) > today) " · now" else "") }
                RoundButton(Ico.EDIT, "Change ${Units.mg(step.mg)}", size = 46.dp) { mg = Units.trim(step.mg); from = step.fromDay; steps.removeAt(i); adding = true }
                Spacer(Modifier.width(8.dp))
                RoundButton(Ico.TRASH, "Delete ${Units.mg(step.mg)}", size = 46.dp, tint = look.bad, enabled = steps.size > 1) { steps.removeAt(i) }
            }
        }
        if (!adding) SoftButton("Add a step", icon = Ico.PLUS) { mg = ""; from = null; adding = true }
        else {
            if (s.known.doses.isNotEmpty()) Choices(s.known.doses.map { it to Units.mg(it) }, Units.parse(mg)) { mg = Units.trim(it) }
            NumberBox("Dose", mg, "mg") { mg = it }
            DayField("Starting", from, today) { from = it }
            val value = Units.parse(mg)?.takeIf { it > 0 && it < 1000 }
            if (value != null && s.known.maxMg != null && value > s.known.maxMg) Notice("The highest dose on the ${s.known.brand} label is ${Units.mg(s.known.maxMg)}. Check your prescription.", warn = true)
            Pair2({ BigButton("Add", it, enabled = value != null && from != null) { steps += PlanStep(medicineId = id, fromDay = from!!, mg = value!!); sort(); adding = false } }, { SoftButton("Cancel", it) { steps.clear(); steps.addAll(s.steps); adding = false } })
        }
    }
    Card {
        CardTitle("My prescriber told me to")
        Row(verticalAlignment = Alignment.CenterVertically) { Body("Number of weeks", Modifier.weight(1f)); Counter(weeks, 1..26, "weeks") { weeks = it } }
        val current = Schedule.doseOn(steps, today)
        if (current != null) {
            SoftButton("Stay on ${Units.mg(current)} for ${Say.count(weeks, "more week")}", enabled = steps.any { it.fromDay > today }) { val new = Schedule.hold(steps, today, weeks * 7); steps.clear(); steps.addAll(new); note = "Staying on ${Units.mg(current)} longer" }
            val lower = (s.known.doses + steps.map { it.mg }).filter { it < current }.maxOrNull()
            if (lower != null) SoftButton("Go back to ${Units.mg(lower)} for ${Say.count(weeks, "week")}") {
                val day = s.next?.day ?: today
                val new = Schedule.stepBack(steps, id, day, lower, weeks * 7).sortedBy { it.fromDay }; steps.clear(); steps.addAll(new); note = "Back to ${Units.mg(lower)} for a while"
            }
        }
        SoftButton("Pause for a while", icon = Ico.PAUSE) { vm.open(Page.PausePlan(id)) }
    }
    TextBox("Why it changed (optional)", note, lines = 2) { note = it }
    BigButton("Save plan", icon = Ico.CHECK, enabled = changed && !adding) {
        val what = "Plan: " + steps.filter { it.fromDay >= today || it == steps.lastOrNull { p -> p.fromDay <= today } }.joinToString(", then ") { "${Units.mg(it.mg)} from ${Say.date(it.fromDay)}" }
        vm.run("Plan saved", undo = { vm.repo.setPlan(id, s.steps, "Plan change undone") }, after = { vm.back() }) { vm.repo.setPlan(id, steps.toList(), what, note.trim()); vm.repo.save(m.copy(planConfirmed = true)) }
    }
}

@Composable
fun SchedulePage(vm: AppViewModel, data: AppData, id: Long) {
    val s = vm.state(data, id) ?: return
    val today = vm.today
    var day by rememberSaveable { mutableStateOf(s.next?.day?.takeIf { it >= today } ?: today) }
    var every by rememberSaveable { mutableIntStateOf(s.everyDays) }
    var minute by rememberSaveable { mutableIntStateOf(s.medicine.timeMinute) }
    val gap = s.lastTaken?.let { (day - it.day) * 24 }
    Card {
        DayField("Next dose", day, today, min = today, max = today + 90) { day = it }
        TimeField("Usual time", minute) { minute = it }
        Choices((listOf(7, 1, 14) + s.known.everyDays + s.everyDays).distinct().map { it to Say.every(it) }, every) { every = it }
        if (every == 7) Body("Every ${Say.weekday(day)} after that.", color = look.quiet)
    }
    if (gap != null && every >= 7 && gap < s.known.minGapHours) Notice(
        if (s.known.setId != null) "That is close to your last dose. The ${s.known.brand} label asks for at least ${s.known.minGapHours / 24} days between two doses when you change your day." else "That is close to your last dose. Ask your pharmacist how far apart they should be.", warn = true,
    )
    if (s.next?.state == SlotState.LATE && s.next.day < day) Notice("Your dose for ${Say.day(s.next.day, today)} is not logged. Moving your day leaves it out of the plan.")
    BigButton("Save", icon = Ico.CHECK) {
        vm.run("Schedule saved", after = { vm.back() }) {
            if (day != s.next?.day || every != s.everyDays) vm.repo.reschedule(id, day, every, "${Say.every(every)}${if (every == 7) " on ${Say.weekday(day)}" else ""}, from ${Say.date(day)}")
            if (minute != s.medicine.timeMinute) vm.repo.save(s.medicine.copy(timeMinute = minute))
        }
    }
}

@Composable
fun PausePage(vm: AppViewModel, data: AppData, id: Long) {
    val s = vm.state(data, id) ?: return
    val today = vm.today
    var from by rememberSaveable { mutableStateOf(today) }
    var to by rememberSaveable { mutableStateOf<Long?>(null) }
    var told by rememberSaveable { mutableStateOf(true) }
    var note by rememberSaveable { mutableStateOf("") }
    Card {
        Body("Paused doses are not counted as missed, and reminders stay quiet.")
        SwitchRow("My prescriber told me to pause", on = told) { told = it }
        DayField("From", from, today, min = today - 60) { from = it; if ((to ?: it) < it) to = null }
        DayField("Until (optional)", to, today, min = from) { to = it }
        TextBox("Reason (optional)", note) { note = it }
    }
    if (!told) Notice("Talk with your prescriber before you stop or restart. After a few missed doses the label may have you start lower again.")
    BigButton("Pause ${s.medicine.name}", icon = Ico.PAUSE, enabled = s.activePause == null) { vm.run("Paused", after = { vm.back() }) { vm.repo.pause(id, from, to, told, note.trim()) } }
}

@Composable
fun HistoryPage(vm: AppViewModel, data: AppData, id: Long) {
    val s = vm.state(data, id) ?: return
    val a = s.adherence
    if (a.percent != null) Card { Fact("Doses taken", "${a.taken} of ${a.expected}, ${a.percent}%"); Fact("On the planned day", "${a.onTime} of ${a.taken}") }
    SoftButton("Add a past dose", icon = Ico.PLUS) { vm.sheet = Sheet.Dose(id) }
    s.logs.groupBy { Say.month(it.day) }.forEach { (month, logs) -> Group(month) { logs.forEachIndexed { i, log -> if (i > 0) Divide(); DoseRow(vm, log) } } }
    if (s.changes.isNotEmpty()) Group("Prescription changes") {
        s.changes.forEachIndexed { i, c -> if (i > 0) Divide(); LogRow(c.what, Say.fullDate(c.day) + if (c.note.isBlank()) "" else " · ${c.note}", Ico.EDIT) }
    }
}

@Composable
fun MedicinePage(vm: AppViewModel, data: AppData, id: Long) {
    val s = vm.state(data, id) ?: return
    val m = s.medicine
    val context = LocalContext.current
    var name by rememberSaveable { mutableStateOf(m.name) }
    var strength by rememberSaveable { mutableStateOf(m.mgPerMl?.let { Units.trim(it, 3) } ?: "") }
    var discard by rememberSaveable { mutableStateOf(m.discardDays?.toString() ?: "") }
    var started by rememberSaveable { mutableStateOf(m.startDay) }
    var ask by rememberSaveable { mutableStateOf(false) }
    Card {
        TextBox("Name", name) { name = it }
        DayField("First dose", started, vm.today, max = maxOf(vm.today, m.startDay)) { started = it }
        if (m.form == Form.VIAL.name) NumberBox("Strength on the vial", strength, "mg per mL") { strength = it }
        if (m.form != Form.TABLET.name) NumberBox("Throw away after opening (optional)", discard, "days") { discard = it }
        if (s.known.discardDays != null) Quiet("The ${s.known.brand} label gives ${s.known.discardDays} days for a multi-dose pen or vial. Single-use pens have no countdown, so leave this empty for those.")
        BigButton("Save", icon = Ico.CHECK, enabled = name.isNotBlank()) {
            vm.save(m.copy(name = name.trim(), startDay = started, mgPerMl = Units.parse(strength)?.takeIf { it > 0 }, discardDays = Units.parse(discard)?.toInt()?.takeIf { it in 1..365 })); vm.back()
        }
    }
    Group {
        NavRow(Ico.CHART, "Dose plan") { vm.open(Page.Plan(id)) }; Divide()
        NavRow(Ico.TODAY, "Day and time") { vm.open(Page.Schedule(id)) }; Divide()
        NavRow(Ico.PAUSE, "Pause for a while") { vm.open(Page.PausePlan(id)) }; Divide()
        s.known.labelUrl?.let { url -> NavRow(Ico.LINK, "Read the official label", "Opens DailyMed in your browser") { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }.onFailure { vm.say("No browser was found") } }; Divide() }
        NavRow(Ico.CLOSE, "I stopped taking this", "Keeps the history, ends the reminders", tint = look.bad) { ask = true }
    }
    if (ask) Ask("Stop ${m.name}?", "Reminders end and it leaves your Dose tab. Everything you logged stays. Talk with your prescriber before stopping a medicine.", "Move to past medicines", onNo = { ask = false }) {
        ask = false; vm.back(); vm.run("Moved to past medicines", undo = { vm.repo.save(m) }) { vm.repo.save(m.copy(archived = true)) }
    }
}

@Composable
fun AddMedicinePage(vm: AppViewModel) {
    val d = remember { MedicineDraft() }
    MedicinePicker(d)
    if (d.known != null) { MedicineDetails(d, vm.today); d.missing()?.let { Quiet(it) }; BigButton("Add ${d.name.ifBlank { "medicine" }}", icon = Ico.CHECK, enabled = d.missing() == null) { vm.addMedicine(d) } }
}
