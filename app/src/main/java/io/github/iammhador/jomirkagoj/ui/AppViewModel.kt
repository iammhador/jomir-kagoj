package io.github.iammhador.jomirkagoj.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import androidx.compose.runtime.*
import androidx.lifecycle.*
import io.github.iammhador.jomirkagoj.App
import io.github.iammhador.jomirkagoj.R
import io.github.iammhador.jomirkagoj.backup.*
import io.github.iammhador.jomirkagoj.data.*
import io.github.iammhador.jomirkagoj.domain.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate

/** Places in the app. Kept as text so Android can restore them after it closes the app. */
object Go {
    const val HOME = "home"; const val LEARN = "learn"; const val REMINDERS = "reminders"; const val FAMILY = "family"
    const val ADD = "add"; const val CHECK = "check"; const val BACKUP = "backup"; const val RESTORE = "restore"; const val ABOUT = "about"; const val SETTINGS = "settings"; const val SIZES = "sizes"
    val TABS = listOf(HOME, LEARN, REMINDERS, FAMILY)
    fun property(id: String) = "property/$id"
    fun edit(id: String) = "edit/$id"
    fun paper(property: String, slot: String) = "paper/$property/$slot"
    fun term(id: String) = "term/$id"
    fun file(id: String) = "file/$id"
    fun story(id: String) = "story/$id"
    fun share(id: String) = "share/$id"
    fun reminder(id: String) = "reminder/$id"
    fun newReminder(property: String? = null, rule: String? = null) = "remind/${property ?: ""}/${rule ?: ""}"
    fun pick(why: String) = "pick/$why"
}

sealed interface RestoreState {
    data object Idle : RestoreState
    data object Working : RestoreState
    data class Ready(val preview: BackupPreview) : RestoreState
    data class Failed(val message: Int) : RestoreState
    data object Done : RestoreState
}

class AppViewModel(application: Application, private val saved: SavedStateHandle) : AndroidViewModel(application) {
    val app = application as App
    private val dao = app.db.dao()
    val prefs = app.settings.flow
    val content get() = app.content
    val voice = Voice(application)

    val data: StateFlow<Snapshot> = combine(dao.properties(), dao.papers(), dao.attachments(), dao.steps(), dao.reminders()) { a, b, c, d, e -> Snapshot(a, b, c, d, e, true) }
        // Reading damaged data fails once or twice, until Android has made a new, empty database. Then the start page tells the person.
        // It never gives up, so papers from a restored backup show up at once.
        .retryWhen { _, n -> delay(if (n < 5) 300 else 3000); prefs.value.dataDamaged.also { if (it && n >= 5) emit(Snapshot(loaded = true)) } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, Snapshot())

    var today by mutableStateOf(LocalDate.now()); private set
    var locked by mutableStateOf(prefs.value.appLock)
    /** The phone's own unlock screen is open. Kept here, because turning the phone makes a new activity. */
    var asking = false
    /** Finished work that the screen must pass on: something to share, or a PDF to save. Kept here so turning the phone does not lose it. */
    var ready by mutableStateOf<Intent?>(null)
    /** With the property it belongs to, so it is never saved from the page of another one. */
    var toSave by mutableStateOf<Pair<String, Uri>?>(null)
    /** The backup password while the person picks a place for the file. In memory only. */
    var pending: String? = null
    /** Removes the empty file that the phone made, when there is nothing to write into it. */
    fun dropEmpty(uri: Uri) { viewModelScope.launch(Dispatchers.IO) { app.backups.dropEmpty(uri) }; message = R.string.error_backup }
    private var leftAt = 0L
    var message by mutableStateOf<Int?>(null)
    var busy by mutableStateOf(false); private set
    var restore by mutableStateOf<RestoreState>(RestoreState.Idle)

