package com.xdroid.app

import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

const val MATCH = -1
const val WRAP = -2

class MenuItem(val icon: Int, val label: String, val danger: Boolean = false, val action: () -> Unit)

/** সব UI কম্পোনেন্ট এখান থেকে বানানো হয়, তাই থিম/রেডিয়াস এক জায়গা থেকে কন্ট্রোল হয়। */
class Ui(val ctx: Context, val p: Prefs) {

    fun dp(v: Int): Int = (v * ctx.resources.displayMetrics.density + 0.5f).toInt()

    /** হালকা ধূসর টেক্সট */
    val dim: Int get() = (p.text and 0xFFFFFF) or 0x99000000.toInt()

    /** পাতলা বর্ডার রঙ */
    val line: Int get() = (p.text and 0xFFFFFF) or 0x22000000

    val danger: Int get() = 0xFFFF5252.toInt()

    fun isLight(c: Int): Boolean =
        (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)) > 150

    fun textOn(c: Int): Int = if (isLight(c)) Color.BLACK else Color.WHITE

    fun rect(fill: Int, stroke: Int = 0, strokeDp: Int = 0): GradientDrawable {
        val d = GradientDrawable()
        d.setColor(fill)
        d.cornerRadius = dp(p.radius).toFloat()
        if (strokeDp > 0) d.setStroke(dp(strokeDp), stroke)
        return d
    }

    fun ripple(base: GradientDrawable): RippleDrawable =
        RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), base, null)

    fun vbox(): LinearLayout {
        val l = LinearLayout(ctx)
        l.orientation = LinearLayout.VERTICAL
        return l
    }

    fun hbox(): LinearLayout {
        val l = LinearLayout(ctx)
        l.orientation = LinearLayout.HORIZONTAL
        l.gravity = Gravity.CENTER_VERTICAL
        return l
    }

    fun lp(w: Int, h: Int, weight: Float = 0f, margin: Int = 0): LinearLayout.LayoutParams {
        val l = LinearLayout.LayoutParams(w, h, weight)
        l.setMargins(dp(margin), dp(margin), dp(margin), dp(margin))
        return l
    }

    // ---------- আইকন ----------
    fun icon(res: Int, color: Int = p.text): Drawable {
        val d = ctx.getDrawable(res)!!.mutate()
        d.setTint(color)
        return d
    }

    fun iconView(res: Int, color: Int = p.text, sizeDp: Int = 22): ImageView {
        val v = ImageView(ctx)
        v.setImageDrawable(icon(res, color))
        v.layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
        return v
    }

    fun iconBtn(res: Int, tint: Int = p.text, onClick: () -> Unit): ImageView {
        val v = ImageView(ctx)
        v.setImageDrawable(icon(res, tint))
        v.scaleType = ImageView.ScaleType.CENTER
        v.background = ripple(rect(0))
        v.setOnClickListener { onClick() }
        return v
    }

    // ---------- টেক্সট ----------
    fun label(t: String, size: Float = 14f, color: Int = p.text, bold: Boolean = false): TextView {
        val v = TextView(ctx)
        v.text = t
        v.textSize = size
        v.setTextColor(color)
        if (bold) v.setTypeface(v.typeface, Typeface.BOLD)
        return v
    }

    fun sectionTitle(t: String): TextView {
        val v = label(t.uppercase(), 11f, p.accent, true)
        v.letterSpacing = 0.1f
        v.setPadding(dp(4), dp(18), 0, dp(8))
        return v
    }

    // ---------- বাটন ----------
    fun button(text: String, filled: Boolean = true, iconRes: Int = 0, onClick: () -> Unit): Button {
        val b = Button(ctx)
        b.text = text
        b.isAllCaps = false
        b.textSize = 13f
        b.stateListAnimator = null
        b.minHeight = 0
        b.minimumHeight = 0
        b.minWidth = 0
        b.minimumWidth = 0
        b.setPadding(dp(14), dp(9), dp(14), dp(9))
        val fg = if (filled) textOn(p.accent) else p.text
        b.setTextColor(fg)
        b.background = if (filled) ripple(rect(p.accent)) else ripple(rect(0, line, 1))
        if (iconRes != 0) {
            b.setCompoundDrawablesWithIntrinsicBounds(icon(iconRes, fg), null, null, null)
            b.compoundDrawablePadding = dp(6)
        }
        b.setOnClickListener { onClick() }
        return b
    }


    fun key(text: String, onClick: () -> Unit): Button {
        val b = Button(ctx)
        b.text = text
        b.isAllCaps = false
        b.textSize = 14f
        b.typeface = Typeface.MONOSPACE
        b.stateListAnimator = null
        b.minHeight = 0
        b.minimumHeight = 0
        b.minWidth = dp(36)
        b.minimumWidth = dp(36)
        b.setPadding(dp(8), dp(7), dp(8), dp(7))
        b.setTextColor(p.text)
        b.background = ripple(rect(p.surface))
        b.setOnClickListener { onClick() }
        return b
    }

    fun chip(text: String, selected: Boolean = false, onClick: () -> Unit): TextView {
        val v = label(text, 12f, if (selected) textOn(p.accent) else p.text, selected)
        v.setPadding(dp(12), dp(7), dp(12), dp(7))
        v.background = if (selected) ripple(rect(p.accent)) else ripple(rect(0, p.accent, 1))
        v.setOnClickListener { onClick() }
        return v
    }

    fun edit(hint: String, text: String = ""): EditText {
        val e = EditText(ctx)
        e.setText(text)
        e.hint = hint
        e.setTextColor(p.text)
        e.setHintTextColor(dim)
        e.textSize = 14f
        e.background = rect(p.bg, line, 1)
        e.setPadding(dp(12), dp(10), dp(12), dp(10))
        return e
    }

    fun card(): LinearLayout {
        val c = vbox()
        c.background = rect(p.surface, line, 1)
        c.setPadding(dp(14), dp(12), dp(14), dp(12))
        return c
    }

    fun switchRow(title: String, sub: String, initial: Boolean, onChange: (Boolean) -> Unit): LinearLayout {
        val row = hbox()
        row.setPadding(dp(2), dp(8), dp(2), dp(8))
        val col = vbox()
        col.addView(label(title, 14f))
        if (sub.isNotEmpty()) col.addView(label(sub, 11f, dim))
        row.addView(col, lp(0, WRAP, 1f))
        val sw = Switch(ctx)
        sw.isChecked = initial
        val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        sw.thumbTintList = ColorStateList(states, intArrayOf(p.accent, 0xFF9E9E9E.toInt()))
        sw.trackTintList = ColorStateList(states, intArrayOf((p.accent and 0xFFFFFF) or 0x66000000, 0x44888888))
        sw.setOnCheckedChangeListener { _, c -> onChange(c) }
        row.addView(sw, lp(WRAP, WRAP))
        return row
    }

    fun t(key: String): String = L.t(key)

    val codeFont: Typeface get() = FontUtil.load(ctx, p)

    fun toast(msg: String) {
        Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
    }

    // ---------- নিজস্ব বটম-শিট ডায়ালগ ----------
    fun sheet(title: String, keyboard: Boolean = false): Sheet = Sheet(this, title, keyboard)

    fun menu(title: String, items: List<MenuItem>) {
        val s = sheet(title)
        for (m in items) {
            val c = if (m.danger) danger else p.text
            val row = hbox()
            row.setPadding(dp(6), dp(13), dp(6), dp(13))
            row.background = ripple(rect(0))
            row.addView(iconView(m.icon, if (m.danger) danger else p.accent, 22))
            val l = label(m.label, 15f, c)
            l.setPadding(dp(16), 0, 0, 0)
            row.addView(l, lp(0, WRAP, 1f))
            row.setOnClickListener {
                s.dismiss()
                m.action()
            }
            s.body.addView(row, lp(MATCH, WRAP))
        }
        s.show()
    }

    fun prompt(title: String, hint: String, initial: String, ok: String = L.t("ok"), onOk: (String) -> Unit) {
        val s = sheet(title, true)
        val e = edit(hint, initial)
        e.setSingleLine(true)
        e.imeOptions = EditorInfo.IME_ACTION_DONE
        s.body.addView(e, lp(MATCH, WRAP))
        val row = hbox()
        row.gravity = Gravity.END
        row.setPadding(0, dp(12), 0, 0)
        fun go() {
            s.dismiss()
            onOk(e.text.toString().trim())
        }
        row.addView(button(t("cancel"), false) { s.dismiss() }, lp(WRAP, WRAP, 0f, 3))
        row.addView(button(ok) { go() }, lp(WRAP, WRAP, 0f, 3))
        e.setOnEditorActionListener { _, _, _ ->
            go()
            true
        }
        s.body.addView(row, lp(MATCH, WRAP))
        s.show()
        e.requestFocus()
        e.setSelection(e.text.length)
    }

    fun confirm(msg: String, yes: String = L.t("ok"), onYes: () -> Unit) {
        val s = sheet("")
        s.body.addView(label(msg, 15f), lp(MATCH, WRAP))
        val row = hbox()
        row.gravity = Gravity.END
        row.setPadding(0, dp(16), 0, 0)
        row.addView(button(t("cancel"), false) { s.dismiss() }, lp(WRAP, WRAP, 0f, 3))
        row.addView(button(yes) {
            s.dismiss()
            onYes()
        }, lp(WRAP, WRAP, 0f, 3))
        s.body.addView(row, lp(MATCH, WRAP))
        s.show()
    }
}

