package io.github.dathaze20.weekbyweek.ui

import android.app.KeyguardManager
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.health.connect.client.PermissionController
import io.github.dathaze20.weekbyweek.BuildConfig
import io.github.dathaze20.weekbyweek.MainActivity
import io.github.dathaze20.weekbyweek.core.Medicines
import io.github.dathaze20.weekbyweek.core.Say
import io.github.dathaze20.weekbyweek.core.Units
import io.github.dathaze20.weekbyweek.data.AppData
import io.github.dathaze20.weekbyweek.data.AppSettings
import io.github.dathaze20.weekbyweek.data.HealthSync
import io.github.dathaze20.weekbyweek.data.Intake
import io.github.dathaze20.weekbyweek.notify.Alarms
import io.github.dathaze20.weekbyweek.update.UpdateState
import io.github.dathaze20.weekbyweek.widget.DoseWidget

@Composable
fun SettingsPage(vm: AppViewModel, data: AppData) {
    val context = LocalContext.current
    val s = data.settings
    UpdateCard(vm)
    Card(onClick = { vm.open(Page.You) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(s.avatar, s.name, vm.photos, 60.dp); Spacer(Modifier.width(14.dp))
            androidx.compose.foundation.layout.Column(Modifier.weight(1f)) { Text(s.name.ifBlank { "Add your name" }, color = look.ink, style = Type.heading); Quiet("Name, picture and height") }
            Pic(Ico.NEXT, tint = look.quiet, size = 20.dp)
        }
    }
    Group("Medicines") {
        data.activeMedicines.forEach { m -> NavRow(Ico.SHOT, m.name, vm.state(data, m.id)?.currentMg?.let(Units::mg)) { vm.open(Page.EditMedicine(m.id)) }; Divide() }
        NavRow(Ico.PLUS, "Add medicine") { vm.open(Page.AddMedicine) }
        data.medicines.filter { it.archived }.forEach { m -> Divide(); NavRow(Ico.UNDO, m.name, "Past medicine. Tap to start again") { vm.run("${m.name} is back", undo = { vm.repo.save(m) }) { vm.repo.save(m.copy(archived = false)) } } }
    }
    Group("Goals") {
        NavRow(Ico.TARGET, "Weight goal and pace", s.goalKg?.let { Units.weight(it, s.metric) } ?: "Not set") { vm.open(Page.Goal) }; Divide()
        NavRow(Ico.WATER, "Daily targets") { vm.open(Page.Targets) }; Divide()
        NavRow(Ico.RULER, "Units", if (s.metric) "Kilograms and cm" else "Pounds and inches") { vm.open(Page.UnitsPage) }
    }
    Group("Reminders and home screen") {
        NavRow(Ico.BELL, "Reminders", if (!Alarms.mayNotify(context)) "Blocked by your phone. Tap to fix" else if (s.doseReminders) "On" else "Dose reminders are off") { vm.open(Page.Reminders) }; Divide()
        NavRow(Ico.GRID, "Add the widget", "Your next dose on the home screen") { if (!DoseWidget.offer(context)) vm.say("Touch and hold your home screen, tap Widgets, then find Week by Week") }; Divide()
        NavRow(Ico.TODAY, "Today screen", "Choose what shows") { vm.open(Page.Tiles) }; Divide()
        NavRow(Ico.HEART, "Health Connect", if (s.healthConnect) "On" else "Off") { vm.open(Page.Health) }
    }
    Group("Your data") {
        NavRow(Ico.SAVE, "Back up and restore", s.lastBackupAt?.let { "Last backup ${Say.atMs(it, vm.now.zone)}" } ?: "Not backed up yet") { vm.open(Page.BackupPage) }; Divide()
        NavRow(Ico.SHARE, "Summary for my doctor") { vm.open(Page.Report) }; Divide()
        NavRow(Ico.LOCK, "Privacy and lock", if (s.appLock) "Lock is on" else "Lock is off") { vm.open(Page.Privacy) }
    }
    Group("Look and feel") {
        androidx.compose.foundation.layout.Column(Modifier.padded()) {
            Choices(listOf("system" to "Same as phone", "light" to "Light", "dark" to "Dark"), s.lookMode) { mode -> vm.settings { it.copy(lookMode = mode) } }
            SwitchRow("Vibrate on taps", on = s.haptics) { on -> vm.settings { it.copy(haptics = on) } }
        }
    }
    Group("Help") {
        NavRow(Ico.SHIELD, "Safety information") { vm.open(Page.Safety) }; Divide()
        NavRow(Ico.HELP, "Show the quick tour again") { vm.settings { it.copy(tourDone = false) }; vm.pages.clear(); vm.tab = Tab.TODAY }; Divide()
        NavRow(Ico.INFO, "About and help", "Version ${BuildConfig.VERSION_NAME}") { vm.open(Page.About) }
    }
}

