package io.github.dathaze20.weekbyweek.data

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.StaticLayout
import android.text.TextPaint
import io.github.dathaze20.weekbyweek.core.MedicineState
import io.github.dathaze20.weekbyweek.core.Say
import io.github.dathaze20.weekbyweek.core.Site
import io.github.dathaze20.weekbyweek.core.Units
import io.github.dathaze20.weekbyweek.core.Weights
import java.io.OutputStream

/** A plain summary for a doctor visit. It only repeats what was logged. */
object PdfSummary {
    sealed interface Line {
        data class Title(val text: String) : Line
        data class Heading(val text: String) : Line
        data class Text(val text: String) : Line
        data class Row(val left: String, val right: String) : Line
        data class Chart(val points: List<Pair<Long, Double>>, val unit: String) : Line
    }

    fun lines(data: AppData, today: Long, days: Int): List<Line> = buildList {
        val s = data.settings
        val from = today - days + 1
        val metric = s.metric
        add(Line.Title("Medicine and weight summary"))
        if (s.name.isNotBlank()) add(Line.Text(s.name))
        add(Line.Text("${Say.fullDate(from)} to ${Say.fullDate(today)}. Logged by the patient in the Week by Week app."))

        data.medicines.forEach { m ->
            val state = MedicineState(data, m, today)
            val shots = state.logs.filter { it.day in from..today }
            if (m.archived && shots.isEmpty()) return@forEach
            add(Line.Heading(m.name + if (m.generic.isNotBlank()) " (${m.generic.lowercase()})" else ""))
            if (m.archived) add(Line.Text("No longer taking"))
            state.currentMg?.let { add(Line.Row("Current dose", "${Units.mg(it)}, ${Say.every(state.everyDays).lowercase()}")) }
            add(Line.Row("Started", Say.fullDate(m.startDay)))
            state.lastTaken?.let { add(Line.Row("Last dose", "${Units.mg(it.mg)} on ${Say.fullDate(it.day)}")) }
            state.adherence.percent?.let { add(Line.Row("Doses taken", "${state.adherence.taken} of ${state.adherence.expected} expected ($it%)")) }
            if (shots.isNotEmpty()) {
                add(Line.Text("Doses in this period"))
                shots.forEach {
                    val where = Site.of(it.site)?.let { site -> ", ${site.label.lowercase()}" }.orEmpty()
                    add(Line.Row("${Say.fullDate(it.day)}, ${Say.time(it.minute)}", if (it.skipped) "Skipped" else Units.mg(it.mg) + where))
                    if (it.note.isNotBlank()) add(Line.Text("    Note: ${it.note}"))
                }
            }
            val changes = state.changes.filter { it.day in from..today }
            if (changes.isNotEmpty()) {
                add(Line.Text("Prescription changes"))
                changes.forEach { add(Line.Row(Say.fullDate(it.day), it.what + if (it.note.isBlank()) "" else " (${it.note})")) }
            }
        }

        val weights = Weights.daily(data.weights).filter { it.day in from..today }
        if (weights.isNotEmpty()) {
            add(Line.Heading("Weight"))
            add(Line.Row("First in this period", "${Units.weight(weights.first().kg, metric)} on ${Say.fullDate(weights.first().day)}"))
            add(Line.Row("Latest", "${Units.weight(weights.last().kg, metric)} on ${Say.fullDate(weights.last().day)}"))
            val change = weights.last().kg - weights.first().kg
            add(Line.Row("Change", "${if (change > 0) "+" else ""}${Units.weight(change, metric)}"))
            s.heightCm?.let { add(Line.Row("BMI", Units.one(Units.bmi(weights.last().kg, it)))) }
            if (weights.size > 1) add(Line.Chart(weights.map { it.day to Units.kgToShown(it.kg, metric) }, Units.weightUnit(metric)))
        }
        val effects = data.sideEffects.filter { it.day in from..today }
        if (effects.isNotEmpty()) {
            add(Line.Heading("Side effects"))
            effects.groupBy { it.name }.entries.sortedByDescending { it.value.size }.forEach { (name, list) ->
                add(Line.Row(name, "${Say.count(list.size, "time")}, worst ${list.maxOf { it.severity }} out of 10, last on ${Say.fullDate(list.maxOf { it.day })}"))
            }
        }
        val sugar = data.bloodSugar.filter { it.day in from..today }
        if (sugar.isNotEmpty()) {
            add(Line.Heading("Blood sugar"))
            sugar.groupBy { it.moment }.forEach { (moment, list) ->
                add(Line.Row(moment, "average ${Units.trim(list.map { it.mgDl }.average(), 0)} mg/dL, from ${Units.trim(list.minOf { it.mgDl }, 0)} to ${Units.trim(list.maxOf { it.mgDl }, 0)}, ${Say.count(list.size, "reading")}"))
            }
        }
        add(Line.Heading("About this summary"))
        add(Line.Text("These are the patient's own entries and have not been checked by anyone. This is not medical advice."))
    }

    private const val WIDE = 612
    private const val HIGH = 792

