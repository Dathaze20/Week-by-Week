package io.github.dathaze20.weekbyweek.data

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import io.github.dathaze20.weekbyweek.core.Form
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.ZoneId
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class StorageTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private lateinit var db: Db
    private lateinit var photos: Photos
    private lateinit var repo: Repo
    private lateinit var backup: Backup
    private val now = ZonedDateTime.of(2027, 1, 10, 10, 0, 0, 0, ZoneId.of("America/New_York"))
    private val today = now.toLocalDate().toEpochDay()
    private val ms = now.toInstant().toEpochMilli()

    @Before fun open() {
        db = Db.inMemory(context); photos = Photos(context); repo = Repo(db, photos) { now }; backup = Backup(context, db, photos)
    }
    @After fun close() = db.close()

    /** Something made up in every single table. */
    private suspend fun fill() {
        val face = photos.save(Bitmap.createBitmap(20, 20, Bitmap.Config.ARGB_8888))
        val progress = photos.save(Bitmap.createBitmap(30, 40, Bitmap.Config.ARGB_8888))
        repo.settings { it.copy(name = "Sam \"Q\" 🌿", avatar = "photo:$face", setupDone = true, goalKg = 70.123456789) }
        val id = repo.add(NewMedicine(
            Medicine(known = "ozempic", name = "Ozempic", generic = "Semaglutide", form = Form.PEN.name, startDay = today, discardDays = 56),
            today, 7, listOf(PlanStep(medicineId = 0, fromDay = today, mg = 0.25), PlanStep(medicineId = 0, fromDay = today + 28, mg = 0.5)), 4,
        ))
        repo.saveDose(DoseLog(medicineId = id, at = ms, day = today, minute = 600, slotDay = today, mg = 0.25, site = "THIGH_LEFT", note = "line one\nline two"), newPen = true)
        repo.pause(id, today + 30, today + 40, true, "surgery")
        repo.save(WeightLog(at = ms, day = today, kg = 81.23456789)); repo.save(MeasureLog(at = ms, day = today, waistCm = 90.0))
        repo.save(CheckIn(day = today, at = ms, feeling = 3, sleepHours = 7.5)); repo.save(SideEffectLog(at = ms, day = today, minute = 600, name = "Nausea", severity = 3))
        repo.save(IntakeLog(at = ms, day = today, kind = Intake.WATER.name, amount = 250.0))
        repo.save(BloodSugarLog(at = ms, day = today, minute = 600, mgDl = 101.0, moment = "Fasting")); repo.save(ProgressPhoto(at = ms, day = today, file = progress))
    }

    private fun save(password: String? = null) = runBlocking { ByteArrayOutputStream().also { backup.write(it, password?.toCharArray()) }.toByteArray() }
    private fun restore(bytes: ByteArray, password: String? = null) = runBlocking { backup.restore(ByteArrayInputStream(bytes), password?.toCharArray()) }

    @Test fun `every table is in the sample, so every table is tested`() = runBlocking {
        fill()
        Backup.tableNames(db).also { assertEquals(15, it.size) }.forEach { table ->
            db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM `$table`").use { it.moveToFirst(); assertTrue(table, it.getInt(0) > 0) }
        }
    }

    @Test fun `a backup brings back exactly what was there`() = runBlocking {
        fill()
        val before = repo.read()
        listOf(null, "correct horse").forEach { password ->
            val file = save(password)
            repo.deleteEverything()
            assertEquals(AppData(), repo.read()); assertTrue(photos.dir.listFiles()!!.isEmpty())
            val summary = restore(file, password)
            assertEquals(before, repo.read())
            assertEquals(Photos.used(before), photos.dir.list()!!.toSet())
            assertEquals(1, summary.doses)
        }
    }

    @Test fun `a protected backup shows nothing readable`() = runBlocking {
        fill()
        val file = save("correct horse")
        assertTrue(backup.needsPassword(ByteArrayInputStream(file)))
        assertFalse(String(file, Charsets.ISO_8859_1).contains("Ozempic") || String(file, Charsets.ISO_8859_1).contains("data.json"))
    }

    private fun failsAndKeeps(bytes: ByteArray, password: String?, words: String) {
        val before = runBlocking { repo.read() }
        val error = assertThrows(BackupException::class.java) { restore(bytes, password) }
        assertTrue(error.message, error.message!!.contains(words))
        assertEquals(before, runBlocking { repo.read() })
    }

    @Test fun `bad files change nothing`() = runBlocking {
        fill()
        val sealed = save("right"); val open = save()
        failsAndKeeps(sealed, "wrong", "password")
        failsAndKeeps(sealed, null, "needs its password")
        failsAndKeeps(sealed.copyOf(sealed.size - 40), "right", "cut short")
        failsAndKeeps(sealed.clone().also { it[it.size - 20] = (it[it.size - 20] + 1).toByte() }, "right", "")
        failsAndKeeps(open.copyOf(open.size / 3), null, "")
        failsAndKeeps("just a text file".toByteArray(), null, "not a Week by Week backup")
        failsAndKeeps(ByteArray(0), null, "not a Week by Week backup")
    }

    @Test fun `a restore can be undone`() = runBlocking {
        fill(); val old = save()
        repo.save(WeightLog(at = ms + 1, day = today, kg = 80.0))
        val newer = repo.read()
        restore(old)
        assertFalse(newer == repo.read())
        backup.safetyCopy.inputStream().use { backup.restore(it, null) }
        assertEquals(newer, repo.read())
    }

    /** Rewrites data.json inside an unprotected backup. */
    private fun edit(file: ByteArray, change: (org.json.JSONObject) -> Unit): ByteArray {
        val out = ByteArrayOutputStream()
        java.util.zip.ZipInputStream(file.inputStream()).use { zip ->
            java.util.zip.ZipOutputStream(out).use { made ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    val bytes = zip.readBytes()
                    made.putNextEntry(java.util.zip.ZipEntry(entry.name))
                    made.write(if (entry.name == "data.json") org.json.JSONObject(bytes.decodeToString()).also(change).toString().toByteArray() else bytes)
                    made.closeEntry()
                }
            }
        }
        return out.toByteArray()
    }

    @Test fun `an older backup without a newer table still opens`() = runBlocking {
        fill()
        val before = repo.read()
        restore(edit(save()) { it.getJSONObject("tables").remove("BloodSugarLog") })
        assertEquals(before.copy(bloodSugar = emptyList()), repo.read())
    }

    @Test fun `a backup from a newer app or with a missing picture is refused`() = runBlocking {
        fill()
        failsAndKeeps(edit(save()) { it.put("schema", 99) }, null, "newer version")
        failsAndKeeps(edit(save()) { it.getJSONArray("pictures").put("gone.jpg"); it.getJSONObject("tables").getJSONObject("ProgressPhoto").getJSONArray("rows").getJSONArray(0).put(3, "gone.jpg") }, null, "damaged")
    }

    @Test fun `editing keeps one record and deleting removes it`() = runBlocking {
        fill()
        val dose = repo.read().doses.single()
        repo.saveDose(dose.copy(mg = 0.5, site = null))
        assertEquals(0.5, repo.read().doses.single().mg, 0.0)
        repo.deleteDose(dose.id)
        assertTrue(repo.read().doses.isEmpty())
        repo.saveDose(dose)
        assertEquals(dose, repo.read().doses.single())
    }

    @Test fun `adding a medicine never logs a shot`() = runBlocking {
        repo.add(NewMedicine(Medicine(known = "wegovy", name = "Wegovy", generic = "", form = "PEN", startDay = today - 60), today, 7, listOf(PlanStep(medicineId = 0, fromDay = today, mg = 1.0))))
        assertTrue(repo.read().doses.isEmpty())
    }

    @Test fun `health connect can sync twice and a deleted weigh in stays gone`() = runBlocking {
        val r = HealthReadings(listOf(WeightLog(at = ms, day = today, kg = 80.0, externalId = "a")), listOf(DayTotal(today, Intake.STEPS, 4000.0, ms)))
        repo.importHealth(r); repo.importHealth(r)
        assertEquals(1, repo.read().weights.size); assertEquals(4000.0, repo.read().intake.sumOf { it.amount }, 0.0)
        repo.deleteWeight(repo.read().weights.single()); repo.importHealth(r)
        assertTrue(repo.read().weights.isEmpty())
    }

    @Test fun `the doctor summary holds the facts and spreadsheets stay safe`() = runBlocking {
        fill()
        repo.save(SideEffectLog(at = ms, day = today, minute = 600, name = "=HYPERLINK(1)", severity = 1))
        val lines = PdfSummary.lines(repo.read(), today, 90)
        assertTrue(lines.any { it is PdfSummary.Line.Row && it.right.contains("0.25 mg") })
        assertTrue(lines.any { it == PdfSummary.Line.Heading("Side effects") })
        val pages = ArrayList<Bitmap>()
        PdfSummary.draw(lines + lines + lines + lines) { Bitmap.createBitmap(612, 792, Bitmap.Config.ARGB_8888).also(pages::add).let(::Canvas) }
        assertTrue(pages.size > 1)
        val csv = PdfSummary.csv(repo.read())
        assertTrue(csv.contains("'=HYPERLINK")); assertTrue(csv.contains("\"line one\nline two\""))
    }
}
