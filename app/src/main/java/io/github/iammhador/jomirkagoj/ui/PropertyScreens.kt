package io.github.iammhador.jomirkagoj.ui

import androidx.compose.foundation.relocation.bringIntoViewRequester
import kotlinx.coroutines.launch
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.iammhador.jomirkagoj.R
import io.github.iammhador.jomirkagoj.reminders.upcoming
import io.github.iammhador.jomirkagoj.data.*
import io.github.iammhador.jomirkagoj.domain.*

@Composable
private fun Tile(name: String, chosen: Boolean, modifier: Modifier, onClick: () -> Unit, picture: @Composable () -> Unit) =
    Column(modifier.clip(RoundedCornerShape(22.dp)).background(if (chosen) Color(0xFFD8F2D3) else Ink.card).border(4.dp, if (chosen) Ink.dark else Color.Transparent, RoundedCornerShape(22.dp))
        .semantics { selected = chosen }.clickable(role = Role.RadioButton, onClick = onClick).padding(8.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        picture(); Row(verticalAlignment = Alignment.CenterVertically) { if (chosen) { Ic(R.drawable.ic_check, Ink.dark, 20.dp); Spacer(Modifier.width(4.dp)) }; Text(name, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center) }
    }

@Composable
private fun <T> Grid(items: List<T>, columns: Int, cell: @Composable (T, Modifier) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    items.chunked(columns).forEach { row -> Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(10.dp)) { row.forEach { cell(it, Modifier.weight(1f).fillMaxHeight()) }; repeat(columns - row.size) { Spacer(Modifier.weight(1f)) } } }
}