    // ---- Moving around ----
    val stack = mutableStateListOf<String>().apply { addAll(saved.get<ArrayList<String>>("stack") ?: arrayListOf(Go.HOME)) }
    private fun keep() { saved["stack"] = ArrayList(stack); voice.stop() }
    fun open(place: String) { if (stack.last() != place) { stack.add(place); keep() } }
    /** Opens a place instead of the current one, so going back skips a finished form. */
    fun swap(place: String) { if (stack.size > 1) stack.removeAt(stack.lastIndex); stack.add(place); keep() }
    fun back() {
        if (stack.last() == Go.RESTORE) {
            if (restore is RestoreState.Working) return // leaving now would remove files that are still being used
            restore = RestoreState.Idle; viewModelScope.launch(Dispatchers.IO) { app.backups.discard() }
        }
        if (stack.size > 1) { stack.removeAt(stack.lastIndex); keep() }
    }
    /** Goes back only if that place is still on top, so two quick taps or a deleted row never skip a screen. */
    fun backFrom(place: String) { if (stack.last() == place) back() }
    /** From a notification or the widget. A half-filled form stays underneath. */
    fun openFrom(place: String?) { if (place != null && FROM.matches(place)) { if (place !in Go.TABS) open(place) else if (stack.last() !in Go.TABS) open(place) else if (stack.size <= 2) tab(place) else swap(place) } }
    fun tab(place: String) { stack.clear(); stack.add(Go.HOME); if (place != Go.HOME) stack.add(place); keep() }

    fun opened() {
        today = LocalDate.now()
        if (prefs.value.appLock && leftAt > 0 && SystemClock.elapsedRealtime() - leftAt > 30_000) locked = true
        leftAt = 0
        viewModelScope.launch(Dispatchers.Default) { 
            app.reminders.check(); app.vault.sweepCache(); app.backups.retryAuto()
            // With no rows at all, something may be wrong with the data: leave the photos alone.
            try { val ids = dao.attachmentIds().toSet(); if (ids.isNotEmpty() && !prefs.value.dataDamaged) app.vault.sweep(ids) } catch (e: Exception) { }
        }
    }
    /** The property whose page should say how to take a photo (from the simple start page). */
    var photoHint by mutableStateOf<String?>(null)
    fun checkReminders() { viewModelScope.launch(Dispatchers.Default) { app.reminders.check() } }
    fun wentAway() { leftAt = SystemClock.elapsedRealtime() }
    override fun onCleared() { voice.close() }

    /** One change at a time, so two quick taps never write over each other. */
    private val one = Mutex()
    private fun change(then: suspend () -> Unit = {}, failed: () -> Unit = {}, work: suspend () -> Unit) = viewModelScope.launch {
        try {
            withContext(Dispatchers.Default + NonCancellable) { one.withLock { work() }; app.reminders.check(); app.backups.changed() }
            then()
        } catch (e: Exception) { if (e is CancellationException) throw e; message = if (full(e)) R.string.error_storage else R.string.error_save; failed() }
    }

    // ---- Properties ----
    private var adding = false
    fun addProperty(p: Property, taxTitle: String) {
        if (adding) return // a second quick tap must not add the same property twice
        adding = true
        viewModelScope.launch {
            change({ data.first { d -> d.properties.any { it.id == p.id } }; swap(Go.property(p.id)) }) {
                dao.save(p)
                content.deadlines.firstOrNull { it.type == "yearly" && it.fits(p.kind, p.how, p.area) }?.let { d ->
                    val r = Reminder(propertyId = p.id, rule = d.id, title = taxTitle, due = Deadlines.nextYearly(d.month, d.day, LocalDate.now()), yearly = true)
                    dao.save(r); app.reminders.markSeen(listOf(r))
                }
            }.join(); adding = false
        }
    }
    fun saveProperty(p: Property, then: () -> Unit) = change(then) {
        val old = dao.propertiesNow().firstOrNull { it.id == p.id }
        dao.save(p.copy(updatedAt = System.currentTimeMillis()))
        // A reminder whose rule was right for the old answers, and is not for the new ones, would now say something wrong.
        if (old != null) dao.remindersNow().filter { it.propertyId == p.id && it.remind && !it.done }.forEach { r ->
            val rule = content.deadlines.firstOrNull { it.id == r.rule } ?: return@forEach
            if (rule.fits(old.kind, old.how, old.area) && !rule.fits(p.kind, p.how, p.area)) { dao.save(r.copy(remind = false, updatedAt = System.currentTimeMillis())); message = R.string.reminder_switched_off }
        }
    }
    fun deleteProperty(id: String) = change({ tab(Go.HOME) }) {
        val ids = dao.papersOf(id).map { it.id }.toSet(); val f = dao.attachmentsNow().filter { it.paperId in ids }.map { it.id }
        dao.deleteProperty(id); f.forEach(app.vault::delete)
    }

