package io.github.iammhador.jomirkagoj.ui

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.iammhador.jomirkagoj.App
import io.github.iammhador.jomirkagoj.R
import io.github.iammhador.jomirkagoj.data.*
import io.github.iammhador.jomirkagoj.domain.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.withLock
import java.io.File

/** Opens the phone's own camera app. This app has no camera permission. */
@Composable
fun rememberCamera(vm: AppViewModel, property: String, slot: String, term: String?): () -> Unit {
    val c = LocalContext.current
    var name by rememberSaveable { mutableStateOf<String?>(null) }
    val dir = File(c.cacheDir, "shared")
    val shoot = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val f = name?.let { File(dir, it) }; name = null
        if (ok && f != null && f.length() > 0) vm.addFiles(property, slot, term, listOf(Uri.fromFile(f)), f) else f?.delete()
    }
    return {
        if (c.packageManager.resolveActivity(Intent(MediaStore.ACTION_IMAGE_CAPTURE), 0) == null) vm.message = R.string.no_camera
        else { dir.mkdirs(); val n = "camera-" + newId() + ".jpg"; name = n
            try { shoot.launch(FileProvider.getUriForFile(c, c.packageName + ".files", File(dir, n))) } catch (e: Exception) { name = null; vm.message = R.string.no_camera } }
    }
}

/** One at a time, because several large files together would not fit in memory. */
private val ONE = kotlinx.coroutines.sync.Mutex()

@Composable
private fun Thumb(vm: AppViewModel, a: Attachment, n: Int) {
    val pic by produceState<Bitmap?>(null, a.id) { value = withContext(Dispatchers.IO) { ONE.withLock { vm.app.vault.get(a.id)?.let { if (a.mime == "application/pdf") Pdf.page(vm.app, it, 0, 400)?.first else Vault.decode(it, 400) } } } }
    val say = rememberSay(); val label = stringResource(if (a.mime == "application/pdf") R.string.pdf_n else R.string.photo_n, say.number(n))
    Box(Modifier.size(104.dp, 132.dp).clip(RoundedCornerShape(16.dp)).background(Color.White).border(2.dp, Ink.line, RoundedCornerShape(16.dp)).clickable(onClickLabel = stringResource(R.string.see), role = Role.Button) { vm.open(Go.file(a.id)) }.semantics { contentDescription = label }, Alignment.Center) {
        pic?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } ?: Ic(R.drawable.ic_file, Ink.quiet, 36.dp)
    }
}

