package io.github.iammhador.jomirkagoj.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.*
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.CalendarContract
import android.provider.Settings as Phone
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import androidx.core.content.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.*
import io.github.iammhador.jomirkagoj.R
import io.github.iammhador.jomirkagoj.data.*
import io.github.iammhador.jomirkagoj.domain.*
import io.github.iammhador.jomirkagoj.reminders.Reminders
import io.github.iammhador.jomirkagoj.reminders.upcoming
import java.time.*

@Composable
fun <T> resumed(first: T, read: () -> T): T { var v by remember { mutableStateOf(first) }; LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { v = read() }; return v }

/** Asks for the notification permission once, then carries on either way. [lost] runs instead when the phone was turned meanwhile. */
@Composable
fun rememberNotifyAsk(lost: () -> Unit = {}): (() -> Unit) -> Unit {
    val c = LocalContext.current; var next by remember { mutableStateOf<(() -> Unit)?>(null) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { (next ?: lost)(); next = null }
    return { then -> if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) { next = then; ask.launch(Manifest.permission.POST_NOTIFICATIONS) } else then() }
}

private fun pic(vm: AppViewModel, r: Reminder) = vm.content.deadlines.firstOrNull { it.id == r.rule }?.term?.let { vm.content[it]?.pic }

@Composable
fun RemindersScreen(vm: AppViewModel) {
    val d by vm.data.collectAsStateWithLifecycle(); val prefs by vm.prefs.collectAsStateWithLifecycle(); val c = LocalContext.current; val say = rememberSay()
    val open = d.reminders.filter { !it.done }.map { it.upcoming(vm.today, prefs.offsets) }.sortedBy { it.due }; val done = d.reminders.filter { it.done }.sortedByDescending { it.due }; val names = d.properties.associate { it.id to it.name }
    val title = stringResource(R.string.reminders_title)
    fun left(r: Reminder) = Reminders.daysText(c, daysLeft(r.due, vm.today))
    val pane = stringResource(R.string.tab_reminders)
    val scroll = rememberScrollState()
    Box(Modifier.fillMaxSize()) { Column(Modifier.semantics { paneTitle = pane }.fillMaxSize().background(Ink.paper).verticalScroll(scroll).statusBarsPadding().sides().wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = 720.dp).fillMaxWidth().padding(16.dp, 14.dp, 16.dp, 130.dp), Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.headlineLarge)
            Listen(vm, "reminders", title + "। " + if (open.isEmpty()) stringResource(R.string.no_reminders) else open.joinToString("। ") { listOfNotNull(it.title, names[it.propertyId], left(it)).joinToString(", ") }) }
        if (d.reminders.any { it.remind && !it.done }) RemindRisk(vm)
        val first = open.firstOrNull { it.remind }
        if (first != null) {
            val n = daysLeft(first.due, vm.today); val soon = n <= SOON_DAYS
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(if (soon) Ink.red else Ink.dark).clickable(role = Role.Button) { vm.open(Go.reminder(first.id)) }.padding(18.dp), Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(84.dp).clip(CircleShape).background(Color(0x2EFFFFFF)), Alignment.Center) { Pic(pic(vm, first) ?: "dakhila", 66.dp) }; Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) { Text(first.title, color = Color.White, style = MaterialTheme.typography.headlineSmall); names[first.propertyId]?.let { Text(it, color = Color.White, style = MaterialTheme.typography.bodyMedium) } } }
                Text(left(first), color = Color.White, style = MaterialTheme.typography.displaySmall); Text(say.date(first.due), color = Color.White, style = MaterialTheme.typography.bodyLarge)
            }
        } else if (open.isEmpty()) Panel { Pic("noreminder", 150.dp, modifier = Modifier.align(Alignment.CenterHorizontally)); Text(stringResource(R.string.no_reminders), Modifier.align(Alignment.CenterHorizontally), style = MaterialTheme.typography.titleLarge); Text(stringResource(R.string.reminders_empty), Modifier.padding(top = 4.dp).align(Alignment.CenterHorizontally), Ink.quiet, textAlign = androidx.compose.ui.text.style.TextAlign.Center, style = MaterialTheme.typography.bodyMedium) }
        open.filter { it != first }.forEach { r -> ReminderRow(vm, r, names[r.propertyId], if (r.remind) left(r) else stringResource(R.string.reminder_off)) }
        MainButton(stringResource(R.string.new_reminder), icon = R.drawable.ic_plus) { vm.open(Go.newReminder()) }
        Link(R.drawable.ic_check, stringResource(R.string.check_reminders), stringResource(R.string.check_reminders_text)) { vm.open(Go.CHECK) }
        if (done.isNotEmpty()) { Head(stringResource(R.string.finished)); done.forEach { ReminderRow(vm, it, names[it.propertyId], stringResource(R.string.done)) } }
    }; StatusShade(scroll) }
}

