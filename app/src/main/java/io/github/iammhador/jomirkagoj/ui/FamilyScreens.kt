package io.github.iammhador.jomirkagoj.ui

import android.app.KeyguardManager
import android.content.*
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.iammhador.jomirkagoj.BuildConfig
import io.github.iammhador.jomirkagoj.R
import io.github.iammhador.jomirkagoj.domain.*
import java.time.*

@Composable
fun ago(at: Long, say: Say): String {
    if (at == 0L) return stringResource(R.string.never)
    val d = (LocalDate.now().toEpochDay() - Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()).toInt()
    return when { d <= 0 -> stringResource(R.string.today); d == 1 -> stringResource(R.string.yesterday); else -> stringResource(R.string.days_ago, say.number(d)) }
}

@Composable
fun FamilyScreen(vm: AppViewModel) {
    val p by vm.prefs.collectAsStateWithLifecycle(); val d by vm.data.collectAsStateWithLifecycle(); val say = rememberSay()
    val title = stringResource(R.string.family_title); val text = stringResource(R.string.family_text); val last = stringResource(R.string.last_backup, ago(p.lastBackup, say))
    val safe = p.lastBackup > 0 && !p.changedSinceBackup && !p.photosMissing && !p.autoError
    val pane = stringResource(R.string.tab_family)
    val scroll = rememberScrollState()
    Box(Modifier.fillMaxSize()) { Column(Modifier.semantics { paneTitle = pane }.fillMaxSize().background(Ink.paper).verticalScroll(scroll).statusBarsPadding().sides().wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = 720.dp).fillMaxWidth().padding(16.dp, 14.dp, 16.dp, 130.dp), Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.headlineLarge); Listen(vm, "family", "$title। $text। $last") }
        Panel(colour = Ink.soft("yellow")) { Row(verticalAlignment = Alignment.CenterVertically) { Pic("family", 84.dp); Spacer(Modifier.width(14.dp)); Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge) } }
        MainButton(stringResource(R.string.share_property), icon = R.drawable.ic_share) { vm.open(d.properties.singleOrNull()?.let { Go.share(it.id) } ?: Go.pick("send")) }
        Panel(colour = Ink.soft(if (safe) "green" else "red"), onClick = { vm.open(Go.BACKUP) }) { Row(verticalAlignment = Alignment.CenterVertically) { Ic(if (safe) R.drawable.ic_check else R.drawable.ic_cloud, Ink.text, 34.dp); Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) { Text(stringResource(R.string.backup), style = MaterialTheme.typography.titleLarge); Text(last); if (!safe && d.properties.isNotEmpty()) Text(stringResource(R.string.backup_why), style = MaterialTheme.typography.bodyMedium) }; Ic(R.drawable.ic_next) } }
        Link(R.drawable.ic_time, stringResource(R.string.restore), stringResource(R.string.restore_text)) { vm.restore = RestoreState.Idle; vm.open(Go.RESTORE) }
        Link(R.drawable.ic_gear, stringResource(R.string.settings), stringResource(R.string.settings_text)) { vm.open(Go.SETTINGS) }
        Link(R.drawable.ic_info, stringResource(R.string.about), stringResource(R.string.not_government)) { vm.open(Go.ABOUT) }
    }; StatusShade(scroll) }
}

