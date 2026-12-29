package io.github.dathaze20.weekbyweek.data

import android.content.Context
import android.database.Cursor
import androidx.room.withTransaction
import org.json.JSONArray
import org.json.JSONObject
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** A problem worth showing in plain words. */
class BackupException(message: String) : Exception(message)

data class BackupSummary(val doses: Int, val weights: Int, val medicines: Int, val photos: Int, val createdAt: Long)

/**
 * One file with everything in it: every table and every picture. It lists the tables by asking the database,
 * so a table added later is included without anyone having to remember it.
 *
 * Restoring reads and checks the whole file first, tries it out in a separate database, and only then replaces
 * what is on the phone, all in one transaction. What was there before is kept in a safety copy.
 */
class Backup(private val context: Context, private val db: Db, private val photos: Photos) {
    private val work = File(context.cacheDir, "backup").apply { mkdirs() }
    val safetyCopy = File(context.filesDir, "before-last-restore.wbw")

    suspend fun write(out: OutputStream, password: CharArray?) {
        val body = JSONObject()
        var names = emptySet<String>()
        db.withTransaction {
            names = Photos.used(db.store().everything())
            val sql = db.openHelper.writableDatabase
            body.put("app", APP).put("format", FORMAT).put("schema", sql.version).put("createdAt", System.currentTimeMillis())
            val tables = JSONObject()
            tableNames(db).forEach { table ->
                sql.query("SELECT * FROM `$table`").use { c ->
                    val rows = JSONArray()
                    while (c.moveToNext()) rows.put(JSONArray().also { row ->
                        for (i in 0 until c.columnCount) row.put(
                            when (c.getType(i)) {
                                Cursor.FIELD_TYPE_NULL -> JSONObject.NULL
                                Cursor.FIELD_TYPE_INTEGER -> c.getLong(i)
                                // As text, so 5.0 comes back as 5.0 and nothing is rounded.
                                Cursor.FIELD_TYPE_FLOAT -> JSONObject().put("n", c.getDouble(i).toString())
                                else -> c.getString(i)
                            },
                        )
                    })
                    tables.put(table, JSONObject().put("columns", JSONArray(c.columnNames.toList())).put("rows", rows))
                }
            }
            body.put("tables", tables).put("pictures", JSONArray(names.filter { photos.file(it).exists() }))
        }
        val target = if (password != null) SealedOutput(out, password) else out
        val zip = ZipOutputStream(target)
        zip.putNextEntry(ZipEntry("data.json"))
        zip.write(body.toString().toByteArray())
        zip.closeEntry()
        names.map(photos::file).filter { it.exists() }.forEach { file ->
            zip.putNextEntry(ZipEntry("photos/${file.name}"))
            file.inputStream().use { it.copyTo(zip) }
            zip.closeEntry()
        }
        zip.finish()
        if (target is SealedOutput) target.finish()
        out.flush()
    }

    /** Reads the file back and tries it in a separate database. Nothing on the phone changes. */
    suspend fun check(input: InputStream, password: CharArray?): BackupSummary = stage(input, password).summary

    suspend fun restore(input: InputStream, password: CharArray?): BackupSummary {
        val staged = stage(input, password)
        val part = File(safetyCopy.path + ".part")
        part.outputStream().use { write(it, null) }
        // Undoing reads the safety copy itself, so it is only replaced after staging above has finished with it.
        if (!part.renameTo(safetyCopy)) throw BackupException("Could not save a safety copy, so nothing was changed.")
        staged.pictures.forEach { it.copyTo(photos.file(it.name), overwrite = true) }
        db.withTransaction { insertAll(db, staged.tables) }
        photos.keepOnly(Photos.used(db.store().everything()))
        clearWork()
        return staged.summary
    }

    fun needsPassword(input: InputStream): Boolean {
        val head = ByteArray(MAGIC.size)
        return input.readFully(head) == head.size && head.contentEquals(MAGIC)
    }

    private class Staged(val tables: JSONObject, val pictures: List<File>, val summary: BackupSummary)

