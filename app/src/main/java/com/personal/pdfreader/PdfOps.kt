package com.personal.pdfreader

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.OpenableColumns
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.multipdf.Splitter
import com.tom_roush.pdfbox.pdmodel.PDDocument
import java.io.File
import java.io.FileInputStream
import java.io.InputStream

// one item of the Merge list: a PDF, or a photo that is turned into a one page PDF
class MergeSrc(val uri: Uri, val isImage: Boolean, val filter: Int, val pageMode: Int, val rotate: Boolean)

object PdfOps {

    // set to true when a new file was created, so the Home list rescans
    @Volatile
    var dirty = false

    private fun init(ctx: Context) {
        PDFBoxResourceLoader.init(ctx.applicationContext)
    }

    fun fileLabel(ctx: Context, uri: Uri): String {
        var n = "file"
        try {
            ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
                val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (i >= 0 && c.moveToFirst()) n = c.getString(i)
            }
        } catch (e: Exception) { }
        if (uri.scheme == "file") n = File(uri.path ?: n).name
        return n
    }

    fun nameOf(ctx: Context, uri: Uri): String {
        var n = fileLabel(ctx, uri)
        if (!n.endsWith(".pdf", true)) n += ".pdf"
        return n
    }

    fun sizeOf(ctx: Context, uri: Uri): Long {
        var s = 0L
        try {
            if (uri.scheme == "file") {
                s = File(uri.path ?: "").length()
            } else {
                ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
                    val i = c.getColumnIndex(OpenableColumns.SIZE)
                    if (i >= 0 && c.moveToFirst()) s = c.getLong(i)
                }
            }
        } catch (e: Exception) { }
        return s
    }

    // -1 if the PDF can not be opened (password protected or damaged)
    fun pageCount(ctx: Context, uri: Uri): Int {
        var n = -1
        try {
            val d = ctx.contentResolver.openFileDescriptor(uri, "r")
            if (d != null) {
                try {
                    val r = PdfRenderer(d)
                    n = r.pageCount
                    r.close()
                } finally {
                    d.close()
                }
            }
        } catch (e: Exception) { }
        return n
    }

    fun uniqueFile(name: String): File {
        val dir = Convert.outDir()
        var f = File(dir, name)
        if (f.exists()) f = File(dir, f.nameWithoutExtension + "_" + Convert.stamp() + ".pdf")
        return f
    }

    fun merge(ctx: Context, srcs: List<MergeSrc>, outName: String): File {
        init(ctx)
        val out = uniqueFile(outName)
        val m = PDFMergerUtility()
        val streams = ArrayList<InputStream>()
        val temps = ArrayList<File>()
        try {
            for ((i, s) in srcs.withIndex()) {
                val stream: InputStream
                if (s.isImage) {
                    val tmp = File(ctx.cacheDir, "merge_" + i + "_" + System.currentTimeMillis() + ".pdf")
                    Convert.imagesToPdf(ctx, listOf(s.uri), s.filter, s.pageMode, s.rotate, tmp)
                    temps.add(tmp)
                    stream = FileInputStream(tmp)
                } else {
                    stream = ctx.contentResolver.openInputStream(s.uri) ?: throw IllegalStateException("open failed")
                }
                streams.add(stream)
                m.addSource(stream)
            }
            m.setDestinationFileName(out.absolutePath)
            m.mergeDocuments(MemoryUsageSetting.setupMainMemoryOnly())
        } finally {
            for (s in streams) {
                try { s.close() } catch (e: Exception) { }
            }
            for (t in temps) t.delete()
        }
        dirty = true
        return out
    }

    // "1-3,5,8-10" -> zero based page numbers, null if the text is wrong
    fun parseRanges(text: String, n: Int): List<Int>? {
        val out = ArrayList<Int>()
        for (part in text.split(",")) {
            val p = part.trim()
            if (p.isEmpty()) continue
            if (p.contains("-")) {
                val a = p.split("-")
                if (a.size != 2) return null
                val s = a[0].trim().toIntOrNull() ?: return null
                val e = a[1].trim().toIntOrNull() ?: return null
                if (s < 1 || e > n || s > e) return null
                for (i in s..e) out.add(i - 1)
            } else {
                val x = p.toIntOrNull() ?: return null
                if (x < 1 || x > n) return null
                out.add(x - 1)
            }
        }
        return if (out.isEmpty()) null else out
    }

    // new PDF with only these pages (zero based), in this order
    fun extractPages(ctx: Context, src: Uri, pages: List<Int>, outName: String): File {
        init(ctx)
        val input = ctx.contentResolver.openInputStream(src) ?: throw IllegalStateException("open failed")
        val doc: PDDocument = input.use { PDDocument.load(it) }
        val nd = PDDocument()
        try {
            for (i in pages) nd.importPage(doc.getPage(i))
            val out = uniqueFile(outName)
            nd.save(out)
            dirty = true
            return out
        } finally {
            try { nd.close() } catch (e: Exception) { }
            try { doc.close() } catch (e: Exception) { }
        }
    }

    // cuts the PDF into parts of k pages each, returns the folder
    fun splitEvery(ctx: Context, src: Uri, k: Int, base: String): File {
        init(ctx)
        val input = ctx.contentResolver.openInputStream(src) ?: throw IllegalStateException("open failed")
        val doc: PDDocument = input.use { PDDocument.load(it) }
        try {
            val sp = Splitter()
            sp.setSplitAtPage(k)
            val parts = sp.split(doc)
            val folder = File(Convert.outDir(), base + "_split_" + Convert.stamp())
            folder.mkdirs()
            for (i in parts.indices) {
                val p = parts[i]
                p.save(File(folder, base + "_part" + (i + 1) + ".pdf"))
                p.close()
            }
            dirty = true
            return folder
        } finally {
            try { doc.close() } catch (e: Exception) { }
        }
    }

    fun <T> runInBg(act: Activity, message: String, job: () -> T, done: (T?) -> Unit) {
        val dlg = AlertDialog.Builder(act).setMessage(message).setCancelable(false).create()
        dlg.show()
        Thread {
            var res: T? = null
            try {
                res = job()
            } catch (e: Throwable) { }
            act.runOnUiThread {
                dlg.dismiss()
                done(res)
            }
        }.start()
    }
}
