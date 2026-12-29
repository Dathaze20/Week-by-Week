package io.github.dathaze20.weekbyweek.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.dathaze20.weekbyweek.core.Insights
import io.github.dathaze20.weekbyweek.core.Say
import io.github.dathaze20.weekbyweek.core.Units
import io.github.dathaze20.weekbyweek.core.Weights
import io.github.dathaze20.weekbyweek.data.AppData
import io.github.dathaze20.weekbyweek.data.ProgressPhoto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun ProgressScreen(vm: AppViewModel, data: AppData) {
    val today = vm.today
    val metric = data.settings.metric
    val states = vm.states(data)
    val days = remember(data.weights) { Weights.daily(data.weights) }

    val rated = states.filter { it.adherence.percent != null }
    Card {
        CardTitle("Keeping on track", "History", Ico.CHECK) { vm.open(Page.LogBook) }
        if (rated.isEmpty()) Body("After your first dose day, this shows how steady you have been.", color = look.quiet)
        rated.forEach { s ->
            val a = s.adherence
            if (rated.size > 1) Text(s.medicine.name, color = look.ink, style = Type.strong)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { FitText("${a.percent}%", Type.huge); Quiet("${a.taken} of ${a.expected} doses taken") }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) { FitText("${a.streak}", Type.huge); Quiet("${if (a.streak == 1) "dose" else "doses"} in a row") }
            }
            Bar(a.percent!! / 100f, says = "${a.percent} percent of doses taken")
            Quiet("${a.onTimePercent ?: 0}% on the planned day. Pauses are not counted as missed.")
        }
    }

    WeightTrend(vm, data, days)
    GoalCard(vm, data, days)

    val height = data.settings.heightCm
    Card {
        CardTitle("BMI", if (height == null) "Add height" else null) { vm.open(Page.You) }
        val last = days.lastOrNull()
        if (height != null && last != null) {
            val bmi = Units.bmi(last.kg, height)
            FitText(Units.one(bmi), Type.title); BmiScale(bmi); Quiet("Range ${Weights.bmiWord(bmi)}. BMI is a rough guide for adults. It does not measure health or body fat.")
        } else Body("Needs your height and one weigh-in.", color = look.quiet)
    }

    Card {
        CardTitle("Beyond the scale", icon = Ico.HEART)
        val m = data.measures.sortedBy { it.day }
        fun row(name: String, values: List<Pair<Long, Double>>): Pair<String, String>? = values.takeIf { it.isNotEmpty() }?.let { v ->
            val diff = v.last().second - v.first().second
            name to "${Units.trim(Units.cmToShown(v.last().second, metric), 1)} ${Units.lengthUnit(metric)}" + if (v.size > 1 && kotlin.math.abs(diff) > 0.05) ", ${if (diff < 0) "down" else "up"} ${Units.trim(Units.cmToShown(kotlin.math.abs(diff), metric), 1)}" else ""
        }
        listOfNotNull(row("Waist", m.mapNotNull { x -> x.waistCm?.let { x.day to it } }), row("Hips", m.mapNotNull { x -> x.hipsCm?.let { x.day to it } })).forEach { (a, b) -> Fact(a, b) }
        val energy = data.checkIns.filter { it.day > today - 14 }.mapNotNull { it.energy }
        if (energy.isNotEmpty()) Fact("Energy, last 2 weeks", "${Units.one(energy.average())} of 5")
        if (data.photos.isNotEmpty()) Fact("Photos", "${data.photos.size}")
        Pair2({ SoftButton("Measure", it, Ico.RULER) { vm.sheet = Sheet.Measure() } }, { SoftButton("Photos", it, Ico.CAMERA) { vm.open(Page.PhotosPage) } })
    }

    states.forEach { s ->
        val byDose = Weights.byDose(s.taken, days, today)
        if (byDose.isNotEmpty()) Card {
            CardTitle("Weight change at each dose", icon = Ico.SHOT)
            BarList(byDose.map { Triple(Units.mg(it.mg), it.changeKg, change(it.changeKg, metric)) })
            Quiet("${s.medicine.name}. Time, food and activity count too, so this does not show that one dose works better.")
        }
    }

    AppetiteCard(vm, data, states.flatMap { it.taken })

    Card {
        CardTitle("Patterns", icon = Ico.BOLT)
        val found = Insights.all(data, states.flatMap { it.taken }, today)
        found.forEach { Column { Text(it.title, color = look.ink, style = Type.strong); Body(it.text, color = look.quiet) } }
        if (found.isEmpty()) {
            Body("Check in most days for a few weeks. Patterns between your shots, sleep, appetite and side effects show up here.", color = look.quiet)
            SoftButton("Check in now", icon = Ico.FACE) { vm.sheet = Sheet.Check(today) }
        } else Quiet("From your own entries. Patterns are not proof of a cause.")
    }

    if (data.settings.bloodSugar) SugarCard(vm, data)

    states.mapNotNull { s -> s.known.trials.firstOrNull()?.let { s to it } }.forEach { (s, trial) ->
        Card {
            CardTitle("Trial range", icon = Ico.INFO)
            Body("${s.known.brand}, ${trial.name.replaceFirstChar { it.lowercase() }}. Average weight change after ${trial.weeks} weeks:")
            val start = data.settings.startKg; val last = days.lastOrNull()
            val rows = mutableListOf(Triple("Without the medicine", trial.placeboPct, "Down ${Units.one(trial.placeboPct)}%"), Triple("With ${trial.dose}", trial.medicinePct, "Down ${Units.one(trial.medicinePct)}%"))
            if (start != null && last != null) { val pct = (start - last.kg) / start * 100; rows += Triple("You so far" + (data.settings.startDay?.let { ", week ${(today - it) / 7}" } ?: ""), maxOf(0.0, pct), if (pct >= 0) "Down ${Units.one(pct)}%" else "Up ${Units.one(-pct)}%") }
            BarList(rows)
            Quiet("Averages hide a wide spread: many people lost more and many lost less. Read from the U.S. label, revised ${s.known.labelRevised}.")
        }
    }
    SoftButton("Share a summary with my doctor", icon = Ico.SHARE) { vm.open(Page.Report) }
}