@Composable
private fun ReminderRow(vm: AppViewModel, r: Reminder, owner: String?, left: String) { val say = rememberSay()
    Panel(onClick = { vm.open(Go.reminder(r.id)) }) { Row(verticalAlignment = Alignment.CenterVertically) { Pic(pic(vm, r) ?: "sign", 52.dp); Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) { Text(r.title, style = MaterialTheme.typography.titleMedium); Quiet(listOfNotNull(owner, say.date(r.due)).joinToString(" · ")); Text(left, style = MaterialTheme.typography.labelLarge, color = if (!r.done && r.remind && daysLeft(r.due, vm.today) <= SOON_DAYS) Ink.redText else Ink.dark) }; Ic(R.drawable.ic_next, Ink.quiet) } } }

@Composable
fun EditReminderScreen(vm: AppViewModel, id: String?, property: String?, rule: String?) {
    val d by vm.data.collectAsStateWithLifecycle(); val say = rememberSay(); val c = LocalContext.current
    val old = id?.let { x -> d.reminders.firstOrNull { it.id == x }?.upcoming(vm.today, vm.prefs.value.offsets) ?: return Gone(vm, Go.reminder(id)) }
    val here = if (id != null) Go.reminder(id) else Go.newReminder(property, rule)
    var owner by rememberSaveable { mutableStateOf(old?.propertyId ?: property ?: d.properties.singleOrNull()?.id) }
    var ruleId by rememberSaveable { mutableStateOf(old?.rule ?: rule) }
    val x = vm.content.deadlines.firstOrNull { it.id == ruleId }
    var title by rememberSaveable { mutableStateOf(old?.title ?: x?.name?.say(say.lang).orEmpty()) }
    var from by rememberSaveable { mutableStateOf<Long?>(null) }
    var due by rememberSaveable { mutableStateOf(old?.due?.toEpochDay() ?: x?.takeIf { it.type == "yearly" }?.let { Deadlines.nextYearly(it.month, it.day, vm.today).toEpochDay() }) }
    var yearly by rememberSaveable { mutableStateOf(old?.yearly ?: (x?.type == "yearly")) }; var remind by rememberSaveable { mutableStateOf(old?.remind ?: true) }; var remove by remember { mutableStateOf(false) }
    val finish = { vm.checkReminders(); if (remind && !Reminders.canNotify(c)) vm.message = R.string.notify_off; vm.backFrom(here) }; val ask = rememberNotifyAsk(finish)
    // The same new reminder keeps one id, so a double tap cannot save it twice.
    val newOne = rememberSaveable { newId() }
    fun choose(r: Deadline?) { ruleId = r?.id; title = r?.name?.say(say.lang).orEmpty(); from = null; yearly = r?.type == "yearly"; due = if (r?.type == "yearly") Deadlines.nextYearly(r.month, r.day, vm.today).toEpochDay() else null }
    /** What is on the screen now. A finished one that gets a new date is open again. */
    fun filled(reopen: Boolean): Reminder? { val day = due?.let(LocalDate::ofEpochDay) ?: return null; if (title.isBlank()) return null
        return (old ?: Reminder(id = newOne, title = "", due = vm.today)).copy(propertyId = owner, rule = ruleId, title = title.trim(), due = day, yearly = yearly, remind = remind, done = old?.done == true && !(reopen && day != old.due)) }
    // Someone else in the family may already have marked this year's, so a far date is asked about first.
    var early by remember { mutableStateOf(false) }; fun finished() { old?.let { vm.reminderDone(filled(false) ?: it); vm.backFrom(here) } }
    if (early && old != null) Confirm(stringResource(R.string.done_early), stringResource(R.string.done_early_text, say.date(old.due)), stringResource(R.string.done_early_yes), { early = false }, false) { finished() }
    if (remove) Confirm(stringResource(R.string.delete_reminder), stringResource(R.string.delete_reminder_text), stringResource(R.string.delete), { remove = false }) { vm.deleteReminder(old!!.id) }
    val p = d.properties.firstOrNull { it.id == owner }; val rules = if (p == null) emptyList() else vm.content.deadlines.filter { it.fits(p.kind, p.how, p.area) }
    val leave = rememberLeave(vm, if (old == null) title.isNotBlank() && title != x?.name?.say(say.lang) || from != null || !remind || yearly != (x?.type == "yearly") || due != x?.takeIf { it.type == "yearly" }?.let { Deadlines.nextYearly(it.month, it.day, vm.today).toEpochDay() } else title != old.title || due != old.due.toEpochDay() || yearly != old.yearly || remind != old.remind)
    Page(vm, stringResource(if (old == null) R.string.new_reminder else R.string.reminder), onBack = leave, listen = listOfNotNull(title.ifBlank { null }, due?.let { say.date(LocalDate.ofEpochDay(it)) }, x?.text?.say(say.lang)).joinToString("। "), bottom = {
        MainButton(stringResource(R.string.save)) {
            if (title.isBlank()) vm.message = R.string.need_title else if (due == null) vm.message = R.string.need_date
            else filled(true)?.let { r -> vm.saveReminder(r) { ask(finish) } } }
    }) {
        if (old != null && !old.done) SoftButton(if (old.yearly) stringResource(R.string.done_this_year, say.digits(old.due.year.toString())) else stringResource(R.string.mark_done), Modifier.fillMaxWidth(), R.drawable.ic_check, Ink.dark, Color.White) { if (old.yearly && daysLeft(old.due, vm.today) > 90) early = true else finished() }
        if (old == null && d.properties.isNotEmpty()) { Head(stringResource(R.string.which_property)); Choices(d.properties, p, { it.name }) { owner = it.id; if (x != null && !x.fits(it.kind, it.how, it.area)) choose(null) } }
        if (old == null && rules.isNotEmpty()) { Head(stringResource(R.string.what_reminder)); Choices(rules + null, x, { it?.name?.say(say.lang) ?: stringResource(R.string.something_else) }) { choose(it) } }
        if (x != null) { Notice(x.text.say(say.lang)); if (x.lawyer) Notice(stringResource(R.string.ask_lawyer), Ink.soft("red"), R.drawable.ic_warning); if (x.grade == "C") Notice(stringResource(R.string.please_confirm)) }
        Field(title, { title = it.take(100) }, stringResource(R.string.reminder_name))
        if (x?.type == "after") {
            DateRow(x.from?.say(say.lang) ?: stringResource(R.string.start_date), from?.let(LocalDate::ofEpochDay)) { from = it.toEpochDay(); due = Deadlines.after(it, x.amount, x.unit).toEpochDay() }
            Quiet(stringResource(R.string.date_counted))
            Spoken(due?.let { stringResource(R.string.last_date) + ": " + say.date(LocalDate.ofEpochDay(it)) }.orEmpty())
        }
        DateRow(stringResource(R.string.last_date), due?.let(LocalDate::ofEpochDay)) { due = it.toEpochDay() }
        val passed = due != null && due!! < vm.today.toEpochDay(); val late = stringResource(if (x?.lawyer == true) R.string.date_passed_lawyer else R.string.date_passed); Spoken(if (passed) late else "")
        if (passed) Notice(late, Ink.soft("red"), R.drawable.ic_warning)
        Panel { Toggle(stringResource(R.string.every_year), yearly) { yearly = it }; Toggle(stringResource(R.string.remind_me), remind, stringResource(R.string.remind_me_text)) { remind = it } }
        if (due != null && title.isNotBlank()) SoftButton(stringResource(R.string.to_calendar), Modifier.fillMaxWidth(), R.drawable.ic_calendar) {
            val t = due!! * 86_400_000L // all-day events are given in UTC
            if (!c.go(Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI).putExtra(CalendarContract.Events.TITLE, title).putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, true).putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, t).putExtra(CalendarContract.EXTRA_EVENT_END_TIME, t + 86_400_000L))) vm.message = R.string.no_app
        }
        x?.sources?.forEach { s -> Text(stringResource(R.string.source_is, s.name), Modifier.fillMaxWidth().clickable(role = Role.Button) { if (!c.web(s.url)) vm.message = R.string.no_app }.heightIn(min = 48.dp).wrapContentHeight(), color = Ink.blue, style = MaterialTheme.typography.bodyMedium) }
        if (old != null) TextButton({ remove = true }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Ic(R.drawable.ic_trash, Ink.redText); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.delete_reminder), color = Ink.redText, style = MaterialTheme.typography.labelLarge) }
    }
}

