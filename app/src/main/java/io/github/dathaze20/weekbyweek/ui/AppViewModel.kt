package io.github.dathaze20.weekbyweek.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.dathaze20.weekbyweek.App
import io.github.dathaze20.weekbyweek.core.MedicineState
import io.github.dathaze20.weekbyweek.core.ReminderKind
import io.github.dathaze20.weekbyweek.data.AppData
import io.github.dathaze20.weekbyweek.data.AppSettings
import io.github.dathaze20.weekbyweek.data.BackupException
import io.github.dathaze20.weekbyweek.data.BackupSummary
import io.github.dathaze20.weekbyweek.data.BloodSugarLog
import io.github.dathaze20.weekbyweek.data.CheckIn
import io.github.dathaze20.weekbyweek.data.DoseLog
import io.github.dathaze20.weekbyweek.data.HealthSync
import io.github.dathaze20.weekbyweek.data.Intake
import io.github.dathaze20.weekbyweek.data.IntakeLog
import io.github.dathaze20.weekbyweek.data.MeasureLog
import io.github.dathaze20.weekbyweek.data.Medicine
import io.github.dathaze20.weekbyweek.data.PdfSummary
import io.github.dathaze20.weekbyweek.data.ProgressPhoto
import io.github.dathaze20.weekbyweek.data.SideEffectLog
import io.github.dathaze20.weekbyweek.data.WeightLog
import io.github.dathaze20.weekbyweek.notify.Alarms
import io.github.dathaze20.weekbyweek.update.AppUpdater
import io.github.dathaze20.weekbyweek.update.UpdateState
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalTime
import java.time.ZonedDateTime

enum class Tab(val label: String, val icon: Ico) { TODAY("Today", Ico.TODAY), DOSE("Dose", Ico.SHOT), PROGRESS("Progress", Ico.CHART) }

/** What slides up from the bottom to log something. A null log means a new one. */
sealed interface Sheet {
    data object Menu : Sheet
    data class Dose(val medicineId: Long, val log: DoseLog? = null, val day: Long? = null) : Sheet
    data class Weight(val log: WeightLog? = null) : Sheet
    data class Check(val day: Long) : Sheet
    data class Effect(val log: SideEffectLog? = null) : Sheet
    data class Amount(val kind: Intake) : Sheet
    data class Measure(val log: MeasureLog? = null) : Sheet
    data class Sugar(val log: BloodSugarLog? = null) : Sheet
    data class Supply(val medicineId: Long) : Sheet
}

/** A full screen on top of the tabs. */
sealed interface Page {
    data object Settings : Page
    data object AddMedicine : Page
    data class EditMedicine(val id: Long) : Page
    data class Plan(val id: Long) : Page
    data class Schedule(val id: Long) : Page
    data class PausePlan(val id: Long) : Page
    data class History(val id: Long) : Page
    data object Calendar : Page
    data object You : Page
    data object Goal : Page
    data object Targets : Page
    data object UnitsPage : Page
    data object Reminders : Page
    data object Tiles : Page
    data object Health : Page
    data object BackupPage : Page
    data object Privacy : Page
    data object About : Page
    data object Safety : Page
    data object LogBook : Page
    data object PhotosPage : Page
    data object Report : Page
}

data class Snack(val text: String, val undo: (suspend () -> Unit)? = null)

class AppViewModel(private val app: App, private val io: CoroutineDispatcher = Dispatchers.IO) : AndroidViewModel(app) {
    val repo = app.repo
    val photos = app.photos

    /** Null only while the database is opening. */
    val data: StateFlow<AppData?> = repo.data.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    var now: ZonedDateTime by mutableStateOf(repo.now()); private set
    val today: Long get() = now.toLocalDate().toEpochDay()

    var tab by mutableStateOf(Tab.TODAY)
    var sheet by mutableStateOf<Sheet?>(null)
    val pages = mutableStateListOf<Page>()
    var snack by mutableStateOf<Snack?>(null)
    var party by mutableIntStateOf(0); private set
    var chosenMedicine by mutableStateOf<Long?>(null)
    var calendarDay by mutableStateOf<Long?>(null)
    var locked by mutableStateOf<Boolean?>(null)
    var busy by mutableStateOf<String?>(null); private set