private fun Modifier.padded() = padding(16.dp)

@Composable
fun UpdateCard(vm: AppViewModel) = Card {
    val u = vm.update
    CardTitle("App update", icon = Ico.DOWN)
    when (u) {
        is UpdateState.Available -> { Body("Version ${u.update.versionName} is ready."); BigButton("Download and install") { vm.install(u) } }
        is UpdateState.Downloading -> { Body("Downloading, ${u.percent}%"); Bar(u.percent / 100f, says = "Downloading") }
        is UpdateState.NeedsInstallPermission -> { Body("Your phone needs your OK to install updates from this app. Turn it on, come back, and tap again."); BigButton("Open that setting") { vm.allowInstalls() }; SoftButton("Try again") { vm.checkForUpdate(false) } }
        is UpdateState.ReadyToInstall -> Body("Your phone will ask you to confirm. Your log stays where it is.")
        is UpdateState.Failed -> { Body(u.message); SoftButton("Try again") { vm.checkForUpdate(false) } }
        UpdateState.Checking -> Body("Checking...", color = look.quiet)
        else -> { Body(if (u is UpdateState.UpToDate) "You have the newest version, ${BuildConfig.VERSION_NAME}." else "Version ${BuildConfig.VERSION_NAME}", color = look.quiet); SoftButton("Check for updates") { vm.checkForUpdate(false) } }
    }
}

@Composable
fun YouPage(vm: AppViewModel, data: AppData) {
    val s = data.settings
    var name by rememberSaveable { mutableStateOf(s.name) }
    val fi = s.heightCm?.let(Units::feetInches)
    val feet0 = fi?.first?.toString() ?: ""; val in0 = fi?.second?.let { Units.trim(it, 1) } ?: ""; val cm0 = s.heightCm?.let { Units.trim(it, 0) } ?: ""
    var feet by rememberSaveable { mutableStateOf(feet0) }
    var inches by rememberSaveable { mutableStateOf(in0) }
    var cm by rememberSaveable { mutableStateOf(cm0) }
    val typed = if (s.metric) cm else feet
    // Leave the stored height alone unless it was really changed.
    val height = if (feet == feet0 && inches == in0 && cm == cm0) s.heightCm else readHeight(s.metric, feet, inches, cm)
    Box(Modifier.fillMaxWidth(), Alignment.Center) { Avatar(s.avatar, name, vm.photos, 104.dp) }
    Card { FacePicker(s.avatar, { vm.setAvatar(it) }) { vm.setAvatar(it) } }
    Card {
        TextBox("First name", name) { name = it }
        HeightBoxes(s.metric, feet, inches, cm, { feet = it }, { inches = it }, { cm = it })
        BigButton("Save", icon = Ico.CHECK, enabled = typed.isBlank() || height != null) { vm.run("Saved", after = { vm.back() }) { vm.repo.settings { it.copy(name = name.trim(), heightCm = if (typed.isBlank()) null else height) } } }
    }
}

@Composable
fun GoalPage(vm: AppViewModel, data: AppData) {
    val s = data.settings
    val metric = s.metric
    fun shown(kg: Double?) = kg?.let { Units.one(Units.kgToShown(it, metric)) } ?: ""
    val start0 = shown(s.startKg); val goal0 = shown(s.goalKg)
    var start by rememberSaveable { mutableStateOf(start0) }
    var goal by rememberSaveable { mutableStateOf(goal0) }
    var day by rememberSaveable { mutableStateOf(s.startDay) }
    var pace by rememberSaveable { mutableStateOf(s.paceKg) }
    Card {
        NumberBox("Starting weight", start, Units.weightUnit(metric), error = weightError(start, metric)) { start = it }
        DayField("Weighed on", day, vm.today, max = vm.today) { day = it }
        NumberBox("Goal weight", goal, Units.weightUnit(metric), error = weightError(goal, metric)) { goal = it }
    }
    Card {
        CardTitle("Target pace")
        Choices(listOf(0.25, 0.45, 0.7).zip(if (metric) listOf("0.25 kg a week", "0.45 kg a week", "0.7 kg a week") else listOf("About ½ lb a week", "About 1 lb a week", "About 1½ lb a week")), pace) { pace = it }
        Quiet("Only draws the \"My plan\" line on your chart. Ask your prescriber what pace is right for you. If you lose weight much faster than you planned, tell them.")
    }
    BigButton("Save", icon = Ico.CHECK, enabled = weightError(start, metric) == null && weightError(goal, metric) == null) {
        vm.run("Saved", after = { vm.back() }) { vm.repo.settings { it.copy(startKg = if (start == start0) s.startKg else readWeight(start, metric), goalKg = if (goal == goal0) s.goalKg else readWeight(goal, metric), startDay = day, paceKg = pace) } }
    }
}