/** Automatic backup has stopped, for example because its folder was deleted. People who trust it never open the backup page. */
@Composable
fun BackupRisk(vm: AppViewModel) {
    val p by vm.prefs.collectAsStateWithLifecycle()
    val d by vm.data.collectAsStateWithLifecycle(); val never = p.lastBackup == 0L && d.attachments.isNotEmpty()
    if (p.autoError || never) Panel(colour = Ink.soft(if (p.autoError) "red" else "yellow"), onClick = { vm.open(Go.BACKUP) }) { Row(verticalAlignment = Alignment.CenterVertically) {
        Ic(R.drawable.ic_warning, Ink.text, 28.dp); Spacer(Modifier.width(12.dp)); Text(stringResource(if (p.autoError) R.string.auto_failed_detail else R.string.backup_never), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall); Ic(R.drawable.ic_next, Ink.text) } }
}

/** Shown while the phone's settings could stop the reminders. Nobody would look for this by themselves. */
@Composable
fun RemindRisk(vm: AppViewModel) {
    val c = LocalContext.current; val notify = resumed(true) { Reminders.canNotify(c) }
    var unused by remember { mutableStateOf<Boolean?>(null) }; resumed(0) { unusedOff(c) { unused = it }; 0 }
    if (!notify || unused == false) Panel(colour = Ink.soft("yellow"), onClick = { vm.open(Go.CHECK) }) { Row(verticalAlignment = Alignment.CenterVertically) {
        Ic(R.drawable.ic_warning, Ink.text, 28.dp); Spacer(Modifier.width(12.dp))
        Text(stringResource(if (!notify) R.string.remind_off else R.string.remind_risk), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
        Ic(R.drawable.ic_next, Ink.text) } }
}

private fun unusedOff(c: Context, got: (Boolean?) -> Unit) {
    val f = PackageManagerCompat.getUnusedAppRestrictionsStatus(c)
    f.addListener({ got(try { when (f.get()) { UnusedAppRestrictionsConstants.DISABLED -> true; UnusedAppRestrictionsConstants.API_30, UnusedAppRestrictionsConstants.API_30_BACKPORT, UnusedAppRestrictionsConstants.API_31 -> false; else -> null } } catch (e: Exception) { null }) }, ContextCompat.getMainExecutor(c))
}
private fun whenText(at: Long, say: Say): String { val t = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()); return say.date(t.toLocalDate()) + ", " + clock(t.hour * 60 + t.minute, say) }
fun clock(m: Int, say: Say): String { val h = m / 60; val t = say.digits("%d:%02d".format(java.util.Locale.ROOT, if (h % 12 == 0) 12 else h % 12, m % 60))
    return if (say.bn) (when (h) { in 4..5 -> "ভোর"; in 6..11 -> "সকাল"; in 12..14 -> "দুপুর"; in 15..17 -> "বিকাল"; in 18..19 -> "সন্ধ্যা"; else -> "রাত" }) + " " + t else t + if (h < 12) " am" else " pm" }