@OptIn(ExperimentalLayoutApi::class)
/** "এই [জমি] আমি [বাবার কাছ থেকে] পেয়েছি", built by touching pictures. */
@Composable
fun AddScreen(vm: AppViewModel) {
    var kind by rememberSaveable { mutableStateOf<String?>(null) }; var how by rememberSaveable { mutableStateOf<String?>(null) }
    var area by rememberSaveable { mutableStateOf<String?>(null) }; var name by rememberSaveable { mutableStateOf("") }
    val large = bigText(); val dokan = kind == Kind.DOKAN
    val kindWord = kind?.let { stringResource(kindNames.getValue(it)).lowercase() } ?: "……"; val howWord = how?.let { stringResource(howWords.getValue(it)) } ?: "……"
    val template = stringResource(if (how == "unknown") R.string.sentence_unknown else if (dokan) R.string.sentence_dokan else R.string.sentence)
    val sentence = String.format(template, kindWord, howWord)
    val suggested = kind?.let { stringResource(R.string.our_kind, kindWord) } ?: ""; val tax = stringResource(R.string.land_tax_title)
    val newTitle = stringResource(R.string.add_new)
    val scroll = rememberScrollState(); val asks = remember { List(3) { androidx.compose.foundation.relocation.BringIntoViewRequester() } }; val scope = rememberCoroutineScope()
    var before by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(kind, how) { val now = "$kind/$how"; if (kind != null && now != before) { kotlinx.coroutines.delay(120); asks[if (how == null) 1 else 2].bringIntoView() }; before = now }
    // An answer takes the message away, so it never covers the next question.
    LaunchedEffect(kind, how, area) { if (vm.message == R.string.answer_first) vm.message = null }
    val low = crowded()
    val button: @Composable () -> Unit = {
        MainButton(stringResource(R.string.show_papers), colour = Ink.sun, on = Ink.text) {
            // A tap too early shows the question that is still open.
            val open = when { kind == null -> 0; how == null -> 1; area == null -> 2; else -> -1 }
            if (open >= 0) { vm.message = R.string.answer_first; scope.launch { asks[open].bringIntoView() } }
            else vm.addProperty(Property(kind = kind!!, how = how!!, area = area!!, name = name.trim().ifEmpty { suggested }), tax)
        }
    }
    Column(Modifier.semantics { paneTitle = newTitle }.fillMaxSize().background(Ink.sky).windowInsetsPadding(WindowInsets.safeDrawing)) {
        Row(Modifier.fillMaxWidth().padding(16.dp, 10.dp), Arrangement.SpaceBetween) {
            Round(R.drawable.ic_back, stringResource(R.string.back), onClick = vm::back)
            Listen(vm, "add", listOf(sentence.takeIf { kind != null && how != null } ?: "", stringResource(R.string.what_is_it), stringResource(if (dokan) R.string.how_hold else R.string.how_got)).filter { it.isNotEmpty() }.joinToString("। "))
        }
        Column(Modifier.weight(1f).verticalScroll(scroll).padding(16.dp, 0.dp, 16.dp, 20.dp).widthIn(max = 640.dp).align(Alignment.CenterHorizontally), Arrangement.spacedBy(10.dp)) {
            FlowRow(Modifier.clearAndSetSemantics { heading(); contentDescription = sentence; liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(8.dp), Arrangement.spacedBy(6.dp)) {
                val big = MaterialTheme.typography.headlineLarge; val gap = Modifier.padding(vertical = 4.dp)
                Regex("%[12]\\\$s|[^%]+").findAll(template).forEach { m -> when (m.value) {
                    "%1\$s" -> Text(kindWord, Modifier.clip(RoundedCornerShape(16.dp)).background(Ink.dark).padding(14.dp, 4.dp), Color.White, style = big)
                    "%2\$s" -> Text(howWord, Modifier.clip(RoundedCornerShape(16.dp)).background(Ink.blue).padding(14.dp, 4.dp), Color.White, style = big)
                    else -> m.value.trim().split(" ").filter { it.isNotEmpty() }.forEach { Text(it, gap, style = big) }
                } }
            }
            Head(stringResource(R.string.what_is_it), Modifier.bringIntoViewRequester(asks[0]))
            Grid(Kind.ALL, if (large) 1 else 2) { k, m -> Tile(stringResource(kindNames.getValue(k)), k == kind, m, { if ((k == Kind.DOKAN) != dokan) how = null; kind = k }) { World(k, Modifier.widthIn(max = 130.dp).fillMaxWidth(0.8f)) } }
            if (kind != null) Column(Modifier.bringIntoViewRequester(asks[1]), Arrangement.spacedBy(10.dp)) {
                Head(stringResource(if (dokan) R.string.how_hold else R.string.how_got))
                Grid(How.of(kind!!), if (large) 1 else if (dokan) 2 else 3) { h, m -> Tile(stringResource(howNames.getValue(h)), h == how, m, { how = h }) { Pic(howPics[h], 54.dp) } }
            }
            if (how != null) {
                Column(Modifier.bringIntoViewRequester(asks[2]), Arrangement.spacedBy(10.dp)) { Head(stringResource(R.string.which_area)); Choices(Area.ALL, area, { stringResource(areaNames.getValue(it)) }) { area = it } }
                Head(stringResource(R.string.name_it)); Field(name, { name = it.take(60) }, stringResource(R.string.name_label), hint = stringResource(R.string.name_hint, suggested))
            }
            if (low) button()
        }
        if (!low) Column(Modifier.widthIn(max = 640.dp).align(Alignment.CenterHorizontally).padding(16.dp, 6.dp, 16.dp, 12.dp)) { button() }
    }
}

@Composable
fun paperName(vm: AppViewModel, slot: String, rows: List<Paper>, item: Item?): String { val say = rememberSay()
    return rows.firstOrNull()?.name?.ifBlank { null } ?: item?.let { vm.content.itemName(it, say.lang) } ?: vm.content.termOf(slot)?.name?.say(say.lang) ?: vm.content[rows.firstOrNull()?.term]?.name?.say(say.lang) ?: stringResource(R.string.other_paper) }

@Composable
fun PropertyScreen(vm: AppViewModel, id: String) {
    val d by vm.data.collectAsStateWithLifecycle(); val prefs by vm.prefs.collectAsStateWithLifecycle(); val say = rememberSay()
    val p = d.properties.firstOrNull { it.id == id } ?: return Gone(vm, Go.property(id))
    val w = remember(p) { vm.content.wanted(p.kind, p.how, p.area) }; val (done, all) = d.count(p, w)
    var remove by remember { mutableStateOf(false) }; var own by remember { mutableStateOf(false) }
    val missing = w.needed.filter { d.state(id, it.key) !in listOf(State.HAVE, State.NA) }.map { vm.content.itemName(it, say.lang) }
    val status = statusText(done, all, w)
    if (remove) Confirm(stringResource(R.string.delete_property), stringResource(R.string.delete_property_text, p.name), stringResource(R.string.delete), { remove = false }) { vm.deleteProperty(id) }
    if (own) NameDialog(stringResource(R.string.add_paper), stringResource(R.string.paper_name), "", { own = false }) { vm.addOwnPaper(id, it) }
    val scroll = rememberScrollState()
    Box(Modifier.semantics { paneTitle = p.name }.fillMaxSize()) { Column(Modifier.fillMaxSize().background(Ink.paper).verticalScroll(scroll)) {
        Box(Modifier.fillMaxWidth().background(Ink.kind(p.kind))) {
            World(p.kind, Modifier.statusBarsPadding().padding(top = 36.dp, bottom = 14.dp).height(180.dp).align(Alignment.TopCenter))
            Row(Modifier.fillMaxWidth().statusBarsPadding().sides().padding(16.dp, 10.dp), Arrangement.SpaceBetween) {
                Round(R.drawable.ic_back, stringResource(R.string.back), onClick = vm::back)
                Listen(vm, "property", p.name + "। " + status + "। " + if (missing.isEmpty()) "" else stringResource(R.string.missing_are) + " " + missing.joinToString(", "))
            }
        }
        Column(Modifier.offset(y = (-22).dp).fillMaxWidth().clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)).background(Ink.paper).navigationBarsPadding().sides().padding(16.dp).wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = 640.dp).fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(p.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium); Quiet(listOf(stringResource(kindNames.getValue(p.kind)), stringResource(howNames[p.how] ?: R.string.how_unknown)).joinToString(" · ") + if (p.amount.isNotBlank()) " · " + p.amount + " " + stringResource(unitNames[p.unit] ?: R.string.unit_other) else "") }
                if (all > 0) Text(say.number(done) + "/" + say.number(all), Modifier.clip(RoundedCornerShape(18.dp)).background(Ink.text).padding(14.dp, 5.dp).clearAndSetSemantics { contentDescription = status }, Color.White, style = MaterialTheme.typography.titleMedium)
            }
            if (!w.covered) Notice(stringResource(R.string.not_covered), icon = R.drawable.ic_warning)
            if (w.weak) Notice(stringResource(R.string.weak_list))
            if (vm.photoHint == id && prefs.easy) Notice(stringResource(R.string.photo_hint), Ink.soft("blue"), R.drawable.ic_camera)
            if (w.needed.isNotEmpty()) Head(stringResource(R.string.needed), Modifier.padding(bottom = 2.dp))
            w.needed.forEach { PaperCard(vm, d, id, it) }
            w.notes.forEach { Notice(it.say(say.lang), Ink.soft) }
            if (w.good.isNotEmpty()) { Head(stringResource(R.string.good_to_have), detail = stringResource(R.string.good_text)) }
            Grid(w.good, if (bigText()) 1 else 3) { i, m -> val have = d.state(id, i.key) == State.HAVE
                Column(m.clip(RoundedCornerShape(18.dp)).background(if (have) Ink.soft(vm.content[i.term]?.colour) else Ink.card).clickable(role = Role.Button) { vm.open(Go.paper(id, i.key)) }.padding(6.dp, 8.dp), Arrangement.Top, Alignment.CenterHorizontally) {
                    Box { Pic(vm.content[i.term]?.pic, 50.dp); if (have) Box(Modifier.align(Alignment.BottomEnd).offset(8.dp)) { Mark(true, 22.dp) } }
                    Text(vm.content.itemName(i, say.lang) , style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
                    if (have) Text(stringResource(R.string.state_have), style = MaterialTheme.typography.labelSmall, color = Ink.dark)
                } }
            // Papers kept under an earlier answer to "how did you get it" stay in sight.
            val keys = w.all.map { it.key }.toSet()
            val earlier = d.papers.filter { it.propertyId == id && !it.slot.startsWith("x-") && it.slot !in keys }.map { it.slot }.distinct().map { it to d.rows(id, it) }.filter { (_, r) -> r.first().state == State.HAVE || d.files(r).isNotEmpty() }
            if (earlier.isNotEmpty()) { Head(stringResource(R.string.kept_papers), detail = stringResource(R.string.kept_text)) }
            earlier.forEach { (slot, r) -> val t = vm.content.termOf(r.first().term ?: slot); Card(paperName(vm, slot, r, null), subtitle(d, r), t?.pic, (t?.colour ?: "yellow").takeIf { r.first().state == State.HAVE }) { vm.open(Go.paper(id, slot)) } }
            val mine = d.own(id)
            if (mine.isNotEmpty()) Head(stringResource(R.string.own_papers))
            mine.forEach { x -> Card(x.name.ifBlank { stringResource(R.string.other_paper) }, subtitle(d, listOf(x)), "sign", "yellow".takeIf { x.state == State.HAVE }) { vm.open(Go.paper(id, x.slot)) } }
            SoftButton(stringResource(R.string.add_paper), Modifier.fillMaxWidth(), R.drawable.ic_plus) { own = true }
            Spacer(Modifier.height(6.dp))
            Link(R.drawable.ic_time, stringResource(R.string.story), stringResource(R.string.story_text)) { vm.open(Go.story(id)) }
            val next = d.reminders.filter { it.propertyId == id && !it.done && it.remind }.map { it.upcoming(vm.today, prefs.offsets) }.minByOrNull { it.due }
            Link(R.drawable.ic_bell, stringResource(R.string.tab_reminders), next?.let { it.title + " · " + say.date(it.due) } ?: stringResource(R.string.no_reminders)) { if (next != null) vm.open(Go.reminder(next.id)) else vm.open(Go.newReminder(id)) }
            if (next != null) SoftButton(stringResource(R.string.new_reminder), Modifier.fillMaxWidth(), R.drawable.ic_plus) { vm.open(Go.newReminder(id)) }
            Link(R.drawable.ic_share, stringResource(R.string.share_property), stringResource(R.string.share_property_text)) { vm.open(Go.share(id)) }
            Link(R.drawable.ic_edit, stringResource(R.string.edit_property), stringResource(R.string.edit_property_text)) { vm.open(Go.edit(id)) }
            TextButton({ remove = true }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Ic(R.drawable.ic_trash, Ink.redText); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.delete_property), color = Ink.redText, style = MaterialTheme.typography.labelLarge) }
            Quiet(stringResource(R.string.advice))
        }
    }; StatusShade(scroll) }
}

