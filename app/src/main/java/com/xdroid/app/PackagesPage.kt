package com.xdroid.app

import android.graphics.Typeface
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.chaquo.python.Python
import org.json.JSONArray
import org.json.JSONObject

class StorePack(val name: String, val size: Long, val version: String)

class PackagesPage(private val act: MainActivity) {
    private val ui = act.ui
    private val p = act.prefs
    val view: LinearLayout = ui.vbox()
    private val sv = ScrollView(act)
    private val nameIn: EditText = ui.edit(ui.t("pkg_hint"))
    private val repoIn: EditText = ui.edit(ui.t("repo_hint"), repo())
    private val log = TextView(act)
    private val logCard = ui.card()
    private val storeBox = ui.vbox()
    private val listBox = ui.vbox()
    private var busy = false
    private var storeLoaded = false

    private var storePacks: List<StorePack> = emptyList()
    private var storeInst: Set<String> = emptySet()
    private var storeMsg = ""

    private val popular = listOf(
        "scipy", "pandas", "matplotlib", "opencv-python-headless", "Pillow",
        "scikit-learn", "torch", "tensorflow", "transformers", "termcolor", "faker", "yt-dlp"
    )

    private fun repo(): String {
        val r = p.repo
        if (r.isNotBlank()) return r
        return try {
            act.assets.open("repo.txt").bufferedReader().use { it.readText().trim() }
        } catch (e: Exception) {
            ""
        }
    }

