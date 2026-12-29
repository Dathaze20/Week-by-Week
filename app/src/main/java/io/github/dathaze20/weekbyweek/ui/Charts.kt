package io.github.dathaze20.weekbyweek.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.dathaze20.weekbyweek.core.Site
import io.github.dathaze20.weekbyweek.core.SiteStatus
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow

data class Series(val name: String, val points: List<Pair<Double, Double>>, val color: Color, val dashed: Boolean = false, val dots: Boolean = false, val fill: Boolean = false)

/** Round steps for an axis: 1, 2 or 5 times a power of ten. */
fun ticks(low: Double, high: Double, about: Int = 4): List<Double> {
    val span = max(high - low, 1e-6)
    val raw = span / about
    val power = 10.0.pow(floor(log10(raw)))
    val step = listOf(1.0, 2.0, 5.0, 10.0).first { it * power >= raw - 1e-9 } * power
    var t = ceil(low / step - 1e-9) * step
    return buildList { while (t <= high + step * 1e-6) { add(t); t += step } }
}

/**
 * A line chart you can slide a finger along. The reading shows above the chart, never under the finger.
 * Sliding sideways reads values; moving up and down still scrolls the page.
 */
@Composable
fun LineChart(
    series: List<Series>, says: String, modifier: Modifier = Modifier, height: Dp = 210.dp, zeroBased: Boolean = false,
    xLabel: (Double) -> String, yLabel: (Double) -> String, reading: (x: Double, values: List<Pair<Series, Double>>) -> String,
    resting: String, marks: List<Pair<Double, String>> = emptyList(), nowX: Double? = null, xRange: Pair<Double, Double>? = null, yMax: Double? = null,
) {
    val all = series.flatMap { it.points }
    if (all.isEmpty()) return
    val l = look
    val haptics = LocalHaptics.current
    val measure = rememberTextMeasurer()
    val label = Type.label.copy(color = l.quiet)
    val x0 = xRange?.first ?: all.minOf { it.first }
    val x1 = (xRange?.second ?: all.maxOf { it.first }).let { if (it <= x0) x0 + 1 else it }
    val low = all.minOf { it.second }; val high = all.maxOf { it.second }
    val pad = max((high - low) * 0.12, if (high == low) max(abs(high) * 0.02, 0.5) else 0.0)
    val y0 = if (zeroBased) 0.0 else low - pad
    val y1 = yMax ?: (high + pad)
    val lines = ticks(y0, y1)
    val gutter = lines.maxOfOrNull { measure.measure(yLabel(it), label).size.width } ?: 0
    var at by remember(series) { mutableStateOf<Double?>(null) }

    fun near(s: Series, x: Double): Double? = s.points.minByOrNull { abs(it.first - x) }?.second
    val lead = series.first()
    val snapped = at?.let { x -> lead.points.minByOrNull { abs(it.first - x) }?.first }
    Column(modifier.semantics { contentDescription = says }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            snapped?.let { x -> reading(x, series.mapNotNull { s -> s.points.takeIf { p -> p.isNotEmpty() && x in p.first().first..p.last().first }?.let { near(s, x) }?.let { v -> s to v } }) } ?: resting,
            color = if (snapped != null) l.ink else l.quiet, style = if (snapped != null) Type.strong else Type.small, minLines = 1,
        )
        Canvas(
            Modifier.fillMaxWidth().height(height).pointerInput(series, x0, x1) {
                fun pick(px: Float) {
                    val left = gutter + 10.dp.toPx()
                    val was = at
                    at = (x0 + (x1 - x0) * ((px - left) / (size.width - left - 8.dp.toPx())).coerceIn(0f, 1f))
                    if (was == null) haptics?.tick()
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume(); pick(change.position.x) }
                    if (drag != null) { horizontalDrag(drag.id) { it.consume(); pick(it.position.x) }; at = null }
                }
            }.pointerInput(series) { detectTapGestures { p -> val left = gutter + 10.dp.toPx(); at = if (at != null) null else x0 + (x1 - x0) * ((p.x - left) / (size.width - left)).coerceIn(0f, 1f) } },
        ) {
            val textHigh = measure.measure("0", label).size.height
            val left = gutter + 10.dp.toPx(); val right = size.width - 8.dp.toPx()
            val top = 6.dp.toPx() + if (marks.isNotEmpty()) textHigh.toFloat() else 0f
            val bottom = size.height - textHigh - 8.dp.toPx()
            fun px(x: Double) = (left + (right - left) * ((x - x0) / (x1 - x0))).toFloat()
            fun py(y: Double) = (bottom - (bottom - top) * ((y - y0) / (y1 - y0))).toFloat()

            lines.forEach { v ->
                drawLine(l.edge, Offset(left, py(v)), Offset(right, py(v)), 1.dp.toPx())
                val t = measure.measure(yLabel(v), label)
                drawText(t, topLeft = Offset(gutter - t.size.width.toFloat(), py(v) - t.size.height / 2f))
            }
            // Dates along the bottom: as many as fit without touching.
            val sample = measure.measure(xLabel(x1), label).size.width
            val count = ((right - left) / (sample * 1.6f)).toInt().coerceIn(1, 4)
            (0..count).forEach { i ->
                val x = x0 + (x1 - x0) * i / count
                val t = measure.measure(xLabel(x), label)
                drawText(t, topLeft = Offset((px(x) - t.size.width / 2f).coerceIn(0f, max(0f, size.width - t.size.width)), size.height - t.size.height))
            }
            var lastRight = -1f
            marks.filter { it.first in x0..x1 }.forEach { (x, text) ->
                drawLine(l.quiet.copy(alpha = 0.5f), Offset(px(x), top), Offset(px(x), bottom), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 8f)))
                val t = measure.measure(text, label)
                val tx = (px(x) + 3.dp.toPx()).coerceAtMost(max(0f, size.width - t.size.width))
                if (tx > lastRight) { drawText(t, topLeft = Offset(tx, 0f)); lastRight = tx + t.size.width + 8.dp.toPx() }
            }
            nowX?.takeIf { it in x0..x1 }?.let { drawLine(l.quiet, Offset(px(it), top), Offset(px(it), bottom), 1.dp.toPx()) }

            series.forEach { s ->
                if (s.points.isEmpty()) return@forEach
                val path = Path().apply { s.points.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(px(x), py(y)) else lineTo(px(x), py(y)) } }
                if (s.fill && s.points.size > 1) drawPath(
                    Path().apply { addPath(path); lineTo(px(s.points.last().first), bottom); lineTo(px(s.points.first().first), bottom); close() },
                    Brush.verticalGradient(listOf(s.color.copy(alpha = 0.22f), s.color.copy(alpha = 0.02f)), top, bottom),
                )
                if (s.points.size > 1) drawPath(path, s.color, style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = if (s.dashed) PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx())) else null))
                if (s.dots || s.points.size == 1) s.points.forEach { (x, y) ->
                    if (s.points.size <= 60) { drawCircle(l.card, 5.dp.toPx(), Offset(px(x), py(y))); drawCircle(s.color, 3.6.dp.toPx(), Offset(px(x), py(y))) }
                }
            }
            snapped?.let { x ->
                drawLine(l.ink, Offset(px(x), top), Offset(px(x), bottom), 1.dp.toPx())
                near(lead, x)?.let { drawCircle(l.card, 8.dp.toPx(), Offset(px(x), py(it))); drawCircle(lead.color, 5.5.dp.toPx(), Offset(px(x), py(it))) }
            }
        }
        if (series.size > 1) Wrap(gap = 14.dp) { series.forEach { Key(it.name, it.color, it.dashed) } }
    }
}

