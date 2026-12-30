package io.github.iammhador.jomirkagoj.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import io.github.iammhador.jomirkagoj.R
import java.time.LocalDate

@Composable
fun LearnScreen(vm: AppViewModel) {
    var q by rememberSaveable { mutableStateOf("") }; val say = rememberSay(); val found = remember(q) { vm.content.terms.filter { it.matches(q) } }
    val title = stringResource(R.string.learn_title); val intro = stringResource(R.string.learn_text)
    val full: LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }
    val pane = stringResource(R.string.tab_papers)
    LazyVerticalGrid(if (bigText()) GridCells.Fixed(1) else GridCells.Adaptive(150.dp), Modifier.semantics { paneTitle = pane }.fillMaxSize().background(Ink.paper).statusBarsPadding().sides().imePadding(),
        contentPadding = PaddingValues(16.dp, 14.dp, 16.dp, 130.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item("top", full) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) { Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.headlineLarge); Listen(vm, "learn", "$title। $intro") }
                Quiet(intro)
                OutlinedTextField(q, { q = it.take(60) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.search)) }, singleLine = true, shape = RoundedCornerShape(22.dp), textStyle = MaterialTheme.typography.bodyLarge,
                    leadingIcon = { Ic(R.drawable.ic_search, Ink.quiet) }, trailingIcon = if (q.isEmpty()) null else ({ IconButton({ q = "" }) { Ic(R.drawable.ic_close, label = stringResource(R.string.clear)) } }),
                    colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Ink.card, unfocusedContainerColor = Ink.card))
            }
        }
        // The four papers that nearly every family needs come first. A search shows everything together.
        val first = if (q.isBlank()) COMMON.mapNotNull { vm.content[it] } else emptyList()
        if (first.isNotEmpty()) { item("h1", full) { Head(stringResource(R.string.common_papers)) }; items(first, { it.id }) { TermTile(vm, it) }; item("h2", full) { Head(stringResource(R.string.all_papers)) } }
        items(found.filter { it !in first }, { it.id }) { TermTile(vm, it) }
        if (found.isEmpty()) item("none", full) { Text(stringResource(R.string.nothing_found), Modifier.padding(20.dp), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center) }
    }
}

private val COMMON = listOf("deed", "khatian", "namjari", "dakhila")

@Composable
private fun TermTile(vm: AppViewModel, t: io.github.iammhador.jomirkagoj.domain.Term) { val say = rememberSay()
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Ink.soft(t.colour)).clickable { vm.open(Go.term(t.id)) }.heightIn(min = 204.dp).padding(12.dp), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
                Pic(t.pic, 84.dp); Text(t.name.say(say.lang).replace(" (", "\n("), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center); Text(t.see.say(say.lang), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
            }
}

@Composable
fun TermScreen(vm: AppViewModel, id: String) {
    val t = vm.content[id] ?: return Gone(vm, Go.term(id)); val say = rememberSay(); val c = LocalContext.current; val deep = Ink.deep(t.colour)
    fun s(x: io.github.iammhador.jomirkagoj.domain.Txt?) = x?.say(say.lang)
    val rows = listOf(R.string.t_where to s(t.where), R.string.t_fee to s(t.fee), R.string.t_lost to s(t.lost)).mapNotNull { (k, v) -> v?.let { Triple(k, stringResource(k), it) } }
    val notShow = stringResource(R.string.t_notshow); val name = t.name.say(say.lang)
    DarkBars()
    val scroll = rememberScrollState()
    Box(Modifier.semantics { paneTitle = t.name.say(say.lang) }.fillMaxSize()) { Column(Modifier.fillMaxSize().background(Ink.paper).verticalScroll(scroll)) {
        Column(Modifier.fillMaxWidth().background(deep).statusBarsPadding().padding(16.dp, 10.dp, 16.dp, 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Round(R.drawable.ic_back, stringResource(R.string.back), onClick = vm::back)
                Listen(vm, "term-" + t.id, listOfNotNull(name, s(t.what), s(t.notShow)?.let { "$notShow: $it" }, s(t.note)).plus(rows.map { it.second + ": " + it.third }).joinToString("। ") { it.trimEnd('।', '.', ' ') }, Color.White, Ink.text) }
            Box(Modifier.size(150.dp).clip(CircleShape).background(Color(0x2EFFFFFF)), Alignment.Center) { Pic(t.pic, 116.dp) }
            Text(name.replace(" (", "\n("), Modifier.padding(top = 6.dp).semantics { heading() }, Color.White, style = MaterialTheme.typography.displaySmall, textAlign = TextAlign.Center)
            Text(t.see.say(say.lang), color = Color.White, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        }
        Column(Modifier.offset(y = (-22).dp).fillMaxWidth().clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)).background(Ink.paper).navigationBarsPadding().sides().padding(18.dp, 20.dp).wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = 640.dp).fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
            Text(t.what.say(say.lang), style = MaterialTheme.typography.bodyLarge.copy(fontSize = 19.sp, lineHeight = 30.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold))
            s(t.notShow)?.let { Notice("$notShow: $it", Ink.soft("red"), R.drawable.ic_warning) }
            s(t.note)?.let { Notice(it) }
            if (rows.isNotEmpty()) Panel { rows.forEachIndexed { i, (k, label, v) ->
                if (i > 0) HorizontalDivider(Modifier.padding(vertical = 10.dp), color = Ink.line)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { Ic(when (k) { R.string.t_where -> R.drawable.ic_place; R.string.t_fee -> R.drawable.ic_file; else -> R.drawable.ic_search }, deep, 26.dp); Column(Modifier.weight(1f)) { Quiet(label); Text(v, style = MaterialTheme.typography.bodyLarge) } }
            } }
            if (t.grade == "C") Notice(stringResource(R.string.please_confirm), icon = R.drawable.ic_warning)
            Panel(colour = Ink.soft) {
                Text(stringResource(R.string.t_sources), style = MaterialTheme.typography.titleSmall)
                Quiet(stringResource(R.string.t_checked, date(t.checked, say)))
                if (!t.reviewed) Text(stringResource(R.string.draft), color = Ink.redText, style = MaterialTheme.typography.labelMedium)
                t.sources.forEach { x -> Text(x.name, Modifier.fillMaxWidth().clickable(role = Role.Button) { if (!c.web(x.url)) vm.message = R.string.no_app }.heightIn(min = 48.dp).wrapContentHeight(), color = Ink.blue, style = MaterialTheme.typography.bodyMedium, textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline) }
            }
            Quiet(stringResource(R.string.advice))
        }
    }; StatusShade(scroll, deep) }
}
fun date(iso: String, say: io.github.iammhador.jomirkagoj.domain.Say) = try { say.date(LocalDate.parse(iso)) } catch (e: java.time.format.DateTimeParseException) { iso }
