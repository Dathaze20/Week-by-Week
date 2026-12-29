package io.github.dathaze20.weekbyweek.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import io.github.dathaze20.weekbyweek.data.AppData
import io.github.dathaze20.weekbyweek.data.Intake
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.font.createFontFamilyResolver
import android.content.res.Configuration
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Opens every screen on several kinds of phone (see [Phone]) and a tablet, and fails if
 * any words are cut off or run past the edge. The window is made very tall so the whole page is checked, not just the top.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = TestApp::class, qualifiers = "w384dp-h9000dp-mdpi")
class ScreensTest(private val name: String, private val phone: Phone) {
    /** [text] is the font size, [width] the units across. Screen zoom makes a phone narrower, and bold makes letters wider. */
    enum class Phone(val text: Float, val width: Int, val bold: Boolean) {
        NORMAL(1f, 384, false), LARGE(1.3f, 384, false), LARGEST(2f, 384, false),
        ZOOMED_BOLD(1.5f, 338, true), SMALLEST(2f, 320, true), TABLET(1f, 800, false),
    }

    @get:Rule val rule = createComposeRule()

    /** Samsung's "Bold font" setting makes every letter wider. */
    private fun fonts(app: TestApp) = createFontFamilyResolver(app.createConfigurationContext(Configuration(app.resources.configuration).apply { fontWeightAdjustment = if (phone.bold) 300 else 0 }))

    private fun open(vm: AppViewModel) {
        when {
            name == "setup" || name.startsWith("setup") -> {
                val d = vm.draft
                d.step = name.last().digitToIntOrNull() ?: 0
                d.name = "Alexandria"; d.medicine.choose(io.github.dathaze20.weekbyweek.core.Medicines.find("ozempic")); d.medicine.mg = "0.25"; d.medicine.nextDay = vm.today; d.medicine.labelSteps = true
                if (d.step == 4) { d.medicine.nextDay = vm.today + 2; d.medicine.startDay = vm.today }
            }
            name.startsWith("new-") -> vm.tab = Tab.valueOf(name.removePrefix("new-").uppercase())
            name == "today" -> vm.tab = Tab.TODAY
            name == "dose" -> vm.tab = Tab.DOSE
            name == "progress" -> vm.tab = Tab.PROGRESS
            name == "calendar" -> { vm.calendarDay = vm.today - 7; vm.open(Page.Calendar) }
            name.startsWith("sheet") -> {}
            name == "dark" -> vm.tab = Tab.PROGRESS
            else -> pages.first { nameOf(it) == name }.let(vm::open)
        }
    }

    @Test fun `nothing is cut off`() {
        val app = ApplicationProvider.getApplicationContext<TestApp>()
        val setup = name.startsWith("setup")
        runBlocking { if (name.startsWith("new-")) app.fresh() else if (!setup) app.fill(); if (name == "dark") app.repo.settings { it.copy(lookMode = "dark") }; if (name == "today") app.repo.settings { it.copy(tourDone = false) } }
        val vm = AppViewModel(app)
        open(vm)
        rule.setContent { CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density * 384 / phone.width, phone.text), LocalFontFamilyResolver provides fonts(app)) { if (name.startsWith("sheet")) Alone(vm) else AppRoot(vm) } }
        rule.waitUntil(10_000) { org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); vm.data.value?.settings?.setupDone == !setup }
        rule.waitForIdle()
        if (phone != Phone.LARGE) rule.onRoot().captureRoboImage("build/screens/$name-${phone.name.lowercase()}.png")
        val wide = rule.onRoot().fetchSemanticsNode().size.width
        val bad = ArrayList<String>()
        fun walk(n: SemanticsNode) {
            val words = n.config.getOrNull(SemanticsProperties.Text)?.joinToString()
            if (words != null) {
                val out = ArrayList<TextLayoutResult>()
                n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(out)
                out.forEach { r ->
                    // A pixel or so over is only rounding.
                    val over = (0 until r.lineCount).any { r.isLineEllipsized(it) || r.getLineRight(it) - r.getLineLeft(it) > r.size.width + 2 } || r.multiParagraph.height > r.size.height + 2 || r.multiParagraph.didExceedMaxLines
                    if (over) bad += "cut off: $words"
                    // A word split in the middle, like "Maintenan" and "ce".
                    val t = r.layoutInput.text.text
                    (0 until r.lineCount - 1).forEach { i -> val e = r.getLineEnd(i); if (e in 1 until t.length && t[e - 1].isLetter() && t[e].isLetter()) bad += "split word: $words" }
                }
                if (n.boundsInRoot.right > wide + 1 || n.boundsInRoot.left < -1) bad += "off the side: $words"
            }
            n.children.forEach(::walk)
        }
        rule.onAllNodes(isRoot()).fetchSemanticsNodes().forEach(::walk)
        assertTrue("$name on $phone:\n" + bad.distinct().joinToString("\n"), bad.isEmpty())
    }

    /** A sheet without its sliding window, so its full length can be checked. */
    @androidx.compose.runtime.Composable
    private fun Alone(vm: AppViewModel) {
        val data by vm.data.collectAsState()
        AppTheme { Box(Modifier.background(look.page)) { data?.let { SheetBody(vm, it, sheets.getValue(name)(it)) } } }
    }

    companion object {
        val sheets: Map<String, (AppData) -> Sheet> = mapOf(
            "sheet-menu" to { _ -> Sheet.Menu }, "sheet-dose" to { _ -> Sheet.Dose(1) }, "sheet-dose-edit" to { d -> Sheet.Dose(1, d.doses.first()) }, "sheet-weight" to { d -> Sheet.Weight(d.weights.last()) },
            "sheet-check" to { d -> Sheet.Check(d.checkIns.last().day) }, "sheet-effect" to { d -> Sheet.Effect(d.sideEffects.first().copy(severity = 8)) }, "sheet-water" to { _ -> Sheet.Amount(Intake.WATER) },
            "sheet-measure" to { d -> Sheet.Measure(d.measures.last()) }, "sheet-sugar" to { d -> Sheet.Sugar(d.bloodSugar.last().copy(mgDl = 60.0)) }, "sheet-supply" to { _ -> Sheet.Supply(1) },
        )
        val pages = listOf(
            Page.Settings, Page.AddMedicine, Page.EditMedicine(1), Page.Plan(1), Page.Schedule(1), Page.PausePlan(1), Page.History(1), Page.You, Page.Goal, Page.Targets,
            Page.UnitsPage, Page.Reminders, Page.Tiles, Page.Health, Page.BackupPage, Page.Privacy, Page.About, Page.Safety, Page.LogBook, Page.PhotosPage, Page.Report,
        )
        fun nameOf(p: Page) = p.toString().substringBefore("(").lowercase()
        @JvmStatic @ParameterizedRobolectricTestRunner.Parameters(name = "{0} on {1}")
        fun all(): List<Array<Any>> = (listOf("setup0", "setup1", "setup2", "setup3", "setup4", "setup5", "today", "dose", "progress", "calendar", "dark", "new-today", "new-dose", "new-progress") + sheets.keys + pages.map(::nameOf))
            .filter { n -> System.getProperty("screens")?.split(",")?.contains(n) ?: true }.flatMap { n -> Phone.entries.map { arrayOf<Any>(n, it) } }
    }
}