@Composable
fun Key(name: String, color: Color, dashed: Boolean = false) = Row(verticalAlignment = Alignment.CenterVertically) {
    Canvas(Modifier.size(20.dp, 10.dp)) {
        drawLine(color, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 3.dp.toPx(), StrokeCap.Round, if (dashed) PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 6.dp.toPx())) else null)
    }
    Spacer(Modifier.width(6.dp)); Quiet(name)
}

@Composable
fun DotKey(name: String, color: Color, hollow: Boolean = false) = Row(verticalAlignment = Alignment.CenterVertically) {
    Canvas(Modifier.size(12.dp)) { if (hollow) drawCircle(color, size.width / 2 - 1.5.dp.toPx(), style = Stroke(2.5.dp.toPx())) else drawCircle(color) }
    Spacer(Modifier.width(6.dp)); Quiet(name)
}

/** Bars with the value written on each, so nothing has to be read off an axis. */
@Composable
fun BarList(rows: List<Triple<String, Double, String>>, color: Color = look.line1) {
    val top = rows.maxOfOrNull { abs(it.second) }?.takeIf { it > 0 } ?: 1.0
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        rows.forEach { (name, value, text) ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { Fact(name, text); Bar((abs(value) / top).toFloat(), color = color, height = 12.dp) }
        }
    }
}

