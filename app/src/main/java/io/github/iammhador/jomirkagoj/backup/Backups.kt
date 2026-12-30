package io.github.iammhador.jomirkagoj.backup

import io.github.iammhador.jomirkagoj.domain.State
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.content.FileProvider
import androidx.work.*
import io.github.iammhador.jomirkagoj.App
import io.github.iammhador.jomirkagoj.data.AppDatabase
import io.github.iammhador.jomirkagoj.data.Vault
import io.github.iammhador.jomirkagoj.data.Vault.Companion.readLimited
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** [missing] counts photos that could not be read on this phone. */
class MadeBackup(val file: File, val missing: Int)

data class BackupPreview(val made: Long, val properties: Int, val papers: Int, val photos: Int, val reminders: Int, val missing: Int)

class Backups(private val app: App) {
    private val work = File(app.cacheDir, "backup")
    // Not in the cache: Android may empty that at any moment.
    private val restoreDir = File(app.noBackupFilesDir, "restore")
    private var unpacked = 0
    private var used = false

    fun fileName(): String = "jomir-kagoj-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmm", java.util.Locale.ROOT)) + ".jkbackup"

    /** Written on the phone and read back in full before it goes anywhere, so a bad file is never handed over. */
    @Synchronized fun make(password: CharArray): MadeBackup {
        val old = System.currentTimeMillis() - 24 * 3_600_000L
        work.apply { mkdirs() }.listFiles()?.filter { it.isFile && it.lastModified() < old }?.forEach { it.delete() }
        // Its own name, so an automatic and a manual backup never share a file.
        val out = File.createTempFile("new", ".jkbackup", work)
        var missing = 0; var written = 0; var expected = 0
        try {
            val sealed = BackupCrypto.encrypting(out.outputStream().buffered(), password)
            ZipOutputStream(sealed).use { z ->
                val json = dump(); expected = json.getJSONObject("tables").getJSONArray("papers").length()
                z.putNextEntry(ZipEntry(DATA)); z.write(json.toString().toByteArray()); z.closeEntry()
                val rows = json.getJSONObject("tables").getJSONArray("attachments")
                for (i in 0 until rows.length()) {
                    val id = rows.getJSONObject(i).getString("id")
                    val bytes = app.vault.get(id)
                    if (bytes == null) { missing++; continue }
                    z.putNextEntry(ZipEntry("files/$id")); z.write(bytes); z.closeEntry(); written++
                }
            }
            BackupCrypto.checking(out.inputStream().buffered(), sealed).use { s ->
                var papers = -1; var photos = 0
                ZipInputStream(s).let { z ->
                    while (true) {
                        val e = z.nextEntry ?: break
                        if (e.name == DATA) papers = JSONObject(z.readBytes().decodeToString()).getJSONObject("tables").getJSONArray("papers").length()
                        else { z.copyTo(Sink); photos++ }
                    }
                }
                s.copyTo(Sink)
                if (papers != expected || photos != written) throw IOException("backup check failed")
            }
            return MadeBackup(out, missing)
        } catch (e: Exception) { out.delete(); throw e }
    }

    /** Removes the empty file that the phone made for us. The person may have picked an older backup instead: that one stays. */
    fun dropEmpty(uri: Uri) {
        try {
            val size = app.contentResolver.query(uri, arrayOf(DocumentsContract.Document.COLUMN_SIZE), null, null, null)?.use { if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else null }
            if (size == 0L) DocumentsContract.deleteDocument(app.contentResolver, uri)
        } catch (e: Exception) { }
    }

    /** Returns how many photos could not be read. */
    fun saveTo(uri: Uri, password: CharArray): Int {
        val made = make(password); val f = made.file; var opened = false
        try {
            try {
                app.contentResolver.openOutputStream(uri, "wt")!!.use { o -> opened = true; f.inputStream().use { if (it.copyTo(o) != f.length()) throw IOException("short copy") } }
            } catch (e: Exception) {
                // Do not leave a half-written file that looks like a good backup.
                if (opened) try { DocumentsContract.deleteDocument(app.contentResolver, uri) } catch (x: Exception) { } else dropEmpty(uri)
                throw e
            }
            saved(made.missing); return made.missing
        } finally { f.delete() }
    }

    fun shareIntent(password: CharArray): Pair<Intent, Int> {
        val made = make(password); val f = made.file
        val dir = File(app.cacheDir, "shared").apply { mkdirs() }
        val named = File(dir, fileName())
        if (!f.renameTo(named)) { f.copyTo(named, true); f.delete() }
        val uri = FileProvider.getUriForFile(app, app.packageName + ".files", named)
        return Intent(Intent.ACTION_SEND).setType("application/octet-stream").putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply { clipData = android.content.ClipData.newRawUri(null, uri) } to made.missing
    }

    private fun saved(missing: Int) = app.settings.update { it.copy(photosMissing = missing > 0, lastBackup = System.currentTimeMillis(), changedSinceBackup = false, autoError = false) }

    /** Reads and checks the whole file. Nothing on the phone changes yet. */
    @Synchronized fun open(uri: Uri, password: CharArray): BackupPreview {
        used = true; restoreDir.deleteRecursively(); File(restoreDir, "files").mkdirs()
        try {
            var data: JSONObject? = null
            val raw = app.contentResolver.openInputStream(uri) ?: throw IOException("cannot open")
            raw.buffered().use { r ->
                BackupCrypto.decrypting(r, password).let { s ->
                    val z = ZipInputStream(s)
                    while (true) {
                        val e = z.nextEntry ?: break
                        val id = e.name.removePrefix("files/")
                        when {
                            e.name == DATA -> data = JSONObject(z.readLimited(200 * 1024 * 1024).decodeToString())
                            // Only plain ids are accepted, so a file name can never point outside the folder.
                            e.name.startsWith("files/") && Vault.ID.matches(id) ->
                                File(restoreDir, "files/$id").writeBytes(app.vault.seal(z.readLimited(Vault.MAX_BYTES)))
                        }
                    }
                    s.copyTo(Sink) // reach the end, so a cut file is noticed
                }
            }
            val d = data ?: throw DamagedBackupException("no data")
            if (d.getInt("format") > FORMAT) throw NewerBackupException()
            File(restoreDir, DATA).writeBytes(app.vault.seal(d.toString().toByteArray()))
            val t = d.getJSONObject("tables")
            fun n(k: String) = t.optJSONArray(k)?.length() ?: 0
            unpacked = File(restoreDir, "files").list()?.size ?: 0
            return BackupPreview(d.optLong("made"), n("properties"), n("papers"), unpacked, n("reminders"), (n("attachments") - unpacked).coerceAtLeast(0))
        } catch (e: Exception) {
            restoreDir.deleteRecursively()
            throw when (e) { is org.json.JSONException, is java.util.zip.ZipException -> DamagedBackupException("content"); else -> e }
        }
    }

    /** Puts an opened backup in place, in one database step: everything or nothing. */
    @Synchronized fun apply(replace: Boolean) {
        val d = JSONObject(app.vault.unseal(File(restoreDir, DATA).readBytes()).decodeToString())
        val tables = d.getJSONObject("tables")
        val before = app.db.dao().attachmentIds().toSet()
        if ((File(restoreDir, "files").list()?.size ?: 0) != unpacked) throw IOException("files are gone")
        // Photos first: an unused photo does no harm, a missing one does.
        File(restoreDir, "files").listFiles()?.forEach { f ->
            if (replace || !app.vault.file(f.name).exists() || app.vault.get(f.name) == null) app.vault.adopt(f)
        }
        app.db.runInTransaction {
            val db = app.db.openHelper.writableDatabase
            if (replace) (AppDatabase.BACKUP_TABLES.reversed() + "reminder_log").forEach { db.execSQL("DELETE FROM `$it`") }
            for (table in AppDatabase.BACKUP_TABLES) {
                val rows = tables.optJSONArray(table) ?: continue
                val columns = db.query("PRAGMA table_info(`$table`)").use { c -> buildSet { while (c.moveToNext()) add(c.getString(1)) } }
                for (i in 0 until rows.length()) {
                    val o = rows.getJSONObject(i)
                    if (!replace) {
                        val mine = db.query("SELECT updatedAt FROM `$table` WHERE id = ?", arrayOf(o.getString("id"))).use { c -> if (c.moveToFirst()) c.getLong(0) else null }
                        if (mine != null && mine >= o.getLong("updatedAt")) continue // the newer one wins
                    }
                    val v = ContentValues()
                    for (k in o.keys()) if (k in columns) when (val x = o.get(k)) {
                        JSONObject.NULL -> v.putNull(k)
                        is Int -> v.put(k, x); is Long -> v.put(k, x); is Double -> v.put(k, x); else -> v.put(k, x.toString())
                    }
                    if (db.insert(table, SQLiteDatabase.CONFLICT_REPLACE, v) == -1L) throw IOException("row refused")
                }
            }
            if (!replace) joinDoubles(db)
        }
        app.db.invalidationTracker.refreshVersionsAsync()
        val now = app.db.dao().attachmentIds().toSet()
        (before - now).forEach(app.vault::delete)
        if (replace) d.optJSONObject("settings")?.let(app.settings::import)
        app.settings.update { it.copy(onboarded = true, changedSinceBackup = !replace, dataDamaged = false, lastBackup = if (replace) d.optLong("made") else it.lastBackup) }
        if (!replace) changed()
        discard()
    }

    /** Two phones may each have started the same paper. The newest text stays, and what it lacks is filled in from the other one. */
    private fun joinDoubles(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        class Row(val id: String, val key: String, val state: String, val text: Map<String, String?>, val date: Long?, val details: JSONObject)
        val rows = mutableListOf<Row>()
        db.query("SELECT * FROM papers ORDER BY updatedAt DESC, id").use { c ->
            val text = { k: String -> c.getString(c.getColumnIndexOrThrow(k)) }; val d = c.getColumnIndexOrThrow("date")
            while (c.moveToNext()) rows += Row(text("id"), text("propertyId") + "/" + text("slot"), text("state"), listOf("name", "original", "notes", "term").associateWith(text),
                if (c.isNull(d)) null else c.getLong(d), try { JSONObject(text("details")) } catch (e: org.json.JSONException) { JSONObject() })
        }
        for (same in rows.groupBy { it.key }.values) if (same.size > 1) {
            val first = same[0]; val v = ContentValues()
            for (k in first.text.keys) if (first.text[k].isNullOrBlank()) same.firstOrNull { !it.text[k].isNullOrBlank() }?.let { v.put(k, it.text[k]) }
            // A note alone leaves the answer open. The other phone, with the photos, knows that the paper is there.
            if ((first.state == State.NONE || first.state == State.UNSURE) && same.any { it.state == State.HAVE }) v.put("state", State.HAVE)
            if (first.date == null) same.firstNotNullOfOrNull { it.date }?.let { v.put("date", it) }
            val all = JSONObject(first.details.toString())
            for (r in same) for (k in r.details.keys()) if (all.optString(k).isBlank()) all.put(k, r.details.get(k))
            v.put("details", all.toString()); v.put("updatedAt", System.currentTimeMillis())
            db.update("papers", SQLiteDatabase.CONFLICT_ABORT, v, "id = ?", arrayOf(first.id))
            for (r in same.drop(1)) { db.execSQL("UPDATE attachments SET paperId = ? WHERE paperId = ?", arrayOf(first.id, r.id)); db.execSQL("DELETE FROM papers WHERE id = ?", arrayOf(r.id)) }
        }
    }

    /** What a restore left behind when the app was closed before the person decided. */
    @Synchronized fun discardOld() { if (!used) restoreDir.deleteRecursively() }
    @Synchronized fun discard() { restoreDir.deleteRecursively() }

    private fun dump(): JSONObject {
        val tables = JSONObject()
        app.db.runInTransaction {
            val db = app.db.openHelper.writableDatabase
            for (t in AppDatabase.BACKUP_TABLES) db.query("SELECT * FROM `$t`").use { c ->
                val rows = JSONArray()
                while (c.moveToNext()) {
                    val o = JSONObject()
                    for (i in 0 until c.columnCount) o.put(c.getColumnName(i), when (c.getType(i)) {
                        Cursor.FIELD_TYPE_NULL -> JSONObject.NULL; Cursor.FIELD_TYPE_INTEGER -> c.getLong(i)
                        Cursor.FIELD_TYPE_FLOAT -> c.getDouble(i); else -> c.getString(i) })
                    rows.put(o)
                }
                tables.put(t, rows)
            }
        }
        return JSONObject().put("format", FORMAT).put("made", System.currentTimeMillis()).put("tables", tables).put("settings", app.settings.export())
    }

    /** Open files for people who want to leave the app: one CSV per table, plus the photos. Not encrypted. */
    fun exportPlain(uri: Uri): Int { var opened = false; try { return writePlain(uri) { opened = true } } catch (e: Exception) {
        // Half an export looks like a whole one, and it is not encrypted.
        if (!opened) dropEmpty(uri) else try { DocumentsContract.deleteDocument(app.contentResolver, uri) } catch (x: Exception) { }
        throw e
    } }

    private fun writePlain(uri: Uri, opened: () -> Unit): Int {
        var missing = 0
        val d = dump().getJSONObject("tables")
        val dates = setOf("date", "due")
        ZipOutputStream(app.contentResolver.openOutputStream(uri, "wt")!!.also { opened() }.buffered()).use { z ->
            for (t in AppDatabase.BACKUP_TABLES) {
                val rows = d.getJSONArray(t)
                val columns = app.db.query("PRAGMA table_info(`$t`)", null).use { c -> buildList { while (c.moveToNext()) add(c.getString(1)) } }
                z.putNextEntry(ZipEntry("$t.csv"))
                val s = StringBuilder("\uFEFF").append(columns.joinToString(",")).append("\r\n")
                for (i in 0 until rows.length()) {
                    val o = rows.getJSONObject(i)
                    s.append(columns.joinToString(",") { k ->
                        val x = o.get(k)
                        csv(if (x == JSONObject.NULL) "" else if (k in dates) java.time.LocalDate.ofEpochDay((x as Number).toLong()).toString() else x.toString())
                    }).append("\r\n")
                }
                z.write(s.toString().toByteArray()); z.closeEntry()
            }
            val a = d.getJSONArray("attachments")
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i); val b = app.vault.get(o.getString("id"))
                if (b == null) { missing++; continue }
                z.putNextEntry(ZipEntry("photos/" + o.getString("id") + if (o.getString("mime") == "application/pdf") ".pdf" else ".jpg")); z.write(b); z.closeEntry()
            }
        }
        return missing
    }

    // ---- Automatic backup to a folder the person chose ----

    private val secret = File(app.filesDir, "auto.pw")
    fun setAuto(folder: Uri?, password: CharArray?): Int? {
        app.settings.now.autoFolder?.let {
            try { app.contentResolver.releasePersistableUriPermission(Uri.parse(it), RW) } catch (e: Exception) { }
        }
        if (folder == null || password == null) { secret.delete(); app.settings.update { it.copy(autoFolder = null, autoError = false) }; return null }
        app.contentResolver.takePersistableUriPermission(folder, RW)
        secret.writeBytes(app.vault.seal(String(password).toByteArray()))
        app.settings.update { it.copy(autoFolder = folder.toString(), autoError = false) }
        // The folder stays chosen, so the pages must say that it does not work yet.
        return try { runAuto() } catch (e: Exception) { app.settings.update { it.copy(autoError = true) }; throw e }
    }

    /** The number of photos that could not be read, or null when no backup was made.
     * Makes a new file, checks its size, and only then removes older ones. See [toDelete].
     * Only files made by this installation are ever removed: the folder may hold another phone's backups. */
    fun runAuto(): Int? {
        val tree = Uri.parse(app.settings.now.autoFolder ?: return null)
        // Opening the data finds out if it is damaged. An empty copy must never push out a good one.
        app.db.openHelper.writableDatabase
        if (app.settings.now.dataDamaged) return null
        val r = app.contentResolver
        val made = make(app.vault.unseal(secret.readBytes()).decodeToString().toCharArray()); val f = made.file
        if (app.settings.now.dataDamaged) { f.delete(); return null }
        val mark = AUTO + app.settings.installId + "-"
        try {
            val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            val part = made.missing > 0
            val name = mark + (if (part) PART else "") + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss", java.util.Locale.ROOT)) + ".jkbackup"
            val doc = DocumentsContract.createDocument(r, parent, "application/octet-stream", name) ?: throw IOException("cannot create")
            try {
                r.openOutputStream(doc, "w")!!.use { o -> f.inputStream().use { it.copyTo(o) } }
                val back = r.openInputStream(doc)!!.use { i -> i.copyTo(Sink) }
                if (back != f.length()) throw IOException("short copy")
            } catch (e: Exception) { try { DocumentsContract.deleteDocument(r, doc) } catch (x: Exception) { }; throw e }
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            val mine = mutableListOf<Pair<String, String>>()
            r.query(children, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
                while (c.moveToNext()) c.getString(1)?.takeIf { it.startsWith(mark) && it.removePrefix(mark).startsWith(PART) == part }?.let { mine += it to c.getString(0) }
            }
            // Copies with missing photos are counted apart, so they never push out a complete one.
            val old = toDelete(mine.map { it.first }, java.time.LocalDate.now()).toSet()
            // A folder that refuses a delete does not make the new backup a bad one.
            // Never the one just made, even when the phone's clock is wrong and it looks old.
            val made1 = DocumentsContract.getDocumentId(doc)
            mine.filter { it.first in old && it.second != made1 }.forEach { try { DocumentsContract.deleteDocument(r, DocumentsContract.buildDocumentUriUsingTree(tree, it.second)) } catch (e: Exception) { } }
            saved(made.missing); return made.missing
        } finally { f.delete() }
    }

    /** The folder may only have been away for a while, like a memory card. Tried again whenever the app opens. */
    fun retryAuto() { val s = app.settings.now
        if (s.autoError && s.autoFolder != null && !s.dataDamaged) WorkManager.getInstance(app).enqueueUniqueWork("auto-backup", ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<AutoBackup>().build()) }

    fun changed() {
        app.settings.update { it.copy(changedSinceBackup = true) }
        // After damage the good copies are in that folder: add nothing until the person has decided.
        if (app.settings.now.autoFolder != null && !app.settings.now.dataDamaged) WorkManager.getInstance(app).enqueueUniqueWork("auto-backup", ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<AutoBackup>().setInitialDelay(5, TimeUnit.MINUTES).build())
    }

    private object Sink : java.io.OutputStream() { override fun write(b: Int) {}; override fun write(b: ByteArray, off: Int, len: Int) {} }

    companion object {
        private const val FORMAT = 1
        private const val DATA = "data.json"
        private const val AUTO = "auto-"
        private const val PART = "partial-"
        private const val RW = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        /**
         * Keeps the newest two, and an older one for mistakes that are noticed late: the newest that is over a week
         * old, plus the oldest of this week, which will take its place.
         */
        fun toDelete(names: List<String>, today: java.time.LocalDate): List<String> {
            fun day(n: String) = Regex("(\\d{4}-\\d{2}-\\d{2})-\\d{6}").find(n)?.groupValues?.get(1)?.let { try { java.time.LocalDate.parse(it) } catch (e: Exception) { null } }
            val rest = names.filter { day(it) != null }.sortedDescending().drop(2)
            val (old, recent) = rest.partition { day(it)!! <= today.minusDays(7) }
            return rest - setOfNotNull(old.firstOrNull(), recent.lastOrNull())
        }
        /** Quotes, and a leading ' so a spreadsheet never runs a cell as a formula. */
        fun csv(s: String): String {
            val safe = if (s.isNotEmpty() && s[0] in "=+-@\t\r" && s.toDoubleOrNull() == null) "'$s" else s
            return if (safe.any { it in ",\"\r\n" }) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
        }
    }
}

class AutoBackup(c: Context, p: WorkerParameters) : Worker(c, p) {
    override fun doWork(): Result {
        val app = applicationContext as App
        return try { app.backups.runAuto(); Result.success() } catch (e: Throwable) { // also when memory runs out
            if (runAttemptCount < 3) Result.retry() else { app.settings.update { it.copy(autoError = true) }; Result.failure() }
        }
    }
}