@Composable
private fun subtitle(d: Snapshot, rows: List<Paper>): String { val say = rememberSay(); val files = d.files(rows).size; val o = rows.firstOrNull()?.original.orEmpty()
    return listOfNotNull(o.ifBlank { null }, if (files > 0) stringResource(R.string.n_photos, say.number(files)) else null).let { l -> val s = rows.firstOrNull()?.state ?: State.NONE; if (s == State.HAVE && l.isNotEmpty()) l else listOf(stringResource(stateNames.getValue(s))) + l }.joinToString(" · ") }

@Composable
private fun PaperCard(vm: AppViewModel, d: Snapshot, property: String, i: Item) {
    val say = rememberSay(); val rows = d.rows(property, i.key); val t = vm.content[i.term]; val name = vm.content.itemName(i, say.lang)
    val open = { vm.open(Go.paper(property, i.key)) }
    when (rows.firstOrNull()?.state ?: State.NONE) {
        State.HAVE -> Card(name, subtitle(d, rows), t?.pic, t?.colour, open)
        State.NA -> Card(name, stringResource(R.string.state_na), t?.pic, null, open)
        else -> {
            val unsure = rows.firstOrNull()?.state == State.UNSURE; val cam = rememberCamera(vm, property, i.key, i.term)
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White).dashed(if (unsure) Color(0xFF8A6A00) else Ink.red, 20.dp).clickable(role = Role.Button, onClick = open).padding(10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Pic(t?.pic, 60.dp, 0.85f)
                Column(Modifier.weight(1f)) { Text(name, style = MaterialTheme.typography.titleLarge); Text(stringResource(if (unsure) R.string.unsure_long else R.string.missing_long), color = if (unsure) Color(0xFF6B5200) else Ink.redText, style = MaterialTheme.typography.labelMedium) }
                Round(R.drawable.ic_camera, stringResource(R.string.photo_of, name), Ink.dark, Color.White, 54.dp, cam)
            }
        }
    }
}

