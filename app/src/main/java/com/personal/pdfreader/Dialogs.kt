package com.personal.pdfreader

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Bitmap
import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView

// One dialog for photos and PDF pages: preview + filter (+ page size / file format)
// onOk(filter, pageMode, rotate, format)
fun convertDialog(
    act: Activity,
    title: String,
    preview: Bitmap?,
    withPage: Boolean,
    withFormat: Boolean,
    okLabel: String,
    onOk: (Int, Int, Boolean, Int) -> Unit
) {
    val density = act.resources.displayMetrics.density
    fun dp(x: Int): Int = (x * density).toInt()

    var filter = 0
    var pageMode = 0
    var rotate = false
    var format = 0

    val sv = ScrollView(act)
    val col = LinearLayout(act)
    col.orientation = LinearLayout.VERTICAL
    col.setPadding(dp(20), dp(8), dp(20), dp(8))
    sv.addView(col)

    var pv: ImageView? = null
    if (preview != null) {
        val iv = ImageView(act)
        iv.scaleType = ImageView.ScaleType.FIT_CENTER
        iv.setBackgroundColor(Color.parseColor("#E4E4EA"))
        col.addView(iv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(220)))
        pv = iv
    }
    fun showPreview() {
        val p = preview
        val iv = pv
        if (p != null && iv != null) iv.setImageBitmap(Convert.applyFilter(p, filter))
    }
    fun label(t: String) {
        val v = TextView(act)
        v.text = t
        v.textSize = 12f
        v.setTextColor(Color.GRAY)
        v.setPadding(0, dp(14), 0, dp(4))
        col.addView(v)
    }
    fun group(opts: Array<String>, horizontal: Boolean, cb: (Int) -> Unit): RadioGroup {
        val g = RadioGroup(act)
        g.orientation = if (horizontal) RadioGroup.HORIZONTAL else RadioGroup.VERTICAL
        for (o in opts) {
            val rb = RadioButton(act)
            rb.text = o
            rb.textSize = 13f
            rb.id = View.generateViewId()
            g.addView(rb)
        }
        (g.getChildAt(0) as RadioButton).isChecked = true
        g.setOnCheckedChangeListener { grp, id -> cb(grp.indexOfChild(grp.findViewById(id))) }
        return g
    }

    label("FILTER")
    val hs = HorizontalScrollView(act)
    hs.addView(group(Convert.filterNames, true) { i ->
        filter = i
        showPreview()
    })
    col.addView(hs)

    if (withPage) {
        label("PAGE")
        col.addView(group(arrayOf("A4 Portrait", "A4 Landscape", "Same size as photo"), false) { i ->
            pageMode = i
        })
        val cb = CheckBox(act)
        cb.text = "Rotate photo to fill the page"
        cb.setOnCheckedChangeListener { _, b -> rotate = b }
        col.addView(cb)
    }
    if (withFormat) {
        label("FORMAT")
        col.addView(group(arrayOf("JPG (smaller file)", "PNG (best quality)"), true) { i ->
            format = i
        })
    }
    showPreview()

    AlertDialog.Builder(act)
        .setTitle(title)
        .setView(sv)
        .setPositiveButton(okLabel) { _, _ -> onOk(filter, pageMode, rotate, format) }
        .setNegativeButton("Cancel", null)
        .show()
}