@Composable
fun TargetsPage(vm: AppViewModel, data: AppData) {
    val s = data.settings
    val ml = s.waterMl
    fun shown(kind: Intake) = kind.target(s)?.let { Units.trim(if (kind == Intake.WATER) Units.mlToShown(it, ml) else it, 0) } ?: ""
    val before = Intake.entries.associateWith { shown(it) }
    val typed = Intake.entries.associateWith { rememberSaveable(it.name) { mutableStateOf(before[it]!!) } }
    Notice("Calories and protein are yours to fill in. Use the numbers your doctor or dietitian gave you.")
    Card { listOf(Intake.CALORIES, Intake.PROTEIN).forEach { k -> NumberBox(k.label, typed[k]!!.value, "${k.unit(ml)} a day") { typed[k]!!.value = it } } }
    Card {
        Quiet("These start at common numbers for adults. Change them to fit you, or empty a box to turn its target off.")
        listOf(Intake.WATER, Intake.FIBER, Intake.STEPS, Intake.EXERCISE).forEach { k -> NumberBox(k.label, typed[k]!!.value, "${k.unit(ml)} a day") { typed[k]!!.value = it } }
        Link("Use the starting numbers") { val fresh = AppSettings(); listOf(Intake.WATER, Intake.FIBER, Intake.STEPS, Intake.EXERCISE).forEach { k -> typed[k]!!.value = Units.trim(k.target(fresh)!!.let { v -> if (k == Intake.WATER) Units.mlToShown(v, ml) else v }, 0) } }
        Quiet("Fiber: 28 g is the U.S. Daily Value. Exercise: 30 minutes, 5 days a week, is the usual advice for adults. If you were told to limit fluids, follow that.")
    }
    val bad = typed.values.any { it.value.isNotBlank() && (Units.parse(it.value) ?: 0.0) <= 0 }
    BigButton("Save", icon = Ico.CHECK, enabled = !bad) {
        vm.run("Saved", after = { vm.back() }) {
            vm.repo.settings { old -> Intake.entries.fold(old) { acc, k -> val t = typed[k]!!.value; if (t == before[k]) acc else k.withTarget(acc, Units.parse(t)?.let { v -> if (k == Intake.WATER) Units.shownToMl(v, ml) else v }) } }
        }
    }
}

@Composable
fun UnitsPageBody(vm: AppViewModel, data: AppData) = Card {
    val s = data.settings
    Text("Weight and height", color = look.ink, style = Type.strong)
    Choices(listOf(false to "Pounds and inches", true to "Kilograms and cm"), s.metric) { m -> vm.settings { it.copy(metric = m) } }
    Text("Water", color = look.ink, style = Type.strong)
    Choices(listOf(false to "Fluid ounces", true to "Milliliters"), s.waterMl) { m -> vm.settings { it.copy(waterMl = m) } }
    Quiet("Switching only changes how numbers are shown. What you logged stays exact.")
}

@Composable
fun TilesPage(vm: AppViewModel, data: AppData) = Card {
    val hidden = data.settings.hiddenTiles
    Intake.entries.forEach { k -> SwitchRow(k.label, on = k.tile !in hidden) { on -> vm.settings { it.copy(hiddenTiles = if (on) it.hiddenTiles - k.tile else it.hiddenTiles + k.tile) } } }
    SwitchRow("Blood sugar", "Adds a log and a chart", data.settings.bloodSugar) { on -> vm.settings { it.copy(bloodSugar = on) } }
}

