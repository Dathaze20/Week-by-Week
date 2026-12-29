package io.github.dathaze20.weekbyweek.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.dathaze20.weekbyweek.data.AppData
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppRoot(vm: AppViewModel, unlock: () -> Unit = {}) {
    val current by vm.data.collectAsState()
    val context = LocalContext.current
    val haptics = remember { Haptics(context) }
    val data = current
    // Moves to the new day by itself when the app is left open past midnight.
    LaunchedEffect(vm) { while (true) { delay(60_000); vm.refreshClock() } }
    haptics.on = data?.settings?.haptics ?: true
    AppTheme(data?.settings?.lookMode ?: "system") {
        CompositionLocalProvider(LocalHaptics provides haptics) {
            Box(Modifier.fillMaxSize().background(look.page)) {
                // On a tablet or a phone held sideways, a centered column keeps lines easy to read.
                Box(Modifier.align(Alignment.TopCenter).widthIn(max = 640.dp).fillMaxSize()) { when {
                    data == null -> {}
                    data.settings.appLock && vm.locked != false -> LockScreen(unlock)
                    !data.settings.setupDone -> Setup(vm)
                    else -> {
                        Main(vm, data)
                        vm.sheet?.let { sheet ->
                            ModalBottomSheet({ vm.sheet = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = look.page) { SheetBody(vm, data, sheet) }
                        }
                        LaunchedEffect(vm.party) { if (vm.party > 0) haptics.success() }
                        Celebration(vm.party)
                    }
                } }
                SnackLine(vm, Modifier.align(Alignment.BottomCenter))
                vm.busy?.let { Busy(it) }
            }
        }
    }
}

@Composable
fun Main(vm: AppViewModel, data: AppData) {
    val page = vm.pages.lastOrNull()
    val keep = rememberSaveableStateHolder()
    BackHandler(page != null || vm.tab != Tab.TODAY) { if (page != null) vm.back() else vm.tab = Tab.TODAY }
    if (page != null) {
        val spot = vm.pages.size
        keep.SaveableStateProvider("page$spot$page") { PageFrame(vm, data, page) }
        return
    }
    Box(Modifier.fillMaxSize()) {
        keep.SaveableStateProvider(vm.tab.name) {
            Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(top = 12.dp, bottom = 128.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (vm.tab == Tab.TODAY) { Avatar(data.settings.avatar, data.settings.name, vm.photos, 48.dp); Spacer(Modifier.width(12.dp)) }
                    val name = data.settings.name
                    val hour = vm.now.hour
                    val hello = if (hour < 12) "Good morning" else if (hour < 18) "Good afternoon" else "Good evening"
                    FitText(if (vm.tab != Tab.TODAY) vm.tab.label else if (name.isBlank()) hello else "Hi, $name", Type.title, Modifier.weight(1f).semantics { heading() })
                    Spacer(Modifier.width(10.dp))
                    RoundButton(Ico.SETTINGS, "Settings", color = look.card) { vm.open(Page.Settings) }
                }
                if (vm.update is io.github.dathaze20.weekbyweek.update.UpdateState.Available) UpdateCard(vm)
                when (vm.tab) { Tab.TODAY -> TodayScreen(vm, data); Tab.DOSE -> DoseScreen(vm, data); Tab.PROGRESS -> ProgressScreen(vm, data) }
            }
        }
        BottomBar(vm, Modifier.align(Alignment.BottomCenter))
    }
}

/** Names stay under the icons at any text size, and the round + is always in reach. */
@Composable
private fun BottomBar(vm: AppViewModel, modifier: Modifier) {
    val d = LocalDensity.current
    val haptics = LocalHaptics.current
    CompositionLocalProvider(LocalDensity provides Density(d.density, d.fontScale.coerceAtMost(1.3f))) {
        Row(modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp).widthIn(max = 520.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val shape = RoundedCornerShape(32.dp)
            Row(Modifier.weight(1f).shadow(10.dp, shape).clip(shape).background(look.card).border(1.dp, look.edge, shape).padding(6.dp)) {
                Tab.entries.forEach { t ->
                    val on = t == vm.tab
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(26.dp)).background(if (on) look.brandSoft else look.card)
                            .selectable(on, role = Role.Tab) { haptics?.tick(); vm.tab = t }.heightIn(min = 54.dp).padding(horizontal = 4.dp, vertical = 6.dp),
                        Arrangement.Center, Alignment.CenterHorizontally,
                    ) { Pic(t.icon, tint = if (on) look.brand else look.quiet, size = 24.dp); FitText(t.label, Type.label, color = if (on) look.ink else look.quiet) }
                }
            }
            Spacer(Modifier.width(12.dp))
            RoundButton(Ico.PLUS, "Log something", Modifier.shadow(10.dp, RoundedCornerShape(50)), 64.dp, look.brand, look.onBrand) { vm.sheet = Sheet.Menu }
        }
    }
}

