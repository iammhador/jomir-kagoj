package io.github.iammhador.jomirkagoj.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import io.github.iammhador.jomirkagoj.R
import java.time.*

@Composable fun Ic(id: Int, tint: Color = LocalContentColor.current, size: Dp = 24.dp, label: String? = null) = Icon(painterResource(id), label, Modifier.size(size), tint)
@Composable fun Pic(id: String?, size: Dp, alpha: Float = 1f, label: String? = null, modifier: Modifier = Modifier) = Image(painterResource(picture(id)), label, modifier.size(size), alpha = alpha)
/** Pictures in buttons grow with the text, up to a point. */
@Composable fun Dp.withText() = this * LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
/** A phone on its side: every bit of height counts, so nothing is pinned there. */
@Composable fun lowScreen() = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 480
/** The same trouble with very large text on a small phone: fixed buttons would leave no room to read. */
@Composable fun crowded() = lowScreen() || androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp / LocalDensity.current.fontScale < 400
/** Keeps content away from side buttons and the camera hole when the phone is on its side. */
@Composable fun Modifier.sides() = windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
/** Large text settings leave less room beside a picture, so side-by-side layouts turn into columns. */
@Composable fun bigText() = LocalDensity.current.fontScale >= 1.5f

@Composable
fun MainButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, icon: Int? = null, colour: Color = Ink.dark, on: Color = Color.White, onClick: () -> Unit) =
    Button(onClick, modifier.fillMaxWidth().heightIn(min = 58.dp), enabled, shape = RoundedCornerShape(29.dp), colors = ButtonDefaults.buttonColors(colour, on, Color(0xFFD5DED9), Ink.quiet)) {
        if (icon != null) { Ic(icon, size = 24.dp.withText()); Spacer(Modifier.width(10.dp)) }
        Text(text, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
    }

@Composable
fun SoftButton(text: String, modifier: Modifier = Modifier, icon: Int? = null, colour: Color = Ink.button, on: Color = Ink.text, onClick: () -> Unit) =
    Surface(onClick, modifier.semantics { role = Role.Button }.heightIn(min = 54.dp), shape = RoundedCornerShape(22.dp), color = colour, contentColor = on, border = if (colour == Ink.button) BorderStroke(1.dp, Ink.buttonEdge) else null) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), Arrangement.Center, Alignment.CenterVertically) {
            if (icon != null) { Ic(icon, size = 24.dp.withText()); Spacer(Modifier.width(8.dp)) }
            Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
        }
    }

@Composable
fun Panel(modifier: Modifier = Modifier, colour: Color = Ink.card, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(colour).then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).padding(16.dp), content = content)

@Composable fun Head(text: String, modifier: Modifier = Modifier, detail: String? = null) = Column(modifier.padding(top = 14.dp)) { Text(text, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge); if (detail != null) Quiet(detail) }
@Composable fun Quiet(text: String, modifier: Modifier = Modifier, colour: Color = Ink.quiet) = Text(text, modifier, colour, style = MaterialTheme.typography.bodyMedium)

@Composable
fun Round(icon: Int, label: String, colour: Color = Ink.card, on: Color = Ink.text, size: Dp = 48.dp, onClick: () -> Unit) =
    Surface(onClick, Modifier.semantics { role = Role.Button }.size(size), shape = CircleShape, color = colour, contentColor = on) { Box(contentAlignment = Alignment.Center) { Ic(icon, label = label, size = size / 2) } }