/** The dose going up like stairs. */
@Composable
fun StepChart(steps: List<Pair<Long, Double>>, today: Long, end: Long, says: String, xLabel: (Long) -> String, yLabel: (Double) -> String) {
    if (steps.isEmpty()) return
    val l = look
    val measure = rememberTextMeasurer()
    val label = Type.label.copy(color = l.ink)
    Canvas(Modifier.fillMaxWidth().height(if (bigText) 230.dp else 180.dp).semantics { contentDescription = says }) {
        val first = steps.first().first; val span = max(1, end - first).toFloat()
        val high = steps.maxOf { it.second }
        val textHigh = measure.measure("0", label).size.height.toFloat()
        val base = size.height - textHigh - 6.dp.toPx(); val top = textHigh + 8.dp.toPx()
        var nameEnd = -1f; var dateEnd = -1f
        class Step(val from: Long, val mg: Double, val x: Float, val w: Float, val h: Float, val now: Boolean)
        val bars = steps.mapIndexed { i, (from, mg) ->
            val to = steps.getOrNull(i + 1)?.first ?: end
            Step(from, mg, (from - first) / span * size.width, (to - from) / span * size.width, ((base - top) * (0.22 + 0.78 * mg / high)).toFloat(), today in from until to || (i == 0 && today < from))
        }
        bars.forEach { with(it) {
            drawRoundRect(if (now) l.line1 else l.line1.copy(alpha = 0.32f), Offset(x + 1.dp.toPx(), base - h), Size(max(2f, w - 2.dp.toPx()), h), CornerRadius(4.dp.toPx()))
        } }
        bars.forEach { with(it) {
            val t = measure.measure(yLabel(mg), label)
            val tx = (x + w / 2 - t.size.width / 2).coerceIn(0f, max(0f, size.width - t.size.width))
            // A name wider than its own bar sits above whatever bars it reaches over.
            val over = bars.filter { b -> b.x < tx + t.size.width && b.x + b.w > tx }.maxOf { b -> b.h }
            if (tx > nameEnd) { drawText(t, topLeft = Offset(tx, base - over - textHigh - 2.dp.toPx())); nameEnd = tx + t.size.width + 6.dp.toPx() }
            val d = measure.measure(xLabel(from), label.copy(color = l.quiet))
            val dx = x.coerceIn(0f, max(0f, size.width - d.size.width))
            if (dx > dateEnd) { drawText(d, topLeft = Offset(dx, size.height - textHigh)); dateEnd = dx + d.size.width + 10.dp.toPx() }
        } }
    }
}

/** A plain figure for picking a spot. Drawn here, the same for everyone. */
@Composable
fun BodyMap(status: List<SiteStatus>, chosen: Site?, next: Site?, modifier: Modifier = Modifier, onPick: (Site) -> Unit) {
    val l = look
    val haptics = LocalHaptics.current
    Box(modifier.fillMaxWidth(), Alignment.Center) {
        Canvas(
            Modifier.widthIn(max = 230.dp).fillMaxWidth().aspectRatio(0.62f).pointerInput(Unit) {
                detectTapGestures { p -> haptics?.tick(); onPick(Site.entries.minBy { hypot(it.x * size.width - p.x, it.y * size.height - p.y) }) }
            }.semantics { contentDescription = "Body map. The spots are also listed below." },
        ) {
            figure(l)
            status.forEach { s ->
                val at = Offset(s.site.x * size.width, s.site.y * size.height)
                val color = when { s.site == chosen -> l.brand; s.site == next -> l.line2; s.resting -> l.quiet; else -> l.line1 }
                drawCircle(l.card, 14.dp.toPx(), at)
                if (s.resting && s.site != chosen) drawCircle(color, 10.dp.toPx(), at, style = Stroke(3.dp.toPx()))
                else drawCircle(color, 11.dp.toPx(), at)
                if (s.site == chosen) {
                    drawLine(l.onBrand, at + Offset(-4.5.dp.toPx(), 0.5.dp.toPx()), at + Offset(-1.dp.toPx(), 4.dp.toPx()), 2.4.dp.toPx(), StrokeCap.Round)
                    drawLine(l.onBrand, at + Offset(-1.dp.toPx(), 4.dp.toPx()), at + Offset(5.dp.toPx(), -3.5.dp.toPx()), 2.4.dp.toPx(), StrokeCap.Round)
                }
            }
        }
    }
}

