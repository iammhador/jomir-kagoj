package io.github.iammhador.jomirkagoj.reminders

import android.app.*
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.*
import io.github.iammhador.jomirkagoj.App
import io.github.iammhador.jomirkagoj.MainActivity
import io.github.iammhador.jomirkagoj.R
import io.github.iammhador.jomirkagoj.data.*
import io.github.iammhador.jomirkagoj.domain.*
import io.github.iammhador.jomirkagoj.widget.NextDateWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

/** A yearly one, with the date it is about now. */
fun Reminder.upcoming(today: LocalDate, offsets: List<Int>) = copy(due = ReminderPlanner.thisTime(due, yearly, lead(offsets), today))
private fun lead(offsets: List<Int>) = (offsets.maxOrNull() ?: 0).coerceAtLeast(0)

/** One alarm for the next reminder, a daily safety check, and a check each time the app opens. */
class Reminders(private val app: App) {
    private val lock = Mutex()

    private class Entry(val item: Remindable, val name: String, val owner: String, val place: String)

    private suspend fun entries(): List<Entry> {
        val names = app.db.dao().propertiesNow().associate { it.id to it.name }
        val today = LocalDate.now(); val offsets = app.settings.now.offsets
        return app.db.dao().remindersNow().filter { it.remind && !it.done }.map { it.upcoming(today, offsets) }.map { Entry(item(it).copy(turns = if (it.yearly && it.due < today) it.due.plusYears(1).minusDays(lead(offsets).toLong()) else null), it.title, names[it.propertyId].orEmpty(), "reminder/${it.id}") }
    }

    /** After a date was typed in, the person already knows it: do not announce the slot that is already over. */
    suspend fun markSeen(list: List<Reminder>) = safely {
        val s = app.settings.now
        val today = ReminderPlanner.countedDay(ZonedDateTime.now(), s.time)
        app.db.dao().saveLog(list.map { it.upcoming(LocalDate.now(), s.offsets) }.mapNotNull { r -> ReminderPlanner.currentSlot(r.due, s.offsets, today)?.let { ReminderLog(item(r).key, it, System.currentTimeMillis()) } })
    }

    /** Recalculate everything, announce what is due, set the next alarm. Safe to call at any time: it never throws. */
    suspend fun check() = lock.withLock { safely { checkNow() } }