@Composable
fun PaperScreen(vm: AppViewModel, property: String, slot: String) {
    val d by vm.data.collectAsStateWithLifecycle(); val say = rememberSay()
    val p = d.properties.firstOrNull { it.id == property } ?: return Gone(vm, Go.paper(property, slot))
    val own = slot.startsWith("x-"); val rows = d.rows(property, slot); val row = rows.firstOrNull()
    if (own && row == null) return Gone(vm, Go.paper(property, slot))
    val item = remember(p, slot) { vm.content.wanted(p.kind, p.how, p.area).all.firstOrNull { it.key == slot } }
    val term = vm.content.termOf(item?.term ?: row?.term ?: slot); val name = paperName(vm, slot, rows, item)
    val state = row?.state ?: State.NONE; val files = d.files(rows)
    fun edit(failed: () -> Unit = {}, how: (Paper) -> Paper) { vm.editPaper(property, slot, term?.id, failed, how) }
    val camera = rememberCamera(vm, property, slot, term?.id)
    val photos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) { if (it.isNotEmpty()) vm.addFiles(property, slot, term?.id, it) }
    val pdf = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { if (it.isNotEmpty()) vm.addFiles(property, slot, term?.id, it) }
    var remove by remember { mutableStateOf(false) }; var rename by remember { mutableStateOf(false) }
    if (remove) Confirm(stringResource(R.string.delete_paper), stringResource(R.string.delete_paper_text), stringResource(R.string.delete), { remove = false }) { vm.deletePaper(property, slot) }
    if (rename) NameDialog(stringResource(R.string.paper_name), stringResource(R.string.paper_name), name, { rename = false }) { n -> edit { it.copy(name = n) } }
    val stateWord = stringResource(if (row == null) R.string.missing_long else stateNames.getValue(state)); val note = item?.note?.say(say.lang)
    Page(vm, name, listOfNotNull(stateWord, term?.what?.say(say.lang), note, row?.original?.ifBlank { null }?.let { stringResource(R.string.original) + ": " + it }).joinToString("। ")) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Ink.soft(term?.colour ?: "yellow")).padding(14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Pic(term?.pic ?: "sign", 92.dp); Text(term?.what?.say(say.lang) ?: stringResource(R.string.own_paper_text), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        }
        if (term != null) SoftButton(stringResource(R.string.learn_more), Modifier.fillMaxWidth(), R.drawable.ic_info) { vm.open(Go.term(term.id)) }
        if (note != null) Notice(note)
        Head(stringResource(R.string.photos), detail = stringResource(R.string.photos_text))
        if (files.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) { files.forEachIndexed { i, a -> Thumb(vm, a, i + 1) } }
        MainButton(stringResource(R.string.take_photo), icon = R.drawable.ic_camera, onClick = camera)
        val more: @Composable (Modifier) -> Unit = { m ->
            SoftButton(stringResource(R.string.from_gallery), m, R.drawable.ic_photo) { try { photos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) } catch (e: Exception) { vm.message = R.string.error_photo } }
            SoftButton(stringResource(R.string.add_pdf), m, R.drawable.ic_file) { try { pdf.launch(arrayOf("application/pdf", "image/*")) } catch (e: Exception) { vm.message = R.string.error_photo } }
        }
        if (bigText()) more(Modifier.fillMaxWidth()) else Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { more(Modifier.weight(1f)) }
        Head(stringResource(R.string.do_you_have))
        Choices(State.ALL, state.takeIf { row != null }, { stringResource(stateNames.getValue(it)) }) { s -> edit { it.copy(state = s) } }
        Head(stringResource(R.string.original)); SavedField(row?.original.orEmpty(), stringResource(R.string.original_label), stringResource(R.string.original_hint), 200) { v, f -> edit(f) { it.copy(original = v) } }
        val rules = vm.content.rulesFor(term?.id, p.kind, p.how, p.area)
        rules.forEach { r -> Link(R.drawable.ic_bell, r.name.say(say.lang), stringResource(R.string.set_reminder)) { vm.open(Go.newReminder(property, r.id)) } }
        val fields = (term?.fields.orEmpty() + if (own) listOf("year", "office") else emptyList()).filter { it in fieldNames }
        // A long list of boxes frightens people away, so it is folded until someone wants it or has used it.
        var unfold by rememberSaveable { mutableStateOf(row != null && (row.date != null || fields.any { row.detail(it).isNotBlank() })) }
        val detailsName = stringResource(R.string.details); val folded = stringResource(if (unfold) R.string.shown else R.string.hidden)
        Panel(Modifier.semantics { stateDescription = folded }, onClick = { unfold = !unfold }) { Row(verticalAlignment = Alignment.CenterVertically) { Ic(R.drawable.ic_edit, Ink.dark, 30.dp); Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) { Text(detailsName, style = MaterialTheme.typography.titleMedium); Quiet(stringResource(R.string.details_text)) }; Box(Modifier.graphicsLayer { rotationZ = if (unfold) -90f else 90f }) { Ic(R.drawable.ic_next, Ink.quiet) } } }
        if (unfold) {
            val one: @Composable (String, Modifier) -> Unit = { f, m -> key(f) { SavedField(row?.detail(f).orEmpty(), stringResource(fieldNames.getValue(f)), null, 120, modifier = m) { v, failed -> edit(failed) { it.withDetail(f, v) } } } }
            // Short numbers stand side by side.
            val short = if (bigText()) emptyList() else fields.filter { it in SHORT }
            short.chunked(2).forEach { two -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { two.forEach { one(it, Modifier.weight(1f)) }; if (two.size == 1) Spacer(Modifier.weight(1f)) } }
            fields.filter { it !in short }.forEach { one(it, Modifier) }
            DateRow(stringResource(R.string.paper_date), row?.date, { edit { it.copy(date = null) } }) { v -> edit { it.copy(date = v) } }
        }
        SavedField(row?.notes.orEmpty(), stringResource(R.string.notes), null, 2000, 3) { v, f -> edit(f) { it.copy(notes = v) } }
        Quiet(stringResource(R.string.saves_itself))
        if (own) SoftButton(stringResource(R.string.rename), Modifier.fillMaxWidth(), R.drawable.ic_edit) { rename = true }
        if (row != null) TextButton({ remove = true }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Ic(R.drawable.ic_trash, Ink.redText); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.delete_paper), color = Ink.redText, style = MaterialTheme.typography.labelLarge) }
    }
}

