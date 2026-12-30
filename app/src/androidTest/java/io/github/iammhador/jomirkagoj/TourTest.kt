package io.github.iammhador.jomirkagoj

import android.app.UiAutomation
import android.graphics.Bitmap
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.iammhador.jomirkagoj.data.*
import io.github.iammhador.jomirkagoj.ui.*
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Opens every screen, scrolls to its end, keeps pictures, and lists buttons that are too small or have no name for a screen reader.
 * Only runs when asked (see docs), after the sample data is in:
 * adb shell am instrument -w -e tour small -e class io.github.iammhador.jomirkagoj.TourTest <id>.test/androidx.test.runner.AndroidJUnitRunner
 */
@RunWith(AndroidJUnit4::class)
class TourTest {
    private val ins = InstrumentationRegistry.getInstrumentation(); private val app = ins.targetContext.applicationContext as App
    private val name = InstrumentationRegistry.getArguments().getString("tour"); private val only = InstrumentationRegistry.getArguments().getString("only")
    private val ui: UiAutomation get() = ins.uiAutomation
    private val dir by lazy { File(app.getExternalFilesDir(null), "tour-$name").apply { if (only == null) deleteRecursively(); mkdirs() } }
    private val problems = sortedSetOf<String>()

    private fun all(n: AccessibilityNodeInfo?, to: MutableList<AccessibilityNodeInfo> = mutableListOf()): List<AccessibilityNodeInfo> { if (n != null) { to += n; for (i in 0 until n.childCount) all(n.getChild(i), to) }; return to }
    private fun words(n: AccessibilityNodeInfo) = all(n).mapNotNull { it.contentDescription ?: it.text }.joinToString(" ")
    private fun audit(place: String) {
        val m = app.resources.displayMetrics; val d = m.density
        for (n in all(ui.rootInActiveWindow)) if (n.isVisibleToUser && (n.isClickable || n.isEditable)) {
            val r = Rect().also(n::getBoundsInScreen); val w = words(n).take(40)
            if (w.isBlank()) problems += "$place | no name | ${n.className} ${r.toShortString()}"
            // Parts that are cut by the edge of the list measure too small, so only whole ones count.
            if (r.top > 60 * d && r.bottom < m.heightPixels - 60 * d && (r.height() < 47 * d || r.width() < 47 * d)) problems += "$place | ${(r.width() / d).toInt()}x${(r.height() / d).toInt()} dp | $w"
        }
    }
    /** Waits until nothing on the screen changes any more, and no longer. */
    private fun still(least: Long) { Thread.sleep(least); try { ui.waitForIdle(120, 700) } catch (e: java.util.concurrent.TimeoutException) { } }
    private fun shot(file: String) { val b = ui.takeScreenshot() ?: return; File(dir, "$file.jpg").outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 90, it) }; b.recycle() }

    @Test fun everyScreen() {
        assumeTrue(name != null)
        val d = app.db.dao(); val props = runBlocking { d.propertiesNow() }; val land = props.first { it.kind == "land" }; val house = props.first { it.kind == "house" }; val shop = props.first { it.kind == "dokan" }
        val file = runBlocking { d.attachmentsNow() }.first().id; val rem = runBlocking { d.remindersNow() }.first().id
        val places = listOf("home" to Go.HOME, "learn" to Go.LEARN, "reminders" to Go.REMINDERS, "family" to Go.FAMILY, "add" to Go.ADD, "property-land" to Go.property(land.id), "property-shop" to Go.property(shop.id),
            "edit" to Go.edit(land.id), "paper-photo" to Go.paper(land.id, "khatian-last"), "paper-empty" to Go.paper(house.id, "saledeed"), "term" to Go.term("saledeed"), "term-khatian" to Go.term("khatian"), "file" to Go.file(file), "story" to Go.story(land.id),
            "share" to Go.share(house.id), "reminder" to Go.reminder(rem), "remind-new" to Go.newReminder(), "pick" to Go.pick("photo"), "check" to Go.CHECK, "backup" to Go.BACKUP, "restore" to Go.RESTORE, "about" to Go.ABOUT, "settings" to Go.SETTINGS, "sizes" to Go.SIZES)
        ActivityScenario.launch(MainActivity::class.java).use { s ->
            still(1500)
            for ((n, p) in places) {
                if (only != null && n !in only.split(",")) continue
                s.onActivity { a -> val vm = ViewModelProvider(a)[AppViewModel::class.java]; vm.tab(Go.HOME); if (p in Go.TABS) vm.tab(p) else vm.open(p) }
                still(300)
                for (i in 0 until if (p == Go.LEARN) 3 else 9) {
                    audit(n); shot("$n-$i")
                    val list = all(ui.rootInActiveWindow).firstOrNull { x -> x.isScrollable && x.actionList.any { it.id == AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_DOWN.id || it.id == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD } } ?: break
                    if (!list.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)) break
                    still(150)
                }
            }
        }
        File(dir, "problems.txt").writeText(problems.joinToString("\n"))
    }
}
