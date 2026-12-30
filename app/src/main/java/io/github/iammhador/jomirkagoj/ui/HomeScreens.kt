package io.github.iammhador.jomirkagoj.ui

import android.app.KeyguardManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.iammhador.jomirkagoj.R
import io.github.iammhador.jomirkagoj.data.*
import io.github.iammhador.jomirkagoj.domain.*

/** Sky, sun, two slow clouds and hills. */
@Composable
fun Sky(modifier: Modifier, hills: Boolean = true, content: @Composable BoxScope.() -> Unit) {
    val drift = if (rememberMoving()) rememberInfiniteTransition(label = "sky").animateFloat(0f, 1f, infiniteRepeatable(tween(14_000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "cloud") else null
    val topInset = WindowInsets.statusBars.getTop(androidx.compose.ui.platform.LocalDensity.current).toFloat(); val big = bigText()
    Box(modifier.clipToBounds().background(Ink.sky).drawBehind {
        val u = minOf(size.width / 390f, 3.2f * density); val top = topInset; val x = (drift?.value ?: 0.5f) * 26 * u
        // A large title needs the place of the sun.
        if (!big && size.height > top + 260 * u) { drawCircle(Color(0x44FFC22E), 46 * u, Offset(size.width * 0.58f, top + 122 * u)); drawCircle(Ink.sun, 34 * u, Offset(size.width * 0.58f, top + 122 * u)) }
        fun cloud(cx: Float, cy: Float, s: Float, a: Float) { val c = Color.White.copy(alpha = a)
            drawCircle(c, 14 * s, Offset(cx, cy)); drawCircle(c, 19 * s, Offset(cx + 22 * s, cy - 7 * s)); drawCircle(c, 14 * s, Offset(cx + 44 * s, cy)); drawRoundRect(c, Offset(cx - 14 * s, cy), androidx.compose.ui.geometry.Size(72 * s, 14 * s), androidx.compose.ui.geometry.CornerRadius(7 * s)) }
        cloud(46 * u + x, top + 118 * u, 1.1f * u, 1f); cloud(size.width - 120 * u - x, top + 140 * u, 0.8f * u, 0.75f)
        if (hills) {
            val h = size.height
            drawPath(Path().apply { moveTo(0f, h * .70f); quadraticTo(size.width * .23f, h * .56f, size.width * .52f, h * .66f); quadraticTo(size.width * .78f, h * .72f, size.width, h * .60f); lineTo(size.width, h); lineTo(0f, h); close() }, Color(0xFF9FD9A0))
            drawPath(Path().apply { moveTo(0f, h * .78f); quadraticTo(size.width * .3f, h * .67f, size.width * .62f, h * .76f); quadraticTo(size.width * .82f, h * .80f, size.width, h * .74f); lineTo(size.width, h); lineTo(0f, h); close() }, Color(0xFF76C763))
        }
    }, content = content)
}

/** The property as a small floating world. */
@Composable
fun World(kind: String, modifier: Modifier, label: String? = null) {
    val lift = if (rememberMoving()) rememberInfiniteTransition(label = "world").animateFloat(-1f, 1f, infiniteRepeatable(tween(3_200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "lift") else null
    Image(painterResource(world(kind)), label, modifier.aspectRatio(320f / 220).graphicsLayer { translationY = (lift?.value ?: 0f) * 3.dp.toPx() })
}

@Composable
fun FirstStart(vm: AppViewModel) {
    val c = LocalContext.current
    val secure = remember { c.getSystemService(KeyguardManager::class.java).isDeviceSecure }
    var lock by rememberSaveable { mutableStateOf(secure) }
    var easy by rememberSaveable { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.settings { it.copy(onboarded = true, appLock = lock, easy = easy) } }
    val text = stringResource(R.string.first_text); val gov = stringResource(R.string.not_government)
    val scroll = rememberScrollState()
    // Start and the way back to an old backup are always in sight.
    val go: @Composable ColumnScope.() -> Unit = {
        MainButton(stringResource(R.string.start)) { if (Build.VERSION.SDK_INT >= 33) ask.launch(android.Manifest.permission.POST_NOTIFICATIONS) else vm.settings { it.copy(onboarded = true, appLock = lock, easy = easy) } }
        SoftButton(stringResource(R.string.have_backup), Modifier.fillMaxWidth(), R.drawable.ic_cloud) { vm.settings { it.copy(appLock = lock, easy = easy) }; vm.open(Go.RESTORE) }
    }
    val low = crowded()
    Column(Modifier.fillMaxSize().background(Ink.paper)) { Box(Modifier.weight(1f)) { Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
        Sky(Modifier.fillMaxWidth(), hills = false) {
            Row(Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(16.dp, 10.dp)) { Listen(vm, "first", stringResource(R.string.app_name) + "। " + text + " " + gov) }
            World(Kind.LAND, Modifier.statusBarsPadding().padding(top = 40.dp, bottom = 26.dp).widthIn(max = 300.dp).fillMaxWidth(0.55f).align(Alignment.TopCenter))
        }
        Column(Modifier.offset(y = (-22).dp).fillMaxWidth().clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)).background(Ink.paper).sides().padding(20.dp, 20.dp, 20.dp, 0.dp).wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = 640.dp).fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.app_name), Modifier.semantics { heading() }, style = MaterialTheme.typography.displaySmall)
            Text(text, style = MaterialTheme.typography.bodyLarge)
            Notice(gov)
            Panel {
                if (secure) Toggle(stringResource(R.string.lock_app), lock, stringResource(R.string.lock_app_text)) { lock = it } else Quiet(stringResource(R.string.lock_none))
                Toggle(stringResource(R.string.easy_mode), easy, stringResource(R.string.easy_mode_text)) { easy = it }
            }
            if (Build.VERSION.SDK_INT >= 33) Quiet(stringResource(R.string.ask_notify))
            if (low) Column(Modifier.navigationBarsPadding(), Arrangement.spacedBy(10.dp), content = go)
        }
    }; StatusShade(scroll) }
        if (!low) Column(Modifier.widthIn(max = 640.dp).align(Alignment.CenterHorizontally).navigationBarsPadding().padding(20.dp, 10.dp, 20.dp, 12.dp), Arrangement.spacedBy(10.dp), content = go)
    }
}