@Composable
fun RemindersPage(vm: AppViewModel, data: AppData) {
    val context = LocalContext.current
    val s = data.settings
    var checks by remember { mutableStateOf(0) }
    LaunchedEffect(vm.now) { checks++ }
    val allowed = remember(checks) { Alarms.mayNotify(context) }
    val exact = remember(checks) { Alarms.mayBeExact(context) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        checks++
        if (!ok) context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
    }
    if (!allowed) Card(color = look.warnSoft) {
        CardTitle("Your phone is blocking reminders", icon = Ico.WARN)
        BigButton("Allow notifications") { if (android.os.Build.VERSION.SDK_INT >= 33) ask.launch(android.Manifest.permission.POST_NOTIFICATIONS) else context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)) }
    }
    if (!exact) Notice("Your phone may ring reminders late.", warn = true, action = "Allow on time reminders") { Alarms.exactSettings(context)?.let(context::startActivity) }
    Card {
        SwitchRow("Dose reminders", "On your dose day, at your usual time", s.doseReminders) { on -> vm.settings { it.copy(doseReminders = on) } }
        SwitchRow("Remind me again", "3 hours later, and the next morning for weekly shots, only if it is not logged", s.followUpReminder, s.doseReminders) { on -> vm.settings { it.copy(followUpReminder = on) } }
        SwitchRow("Running low", "${s.supplyWarnDays} days and 3 days before you run out", s.supplyReminder) { on -> vm.settings { it.copy(supplyReminder = on) } }
        if (s.supplyReminder) Row(verticalAlignment = Alignment.CenterVertically) { Quiet("Days ahead", Modifier.weight(1f)); Counter(s.supplyWarnDays, 4..30, "days") { n -> vm.settings { it.copy(supplyWarnDays = n) } } }
        SwitchRow("Open pen expiring", "The day before and the last day", s.penReminder) { on -> vm.settings { it.copy(penReminder = on) } }
        SwitchRow("Weekly weigh-in", "At 8 in the morning", s.weighInReminder) { on -> vm.settings { it.copy(weighInReminder = on) } }
        if (s.weighInReminder) Choices((1..7).map { it to java.time.DayOfWeek.of(it).getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.US) }, s.weighInWeekday) { d -> vm.settings { it.copy(weighInWeekday = d) } }
        SwitchRow("Daily check-in", "Asks how you feel", s.checkInReminder) { on -> vm.settings { it.copy(checkInReminder = on) } }
        if (s.checkInReminder) TimeField("Check-in time", s.checkInMinute) { m -> vm.settings { it.copy(checkInMinute = m) } }
    }
    data.activeMedicines.forEach { m -> Card { TimeField("${m.name} time", m.timeMinute) { t -> vm.save(m.copy(timeMinute = t)) } } }
    Card { SwitchRow("Hide the medicine name", "In reminders and on the widget", s.hideMedicineName) { on -> vm.settings { it.copy(hideMedicineName = on) } } }
    SoftButton("Send a test reminder", icon = Ico.BELL) { vm.say(if (vm.testReminder()) "Sent. Look at the top of your screen" else "Your phone is blocking reminders") }
    Notice("On Samsung phones: if reminders stop, open Settings, Battery, Background usage limits, and add this app to \"Never sleeping apps\".")
}

@Composable
fun HealthPage(vm: AppViewModel, data: AppData) {
    val context = LocalContext.current
    val on = data.settings.healthConnect
    val ask = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { granted ->
        if (granted.any { it in HealthSync.permissions }) vm.run("Health Connect is on") { vm.repo.settings { it.copy(healthConnect = true) }; vm.syncHealth(false) } else vm.say("Nothing was allowed, so it stays off")
    }
    val ready = remember { runCatching { HealthSync.available(context) }.getOrDefault(false) }
    Card {
        Body("Brings in weight, steps, water, food and exercise that other apps put in Health Connect, for the last 30 days.")
        Quiet("The app only reads. It never writes anything there, and nothing it reads leaves your phone.")
        if (!ready) Notice("Health Connect is not set up on this phone. It is built into Android 14 and newer; on older phones, install it from Google Play.")
        else if (!on) BigButton("Connect") { ask.launch(HealthSync.permissions) }
        else { SoftButton("Update now") { vm.syncHealth(false) }; SoftButton("Choose what to share") { ask.launch(HealthSync.permissions) }; Link("Turn off", color = look.bad) { vm.settings { it.copy(healthConnect = false) } } }
    }
    if (on) Quiet("Turning it off keeps what was already brought in.")
}