    private fun clearWork() { work.listFiles()?.forEach { it.deleteRecursively() } }

    private suspend fun stage(input: InputStream, password: CharArray?): Staged {
        clearWork()
        val head = ByteArray(MAGIC.size)
        val got = input.readFully(head)
        val sealed = got == head.size && head.contentEquals(MAGIC)
        if (sealed && password == null) throw BackupException("This backup needs its password.")
        if (!sealed && (got < 2 || head[0] != 'P'.code.toByte() || head[1] != 'K'.code.toByte())) throw BackupException(NOT_OURS)
        val plain = File(work, "plain.zip")
        plain.outputStream().use { out ->
            if (sealed) openSealed(input, password!!, out) else { out.write(head, 0, got); input.copyTo(out) }
        }

        var json: JSONObject? = null
        val pictures = ArrayList<File>()
        try {
            ZipInputStream(plain.inputStream().buffered()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    val picture = entry.name.removePrefix("photos/")
                    when {
                        entry.name == "data.json" -> json = JSONObject(zip.readBytes().decodeToString())
                        entry.name.startsWith("photos/") && Photos.SAFE_NAME.matches(picture) ->
                            pictures += File(work, picture).also { file -> file.outputStream().use { zip.copyTo(it) } }
                    }
                }
            }
        } catch (e: Exception) {
            throw BackupException("This backup file is damaged. Nothing was changed.")
        }
        val body = json?.takeIf { it.optString("app") == APP } ?: throw BackupException(NOT_OURS)
        val ours = db.openHelper.readableDatabase.version
        if (body.optInt("format") > FORMAT || body.optInt("schema") > ours)
            throw BackupException("This backup was made by a newer version of the app. Update the app first, then restore.")
        val tables = body.optJSONObject("tables") ?: throw BackupException("This backup file is damaged. Nothing was changed.")

