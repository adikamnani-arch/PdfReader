package com.personal.pdfreader

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.io.File

// reorder and delete pages of a PDF, then save as a new PDF
class OrganizeActivity : Activity() {

    private var renderer: PdfRenderer? = null
    private var pfd: ParcelFileDescriptor? = null
    private lateinit var src: Uri
    private var baseName = "document"
    private val order = ArrayList<Int>()
    private var total = 0
    private lateinit var list: RecyclerView
    private lateinit var info: TextView
    private val adapter = PageAdapter()

    private fun dp(x: Int): Int = (x * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val p = intent.getStringExtra("path")
        if (p != null) {
            src = Uri.fromFile(File(p))
            baseName = File(p).nameWithoutExtension
        } else {
            val d = intent.data
            if (d == null) {
                finish()
                return
            }
            src = d
            baseName = PdfOps.nameOf(this, d).removeSuffix(".pdf")
        }
        try {
            val d = contentResolver.openFileDescriptor(src, "r")
            if (d == null) {
                finish()
                return
            }
            pfd = d
            val r = PdfRenderer(d)
            renderer = r
            total = r.pageCount
        } catch (e: Exception) {
            Toast.makeText(this, "PDF nahi khul saki (password ya kharab file?)", Toast.LENGTH_LONG).show()
            finish()
            return
        }
        for (i in 0 until total) order.add(i)
        buildUi()
    }

    override fun onDestroy() {
        super.onDestroy()
        try { renderer?.close() } catch (e: Exception) { }
        try { pfd?.close() } catch (e: Exception) { }
    }