@Composable
fun statusText(done: Int, all: Int, w: Wanted): String { val say = rememberSay(); return when {
    !w.covered -> stringResource(R.string.not_covered_short); all == 0 -> stringResource(R.string.no_needed); done == all -> stringResource(R.string.all_there); else -> stringResource(R.string.n_missing, say.number(all - done)) } }

@Composable
fun HomeScreen(vm: AppViewModel) {
    val d by vm.data.collectAsStateWithLifecycle(); val prefs by vm.prefs.collectAsStateWithLifecycle(); val say = rememberSay()
    if (prefs.easy) { EasyScreen(vm); return }
    val title = stringResource(R.string.home_title)
    val rows = d.properties.map { p -> val w = remember(p) { vm.content.wanted(p.kind, p.how, p.area) }; val (a, b) = d.count(p, w); Triple(p, w, a to b) }
    // The one that needs attention stands in front.
    val hero = rows.firstOrNull { it.second.covered && it.third.first < it.third.second } ?: rows.firstOrNull()
    val spoken = if (rows.isEmpty()) title + "। " + stringResource(R.string.empty_text) else title + "। " + rows.map { (p, w, n) -> p.name + ", " + statusText(n.first, n.second, w) }.joinToString("। ")
    val scroll = rememberScrollState()
    Box(Modifier.semantics { paneTitle = title }.fillMaxSize()) { Column(Modifier.fillMaxSize().background(Ink.paper).verticalScroll(scroll)) {
        Sky(Modifier.fillMaxWidth()) {
            Column(Modifier.statusBarsPadding().sides().padding(20.dp, 14.dp, 20.dp, 14.dp)) {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.headlineLarge); Listen(vm, "home", spoken) }
                val card: @Composable () -> Unit = {
                    if (prefs.dataDamaged) { Damaged(vm); Spacer(Modifier.height(10.dp)) }
                    if (hero == null) Panel { Text(stringResource(R.string.empty_title), style = MaterialTheme.typography.headlineSmall); Text(stringResource(R.string.empty_text), style = MaterialTheme.typography.bodyLarge)
                        MainButton(stringResource(R.string.add_new), Modifier.padding(top = 12.dp), icon = R.drawable.ic_plus) { vm.open(Go.ADD) } }
                    else HeroCard(hero.first, hero.second, hero.third, say) { vm.open(Go.property(hero.first.id)) }
                }
                val kind = hero?.first?.kind ?: Kind.LAND
                if (lowScreen()) Row(Modifier.padding(top = 6.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) { World(kind, Modifier.width(200.dp)); Column(Modifier.weight(1f)) { card() } }
                else {
                    // The property's card must be in sight without scrolling, also on a small phone.
                    val most = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * (if (hero == null) 0.26f else 0.32f) * 320 / 220
                    World(kind, Modifier.padding(top = 18.dp).widthIn(max = most.coerceAtMost(420f).dp).fillMaxWidth().align(Alignment.CenterHorizontally)); Spacer(Modifier.height(6.dp)); card()
                }
            }
        }
        Column(Modifier.sides().padding(16.dp, 14.dp, 16.dp, 120.dp).navigationBarsPadding(), Arrangement.spacedBy(12.dp)) {
            BackupRisk(vm)
            if (d.reminders.any { it.remind && !it.done }) RemindRisk(vm)
            // The last tile always adds a new one, so no place in the grid stays empty for long.
            val cells: List<Triple<Property, Wanted, Pair<Int, Int>>?> = rows.filter { it != hero } + null
            if (rows.isNotEmpty()) cells.chunked(if (bigText()) 1 else 2).forEach { pair ->
                Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(12.dp)) {
                    pair.forEach { x -> if (x == null) AddTile(Modifier.weight(1f).fillMaxHeight()) { vm.open(Go.ADD) } else PropertyTile(x.first, x.second, x.third, Modifier.weight(1f).fillMaxHeight()) { vm.open(Go.property(x.first.id)) } }
                }
            }
        }
    }; StatusShade(scroll) }
}