@Composable
private fun Card(name: String, sub: String, pic: String?, colour: String?, onClick: () -> Unit) {
    // A paper that has just arrived slides into its place.
    val slide = remember { Animatable(if (colour == null) 0f else 1f) }; val moving = rememberMoving()
    LaunchedEffect(Unit) { if (moving) slide.animateTo(0f, spring(0.7f, 320f)) else slide.snapTo(0f) }
    Row(Modifier.graphicsLayer { translationX = slide.value * 60.dp.toPx() }.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(if (colour == null) Color(0xFFE6EBE8) else Ink.soft(colour)).clickable(role = Role.Button, onClick = onClick).padding(10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Pic(pic, 60.dp, if (colour == null) 0.5f else 1f)
        Column(Modifier.weight(1f)) { Text(name, style = MaterialTheme.typography.titleLarge); Text(sub, style = MaterialTheme.typography.bodySmall) }
        if (colour != null) Box(Modifier.size(38.dp).clip(CircleShape).background(Color.White), Alignment.Center) { stringResource(R.string.state_have).let { have -> Ic(R.drawable.ic_check, Ink.green, 28.dp, have.takeIf { it != sub }) } }
    }
}

@Composable
fun NameDialog(title: String, label: String, start: String, onClose: () -> Unit, onDone: (String) -> Unit) {
    var t by rememberSaveable { mutableStateOf(start) }
    AlertDialog(onClose, modifier = Modifier.imePadding(), properties = Typing, title = { Text(title, style = MaterialTheme.typography.titleLarge) }, text = { Field(t, { t = it.take(80) }, label) },
        confirmButton = { TextButton({ onClose(); onDone(t.trim()) }, enabled = t.isNotBlank()) { Text(stringResource(R.string.ok)) } }, dismissButton = { TextButton(onClose) { Text(stringResource(R.string.cancel)) } })
}

@Composable
fun AreaFact(amount: String, unit: String, sizes: Map<String, String>) {
    val say = rememberSay(); if (amount.isBlank()) return
    val r = LandUnit.toShotok(amount, unit, sizes)
    val text = when {
        r == null && unit in LandUnit.LOCAL -> stringResource(R.string.size_unknown)
        r == null -> return
        unit == "shotok" -> return
        r.local -> stringResource(R.string.size_local, say.plain(r.shotok), say.plain(r.perUnit), stringResource(unitNames.getValue(unit)))
        unit in LandUnit.LOCAL -> stringResource(R.string.size_standard, say.plain(r.shotok), say.plain(r.perUnit), stringResource(unitNames.getValue(unit)))
        else -> stringResource(R.string.size_fixed, say.plain(r.shotok))
    }
    Notice(text, Ink.soft, R.drawable.ic_info)
}

@Composable
fun EditPropertyScreen(vm: AppViewModel, id: String) {
    val d by vm.data.collectAsStateWithLifecycle(); val prefs by vm.prefs.collectAsStateWithLifecycle()
    val p = d.properties.firstOrNull { it.id == id } ?: return Gone(vm, Go.edit(id))
    var name by rememberSaveable { mutableStateOf(p.name) }; var how by rememberSaveable { mutableStateOf(p.how) }; var area by rememberSaveable { mutableStateOf(p.area) }
    var amount by rememberSaveable { mutableStateOf(p.amount) }; var unit by rememberSaveable { mutableStateOf(p.unit) }; var notes by rememberSaveable { mutableStateOf(p.notes) }
    val leave = rememberLeave(vm, name != p.name || how != p.how || area != p.area || amount != p.amount || unit != p.unit || notes != p.notes)
    Page(vm, stringResource(R.string.edit_property), onBack = leave, bottom = { MainButton(stringResource(R.string.save)) { if (name.isBlank()) vm.message = R.string.need_name else vm.saveProperty(p.copy(name = name.trim(), how = how, area = area, amount = amount.trim(), unit = unit, notes = notes.trim())) { vm.backFrom(Go.edit(id)) } } }) {
        Field(name, { name = it.take(60) }, stringResource(R.string.name_label))
        Head(stringResource(R.string.amount_title), detail = stringResource(R.string.amount_text))
        Field(amount, { amount = it.take(60) }, stringResource(R.string.amount_label))
        Choices(LandUnit.ALL, unit, { stringResource(unitNames.getValue(it)) }) { unit = it }
        AreaFact(amount, unit, prefs.sizes)
        if (unit in LandUnit.LOCAL) SoftButton(stringResource(R.string.set_sizes), Modifier.fillMaxWidth(), R.drawable.ic_edit) { vm.open(Go.SIZES) }
        Head(stringResource(if (p.kind == Kind.DOKAN) R.string.how_hold else R.string.how_got))
        Choices(How.of(p.kind), how, { stringResource(howNames.getValue(it)) }) { how = it }
        Quiet(stringResource(R.string.how_change))
        Head(stringResource(R.string.which_area)); Choices(Area.ALL, area, { stringResource(areaNames.getValue(it)) }) { area = it }
        Field(notes, { notes = it.take(2000) }, stringResource(R.string.notes), lines = 3)
    }
}

@Composable
fun StoryScreen(vm: AppViewModel, id: String) {
    val d by vm.data.collectAsStateWithLifecycle(); if (d.properties.none { it.id == id }) return Gone(vm, Go.story(id))
    val steps = d.steps.filter { it.propertyId == id }; var editId by rememberSaveable { mutableStateOf<String?>(null) }; val say = rememberSay()
    editId?.let { e -> key(e) { val old = steps.firstOrNull { it.id == e }
        StepDialog(old ?: Step(id = e, propertyId = id, position = (steps.maxOfOrNull { it.position } ?: -1) + 1, person = "", how = "unknown"), old != null, { editId = null }, vm::saveStep, vm::deleteStep) } }
    var said by remember { mutableStateOf("") }; val placed = stringResource(R.string.moved_to)
    fun move(s: Step, i: Int, by: Int) { vm.moveStep(s, by); said = String.format(placed, s.person, say.number(i + 1 + by)) }
    val hows = steps.map { if (it.how == "unknown") "" else stringResource(howNames[it.how] ?: R.string.how_unknown) }
    Page(vm, stringResource(R.string.story), steps.mapIndexed { i, s -> listOf(s.person, hows[i], s.year).filter { it.isNotBlank() }.joinToString(", ") }.joinToString("। ").ifEmpty { stringResource(R.string.story_empty) },
        bottom = { MainButton(stringResource(R.string.story_add), icon = R.drawable.ic_plus) { editId = newId() } }) {
        Text(stringResource(if (steps.isEmpty()) R.string.story_empty else R.string.story_text), style = MaterialTheme.typography.bodyLarge)
        Spoken(said)
        steps.forEachIndexed { i, s ->
            // One line joins the people.
            Row(Modifier.drawBehind { val x = 20.dp.toPx(); drawLine(Ink.dark, androidx.compose.ui.geometry.Offset(x, if (i == 0) size.height / 2 else 0f), androidx.compose.ui.geometry.Offset(x, if (i < steps.lastIndex) size.height + 12.dp.toPx() else size.height / 2), 4.dp.toPx()) }, verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(Ink.dark), Alignment.Center) { Text(say.number(i + 1), color = Color.White, style = MaterialTheme.typography.titleSmall) }
                Spacer(Modifier.width(10.dp))
                Panel(Modifier.weight(1f), onClick = { editId = s.id }) { Row(verticalAlignment = Alignment.CenterVertically) { Pic(howPics[s.how] ?: "family", 48.dp); Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f)) {
                    Text(s.person, style = MaterialTheme.typography.titleMedium); Quiet(listOf(hows[i], s.year).filter { it.isNotBlank() }.joinToString(" · ")); if (s.notes.isNotBlank()) Quiet(s.notes) }
                    Column { if (i > 0) IconButton({ move(s, i, -1) }) { Ic(R.drawable.ic_up, label = s.person + ": " + stringResource(R.string.move_up)) }; if (i < steps.lastIndex) IconButton({ move(s, i, 1) }) { Ic(R.drawable.ic_down, label = s.person + ": " + stringResource(R.string.move_down)) } } } }
            }
        }
    }
}