@Composable
private fun WeightTrend(vm: AppViewModel, data: AppData, days: List<io.github.dathaze20.weekbyweek.core.DayWeight>) {
    val today = vm.today
    val s = data.settings
    val metric = s.metric
    var range by rememberSaveable { mutableIntStateOf(90) }
    var average by rememberSaveable { mutableStateOf(true) }
    var plan by rememberSaveable { mutableStateOf(false) }
    Card {
        CardTitle("Weight", "Log", Ico.SCALE) { vm.sheet = Sheet.Weight() }
        if (days.isEmpty()) { Body("Your first weigh-in starts the chart.", color = look.quiet); return@Card }
        FitText(Units.weight(days.last().kg, metric), Type.title)
        Choices(listOf(28 to "4 weeks", 90 to "3 months", 182 to "6 months", 0 to "All"), range) { range = it }
        val from = if (range == 0) Long.MIN_VALUE else today - range
        val shown = days.filter { it.day >= from }
        if (shown.isEmpty()) { Body("No weigh-ins in this time.", color = look.quiet); return@Card }
        val l = look
        fun points(list: List<io.github.dathaze20.weekbyweek.core.DayWeight>) = list.map { it.day.toDouble() to Units.kgToShown(it.kg, metric) }
        val goal = s.goalKg; val start = s.startKg ?: days.first().kg; val startDay = minOf(s.startDay ?: days.first().day, days.first().day)
        val lines = remember(shown, average, plan, metric, goal, s.paceKg, l) {
            buildList {
                add(Series("Weigh-ins", points(shown), l.line1, dots = true, fill = !average && !plan))
                if (average && shown.size > 2) add(Series("7 day average", points(Weights.average(days).filter { it.day >= from }), l.ink))
                if (plan && goal != null) add(Series("My plan", (0..40).map { i -> val a = shown.first().day; val b = maxOf(today, a + 7); val d = a + (b - a) * i / 40; d.toDouble() to Units.kgToShown(Weights.planned(start, startDay, goal, s.paceKg, d), metric) }, l.line2, dashed = true))
            }
        }
        val marks = vm.states(data).firstOrNull()?.let { st -> st.taken.sortedBy { it.at }.let { t -> t.filterIndexed { i, d -> i == 0 || t[i - 1].mg != d.mg } }.map { it.day.toDouble() to Units.mg(it.mg) } }.orEmpty()
        LineChart(
            lines, "Weight over time, latest ${Units.weight(days.last().kg, metric)}", xLabel = { Say.date(it.toLong()) }, yLabel = { Units.trim(it, 1) },
            reading = { x, v -> Say.day(x.toLong(), today) + ": " + v.joinToString(", ") { (se, y) -> (if (se.name == "Weigh-ins") "" else "${se.name.lowercase()} ") + "${Units.one(y)} ${Units.weightUnit(metric)}" } },
            resting = "Slide a finger along the chart to read a day.", marks = marks,
        )
        Wrap { ChoiceChip("7 day average", average) { average = !average }; if (goal != null) ChoiceChip("My plan", plan) { plan = !plan } }
        Link("All weigh-ins") { vm.open(Page.LogBook) }
    }
}