    // ---- Papers ----
    private suspend fun row(property: String, slot: String, term: String?): Paper = dao.papersOf(property).firstOrNull { it.slot == slot } ?: Paper(propertyId = property, slot = slot, term = term)
    /** Reads the newest row first and changes only what [how] touches, so a photo and typed text never undo each other. */
    fun editPaper(property: String, slot: String, term: String?, failed: () -> Unit = {}, how: (Paper) -> Paper) = change(failed = failed) {
        val old = row(property, slot, term); val new = how(old)
        if (new != old) dao.save(new.copy(updatedAt = System.currentTimeMillis()))
    }
    fun addOwnPaper(property: String, name: String) { val slot = "x-" + newId(); change({ data.first { d -> d.papers.any { it.slot == slot } }; open(Go.paper(property, slot)) }) { dao.save(Paper(propertyId = property, slot = slot, name = name, state = State.HAVE)) } }
    fun deletePaper(property: String, slot: String) = change({ backFrom(Go.paper(property, slot)) }) {
        val rows = dao.papersOf(property).filter { it.slot == slot }; val ids = rows.map { it.id }.toSet()
        val f = dao.attachmentsNow().filter { it.paperId in ids }.map { it.id }
        rows.forEach { dao.deletePaper(it.id) }; f.forEach(app.vault::delete)
    }
    fun addFiles(property: String, slot: String, term: String?, uris: List<Uri>, temp: java.io.File? = null) = viewModelScope.launch {
        busy = true
        try {
            withContext(Dispatchers.IO + NonCancellable) {
                var kept = 0; var bad = false
                // One bad file must not stop the others.
                for (u in uris) try {
                    val parts = app.vault.import(u)
                    one.withLock {
                        val now = System.currentTimeMillis(); val p = row(property, slot, term).copy(state = State.HAVE, updatedAt = now)
                        val new = parts.mapIndexed { i, (mime, _) -> Attachment(paperId = p.id, mime = mime, updatedAt = now + i) } // in order, top to bottom
                        new.forEachIndexed { i, a -> app.vault.put(a.id, parts[i].second) }; dao.save(p); new.forEach { dao.save(it) }
                    }; kept++
                } catch (e: FileTooLargeException) { bad = true; message = R.string.error_too_large }
                catch (e: LockedPdfException) { bad = true; message = R.string.error_locked_pdf }
                catch (e: Exception) { if (e is CancellationException) throw e; bad = true; message = if (full(e)) R.string.error_storage else R.string.error_photo }
                catch (e: OutOfMemoryError) { bad = true; message = R.string.error_too_large }
                if (kept > 0) photoHint = null
                if (kept > 0 && !bad) message = R.string.photo_saved
                app.backups.changed()
            }
        } catch (e: Exception) { if (e is CancellationException) throw e; message = if (full(e)) R.string.error_storage else R.string.error_photo }
        finally { temp?.delete(); busy = false }
    }
    fun deleteFile(id: String) = change({ backFrom(Go.file(id)) }) { dao.deleteAttachment(id); app.vault.delete(id) }

    // ---- The property's story ----
    fun saveStep(s: Step) = change { dao.save(s.copy(updatedAt = System.currentTimeMillis())) }
    fun deleteStep(id: String) = change { dao.deleteStep(id) }
    fun moveStep(s: Step, by: Int) = change {
        val l = dao.stepsOf(s.propertyId).toMutableList(); val i = l.indexOfFirst { it.id == s.id }; val j = i + by
        if (i >= 0 && j in l.indices) { l.add(j, l.removeAt(i)); val now = System.currentTimeMillis(); dao.saveSteps(l.mapIndexed { n, x -> x.copy(position = n, updatedAt = now) }) }
    }

    // ---- Reminders ----
    fun saveReminder(r: Reminder, then: () -> Unit = {}) = change(then) {
        val old = dao.remindersNow().firstOrNull { it.id == r.id }
        dao.save(r.copy(updatedAt = System.currentTimeMillis()))
        if (old?.due != r.due) app.reminders.markSeen(listOf(r))
    }
    /** A yearly one moves on to the next year that is still ahead. */
    fun reminderDone(r: Reminder) = change {
        if (!r.yearly) dao.save(r.copy(done = true, updatedAt = System.currentTimeMillis()))
        else { var d = r.due.plusYears(1); while (d < LocalDate.now()) d = d.plusYears(1); dao.save(r.copy(due = d, updatedAt = System.currentTimeMillis())) }
    }
    fun deleteReminder(id: String) = change({ backFrom(Go.reminder(id)) }) { dao.deleteReminder(id) }