    init {
        view.setBackgroundColor(p.bg)
        val box = ui.vbox()
        box.setPadding(ui.dp(12), ui.dp(12), ui.dp(12), ui.dp(24))
        sv.addView(box)
        view.addView(sv, ui.lp(MATCH, MATCH))

        // ============ 1) INSTALL BOX: always at the very top ============
        val row = ui.hbox()
        nameIn.setSingleLine(true)
        nameIn.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        nameIn.imeOptions = EditorInfo.IME_ACTION_DONE
        nameIn.setOnEditorActionListener { _, _, _ ->
            install(nameIn.text.toString().trim())
            true
        }
        nameIn.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                if (storePacks.isNotEmpty()) renderStore()
            }
        })
        row.addView(nameIn, ui.lp(0, WRAP, 1f))
        row.addView(ui.button(ui.t("install"), true, R.drawable.ic_download) {
            install(nameIn.text.toString().trim())
        }, ui.lp(WRAP, WRAP, 0f, 3))
        box.addView(row, ui.lp(MATCH, WRAP))

        // ============ 2) LIVE LOG: right under the install box ============
        log.typeface = Typeface.MONOSPACE
        log.textSize = 11f
        log.setTextColor(p.text)
        logCard.addView(log)
        logCard.visibility = View.GONE
        val lpLog = ui.lp(MATCH, WRAP)
        lpLog.topMargin = ui.dp(8)
        box.addView(logCard, lpLog)

        // ============ 3) popular chips ============
        val hs = HorizontalScrollView(act)
        hs.isHorizontalScrollBarEnabled = false
        val chips = ui.hbox()
        for (n in popular) chips.addView(ui.chip(n) { install(n) }, ui.lp(WRAP, WRAP, 0f, 3))
        hs.addView(chips)
        val hl = ui.lp(MATCH, WRAP)
        hl.topMargin = ui.dp(8)
        box.addView(hs, hl)

        // ============ 4) store ============
        box.addView(ui.sectionTitle(ui.t("store")))
        val rr = ui.hbox()
        repoIn.setSingleLine(true)
        repoIn.imeOptions = EditorInfo.IME_ACTION_DONE
        repoIn.setOnEditorActionListener { _, _, _ ->
            reloadStore()
            true
        }
        rr.addView(repoIn, ui.lp(0, WRAP, 1f))
        rr.addView(ui.iconBtn(R.drawable.ic_refresh, p.accent) { reloadStore() }, ui.lp(ui.dp(44), ui.dp(44)))
        rr.addView(ui.iconBtn(R.drawable.ic_info, p.text) { showReport() }, ui.lp(ui.dp(44), ui.dp(44)))
        box.addView(rr, ui.lp(MATCH, WRAP))
        val sl = ui.lp(MATCH, WRAP)
        sl.topMargin = ui.dp(8)
        box.addView(storeBox, sl)

        // ============ 5) installed + built-in ============
        box.addView(listBox, ui.lp(MATCH, WRAP))

        // ============ 6) info at the bottom ============
        val info = ui.card()
        val ir = ui.hbox()
        ir.addView(ui.iconView(R.drawable.ic_info, p.accent, 22))
        val it = ui.label(ui.t("libs_info2"), 12f, ui.dim)
        it.setPadding(ui.dp(10), 0, 0, 0)
        ir.addView(it, ui.lp(0, WRAP, 1f))
        info.addView(ir)
        val il = ui.lp(MATCH, WRAP)
        il.topMargin = ui.dp(16)
        box.addView(info, il)
    }

    fun scrollTop() {
        sv.scrollTo(0, 0)
    }

    private fun keepScroll(block: () -> Unit) {
        val y = sv.scrollY
        block()
        sv.post { sv.scrollTo(0, y) }
    }

    // ---------------------------------------------------------------- install
    private fun install(name: String) {
        if (busy) {
            ui.toast(ui.t("wait"))
            return
        }
        if (name.isEmpty()) return
        busy = true
        log.text = ""
        logCard.visibility = View.VISIBLE
        sv.post { sv.scrollTo(0, 0) }
        val out = PyOutImpl { s -> log.append(s) }
        val repo = repoIn.text.toString().trim()
        Thread {
            try {
                Python.getInstance().getModule("xlib").callAttr(
                    "smart_install", name, repo, act.libsDir.absolutePath, act.siteDir.absolutePath, out
                )
            } catch (e: Throwable) {
                out.write("[Error] " + e.toString() + "\n")
            }
            act.runOnUiThread {
                out.flush()
                busy = false
                refresh()
                loadStore()
            }
        }.start()
    }

    private fun reloadStore() {
        p.repo = repoIn.text.toString().trim()
        val r = p.repo
        Thread {
            try {
                Python.getInstance().getModule("xlib")
                    .callAttr("configure", r, act.libsDir.absolutePath, act.siteDir.absolutePath)
            } catch (e: Throwable) {
            }
        }.start()
        loadStore()
    }

    /** Called whenever the tab is shown. */
    fun refresh() {
        Thread {
            try {
                val xp = Python.getInstance().getModule("xpip")
                val site = act.siteDir.absolutePath
                val user = xp.callAttr("list_installed", site).asList().map { it.toString() }
                val bundled = xp.callAttr("list_bundled", site).asList().map { it.toString() }
                act.runOnUiThread { render(user, bundled) }
            } catch (e: Throwable) {
                act.runOnUiThread { ui.toast(e.message ?: "Python error") }
            }
        }.start()
        if (!storeLoaded) loadStore()
    }

    // ----------------------------------------------------------- build report
    private fun showReport() {
        val repo = repoIn.text.toString().trim()
        val s = ui.sheet(ui.t("report"), true)
        val filter = ui.edit(ui.t("filter"))
        filter.setSingleLine(true)
        val tv = ui.label(ui.t("wait"), 11f, p.text)
        tv.typeface = ui.codeFont
        tv.setTextIsSelectable(true)
        s.body.addView(filter, ui.lp(MATCH, WRAP))
        s.body.addView(tv, ui.lp(MATCH, WRAP, 0f, 4))
        var all: List<String> = emptyList()
        filter.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(a: CharSequence?, b: Int, c: Int, d: Int) {}
            override fun onTextChanged(a: CharSequence?, b: Int, c: Int, d: Int) {}
            override fun afterTextChanged(e: Editable?) {
                val q = e?.toString()?.trim() ?: ""
                tv.text = all.filter { q.isEmpty() || it.contains(q, true) }.joinToString("\n")
            }
        })
        s.show()
        Thread {
            var err = ""
            try {
                val o = JSONObject(Python.getInstance().getModule("xlib").callAttr("fetch_report", repo).toString())
                if (o.getBoolean("ok")) all = o.getString("text").split("\n") else err = o.optString("error")
            } catch (e: Throwable) {
                err = e.toString()
            }
            act.runOnUiThread {
                tv.text = if (all.isEmpty()) ui.t("report_fail") + "\n" + err.take(120) else all.joinToString("\n")
            }
        }.start()
    }

    // ------------------------------------------------------------------ store
    private fun loadStore() {
        storeLoaded = true
        if (storeBox.childCount == 0) storeBox.addView(ui.label(ui.t("wait"), 12f, ui.dim))
        val repo = repoIn.text.toString().trim()
        Thread {
            var msg = ""
            val packs = ArrayList<StorePack>()
            val inst = HashSet<String>()
            try {
                val xl = Python.getInstance().getModule("xlib")
                val o = JSONObject(xl.callAttr("fetch_index", repo).toString())
                if (o.getBoolean("ok")) {
                    val arr = o.getJSONArray("packs")
                    for (i in 0 until arr.length()) {
                        val e = arr.getJSONObject(i)
                        packs.add(StorePack(e.getString("name"), e.getLong("size"), e.optString("version")))
                    }
                } else {
                    msg = o.optString("error")
                }
                val ia = JSONArray(xl.callAttr("list_packs", act.libsDir.absolutePath).toString())
                for (i in 0 until ia.length()) inst.add(ia.getString(i).lowercase())
            } catch (e: Throwable) {
                msg = e.toString()
            }
            packs.sortBy { it.name }
            act.runOnUiThread {
                storePacks = packs
                storeInst = inst
                storeMsg = msg
                renderStore()
            }
        }.start()
    }

    private fun renderStore() = keepScroll { renderStoreInner() }

    private fun renderStoreInner() {
        storeBox.removeAllViews()
        if (storePacks.isEmpty()) {
            val c = ui.card()
            c.addView(ui.label(ui.t("store_fail"), 12f, ui.dim))
            if (storeMsg.isNotEmpty()) c.addView(ui.label(storeMsg.take(160), 10f, ui.danger))
            storeBox.addView(c, ui.lp(MATCH, WRAP))
            return
        }
        val q = nameIn.text.toString().trim()
        val matches = storePacks.filter { q.isEmpty() || it.name.contains(q, true) }
        val limit = if (q.isEmpty()) 25 else 60
        if (matches.isEmpty()) {
            storeBox.addView(ui.label(ui.t("no_matches"), 12f, ui.dim))
            return
        }
        for (pk in matches.take(limit)) {
            val row = ui.hbox()
            row.setPadding(ui.dp(12), ui.dp(8), ui.dp(8), ui.dp(8))
            row.background = ui.rect(p.surface)
            row.addView(ui.iconView(R.drawable.ic_package, p.accent, 24))
            val col = ui.vbox()
            col.setPadding(ui.dp(12), 0, ui.dp(6), 0)
            col.addView(ui.label(pk.name, 14f, p.text, true))
            val mb = String.format(java.util.Locale.US, "%.1f MB", pk.size / 1048576.0)
            col.addView(ui.label(mb + (if (pk.version.isNotEmpty()) "  ·  " + pk.version else ""), 11f, ui.dim))
            row.addView(col, ui.lp(0, WRAP, 1f))
            if (storeInst.contains(pk.name)) {
                row.addView(ui.iconView(R.drawable.ic_check, 0xFF98C379.toInt(), 22))
                row.addView(ui.iconBtn(R.drawable.ic_delete, ui.danger) { removePack(pk.name) }, ui.lp(ui.dp(40), ui.dp(40)))
            } else {
                row.addView(ui.button(ui.t("download"), true, R.drawable.ic_download) { install(pk.name) }, ui.lp(WRAP, WRAP))
            }
            storeBox.addView(row, ui.lp(MATCH, WRAP, 0f, 2))
        }
        if (matches.size > limit) {
            val more = ui.label("+ " + (matches.size - limit) + " " + ui.t("lib_filter_more"), 11f, ui.dim)
            more.setPadding(ui.dp(4), ui.dp(6), 0, 0)
            storeBox.addView(more)
        }
    }

    // ------------------------------------------------------ installed / built-in
    private fun render(user: List<String>, bundled: List<String>) = keepScroll { renderInner(user, bundled) }

    private fun renderInner(user: List<String>, bundled: List<String>) {
        listBox.removeAllViews()
        listBox.addView(ui.sectionTitle(ui.t("your_libs") + " (" + user.size + ")"))
        if (user.isEmpty()) {
            listBox.addView(ui.label(ui.t("none_yet"), 12f, ui.dim))
        }
        for (s in user) {
            val row = ui.hbox()
            row.setPadding(ui.dp(12), ui.dp(6), ui.dp(4), ui.dp(6))
            row.background = ui.rect(p.surface)
            row.addView(ui.iconView(R.drawable.ic_package, p.accent, 22))
            val l = ui.label(s, 13f)
            l.setPadding(ui.dp(12), 0, 0, 0)
            row.addView(l, ui.lp(0, WRAP, 1f))
            row.addView(ui.iconBtn(R.drawable.ic_delete, ui.danger) { removePip(s.substringBefore("==")) }, ui.lp(ui.dp(40), ui.dp(40)))
            listBox.addView(row, ui.lp(MATCH, WRAP, 0f, 2))
        }
        listBox.addView(ui.sectionTitle(ui.t("builtin") + " (" + bundled.size + ")"))
        val card = ui.card()
        for (s in bundled) {
            val r = ui.hbox()
            r.setPadding(0, ui.dp(3), 0, ui.dp(3))
            r.addView(ui.iconView(R.drawable.ic_check, 0xFF98C379.toInt(), 16))
            val l = ui.label(s, 12f)
            l.setPadding(ui.dp(8), 0, 0, 0)
            r.addView(l)
            card.addView(r)
        }
        listBox.addView(card, ui.lp(MATCH, WRAP))
    }

    private fun removePack(name: String) {
        ui.confirm(ui.t("remove") + ": " + name + "\n" + ui.t("restart_note"), ui.t("remove")) {
            Thread {
                try {
                    Python.getInstance().getModule("xlib").callAttr("remove_pack", name, act.libsDir.absolutePath)
                } catch (e: Throwable) {
                }
                act.runOnUiThread { loadStore() }
            }.start()
        }
    }

    private fun removePip(name: String) {
        ui.confirm(ui.t("remove") + ": " + name, ui.t("remove")) {
            Thread {
                try {
                    Python.getInstance().getModule("xpip").callAttr("uninstall", name, act.siteDir.absolutePath)
                } catch (e: Throwable) {
                }
                act.runOnUiThread { refresh() }
            }.start()
        }
    }
}