    fun refreshClock() { now = repo.now() }
    fun open(page: Page) { pages += page }
    fun back() { if (pages.isNotEmpty()) pages.removeAt(pages.lastIndex) }
    fun say(text: String) { snack = Snack(text) }

    fun state(data: AppData, id: Long): MedicineState? = data.medicines.firstOrNull { it.id == id }?.let { MedicineState(data, it, today) }
    fun states(data: AppData): List<MedicineState> = data.activeMedicines.map { MedicineState(data, it, today) }

    /** Runs a save. If it fails, the person is told and what they typed stays on screen. */
    fun run(done: String? = null, undo: (suspend () -> Unit)? = null, after: () -> Unit = {}, block: suspend () -> Unit): Job = viewModelScope.launch {
        try {
            block()
            after()
            if (done != null) snack = Snack(done, undo)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            snack = Snack("That did not save. ${if (app.filesDir.usableSpace < 20_000_000) "Your phone is out of space." else "Please try again."}")
        }
    }

    fun settings(change: (AppSettings) -> AppSettings) = run { repo.settings(change) }

    private fun moment(day: Long, minute: Int): Long =
        java.time.LocalDate.ofEpochDay(day).atTime(minute / 60, minute % 60).atZone(now.zone).toInstant().toEpochMilli()

    fun minuteNow(): Int = repo.now().toLocalTime().let { it.hour * 60 + it.minute }

    /** For things logged by day only: right now for today, otherwise midday. */
    private fun atFor(day: Long): Long = if (day == today) repo.now().toInstant().toEpochMilli() else moment(day, LocalTime.NOON.hour * 60)

    // ---- doses

    fun saveDose(old: DoseLog?, medicineId: Long, day: Long, minute: Int, mg: Double, site: String?, note: String, skipped: Boolean, newPen: Boolean) {
        val current = data.value ?: return
        val state = state(current, medicineId) ?: return
        val slot = when {
            old != null && old.day == day -> old.slotDay
            skipped && old == null -> state.next?.day
            else -> state.slotForDay(day, ignoring = old?.id)
        }
        val before = state.medicine
        val log = DoseLog(old?.id ?: 0, medicineId, moment(day, minute), day, minute, slot, mg, if (skipped) null else site, note.trim(), skipped)
        var id = 0L
        run(
            done = if (old != null) "Saved" else if (skipped) "Marked as skipped" else "${if (before.form == "TABLET") "Dose" else "Shot"} logged",
            undo = { if (old != null) repo.saveDose(old) else repo.deleteDose(id); if (newPen) repo.save(before) },
            after = { sheet = null; if (old == null && !skipped) party++; Alarms.clearDose(app, medicineId) },
        ) { id = repo.saveDose(log, newPen) }
    }

    fun deleteDose(log: DoseLog) = run("Deleted", { repo.saveDose(log) }, { sheet = null }) { repo.deleteDose(log.id) }

    // ---- everything else

    fun saveWeight(old: WeightLog?, day: Long, kg: Double) = run(if (old == null) "Weight logged" else "Saved", old?.let { { repo.save(it) } }, { sheet = null }) {
        repo.save(WeightLog(old?.id ?: 0, if (old?.day == day) old.at else atFor(day), day, kg))
    }
    fun delete(row: WeightLog) = run("Deleted", { repo.save(row) }, { sheet = null }) { repo.deleteWeight(row) }

    fun saveCheckIn(row: CheckIn, old: CheckIn?) = run("Saved", { if (old == null) repo.deleteCheckIn(row.day) else repo.save(old) }, { sheet = null }) { repo.save(row.copy(at = atFor(row.day))) }
    fun deleteCheckIn(row: CheckIn) = run("Deleted", { repo.save(row) }, { sheet = null }) { repo.deleteCheckIn(row.day) }

    fun saveEffect(old: SideEffectLog?, day: Long, minute: Int, name: String, severity: Int, note: String) = run("Saved", old?.let { { repo.save(it) } }, { sheet = null }) {
        repo.save(SideEffectLog(old?.id ?: 0, moment(day, minute), day, minute, name.trim(), severity, note.trim()))
    }
    fun delete(row: SideEffectLog) = run("Deleted", { repo.save(row) }, { sheet = null }) { repo.deleteSideEffect(row.id) }

