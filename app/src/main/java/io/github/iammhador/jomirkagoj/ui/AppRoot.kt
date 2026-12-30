package io.github.iammhador.jomirkagoj.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.iammhador.jomirkagoj.R

private val SHORT = setOf(R.string.photo_saved, R.string.saved_file, R.string.answer_first, R.string.need_name, R.string.need_title, R.string.need_date, R.string.export_done)

@Composable
fun AppRoot(vm: AppViewModel, unlock: () -> Unit) {
    val data by vm.data.collectAsStateWithLifecycle()
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val bars = remember { SnackbarHostState() }
    vm.message?.let { m -> val t = stringResource(m)
        // Good news passes by. A problem stays until it has been read.
        if (m in SHORT) LaunchedEffect(m, t) { bars.showSnackbar(t, duration = SnackbarDuration.Long); vm.message = null }
        else if (!vm.locked && !vm.busy) AlertDialog({ vm.message = null }, text = { Text(t, style = MaterialTheme.typography.bodyLarge) }, confirmButton = { TextButton({ vm.message = null }) { Text(stringResource(R.string.ok)) } }) }
    // Above the lock screen, so a half-filled form survives locking.
    val keep = rememberSaveableStateHolder()
    val seen = remember { mutableSetOf<String>() }
    LaunchedEffect(vm.stack.toList()) {
        // A closed form is forgotten. Without this it would open again with its old contents.
        (seen - vm.stack.toSet() - Go.TABS.toSet() - "first").forEach(keep::removeState)
        seen.clear(); seen.addAll(vm.stack)
    }
    val moving = rememberMoving(); val context = androidx.compose.ui.platform.LocalContext.current
    if (!vm.locked) vm.ready?.let { i -> LaunchedEffect(i) { vm.ready = null; if (!context.go(i)) vm.message = R.string.no_app } }
    Box(Modifier.fillMaxSize().background(Ink.paper)) {
        // While something is being saved, a screen reader cannot reach the buttons behind the cover either.
        Box(if (vm.busy) Modifier.fillMaxSize().clearAndSetSemantics {} else Modifier.fillMaxSize()) { when {
            vm.locked -> LockScreen(unlock)
            !data.loaded -> Unit
            !prefs.onboarded -> if (vm.stack.last() == Go.RESTORE) { BackHandler { if (!vm.busy) vm.back() }; keep.SaveableStateProvider(Go.RESTORE) { RestoreScreen(vm) } } else keep.SaveableStateProvider("first") { FirstStart(vm) }
            else -> {
                val place = vm.stack.last()
                // The cover stops touches, and this stops the back button, while something is being saved.
                BackHandler(vm.busy || vm.stack.size > 1) { if (!vm.busy) vm.back() }
                AnimatedContent(place, transitionSpec = {
                    if (!moving) EnterTransition.None togetherWith ExitTransition.None
                    else if (targetState in Go.TABS) fadeIn(tween(160)) togetherWith fadeOut(tween(120))
                    else (slideInVertically(tween(260)) { it / 12 } + fadeIn(tween(200))) togetherWith fadeOut(tween(140))
                }, label = "place") { p -> keep.SaveableStateProvider(p) { Place(vm, p) } }
                if (place in Go.TABS && !(prefs.easy && place == Go.HOME)) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(130.dp).background(androidx.compose.ui.graphics.Brush.verticalGradient(0f to Ink.paper.copy(alpha = 0f), 0.6f to Ink.paper, 1f to Ink.paper)))
                // Opened from a notification above a half-filled form: the tabs would throw that form away.
                if (place in Go.TABS && vm.stack.size > 2) MainButton(stringResource(R.string.back), Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp, 14.dp).widthIn(max = 520.dp), icon = R.drawable.ic_back) { vm.back() }
                else if (place in Go.TABS && !(prefs.easy && place == Go.HOME)) BottomBar(vm, place, Modifier.align(Alignment.BottomCenter))
            }
        } }
        NoVoice(vm)
        SnackbarHost(bars, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding().padding(bottom = 92.dp)) { Snackbar(Modifier.padding(horizontal = 16.dp).widthIn(max = 520.dp), shape = RoundedCornerShape(20.dp), containerColor = Ink.text, contentColor = Color.White) { Text(it.visuals.message, style = MaterialTheme.typography.titleSmall) } }
        if (vm.busy) Box(Modifier.fillMaxSize().background(Color(0x66000000)).pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }, Alignment.Center) {
            Panel(Modifier.padding(40.dp).widthIn(max = 360.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Assertive }) { Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(); Spacer(Modifier.width(18.dp)); Text(stringResource(R.string.please_wait)) } }
        }
    }
}

