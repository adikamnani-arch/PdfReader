package com.personal.pdfreader

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.io.File
import java.util.Locale

class MergeActivity : Activity() {

    private class Src(val uri: Uri, val name: String, val size: Long)

    private val items = ArrayList<Src>()
    private lateinit var list: RecyclerView
    private lateinit var nameEt: EditText
    private lateinit var mergeBtn: Button
    private lateinit var hint: TextView
    private val adapter = RowAdapter()
    private val reqAdd = 1

    private fun dp(x: Int): Int = (x * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        val p = intent.getStringExtra("path")
        if (p != null) addUri(Uri.fromFile(File(p))) else pick()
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
        title.text = "Merge PDFs"
        title.textSize = 20f
        title.setTypeface(null, Typeface.BOLD)
        top.addView(title)
        root.addView(top)

        hint = TextView(this)
        hint.textSize = 13f
        hint.setTextColor(Color.GRAY)
        hint.setPadding(dp(20), dp(4), dp(20), dp(8))
        root.addView(hint)

        list = RecyclerView(this)
        list.layoutManager = LinearLayoutManager(this)
        list.adapter = adapter
        root.addView(list, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        val add = Button(this)
        add.text = "+ Add files"
        add.isAllCaps = false
        add.setOnClickListener { pick() }
        val alp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        alp.setMargins(dp(16), dp(4), dp(16), 0)
        root.addView(add, alp)

        nameEt = EditText(this)
        nameEt.setText("Merged.pdf")
        nameEt.hint = "Naam"
        nameEt.isSingleLine = true
        val nlp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        nlp.setMargins(dp(20), dp(4), dp(20), 0)
        root.addView(nameEt, nlp)

        mergeBtn = Button(this)
        mergeBtn.isAllCaps = false
        mergeBtn.setTextColor(Color.WHITE)
        mergeBtn.textSize = 16f
        val bg = GradientDrawable()
        bg.setColor(Color.parseColor("#D32F2F"))
        bg.cornerRadius = dp(26).toFloat()
        mergeBtn.background = bg
        mergeBtn.setOnClickListener { doMerge() }
        val mlp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52))
        mlp.setMargins(dp(16), dp(8), dp(16), dp(16))
        root.addView(mergeBtn, mlp)