@SuppressLint("BatteryLife")
@Composable
fun CheckScreen(vm: AppViewModel) {
    val p by vm.prefs.collectAsStateWithLifecycle(); val c = LocalContext.current; val ask = rememberNotifyAsk(); val say = rememberSay()
    val notify = resumed(true) { Reminders.canNotify(c) }; val battery = resumed(true) { c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName) }
    var unused by remember { mutableStateOf<Boolean?>(null) }; resumed(0) { unusedOff(c) { unused = it }; 0 }
    val details = Intent(Phone.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + c.packageName))
    Page(vm, stringResource(R.string.check_reminders), stringResource(if (notify) R.string.check_notify_ok else R.string.check_notify_bad)) {
        CheckRow(notify, stringResource(R.string.check_notify), stringResource(if (notify) R.string.check_notify_ok else R.string.check_notify_bad)) { ask { if (!Reminders.canNotify(c)) c.go(if (Build.VERSION.SDK_INT >= 26) Intent(Phone.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Phone.EXTRA_APP_PACKAGE, c.packageName) else details) } }
        unused?.let { ok -> CheckRow(ok, stringResource(R.string.check_unused), stringResource(if (ok) R.string.check_unused_ok else R.string.check_unused_bad)) { c.go(IntentCompat.createManageUnusedAppRestrictionsIntent(c, c.packageName)) } }
        CheckRow(battery, stringResource(R.string.check_battery), stringResource(if (battery) R.string.check_battery_ok else R.string.check_battery_bad)) { if (!c.go(Intent(Phone.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))) c.go(details) }
        Panel { Info(stringResource(R.string.next_reminder), if (p.nextAlarm == 0L) stringResource(R.string.none_planned) else whenText(p.nextAlarm, say)); Info(stringResource(R.string.last_check), if (p.lastCheck == 0L) stringResource(R.string.never) else whenText(p.lastCheck, say)) }
        SoftButton(stringResource(R.string.send_test), Modifier.fillMaxWidth(), R.drawable.ic_bell) { vm.app.reminders.sendTest(); vm.message = R.string.test_sent }
        val maker = Build.MANUFACTURER.lowercase(java.util.Locale.ROOT)
        val tip = when { maker in setOf("xiaomi", "redmi", "poco") -> R.string.tip_xiaomi; maker in setOf("oppo", "realme", "oneplus") -> R.string.tip_oppo; maker in setOf("vivo", "iqoo") -> R.string.tip_vivo; maker == "samsung" -> R.string.tip_samsung; else -> null }
        if (tip != null) Panel(colour = Ink.soft("yellow")) { Text(stringResource(R.string.tip_title), style = MaterialTheme.typography.titleMedium); Text(stringResource(tip)) }
        Head(stringResource(R.string.extra_safe)); Text(stringResource(R.string.extra_safe_detail), style = MaterialTheme.typography.bodyLarge)
    }
}
@Composable fun Info(k: String, v: String) = Column(Modifier.fillMaxWidth().padding(vertical = 5.dp).semantics(mergeDescendants = true) {}) { Quiet(k); Text(v, style = MaterialTheme.typography.bodyLarge) }

@Composable
private fun CheckRow(ok: Boolean, title: String, detail: String, onFix: () -> Unit) = Panel(colour = Ink.soft(if (ok) "green" else "yellow")) {
    Row { Ic(if (ok) R.drawable.ic_check else R.drawable.ic_warning, if (ok) Ink.dark else Ink.text, 28.dp); Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) { Text(title, style = MaterialTheme.typography.titleMedium); Text(detail); if (!ok) SoftButton(stringResource(R.string.open_settings), colour = Color.White, onClick = onFix) } }
}