private val SHORT = setOf("deedNo", "year", "jl", "dag", "khatianNo", "holdingNo")

/** Saves by itself shortly after typing stops, and at once when the screen closes. Nothing is lost by pressing back. */
@Composable
private fun SavedField(value: String, label: String, hint: String?, max: Int, lines: Int = 1, modifier: Modifier = Modifier, onSave: (String, () -> Unit) -> Unit) {
    var t by rememberSaveable { mutableStateOf(value) }; var sent by rememberSaveable { mutableStateOf(value) }
    val save by rememberUpdatedState(onSave)
    fun push() { if (t != sent) { val before = sent; sent = t; save(t.trim()) { sent = before } } }
    LaunchedEffect(t) { delay(600); push() }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_STOP) { push() }
    DisposableEffect(Unit) { onDispose { push() } }
    Field(t, { t = it.take(max) }, label, modifier, hint = hint, lines = lines)
}

object Pdf {
    /** Android can only draw a PDF from a real file, so an open copy exists for the moment of drawing. */
    fun <T> open(app: App, b: ByteArray, use: (PdfRenderer) -> T): T? {
        val f = File.createTempFile("view", ".pdf", File(app.cacheDir, "shared").apply { mkdirs() })
        return try { f.writeBytes(b); ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY).use { fd -> PdfRenderer(fd).use(use) } }
        catch (e: Exception) { null } catch (e: OutOfMemoryError) { null } finally { f.delete() }
    }
    fun draw(r: PdfRenderer, n: Int, width: Int): Bitmap = r.openPage(n).use { p ->
        val h = (width.toLong() * p.height / p.width).toInt().coerceIn(1, width * 4)
        Bitmap.createBitmap(width, h, Bitmap.Config.ARGB_8888).also { it.eraseColor(android.graphics.Color.WHITE); p.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY) }
    }
    fun page(app: App, b: ByteArray, n: Int, width: Int): Pair<Bitmap, Int>? = open(app, b) { r -> draw(r, n.coerceIn(0, r.pageCount - 1), width) to r.pageCount }
}