    fun write(lines: List<Line>, out: OutputStream) {
        val doc = PdfDocument()
        var number = 0
        var page: PdfDocument.Page? = null
        draw(lines) {
            page?.let(doc::finishPage)
            number++
            doc.startPage(PdfDocument.PageInfo.Builder(WIDE, HIGH, number).create()).also { page = it }.canvas
        }
        page?.let(doc::finishPage)
        doc.writeTo(out)
        doc.close()
    }

    /** Draws US Letter pages at 72 dots an inch. [newPage] hands over a blank one each time it is called. */
    fun draw(lines: List<Line>, newPage: () -> Canvas) {
        val edge = 48f
        val room = WIDE - edge * 2
        fun paint(size: Float, bold: Boolean = false, color: Int = 0xFF1B2B2A.toInt()) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size; this.color = color; typeface = Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
        }
        val title = paint(20f, bold = true, color = 0xFF0E5B57.toInt())
        val heading = paint(14f, bold = true, color = 0xFF0E5B57.toInt())
        val body = paint(10.5f)
        val soft = paint(10.5f, color = 0xFF5A6B69.toInt())
        var canvas = newPage()
        var y = edge
        fun space(need: Float) {
            if (y + need <= HIGH - edge) return
            canvas = newPage()
            y = edge
        }
        fun layout(text: String, paint: TextPaint, width: Float) = StaticLayout.Builder.obtain(text, 0, text.length, paint, width.toInt()).build()
        fun draw(layout: StaticLayout, x: Float, top: Float) { canvas.save(); canvas.translate(x, top); layout.draw(canvas); canvas.restore() }

        lines.forEach { line ->
            when (line) {
                is Line.Title -> layout(line.text, title, room).let { space(it.height + 6f); draw(it, edge, y); y += it.height + 6 }
                is Line.Heading -> layout(line.text, heading, room).let { space(it.height + 40f); y += 12; draw(it, edge, y); y += it.height + 5 }
                is Line.Text -> layout(line.text, soft, room).let { space(it.height + 4f); draw(it, edge, y); y += it.height + 4 }
                is Line.Row -> {
                    val left = layout(line.left, soft, room * 0.38f)
                    val right = layout(line.right, body, room * 0.6f)
                    val tall = maxOf(left.height, right.height)
                    space(tall + 4f)
                    draw(left, edge, y); draw(right, edge + room * 0.4f, y); y += tall + 4
                }
                is Line.Chart -> {
                    space(150f)
                    val top = y + 8; val tall = 120f; val left = edge + 40; val across = room - 40
                    val low = line.points.minOf { it.second }; val top2 = line.points.maxOf { it.second }
                    val span = (top2 - low).coerceAtLeast(1.0)
                    val first = line.points.first().first; val days = (line.points.last().first - first).coerceAtLeast(1)
                    val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0E5B57.toInt(); strokeWidth = 1.6f; style = Paint.Style.STROKE }
                    val grid = Paint().apply { color = 0xFFD5E0DE.toInt(); strokeWidth = 0.6f }
                    listOf(low, low + span / 2, low + span).forEach { v ->
                        val gy = (top + tall - tall * (v - low) / span).toFloat()
                        canvas.drawLine(left, gy, left + across, gy, grid)
                        canvas.drawText(Units.one(v), edge, gy + 4, soft)
                    }
                    var before: Pair<Float, Float>? = null
                    line.points.forEach { (d, v) ->
                        val px = left + across * (d - first) / days; val py = (top + tall - tall * (v - low) / span).toFloat()
                        before?.let { canvas.drawLine(it.first, it.second, px, py, stroke) }
                        before = px to py
                    }
                    y = top + tall + 14
                }
            }
        }
    }

    /** Every dose and weigh-in as a table for a spreadsheet. */
    fun csv(data: AppData): String = buildString {
        fun cell(text: String) = if (text.any { it in ",\"\n" }) "\"" + text.replace("\"", "\"\"") + "\"" else text
        fun safe(text: String) = cell(if (text.firstOrNull() in setOf('=', '+', '-', '@')) "'$text" else text)
        appendLine("date,time,type,name,value,unit,place,note")
        data.doses.sortedBy { it.at }.forEach { d ->
            val name = data.medicines.firstOrNull { it.id == d.medicineId }?.name.orEmpty()
            appendLine(listOf(java.time.LocalDate.ofEpochDay(d.day).toString(), Say.time(d.minute), if (d.skipped) "skipped dose" else "dose", safe(name), Units.trim(d.mg), "mg", Site.of(d.site)?.label.orEmpty(), safe(d.note)).joinToString(","))
        }
        data.weights.sortedBy { it.at }.forEach { appendLine("${java.time.LocalDate.ofEpochDay(it.day)},,weight,,${Units.one(Units.kgToShown(it.kg, data.settings.metric))},${Units.weightUnit(data.settings.metric)},,") }
        data.sideEffects.sortedBy { it.at }.forEach { appendLine("${java.time.LocalDate.ofEpochDay(it.day)},${Say.time(it.minute)},side effect,${safe(it.name)},${it.severity},out of 10,,${safe(it.note)}") }
        data.bloodSugar.sortedBy { it.at }.forEach { appendLine("${java.time.LocalDate.ofEpochDay(it.day)},${Say.time(it.minute)},blood sugar,${safe(it.moment)},${Units.trim(it.mgDl, 0)},mg/dL,,${safe(it.note)}") }
    }
}