@Composable
private fun AddTile(modifier: Modifier, onClick: () -> Unit) =
    Column(modifier.heightIn(min = 96.dp).clip(RoundedCornerShape(24.dp)).background(Color.White).dashed(Ink.dark, 24.dp).clickable(role = Role.Button, onClick = onClick).padding(14.dp), Arrangement.spacedBy(8.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Box(Modifier.size(52.dp).clip(CircleShape).background(Ink.dark), Alignment.Center) { Ic(R.drawable.ic_plus, Color.White, 30.dp) }
        Text(stringResource(R.string.add_new), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, color = Ink.dark)
    }

@Composable
private fun HeroCard(p: Property, w: Wanted, n: Pair<Int, Int>, say: Say, onClick: () -> Unit) =
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Ink.card).clickable(role = Role.Button, onClick = onClick).semantics(mergeDescendants = true) {}.padding(16.dp, 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        if (n.second > 0 && !bigText()) Text(buildAnnotatedString { append(say.number(n.first)); withStyle(SpanStyle(fontSize = 22.sp, color = Ink.quiet)) { append("/" + say.number(n.second)) } }, color = Ink.dark, style = MaterialTheme.typography.displayMedium)
        Column(Modifier.weight(1f)) { Text(p.name, style = MaterialTheme.typography.titleLarge); Quiet(statusText(n.first, n.second, w)) }
        Box(Modifier.clip(RoundedCornerShape(22.dp)).background(Ink.dark).padding(16.dp, 10.dp)) { Text(stringResource(R.string.see), color = Color.White, style = MaterialTheme.typography.titleMedium) }
    }