@Composable
fun FileScreen(vm: AppViewModel, id: String) {
    val d by vm.data.collectAsStateWithLifecycle(); val a = d.attachments.firstOrNull { it.id == id } ?: return Gone(vm, Go.file(id)); val say = rememberSay()
    var n by rememberSaveable { mutableIntStateOf(0) }; var remove by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }; var pages by remember { mutableIntStateOf(1) }
    val pic by produceState<Bitmap?>(null, id, n) {
        val r = withContext(Dispatchers.IO) { vm.app.vault.get(id)?.let { b -> if (a.mime == "application/pdf") Pdf.page(vm.app, b, n, 1600) else Vault.decode(b, 2200)?.let { it to 1 } } }
        failed = r == null; r?.let { value = it.first; pages = it.second }
    }
    var zoom by remember(n) { mutableFloatStateOf(1f) }; var move by remember(n) { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    if (remove) Confirm(stringResource(R.string.delete_photo), stringResource(R.string.delete_photo_text), stringResource(R.string.delete), { remove = false }) { vm.deleteFile(id) }
    DarkBars()
    Column(Modifier.fillMaxSize().background(Color(0xFF0D1B17)).windowInsetsPadding(WindowInsets.safeDrawing)) {
        Row(Modifier.fillMaxWidth().padding(16.dp, 10.dp), Arrangement.SpaceBetween) { Round(R.drawable.ic_back, stringResource(R.string.back), onClick = vm::back); Round(R.drawable.ic_trash, stringResource(R.string.delete_photo)) { remove = true } }
        Box(Modifier.weight(1f).fillMaxWidth().clipToBounds().pointerInput(n) { detectTransformGestures { _, o, z, _ -> zoom = (zoom * z).coerceIn(1f, 6f)
            // Never further than the edge, so the paper cannot be pushed out of sight.
            val x = size.width * (zoom - 1) / 2; val y = size.height * (zoom - 1) / 2; move = androidx.compose.ui.geometry.Offset((move.x + o.x).coerceIn(-x, x), (move.y + o.y).coerceIn(-y, y)) } }, Alignment.Center) {
            pic?.let { Image(it.asImageBitmap(), stringResource(if (a.mime == "application/pdf") R.string.pdf_n else R.string.photo_n, say.number(n + 1)), Modifier.fillMaxSize().graphicsLayer { scaleX = zoom; scaleY = zoom; translationX = move.x; translationY = move.y }, contentScale = ContentScale.Fit) }
            if (failed) Text(stringResource(R.string.photo_unreadable), Modifier.padding(30.dp), Color.White, textAlign = TextAlign.Center)
        }
        Row(Modifier.fillMaxWidth().padding(16.dp, 10.dp), Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
            // Buttons too, because not everyone can pinch.
            Round(R.drawable.ic_big, stringResource(if (zoom > 1f) R.string.smaller else R.string.bigger), if (zoom > 1f) Ink.sun else Ink.card, size = 56.dp) { if (zoom > 1f) { zoom = 1f; move = androidx.compose.ui.geometry.Offset.Zero } else zoom = 2.5f }
            if (pages > 1) { Round(R.drawable.ic_back, stringResource(R.string.page_before), size = 56.dp) { if (n > 0) n-- }; Text(say.number(n + 1) + "/" + say.number(pages), color = Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 1); Round(R.drawable.ic_next, stringResource(R.string.page_after), size = 56.dp) { if (n < pages - 1) n++ } }
        }
    }
}
@Composable
fun ShareScreen(vm: AppViewModel, id: String) {
    val d by vm.data.collectAsStateWithLifecycle(); val say = rememberSay()
    val p = d.properties.firstOrNull { it.id == id } ?: return Gone(vm, Go.share(id)); val w = remember(p) { vm.content.wanted(p.kind, p.how, p.area) }
    val slots = (w.all.map { it.key } + d.papers.filter { it.propertyId == id }.map { it.slot }).distinct().filter { d.state(id, it) == State.HAVE }
    var off by rememberSaveable { mutableStateOf(listOf<String>()) }; var sure by remember { mutableStateOf(false) }; var saveIt by rememberSaveable { mutableStateOf<Uri?>(null) }; var story by rememberSaveable { mutableStateOf(false) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { to -> val from = saveIt; if (to != null) { if (from != null) vm.copyOut(from, to) else vm.dropEmpty(to) } }
    vm.toSave?.let { (whose, u) -> LaunchedEffect(u) { vm.toSave = null; if (whose != id) return@LaunchedEffect; saveIt = u; try { save.launch("jomir-kagoj.pdf") } catch (e: Exception) { vm.message = R.string.no_app } } }
    val chosen = slots.filter { it !in off }.toSet(); val title = stringResource(R.string.share_property)
    if (sure) Confirm(stringResource(R.string.share_warn_title), stringResource(R.string.share_warn) + "\n\n" + stringResource(R.string.share_list, (slots.filter { it in chosen }.map { x -> paperName(vm, x, d.rows(id, x), w.all.firstOrNull { it.key == x }) } + if (story) listOf(stringResource(R.string.story)) else emptyList()).joinToString(", ")), stringResource(R.string.share_yes), { sure = false }, false) {
        vm.makePdf(id, chosen, story, say.lang) { uri ->
            val i = Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply { clipData = android.content.ClipData.newRawUri(null, uri) }
            vm.ready = Intent.createChooser(i, title)
        }
    }
    Page(vm, title, stringResource(R.string.share_text) + " " + stringResource(R.string.share_warn), bottom = {
        MainButton(stringResource(R.string.share_send), enabled = chosen.isNotEmpty() || story, icon = R.drawable.ic_share) { sure = true }
        if (chosen.isNotEmpty() || story) SoftButton(stringResource(R.string.share_save), Modifier.fillMaxWidth(), R.drawable.ic_file) { vm.makePdf(id, chosen, story, say.lang) { vm.toSave = id to it } }
    }) {
        Text(stringResource(R.string.share_text), style = MaterialTheme.typography.bodyLarge); Notice(stringResource(R.string.share_warn), icon = R.drawable.ic_warning)
        if (d.steps.any { it.propertyId == id }) Panel { Toggle(stringResource(R.string.story), story, stringResource(R.string.share_story)) { story = it } }
        Head(p.name)
        if (slots.isEmpty()) Quiet(stringResource(R.string.share_none))
        slots.forEach { s -> val rows = d.rows(id, s); val n = d.files(rows).size
            Panel { Toggle(paperName(vm, s, rows, w.all.firstOrNull { it.key == s }), s !in off, if (n > 0) stringResource(R.string.n_photos, say.number(n)) else stringResource(R.string.no_photo)) { on -> off = if (on) off - s else off + s } } }
    }
}