    fun addIntake(kind: Intake, amount: Double, day: Long = today) = run("Added") { repo.save(IntakeLog(at = atFor(day), day = day, kind = kind.name, amount = amount)) }
    fun delete(row: IntakeLog) = run("Deleted", { repo.save(row) }) { repo.deleteIntake(row.id) }

    fun saveMeasure(old: MeasureLog?, day: Long, waist: Double?, hips: Double?) = run("Saved", old?.let { { repo.save(it) } }, { sheet = null }) { repo.save(MeasureLog(old?.id ?: 0, atFor(day), day, waist, hips)) }
    fun delete(row: MeasureLog) = run("Deleted", { repo.save(row) }, { sheet = null }) { repo.deleteMeasure(row.id) }

    fun saveSugar(old: BloodSugarLog?, day: Long, minute: Int, mgDl: Double, moment: String, note: String) = run("Saved", old?.let { { repo.save(it) } }, { sheet = null }) {
        repo.save(BloodSugarLog(old?.id ?: 0, moment(day, minute), day, minute, mgDl, moment, note.trim()))
    }
    fun delete(row: BloodSugarLog) = run("Deleted", { repo.save(row) }, { sheet = null }) { repo.deleteBloodSugar(row.id) }

    // ---- pictures

    fun addPhoto(uri: Uri) = run("Photo saved") {
        val file = withContext(io) { photos.import(uri) }
        repo.save(ProgressPhoto(at = atFor(today), day = today, file = file))
    }
    fun setAvatar(uri: Uri) = run { val file = withContext(io) { photos.import(uri, 512) }; replaceAvatar("photo:$file") }
    fun setAvatar(emoji: String?) = run { replaceAvatar(emoji?.let { "emoji:$it" }) }
    private suspend fun replaceAvatar(value: String?) {
        val old = data.value?.settings?.avatar
        repo.settings { it.copy(avatar = value) }
        if (old?.startsWith("photo:") == true) photos.delete(old.removePrefix("photo:"))
    }

    // ---- backup and sharing

    fun backUp(to: Uri, password: String?) = work("Saving your backup") {
        val done = withContext(io) {
            val out = app.contentResolver.openOutputStream(to, "wt") ?: throw BackupException("That place could not be written to.")
            out.use { app.backup.write(it, password?.toCharArray()) }
            // Read it straight back, so "saved" means it can really be opened.
            app.contentResolver.openInputStream(to)!!.use { app.backup.check(it, password?.toCharArray()) }
        }
        repo.settings { it.copy(lastBackupAt = repo.now().toInstant().toEpochMilli()) }
        say("Backup saved and checked: ${count(done)}")
    }

    fun count(s: BackupSummary) = "${s.doses} doses, ${s.weights} weigh-ins, ${s.photos} photos"

    suspend fun needsPassword(uri: Uri): Boolean = withContext(io) { runCatching { app.contentResolver.openInputStream(uri)!!.use(app.backup::needsPassword) }.getOrDefault(false) }

    fun restore(from: Uri, password: String?) = work("Restoring") {
        val done = withContext(io) { (app.contentResolver.openInputStream(from) ?: throw BackupException("That file could not be opened.")).use { app.backup.restore(it, password?.toCharArray()) } }
        repo.settings { it.copy(setupDone = true) }
        pages.clear(); tab = Tab.TODAY
        say("Restored ${count(done)}")
    }

    val canUndoRestore get() = app.backup.safetyCopy.exists()
    fun undoRestore() = work("Going back") {
        withContext(io) { app.backup.safetyCopy.inputStream().use { app.backup.restore(it, null) } }
        say("Back to how it was before the restore")
    }

    private fun work(what: String, block: suspend () -> Unit) = viewModelScope.launch {
        if (busy != null) return@launch
        busy = what
        try { block() } catch (e: BackupException) { say(e.message!!) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { say("That did not work. Nothing was changed.") } finally { busy = null }
    }

    fun share(kind: String, days: Int, go: (Intent) -> Unit) = work("Preparing") {
        val current = data.value ?: return@work
        val file = withContext(io) {
            val dir = File(app.cacheDir, "share").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
            if (kind == "pdf") File(dir, "week-by-week-summary.pdf").also { f -> f.outputStream().use { PdfSummary.write(PdfSummary.lines(current, today, days), it) } }
            else File(dir, "week-by-week-log.csv").also { it.writeText("\uFEFF" + PdfSummary.csv(current)) }
        }
        val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", file)
        go(Intent.createChooser(
            Intent(Intent.ACTION_SEND).setType(if (kind == "pdf") "application/pdf" else "text/csv").putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).also { it.clipData = android.content.ClipData.newRawUri("", uri) }, "Share",
        ))
    }