@Composable
fun Listen(vm: AppViewModel, key: String, text: String, colour: Color = Ink.dark, on: Color = Color.White) {
    val say = rememberSay(); val busy = vm.voice.speaking == key
    Surface({ vm.voice.toggle(key, text, say.lang) }, Modifier.semantics { role = Role.Button }.heightIn(min = 48.dp), shape = RoundedCornerShape(24.dp), color = colour, contentColor = on) {
        Row(Modifier.padding(16.dp, 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Ic(if (busy) R.drawable.ic_stop else R.drawable.ic_sound); Text(stringResource(if (busy) R.string.stop else R.string.listen), style = MaterialTheme.typography.labelLarge, maxLines = 1) }
    }
}

@Composable
fun NoVoice(vm: AppViewModel) {
    if (!vm.voice.missing) return
    val c = LocalContext.current
    AlertDialog({ vm.voice.missing = false }, title = { Text(stringResource(R.string.no_voice_title), style = MaterialTheme.typography.titleLarge) }, text = { Text(stringResource(R.string.no_voice_text)) },
        confirmButton = { TextButton({ vm.voice.missing = false; c.go(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)) || c.go(Intent("com.android.settings.TTS_SETTINGS")) }) { Text(stringResource(R.string.no_voice_get)) } },
        dismissButton = { TextButton({ vm.voice.missing = false }) { Text(stringResource(R.string.close)) } })
}

/** Keeps the clock readable while the page moves under it. */
@Composable
fun BoxScope.StatusShade(scroll: ScrollState, colour: Color = Ink.paper) { val on by remember { derivedStateOf { scroll.value > 40 } }; if (on) Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(colour)) }

/** The saved data was damaged. Nothing old is removed until the person decides. */
@Composable
fun Damaged(vm: AppViewModel) = Panel(colour = Ink.soft("red")) {
    var sure by remember { mutableStateOf(false) }
    if (sure) Confirm(stringResource(R.string.start_again), stringResource(R.string.start_again_text), stringResource(R.string.start_again), { sure = false }) { vm.settings { it.copy(dataDamaged = false) } }
    Text(stringResource(R.string.data_damaged), style = MaterialTheme.typography.titleMedium); Text(stringResource(R.string.data_damaged_detail))
    MainButton(stringResource(R.string.restore), Modifier.padding(top = 10.dp)) { vm.restore = RestoreState.Idle; vm.open(Go.RESTORE) }
    TextButton({ sure = true }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.start_again)) }
}

/** Told to a screen reader when it changes, and not visible. */
@Composable fun Spoken(text: String) = Box(Modifier.size(1.dp).semantics { contentDescription = text; liveRegion = LiveRegionMode.Polite })

/** False when the phone has no app for it. */
fun Context.go(i: Intent): Boolean = try { startActivity(i); true } catch (e: ActivityNotFoundException) { false } catch (e: SecurityException) { false }
fun Context.web(url: String): Boolean = go(Intent(Intent.ACTION_VIEW, Uri.parse(url)))

/** A screen with a back button, a title and room for one more button. */
@Composable
fun Page(vm: AppViewModel, title: String, listen: String? = null, colour: Color = Ink.paper, bottom: (@Composable ColumnScope.() -> Unit)? = null, onBack: () -> Unit = vm::back, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.semantics { paneTitle = title }.fillMaxSize().background(colour).windowInsetsPadding(WindowInsets.safeDrawing)) {
        val low = crowded(); val wide = Modifier.widthIn(max = 640.dp).align(Alignment.CenterHorizontally)
        Row(wide.fillMaxWidth().padding(16.dp, if (low) 4.dp else 10.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Round(R.drawable.ic_back, stringResource(R.string.back), onClick = onBack)
            if (listen != null) Listen(vm, "page:" + vm.stack.last().substringBefore('/'), "$title। $listen")
        }
        Column(wide.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp, 4.dp, 16.dp, 28.dp), Arrangement.spacedBy(12.dp)) {
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLarge)
            content()
            if (bottom != null && low) Column(Modifier.padding(top = 8.dp), Arrangement.spacedBy(8.dp), content = bottom)
        }
        if (bottom != null && !low) Column(wide.fillMaxWidth().padding(16.dp, 8.dp, 16.dp, 12.dp), Arrangement.spacedBy(8.dp), content = bottom)
    }
}