@Composable
private fun GoalCard(vm: AppViewModel, data: AppData, days: List<io.github.dathaze20.weekbyweek.core.DayWeight>) {
    val metric = data.settings.metric
    val today = vm.today
    val p = Weights.progress(data.settings, days)
    Card {
        CardTitle("Weight goal", if (p == null) null else "Edit", Ico.TARGET) { vm.open(Page.Goal) }
        if (p == null) { Body("Set a goal to see how far you have come.", color = look.quiet); SoftButton("Set a goal") { vm.open(Page.Goal) }; return@Card }
        FitText(if (p.reached) "Goal reached" else "${Units.weight(p.toGoKg, metric)} to go", Type.title)
        Bar(p.fraction.toFloat(), height = 14.dp, says = "${(p.fraction * 100).toInt()} percent of the way to your goal")
        Fact("Start", Units.weight(p.startKg, metric)); Fact("Now", "${Units.weight(p.nowKg, metric)} (${change(p.changeKg, metric).lowercase()})"); Fact("Goal", Units.weight(p.goalKg, metric))
        if (p.goalKg < p.startKg) {
            val lost = (p.startKg - p.nowKg) / p.startKg * 100
            listOf(5, 10).filter { p.startKg * (1 - it / 100.0) >= p.goalKg }.forEach { mark -> Fact("$mark% of your starting weight", if (lost >= mark) "Reached" else Units.weight(p.startKg * (1 - mark / 100.0), metric)) }
        }
        val pace = Weights.weeklyPace(days, today)
        if (pace == null) Quiet("Your pace shows after 4 weigh-ins over at least 2 weeks.")
        else {
            Fact("Your pace now", if (kotlin.math.abs(pace) < 0.05) "Holding steady" else "${change(pace, metric)} a week")
            if (!p.reached) Weights.finishDay(p.nowKg, p.goalKg, pace, today)?.let { Fact("At this pace", "around ${Say.month(it)}") }
            Quiet("A straight line guess from your last 4 weeks. Weight loss usually slows over time.")
        }
    }
}

