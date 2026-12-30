package io.github.iammhador.jomirkagoj

import android.app.NotificationManager
import android.net.Uri
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.iammhador.jomirkagoj.backup.*
import io.github.iammhador.jomirkagoj.data.*
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate
import kotlin.random.Random

@RunWith(AndroidJUnit4::class)
class DeviceTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as App
    private val dao get() = app.db.dao()
    private val pw = "correct horse"
    private val out get() = File(app.cacheDir, "test.jkbackup")

    @Before fun clean() { app.db.clearAllTables(); app.vault.dir.listFiles()?.forEach { it.delete() }
        if (Build.VERSION.SDK_INT >= 33) InstrumentationRegistry.getInstrumentation().uiAutomation.grantRuntimePermission(app.packageName, "android.permission.POST_NOTIFICATIONS")
        app.getSystemService(NotificationManager::class.java).cancelAll() }

    private fun fill(photos: Int = 2): Triple<Property, Paper, List<Pair<String, ByteArray>>> = runBlocking {
        val v = Property(kind = "land", how = "bought", area = "other", name = "O'Neil \"X\", জমি", amount = "১২")
        val p = Paper(propertyId = v.id, slot = "saledeed", term = "saledeed", state = "have", original = "SECRET-PLACE", date = LocalDate.of(2028, 2, 29), details = "{\"deedNo\":\"১২\"}")
        dao.save(v); dao.save(p); dao.save(Step(propertyId = v.id, position = 0, person = "দাদা", how = "unknown"))
        dao.save(Reminder(propertyId = v.id, rule = "landtax", title = "Land tax", due = LocalDate.now().plusDays(10), yearly = true))
        val files = (0 until photos).map { i -> val a = Attachment(paperId = p.id, mime = "image/jpeg"); val b = Random(i).nextBytes(150_000 + i); app.vault.put(a.id, b); dao.save(a); a.id to b }
        Triple(v, p, files)
    }
    private fun save(): Uri { val f = out; app.backups.make(pw.toCharArray()).file.let { it.copyTo(f, true); it.delete() }; return Uri.fromFile(f) }
    private fun counts() = AppDatabase.BACKUP_TABLES.map { t -> app.db.query("SELECT COUNT(*) FROM $t", null).use { it.moveToFirst(); it.getInt(0) } }

    @Test fun backupReplaceBringsEverythingBack() {
        val (v, p, files) = fill(12); val before = counts(); val u = save()
        app.db.clearAllTables(); files.forEach { app.vault.delete(it.first) }
        runBlocking { dao.save(Property(kind = "flat", how = "gift", area = "other", name = "to be replaced")) }
        assertEquals(12, app.backups.open(u, pw.toCharArray()).photos)
        assertEquals("opening must not change anything", 0, runBlocking { dao.propertiesNow().size - 1 })
        app.backups.apply(true)
        assertEquals(before, counts())
        runBlocking { assertEquals(v, dao.propertiesNow().single()); assertEquals(p, dao.papersOf(v.id).single()) }
        files.forEach { (id, b) -> assertArrayEquals(b, app.vault.get(id)) }
    }

    @Test fun mergeKeepsTheNewerAndDeletesNothing() = runBlocking {
        val (v, p, _) = fill(1); val u = save()
        dao.save(v.copy(name = "newer here", updatedAt = v.updatedAt + 10_000))
        dao.save(p.copy(original = "older here", updatedAt = p.updatedAt - 10_000))
        dao.save(Property(kind = "flat", how = "gift", area = "other", name = "only here"))
        app.backups.open(u, pw.toCharArray()); app.backups.apply(false)
        assertEquals("newer here", dao.propertiesNow().first { it.id == v.id }.name)
        assertEquals("SECRET-PLACE", dao.papersOf(v.id).single().original)
        assertEquals(2, dao.propertiesNow().size)
    }

    @Test fun badFilesChangeNothing() {
        fill(1); val u = save(); val before = counts(); val good = out.readBytes()
        try { app.backups.open(u, "wrong".toCharArray()); fail() } catch (e: WrongPasswordException) { }
        out.writeBytes(good.copyOf(good.size - 40)); try { app.backups.open(u, pw.toCharArray()); fail() } catch (e: DamagedBackupException) { }
        out.writeBytes(ByteArray(0)); try { app.backups.open(u, pw.toCharArray()); fail() } catch (e: DamagedBackupException) { }
        out.writeText("hello, not a backup at all, just some words in a file"); try { app.backups.open(u, pw.toCharArray()); fail() } catch (e: DamagedBackupException) { }
        assertEquals(before, counts())
    }

    @Test fun photosAreNotReadableOnDisk() {
        val id = newId(); val text = "SECRET-PLATE".repeat(50).toByteArray(); app.vault.put(id, text)
        assertFalse(String(app.vault.file(id).readBytes(), Charsets.ISO_8859_1).contains("SECRET")); assertArrayEquals(text, app.vault.get(id))
        try { app.vault.file("../settings"); fail() } catch (e: IllegalArgumentException) { }
    }

    @Test fun reminderIsShownOnceAndAlarmIsSet() = runBlocking {
        app.settings.update { it.copy(minuteOfDay = 0) }
        val (v, p, _) = fill(0)
        val m = app.getSystemService(NotificationManager::class.java)
        app.reminders.check(); Thread.sleep(700)
        val n = m.activeNotifications.single()
        assertTrue(n.notification.extras.getCharSequence("android.title").toString().contains("Land tax"))
        assertNotNull("lock screen version", n.notification.publicVersion)
        assertFalse(n.notification.publicVersion.extras.toString().contains("Land tax"))
        assertTrue(app.settings.now.nextAlarm > System.currentTimeMillis())
        m.cancelAll(); Thread.sleep(300); app.reminders.check(); Thread.sleep(500)
        assertEquals("not repeated", 0, m.activeNotifications.size)
        // Renewing moves the alarm.
        val first = app.settings.now.nextAlarm
        val r = dao.remindersNow().single(); val renewed = r.copy(due = r.due.plusYears(1)); dao.save(renewed); app.reminders.markSeen(listOf(renewed)); app.reminders.check()
        assertTrue(app.settings.now.nextAlarm > first)
        app.settings.update { it.copy(minuteOfDay = 540) }
    }

    @Test fun aNotificationIsTakenAwayWhenItsReminderIsDone() = runBlocking {
        app.settings.update { it.copy(minuteOfDay = 0) }; fill(0)
        val m = app.getSystemService(NotificationManager::class.java)
        app.reminders.check(); Thread.sleep(700); assertEquals(1, m.activeNotifications.size)
        app.reminders.check(); Thread.sleep(700); assertEquals("still there", 1, m.activeNotifications.size)
        dao.save(dao.remindersNow().single().copy(done = true)); app.reminders.check(); Thread.sleep(700)
        assertEquals(0, m.activeNotifications.size)
        app.settings.update { it.copy(minuteOfDay = 540) }
    }

    @Test fun unreadablePhotoIsReportedNotHidden() {
        val (_, _, files) = fill(2); app.vault.file(files[0].first).writeBytes(ByteArray(50))
        val m = app.backups.make(pw.toCharArray()); assertEquals(1, m.missing); m.file.delete()
    }

    @Test fun twoBackupsAtOnceDoNotShareAFile() {
        fill(3); val made = java.util.Collections.synchronizedList(mutableListOf<File>())
        List(2) { Thread { made += app.backups.make(pw.toCharArray()).file }.apply { start() } }.forEach { it.join() }
        assertEquals(2, made.map { it.path }.toSet().size)
        made.forEach { assertEquals(3, app.backups.open(Uri.fromFile(it), pw.toCharArray()).photos); it.delete() }
    }

    @Test fun savingAReminderDoesNotHideTodaysReminder() = runBlocking {
        app.settings.update { it.copy(minuteOfDay = 1439) } // the chosen time has not come yet today
        fill(0); val due = dao.remindersNow().single().copy(due = LocalDate.now()); dao.save(due)
        app.reminders.markSeen(listOf(due))
        val key = io.github.iammhador.jomirkagoj.reminders.Reminders.item(due).key
        assertTrue(dao.logNow().first { it.key == key }.slot < LocalDate.now())
        app.settings.update { it.copy(minuteOfDay = 540) }
    }

    @Test fun aWrongClockIsForgotten() = runBlocking {
        fill(0); val key = io.github.iammhador.jomirkagoj.reminders.Reminders.item(dao.remindersNow().single()).key
        dao.saveLog(listOf(ReminderLog(key, LocalDate.now().plusDays(5), 0))); app.reminders.check()
        assertTrue(dao.logNow().none { it.slot > LocalDate.now() })
    }

    @Test fun damagedDatabaseIsKeptAndReported() {
        val name = "damage-test.db"; val file = app.getDatabasePath(name)
        app.deleteDatabase(name); File(file.path + ".damaged").delete(); var told = false
        AppDatabase.open(app, name) { told = true }.let { d -> runBlocking { repeat(200) { d.dao().save(Property(kind = "land", how = "gift", area = "other", name = "n$it")) } }; d.close() }
        java.io.RandomAccessFile(file, "rw").use { it.setLength(it.length()); it.seek(0); it.write(ByteArray(8192) { 7 }) }
        val again = AppDatabase.open(app, name) { told = true }
        try { runBlocking { again.dao().propertiesNow() } } catch (e: Exception) { /* the first read may fail */ }
        assertTrue("the app must be told", told); assertTrue(File(file.path + ".damaged").exists())
        again.close(); app.deleteDatabase(name); File(file.path + ".damaged").delete()
    }

    /** A backup written by hand, as another version of the app might. */
    private fun handmade(format: Int, extra: Boolean): Uri {
        val v = org.json.JSONObject("""{"id":"${newId()}","kind":"land","how":"bought","area":"other","name":"old","amount":"","unit":"shotok","notes":"","created":1,"updatedAt":1}""")
        if (extra) v.put("horn", "loud")
        val tables = org.json.JSONObject().put("properties", org.json.JSONArray().put(v)); if (extra) tables.put("boats", org.json.JSONArray().put(org.json.JSONObject("{\"id\":\"1\"}")))
        java.util.zip.ZipOutputStream(BackupCrypto.encrypting(out.outputStream(), pw.toCharArray())).use { z -> z.putNextEntry(java.util.zip.ZipEntry("data.json")); z.write(org.json.JSONObject().put("format", format).put("tables", tables).toString().toByteArray()); z.closeEntry() }
        return Uri.fromFile(out)
    }
    @Test fun unknownColumnsAndTablesAreIgnored() { app.backups.open(handmade(1, true), pw.toCharArray()); app.backups.apply(true); assertEquals("old", runBlocking { dao.propertiesNow().single().name }) }
    @Test fun aNewerFormatIsRefused() { try { app.backups.open(handmade(99, false), pw.toCharArray()); fail() } catch (e: NewerBackupException) { } }

    @Test fun filesLostBeforeRestoringAreNoticed() {
        fill(2); val u = save(); val before = counts(); app.backups.open(u, pw.toCharArray())
        File(app.noBackupFilesDir, "restore/files").listFiles()!!.first().delete()
        try { app.backups.apply(true); fail() } catch (e: java.io.IOException) { }
        assertEquals(before, counts())
    }
    @Test fun aPartialBackupSaysWhatIsMissing() {
        val (_, _, f) = fill(3); app.vault.delete(f[0].first); val p = app.backups.open(save(), pw.toCharArray())
        assertEquals(2, p.photos); assertEquals(1, p.missing); app.backups.discard()
    }

    @Test fun aLostKeyDoesNotBlockNewPhotos() {
        val key = File(app.filesDir, "vault.key"); app.vault.put(newId(), ByteArray(9)); val good = key.readBytes()
        try {
            key.writeBytes(good.copyOf().also { it[20] = (it[20] + 1).toByte() })
            val fresh = Vault(app); val id = newId(); fresh.put(id, "new".toByteArray()); assertEquals("new", String(fresh.get(id)!!)); fresh.delete(id)
            assertTrue(File(key.path + ".old").exists())
        } finally { key.writeBytes(good); File(key.path + ".old").delete() }
    }

    @Test fun deletingAPropertyRemovesItsRows() = runBlocking { val (v, _, _) = fill(1); dao.deleteProperty(v.id); assertEquals(listOf(0, 0, 0, 0, 0), counts()) }

    @Test fun plainExportHoldsEveryTable() {
        fill(1); val f = File(app.cacheDir, "x.zip"); app.backups.exportPlain(Uri.fromFile(f))
        val names = java.util.zip.ZipFile(f).use { z -> z.entries().asSequence().map { it.name }.toList() }
        assertEquals(5, names.count { it.endsWith(".csv") }); assertEquals(1, names.count { it.startsWith("photos/") })
    }

    @Test fun aPropertyBecomesOnePdf() = runBlocking {
        val (v, p, _) = fill(0); val pic = android.graphics.Bitmap.createBitmap(3000, 400, android.graphics.Bitmap.Config.ARGB_8888); val o = java.io.ByteArrayOutputStream(); pic.compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, o)
        val good = Attachment(paperId = p.id, mime = "image/jpeg"); app.vault.put(good.id, o.toByteArray()); dao.save(good); dao.save(Attachment(paperId = p.id, mime = "image/jpeg")) // the second has no file
        dao.saveSteps((1..90).map { Step(propertyId = v.id, position = it, person = "নাম $it", how = "inherited", notes = "একটি লম্বা নোট ".repeat(20)) })
        val u = io.github.iammhador.jomirkagoj.ui.PropertyPdf(app).make(v.id, setOf("saledeed"), true, "bn")
        app.contentResolver.openFileDescriptor(u, "r")!!.use { android.graphics.pdf.PdfRenderer(it).use { r -> assertTrue("pages " + r.pageCount, r.pageCount > 6) } }
    }

    @Test fun mergeJoinsTheSamePaperFromTwoPhones() = runBlocking {
        val (v, p, _) = fill(1); val u = save()
        // The other phone started the same paper by itself, later, with only a photo and a note, and never said that it has it.
        dao.deletePaper(p.id); val mine = Paper(propertyId = v.id, slot = "saledeed", term = "saledeed", notes = "mine", updatedAt = p.updatedAt + 5000); dao.save(mine)
        val a = Attachment(paperId = mine.id, mime = "image/jpeg"); app.vault.put(a.id, ByteArray(50)); dao.save(a)
        app.backups.open(u, pw.toCharArray()); app.backups.apply(false)
        val now = dao.papersOf(v.id).single()
        assertEquals("have", now.state); assertEquals("mine", now.notes); assertEquals("SECRET-PLACE", now.original); assertEquals("১২", now.detail("deedNo")); assertEquals(LocalDate.of(2028, 2, 29), now.date)
        assertEquals(2, dao.attachmentsNow().count { it.paperId == now.id })
    }

    private fun picture(w: Int, h: Int, png: Boolean, paint: (android.graphics.Canvas) -> Unit): Uri {
        val b = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888); paint(android.graphics.Canvas(b))
        val f = File(app.cacheDir, "pic-test"); f.outputStream().use { b.compress(if (png) android.graphics.Bitmap.CompressFormat.PNG else android.graphics.Bitmap.CompressFormat.JPEG, 90, it) }; b.recycle(); return Uri.fromFile(f)
    }
    @Test fun aLongScreenshotStaysReadable() {
        val parts = app.vault.import(picture(720, 7000, true) { it.drawColor(-1) })
        assertTrue("parts " + parts.size, parts.size >= 5)
        for ((_, b) in parts) assertEquals(720, Vault.decode(b, 5000)!!.width)
        assertEquals(1, app.vault.import(picture(720, 1600, false) { it.drawColor(-1) }).size)
    }
    @Test fun aSeeThroughPictureGetsAWhiteBack() {
        val b = Vault.decode(app.vault.import(picture(300, 300, true) { }).single().second, 300)!!
        assertTrue(android.graphics.Color.red(b.getPixel(150, 150)) > 240)
    }
    /** Android 7 counts a refused PDF wrongly when it cleans up, and the next good PDF then closed the whole app. */
    @Test fun aGoodPdfOpensAfterBrokenOnes() {
        val good = File(app.cacheDir, "good-test.pdf"); val bad = File(app.cacheDir, "bad-test.pdf").apply { writeText("%PDF-1.4 nothing") }
        android.graphics.pdf.PdfDocument().run { val p = startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(50, 50, 1).create()); finishPage(p); good.outputStream().use(::writeTo); close() }
        repeat(3) {
            repeat(2) { try { app.vault.import(Uri.fromFile(bad)); fail("broken PDF taken in") } catch (e: LockedPdfException) { } }
            System.gc(); System.runFinalization(); Thread.sleep(200); System.gc(); System.runFinalization()
            repeat(2) { assertEquals("application/pdf", app.vault.import(Uri.fromFile(good)).single().first) }
        }
        good.delete(); bad.delete()
    }
    @Test fun aBrokenPdfIsNotTakenIn() {
        val f = File(app.cacheDir, "bad.pdf"); f.writeText("%PDF-1.4 this is not one")
        try { app.vault.import(Uri.fromFile(f)); fail() } catch (e: LockedPdfException) { }
    }
}