private val OFFSETS = listOf(60, 30, 14, 7, 3, 1, 0)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(vm: AppViewModel) {
    val p by vm.prefs.collectAsStateWithLifecycle(); val say = rememberSay(); val c = LocalContext.current; var time by remember { mutableStateOf(false) }
    if (time) { val t = rememberTimePickerState(p.minuteOfDay / 60, p.minuteOfDay % 60, false)
        AlertDialog({ time = false }, title = { Text(stringResource(R.string.reminder_time), style = MaterialTheme.typography.titleLarge) }, text = { Column(Modifier.verticalScroll(rememberScrollState())) { TimeInput(t) } },
            confirmButton = { TextButton({ vm.settings { it.copy(minuteOfDay = t.hour * 60 + t.minute) }; time = false }) { Text(stringResource(R.string.ok)) } }, dismissButton = { TextButton({ time = false }) { Text(stringResource(R.string.cancel)) } }) }
    Page(vm, stringResource(R.string.settings)) {
        Head(stringResource(R.string.language)); Choices(listOf("bn" to "বাংলা", "en" to "English"), null.let { if (say.lang == "en") "en" to "English" else "bn" to "বাংলা" }, { it.second }) { AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(it.first)) }
        Panel {
            Toggle(stringResource(R.string.easy_mode), p.easy, stringResource(R.string.easy_mode_text)) { on -> vm.settings { it.copy(easy = on) } }
            Toggle(stringResource(R.string.lock_app), p.appLock, stringResource(R.string.lock_app_text)) { on -> if (on && !c.getSystemService(KeyguardManager::class.java).isDeviceSecure) vm.message = R.string.error_no_lock else vm.settings { it.copy(appLock = on) } }
        }
        if (p.appLock && !resumed(true) { c.getSystemService(KeyguardManager::class.java).isDeviceSecure }) Notice(stringResource(R.string.lock_gone), Ink.soft("red"), R.drawable.ic_warning)
        Head(stringResource(R.string.reminder_days), detail = stringResource(R.string.reminder_days_text))
        val sameDay = stringResource(R.string.same_day)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { (OFFSETS + p.offsets).distinct().sortedDescending().forEach { n ->
            Choice(if (n == 0) sameDay else stringResource(R.string.days_before, say.number(n)), n in p.offsets, role = Role.Checkbox) { vm.settings { s -> val l = if (n in s.offsets) s.offsets - n else s.offsets + n; if (l.isEmpty()) s else s.copy(offsets = l.sortedDescending()) } } } }
        Link(R.drawable.ic_time, stringResource(R.string.reminder_time), clock(p.minuteOfDay, say)) { time = true }
        Link(R.drawable.ic_bell, stringResource(R.string.check_reminders), stringResource(R.string.check_reminders_text)) { vm.open(Go.CHECK) }
        Link(R.drawable.ic_edit, stringResource(R.string.set_sizes), stringResource(R.string.set_sizes_text)) { vm.open(Go.SIZES) }
        Notice(stringResource(R.string.not_government), Ink.soft)
    }
}

@Composable
fun SizesScreen(vm: AppViewModel) {
    val p by vm.prefs.collectAsStateWithLifecycle(); var sizes by rememberSaveable(stateSaver = androidx.compose.runtime.saveable.mapSaver({ it.toMap() }, { m -> m.mapValues { it.value as String } })) { mutableStateOf(p.sizes) }
    val ok = sizes.values.all { it.isBlank() || LandUnit.amount(it) != null }
    val leave = rememberLeave(vm, sizes.filterValues(String::isNotBlank) != p.sizes)
    Page(vm, stringResource(R.string.set_sizes), stringResource(R.string.sizes_text), onBack = leave, bottom = { MainButton(stringResource(R.string.save), enabled = ok) { vm.settings { it.copy(sizes = sizes.filterValues(String::isNotBlank)) }; vm.back() } }) {
        Text(stringResource(R.string.sizes_text), style = MaterialTheme.typography.bodyLarge)
        LandUnit.LOCAL.forEach { u -> val v = sizes[u].orEmpty(); val name = stringResource(unitNames.getValue(u))
            Field(v, { sizes = sizes + (u to it.take(12)) }, stringResource(R.string.one_is, name), number = true, error = v.isNotBlank() && LandUnit.amount(v) == null) }
        Notice(stringResource(R.string.sizes_law))
    }
}

@Composable
private fun PasswordDialog(onClose: () -> Unit, onOk: (String) -> Unit) {
    var a by remember { mutableStateOf("") }; var b by remember { mutableStateOf("") }; var show by remember { mutableStateOf(false) }
    AlertDialog(onClose, modifier = Modifier.imePadding(), properties = Typing, confirmButton = { TextButton({ onClose(); onOk(a) }, enabled = a.length >= 8 && a == b) { Text(stringResource(R.string.next)) } }, dismissButton = { TextButton(onClose) { Text(stringResource(R.string.cancel)) } },
        title = { Text(stringResource(R.string.choose_password), style = MaterialTheme.typography.titleLarge) }, text = { Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.password_warning)); Field(a, { a = it }, stringResource(R.string.password), password = !show, hint = stringResource(R.string.password_new)); Field(b, { b = it }, stringResource(R.string.password_again), password = !show, error = b.isNotEmpty() && a != b, hint = if (b.isNotEmpty() && a != b) stringResource(R.string.password_differ) else null); Toggle(stringResource(R.string.show_password), show) { show = it } } })
}

