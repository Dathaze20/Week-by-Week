package io.github.dathaze20.weekbyweek.ui

import android.net.Uri
import android.os.Looper
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import io.github.dathaze20.weekbyweek.core.Medicines
import io.github.dathaze20.weekbyweek.data.AppData
import io.github.dathaze20.weekbyweek.data.CheckIn
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Uses the app the way a person does, with the real screens, saving code and database. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = TestApp::class, qualifiers = "w384dp-h4000dp-mdpi")
class FlowTest {
    @get:Rule val rule = createComposeRule()
    private val app = ApplicationProvider.getApplicationContext<TestApp>()
    private val vm by lazy { AppViewModel(app) }
    private val today = app.clock.toLocalDate().toEpochDay()
    private val data: AppData get() = runBlocking { app.repo.read() }

    private fun until(what: String, check: () -> Boolean) {
        try { rule.waitUntil(8_000) { shadowOf(Looper.getMainLooper()).idle(); check() } } catch (e: Throwable) { throw AssertionError("Never happened: $what", e) }
        rule.waitForIdle()
    }
    private fun start() { rule.setContent { AppRoot(vm) }; until("data opened") { vm.data.value != null } }
    private fun shows(text: String) = rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    private fun tap(text: String) {
        until("\"$text\" on screen") { rule.onAllNodes(hasText(text) and hasClickAction()).fetchSemanticsNodes().isNotEmpty() }
        val all = rule.onAllNodes(hasText(text) and hasClickAction())
        all[all.fetchSemanticsNodes().lastIndex].performClick()
        rule.waitForIdle()
    }
    private fun type(label: String, value: String) = rule.onNode(hasSetTextAction() and hasText(label)).performTextReplacement(value)

    @Test fun `setting up logs nothing and then a shot is logged, changed, deleted and brought back`() {
        start()
        tap("Get started"); type("First name", "Robin"); tap("Next")
        type("Starting weight", "210.4"); type("Goal weight", "180"); tap("Next")
        tap("Ozempic"); tap("Next"); tap("0.25 mg"); vm.draft.medicine.nextDay = today
        tap("Next"); vm.draft.reminders = false; rule.waitForIdle(); tap("Start")
        until("setup saved") { data.settings.setupDone && data.medicines.size == 1 }
        assertTrue("setup must never log a shot", data.doses.isEmpty())
        assertEquals("Robin", data.settings.name); assertNull(data.settings.caloriesTarget)
        assertEquals(210.4, io.github.dathaze20.weekbyweek.core.Units.kgToShown(data.settings.startKg!!, false), 1e-9)

        tap("Log shot"); until("sheet") { vm.sheet is Sheet.Dose }; tap("Log shot")
        until("shot saved") { data.doses.size == 1 && vm.sheet == null }
        val first = data.doses.single()
        assertEquals(0.25, first.mg, 0.0); assertEquals(today, first.slotDay); assertTrue(first.site != null)
        assertTrue(shows("In 7 days"))

        vm.sheet = Sheet.Dose(first.medicineId, first); tap("0.5 mg"); tap("Yes, this is right"); tap("Save")
        until("change saved") { data.doses.single().mg == 0.5 }
        vm.sheet = Sheet.Dose(first.medicineId, data.doses.single()); tap("Delete this shot")
        until("deleted") { data.doses.isEmpty() }
        tap("Undo"); until("brought back") { data.doses.singleOrNull()?.mg == 0.5 }
    }

    @Test fun `a second shot on the same day needs a clear yes`() {
        runBlocking { app.fill() }
        start()
        vm.saveDose(null, 1, today, 500, 0.5, null, "", false, false); until("first saved") { data.doses.any { it.day == today } }
        val before = data.doses.size
        vm.sheet = Sheet.Dose(1); until("warning") { shows("Is this really another dose?") }
        rule.onAllNodes(hasText("Log shot") and hasClickAction()).let { it[it.fetchSemanticsNodes().lastIndex].assertIsNotEnabled() }
        assertEquals(before, data.doses.size)
        tap("Yes, this is right"); tap("Log shot"); until("second saved") { data.doses.size == before + 1 }
        assertNull("the extra one must not use up next week", data.doses.first { it.day == today && it.minute != 500 }.slotDay)
    }

