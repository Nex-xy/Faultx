package com.xdroid.app

import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.InputType
import android.text.Spanned
import android.text.TextUtils
import android.text.TextWatcher
import android.text.style.BackgroundColorSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.chaquo.python.Python
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class FindSpan(color: Int) : BackgroundColorSpan(color)

class Sug(val label: String, val insert: String, val back: Int, val replace: Int)

object Snippets {
    /** § marks where the cursor goes. */
    val map = linkedMapOf(
        "for" to "for i in range(§):\n    ",
        "while" to "while §:\n    ",
        "if" to "if §:\n    ",
        "elif" to "elif §:\n    ",
        "else" to "else:\n    §",
        "def" to "def §():\n    ",
        "class" to "class §:\n    def __init__(self):\n        ",
        "try" to "try:\n    §\nexcept Exception as e:\n    print(e)\n",
        "with" to "with open(\"§\") as f:\n    ",
        "main" to "if __name__ == \"__main__\":\n    §",
        "print" to "print(§)",
        "import" to "import §"
    )
}

class EditorPage(private val act: MainActivity) {
    private val ui = act.ui
    private val p = act.prefs
    val view: LinearLayout = ui.vbox()
    private val edit = EditText(act)
    private val lines = TextView(act)
    private val tabsRow = ui.hbox()
    private val vs = FollowScroll(act)
    private val open = ArrayList<File>()

    var file: File? = null
        private set
    private var dirty = false
    private var loading = false
    private var selfEdit = false
    private var pendingNl = -1
    private var lastCount = -1
    private var curSize = p.fontSize.toFloat()
    private val handler = Handler(Looper.getMainLooper())
    private val hl = Highlighter(p.accent)
    private val undoStack = ArrayList<String>()
    private val redoStack = ArrayList<String>()
    private var lastSnap = ""

    // find / replace
    private val findBar = ui.vbox()
    private val findIn = ui.edit(ui.t("find_hint"))
    private val replIn = ui.edit(ui.t("replace_hint"))
    private val countTv = ui.label("", 12f, ui.dim)
    private var caseSens = false
    private val matches = ArrayList<Int>()
    private var curMatch = -1
    private val findSpans = ArrayList<FindSpan>()

    // suggestions + syntax errors
    private val sugRow = ui.hbox()
    private val sugScroll = HorizontalScrollView(act)
    private val errBar = ui.label("", 12f, ui.danger)
    private var errLine = 0
    private var sugStamp = 0
    private var chkStamp = 0

    private val hlRun = Runnable { if (p.highlight) hl.apply(edit.text) }
    private val snapRun = Runnable { snapshot() }
    private val findRun = Runnable { if (findBar.visibility == View.VISIBLE) runFind(false) }
    private val sugRun = Runnable { requestSuggestions() }
    private val chkRun = Runnable { runCheck() }