@Composable
fun BackupScreen(vm: AppViewModel) {
    val p by vm.prefs.collectAsStateWithLifecycle(); val say = rememberSay(); var ask by rememberSaveable { mutableStateOf("") }
    var plain by remember { mutableStateOf(false) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { u -> val x = vm.pending; vm.pending = null; if (u != null) { if (x != null) vm.saveBackup(u, x) else vm.dropEmpty(u) } }
    val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { u -> val x = vm.pending; vm.pending = null; if (u != null) { if (x != null) vm.setAuto(u, x) else vm.message = R.string.error_backup } }
    val zip = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { it?.let(vm::export) }
    fun <T> androidx.activity.result.ActivityResultLauncher<T>.go(x: T) = try { launch(x) } catch (e: ActivityNotFoundException) { vm.message = R.string.no_app }
    if (ask.isNotEmpty()) { val what = ask; PasswordDialog({ ask = "" }) { x -> when (what) { "save" -> { vm.pending = x; save.go(vm.app.backups.fileName()) }; "auto" -> { vm.pending = x; folder.go(null) }; else -> vm.shareBackup(x) } } }
    if (plain) Confirm(stringResource(R.string.export), stringResource(R.string.export_warning), stringResource(R.string.next), { plain = false }) { zip.go("jomir-kagoj-export.zip") }
    Page(vm, stringResource(R.string.backup), stringResource(R.string.backup_detail)) {
        Panel(colour = Ink.soft(if (p.lastBackup == 0L || p.changedSinceBackup || p.photosMissing) "yellow" else "green")) { Text(stringResource(R.string.last_backup, ago(p.lastBackup, say)), style = MaterialTheme.typography.titleLarge); if (p.changedSinceBackup) Text(stringResource(R.string.changed_since)) }
        if (p.photosMissing) Notice(stringResource(R.string.backup_missing), Ink.soft("red"), R.drawable.ic_warning)
        Text(stringResource(R.string.backup_detail), style = MaterialTheme.typography.bodyLarge)
        MainButton(stringResource(R.string.save_cloud), icon = R.drawable.ic_cloud) { ask = "save" }
        SoftButton(stringResource(R.string.send_phone), Modifier.fillMaxWidth(), R.drawable.ic_share) { ask = "share" }
        SoftButton(stringResource(R.string.restore), Modifier.fillMaxWidth(), R.drawable.ic_time) { vm.restore = RestoreState.Idle; vm.open(Go.RESTORE) }
        Head(stringResource(R.string.auto_backup), detail = stringResource(R.string.auto_detail)); if (p.autoError) Notice(stringResource(R.string.auto_failed_detail), Ink.soft("red"), R.drawable.ic_warning)
        if (p.autoFolder == null) SoftButton(stringResource(R.string.choose_folder), Modifier.fillMaxWidth(), R.drawable.ic_file) { ask = "auto" } else { Text(stringResource(R.string.auto_on)); SoftButton(stringResource(R.string.turn_off), Modifier.fillMaxWidth()) { vm.setAuto(null, null) } }
        Head(stringResource(R.string.export), detail = stringResource(R.string.export_detail)); SoftButton(stringResource(R.string.export), Modifier.fillMaxWidth(), R.drawable.ic_file) { plain = true }
    }
}

/** The one thing to do at first, and a small way back after that. */
@Composable
private fun PickFile(first: Boolean, onClick: () -> Unit) = if (first) MainButton(stringResource(R.string.choose_backup), icon = R.drawable.ic_cloud, onClick = onClick) else SoftButton(stringResource(R.string.choose_other), Modifier.fillMaxWidth(), R.drawable.ic_cloud, onClick = onClick)

@Composable
fun RestoreScreen(vm: AppViewModel) {
    val say = rememberSay(); val d by vm.data.collectAsStateWithLifecycle(); 
    val finish = { vm.restore = RestoreState.Idle; vm.settings { it.copy(onboarded = true) }; vm.opened(); vm.tab(Go.HOME) }; val ask = rememberNotifyAsk(finish)
    var uri by rememberSaveable { mutableStateOf<String?>(null) }; var pw by remember { mutableStateOf("") }; var sure by remember { mutableStateOf(false) }; var show by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { if (it != null) { uri = it.toString(); vm.restore = RestoreState.Idle } }
    if (sure) Confirm(stringResource(R.string.replace_title), stringResource(R.string.replace_detail), stringResource(R.string.replace), { sure = false }) { vm.applyBackup(true) }
    val s = vm.restore
    Page(vm, stringResource(R.string.restore), stringResource(R.string.restore_detail)) {
        Spoken(when (s) { is RestoreState.Working -> stringResource(R.string.please_wait); is RestoreState.Ready -> stringResource(R.string.inside_backup); is RestoreState.Done -> stringResource(R.string.restored); is RestoreState.Failed -> stringResource(s.message) + "। " + stringResource(R.string.nothing_changed); else -> "" })
        when (s) {
            is RestoreState.Working -> Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(); Spacer(Modifier.width(16.dp)); Text(stringResource(R.string.please_wait)) }
            is RestoreState.Ready -> { val x = s.preview
                Panel { Text(stringResource(R.string.inside_backup), style = MaterialTheme.typography.titleLarge); if (x.made > 0) Info(stringResource(R.string.made_on), say.date(Instant.ofEpochMilli(x.made).atZone(ZoneId.systemDefault()).toLocalDate()))
                    Info(stringResource(R.string.properties), say.number(x.properties)); Info(stringResource(R.string.count_papers), say.number(x.papers)); Info(stringResource(R.string.photos), say.number(x.photos)); Info(stringResource(R.string.tab_reminders), say.number(x.reminders)) }
                if (x.missing > 0) Notice(stringResource(R.string.photos_missing, say.number(x.missing)), icon = R.drawable.ic_warning)
                if (d.properties.isEmpty() && d.reminders.isEmpty()) MainButton(stringResource(R.string.restore_now)) { vm.applyBackup(true) }
                else { MainButton(stringResource(R.string.merge)) { vm.applyBackup(false) }; Quiet(stringResource(R.string.merge_detail)); SoftButton(stringResource(R.string.replace), Modifier.fillMaxWidth(), colour = Ink.red, on = Color.White) { sure = true } } }
            is RestoreState.Done -> { Panel(colour = Ink.soft("green")) { Text(stringResource(R.string.restored), style = MaterialTheme.typography.titleLarge); Text(stringResource(R.string.restored_detail)) }
                MainButton(stringResource(R.string.done)) { ask(finish) } }
            else -> {
                if (uri == null) Pic("restore", 170.dp, modifier = Modifier.align(Alignment.CenterHorizontally))
                Text(stringResource(R.string.restore_detail), style = MaterialTheme.typography.bodyLarge)
                PickFile(uri == null) { try { pick.launch(arrayOf("*/*")) } catch (e: ActivityNotFoundException) { vm.message = R.string.no_app } }
                if (uri != null) { Text(stringResource(R.string.file_chosen)); Field(pw, { pw = it }, stringResource(R.string.password), password = !show); Toggle(stringResource(R.string.show_password), show) { show = it }; MainButton(stringResource(R.string.open_backup), enabled = pw.isNotEmpty()) { vm.openBackup(Uri.parse(uri), pw) } }
                if (s is RestoreState.Failed) Panel(colour = Ink.soft("red")) { Text(stringResource(s.message), style = MaterialTheme.typography.titleMedium); Text(stringResource(R.string.nothing_changed)) }
            }
        }
    }
}

@Composable
fun AboutScreen(vm: AppViewModel) { val gov = stringResource(R.string.not_government); val lines = listOf(R.string.about_what, R.string.about_not, R.string.about_private, R.string.about_draft, R.string.about_ai, R.string.about_licence, R.string.about_fonts).map { stringResource(it) }
    Page(vm, stringResource(R.string.about), (listOf(gov) + lines).joinToString(" ")) {
        World(io.github.iammhador.jomirkagoj.domain.Kind.LAND, Modifier.width(200.dp).align(Alignment.CenterHorizontally)); Text(stringResource(R.string.app_name), style = MaterialTheme.typography.displaySmall); Quiet(stringResource(R.string.version, rememberSay().digits(BuildConfig.VERSION_NAME)))
        Notice(gov); lines.forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
    } }