@Composable
fun Choice(text: String, chosen: Boolean, modifier: Modifier = Modifier, pic: String? = null, role: Role = Role.RadioButton, onClick: () -> Unit) =
    Row(modifier.clip(RoundedCornerShape(20.dp)).background(if (chosen) Ink.dark else Ink.card).border(2.dp, if (chosen) Ink.dark else Ink.edge, RoundedCornerShape(20.dp))
        .selectable(chosen, role = role, onClick = onClick).heightIn(min = 52.dp).padding(14.dp, 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        val on = if (chosen) Color.White else Ink.text
        if (chosen) Ic(R.drawable.ic_check, on, 22.dp)
        if (pic != null) Pic(pic, 32.dp)
        Text(text, color = on, style = MaterialTheme.typography.labelLarge)
    }

private fun Modifier.selectable(on: Boolean, role: Role, onClick: () -> Unit) = this.then(Modifier.semantics { selected = on }).clickable(role = role, onClick = onClick)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> Choices(items: List<T>, chosen: T?, label: @Composable (T) -> String, onPick: (T) -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { items.forEach { Choice(label(it), it == chosen) { onPick(it) } } }

@Composable
fun Toggle(text: String, on: Boolean, detail: String? = null, onChange: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(role = Role.Switch) { onChange(!on) }.semantics { toggleableState = if (on) androidx.compose.ui.state.ToggleableState.On else androidx.compose.ui.state.ToggleableState.Off }
        .heightIn(min = 56.dp).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(text, style = MaterialTheme.typography.titleSmall); if (detail != null) Quiet(detail) }
        Spacer(Modifier.width(12.dp)); Switch(on, null)
    }

@Composable
fun Field(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, number: Boolean = false, error: Boolean = false, lines: Int = 1, password: Boolean = false, hint: String? = null) =
    OutlinedTextField(value, onChange, modifier.fillMaxWidth(), label = { Text(label) }, isError = error, singleLine = lines == 1, minLines = lines, shape = RoundedCornerShape(18.dp), textStyle = MaterialTheme.typography.bodyLarge,
        supportingText = hint?.let { { Text(it, style = MaterialTheme.typography.bodySmall) } },
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(capitalization = if (password) KeyboardCapitalization.None else KeyboardCapitalization.Sentences, autoCorrectEnabled = !password,
            keyboardType = if (password) KeyboardType.Password else if (number) KeyboardType.Decimal else KeyboardType.Text),
        colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Ink.card, unfocusedContainerColor = Ink.card, errorContainerColor = Ink.card))

/** For a window with a text box. Together with imePadding it stays above the keyboard. */
val Typing = androidx.compose.ui.window.DialogProperties(decorFitsSystemWindows = false, dismissOnClickOutside = false)