@Composable
private fun StepDialog(s: Step, old: Boolean, onClose: () -> Unit, onSave: (Step) -> Unit, onDelete: (String) -> Unit) {
    var person by rememberSaveable(s.id) { mutableStateOf(s.person) }; var how by rememberSaveable(s.id) { mutableStateOf(s.how) }; var year by rememberSaveable(s.id) { mutableStateOf(s.year) }; var notes by rememberSaveable(s.id) { mutableStateOf(s.notes) }
    AlertDialog(onClose, modifier = Modifier.imePadding(), properties = Typing, title = { Text(stringResource(R.string.story_step), style = MaterialTheme.typography.titleLarge) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) {
            Field(person, { person = it.take(80) }, stringResource(R.string.story_person)); Text(stringResource(R.string.story_how), style = MaterialTheme.typography.titleSmall)
            Choices(How.GOT, how, { stringResource(howNames.getValue(it)) }) { how = it }
            Field(year, { year = it.take(20) }, stringResource(R.string.f_year)); Field(notes, { notes = it.take(300) }, stringResource(R.string.story_paper), lines = 2)
            if (old) TextButton({ onClose(); onDelete(s.id) }) { Text(stringResource(R.string.delete), color = Ink.redText) }
        } },
        confirmButton = { TextButton({ onClose(); onSave(s.copy(person = person.trim(), how = how, year = year.trim(), notes = notes.trim())) }, enabled = person.isNotBlank()) { Text(stringResource(R.string.save)) } }, dismissButton = { TextButton(onClose) { Text(stringResource(R.string.cancel)) } })
}