    @Test fun `a dose above the label maximum is questioned`() {
        runBlocking { app.fill() }
        start(); vm.sheet = Sheet.Dose(1); tap("Add a note or a different amount"); type("Amount", "5")
        until("warning") { shows("The highest dose on the Ozempic label is 2 mg") }
    }

    @Test fun `skipping keeps the week closed and says so`() {
        runBlocking { app.fill() }
        start(); vm.sheet = Sheet.Dose(1); tap("I am skipping today's shot")
        until("skipped") { data.doses.first().skipped }
        assertEquals(today, data.doses.first().slotDay); assertTrue(shows("In 7 days"))
    }

    @Test fun `one tap check in keeps the details already added`() {
        runBlocking { app.fill(); app.repo.save(CheckIn(today, 1, 2, energy = 4, note = "slept well")) }
        start(); tap("Good"); until("saved") { data.checkIns.last().feeling == 3 }
        assertEquals(4, data.checkIns.last().energy); assertEquals("slept well", data.checkIns.last().note)
    }

    @Test fun `every tab and settings open by tapping`() {
        runBlocking { app.fill() }
        start(); tap("Dose"); assertEquals(Tab.DOSE, vm.tab); assertTrue(shows("Injection sites"))
        tap("Progress"); assertTrue(shows("Weight goal"))
        rule.onNode(hasContentDescription("Settings")).performClick(); rule.waitForIdle(); assertTrue(shows("Your data"))
        rule.onNode(hasContentDescription("Back")).performClick(); rule.waitForIdle(); assertEquals(0, vm.pages.size)
        rule.onNode(hasContentDescription("Log something")).performClick(); until("menu") { shows("What do you want to log?") }
    }

    @Test fun `staying longer through the plan screen moves the next step and is written down`() {
        runBlocking { app.fill() }
        start(); vm.open(Page.Plan(1)); tap("Stay on 0.5 mg for 1 more week"); tap("Save plan")
        until("plan saved") { vm.pages.isEmpty() }
        assertEquals(today + 21, data.steps.last().fromDay)
        assertTrue(data.changes.first().what.startsWith("Plan: 0.5 mg") && data.changes.first().note.contains("longer"))
    }

    @Test fun `backup and restore through the app, and a locked app stays locked`() {
        runBlocking { app.fill() }
        start()
        val before = data
        val file = Uri.fromFile(File(app.cacheDir, "test.wbw"))
        vm.backUp(file, "made up words"); until("backup done") { vm.snack?.text?.startsWith("Backup saved and checked") == true }
        vm.eraseAll(); until("erased") { data.medicines.isEmpty() }
        until("welcome") { shows("Get started") }
        vm.restore(file, "made up words"); until("restored") { data.doses.size == before.doses.size && vm.busy == null }
        assertEquals(before.copy(settings = data.settings), data)
        vm.locked = true; vm.settings { it.copy(appLock = true) }; until("locked") { shows("Week by Week is locked") }
        assertTrue(!shows("Ozempic"))
    }

    @Test fun `a start date just before the next dose is questioned`() {
        val d = MedicineDraft(); d.choose(Medicines.find("ozempic")); d.mg = "1"; d.nextDay = today + 2
        assertNull(d.dateDoubt())
        d.startDay = today; assertTrue(d.dateDoubt()!!.contains("only 2 days"))
        d.startDay = today - 5; assertNull(d.dateDoubt()); d.startDay = today - 90; assertNull(d.dateDoubt())
        d.startDay = today; d.nextDay = today; assertNull("starting today is fine", d.dateDoubt())
    }

    @Test fun `every known medicine can be added`() {
        start()
        Medicines.all.forEach { k ->
            val d = MedicineDraft(); d.choose(k); d.mg = "${k.doses.firstOrNull() ?: 1.0}"; d.nextDay = today; d.labelSteps = true
            assertNull(k.brand, d.missing()); runBlocking { app.repo.add(d.build(today)!!) }
        }
        assertEquals(Medicines.all.size, data.medicines.size)
        vm.states(data).forEach { assertEquals(it.known.brand, today, it.next!!.day) }
    }
}