class Sheet(private val ui: Ui, title: String, keyboard: Boolean) {
    private val dialog = Dialog(ui.ctx, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar)
    val body: LinearLayout = ui.vbox()

    init {
        val outer = FrameLayout(ui.ctx)
        outer.setPadding(ui.dp(10), ui.dp(10), ui.dp(10), ui.dp(10))
        val card = ui.vbox()
        card.background = ui.rect(ui.p.surface, ui.line, 1)
        card.setPadding(ui.dp(16), ui.dp(14), ui.dp(16), ui.dp(14))
        if (title.isNotEmpty()) {
            val t = ui.label(title, 16f, ui.p.text, true)
            t.setPadding(0, 0, 0, ui.dp(8))
            card.addView(t)
        }
        val sc = MaxHeightScroll(ui.ctx, (ui.ctx.resources.displayMetrics.heightPixels * 0.62f).toInt())
        sc.addView(body, FrameLayout.LayoutParams(MATCH, WRAP))
        card.addView(sc, ui.lp(MATCH, WRAP))
        outer.addView(card, FrameLayout.LayoutParams(MATCH, WRAP))
        dialog.setContentView(outer)
        val w = dialog.window
        if (w != null) {
            w.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            w.setGravity(Gravity.BOTTOM)
            w.setLayout(MATCH, WRAP)
            var mode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
            if (keyboard) mode = mode or WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE
            w.setSoftInputMode(mode)
        }
    }

    fun show() = dialog.show()
    fun dismiss() = dialog.dismiss()
}
