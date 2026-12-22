package com.xdroid.app

import android.graphics.Typeface
import android.text.InputType
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File
import java.util.Locale

class ConsolePage(private val act: MainActivity) {
    private val ui = act.ui
    private val p = act.prefs
    val view: LinearLayout = ui.vbox()
    private val out = TextView(act)
    private val scroll = ScrollView(act)
    private val body = ui.vbox()
    private val imgBox = ui.vbox()
    private var startMs = 0L
    private val input = EditText(act)
    private val prompt = ui.label(">>>", 14f, p.accent, true)
    private val status = ui.label(ui.t("ready"), 12f, ui.dim)
    private var more = false
    private val ansi = Regex("\u001B\\[[0-9;?]*[A-Za-z]")
    private var startNs = 0L

    init {
        view.setBackgroundColor(p.bg)

        val top = ui.hbox()
        top.setPadding(ui.dp(8), ui.dp(2), ui.dp(8), ui.dp(2))
        top.setBackgroundColor(p.surface)
        top.addView(ui.iconBtn(R.drawable.ic_play, p.accent) { act.runCurrent() }, ui.lp(ui.dp(44), ui.dp(44)))
        top.addView(ui.iconBtn(R.drawable.ic_stop, ui.danger) { stop() }, ui.lp(ui.dp(44), ui.dp(44)))
        top.addView(ui.iconBtn(R.drawable.ic_copy, p.text) {
            UiBridge.clipboardSet(out.text.toString())
            ui.toast(ui.t("copied"))
        }, ui.lp(ui.dp(44), ui.dp(44)))
        top.addView(ui.iconBtn(R.drawable.ic_clear, p.text) { out.text = "" }, ui.lp(ui.dp(44), ui.dp(44)))
        status.setPadding(ui.dp(10), 0, 0, 0)
        top.addView(status, ui.lp(0, WRAP, 1f))
        view.addView(top, ui.lp(MATCH, WRAP))

        out.typeface = ui.codeFont
        out.textSize = p.fontSize.toFloat()
        out.setTextColor(p.text)
        out.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10))
        out.setTextIsSelectable(true)
        out.text = ui.t("console_hello")
        body.addView(out)
        imgBox.setPadding(ui.dp(12), 0, ui.dp(12), ui.dp(12))
        body.addView(imgBox)
        scroll.addView(body)
        view.addView(scroll, ui.lp(MATCH, 0, 1f))

        val row = ui.hbox()
        row.setBackgroundColor(p.surface)
        row.setPadding(ui.dp(8), ui.dp(6), ui.dp(4), ui.dp(6))
        prompt.setPadding(ui.dp(4), 0, ui.dp(8), 0)
        row.addView(prompt, ui.lp(WRAP, WRAP))
        input.setTextColor(p.text)
        input.setHintTextColor(ui.dim)
        input.hint = ui.t("input_hint")
        input.textSize = 14f
        input.typeface = ui.codeFont
        input.background = ui.rect(p.bg, ui.line, 1)
        input.setPadding(ui.dp(10), ui.dp(8), ui.dp(10), ui.dp(8))
        input.setSingleLine(true)
        input.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        input.imeOptions = EditorInfo.IME_ACTION_SEND
        input.setOnEditorActionListener { _, _, _ ->
            submit()
            true
        }
        row.addView(input, ui.lp(0, WRAP, 1f))
        row.addView(ui.iconBtn(R.drawable.ic_send, p.accent) { submit() }, ui.lp(ui.dp(46), ui.dp(44)))
        view.addView(row, ui.lp(MATCH, WRAP))
    }

    fun append(raw: String) {
        val s = ansi.replace(raw, "")
        out.append(s)
        if (out.length() > 200000) {
            val t = out.text
            out.text = t.subSequence(t.length - 120000, t.length)
        }
        scroll.post { scroll.scrollTo(0, body.bottom) }
    }

    private fun updatePrompt() {
        prompt.text = if (PyRunner.running) "in>" else if (more) "..." else ">>>"
    }

    private fun submit() {
        val line = input.text.toString()
        input.setText("")
        if (PyRunner.running) {
            append(line + "\n")
            PyRunner.sendInput(line)
        } else {
            append((if (more) "... " else ">>> ") + line + "\n")
            PyRunner.repl(line, { append(it) }) { m ->
                more = m
                updatePrompt()
            }
        }
    }

    private fun stop() {
        if (PyRunner.running) PyRunner.stop() else ui.toast(ui.t("nothing_running"))
    }

    fun runFile(f: File) {
        if (PyRunner.running) {
            ui.toast(ui.t("busy_stop"))
            return
        }
        more = false
        if (!p.keepOutput) {
            out.text = ""
            imgBox.removeAllViews()
        }
        startMs = System.currentTimeMillis()
        append((if (p.keepOutput) "\n" else "") + "---- " + f.name + " ----\n")
        status.text = ui.t("running")
        startNs = System.nanoTime()
        updatePrompt()
        PyRunner.run(f, { append(it) }) {
            val sec = (System.nanoTime() - startNs) / 1e9
            append(String.format(Locale.US, "\n[%s %.2fs]\n", ui.t("finished"), sec))
            status.text = ui.t("ready")
            updatePrompt()
            showImages(f.parentFile)
        }
        updatePrompt()
    }

    /** Shows thumbnails of images the script just created (matplotlib, PIL, cv2 ...). */
    private fun showImages(dir: java.io.File?) {
        if (dir == null) return
        val imgs = (dir.listFiles() ?: emptyArray<File>())
            .filter { ImagePreview.isImage(it) && it.lastModified() >= startMs - 1500 }
            .sortedByDescending { it.lastModified() }
            .take(6)
        if (imgs.isEmpty()) return
        imgBox.addView(ui.label(ui.t("images_made"), 11f, p.accent, true))
        for (f in imgs) {
            val bmp = ImagePreview.decode(f, 720) ?: continue
            val iv = ImageView(act)
            iv.setImageBitmap(bmp)
            iv.adjustViewBounds = true
            iv.setOnClickListener { ImagePreview.show(act, f) }
            imgBox.addView(iv, ui.lp(MATCH, WRAP, 0f, 4))
            imgBox.addView(ui.label(f.name, 11f, ui.dim))
        }
        scroll.post { scroll.scrollTo(0, body.bottom) }
    }
}