private fun DrawScope.figure(l: Look) {
    val w = size.width; val h = size.height
    val skin = l.brandSoft
    fun limb(x1: Float, y1: Float, x2: Float, y2: Float, wide: Float) = drawLine(skin, Offset(w * x1, h * y1), Offset(w * x2, h * y2), w * wide, StrokeCap.Round)
    drawCircle(skin, w * 0.105f, Offset(w * 0.5f, h * 0.085f))
    limb(0.5f, 0.15f, 0.5f, 0.22f, 0.09f)
    limb(0.27f, 0.25f, 0.18f, 0.37f, 0.105f); limb(0.18f, 0.37f, 0.12f, 0.52f, 0.085f)
    limb(0.73f, 0.25f, 0.82f, 0.37f, 0.105f); limb(0.82f, 0.37f, 0.88f, 0.52f, 0.085f)
    val body = Path().apply {
        moveTo(w * 0.27f, h * 0.215f); quadraticTo(w * 0.5f, h * 0.18f, w * 0.73f, h * 0.215f)
        quadraticTo(w * 0.71f, h * 0.33f, w * 0.685f, h * 0.42f); quadraticTo(w * 0.70f, h * 0.52f, w * 0.72f, h * 0.60f)
        lineTo(w * 0.28f, h * 0.60f); quadraticTo(w * 0.30f, h * 0.52f, w * 0.315f, h * 0.42f); quadraticTo(w * 0.29f, h * 0.33f, w * 0.27f, h * 0.215f); close()
    }
    drawPath(body, skin)
    limb(0.385f, 0.61f, 0.40f, 0.79f, 0.185f); limb(0.40f, 0.79f, 0.41f, 0.94f, 0.12f)
    limb(0.615f, 0.61f, 0.60f, 0.79f, 0.185f); limb(0.60f, 0.79f, 0.59f, 0.94f, 0.12f)
}

/** BMI on a scale from 15 to 45, with the usual adult cut points marked. */
@Composable
fun BmiScale(bmi: Double) {
    val l = look
    val measure = rememberTextMeasurer()
    val label = Type.label.copy(color = l.quiet)
    Canvas(Modifier.fillMaxWidth().height(if (bigText) 66.dp else 52.dp).semantics { contentDescription = "BMI scale" }) {
        fun x(v: Double) = (size.width * ((v - 15) / 30).coerceIn(0.0, 1.0)).toFloat()
        val y = 14.dp.toPx(); val tall = 12.dp.toPx()
        listOf(15.0, 18.5, 25.0, 30.0, 45.0).zipWithNext().forEachIndexed { i, (a, b) ->
            drawRoundRect(l.line1.copy(alpha = 0.25f + 0.2f * i), Offset(x(a), y), Size(x(b) - x(a) - 2.dp.toPx(), tall), CornerRadius(4.dp.toPx()))
        }
        var end = -1f
        listOf(18.5 to "18.5", 25.0 to "25", 30.0 to "30").forEach { (v, t) ->
            val m = measure.measure(t, label); val tx = x(v) - m.size.width / 2f
            if (tx > end) { drawText(m, topLeft = Offset(tx, y + tall + 4.dp.toPx())); end = tx + m.size.width }
        }
        val at = Offset(x(bmi).coerceIn(9.dp.toPx(), size.width - 9.dp.toPx()), y + tall / 2)
        drawCircle(l.card, 11.dp.toPx(), at); drawCircle(l.ink, 8.dp.toPx(), at)
    }
}

/** A ring that fills up, for the daily tiles. */
@Composable
fun Ring(fraction: Float, icon: Ico, size: Dp = 46.dp, color: Color = look.line1) = Box(Modifier.size(size), Alignment.Center) {
    val l = look
    Canvas(Modifier.fillMaxSize()) {
        val s = Stroke(4.5.dp.toPx(), cap = StrokeCap.Round); val inset = 3.dp.toPx()
        val area = Size(this.size.width - inset * 2, this.size.height - inset * 2)
        drawArc(l.soft, 0f, 360f, false, Offset(inset, inset), area, style = s)
        if (fraction > 0) drawArc(color, -90f, 360f * fraction.coerceIn(0f, 1f), false, Offset(inset, inset), area, style = s)
    }
    Pic(icon, tint = if (fraction >= 1f) color else l.ink, size = size * 0.44f)
}

/** A small trend with no numbers, next to a number that says it. */
@Composable
fun MiniLine(values: List<Float>, color: Color = look.line1) = Canvas(Modifier.fillMaxWidth().height(44.dp)) {
    val low = values.min(); val span = (values.max() - low).coerceAtLeast(0.01f); val pad = 5.dp.toPx()
    val path = Path()
    values.forEachIndexed { i, v ->
        val p = Offset(pad + (size.width - pad * 2) * i / (values.size - 1), pad + (size.height - pad * 2) * (1 - (v - low) / span))
        if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
        if (i == values.lastIndex) drawCircle(color, 4.dp.toPx(), p)
    }
    drawPath(path, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}