    private fun buildUi() {
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(Color.parseColor("#F6F6F8"))

        val top = LinearLayout(this)
        top.orientation = LinearLayout.HORIZONTAL
        top.gravity = Gravity.CENTER_VERTICAL
        top.setPadding(dp(4), dp(4), dp(12), 0)
        val back = Button(this)
        back.text = "\u2190"
        back.textSize = 18f
        back.setBackgroundColor(Color.TRANSPARENT)
        back.setOnClickListener { finish() }
        top.addView(back)
        val title = TextView(this)
        title.text = "Pages badlo ya hatao"
        title.textSize = 20f
        title.setTypeface(null, Typeface.BOLD)
        top.addView(title)
        root.addView(top)

        info = TextView(this)
        info.textSize = 13f
        info.setTextColor(Color.GRAY)
        info.setPadding(dp(20), dp(4), dp(20), dp(8))
        root.addView(info)

        list = RecyclerView(this)
        list.layoutManager = LinearLayoutManager(this)
        list.adapter = adapter
        root.addView(list, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        val cb = object : ItemTouchHelper.SimpleCallback(ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0) {
            override fun onMove(
                rv: RecyclerView,
                vh: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ): Boolean {
                val a = vh.bindingAdapterPosition
                val b = target.bindingAdapterPosition
                if (a < 0 || b < 0) return false
                val t = order.removeAt(a)
                order.add(b, t)
                adapter.notifyItemMoved(a, b)
                return true
            }

            override fun onSwiped(vh: RecyclerView.ViewHolder, direction: Int) {}

            override fun clearView(rv: RecyclerView, vh: RecyclerView.ViewHolder) {
                super.clearView(rv, vh)
                adapter.notifyDataSetChanged()
            }
        }
        ItemTouchHelper(cb).attachToRecyclerView(list)

        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.setPadding(dp(16), dp(8), dp(16), dp(16))
        val reset = Button(this)
        reset.text = "Reset"
        reset.isAllCaps = false
        reset.setOnClickListener {
            order.clear()
            for (i in 0 until total) order.add(i)
            adapter.notifyDataSetChanged()
            updateInfo()
        }
        bar.addView(reset, LinearLayout.LayoutParams(0, dp(52), 1f))
        val save = Button(this)
        save.text = "Save as new PDF"
        save.isAllCaps = false
        save.setTextColor(Color.WHITE)
        val bg = GradientDrawable()
        bg.setColor(Color.parseColor("#D32F2F"))
        bg.cornerRadius = dp(26).toFloat()
        save.background = bg
        save.setOnClickListener { doSave() }
        val slp = LinearLayout.LayoutParams(0, dp(52), 2f)
        slp.setMargins(dp(12), 0, 0, 0)
        bar.addView(save, slp)
        root.addView(bar)

        setContentView(root)
        updateInfo()
    }

    private fun updateInfo() {
        info.text = order.size.toString() + " pages (" + total + " mein se). Page ko lamba dabake khincho, ya \u25B2 \u25BC aur \u2715 use karo."
    }

    private fun doSave() {
        if (order.isEmpty()) {
            Toast.makeText(this, "Kam se kam ek page rakho", Toast.LENGTH_SHORT).show()
            return
        }
        val pages = ArrayList(order)
        PdfOps.runInBg(this, "Save ho raha hai...", { PdfOps.extractPages(this, src, pages, baseName + "_edited.pdf") }) { f ->
            if (f != null) {
                Toast.makeText(this, "Ban gayi: Documents/PDF Reader/" + f.name, Toast.LENGTH_LONG).show()
                val i = Intent(this, ViewerActivity::class.java)
                i.putExtra("path", f.absolutePath)
                startActivity(i)
                finish()
            } else {
                AlertDialog.Builder(this)
                    .setTitle("Save nahi ho paya")
                    .setMessage("PDF password wali ya kharab ho sakti hai.")
                    .setPositiveButton("OK", null)
                    .show()
            }
        }
    }

    private fun swap(a: Int, b: Int) {
        if (a < 0 || b < 0 || a >= order.size || b >= order.size) return
        val t = order[a]
        order[a] = order[b]
        order[b] = t
        adapter.notifyDataSetChanged()
    }

    private fun remove(p: Int) {
        if (p < 0 || p >= order.size) return
        if (order.size <= 1) {
            Toast.makeText(this, "Kam se kam ek page rakhna hoga", Toast.LENGTH_SHORT).show()
            return
        }
        order.removeAt(p)
        adapter.notifyDataSetChanged()
        updateInfo()
    }

    private inner class PageAdapter : RecyclerView.Adapter<PageAdapter.VH>() {
        inner class VH(
            v: View,
            val thumb: ImageView,
            val title: TextView,
            val sub: TextView,
            val up: TextView,
            val down: TextView,
            val del: TextView
        ) : RecyclerView.ViewHolder(v)

        override fun getItemCount(): Int = order.size

        private fun act(t: String): TextView {
            val v = TextView(this@OrganizeActivity)
            v.text = t
            v.textSize = 20f
            v.setPadding(dp(10), dp(8), dp(10), dp(8))
            return v
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val row = LinearLayout(parent.context)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(dp(12), dp(8), dp(4), dp(8))
            val bg = GradientDrawable()
            bg.setColor(Color.WHITE)
            bg.cornerRadius = dp(14).toFloat()
            row.background = bg
            val lp = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.setMargins(dp(16), dp(4), dp(16), dp(4))
            row.layoutParams = lp

            val thumb = ImageView(parent.context)
            thumb.scaleType = ImageView.ScaleType.FIT_CENTER
            thumb.setBackgroundColor(Color.parseColor("#EDEDF2"))
            row.addView(thumb, LinearLayout.LayoutParams(dp(72), dp(100)))

            val col = LinearLayout(parent.context)
            col.orientation = LinearLayout.VERTICAL
            val clp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            clp.setMargins(dp(14), 0, dp(4), 0)
            val title = TextView(parent.context)
            title.textSize = 16f
            title.setTypeface(null, Typeface.BOLD)
            val sub = TextView(parent.context)
            sub.textSize = 12f
            sub.setTextColor(Color.GRAY)
            col.addView(title)
            col.addView(sub)
            row.addView(col, clp)

            val up = act("\u25B2")
            val down = act("\u25BC")
            val del = act("\u2715")
            row.addView(up)
            row.addView(down)
            row.addView(del)
            return VH(row, thumb, title, sub, up, down, del)
        }

        override fun onBindViewHolder(h: VH, position: Int) {
            val r = renderer ?: return
            val idx = order[position]
            h.title.text = "Page " + (position + 1)
            h.sub.text = if (idx != position) "Asli page " + (idx + 1) else ""
            try {
                synchronized(r) {
                    val page = r.openPage(idx)
                    val w = 180
                    val hh = (w.toFloat() * page.height / page.width).toInt().coerceAtLeast(1)
                    val bmp = Bitmap.createBitmap(w, hh, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    page.close()
                    h.thumb.setImageBitmap(bmp)
                }
            } catch (e: Exception) {
                h.thumb.setImageDrawable(null)
            }
            h.up.setOnClickListener { swap(h.bindingAdapterPosition, h.bindingAdapterPosition - 1) }
            h.down.setOnClickListener { swap(h.bindingAdapterPosition, h.bindingAdapterPosition + 1) }
            h.del.setOnClickListener { remove(h.bindingAdapterPosition) }
        }
    }
}