    fun eraseAll() = work("Erasing") {
        repo.deleteEverything(); withContext(io) { app.backup.safetyCopy.delete() }
        pages.clear(); sheet = null; tab = Tab.TODAY; draft = Draft()
    }

    // ---- Health Connect

    fun syncHealth(quiet: Boolean = true) = viewModelScope.launch {
        if (data.value?.settings?.healthConnect != true || !HealthSync.available(app)) return@launch
        try {
            repo.importHealth(HealthSync.read(app, now.toLocalDate(), now.zone))
            if (!quiet) say("Health Connect is up to date")
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { if (!quiet) say("Health Connect could not be read") }
    }

    // ---- reminders

    fun testReminder(): Boolean {
        if (!Alarms.mayNotify(app)) return false
        Alarms.show(app, ReminderKind.CHECK_IN, 0, "This is a test reminder", "Your reminders will look like this.")
        return true
    }

    // ---- updates

    private val updater by lazy { AppUpdater(app) }
    var update by mutableStateOf<UpdateState>(UpdateState.Idle); private set
    val canInstall get() = updater.canInstallPackages()
    fun allowInstalls() = updater.openInstallPermissionSettings()
    fun checkForUpdate(quiet: Boolean) = viewModelScope.launch {
        if (update is UpdateState.Checking || update is UpdateState.Downloading) return@launch
        if (!quiet) update = UpdateState.Checking
        val found = withContext(io) { updater.check() }
        if (!quiet || found is UpdateState.Available) update = found
    }
    fun install(found: UpdateState.Available) = viewModelScope.launch {
        update = UpdateState.Downloading(0)
        update = withContext(io) { updater.downloadAndInstall(found.update) { percent -> viewModelScope.launch { if (update is UpdateState.Downloading) update = UpdateState.Downloading(percent) } } }
    }

    // ---- setup

    var draft by mutableStateOf(Draft())

    fun finishSetup() {
        val d = draft
        run(after = { pages.clear(); tab = Tab.TODAY; draft = Draft() }) {
            repo.settings {
                it.copy(
                    setupDone = true, name = d.name.trim(), avatar = d.avatar, metric = d.metric, waterMl = d.metric, heightCm = d.heightCm(),
                    startKg = d.startKg(), startDay = today, goalKg = d.goalKg(), doseReminders = d.reminders,
                )
            }
            if (d.addMedicine) d.medicine.build(today)?.let { repo.add(it) }
        }
    }

    fun addMedicine(draft: MedicineDraft) {
        val new = draft.build(today) ?: return
        run("${new.medicine.name} added", after = { back(); tab = Tab.DOSE }) { chosenMedicine = repo.add(new) }
    }

    fun handle(intent: Intent?) {
        val current = data.value
        when (intent?.action) { "androidx.health.ACTION_SHOW_PERMISSIONS_RATIONALE", "android.intent.action.VIEW_PERMISSION_USAGE" -> { pages.clear(); open(Page.Privacy); return } }
        val medicine = intent?.getLongExtra("medicine", 0) ?: 0
        when (ReminderKind.entries.firstOrNull { it.name == intent?.getStringExtra("open") }) {
            null -> return
            ReminderKind.DOSE, ReminderKind.FOLLOW_UP -> if (current == null || current.medicines.any { it.id == medicine && !it.archived }) sheet = Sheet.Dose(medicine)
            ReminderKind.LATE, ReminderKind.SUPPLY, ReminderKind.PEN -> { chosenMedicine = medicine; tab = Tab.DOSE; pages.clear() }
            ReminderKind.WEIGH_IN -> sheet = Sheet.Weight()
            ReminderKind.CHECK_IN -> sheet = Sheet.Check(today)
        }
        intent?.removeExtra("open")
    }

    fun save(medicine: Medicine, done: String = "Saved") = run(done) { repo.save(medicine) }
}