@Composable
fun BackupPageBody(vm: AppViewModel, data: AppData) {
    var protect by rememberSaveable { mutableStateOf(true) }
    var password by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var picked by remember { mutableStateOf<Uri?>(null) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { it?.let { uri -> vm.backUp(uri, password.takeIf { protect }) } }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { picked = it }
    Card {
        CardTitle("Make a backup", icon = Ico.SAVE)
        Body("One file with everything: doses, weight, photos and settings. Save it to your Downloads or to Google Drive.")
        SwitchRow("Lock it with a password", "Without one, anyone who gets the file can read it", protect) { protect = it }
        if (protect) {
            PasswordBox("Password", password) { password = it }
            PasswordBox("Type it again", again, if (again.isNotEmpty() && again != password) "These do not match" else null) { again = it }
            Notice("Write the password down. Nobody can open the backup without it, not even us.", warn = true)
        }
        BigButton("Save a backup", enabled = !protect || (password.length >= 6 && password == again)) { save.launch("week-by-week-${java.time.LocalDate.ofEpochDay(vm.today)}.wbw") }
        if (protect && password.isNotEmpty() && password.length < 6) Quiet("Use at least 6 characters.")
    }
    Card {
        CardTitle("Restore", icon = Ico.UNDO)
        Body("Replaces what is in the app now with what is in the file. The app keeps a safety copy first.")
        SoftButton("Choose a backup file") { open.launch(arrayOf("*/*")) }
        if (vm.canUndoRestore) Link("Undo the last restore") { vm.undoRestore() }
    }
    Notice("Updating the app keeps your log. Removing the app erases it, so make a backup first.")
    picked?.let { RestoreDialog(vm, it) { picked = null } }
}

@Composable
fun PasswordBox(label: String, value: String, error: String? = null, onChange: (String) -> Unit) = androidx.compose.material3.OutlinedTextField(
    value, onChange, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true, isError = error != null, supportingText = error?.let { { Text(it) } },
    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(), shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Password),
)

@Composable
fun RestoreDialog(vm: AppViewModel, uri: Uri, close: () -> Unit) {
    val locked by produceState<Boolean?>(null, uri) { value = vm.needsPassword(uri) }
    var password by remember { mutableStateOf("") }
    if (locked == null) return
    androidx.compose.material3.AlertDialog(
        onDismissRequest = close, containerColor = look.card, title = { Text("Restore this backup?", style = Type.heading) },
        text = {
            androidx.compose.foundation.layout.Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
                Body("Everything in the app now is replaced. If the file has a problem, nothing changes.")
                if (locked == true) PasswordBox("Password", password) { password = it }
            }
        },
        confirmButton = { androidx.compose.material3.TextButton({ vm.restore(uri, password.takeIf { locked == true }); close() }, enabled = locked == false || password.isNotEmpty()) { Text("Restore", style = Type.strong) } },
        dismissButton = { androidx.compose.material3.TextButton(close) { Text("Cancel", style = Type.strong) } },
    )
}

@Composable
fun PrivacyPage(vm: AppViewModel, data: AppData) {
    val context = LocalContext.current
    var erase by remember { mutableStateOf(false) }
    Card {
        CardTitle("Lock", icon = Ico.LOCK)
        SwitchRow("Ask for my fingerprint or PIN", "When the app opens. It also hides the app in the recent apps view and blocks screenshots.", data.settings.appLock) { on ->
            val secure = context.getSystemService(KeyguardManager::class.java).isDeviceSecure
            when {
                on && !secure -> vm.say("Set a screen lock on your phone first")
                // Turning it on or off both need the person to prove it is them.
                else -> (context as? MainActivity)?.prove("Confirm it is you") { vm.settings { it.copy(appLock = on) } }
            }
        }
    }
    Card {
        CardTitle("Where your data is", icon = Ico.SHIELD)
        Body("Everything you log stays in this app on this phone. There is no account, no ads and no tracking.")
        Body("The app goes online for one thing: asking GitHub if there is a newer version, and downloading it. Nothing you logged is sent.")
        Body("If you turn on Health Connect, the app reads weight, steps, water, food and exercise to fill in your charts. It does not share them.")
        Body("Data leaves the phone only when you save a backup or share a summary yourself.")
    }
    SoftButton("Back up first", icon = Ico.SAVE) { vm.open(Page.BackupPage) }
    Box(Modifier.fillMaxWidth(), Alignment.Center) { Link("Erase everything", color = look.bad) { erase = true } }
    if (erase) Ask("Erase everything?", "All doses, weight, photos and settings on this phone are deleted. This cannot be undone.", "Erase it all", danger = true, onNo = { erase = false }) { erase = false; vm.eraseAll() }
}

