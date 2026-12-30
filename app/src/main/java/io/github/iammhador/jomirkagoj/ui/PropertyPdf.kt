package io.github.iammhador.jomirkagoj.ui

import android.graphics.*
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import io.github.iammhador.jomirkagoj.App
import io.github.iammhador.jomirkagoj.R
import io.github.iammhador.jomirkagoj.data.*
import io.github.iammhador.jomirkagoj.domain.*
import kotlinx.coroutines.flow.first
import java.io.File
import java.time.LocalDate

class TooManyPagesException : Exception()

/** One property as a neat A4 file: a list first, then every photo on its own page. */
class PropertyPdf(private val app: App) {
    private val c = ContextCompat.getContextForLanguage(app)
    private val bold = ResourcesCompat.getFont(app, R.font.baloo_bold); private val plain = ResourcesCompat.getFont(app, R.font.noto_regular)
    private val W = 595; private val H = 842; private val M = 42

    /** True when a very long PDF was not put in whole. */
    var cut = false; private set

    suspend fun make(id: String, slots: Set<String>, story: Boolean, lang: String): Uri {
        val dao = app.db.dao(); val say = Say(lang)
        val d = Snapshot(dao.properties().first(), dao.papers().first(), dao.attachments().first(), dao.steps().first())
        val p = d.properties.first { it.id == id }; val w = app.content.wanted(p.kind, p.how, p.area)
        val order = (w.all.map { it.key } + d.papers.map { it.slot }).distinct().filter { it in slots }
        fun name(slot: String): String = d.rows(id, slot).firstOrNull()?.name?.ifBlank { null } ?: w.all.firstOrNull { it.key == slot }?.let { app.content.itemName(it, lang) } ?: app.content.termOf(slot)?.name?.say(lang) ?: c.getString(R.string.other_paper)
        val doc = PdfDocument()
        try {
            val t = Writer(doc, say)
            t.write(p.name, 24f, bold)
            t.write(listOf(c.getString(kindNames.getValue(p.kind)), c.getString(howNames[p.how] ?: R.string.how_unknown)).joinToString(" · "), 13f)
            if (p.amount.isNotBlank()) t.write(c.getString(R.string.amount_title) + ": " + p.amount + " " + c.getString(unitNames[p.unit] ?: R.string.unit_other), 13f)
            t.write(c.getString(R.string.pdf_made, say.date(LocalDate.now())), 11f, colour = 0xFF4B625A.toInt()); t.gap(10f)
            order.forEachIndexed { i, s ->
                val r = d.rows(id, s).firstOrNull() ?: return@forEachIndexed
                t.write(say.number(i + 1) + ". " + name(s), 16f, bold)
                val facts = fieldNames.keys.mapNotNull { f -> r.detail(f).ifBlank { null }?.let { c.getString(fieldNames.getValue(f)) + ": " + it } } + listOfNotNull(r.date?.let { c.getString(R.string.paper_date) + ": " + say.date(it) })
                if (facts.isNotEmpty()) t.write(facts.joinToString("   "), 12f)
                if (d.files(d.rows(id, s)).isEmpty()) t.write(c.getString(R.string.pdf_no_photo), 12f, colour = 0xFF4B625A.toInt())
                t.gap(6f)
            }
            val steps = d.steps.filter { it.propertyId == id }
            if (story && steps.isNotEmpty()) { t.gap(8f); t.write(c.getString(R.string.story), 18f, bold); steps.forEachIndexed { i, s -> t.write(say.number(i + 1) + ". " + listOf(s.person, c.getString(howNames[s.how] ?: R.string.how_unknown), s.year, s.notes).filter { it.isNotBlank() }.joinToString(", "), 12f) } }
            t.gap(12f); t.write(c.getString(R.string.pdf_note), 13f, bold)
            // Android keeps every picture in memory until the file is written, so many pages get smaller pictures.
            val all = order.flatMap { s -> d.files(d.rows(id, s)) }
            val count = all.sumOf { a -> if (a.mime == "application/pdf") app.vault.get(a.id)?.let { b -> Pdf.open(app, b) { r -> minOf(r.pageCount, MOST) } } ?: 1 else 1 }
            val room = if (android.os.Build.VERSION.SDK_INT >= 26) 160_000_000L else Runtime.getRuntime().maxMemory() / 3
            val width = kotlin.math.sqrt(room / (count.coerceAtLeast(1) * 2.9)).toInt().coerceAtMost(1300)
            // Small print could not be read on the paper any more.
            if (width < 600) throw TooManyPagesException()
            for (s in order) for (a in d.files(d.rows(id, s))) {
                val b = app.vault.get(a.id)
                if (b == null) { t.picture(name(s), null); continue }
                if (a.mime == "application/pdf") Pdf.open(app, b) { r -> for (n in 0 until minOf(r.pageCount, MOST)) t.picture(name(s), light(Pdf.draw(r, n, width)))
                    if (r.pageCount > MOST) { cut = true; t.end(); t.write(name(s), 14f, bold); t.write(c.getString(R.string.pdf_pages_left, say.number(MOST), say.number(r.pageCount - MOST)), 13f); t.end() } } ?: t.picture(name(s), null)
                else t.picture(name(s), Vault.decode(b, (width * 1.4f).toInt())?.let(::light))
            }
            t.end()
            val dir = File(app.cacheDir, "shared").apply { mkdirs() }; val f = File(dir, "jomir-kagoj-" + newId().take(8) + ".pdf")
            try { f.outputStream().use { doc.writeTo(it) } } catch (e: Exception) { f.delete(); throw e }
            return FileProvider.getUriForFile(app, app.packageName + ".files", f)
        } finally { doc.close() }
    }