    /** A full phone must not crash the app or make a finished save look failed. Try again in some hours. */
    private suspend fun safely(work: suspend () -> Unit) = try { work() } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        android.util.Log.w("Reminders", "check failed: " + e.javaClass.simpleName)
        app.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + 4 * 3_600_000L, alarmIntent(app, REMIND, 1))
    }

    private suspend fun checkNow() {
        val context = ContextCompat.getContextForLanguage(app)
        val s = app.settings.now
        val now = ZonedDateTime.now()
        val all = entries()
        val items = all.map { it.item }
        // The alarm comes first, so it is set even if showing or noting something fails.
        val next = ReminderPlanner.nextFire(items, s.offsets, now, s.time)?.toEpochMilli() ?: 0L
        val alarms = app.getSystemService(AlarmManager::class.java)
        val pi = alarmIntent(app, REMIND, 1)
        if (next == 0L) alarms.cancel(pi) else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pi)
        app.settings.update { it.copy(lastCheck = System.currentTimeMillis(), nextAlarm = next) }
        // Noted while the phone's clock was wrong. When the clock is behind the app's own install time, the clock is what is wrong now.
        val installed = try { app.packageManager.getPackageInfo(app.packageName, 0).lastUpdateTime } catch (e: Exception) { 0L }
        if (System.currentTimeMillis() >= installed) app.db.dao().forgetFuture(now.toLocalDate())
        val log = app.db.dao().logNow().associate { it.key to it.slot }
        val due = ReminderPlanner.dueNow(items, s.offsets, log, now, s.time)
        // When notifications are off, nothing is marked as shown, so it is caught up once they are on.
        if (due.isNotEmpty() && canNotify(app)) {
            val keys = due.map { it.item.key }.toSet()
            val today = now.toLocalDate()
            // One notification replaces the last one, so it always lists everything that needs attention.
            val shown = all.filter { it.item.key in keys || daysLeft(it.item.due, today) <= SOON_DAYS }
            show(context, shown, keys, today)
            app.db.dao().saveLog(due.map { ReminderLog(it.item.key, it.slot, System.currentTimeMillis()) })
        } else {
            // One that is still in the list of notifications must stay true: count the days again, or take it away.
            val m = app.getSystemService(NotificationManager::class.java)
            m.activeNotifications.firstOrNull { it.id == ID_DUE }?.let { n ->
                val old = n.notification.extras.getStringArray(KEYS).orEmpty().toSet()
                val left = all.filter { it.item.key in old }
                if (left.isEmpty()) m.cancel(ID_DUE) else show(context, left, emptySet(), now.toLocalDate(), silent = true)
            }
        }
        NextDateWidget.refresh(app)
    }

    private fun line(c: Context, e: Entry, today: LocalDate): String {
        val name = if (e.owner.isBlank()) e.name else c.getString(R.string.notify_name_owner, e.name, e.owner)
        return c.getString(R.string.notify_line, name, daysText(c, daysLeft(e.item.due, today)))
    }

    /** The new ones come first, then what is still ahead, then what is late. */
    private fun show(c: Context, entries: List<Entry>, new: Set<String>, today: LocalDate, silent: Boolean = false) {
        val say = Say(c.resources.configuration.locales[0].language)
        val list = entries.sortedWith(compareBy({ it.item.key !in new }, { it.item.due < today }, { kotlin.math.abs(daysLeft(it.item.due, today)) }))
        val one = list.singleOrNull()
        // The date itself stays true, even when the phone could not count the days again.
        val lines = list.map { line(c, it, today) + ", " + say.date(it.item.due) }
        val title = one?.let { line(c, it, today) } ?: c.getString(R.string.notify_many, say.number(list.size))
        val text = one?.let { say.date(it.item.due) + "। " + c.getString(R.string.notify_open) } ?: lines.first()
        val style = NotificationCompat.InboxStyle()
        val fit = if (lines.size > 6) 5 else 6
        lines.take(fit).forEach(style::addLine)
        if (lines.size > fit) style.addLine(c.getString(R.string.notify_more, say.number(lines.size - fit)))
        post(c, ID_DUE, title, text, if (one == null) style else null, one?.place ?: "reminders", list.map { it.item.key }, silent)
    }

    fun sendTest() {
        app.getSystemService(AlarmManager::class.java)
            .setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + 60_000, alarmIntent(app, TEST, 2))
    }

    fun showTest() {
        val c = ContextCompat.getContextForLanguage(app)
        post(c, ID_TEST, c.getString(R.string.notify_test_title), c.getString(R.string.notify_test_text), null)
    }

    private fun post(c: Context, id: Int, title: String, text: String, style: NotificationCompat.Style?, place: String? = null, keys: List<String> = emptyList(), silent: Boolean = false) {
        if (!canNotify(app)) return
        channel(c)
        val open = PendingIntent.getActivity(app, id, Intent(app, MainActivity::class.java).putExtra(PLACE, place).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val hidden = NotificationCompat.Builder(c, CHANNEL).setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(c.getString(R.string.app_name)).setContentText(c.getString(R.string.notify_private)).build()
        val n = NotificationCompat.Builder(c, CHANNEL).setSmallIcon(R.drawable.ic_notify).setColor(0xFF0E5A3C.toInt())
            .setContentTitle(title).setContentText(text).setStyle(style).setContentIntent(open).setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH).setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setDefaults(NotificationCompat.DEFAULT_ALL).setSilent(silent) // defaults matter on Android 7 only, which has no channels
            .addExtras(android.os.Bundle().apply { putStringArray(KEYS, keys.toTypedArray()) })
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(hidden).build()
        try { NotificationManagerCompat.from(app).notify(id, n) } catch (e: SecurityException) { /* permission was taken away just now */ }
    }

    companion object {
        const val CHANNEL = "due"
        const val REMIND = "io.github.iammhador.jomirkagoj.REMIND"
        const val TEST = "io.github.iammhador.jomirkagoj.TEST"
        private const val WIDGET = "io.github.iammhador.jomirkagoj.WIDGET"
        const val PLACE = "place"
        private const val ID_DUE = 1
        private const val KEYS = "keys"
        private const val ID_TEST = 2

        fun item(r: Reminder) = Remindable("${r.id}:${r.due.toEpochDay()}", r.due)

        fun daysText(c: Context, d: Int): String {
            val say = Say(c.resources.configuration.locales[0].language)
            return when { d == 0 -> c.getString(R.string.due_today); d == 1 -> c.getString(R.string.due_tomorrow); d == -1 -> c.getString(R.string.late_one); d > 0 -> c.getString(R.string.due_in_days, say.number(d)); else -> c.getString(R.string.late_days, say.number(-d)) }
        }

        fun channel(c: Context) {
            if (Build.VERSION.SDK_INT < 26) return
            val ch = NotificationChannel(CHANNEL, c.getString(R.string.channel_name), NotificationManager.IMPORTANCE_HIGH)
            ch.description = c.getString(R.string.channel_text)
            c.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }

        fun canNotify(c: Context): Boolean {
            val m = NotificationManagerCompat.from(c)
            if (!m.areNotificationsEnabled()) return false
            return Build.VERSION.SDK_INT < 26 || m.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
        }

        private fun alarmIntent(c: Context, action: String, code: Int) = PendingIntent.getBroadcast(
            c, code, Intent(c, ReminderReceiver::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        /** The widget counts days, so it needs a new number after midnight. It does not wake the phone. */
        fun refreshWidgetAtMidnight(c: Context) {
            val at = LocalDate.now().plusDays(1).atTime(0, 1).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
            c.getSystemService(AlarmManager::class.java).set(AlarmManager.RTC, at, alarmIntent(c, WIDGET, 4))
        }

        suspend fun handle(app: App, action: String?) = when (action) {
            TEST -> app.reminders.showTest()
            WIDGET -> NextDateWidget.refresh(app)
            else -> app.reminders.check()
        }

        fun startDailyCheck(c: Context) = WorkManager.getInstance(c).enqueueUniquePeriodicWork(
            "daily-check", ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<DailyCheck>(1, TimeUnit.DAYS).build())
    }
}

/** Our own alarms, plus restart, app update, clock change and time zone change. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as App
        val done = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                Reminders.handle(app, intent.action)
            } finally { done.finish() }
        }
    }
}

class DailyCheck(c: Context, p: WorkerParameters) : CoroutineWorker(c, p) {
    override suspend fun doWork(): Result { (applicationContext as App).reminders.check(); return Result.success() }
}