    init {
        view.setBackgroundColor(p.bg)

        // ---- open-file tabs ----
        val tabScroll = HorizontalScrollView(act)
        tabScroll.isHorizontalScrollBarEnabled = false
        tabsRow.setPadding(ui.dp(6), ui.dp(6), ui.dp(6), ui.dp(2))
        tabScroll.addView(tabsRow)

        // ---- icon toolbar ----
        val bar = HorizontalScrollView(act)
        bar.isHorizontalScrollBarEnabled = false
        val barIn = ui.hbox()
        barIn.setPadding(ui.dp(4), 0, ui.dp(4), 0)
        fun tool(res: Int, tint: Int = p.text, a: () -> Unit) {
            barIn.addView(ui.iconBtn(res, tint, a), ui.lp(ui.dp(44), ui.dp(42)))
        }
        tool(R.drawable.ic_save) { save(true) }
        tool(R.drawable.ic_undo) { undo() }
        tool(R.drawable.ic_redo) { redo() }
        tool(R.drawable.ic_search, p.accent) { toggleFind() }
        tool(R.drawable.ic_outline) { showOutline() }
        tool(R.drawable.ic_zoom_out) { applyFontSize(curSize - 1.5f, true) }
        tool(R.drawable.ic_zoom_in) { applyFontSize(curSize + 1.5f, true) }
        tool(R.drawable.ic_add) { newFile() }
        tool(R.drawable.ic_grid) { samples() }
        bar.addView(barIn)

        // ---- find / replace bar ----
        findBar.setBackgroundColor(p.surface)
        findBar.setPadding(ui.dp(6), ui.dp(6), ui.dp(6), ui.dp(6))
        findBar.visibility = View.GONE
        findIn.setSingleLine(true)
        findIn.setPadding(ui.dp(8), ui.dp(6), ui.dp(8), ui.dp(6))
        replIn.setSingleLine(true)
        replIn.setPadding(ui.dp(8), ui.dp(6), ui.dp(8), ui.dp(6))
        val r1 = ui.hbox()
        r1.addView(findIn, ui.lp(0, WRAP, 1f))
        countTv.minWidth = ui.dp(46)
        countTv.gravity = Gravity.CENTER
        r1.addView(countTv, ui.lp(WRAP, WRAP))
        r1.addView(ui.iconBtn(R.drawable.ic_up, p.accent) { step(-1) }, ui.lp(ui.dp(40), ui.dp(40)))
        r1.addView(ui.iconBtn(R.drawable.ic_down, p.accent) { step(1) }, ui.lp(ui.dp(40), ui.dp(40)))
        r1.addView(ui.iconBtn(R.drawable.ic_close, p.text) { closeFind() }, ui.lp(ui.dp(40), ui.dp(40)))
        findBar.addView(r1, ui.lp(MATCH, WRAP))
        val r2 = ui.hbox()
        r2.setPadding(0, ui.dp(4), 0, 0)
        r2.addView(replIn, ui.lp(0, WRAP, 1f))
        var aa: TextView? = null
        aa = ui.chip("Aa", false) {
            caseSens = !caseSens
            aa?.background = if (caseSens) ui.rect(p.accent) else ui.rect(0, p.accent, 1)
            aa?.setTextColor(if (caseSens) ui.textOn(p.accent) else p.text)
            runFind(true)
        }
        r2.addView(aa, ui.lp(WRAP, WRAP, 0f, 2))
        r2.addView(ui.button(ui.t("replace_one"), false) { replaceOne() }, ui.lp(WRAP, WRAP, 0f, 2))
        r2.addView(ui.button("All", false) { replaceAll() }, ui.lp(WRAP, WRAP, 0f, 2))
        findBar.addView(r2, ui.lp(MATCH, WRAP))
        findIn.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                runFind(true)
            }
        })

        // ---- symbol keys + indent/comment tools ----
        val keys = HorizontalScrollView(act)
        keys.isHorizontalScrollBarEnabled = false
        val keysIn = ui.hbox()
        keysIn.setPadding(ui.dp(6), 0, ui.dp(6), ui.dp(4))
        fun key(label: String, ins: String, back: Int = 0) {
            keysIn.addView(ui.key(label) { insert(ins, back) }, ui.lp(WRAP, WRAP, 0f, 1))
        }
        keysIn.addView(ui.key("TAB") { insert(" ".repeat(p.tabSize), 0) }, ui.lp(WRAP, WRAP, 0f, 1))
        keysIn.addView(ui.key("⇥") { transformLines { " ".repeat(p.tabSize) + it } }, ui.lp(WRAP, WRAP, 0f, 1))
        keysIn.addView(ui.key("⇤") { transformLines { l -> l.removePrefix(" ".repeat(p.tabSize)).let { if (it == l) l.trimStart(' ').let { _ -> l.substring(minOf(l.length - l.trimStart().length, p.tabSize)) } else it } } }, ui.lp(WRAP, WRAP, 0f, 1))
        keysIn.addView(ui.key("#/") { toggleComment() }, ui.lp(WRAP, WRAP, 0f, 1))
        key("(", "()", 1); key(")", ")")
        key("[", "[]", 1); key("]", "]")
        key("{", "{}", 1); key("}", "}")
        key("\"", "\"\"", 1); key("'", "''", 1)
        key(":", ":"); key("=", "="); key("#", "#"); key("_", "_")
        key(".", "."); key(",", ","); key("+", "+"); key("-", "-")
        key("*", "*"); key("/", "/"); key("<", "<"); key(">", ">")
        key("\\", "\\"); key("|", "|"); key("&", "&"); key("!", "!"); key("%", "%")
        keys.addView(keysIn)

        // ---- suggestions + error banner ----
        sugScroll.isHorizontalScrollBarEnabled = false
        sugRow.setPadding(ui.dp(6), ui.dp(3), ui.dp(6), ui.dp(3))
        sugScroll.addView(sugRow)
        sugScroll.visibility = View.GONE
        sugScroll.setBackgroundColor(p.surface)
        errBar.setPadding(ui.dp(10), ui.dp(5), ui.dp(10), ui.dp(5))
        errBar.setBackgroundColor(p.surface)
        errBar.setSingleLine(true)
        errBar.ellipsize = TextUtils.TruncateAt.END
        errBar.visibility = View.GONE
        errBar.setOnClickListener { if (errLine > 0) gotoLine(errLine) }

        // ---- editing area ----
        val showLines = p.lineNumbers && !p.wordWrap
        lines.typeface = ui.codeFont
        lines.setTextSize(TypedValue.COMPLEX_UNIT_SP, curSize)
        lines.setTextColor(ui.dim)
        lines.gravity = Gravity.END
        lines.includeFontPadding = false
        lines.setPadding(ui.dp(6), ui.dp(8), ui.dp(6), ui.dp(200))
        lines.setBackgroundColor(p.surface)

        edit.typeface = ui.codeFont
        edit.setTextSize(TypedValue.COMPLEX_UNIT_SP, curSize)
        edit.setTextColor(p.text)
        edit.setHintTextColor(ui.dim)
        edit.hint = ui.t("code_hint")
        edit.background = null
        edit.includeFontPadding = false
        edit.gravity = Gravity.TOP or Gravity.START
        edit.setPadding(ui.dp(8), ui.dp(8), ui.dp(8), ui.dp(200))
        edit.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or
            InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        edit.minHeight = act.resources.displayMetrics.heightPixels / 2

        vs.follow = p.autoScroll
        vs.isFillViewport = true
        vs.onScale = { f -> applyFontSize(curSize * f, false) }
        vs.onScaleEnd = { p.fontSize = curSize.toInt() }
        val body = LinearLayout(act)
        body.orientation = LinearLayout.HORIZONTAL
        if (showLines) body.addView(lines, LinearLayout.LayoutParams(WRAP, MATCH))
        if (p.wordWrap) {
            edit.setHorizontallyScrolling(false)
            body.addView(edit, LinearLayout.LayoutParams(0, WRAP, 1f))
        } else {
            edit.setHorizontallyScrolling(true)
            edit.minWidth = act.resources.displayMetrics.widthPixels - ui.dp(60)
            val hs = FollowHScroll(act)
            hs.follow = p.autoScroll
            hs.isFillViewport = true
            hs.addView(edit, FrameLayout.LayoutParams(WRAP, WRAP))
            body.addView(hs, LinearLayout.LayoutParams(0, WRAP, 1f))
        }
        vs.addView(body, FrameLayout.LayoutParams(MATCH, WRAP))

        if (p.tabsBottom) {
            view.addView(bar, ui.lp(MATCH, WRAP))
            view.addView(findBar, ui.lp(MATCH, WRAP))
            view.addView(vs, ui.lp(MATCH, 0, 1f))
            view.addView(tabScroll, ui.lp(MATCH, WRAP))
        } else {
            view.addView(tabScroll, ui.lp(MATCH, WRAP))
            view.addView(bar, ui.lp(MATCH, WRAP))
            view.addView(findBar, ui.lp(MATCH, WRAP))
            view.addView(vs, ui.lp(MATCH, 0, 1f))
        }
        view.addView(errBar, ui.lp(MATCH, WRAP))
        view.addView(sugScroll, ui.lp(MATCH, WRAP))
        view.addView(keys, ui.lp(MATCH, WRAP))

        edit.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, before: Int, count: Int) {
                if (loading || selfEdit) return
                pendingNl = if (count == 1 && before == 0 && s != null && s[st] == '\n') st else -1
            }

            override fun afterTextChanged(s: Editable?) {
                if (loading || selfEdit || s == null) return
                if (pendingNl >= 0) autoIndent(s)
                if (!dirty) {
                    dirty = true
                    refreshTabs()
                }
                refreshLines()
                handler.removeCallbacks(hlRun)
                handler.postDelayed(hlRun, 150)
                handler.removeCallbacks(snapRun)
                handler.postDelayed(snapRun, 600)
                handler.removeCallbacks(findRun)
                handler.postDelayed(findRun, 350)
                handler.removeCallbacks(sugRun)
                handler.postDelayed(sugRun, 220)
                handler.removeCallbacks(chkRun)
                handler.postDelayed(chkRun, 900)
            }
        })
        refreshTabs()
    }

    // ================= zoom =================
    private fun applyFontSize(sz: Float, save: Boolean) {
        curSize = sz.coerceIn(8f, 44f)
        edit.setTextSize(TypedValue.COMPLEX_UNIT_SP, curSize)
        lines.setTextSize(TypedValue.COMPLEX_UNIT_SP, curSize)
        if (save) p.fontSize = curSize.toInt()
    }

    /** Called when the keyboard opens/closes: optionally limit the editor to N visible lines. */
    fun onKeyboard(open: Boolean) {
        val n = p.visibleLines
        val lp = vs.layoutParams as LinearLayout.LayoutParams
        if (open && n > 0) {
            lp.height = n * edit.lineHeight + ui.dp(16)
            lp.weight = 0f
        } else {
            lp.height = 0
            lp.weight = 1f
        }
        vs.layoutParams = lp
        if (open && p.autoScroll) vs.post { edit.bringPointIntoView(edit.selectionStart.coerceAtLeast(0)) }
        if (!open) setSugs(emptyList())
    }

    private fun scrollToOffset(off: Int) {
        val l = edit.layout ?: return
        val line = l.getLineForOffset(off.coerceIn(0, edit.text.length))
        val y = l.getLineTop(line) + edit.paddingTop
        vs.smoothScrollTo(0, (y - vs.height / 3).coerceAtLeast(0))
    }

    fun gotoLine(n: Int) {
        val t = edit.text.toString()
        var off = 0
        var line = 1
        while (line < n) {
            val i = t.indexOf('\n', off)
            if (i < 0) break
            off = i + 1
            line++
        }
        edit.requestFocus()
        edit.setSelection(off.coerceAtMost(t.length))
        scrollToOffset(off)
    }

    /** Used by "search in files": show the find bar with [q] and jump to [line]. */
    fun findFromOutside(q: String, line: Int) {
        findBar.visibility = View.VISIBLE
        findIn.setText(q)
        handler.postDelayed({
            runFind(false)
            gotoLine(line)
        }, 150)
    }

    // ================= find / replace =================
    private fun toggleFind() {
        if (findBar.visibility == View.VISIBLE) {
            closeFind()
            return
        }
        findBar.visibility = View.VISIBLE
        val a = minOf(edit.selectionStart, edit.selectionEnd).coerceAtLeast(0)
        val b = maxOf(edit.selectionStart, edit.selectionEnd).coerceAtLeast(0)
        if (b > a && b - a < 80) {
            val sel = edit.text.substring(a, b)
            if (!sel.contains('\n')) findIn.setText(sel)
        }
        findIn.requestFocus()
        findIn.setSelection(findIn.text.length)
        (act.getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as InputMethodManager)
            .showSoftInput(findIn, 0)
        runFind(true)
    }

    private fun closeFind() {
        findBar.visibility = View.GONE
        clearFindSpans()
        matches.clear()
        curMatch = -1
        edit.requestFocus()
    }

    private fun clearFindSpans() {
        val t = edit.text
        for (s in findSpans) t.removeSpan(s)
        findSpans.clear()
    }

    private fun runFind(jump: Boolean) {
        clearFindSpans()
        matches.clear()
        curMatch = -1
        val q = findIn.text.toString()
        if (q.isNotEmpty()) {
            val t = edit.text.toString()
            var i = t.indexOf(q, 0, !caseSens)
            while (i >= 0 && matches.size < 5000) {
                matches.add(i)
                i = t.indexOf(q, i + q.length, !caseSens)
            }
        }
        if (matches.isNotEmpty()) {
            val pos = edit.selectionStart.coerceAtLeast(0)
            val idx = matches.indexOfFirst { it >= pos }
            curMatch = if (idx >= 0) idx else 0
        }
        paintFind()
        if (jump && curMatch >= 0) scrollToOffset(matches[curMatch])
    }

    private fun paintFind() {
        clearFindSpans()
        val t = edit.text
        val len = findIn.text.length
        for ((i, m) in matches.withIndex()) {
            if (i > 3000) break
            val sp = FindSpan(if (i == curMatch) 0xCCFFC107.toInt() else 0x55FFEB3B)
            t.setSpan(sp, m, m + len, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            findSpans.add(sp)
        }
        countTv.text = when {
            findIn.text.isEmpty() -> ""
            matches.isEmpty() -> "0"
            else -> "${curMatch + 1}/${matches.size}"
        }
    }

    /** dir = +1 next (down arrow), -1 previous (up arrow) */
    private fun step(dir: Int) {
        if (matches.isEmpty()) {
            if (findBar.visibility == View.VISIBLE) ui.toast(ui.t("no_matches"))
            return
        }
        curMatch = if (curMatch < 0) 0 else (curMatch + dir + matches.size) % matches.size
        val s = matches[curMatch]
        edit.setSelection(s, s + findIn.text.length)
        paintFind()
        scrollToOffset(s)
    }

    private fun replaceOne() {
        if (curMatch < 0 || curMatch >= matches.size) {
            ui.toast(ui.t("no_matches"))
            return
        }
        val s = matches[curMatch]
        val q = findIn.text.length
        val r = replIn.text.toString()
        handler.removeCallbacks(snapRun)
        snapshot()
        edit.text.replace(s, s + q, r)
        snapshot()
        runFind(false)
        val idx = matches.indexOfFirst { it >= s + r.length }
        curMatch = if (idx >= 0) idx else if (matches.isNotEmpty()) 0 else -1
        paintFind()
        if (curMatch >= 0) scrollToOffset(matches[curMatch])
    }

    private fun replaceAll() {
        val q = findIn.text.toString()
        val t = edit.text.toString()
        if (q.isEmpty() || matches.isEmpty()) {
            ui.toast(ui.t("no_matches"))
            return
        }
        val n = matches.size
        val re = Regex(Regex.escape(q), if (caseSens) emptySet() else setOf(RegexOption.IGNORE_CASE))
        handler.removeCallbacks(snapRun)
        snapshot()
        val r = replIn.text.toString()
        clearFindSpans()
        setTextSilently(re.replace(t, java.util.regex.Matcher.quoteReplacement(r)))
        snapshot()
        runFind(false)
        ui.toast("$n " + ui.t("replaced"))
    }

    // ================= intelligence (VS Code-like) =================
    private fun requestSuggestions() {
        if (!p.autoComplete || !edit.hasFocus()) {
            setSugs(emptyList())
            return
        }
        val pos = edit.selectionStart
        val text = edit.text.toString()
        if (pos < 0 || pos > text.length || edit.selectionEnd != pos) {
            setSugs(emptyList())
            return
        }
        var st = pos
        while (st > 0 && (text[st - 1].isLetterOrDigit() || text[st - 1] == '_' || text[st - 1] == '.')) st--
        val token = text.substring(st, pos)
        if (token.isEmpty() || token.endsWith(".") && token.length == 1) {
            setSugs(emptyList())
            return
        }
        val part = token.substringAfterLast('.')
        val line = text.substring(0, pos).count { it == '\n' } + 1
        val col = pos - (text.lastIndexOf('\n', pos - 1) + 1)
        val stamp = ++sugStamp
        val local = ArrayList<Sug>()
        if (!token.contains('.')) {
            val indent = text.substring(text.lastIndexOf('\n', pos - 1) + 1, st).takeWhile { it == ' ' || it == '\t' }
            for ((k, v) in Snippets.map) {
                if (k.startsWith(token) && k.length >= token.length) {
                    val full = v.replace("\n", "\n" + indent)
                    val i = full.indexOf('§')
                    val clean = full.replace("§", "")
                    local.add(Sug("⌘ $k", clean, if (i >= 0) clean.length - i else 0, token.length))
                }
            }
        }
        Thread {
            val list = ArrayList<Sug>(local)
            try {
                val js = Python.getInstance().getModule("xcomplete")
                    .callAttr("suggest", text, line, col, token).toString()
                val arr = JSONArray(js)
                for (i in 0 until arr.length()) {
                    val w = arr.getString(i)
                    if (w == part) continue
                    list.add(Sug(w, w, if (w.endsWith("()")) 1 else 0, part.length))
                }
            } catch (e: Throwable) {
            }
            handler.post { if (stamp == sugStamp) setSugs(list) }
        }.start()
    }

    private fun setSugs(list: List<Sug>) {
        sugRow.removeAllViews()
        for (s in list.take(30)) {
            sugRow.addView(ui.key(s.label) { applySug(s) }, ui.lp(WRAP, WRAP, 0f, 1))
        }
        sugScroll.visibility = if (list.isEmpty()) View.GONE else View.VISIBLE
        sugScroll.scrollTo(0, 0)
    }

    private fun applySug(s: Sug) {
        val pos = edit.selectionStart.coerceAtLeast(0)
        val st = (pos - s.replace).coerceAtLeast(0)
        edit.text.replace(st, pos, s.insert)
        edit.setSelection(st + s.insert.length - s.back)
        setSugs(emptyList())
    }

    private fun runCheck() {
        if (!p.syntaxCheck || file?.name?.endsWith(".py") != true) {
            errBar.visibility = View.GONE
            return
        }
        val text = edit.text.toString()
        val stamp = ++chkStamp
        Thread {
            var res: JSONObject? = null
            try {
                val js = Python.getInstance().getModule("xcomplete").callAttr("check", text).toString()
                if (js != "null") res = JSONObject(js)
            } catch (e: Throwable) {
            }
            handler.post {
                if (stamp == chkStamp) {
                    if (res == null) {
                        errLine = 0
                        errBar.visibility = View.GONE
                    } else {
                        errLine = res.optInt("line", 1)
                        errBar.text = "⚠ Line $errLine: " + res.optString("msg")
                        errBar.visibility = View.VISIBLE
                    }
                }
            }
        }.start()
    }

    private fun showOutline() {
        val t = edit.text.toString().split("\n")
        val re = Regex("^(\\s*)(async\\s+def|def|class)\\s+([A-Za-z_]\\w*)")
        val items = ArrayList<MenuItem>()
        items.add(MenuItem(R.drawable.ic_search, ui.t("go_line")) {
            ui.prompt(ui.t("go_line"), ui.t("line_no"), "") { n -> n.toIntOrNull()?.let { gotoLine(it) } }
        })
        for ((i, l) in t.withIndex()) {
            val m = re.find(l) ?: continue
            val depth = m.groupValues[1].length / 2
            val kind = if (m.groupValues[2] == "class") "class" else "def"
            items.add(MenuItem(if (kind == "class") R.drawable.ic_extension else R.drawable.ic_code,
                "  ".repeat(depth) + m.groupValues[3] + "   :" + (i + 1)) { gotoLine(i + 1) })
        }
        ui.menu(ui.t("outline"), items)
    }

    // ================= line tools =================
    private fun transformLines(f: (String) -> String) {
        val t = edit.text.toString()
        val a = minOf(edit.selectionStart, edit.selectionEnd).coerceAtLeast(0)
        val b = maxOf(edit.selectionStart, edit.selectionEnd).coerceAtLeast(0)
        val ls = t.lastIndexOf('\n', a - 1) + 1
        var le = t.indexOf('\n', if (b > a && b > 0 && t[b - 1] == '\n') b - 1 else b)
        if (le < 0) le = t.length
        val block = t.substring(ls, le)
        val nb = block.split("\n").joinToString("\n") { f(it) }
        edit.text.replace(ls, le, nb)
        edit.setSelection(ls, ls + nb.length)
    }

    private fun toggleComment() {
        val t = edit.text.toString()
        val a = minOf(edit.selectionStart, edit.selectionEnd).coerceAtLeast(0)
        val b = maxOf(edit.selectionStart, edit.selectionEnd).coerceAtLeast(0)
        val ls = t.lastIndexOf('\n', a - 1) + 1
        var le = t.indexOf('\n', if (b > a && b > 0 && t[b - 1] == '\n') b - 1 else b)
        if (le < 0) le = t.length
        val ls2 = t.substring(ls, le).split("\n")
        val nonBlank = ls2.filter { it.isNotBlank() }
        val allCommented = nonBlank.isNotEmpty() && nonBlank.all { it.trimStart().startsWith("#") }
        val minIndent = nonBlank.minOfOrNull { it.length - it.trimStart().length } ?: 0
        transformLines { l ->
            if (l.isBlank()) l
            else if (allCommented) l.replaceFirst(Regex("#\\s?"), "")
            else l.substring(0, minIndent) + "# " + l.substring(minIndent)
        }
    }

    // ================= tabs =================
    private fun refreshTabs() {
        tabsRow.removeAllViews()
        for (f in open) {
            val sel = file != null && f.absolutePath == file!!.absolutePath
            val tab = ui.hbox()
            tab.setPadding(ui.dp(10), ui.dp(6), ui.dp(4), ui.dp(6))
            tab.background = if (sel) ui.rect(p.surface, p.accent, 1) else ui.rect(0, ui.line, 1)
            val name = ui.label(f.name + if (sel && dirty) " *" else "", 12f, if (sel) p.accent else ui.dim, sel)
            name.setSingleLine(true)
            name.ellipsize = TextUtils.TruncateAt.MIDDLE
            name.maxWidth = ui.dp(140)
            tab.addView(name, ui.lp(WRAP, WRAP))
            tab.addView(ui.iconBtn(R.drawable.ic_close, ui.dim) { closeTab(f) }, ui.lp(ui.dp(26), ui.dp(26)))
            tab.setOnClickListener { if (!sel) open(f) }
            tabsRow.addView(tab, ui.lp(WRAP, WRAP, 0f, 2))
        }
    }

    private fun closeTab(f: File) {
        val isCurrent = file != null && f.absolutePath == file!!.absolutePath
        if (isCurrent && dirty) save(false)
        open.removeAll { it.absolutePath == f.absolutePath }
        if (isCurrent) {
            val next = open.lastOrNull()
            if (next != null) {
                open(next)
            } else {
                file = null
                loading = true
                edit.setText("")
                loading = false
                dirty = false
                lastCount = -1
                refreshLines()
            }
        }
        refreshTabs()
    }

    private fun autoIndent(s: Editable) {
        val nl = pendingNl
        pendingNl = -1
        val str = s.toString()
        val ls = str.lastIndexOf('\n', nl - 1) + 1
        val prev = str.substring(ls, nl)
        var indent = prev.takeWhile { it == ' ' || it == '\t' }
        if (prev.trimEnd().endsWith(":")) indent += " ".repeat(p.tabSize)
        if (indent.isNotEmpty()) {
            selfEdit = true
            try {
                s.insert(nl + 1, indent)
                edit.setSelection(nl + 1 + indent.length)
            } finally {
                selfEdit = false
            }
        }
    }

    private fun refreshLines() {
        if (!(p.lineNumbers && !p.wordWrap)) return
        val t = edit.text
        var n = 1
        for (i in 0 until t.length) if (t[i] == '\n') n++
        if (n == lastCount) return
        lastCount = n
        val sb = StringBuilder()
        for (i in 1..n) {
            if (i > 1) sb.append('\n')
            sb.append(i)
        }
        lines.text = sb.toString()
    }

    private fun insert(text: String, back: Int) {
        val a = edit.selectionStart.coerceAtLeast(0)
        val b = edit.selectionEnd.coerceAtLeast(0)
        val s = minOf(a, b)
        val e = maxOf(a, b)
        edit.text.replace(s, e, text)
        edit.setSelection(s + text.length - back)
    }

    // ---- undo / redo ----
    private fun snapshot() {
        val t = edit.text.toString()
        if (t != lastSnap) {
            undoStack.add(lastSnap)
            if (undoStack.size > 80) undoStack.removeAt(0)
            redoStack.clear()
            lastSnap = t
        }
    }

    private fun setTextSilently(t: String) {
        loading = true
        edit.setText(t)
        loading = false
        dirty = true
        refreshTabs()
        lastCount = -1
        refreshLines()
        if (p.highlight) hl.apply(edit.text)
    }

    private fun undo() {
        handler.removeCallbacks(snapRun)
        snapshot()
        if (undoStack.isEmpty()) return
        redoStack.add(lastSnap)
        val prev = undoStack.removeAt(undoStack.size - 1)
        lastSnap = prev
        setTextSilently(prev)
    }

    private fun redo() {
        if (redoStack.isEmpty()) return
        undoStack.add(lastSnap)
        val nxt = redoStack.removeAt(redoStack.size - 1)
        lastSnap = nxt
        setTextSilently(nxt)
    }

    // ---- files ----
    fun open(f: File) {
        saveIfDirty()
        try {
            if (f.length() > 2_000_000) {
                ui.toast(ui.t("too_big"))
                return
            }
            val t = f.readText()
            file = f
            if (open.none { it.absolutePath == f.absolutePath }) open.add(f)
            loading = true
            edit.setText(t)
            loading = false
            dirty = false
            lastSnap = t
            undoStack.clear()
            redoStack.clear()
            lastCount = -1
            findSpans.clear()
            refreshLines()
            if (p.highlight) hl.apply(edit.text)
            p.lastFile = f.absolutePath
            refreshTabs()
            if (findBar.visibility == View.VISIBLE) runFind(false)
            handler.postDelayed(chkRun, 400)
        } catch (e: Exception) {
            ui.toast(e.message ?: "Error")
        }
    }

    fun saveIfDirty() {
        if (dirty && file != null) save(false)
    }

    fun save(show: Boolean) {
        val f = file
        if (f == null) {
            newFile()
            return
        }
        try {
            f.writeText(edit.text.toString())
            dirty = false
            refreshTabs()
            if (show) ui.toast(ui.t("saved") + ": " + f.name)
        } catch (e: Exception) {
            ui.toast(e.message ?: "Error")
        }
    }

    fun retarget(old: File, new: File) {
        for (i in open.indices) {
            if (open[i].absolutePath == old.absolutePath) open[i] = new
        }
        val f = file ?: return
        if (f.absolutePath == old.absolutePath) {
            file = new
            p.lastFile = new.absolutePath
        }
        refreshTabs()
    }

    fun closeIfInside(deleted: File) {
        open.removeAll { it.absolutePath.startsWith(deleted.absolutePath) }
        val f = file
        if (f != null && f.absolutePath.startsWith(deleted.absolutePath)) {
            file = null
            loading = true
            edit.setText("")
            loading = false
            dirty = false
            lastCount = -1
            refreshLines()
            val next = open.lastOrNull()
            if (next != null) open(next)
        }
        refreshTabs()
    }

    private fun newFile() {
        ui.prompt(ui.t("new_file"), "script.py", "script.py") { n ->
            if (n.isEmpty()) return@prompt
            val name = if (n.contains('.')) n else "$n.py"
            val f = File(act.files.dir, File(name).name)
            try {
                if (!f.exists()) f.createNewFile()
                open(f)
                act.files.refresh()
            } catch (e: Exception) {
                ui.toast(e.message ?: "Error")
            }
        }
    }

    private fun samples() {
        val names = Samples.all.keys.toList()
        val items = names.map { key ->
            MenuItem(R.drawable.ic_file, key.replace('_', ' ')) {
                var f = File(act.workspaceDir, "$key.py")
                var n = 1
                while (f.exists()) {
                    f = File(act.workspaceDir, "${key}_$n.py")
                    n++
                }
                try {
                    f.writeText(Samples.all[key] ?: "")
                    open(f)
                    act.files.refresh()
                } catch (e: Exception) {
                    ui.toast(e.message ?: "Error")
                }
            }
        }
        ui.menu(ui.t("samples"), items)
    }
}
