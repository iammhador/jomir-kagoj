package io.github.iammhador.jomirkagoj.data

import android.content.Context
import android.content.SharedPreferences
import io.github.iammhador.jomirkagoj.domain.LandUnit
import io.github.iammhador.jomirkagoj.domain.ReminderPlanner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject
import java.time.LocalTime

data class Prefs(
    val onboarded: Boolean = false, val easy: Boolean = false,
    val offsets: List<Int> = ReminderPlanner.DEFAULT_OFFSETS, val minuteOfDay: Int = 9 * 60, val appLock: Boolean = false,
    val sizes: Map<String, String> = emptyMap(),
    val lastBackup: Long = 0, val changedSinceBackup: Boolean = false, val autoFolder: String? = null, val autoError: Boolean = false,
    val lastCheck: Long = 0, val nextAlarm: Long = 0, val photosMissing: Boolean = false,
    /** The database was damaged. Until the person decides, nothing old is cleaned up. */
    val dataDamaged: Boolean = false,
) { val time: LocalTime get() = LocalTime.of(minuteOfDay / 60, minuteOfDay % 60) }

/** SharedPreferences, because receivers need the values at once. */
class Settings(context: Context) {
    private val p: SharedPreferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(read())
    /** Marks this installation's own backup files. Random, and never copied to another phone. */
    val installId: String by lazy { p.getString("installId", null) ?: java.util.UUID.randomUUID().toString().take(8).also { p.edit().putString("installId", it).apply() } }
    val flow: StateFlow<Prefs> get() = state
    val now: Prefs get() = state.value

    private fun read() = Prefs(
        p.getBoolean("onboarded", false), p.getBoolean("easy", false),
        p.getString("offsets", null)?.let(::parseOffsets) ?: ReminderPlanner.DEFAULT_OFFSETS, p.getInt("minuteOfDay", 9 * 60), p.getBoolean("appLock", false),
        parseSizes(p.getString("sizes", null)),
        p.getLong("lastBackup", 0), p.getBoolean("changedSinceBackup", false), p.getString("autoFolder", null), p.getBoolean("autoError", false),
        p.getLong("lastCheck", 0), p.getLong("nextAlarm", 0), p.getBoolean("photosMissing", false), p.getBoolean("dataDamaged", false),
    )

    @Synchronized fun update(change: (Prefs) -> Prefs) {
        val n = change(state.value)
        p.edit().putBoolean("onboarded", n.onboarded).putBoolean("easy", n.easy)
            .putString("offsets", n.offsets.joinToString(",")).putInt("minuteOfDay", n.minuteOfDay).putBoolean("appLock", n.appLock)
            .putString("sizes", JSONObject(n.sizes).toString())
            .putLong("lastBackup", n.lastBackup).putBoolean("changedSinceBackup", n.changedSinceBackup).putString("autoFolder", n.autoFolder).putBoolean("autoError", n.autoError)
            .putLong("lastCheck", n.lastCheck).putLong("nextAlarm", n.nextAlarm).putBoolean("photosMissing", n.photosMissing).putBoolean("dataDamaged", n.dataDamaged).apply()
        state.value = n
    }

    /** Written at once: the app may be about to stop. */
    fun markDamaged() { update { it.copy(dataDamaged = true) }; p.edit().putBoolean("dataDamaged", true).commit() }

    /** Only choices that make sense on another phone. */
    fun export(): JSONObject = now.let { JSONObject().put("easy", it.easy).put("offsets", it.offsets.joinToString(",")).put("minuteOfDay", it.minuteOfDay).put("sizes", JSONObject(it.sizes).toString()) }
    fun import(o: JSONObject) = update { s ->
        s.copy(easy = o.optBoolean("easy", s.easy), offsets = if (o.has("offsets")) parseOffsets(o.getString("offsets")) else s.offsets,
            minuteOfDay = o.optInt("minuteOfDay", s.minuteOfDay).coerceIn(0, 1439), sizes = if (o.has("sizes")) parseSizes(o.getString("sizes")) else s.sizes)
    }
    private fun parseOffsets(s: String) = s.split(",").mapNotNull { it.trim().toIntOrNull() }.filter { it in 0..365 }.distinct().sortedDescending()
    private fun parseSizes(s: String?): Map<String, String> = try {
        val o = JSONObject(s ?: "{}"); LandUnit.LOCAL.filter { o.optString(it).isNotBlank() }.associateWith { o.getString(it) }
    } catch (e: org.json.JSONException) { emptyMap() }
}
