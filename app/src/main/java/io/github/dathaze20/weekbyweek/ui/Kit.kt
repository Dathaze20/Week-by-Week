package io.github.dathaze20.weekbyweek.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.dathaze20.weekbyweek.core.Say
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
fun Card(modifier: Modifier = Modifier, color: Color = look.card, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier.fillMaxWidth().clip(shape).background(color).then(if (color == look.card) Modifier.border(1.dp, look.edge, shape) else Modifier)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp), content = content,
    )
}

/** A card title with an optional link. The link drops below when text is large, so neither is ever cut. */
@Composable
fun CardTitle(text: String, action: String? = null, icon: Ico? = null, onAction: () -> Unit = {}) {
    val title: @Composable (Modifier) -> Unit = { m ->
        Row(m, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (icon != null) Pic(icon, tint = look.brand, size = 22.dp)
            Text(text, Modifier.semantics { heading() }, look.ink, style = Type.heading)
        }
    }
    if (action == null) title(Modifier)
    else if (bigText) Column { title(Modifier); Link(action, onClick = onAction) }
    else Row(Modifier.fillMaxWidth().height(30.dp), verticalAlignment = Alignment.CenterVertically) { title(Modifier.weight(1f)); Spacer(Modifier.width(8.dp)); Link(action, Modifier.requiredHeight(46.dp), onClick = onAction) }
}

@Composable
fun Link(text: String, modifier: Modifier = Modifier, color: Color = look.brand, onClick: () -> Unit) =
    Box(modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 4.dp), Alignment.Center) {
        Text(text, color = color, style = Type.strong)
    }

@Composable fun Body(text: String, modifier: Modifier = Modifier, color: Color = look.ink) = Text(text, modifier, color, style = Type.body)
@Composable fun Quiet(text: String, modifier: Modifier = Modifier, color: Color = look.quiet) = Text(text, modifier, color, style = Type.small)

/** A solid button that sinks a little when pressed. */
@Composable
fun BigButton(text: String, modifier: Modifier = Modifier, icon: Ico? = null, enabled: Boolean = true, color: Color = look.brand, onColor: Color = look.onBrand, onClick: () -> Unit) {
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, label = "press")
    val haptics = LocalHaptics.current
    Row(
        modifier.fillMaxWidth().graphicsLayer { scaleX = scale; scaleY = scale }.heightIn(min = 54.dp).clip(RoundedCornerShape(18.dp))
            .background(if (enabled) color else look.edge)
            .clickable(touch, null, enabled, role = Role.Button) { haptics?.tap(); onClick() }.padding(horizontal = 16.dp, vertical = 12.dp),
        Arrangement.Center, Alignment.CenterVertically,
    ) {
        val ink = if (enabled) onColor else look.quiet
        if (icon != null) { Pic(icon, tint = ink, size = 22.dp); Spacer(Modifier.width(10.dp)) }
        Text(text, color = ink, style = Type.strong, textAlign = TextAlign.Center)
    }
}

@Composable
fun SoftButton(text: String, modifier: Modifier = Modifier, icon: Ico? = null, enabled: Boolean = true, onClick: () -> Unit) =
    BigButton(text, modifier, icon, enabled, look.brandSoft, if (look.dark) look.ink else look.brand, onClick)

@Composable
fun RoundButton(icon: Ico, says: String, modifier: Modifier = Modifier, size: Dp = 48.dp, color: Color = look.soft, tint: Color = look.ink, enabled: Boolean = true, onClick: () -> Unit) {
    val haptics = LocalHaptics.current
    Box(modifier.size(size).clip(CircleShape).background(color).clickable(enabled = enabled, role = Role.Button) { haptics?.tick(); onClick() }, Alignment.Center) {
        Pic(icon, says, if (enabled) tint else look.quiet.copy(alpha = 0.5f), size * 0.46f)
    }
}

/** Two buttons side by side, or one above the other with large text. */
@Composable
fun Pair2(first: @Composable (Modifier) -> Unit, second: @Composable (Modifier) -> Unit) {
    if (bigText) Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { first(Modifier); second(Modifier) }
    else Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { first(Modifier.weight(1f)); second(Modifier.weight(1f)) }
}

/** A name on the left and its value on the right; stacked with large text. */
@Composable
fun Fact(name: String, value: String, modifier: Modifier = Modifier) {
    if (bigText) Column(modifier.fillMaxWidth()) { Quiet(name); Text(value, color = look.ink, style = Type.strong) }
    else Row(modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        Quiet(name, Modifier.weight(1f)); Spacer(Modifier.width(12.dp))
        Text(value, Modifier.widthIn(max = 220.dp), look.ink, textAlign = TextAlign.End, style = Type.strong)
    }
}

@Composable
fun Badge(text: String, color: Color = look.brandSoft, ink: Color = look.ink, icon: Ico? = null) =
    Row(Modifier.clip(RoundedCornerShape(50)).background(color).padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { Pic(icon, tint = ink, size = 16.dp); Spacer(Modifier.width(6.dp)) }
        Text(text, color = ink, style = Type.label)
    }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Wrap(modifier: Modifier = Modifier, gap: Dp = 8.dp, content: @Composable () -> Unit) =
    FlowRow(modifier, Arrangement.spacedBy(gap), Arrangement.spacedBy(gap)) { content() }