@Composable
fun PropertyTile(p: Property, w: Wanted, n: Pair<Int, Int>, modifier: Modifier, onClick: () -> Unit) =
    Column(modifier.clip(RoundedCornerShape(24.dp)).background(Ink.kind(p.kind)).clickable(role = Role.Button, onClick = onClick).padding(12.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        World(p.kind, Modifier.widthIn(max = 220.dp).fillMaxWidth())
        Text(p.name, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { if (n.second > 0) Mark(n.first == n.second); Text(statusText(n.first, n.second, w), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center) }
    }

@Composable
private fun EasyScreen(vm: AppViewModel) {
    val prefs by vm.prefs.collectAsStateWithLifecycle(); val title = stringResource(R.string.easy_title)
    val names = listOf(R.string.easy_see, R.string.easy_photo, R.string.easy_tax, R.string.easy_send).map { stringResource(it) }
    fun pick(why: String) { vm.photoHint = null; val l = vm.data.value.properties; if (l.size == 1) { if (why == "photo") vm.photoHint = l[0].id; vm.open(if (why == "send") Go.share(l[0].id) else Go.property(l[0].id)) } else vm.open(Go.pick(why)) }
    Column(Modifier.semantics { paneTitle = title }.fillMaxSize().background(Color.White).verticalScroll(rememberScrollState()).safeDrawingPadding().padding(16.dp), Arrangement.spacedBy(14.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.headlineLarge); Listen(vm, "easy", title + " " + names.joinToString("। ")) }
        if (prefs.dataDamaged) Damaged(vm)
        BackupRisk(vm); val d by vm.data.collectAsStateWithLifecycle(); if (d.reminders.any { it.remind && !it.done }) RemindRisk(vm)
        Big("deed", names[0], "red") { pick("see") }
        Big("camera", names[1], "blue") { pick("photo") }
        Big("dakhila", names[2], "green") { vm.tab(Go.REMINDERS) }
        Big("family", names[3], "yellow") { pick("send") }
        val more: @Composable (Modifier) -> Unit = { m -> SoftButton(stringResource(R.string.add_new), m, R.drawable.ic_plus) { vm.open(Go.ADD) }; SoftButton(stringResource(R.string.backup), m, R.drawable.ic_cloud) { vm.open(Go.BACKUP) } }
        if (bigText()) more(Modifier.fillMaxWidth()) else Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { more(Modifier.weight(1f)) }
        TextButton({ vm.settings { it.copy(easy = false) } }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.easy_leave), style = MaterialTheme.typography.titleMedium, color = Ink.text) }
    }
}
@Composable
private fun Big(pic: String, name: String, colour: String, onClick: () -> Unit) =
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Ink.soft(colour)).clickable(role = Role.Button, onClick = onClick).heightIn(min = 138.dp).padding(18.dp, 10.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        Pic(pic, if (bigText()) 80.dp else 108.dp); Text(name, Modifier.weight(1f), style = MaterialTheme.typography.displaySmall)
    }

@Composable
fun PickPropertyScreen(vm: AppViewModel, why: String) {
    val d by vm.data.collectAsStateWithLifecycle()
    Page(vm, stringResource(R.string.which_property), d.properties.joinToString("। ") { it.name }) {
        if (d.properties.isEmpty()) { Text(stringResource(R.string.empty_text), style = MaterialTheme.typography.bodyLarge); MainButton(stringResource(R.string.add_new), icon = R.drawable.ic_plus) { vm.swap(Go.ADD) } }
        d.properties.forEach { p -> val w = remember(p) { vm.content.wanted(p.kind, p.how, p.area) }
            PropertyTile(p, w, d.count(p, w), Modifier.fillMaxWidth()) { if (why == "photo") vm.photoHint = p.id; vm.swap(if (why == "send") Go.share(p.id) else Go.property(p.id)) } }
        if (d.properties.isNotEmpty() && why != "send") SoftButton(stringResource(R.string.add_new), Modifier.fillMaxWidth(), R.drawable.ic_plus) { vm.swap(Go.ADD) }
    }
}
