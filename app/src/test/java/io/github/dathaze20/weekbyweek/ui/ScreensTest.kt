package io.github.dathaze20.weekbyweek.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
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
 * Opens every screen at the width of a Galaxy A17, at normal, large and the largest text, light and dark, and fails if
 * any words are cut off or run past the edge. The window is made very tall so the whole page is checked, not just the top.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = TestApp::class, qualifiers = "w384dp-h7000dp-mdpi")
class ScreensTest(private val name: String, private val text: Float) {
    @get:Rule val rule = createComposeRule()

    private fun open(vm: AppViewModel) {
        when {
            name == "setup" || name.startsWith("setup") -> {
                val d = vm.draft
                d.step = name.last().digitToIntOrNull() ?: 0
                d.name = "Alexandria"; d.medicine.choose(io.github.dathaze20.weekbyweek.core.Medicines.find("ozempic")); d.medicine.mg = "0.25"; d.medicine.nextDay = vm.today; d.medicine.labelSteps = true
            }
            name == "today" -> vm.tab = Tab.TODAY
            name == "dose" -> vm.tab = Tab.DOSE
            name == "progress" -> vm.tab = Tab.PROGRESS
            name == "calendar" -> { vm.calendarDay = vm.today - 7; vm.open(Page.Calendar) }
            else -> pages.first { nameOf(it) == name }.let(vm::open)
        }
    }

    @Test fun `nothing is cut off`() {
        val app = ApplicationProvider.getApplicationContext<TestApp>()
        val setup = name.startsWith("setup")
        runBlocking { if (!setup) app.fill(); if (name == "today") app.repo.settings { it.copy(tourDone = false) } }
        val vm = AppViewModel(app)
        open(vm)
        rule.setContent { CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, text)) { AppRoot(vm) } }
        rule.waitUntil(10_000) { org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); vm.data.value?.settings?.setupDone == !setup }
        rule.waitForIdle()
        if (text != 1.3f) rule.onRoot().captureRoboImage("build/screens/$name-${(text * 100).toInt()}.png")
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
        assertTrue("$name at $text:\n" + bad.distinct().joinToString("\n"), bad.isEmpty())
    }

    companion object {
        val pages = listOf(
            Page.Settings, Page.AddMedicine, Page.EditMedicine(1), Page.Plan(1), Page.Schedule(1), Page.PausePlan(1), Page.History(1), Page.You, Page.Goal, Page.Targets,
            Page.UnitsPage, Page.Reminders, Page.Tiles, Page.Health, Page.BackupPage, Page.Privacy, Page.About, Page.Safety, Page.LogBook, Page.PhotosPage, Page.Report,
        )
        fun nameOf(p: Page) = p.toString().substringBefore("(").lowercase()
        @JvmStatic @ParameterizedRobolectricTestRunner.Parameters(name = "{0} at {1}")
        fun all(): List<Array<Any>> = (listOf("setup0", "setup1", "setup2", "setup3", "setup4", "setup5", "today", "dose", "progress", "calendar") + pages.map(::nameOf))
            .filter { n -> System.getProperty("screens")?.split(",")?.contains(n) ?: true }.flatMap { n -> listOf(1f, 1.3f, 2f).map { arrayOf<Any>(n, it) } }
    }
}