        val trial = Db.inMemory(context)
        val data = try {
            trial.withTransaction { insertAll(trial, tables) }
            trial.store().everything()
        } catch (e: Exception) {
            throw BackupException("This backup could not be read. Nothing was changed.")
        } finally {
            trial.close()
        }
        val have = pictures.map { it.name }.toSet()
        if (!have.containsAll(Photos.used(data).filter { it in namesIn(body) })) throw BackupException("This backup file is damaged. Nothing was changed.")
        return Staged(tables, pictures, BackupSummary(data.doses.size, data.weights.size, data.medicines.size, data.photos.size, body.optLong("createdAt")))
    }

    /** Pictures the file says it carries. Older files without the list are not held to it. */
    private fun namesIn(body: JSONObject): Set<String> =
        body.optJSONArray("pictures")?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() }.orEmpty()

    companion object {
        private const val APP = "week-by-week"
        private const val FORMAT = 1
        private const val NOT_OURS = "This is not a Week by Week backup file."
        private val MAGIC = "WBWSEAL1".toByteArray()
        private const val ROUNDS = 310_000
        private const val CHUNK = 64 * 1024
        private const val TAG = 16

        fun tableNames(db: Db): List<String> =
            db.openHelper.readableDatabase.query(
                "SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%' AND name NOT IN ('android_metadata', 'room_master_table') ORDER BY name",
            ).use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }

        fun clearAll(db: Db) = tableNames(db).forEach { db.openHelper.writableDatabase.execSQL("DELETE FROM `$it`") }

        private fun columns(db: Db, table: String): Set<String> =
            db.openHelper.writableDatabase.query("SELECT * FROM `$table` LIMIT 0").use { it.columnNames.toSet() }

        private fun insertAll(db: Db, tables: JSONObject) {
            clearAll(db)
            val sql = db.openHelper.writableDatabase
            tableNames(db).forEach { table ->
                val saved = tables.optJSONObject(table) ?: return@forEach
                val names = saved.getJSONArray("columns").let { a -> (0 until a.length()).map { a.getString(it) } }
                val ours = columns(db, table)
                val use = names.indices.filter { names[it] in ours }
                val insert = "INSERT INTO `$table` (${use.joinToString { "`${names[it]}`" }}) VALUES (${use.joinToString { "?" }})"
                val rows = saved.getJSONArray("rows")
                for (r in 0 until rows.length()) {
                    val row = rows.getJSONArray(r)
                    sql.execSQL(insert, Array<Any?>(use.size) { i ->
                        when (val v = row.get(use[i])) {
                            JSONObject.NULL -> null
                            is JSONObject -> v.getString("n").toDouble()
                            is Number -> v.toLong()
                            else -> v.toString()
                        }
                    })
                }
            }
        }

        private fun InputStream.readFully(into: ByteArray): Int {
            var n = 0
            while (n < into.size) { val r = read(into, n, into.size - n); if (r < 0) break; n += r }
            return n
        }

        private fun key(password: CharArray, salt: ByteArray, rounds: Int) = SecretKeySpec(
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(password, salt, rounds, 256)).encoded, "AES",
        )

        /** Each piece is sealed with its place in line and whether it is the last, so none can be cut off or moved. */
        private fun cipher(mode: Int, key: SecretKeySpec, prefix: ByteArray, index: Int, last: Boolean): Cipher =
            Cipher.getInstance("AES/GCM/NoPadding").apply {
                val place = byteArrayOf((index ushr 24).toByte(), (index ushr 16).toByte(), (index ushr 8).toByte(), index.toByte())
                init(mode, key, GCMParameterSpec(TAG * 8, prefix + place))
                updateAAD(byteArrayOf(if (last) 1 else 0))
            }

        private class SealedOutput(out: OutputStream, password: CharArray) : OutputStream() {
            private val data = DataOutputStream(out)
            private val prefix = ByteArray(8).also { SecureRandom().nextBytes(it) }
            private val key: SecretKeySpec
            private val buffer = ByteArray(CHUNK)
            private var used = 0
            private var index = 0

            init {
                val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
                key = key(password, salt, ROUNDS)
                data.write(MAGIC); data.writeInt(ROUNDS); data.write(salt); data.write(prefix)
            }

            private fun seal(last: Boolean) {
                val bytes = cipher(Cipher.ENCRYPT_MODE, key, prefix, index++, last).doFinal(buffer, 0, used)
                data.writeBoolean(last); data.writeInt(bytes.size); data.write(bytes)
                used = 0
            }

            override fun write(b: Int) { write(byteArrayOf(b.toByte()), 0, 1) }
            override fun write(b: ByteArray, off: Int, len: Int) {
                var at = off
                var left = len
                while (left > 0) {
                    if (used == CHUNK) seal(last = false)
                    val n = minOf(left, CHUNK - used)
                    System.arraycopy(b, at, buffer, used, n)
                    used += n; at += n; left -= n
                }
            }

            fun finish() { seal(last = true); data.flush() }
        }

        /** Expects the opening bytes to have been read already. */
        private fun openSealed(input: InputStream, password: CharArray, out: OutputStream) {
            val data = DataInputStream(input.buffered())
            var index = 0
            try {
                val rounds = data.readInt()
                if (rounds !in 10_000..5_000_000) throw BackupException("This backup file is damaged. Nothing was changed.")
                val salt = ByteArray(16).also(data::readFully)
                val prefix = ByteArray(8).also(data::readFully)
                val key = key(password, salt, rounds)
                while (true) {
                    val last = data.readBoolean()
                    val size = data.readInt()
                    if (size !in TAG..CHUNK + TAG) throw BackupException("This backup file is damaged. Nothing was changed.")
                    val bytes = ByteArray(size).also(data::readFully)
                    out.write(cipher(Cipher.DECRYPT_MODE, key, prefix, index++, last).doFinal(bytes))
                    if (last) break
                }
            } catch (e: GeneralSecurityException) {
                throw BackupException(if (index <= 1) "That password does not open this backup." else "This backup file is damaged. Nothing was changed.")
            } catch (e: EOFException) {
                throw BackupException("This backup file is cut short. Nothing was changed.")
            }
        }
    }
}