    private val MOST = 60
    /** Half the memory, and a paper looks the same. */
    private fun light(b: Bitmap): Bitmap = b.copy(Bitmap.Config.RGB_565, false)?.also { b.recycle() } ?: b

    private inner class Writer(val doc: PdfDocument, val say: Say) {
        private var page: PdfDocument.Page? = null; private var y = 0f; private var n = 0
        private fun open(): Canvas = (page ?: doc.startPage(PdfDocument.PageInfo.Builder(W, H, ++n).create()).also { page = it; y = M.toFloat() }).canvas
        fun end() { page?.let { p -> p.canvas.drawText(say.number(n), W / 2f, H - 18f, TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 10f; typeface = plain; textAlign = Paint.Align.CENTER; color = 0xFF4B625A.toInt() }); doc.finishPage(p) }; page = null }
        fun gap(h: Float) { y += h }
        @Suppress("DEPRECATION")
        fun write(s: String, size: Float, face: Typeface? = plain, colour: Int = 0xFF17302A.toInt()) {
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; typeface = face; color = colour }
            val l = StaticLayout(s, paint, W - 2 * M, Layout.Alignment.ALIGN_NORMAL, 1.1f, 2f, true)
            open()
            // Line by line, so a very long note can run over to the next page.
            for (i in 0 until l.lineCount) {
                val h = (l.getLineBottom(i) - l.getLineTop(i)).toFloat()
                if (y + h > H - M) { end(); open() }
                val cv = open(); cv.save(); cv.clipRect(0f, y, W.toFloat(), y + h); cv.translate(M.toFloat(), y - l.getLineTop(i)); l.draw(cv); cv.restore(); y += h
            }
        }
        fun picture(title: String, b: Bitmap?) {
            end(); write(title, 14f, bold); gap(6f)
            if (b == null) { write(c.getString(R.string.photo_unreadable), 12f); return }
            val k = minOf((W - 2f * M) / b.width, (H - M - 12f - y) / b.height); val w = b.width * k; val x = (W - w) / 2
            open().drawBitmap(b, null, RectF(x, y, x + w, y + b.height * k), Paint(Paint.FILTER_BITMAP_FLAG)); b.recycle(); end()
        }
    }
}
