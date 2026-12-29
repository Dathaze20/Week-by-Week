package io.github.dathaze20.weekbyweek.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.dathaze20.weekbyweek.core.Form
import io.github.dathaze20.weekbyweek.core.Medicines
import io.github.dathaze20.weekbyweek.core.Say
import io.github.dathaze20.weekbyweek.core.Units
import io.github.dathaze20.weekbyweek.data.Photos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.sin

const val NOT_ADVICE = "Week by Week keeps a log and reminds you. It does not give medical advice and never tells you to change a dose. Your prescriber decides that."

@Composable
fun Avatar(value: String?, name: String, photos: Photos, size: Dp) {
    val picture by produceState<android.graphics.Bitmap?>(null, value) {
        this.value = value?.takeIf { it.startsWith("photo:") }?.let { withContext(Dispatchers.IO) { photos.load(it.removePrefix("photo:"), 512) } }
    }
    Box(Modifier.size(size).clip(CircleShape).background(look.brandSoft), Alignment.Center) {
        val p = picture
        if (p != null) Image(p.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else {
            val fixed = with(androidx.compose.ui.platform.LocalDensity.current) { (size * 0.48f).toSp() }
            Text(value?.takeIf { it.startsWith("emoji:") }?.removePrefix("emoji:") ?: name.trim().take(1).uppercase().ifEmpty { "🙂" }, color = look.ink, style = TextStyle(fontSize = fixed, lineHeight = fixed * 1.2f))
        }
    }
}

val Faces = listOf("🌿", "🌻", "🌊", "⭐", "🦋", "🐢", "🦊", "🐻", "🍀", "☀️", "🌙", "❤️")

@Composable
fun FacePicker(value: String?, onFace: (String?) -> Unit, onPhoto: (Uri) -> Unit) {
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(onPhoto) }
    Wrap(gap = 10.dp) {
        Faces.forEach { face ->
            val on = value == "emoji:$face"
            Box(Modifier.size(50.dp).clip(CircleShape).background(look.soft).border(if (on) 3.dp else 0.dp, if (on) look.brand else look.soft, CircleShape).selectable(on, role = Role.RadioButton) { onFace(if (on) null else face) }, Alignment.Center) { Text(face, fontSize = 22.sp) }
        }
    }
    SoftButton("Choose a photo", icon = Ico.CAMERA) { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
}

@Composable
fun Setup(vm: AppViewModel) {
    val d = vm.draft
    val scope = rememberCoroutineScope()
    var file by remember { mutableStateOf<Uri?>(null) }
    val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { file = it }
    file?.let { RestoreDialog(vm, it) { file = null } }
    BackHandler(d.step > 0) { d.step-- }
    val last = 5
    val metric = d.metric

    Column(Modifier.fillMaxSize().background(look.page).systemBarsPadding().imePadding()) {
        if (d.step > 0) Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundButton(Ico.BACK, "Back") { d.step-- }; Spacer(Modifier.width(14.dp))
            Bar(d.step / last.toFloat(), Modifier.weight(1f), says = "Step ${d.step} of $last"); Spacer(Modifier.width(14.dp))
            Quiet("${d.step} of $last")
        }
        key(d.step) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                @Composable fun head(title: String, note: String) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { Text(title, Modifier.semantics { heading() }, look.ink, style = Type.title); Body(note, color = look.quiet) }
                when (d.step) {
                    0 -> {
                        Box(Modifier.fillMaxWidth().padding(top = if (bigText) 8.dp else 36.dp), Alignment.Center) { SevenDots(if (bigText) 88.dp else 150.dp) }
                        Text("Week by Week", Modifier.fillMaxWidth().semantics { heading() }, look.ink, style = Type.huge, textAlign = TextAlign.Center)
                        Text("Your shots, your weight and how you feel, all in one place.", Modifier.fillMaxWidth(), look.quiet, style = Type.body, textAlign = TextAlign.Center)
                        Card {
                            Point(Ico.LOCK, "Private", "No account. Your log stays on this phone.")
                            Point(Ico.CHECK, "Everything included", "No ads and nothing to buy.")
                            Point(Ico.SHIELD, "You are in charge", "Every entry can be changed, deleted and backed up.")
                        }
                        Quiet(NOT_ADVICE)
                    }
                    1 -> {
                        head("Who is this for?", "A name and a picture. Both are optional.")
                        Box(Modifier.fillMaxWidth(), Alignment.Center) { Avatar(d.avatar, d.name, vm.photos, 104.dp) }
                        TextBox("First name", d.name) { d.name = it }
                        FacePicker(d.avatar, { d.avatar = it?.let { f -> "emoji:$f" } }) { uri -> scope.launch { runCatching { withContext(Dispatchers.IO) { vm.photos.import(uri, 512) } }.onSuccess { d.avatar = "photo:$it" }.onFailure { vm.say("That photo could not be opened") } } }
                    }
                    2 -> {
                        head("Your numbers", "These draw your progress. Leave any of them empty and add them later.")
                        Choices(listOf(false to "Pounds and inches", true to "Kilograms and cm"), d.metric) {
                            if (it != d.metric) { // Keep what was typed, in the new units.
                                val h = d.heightCm(); val s = d.startKg(); val g = d.goalKg(); d.metric = it
                                h?.let { cm -> d.cm = Units.trim(cm, 0); Units.feetInches(cm).let { (f, i) -> d.feet = "$f"; d.inches = Units.trim(i, 1) } }
                                s?.let { kg -> d.start = Units.one(Units.kgToShown(kg, it)) }; g?.let { kg -> d.goal = Units.one(Units.kgToShown(kg, it)) }
                            }
                        }
                        HeightBoxes(metric, d.feet, d.inches, d.cm, { d.feet = it }, { d.inches = it }, { d.cm = it })
                        NumberBox("Starting weight", d.start, Units.weightUnit(metric), error = weightError(d.start, metric)) { d.start = it }
                        NumberBox("Goal weight", d.goal, Units.weightUnit(metric), error = weightError(d.goal, metric)) { d.goal = it }
                        Quiet("Your starting weight is what you weighed when you began, or what you weigh today.")
                    }
                    3 -> {
                        head("Your medicine", "Copy this from your prescription label.")
                        MedicinePicker(d.medicine)
                        Link("I do not have it yet, skip this") { d.addMedicine = false; d.step = 5 }
                    }
                    4 -> {
                        head("Dose and day", "Nothing is logged for you. A shot counts only when you log it.")
                        MedicineDetails(d.medicine, vm.today)
                    }
                    5 -> {
                        head("Reminders", "A nudge on dose day, and one more a few hours later if it is not logged.")
                        if (d.addMedicine) Card { Fact(d.medicine.name, d.medicine.dose?.let(Units::mg) ?: ""); Fact("Next dose", d.medicine.nextDay?.let { Say.day(it, vm.today) } ?: ""); Fact("Reminder", Say.time(d.medicine.minute)) }
                        Card { SwitchRow("Remind me", "Your phone will ask for permission next. The medicine name stays hidden on the lock screen.", d.reminders) { d.reminders = it } }
                        Notice(NOT_ADVICE)
                    }
                }
            }
        }
        Column(Modifier.padding(horizontal = 22.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.finishSetup() }
            when (d.step) {
                0 -> { BigButton("Get started") { d.step = 1 }; Box(Modifier.fillMaxWidth(), Alignment.Center) { Link("I have a backup to restore") { openBackup.launch(arrayOf("*/*")) } } }
                2 -> {
                    val badHeight = d.heightCm() == null && (if (metric) d.cm else d.feet).isNotBlank()
                    BigButton("Next", enabled = !badHeight && weightError(d.start, metric) == null && weightError(d.goal, metric) == null) { d.step = 3 }
                }
                3 -> BigButton("Next", enabled = d.medicine.known != null && d.medicine.name.isNotBlank()) { d.addMedicine = true; d.step = 4 }
                4 -> { val missing = d.medicine.missing(); if (missing != null) Quiet(missing); BigButton("Next", enabled = missing == null) { d.step = 5 } }
                5 -> BigButton("Start", icon = Ico.CHECK) {
                    if (d.reminders && android.os.Build.VERSION.SDK_INT >= 33) askNotify.launch(android.Manifest.permission.POST_NOTIFICATIONS) else vm.finishSetup()
                }
                else -> BigButton("Next") { d.step++ }
            }
        }
    }
}