/** Asks before typed text is thrown away, for both back buttons. */
@Composable
fun rememberLeave(vm: AppViewModel, changed: Boolean): () -> Unit {
    var ask by remember { mutableStateOf(false) }
    if (ask) Confirm(stringResource(R.string.leave_title), stringResource(R.string.leave_text), stringResource(R.string.leave_yes), { ask = false }) { vm.back() }
    androidx.activity.compose.BackHandler(changed && !vm.busy) { ask = true }
    return { if (changed) ask = true else vm.back() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateDialog(start: LocalDate?, onClose: () -> Unit, onPick: (LocalDate) -> Unit) {
    // Nothing is chosen in advance, so today is never saved by accident.
    val s = rememberDatePickerState(initialSelectedDateMillis = start?.let { it.toEpochDay() * 86_400_000L }, initialDisplayedMonthMillis = (start ?: LocalDate.now()).toEpochDay() * 86_400_000L, yearRange = 1880..2100)
    DatePickerDialog(onClose, confirmButton = { TextButton({ s.selectedDateMillis?.let { onPick(LocalDate.ofEpochDay(Math.floorDiv(it, 86_400_000L))) }; onClose() }, enabled = s.selectedDateMillis != null) { Text(stringResource(R.string.ok)) } },
        dismissButton = { TextButton(onClose) { Text(stringResource(R.string.cancel)) } }) { Column(Modifier.verticalScroll(rememberScrollState())) { DatePicker(s) } }
}

@Composable
fun DateRow(label: String, date: LocalDate?, onClear: (() -> Unit)? = null, modifier: Modifier = Modifier, onPick: (LocalDate) -> Unit) {
    var open by remember { mutableStateOf(false) }; val say = rememberSay()
    if (open) DateDialog(date, { open = false }, onPick)
    Surface({ open = true }, modifier.padding(top = 8.dp).semantics { role = Role.Button }.fillMaxWidth().heightIn(min = 64.dp), shape = RoundedCornerShape(18.dp), color = Ink.card, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
        Row(Modifier.padding(16.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Quiet(label); Text(date?.let(say::date) ?: stringResource(R.string.choose_date), style = MaterialTheme.typography.bodyLarge) }
            if (date != null && onClear != null) IconButton(onClear) { Ic(R.drawable.ic_close, label = stringResource(R.string.clear)) } else Ic(R.drawable.ic_calendar, Ink.quiet)
        }
    }
}

@Composable
fun Confirm(title: String, text: String, yes: String, onClose: () -> Unit, danger: Boolean = true, onYes: () -> Unit) = AlertDialog(onClose,
    confirmButton = { TextButton({ onClose(); onYes() }) { Text(yes, color = if (danger) Ink.red else Ink.dark) } }, dismissButton = { TextButton(onClose) { Text(stringResource(R.string.cancel)) } },
    title = { Text(title, style = MaterialTheme.typography.titleLarge) }, text = { Text(text, Modifier.verticalScroll(rememberScrollState())) })

fun Modifier.dashed(colour: Color, radius: Dp) = drawBehind {
    val w = 3.dp.toPx()
    drawRoundRect(colour, androidx.compose.ui.geometry.Offset(w / 2, w / 2), androidx.compose.ui.geometry.Size(size.width - w, size.height - w), CornerRadius(radius.toPx()),
        style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(9.dp.toPx(), 6.dp.toPx()))))
}

/** Green tick, or a dotted ring with "!". The shape tells the state, not only the colour. */
@Composable
fun Mark(done: Boolean, size: Dp = 20.dp, label: String? = null) = if (done) Box(Modifier.size(size).clip(CircleShape).background(Ink.green), Alignment.Center) { Ic(R.drawable.ic_check, Color.White, size * 0.75f, label) }
    else Column(Modifier.size(size).dashedCircle(), Arrangement.spacedBy(size * 0.08f, Alignment.CenterVertically), Alignment.CenterHorizontally) { Box(Modifier.size(size * 0.13f, size * 0.32f).clip(CircleShape).background(Ink.red)); Box(Modifier.size(size * 0.13f).clip(CircleShape).background(Ink.red)) }
private fun Modifier.dashedCircle() = drawBehind { val w = 2.5.dp.toPx(); drawCircle(Color.White); drawCircle(Ink.red, size.minDimension / 2 - w / 2, style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())))) }

@Composable
fun Link(icon: Int, title: String, detail: String? = null, onClick: () -> Unit) = Panel(onClick = onClick) {
    Row(verticalAlignment = Alignment.CenterVertically) { Ic(icon, Ink.dark, 30.dp); Spacer(Modifier.width(14.dp)); Column(Modifier.weight(1f)) { Text(title, style = MaterialTheme.typography.titleMedium); if (detail != null) Quiet(detail) }; Ic(R.drawable.ic_next, Ink.quiet) }
}
@Composable fun Notice(text: String, colour: Color = Ink.soft("yellow"), icon: Int = R.drawable.ic_info) =
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(colour).padding(14.dp), Arrangement.spacedBy(10.dp)) { Ic(icon, Ink.text, 24.dp.withText()); Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = Ink.text) }
