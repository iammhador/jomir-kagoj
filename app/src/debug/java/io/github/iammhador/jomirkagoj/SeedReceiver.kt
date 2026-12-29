package io.github.iammhador.jomirkagoj

import android.content.*
import android.graphics.*
import io.github.iammhador.jomirkagoj.data.*
import kotlinx.coroutines.*
import java.time.LocalDate

/** Debug builds only: fills the app with an invented family. adb shell am broadcast -n <id>/<class> [--ez easy true] [--ez empty true] */
class SeedReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val app = c.applicationContext as App; val done = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            app.db.clearAllTables(); val d = app.db.dao(); val t = LocalDate.now()
            app.settings.update { Prefs(onboarded = true, easy = i.getBooleanExtra("easy", false)) }
            if (!i.getBooleanExtra("empty", false)) {
                val land = Property(kind = "land", how = "inherited", area = "other", name = "দাদার জমি", amount = "১২", unit = "katha", created = 1)
                val house = Property(kind = "house", how = "bought", area = "dhaka", name = "আমাদের বাড়ি", created = 2)
                val flat = Property(kind = "flat", how = "bought", area = "dhaka", name = "মিরপুরের ফ্ল্যাট", created = 3)
                val shop = Property(kind = "dokan", how = "rented", area = "other", name = "বাজারের দোকান", created = 4)
                listOf(land, house, flat, shop).forEach { d.save(it) }
                val khatian = Paper(propertyId = land.id, slot = "khatian-last", term = "khatian", state = "have", original = "লাল ফাইল", details = """{"khatianNo":"০০০","dag":"০০০"}""")
                d.save(khatian); d.save(Paper(propertyId = land.id, slot = "dakhila", term = "dakhila", state = "have", original = "আলমারি"))
                val w = app.content.wanted("flat", "bought", "dhaka"); w.needed.forEach { d.save(Paper(propertyId = flat.id, slot = it.key, term = it.term, state = "have")) }
                app.content.wanted("house", "bought", "dhaka").needed.drop(1).forEach { d.save(Paper(propertyId = house.id, slot = it.key, term = it.term, state = "have")) }
                val pic = Bitmap.createBitmap(900, 1270, Bitmap.Config.ARGB_8888).apply { val cv = Canvas(this); cv.drawColor(0xFFF6F1E2.toInt()); val p = Paint().apply { color = 0xFF31506B.toInt(); textSize = 60f }; cv.drawText("SAMPLE / নমুনা", 220f, 160f, p); for (n in 0..14) cv.drawRect(90f, 240f + n * 62, 810f - (n % 4) * 60, 252f + n * 62, p) }
                val a = Attachment(paperId = khatian.id, mime = "image/jpeg"); app.vault.put(a.id, java.io.ByteArrayOutputStream().also { pic.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()); d.save(a)
                listOf(Triple("দাদা", "unknown", "১৯৬২"), Triple("বাবা", "inherited", "১৯৮৮"), Triple("আমরা চার ভাইবোন", "inherited", "২০২৪")).forEachIndexed { n, (p, h, y) -> d.save(Step(propertyId = land.id, position = n, person = p, how = h, year = y)) }
                d.save(Reminder(propertyId = land.id, rule = "landtax", title = "খাজনা দেওয়ার শেষ দিন", due = t.plusDays(12), yearly = true)); d.save(Reminder(propertyId = shop.id, rule = "tradelicence", title = "ট্রেড লাইসেন্স নবায়ন", due = t.plusDays(95)))
            }
            app.reminders.check(); done.finish()
        }
    }
}