@Composable
private fun AppetiteCard(vm: AppViewModel, data: AppData, taken: List<io.github.dathaze20.weekbyweek.data.DoseLog>) {
    val rows = data.checkIns.filter { it.appetite != null }.takeLast(60)
    Card {
        CardTitle("Appetite", "Log", Ico.FIBER) { vm.sheet = Sheet.Check(vm.today) }
        if (rows.size < 2) { Body("Log your appetite on two days to start this chart.", color = look.quiet); return@Card }
        val line = listOf(Series("Appetite", rows.map { it.day.toDouble() to it.appetite!!.toDouble() }, look.line1, dots = true))
        LineChart(line, "Appetite from 1 to 5 over time", height = 170.dp, zeroBased = true, yMax = 5.0, xLabel = { Say.date(it.toLong()) }, yLabel = { Units.trim(it, 0) },
            reading = { x, v -> "${Say.day(x.toLong(), vm.today)}: ${Units.trim(v.first().second, 0)} of 5" }, resting = "1 is hardly hungry, 5 is very hungry. Lines mark your shots.",
            marks = taken.map { it.day }.distinct().sorted().map { it.toDouble() to "" })
    }
}

@Composable
private fun SugarCard(vm: AppViewModel, data: AppData) = Card {
    CardTitle("Blood sugar", "Log", Ico.DROP) { vm.sheet = Sheet.Sugar() }
    val rows = data.bloodSugar.sortedBy { it.at }.takeLast(60)
    if (rows.isEmpty()) { Body("Your readings show up here.", color = look.quiet); return@Card }
    val byMs = rows.associateBy { it.at / 86_400_000.0 }
    LineChart(listOf(Series("Reading", rows.map { it.at / 86_400_000.0 to it.mgDl }, look.line1, dots = true)), "Blood sugar over time", height = 170.dp,
        xLabel = { x -> Say.date(x.toLong()) }, yLabel = { Units.trim(it, 0) },
        reading = { x, v -> "${byMs[x]?.let { "${Say.day(it.day, vm.today)}, ${it.moment.lowercase()}" } ?: ""}: ${Units.trim(v.first().second, 0)} mg/dL" }, resting = "Slide along the chart to read it. Ask your care team what range is right for you.")
    Link("All readings") { vm.open(Page.LogBook) }
}

@Composable
fun PhotosPage(vm: AppViewModel, data: AppData) {
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? -> uri?.let { vm.addPhoto(it) } }
    var remove by remember { mutableStateOf<ProgressPhoto?>(null) }
    Quiet("Kept inside this app only. They do not show in your gallery.")
    BigButton("Add a photo", icon = Ico.PLUS) { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    val list = data.photos.sortedBy { it.day }
    if (list.size >= 2) Card {
        CardTitle("First and latest")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { listOf(list.first(), list.last()).forEach { p -> Column(Modifier.weight(1f)) { Picture(vm, p); Quiet(Say.fullDate(p.day)) } } }
        val days = Weights.daily(data.weights)
        fun near(day: Long) = days.minByOrNull { kotlin.math.abs(it.day - day) }?.takeIf { kotlin.math.abs(it.day - day) <= 7 }
        val a = near(list.first().day); val b = near(list.last().day)
        if (a != null && b != null) Body("${change(b.kg - a.kg, data.settings.metric)} between them")
    }
    list.asReversed().chunked(2).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            row.forEach { p -> Column(Modifier.weight(1f)) { Picture(vm, p, Modifier.clickable(onClickLabel = "Delete") { remove = p }); Quiet(Say.fullDate(p.day)) } }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    }
    if (list.isNotEmpty()) Quiet("Tap a photo to delete it.")
    remove?.let { p -> Ask("Delete this photo?", "It is only stored here, so this cannot be undone.", "Delete", danger = true, onNo = { remove = null }) { remove = null; vm.run("Photo deleted") { vm.repo.deletePhoto(p) } } }
}

@Composable
private fun Picture(vm: AppViewModel, photo: ProgressPhoto, modifier: Modifier = Modifier) {
    val bitmap by produceState<android.graphics.Bitmap?>(null, photo.file) { value = withContext(Dispatchers.IO) { vm.photos.load(photo.file, 700) } }
    val shape = RoundedCornerShape(18.dp)
    bitmap?.let { Image(it.asImageBitmap(), "Progress photo, ${Say.fullDate(photo.day)}", modifier.fillMaxWidth().aspectRatio(0.75f).clip(shape), contentScale = ContentScale.Crop) }
        ?: Spacer(modifier.fillMaxWidth().aspectRatio(0.75f))
}

