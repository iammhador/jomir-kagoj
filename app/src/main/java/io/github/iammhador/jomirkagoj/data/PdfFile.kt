package io.github.iammhador.jomirkagoj.data

import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.os.ParcelFileDescriptor
import java.io.File

/** The only place that opens a PDF for reading. */
object PdfFile {
    /** Opened after a refused PDF and never closed, see [open]. */
    private val held = mutableListOf<PdfRenderer>()

    /** Runs [use] with the open PDF. Throws when the PDF is locked or broken. */
    fun <T> open(f: File, use: (PdfRenderer) -> T): T {
        val r = try { renderer(f) } catch (e: Exception) { if (Build.VERSION.SDK_INT < 31) balance(f.parentFile!!); throw e }
        return r.use(use)
    }

    private fun renderer(f: File): PdfRenderer {
        val fd = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
        return try { PdfRenderer(fd) } catch (e: Exception) { fd.close(); throw e } // the renderer closes it by itself later
    }

    /**
     * Old Android counts how many PDFs are open. A refused one is taken off that count twice, the second time when memory is
     * cleaned up. The count is then wrong, and the next good PDF closes the whole app. One extra open PDF makes the count right again.
     */
    @Synchronized private fun balance(dir: File) {
        val t = File.createTempFile("empty", ".pdf", dir)
        try {
            val d = PdfDocument()
            try { d.finishPage(d.startPage(PdfDocument.PageInfo.Builder(10, 10, 1).create())); t.outputStream().use(d::writeTo) } finally { d.close() }
            held += renderer(t)
        } catch (e: java.io.IOException) { /* No room for a tiny file: nothing more can be done. */ } finally { t.delete() }
    }
}