        setContentView(root)
        updateUi()
    }

    private fun updateUi() {
        hint.text = if (items.isEmpty()) "Files chuno. Wo upar se neeche ke kram mein judengi." else "Upar se neeche ke kram mein judengi. \u25B2 \u25BC se kram badlo."
        mergeBtn.text = "Merge " + items.size + " files"
        mergeBtn.alpha = if (items.size >= 2) 1f else 0.5f
    }

    private fun pick() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE)
        i.type = "application/pdf"
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        startActivityForResult(i, reqAdd)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != reqAdd || resultCode != RESULT_OK || data == null) return
        val cd = data.clipData
        if (cd != null) {
            for (i in 0 until cd.itemCount) addUri(cd.getItemAt(i).uri)
        } else {
            val u = data.data
            if (u != null) addUri(u)
        }
    }

    private fun addUri(u: Uri) {
        items.add(Src(u, PdfOps.nameOf(this, u), PdfOps.sizeOf(this, u)))
        adapter.notifyDataSetChanged()
        updateUi()
    }

    private fun fmt(b: Long): String = when {
        b >= 1048576 -> String.format(Locale.US, "%.2f MB", b / 1048576.0)
        b >= 1024 -> String.format(Locale.US, "%.1f KB", b / 1024.0)
        else -> b.toString() + " B"
    }

    private fun doMerge() {
        if (items.size < 2) {
            Toast.makeText(this, "Kam se kam 2 files chuno", Toast.LENGTH_SHORT).show()
            return
        }
        var name = nameEt.text.toString().trim().replace("/", "")
        if (name.isEmpty()) name = "Merged.pdf"
        if (!name.endsWith(".pdf", true)) name += ".pdf"
        val uris = items.map { it.uri }
        PdfOps.runInBg(this, "Merge ho raha hai...", { PdfOps.merge(this, uris, name) }) { f ->
            if (f != null) {
                Toast.makeText(this, "Ban gayi: Documents/PDF Reader/" + f.name, Toast.LENGTH_LONG).show()
                val i = Intent(this, ViewerActivity::class.java)
                i.putExtra("path", f.absolutePath)
                startActivity(i)
                finish()
            } else {
                AlertDialog.Builder(this)
                    .setTitle("Merge nahi ho paya")
                    .setMessage("Koi PDF password wali ya kharab ho sakti hai. Usse hatake dobara try karo.")
                    .setPositiveButton("OK", null)
                    .show()
            }
        }
    }

    private fun swap(a: Int, b: Int) {
        if (a < 0 || b < 0 || a >= items.size || b >= items.size) return
        val t = items[a]
        items[a] = items[b]
        items[b] = t
        adapter.notifyDataSetChanged()
    }

    private fun remove(p: Int) {
        if (p < 0 || p >= items.size) return
        items.removeAt(p)
        adapter.notifyDataSetChanged()
        updateUi()
    }

    private inner class RowAdapter : RecyclerView.Adapter<RowAdapter.VH>() {
        inner class VH(
            v: View,
            val num: TextView,
            val name: TextView,
            val meta: TextView,
            val up: TextView,
            val down: TextView,
            val del: TextView
        ) : RecyclerView.ViewHolder(v)

        override fun getItemCount(): Int = items.size

        private fun act(t: String): TextView {
            val v = TextView(this@MergeActivity)
            v.text = t
            v.textSize = 20f
            v.setPadding(dp(10), dp(8), dp(10), dp(8))
            return v
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val row = LinearLayout(parent.context)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(dp(12), dp(10), dp(4), dp(10))
            val bg = GradientDrawable()
            bg.setColor(Color.WHITE)
            bg.cornerRadius = dp(14).toFloat()
            row.background = bg
            val lp = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.setMargins(dp(16), dp(4), dp(16), dp(4))
            row.layoutParams = lp

            val num = TextView(parent.context)
            num.gravity = Gravity.CENTER
            num.textSize = 13f
            num.setTypeface(null, Typeface.BOLD)
            val nbg = GradientDrawable()
            nbg.shape = GradientDrawable.OVAL
            nbg.setColor(Color.parseColor("#EDEDF2"))
            num.background = nbg
            row.addView(num, LinearLayout.LayoutParams(dp(28), dp(28)))

            val col = LinearLayout(parent.context)
            col.orientation = LinearLayout.VERTICAL
            val clp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            clp.setMargins(dp(12), 0, dp(4), 0)
            val name = TextView(parent.context)
            name.textSize = 15f
            name.maxLines = 2
            name.ellipsize = TextUtils.TruncateAt.END
            val meta = TextView(parent.context)
            meta.textSize = 12f
            meta.setTextColor(Color.GRAY)
            col.addView(name)
            col.addView(meta)
            row.addView(col, clp)

            val up = act("\u25B2")
            val down = act("\u25BC")
            val del = act("\u2715")
            row.addView(up)
            row.addView(down)
            row.addView(del)
            return VH(row, num, name, meta, up, down, del)
        }

        override fun onBindViewHolder(h: VH, position: Int) {
            val s = items[position]
            h.num.text = (position + 1).toString()
            h.name.text = s.name
            h.meta.text = fmt(s.size)
            h.up.setOnClickListener { swap(h.bindingAdapterPosition, h.bindingAdapterPosition - 1) }
            h.down.setOnClickListener { swap(h.bindingAdapterPosition, h.bindingAdapterPosition + 1) }
            h.del.setOnClickListener { remove(h.bindingAdapterPosition) }
        }
    }
}