@Composable
fun ReportPage(vm: AppViewModel) {
    val context = LocalContext.current
    var days by rememberSaveable { mutableIntStateOf(90) }
    Card {
        Body("Your doses, sites, side effects, weight and prescription changes on a few pages.")
        Choices(listOf(30 to "30 days", 90 to "3 months", 182 to "6 months", 3650 to "Everything"), days) { days = it }
        BigButton("Share as a PDF", icon = Ico.SHARE) { vm.share("pdf", days) { context.startActivity(it) } }
        SoftButton("Share as a spreadsheet") { vm.share("csv", days) { context.startActivity(it) } }
    }
    Notice("You choose where it goes. Once you send it, it is no longer only on your phone.")
}

/** Everything that was logged, newest first, each one open for editing. */
@Composable
fun LogBookPage(vm: AppViewModel, data: AppData) {
    var kind by rememberSaveable { mutableStateOf("weight") }
    val metric = data.settings.metric
    var limit by rememberSaveable(kind) { mutableIntStateOf(60) }
    Choices(listOf("weight" to "Weight", "dose" to "Doses", "effect" to "Side effects", "check" to "Check-ins", "measure" to "Waist and hips") + (if (data.settings.bloodSugar) listOf("sugar" to "Blood sugar") else emptyList()), kind) { kind = it }
    val rows: List<@Composable () -> Unit> = when (kind) {
        "weight" -> data.weights.sortedByDescending { it.at }.map { r -> { LogRow(Units.weight(r.kg, metric), Say.day(r.day, vm.today) + if (r.externalId != null) " · Health Connect" else "", Ico.SCALE) { vm.sheet = Sheet.Weight(r) } } }
        "dose" -> data.doses.map { r -> { DoseRow(vm, r) } }
        "effect" -> data.sideEffects.map { r -> { LogRow("${r.name}, ${r.severity} of 10", "${Say.day(r.day, vm.today)}, ${Say.time(r.minute)}" + if (r.note.isBlank()) "" else " · ${r.note}", Ico.HEART) { vm.sheet = Sheet.Effect(r) } } }
        "check" -> data.checkIns.sortedByDescending { it.day }.map { r -> { LogRow(Feelings.first { it.first == r.feeling }.second, listOfNotNull(Say.day(r.day, vm.today), r.energy?.let { "energy $it" }, r.appetite?.let { "appetite $it" }, r.sleepHours?.let { "${Units.trim(it, 1)} h sleep" }, r.note.ifBlank { null }).joinToString(" · "), Ico.FACE) { vm.sheet = Sheet.Check(r.day) } } }
        "measure" -> data.measures.sortedByDescending { it.at }.map { r -> { LogRow(listOfNotNull(r.waistCm?.let { "Waist ${Units.trim(Units.cmToShown(it, metric), 1)}" }, r.hipsCm?.let { "Hips ${Units.trim(Units.cmToShown(it, metric), 1)}" }).joinToString(", ") + " ${Units.lengthUnit(metric)}", Say.day(r.day, vm.today), Ico.RULER) { vm.sheet = Sheet.Measure(r) } } }
        else -> data.bloodSugar.map { r -> { LogRow("${Units.trim(r.mgDl, 0)} mg/dL", "${r.moment} · ${Say.day(r.day, vm.today)}, ${Say.time(r.minute)}", Ico.DROP) { vm.sheet = Sheet.Sugar(r) } } }
    }
    if (rows.isEmpty()) Body("Nothing here yet.", color = look.quiet) else Group { rows.take(limit).forEachIndexed { i, row -> if (i > 0) Divide(); row() } }
    if (rows.size > limit) SoftButton("Show more") { limit += 100 }
}