@Composable
fun AboutPage(vm: AppViewModel) {
    val context = LocalContext.current
    fun go(url: String) = runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }.onFailure { vm.say("No browser was found") }
    Card { Box(Modifier.fillMaxWidth(), Alignment.Center) { SevenDots(96.dp) }; Fact("Version", BuildConfig.VERSION_NAME); Body(NOT_ADVICE) }
    Group("Questions") {
        androidx.compose.foundation.layout.Column(Modifier.padded(), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(14.dp)) {
            listOf(
                "I logged something wrong" to "Open Progress, History, tap the entry, then change or delete it. A deleted entry can be brought back with Undo.",
                "My shot day changed" to "On Dose, tap Change day.", "My prescriber changed my dose" to "On Dose, next to Dose plan, tap Edit.",
                "I got a new phone" to "Make a backup on the old phone, move the file, and choose \"I have a backup to restore\" on the new one.",
            ).forEach { (q, a) -> androidx.compose.foundation.layout.Column { Text(q, color = look.ink, style = Type.strong); Body(a, color = look.quiet) } }
        }
    }
    Group {
        NavRow(Ico.HELP, "Report a problem", "Opens a public page on GitHub. Do not write health details there") { go("https://github.com/Dathaze20/Week-by-Week/issues/new") }; Divide()
        NavRow(Ico.LINK, "Source code", "Free and open, MIT license") { go("https://github.com/Dathaze20/Week-by-Week") }
    }
    Quiet("Week by Week is not connected to or approved by any medicine maker. Medicine names belong to their owners.")
}

@Composable
fun SafetyPage(vm: AppViewModel, data: AppData) {
    val context = LocalContext.current
    val mine = data.activeMedicines.map { Medicines.find(it.known) }.distinct()
    Card(color = look.warnSoft) {
        CardTitle("Get help right away", icon = Ico.WARN)
        Body("Call emergency services for swelling of your face, lips, tongue or throat, trouble breathing or swallowing, fainting, or a very fast heartbeat.")
        Body("Took too much? In the U.S. call Poison Help at 1-800-222-1222. It is free and open all day.")
        BigButton("Call Poison Help", color = look.accent, onColor = if (look.dark) look.page else androidx.compose.ui.graphics.Color.White) { runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, "tel:18002221222".toUri())) } }
    }
    Card {
        CardTitle("Call your prescriber right away for")
        listOf(
            "Severe stomach pain that will not go away, with or without vomiting. It may be your pancreas or gallbladder.", "Vomiting or diarrhea you cannot keep up with by drinking. Losing fluids can hurt your kidneys.",
            "A lump in your neck, a hoarse voice, or trouble swallowing.", "Changes in your eyesight.", "Yellow skin or eyes.",
            "Feeling shaky, sweaty or confused, which can be low blood sugar, mostly if you also take insulin or a sulfonylurea.",
        ).forEach { Row { Pic(Ico.NEXT, tint = look.brand, size = 20.dp); Spacer(Modifier.width(8.dp)); Body(it) } }
    }
    Card {
        CardTitle("Tell your care team")
        Body("Before surgery or anything with anesthesia. If you are pregnant or plan to be: several of these labels say to stop weeks ahead. And about every medicine you take by mouth, since these can change how it is absorbed.")
    }
    mine.forEach { k ->
        Card {
            CardTitle(k.brand)
            Body(Say.missedRule(k))
            if (k.setId != null && k.everyDays == 7) Body("When you change your day, keep at least ${k.minGapHours / 24} days between two doses.")
            k.discardDays?.let { Body("A multi-dose pen or vial is thrown away ${it} days after first use, even if some is left.") }
            if (k.setId != null) Body("Never freeze it, never share a pen, and use a new needle each time.".takeIf { io.github.dathaze20.weekbyweek.core.Form.TABLET !in k.forms } ?: "Swallow it the way the label says. Some must be taken on an empty stomach with a little water.")
            k.labelUrl?.let { url -> Quiet("From the U.S. label, revised ${k.labelRevised}. Checked December 2026."); Link("Read the full label") { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }.onFailure { vm.say("No browser was found") } } }
        }
    }
    Quiet("This page works offline and may be older than the newest label. When they differ, follow your prescriber and the label in your box.")
}