@Composable
private fun Point(icon: Ico, title: String, text: String) = Row(verticalAlignment = Alignment.CenterVertically) {
    Pic(icon, tint = look.brand, size = 26.dp); Spacer(Modifier.width(14.dp)); Column { Text(title, color = look.ink, style = Type.strong); Quiet(text) }
}

/** The app's mark: seven days in a ring, one of them yours. */
@Composable
fun SevenDots(size: Dp) {
    val l = look
    Canvas(Modifier.size(size)) {
        val r = this.size.minDimension * 0.38f
        repeat(7) { i ->
            val a = Math.toRadians(-90.0 + i * 360.0 / 7)
            drawCircle(if (i == 0) l.line2 else l.brand.copy(alpha = 0.35f + 0.1f * i), this.size.minDimension * if (i == 0) 0.105f else 0.08f, center + Offset((cos(a) * r).toFloat(), (sin(a) * r).toFloat()))
        }
    }
}

@Composable
fun HeightBoxes(metric: Boolean, feet: String, inches: String, cm: String, onFeet: (String) -> Unit, onInches: (String) -> Unit, onCm: (String) -> Unit) {
    val bad = readHeight(metric, feet, inches, cm) == null && (if (metric) cm else feet).isNotBlank()
    val error = if (bad) "Check your height" else null
    if (metric) NumberBox("Height", cm, "cm", error = error, onChange = onCm)
    else Pair2({ NumberBox("Height, feet", feet, "ft", it, error, onFeet) }, { NumberBox("and inches", inches, "in", it, onChange = onInches) })
}