fun titleOf(page: Page, data: AppData): String {
    fun name(id: Long) = data.medicines.firstOrNull { it.id == id }?.name ?: "Medicine"
    return when (page) {
        Page.Settings -> "Settings"; Page.AddMedicine -> "Add medicine"; is Page.EditMedicine -> name(page.id); is Page.Plan -> "Dose plan"; is Page.Schedule -> "Day and time"
        is Page.PausePlan -> "Pause"; is Page.History -> "Dose history"; Page.Calendar -> "Calendar"; Page.You -> "About you"; Page.Goal -> "Goal and pace"; Page.Targets -> "Daily targets"
        Page.UnitsPage -> "Units"; Page.Reminders -> "Reminders"; Page.Tiles -> "Today screen"; Page.Health -> "Health Connect"; Page.BackupPage -> "Back up and restore"
        Page.Privacy -> "Privacy and lock"; Page.About -> "About and help"; Page.Safety -> "Safety information"; Page.LogBook -> "History"; Page.PhotosPage -> "Progress photos"; Page.Report -> "Doctor summary"
    }
}

@Composable
private fun PageFrame(vm: AppViewModel, data: AppData, page: Page) = Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        RoundButton(Ico.BACK, "Back", color = look.card) { vm.back() }; Spacer(Modifier.width(14.dp))
        FitText(titleOf(page, data), Type.title, Modifier.weight(1f).semantics { heading() })
    }
    key(page) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(top = 4.dp, bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            when (page) {
                Page.Settings -> SettingsPage(vm, data); Page.AddMedicine -> AddMedicinePage(vm); is Page.EditMedicine -> MedicinePage(vm, data, page.id)
                is Page.Plan -> PlanPage(vm, data, page.id); is Page.Schedule -> SchedulePage(vm, data, page.id); is Page.PausePlan -> PausePage(vm, data, page.id)
                is Page.History -> HistoryPage(vm, data, page.id); Page.Calendar -> CalendarPage(vm, data); Page.You -> YouPage(vm, data); Page.Goal -> GoalPage(vm, data)
                Page.Targets -> TargetsPage(vm, data); Page.UnitsPage -> UnitsPageBody(vm, data); Page.Reminders -> RemindersPage(vm, data); Page.Tiles -> TilesPage(vm, data)
                Page.Health -> HealthPage(vm, data); Page.BackupPage -> BackupPageBody(vm, data); Page.Privacy -> PrivacyPage(vm, data); Page.About -> AboutPage(vm)
                Page.Safety -> SafetyPage(vm, data); Page.LogBook -> LogBookPage(vm, data); Page.PhotosPage -> PhotosPage(vm, data); Page.Report -> ReportPage(vm)
            }
        }
    }
}

@Composable
private fun SnackLine(vm: AppViewModel, modifier: Modifier) {
    val s = vm.snack ?: return
    LaunchedEffect(s) { delay(if (s.undo != null) 8_000 else 5_000); if (vm.snack === s) vm.snack = null }
    Row(
        modifier.navigationBarsPadding().imePadding().padding(horizontal = 16.dp).padding(bottom = 104.dp).widthIn(max = 520.dp).fillMaxWidth().shadow(8.dp, RoundedCornerShape(18.dp)).clip(RoundedCornerShape(18.dp))
            .background(look.ink).padding(start = 18.dp, end = 10.dp, top = 6.dp, bottom = 6.dp).heightIn(min = 44.dp).semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(s.text, Modifier.weight(1f), look.page, style = Type.small)
        s.undo?.let { undo -> Spacer(Modifier.width(8.dp)); Link("Undo", color = if (look.dark) look.brandSoft else look.brandSoft) { vm.snack = null; vm.run("Undone") { undo() } } }
    }
}

@Composable
private fun Busy(text: String) = Box(Modifier.fillMaxSize().background(look.page.copy(alpha = 0.94f)).semantics { liveRegion = LiveRegionMode.Polite }, Alignment.Center) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) { CircularProgressIndicator(color = look.brand); Body(text) }
    BackHandler {}
}

@Composable
private fun LockScreen(unlock: () -> Unit) {
    LaunchedEffect(Unit) { unlock() }
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(32.dp), Arrangement.spacedBy(20.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        SevenDots(120.dp); Text("Week by Week is locked", color = look.ink, style = Type.title, textAlign = TextAlign.Center); BigButton("Unlock", icon = Ico.LOCK, onClick = unlock)
    }
}