/** Pick one. Wraps onto more lines instead of scrolling off the side. */
@Composable
fun <T> Choices(options: List<Pair<T, String>>, chosen: T?, modifier: Modifier = Modifier, onChoose: (T) -> Unit) = Wrap(modifier) {
    options.forEach { (value, text) -> ChoiceChip(text, value == chosen) { onChoose(value) } }
}

@Composable
fun ChoiceChip(text: String, on: Boolean, onClick: () -> Unit) {
    val haptics = LocalHaptics.current
    val shape = RoundedCornerShape(50)
    Box(
        Modifier.heightIn(min = 44.dp).clip(shape).background(if (on) look.brand else look.card).border(1.dp, if (on) look.brand else look.edge, shape)
            .selectable(on, role = Role.RadioButton) { haptics?.tick(); onClick() }.padding(horizontal = 16.dp, vertical = 10.dp),
        Alignment.Center,
    ) { Text(text, color = if (on) look.onBrand else look.ink, style = Type.strong, textAlign = TextAlign.Center) }
}

@Composable
fun SwitchRow(title: String, note: String? = null, on: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) =
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).toggleable(on, enabled = enabled, role = Role.Switch, onValueChange = onChange).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) { Body(title); if (note != null) Quiet(note) }
        Spacer(Modifier.width(14.dp))
        Switch(on, null, enabled = enabled)
    }

/** One row of a settings list. */
@Composable
fun NavRow(icon: Ico, title: String, note: String? = null, tint: Color = look.brand, onClick: () -> Unit) =
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Pic(icon, tint = tint, size = 24.dp); Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) { Body(title, color = if (tint == look.bad) look.bad else look.ink); if (note != null) Quiet(note) }
        Spacer(Modifier.width(8.dp)); Pic(Ico.NEXT, tint = look.quiet, size = 20.dp)
    }

@Composable
fun Group(title: String? = null, content: @Composable ColumnScope.() -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    if (title != null) Text(title, Modifier.padding(start = 6.dp).semantics { heading() }, look.quiet, style = Type.strong)
    val shape = RoundedCornerShape(24.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(look.card).border(1.dp, look.edge, shape), content = content)
}

@Composable fun Divide(start: Dp = 56.dp) = HorizontalDivider(Modifier.padding(start = start), color = look.edge)

@Composable
fun Bar(fraction: Float, modifier: Modifier = Modifier, color: Color = look.line1, height: Dp = 10.dp, says: String? = null) {
    val shown by animateFloatAsState(fraction.coerceIn(0f, 1f), label = "bar")
    Box(modifier.fillMaxWidth().height(height).clip(CircleShape).background(look.soft).semantics { if (says != null) contentDescription = says }) {
        Box(Modifier.fillMaxWidth(shown).fillMaxHeight().clip(CircleShape).background(color))
    }
}

/** A notice in a colored box. Always has an icon, so color is never the only sign. */
@Composable
fun Notice(text: String, warn: Boolean = false, action: String? = null, onAction: () -> Unit = {}) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(if (warn) look.warnSoft else look.soft).padding(14.dp),
) {
    Pic(if (warn) Ico.WARN else Ico.INFO, tint = if (warn) look.warn else look.brand, size = 22.dp); Spacer(Modifier.width(12.dp))
    Column(Modifier.weight(1f)) { Text(text, color = look.ink, style = Type.small); if (action != null) Link(action, onClick = onAction) }
}

@Composable
fun TextBox(label: String, value: String, modifier: Modifier = Modifier, lines: Int = 1, error: String? = null, onChange: (String) -> Unit) = OutlinedTextField(
    value, { onChange(it.take(if (lines == 1) 60 else 1000)) }, modifier.fillMaxWidth(), label = { Text(label) }, singleLine = lines == 1, minLines = lines,
    isError = error != null, supportingText = error?.let { { Text(it) } }, shape = RoundedCornerShape(16.dp),
    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
)