@Composable
fun MedicinePicker(d: MedicineDraft) {
    val groups = listOf(
        "Weekly shots" to Medicines.all.filter { it.everyDays == 7 && it.maxMg != null }, "Daily shots" to Medicines.all.filter { it.everyDays == 1 && Form.TABLET !in it.forms },
        "Tablets" to Medicines.all.filter { Form.TABLET in it.forms }, "Compounded, or not listed" to Medicines.all.filter { it.maxMg == null } + Medicines.other,
    )
    groups.forEach { (title, list) ->
        Text(title, color = look.quiet, style = Type.strong)
        Choices(list.map { it to it.brand }, d.known) { d.choose(it) }
    }
    if (d.known?.key == "other") TextBox("Name of your medicine", d.name) { d.name = it }
}

@Composable
fun MedicineDetails(d: MedicineDraft, today: Long) {
    val k = d.known ?: return
    if (k.forms.size > 1) { Text("How it comes", color = look.ink, style = Type.strong); Choices(k.forms.map { it to it.label }, d.form) { d.form = it } }
    Text("Dose you take now", color = look.ink, style = Type.strong)
    if (k.doses.isNotEmpty()) Choices(k.doses.map { it to Units.mg(it) }, d.dose) { d.mg = Units.trim(it) }
    NumberBox(if (k.doses.isEmpty()) "Dose" else "Or type it", d.mg, "mg") { d.mg = it }
    if (k.maxMg != null && (d.dose ?: 0.0) > k.maxMg) Notice("The highest dose on the ${k.brand} label is ${Units.mg(k.maxMg)}. Check your prescription.", warn = true)
    if (d.form == Form.VIAL) { NumberBox("Strength on the vial (optional)", d.mgPerMl, "mg per mL") { d.mgPerMl = it }; Quiet("Lets the app show units on the syringe next to your dose.") }
    Text("How often", color = look.ink, style = Type.strong)
    Choices((listOf(7, 1, 14) + k.everyDays).distinct().map { it to Say.every(it) }, d.every) { d.every = it }
    DayField("Next dose", d.nextDay, today, min = today - 13, max = today + 60) { d.nextDay = it }
    TimeField("Usual time", d.minute) { d.minute = it }
    DayField("When you first started it (optional)", d.startDay, today, max = today) { d.startDay = it }
    d.dateDoubt()?.let { Notice(it, warn = true) }
    val label = d.dose?.let { dose -> k.steps.indexOfFirst { it.mg == dose }.takeIf { it >= 0 && it < k.steps.lastIndex } }
    if (label != null) {
        Text("What comes after this dose?", color = look.ink, style = Type.strong)
        Choices(listOf(false to "Stay on this dose for now", true to "Use the label's usual steps"), d.labelSteps) { d.labelSteps = it }
        if (d.labelSteps) { d.plan(today).forEach { Fact(Units.mg(it.mg), "from ${Say.day(it.fromDay, today)}") }; Notice("Pick this only if it matches what your prescriber told you. You can change any step later.") }
    }
    NumberBox("Doses you have at home (optional)", d.onHand, "doses") { d.onHand = it }
}