    // ---- Settings ----
    fun settings(change: (Prefs) -> Prefs) { app.settings.update(change); viewModelScope.launch(Dispatchers.Default) { app.reminders.check() } }

    // ---- Sharing ----
    fun makePdf(property: String, slots: Set<String>, story: Boolean, lang: String, then: (Uri) -> Unit) = viewModelScope.launch {
        busy = true
        try { val pdf = PropertyPdf(app); then(withContext(Dispatchers.IO) { pdf.make(property, slots, story, lang) }); if (pdf.cut) message = R.string.pdf_cut }
        catch (e: TooManyPagesException) { message = R.string.pdf_too_big }
        catch (e: Exception) { if (e is CancellationException) throw e; message = if (full(e)) R.string.error_storage else R.string.error_pdf } catch (e: OutOfMemoryError) { message = R.string.pdf_too_big } finally { busy = false }
    }

    fun copyOut(from: Uri, to: Uri) = backupWork {
        app.contentResolver.openInputStream(from)!!.use { i -> app.contentResolver.openOutputStream(to, "wt")!!.use { i.copyTo(it) } }; R.string.saved_file
    }

    // ---- Backup ----
    private fun backupWork(work: () -> Int?) = viewModelScope.launch {
        busy = true
        try { withContext(Dispatchers.IO + NonCancellable) { work() }?.let { message = it } }
        catch (e: Exception) { if (e is CancellationException) throw e; message = if (full(e)) R.string.error_storage else R.string.error_backup }
        finally { busy = false }
    }
    private fun full(e: Exception) = e.message?.contains("ENOSPC") == true || e.cause?.message?.contains("ENOSPC") == true
    fun saveBackup(uri: Uri, pw: String) = backupWork { result(app.backups.saveTo(uri, pw.toCharArray())) }
    private fun result(missing: Int) = if (missing > 0) R.string.backup_missing else R.string.backup_saved
    fun shareBackup(pw: String) = viewModelScope.launch {
        busy = true
        try { val (i, missing) = withContext(Dispatchers.IO) { app.backups.shareIntent(pw.toCharArray()) }; if (missing > 0) message = R.string.backup_missing; ready = Intent.createChooser(i, null) }
        catch (e: Exception) { if (e is CancellationException) throw e; message = if (full(e)) R.string.error_storage else R.string.error_backup } finally { busy = false }
    }
    fun setAuto(folder: Uri?, pw: String?) = backupWork { app.backups.setAuto(folder, pw?.toCharArray())?.let(::result) ?: if (folder != null) R.string.error_backup else null }
    fun export(uri: Uri) = backupWork { if (app.backups.exportPlain(uri) > 0) R.string.export_missing else R.string.export_done }
    fun openBackup(uri: Uri, pw: String) = viewModelScope.launch {
        restore = RestoreState.Working
        restore = try { RestoreState.Ready(withContext(Dispatchers.IO) { app.backups.open(uri, pw.toCharArray()) }) }
        catch (e: WrongPasswordException) { RestoreState.Failed(R.string.error_password) }
        catch (e: DamagedBackupException) { RestoreState.Failed(R.string.error_damaged) }
        catch (e: NewerBackupException) { RestoreState.Failed(R.string.error_newer) }
        catch (e: Exception) { if (e is CancellationException) throw e; RestoreState.Failed(if (full(e)) R.string.error_storage else R.string.error_open) }
    }
    fun applyBackup(replace: Boolean) = viewModelScope.launch {
        restore = RestoreState.Working
        restore = try { withContext(Dispatchers.IO + NonCancellable) { app.backups.apply(replace); app.reminders.check() }; RestoreState.Done }
        catch (e: Exception) { if (e is CancellationException) throw e; RestoreState.Failed(if (full(e)) R.string.error_storage else R.string.error_open) }
    }

    private companion object { val FROM = Regex("home|reminders|reminder/[0-9a-fA-F-]{36}") }
}
