package io.github.iammhador.jomirkagoj

import android.app.Application
import io.github.iammhador.jomirkagoj.backup.Backups
import io.github.iammhador.jomirkagoj.data.*
import io.github.iammhador.jomirkagoj.domain.Content
import io.github.iammhador.jomirkagoj.reminders.Reminders

class App : Application() {
    val db by lazy { AppDatabase.open(this) { settings.markDamaged() } }
    val settings by lazy { Settings(this) }
    val vault by lazy { Vault(this) }
    val content by lazy { Content(asset("terms"), asset("lists"), asset("deadlines")) }
    private fun asset(n: String) = assets.open("content/$n.json").use { it.readBytes().decodeToString() }
    val reminders by lazy { Reminders(this) }
    val backups by lazy { Backups(this) }

    override fun onCreate() {
        super.onCreate()
        Reminders.channel(androidx.core.content.ContextCompat.getContextForLanguage(this))
        Reminders.startDailyCheck(this)
        kotlin.concurrent.thread { try { backups.discardOld() } catch (e: Exception) { } }
    }
}