@Composable
fun NumberBox(label: String, value: String, unit: String, modifier: Modifier = Modifier, error: String? = null, onChange: (String) -> Unit) = OutlinedTextField(
    value, { text -> if (text.length <= 8 && text.all { it.isDigit() || it == '.' || it == ',' }) onChange(text) }, modifier.fillMaxWidth(),
    label = { Text(label) }, suffix = { Text(unit) }, singleLine = true, isError = error != null, supportingText = error?.let { { Text(it) } },
    shape = RoundedCornerShape(16.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
)

/** Minus, the number, plus. For counts, where typing is slower than tapping. */
@Composable
fun Counter(value: Int, range: IntRange, says: String, onChange: (Int) -> Unit) = Row(verticalAlignment = Alignment.CenterVertically) {
    RoundButton(Ico.MINUS, "Less $says", enabled = value > range.first) { onChange(value - 1) }
    FitText("$value", Type.title, Modifier.width(76.dp), align = TextAlign.Center)
    RoundButton(Ico.PLUS, "More $says", enabled = value < range.last) { onChange(value + 1) }
}

/** A counter with its name beside it, or above it when the text is large. */
@Composable
fun NamedCounter(name: String, value: Int, range: IntRange, says: String, onChange: (Int) -> Unit) =
    if (bigText) Column { Body(name); Counter(value, range, says, onChange) }
    else Row(verticalAlignment = Alignment.CenterVertically) { Body(name, Modifier.weight(1f)); Counter(value, range, says, onChange) }

/** 1 to 5 or 0 to 10 as a row of equal squares. */
@Composable
fun Scale(range: IntRange, chosen: Int?, says: String, onChoose: (Int) -> Unit) {
    val haptics = LocalHaptics.current
    range.toList().chunked(if (range.count() > 6) 6 else 5).forEach { part ->
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
            part.forEach { n ->
                val on = n == chosen
                Box(
                    Modifier.weight(1f).heightIn(min = 46.dp).clip(RoundedCornerShape(14.dp)).background(if (on) look.brand else look.soft)
                        .selectable(on, role = Role.RadioButton) { haptics?.tick(); onChoose(n) }.semantics { contentDescription = "$says $n" },
                    Alignment.Center,
                ) { FitText("$n", Type.strong, color = if (on) look.onBrand else look.ink) }
            }
            repeat((if (range.count() > 6) 6 else 5) - part.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
fun Ask(title: String, text: String, yes: String, no: String = "Cancel", danger: Boolean = false, onNo: () -> Unit, onYes: () -> Unit) = AlertDialog(
    onDismissRequest = onNo, title = { Text(title, style = Type.heading) }, text = { Text(text, style = Type.body) }, containerColor = look.card,
    confirmButton = { TextButton(onYes) { Text(yes, color = if (danger) look.bad else look.brand, style = Type.strong) } },
    dismissButton = { TextButton(onNo) { Text(no, color = look.quiet, style = Type.strong) } },
)

/** A field that opens a calendar. [max] and [min] are the last and first days that can be picked. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayField(label: String, day: Long?, today: Long, modifier: Modifier = Modifier, min: Long = 0, max: Long = Long.MAX_VALUE, onPick: (Long) -> Unit) {
    var open by remember { mutableStateOf(false) }
    PickField(label, day?.let { Say.day(it, today) } ?: "Choose", Ico.TODAY, modifier) { open = true }
    if (open) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = (day ?: today).coerceIn(min, max) * 86_400_000L,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = Math.floorDiv(utcTimeMillis, 86_400_000L) in min..max
                override fun isSelectableYear(year: Int) = LocalDate.of(year, 12, 31).toEpochDay() >= min && (max > 3_000_000 || year <= LocalDate.ofEpochDay(max).year)
            },
        )
        DatePickerDialog(
            { open = false },
            confirmButton = { TextButton({ state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay()) }; open = false }) { Text("Done", style = Type.strong) } },
            dismissButton = { TextButton({ open = false }) { Text("Cancel", style = Type.strong) } },
        ) { DatePicker(state) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeField(label: String, minute: Int, modifier: Modifier = Modifier, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    PickField(label, Say.time(minute), Ico.CLOCK, modifier) { open = true }
    if (open) {
        val state = rememberTimePickerState(minute / 60, minute % 60, is24Hour = false)
        AlertDialog(
            { open = false }, containerColor = look.card, text = { TimePicker(state) },
            confirmButton = { TextButton({ onPick(state.hour * 60 + state.minute); open = false }) { Text("Done", style = Type.strong) } },
            dismissButton = { TextButton({ open = false }) { Text("Cancel", style = Type.strong) } },
        )
    }
}

@Composable
fun PickField(label: String, value: String, icon: Ico, modifier: Modifier = Modifier, onClick: () -> Unit) = Row(
    modifier.fillMaxWidth().heightIn(min = 60.dp).clip(RoundedCornerShape(16.dp)).border(BorderStroke(1.dp, look.edge), RoundedCornerShape(16.dp))
        .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Pic(icon, tint = look.brand, size = 22.dp); Spacer(Modifier.width(12.dp))
    Column(Modifier.weight(1f)) { Text(label, color = look.quiet, style = Type.label); Text(value, color = look.ink, style = Type.strong) }
}

/** A row in a history list that opens for editing. */
@Composable
fun LogRow(title: String, note: String, icon: Ico, onClick: (() -> Unit)? = null) = Row(
    Modifier.fillMaxWidth().heightIn(min = 56.dp).then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).padding(horizontal = 16.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Pic(icon, tint = look.brand, size = 22.dp); Spacer(Modifier.width(14.dp))
    Column(Modifier.weight(1f)) { Text(title, color = look.ink, style = Type.strong); if (note.isNotBlank()) Quiet(note) }
    if (onClick != null) { Spacer(Modifier.width(8.dp)); Pic(Ico.EDIT, "Edit", look.quiet, 18.dp) }
}

@Composable
fun RowScope.Gap() = Spacer(Modifier.width(10.dp))