@Composable
private fun Place(vm: AppViewModel, p: String) {
    val part = p.split("/")
    fun arg(i: Int) = part.getOrNull(i)?.ifEmpty { null }
    when (part[0]) {
        Go.HOME -> HomeScreen(vm)
        Go.LEARN -> LearnScreen(vm)
        Go.REMINDERS -> RemindersScreen(vm)
        Go.FAMILY -> FamilyScreen(vm)
        Go.ADD -> AddScreen(vm)
        Go.CHECK -> CheckScreen(vm)
        Go.BACKUP -> BackupScreen(vm)
        Go.RESTORE -> RestoreScreen(vm)
        Go.ABOUT -> AboutScreen(vm)
        Go.SETTINGS -> SettingsScreen(vm)
        Go.SIZES -> SizesScreen(vm)
        "property" -> PropertyScreen(vm, arg(1)!!)
        "edit" -> EditPropertyScreen(vm, arg(1)!!)
        "paper" -> PaperScreen(vm, arg(1)!!, arg(2)!!)
        "term" -> TermScreen(vm, arg(1)!!)
        "file" -> FileScreen(vm, arg(1)!!)
        "story" -> StoryScreen(vm, arg(1)!!)
        "share" -> ShareScreen(vm, arg(1)!!)
        "reminder" -> EditReminderScreen(vm, arg(1), null, null)
        "remind" -> EditReminderScreen(vm, null, arg(1), arg(2))
        "pick" -> PickPropertyScreen(vm, arg(1)!!)
    }
}

/** Something was deleted while its screen was open. */
@Composable fun Gone(vm: AppViewModel, place: String) { LaunchedEffect(Unit) { vm.backFrom(place) } }

@Composable
private fun BottomBar(vm: AppViewModel, place: String, modifier: Modifier) {
    val items = listOf(Triple(Go.HOME, R.drawable.ic_home, R.string.tab_home), Triple(Go.LEARN, R.drawable.ic_paper, R.string.tab_papers), Triple(Go.REMINDERS, R.drawable.ic_bell, R.string.tab_reminders), Triple(Go.FAMILY, R.drawable.ic_family, R.string.tab_family))
    val large = bigText()
    Row(modifier.navigationBarsPadding().padding(16.dp, 10.dp).widthIn(max = 520.dp).fillMaxWidth().clip(RoundedCornerShape(36.dp)).background(Ink.text).padding(8.dp).semantics { isTraversalGroup = true }) {
        items.forEach { (go, icon, name) ->
            val on = go == place; val c = if (on) Ink.text else Color.White; val label = stringResource(name)
            Column(Modifier.weight(if (go == Go.LEARN) 1.25f else 1f).clip(RoundedCornerShape(28.dp)).background(if (on) Ink.sun else Color.Transparent).clickable(role = Role.Tab) { vm.tab(go) }
                .semantics(mergeDescendants = true) { selected = on }.heightIn(min = 56.dp).padding(2.dp, 5.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                Ic(icon, c, if (large) 30.dp else 24.dp)
                // At very large text sizes four names cannot fit side by side at full size.
                Text(label, color = c, style = if (large) MaterialTheme.typography.labelMedium.copy(fontSize = with(androidx.compose.ui.platform.LocalDensity.current) { 15.dp.toSp() }, lineHeight = with(androidx.compose.ui.platform.LocalDensity.current) { 21.dp.toSp() }) else MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun LockScreen(unlock: () -> Unit) = Column(Modifier.fillMaxSize().background(Ink.sky).verticalScroll(rememberScrollState()).safeDrawingPadding().padding(28.dp), Arrangement.Center, Alignment.CenterHorizontally) {
    Image(androidx.compose.ui.res.painterResource(R.drawable.world_land), null, Modifier.fillMaxWidth(0.8f).aspectRatio(320f / 220))
    Text(stringResource(R.string.app_name), style = MaterialTheme.typography.displaySmall, textAlign = TextAlign.Center); Spacer(Modifier.height(24.dp))
    MainButton(stringResource(R.string.unlock), icon = R.drawable.ic_lock, onClick = unlock)
}
