package com.xdroid.app

import android.content.Intent
import android.content.res.ColorStateList
import android.view.ViewTreeObserver
import java.io.File
import android.graphics.Color
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar

class SettingsPage(private val act: MainActivity) {
    private val ui = act.ui
    private val p = act.prefs
    val view = ScrollView(act)

    private class Preset(
        val key: String, val accent: Int, val bg: Int, val surface: Int, val text: Int
    )

    private val presets = listOf(
        Preset("preset_default", 0xFFE50914.toInt(), 0xFF000000.toInt(), 0xFF121212.toInt(), 0xFFEDEDED.toInt()),
        Preset("preset_amoled", 0xFFFF1744.toInt(), 0xFF000000.toInt(), 0xFF0A0A0A.toInt(), 0xFFFFFFFF.toInt()),
        Preset("preset_crimson", 0xFFDC143C.toInt(), 0xFF0D0D0D.toInt(), 0xFF1A1A1A.toInt(), 0xFFE8E8E8.toInt()),
        Preset("preset_ocean", 0xFF00B0FF.toInt(), 0xFF05080F.toInt(), 0xFF0D1520.toInt(), 0xFFE6EEF7.toInt()),
        Preset("preset_forest", 0xFF00E676.toInt(), 0xFF050A06.toInt(), 0xFF0E1A10.toInt(), 0xFFE8F5E9.toInt()),
        Preset("preset_amber", 0xFFFFB300.toInt(), 0xFF0A0800.toInt(), 0xFF1A1500.toInt(), 0xFFFFF3D6.toInt()),
        Preset("preset_light", 0xFFD50000.toInt(), 0xFFFFFFFF.toInt(), 0xFFF0F0F0.toInt(), 0xFF111111.toInt())
    )

    private val palette = intArrayOf(
        0xFFE50914.toInt(), 0xFFFF1744.toInt(), 0xFFFF5722.toInt(), 0xFFFFB300.toInt(),
        0xFFFFEB3B.toInt(), 0xFF00E676.toInt(), 0xFF00BFA5.toInt(), 0xFF00B0FF.toInt(),
        0xFF2979FF.toInt(), 0xFF7C4DFF.toInt(), 0xFFD500F9.toInt(), 0xFFFFFFFF.toInt()
    )

    private val languages = listOf("en" to "English", "bn" to "বাংলা", "hi" to "हिन्दी")

    private fun hex(c: Int): String = String.format("#%06X", c and 0xFFFFFF)

    private fun parse(s: String): Int? =
        try {
            Color.parseColor(if (s.startsWith("#")) s else "#$s")
        } catch (e: Exception) {
            null
        }

    private fun header(icon: Int, title: String): LinearLayout {
        val r = ui.hbox()
        r.setPadding(ui.dp(4), ui.dp(20), 0, ui.dp(8))
        r.addView(ui.iconView(icon, p.accent, 18))
        val l = ui.label(title.uppercase(), 11f, p.accent, true)
        l.letterSpacing = 0.1f
        l.setPadding(ui.dp(8), 0, 0, 0)
        r.addView(l)
        return r
    }

    init {
        view.setBackgroundColor(p.bg)
        val box = ui.vbox()
        box.setPadding(ui.dp(12), ui.dp(0), ui.dp(12), ui.dp(28))
        view.addView(box)

        // ---- Language ----
        box.addView(header(R.drawable.ic_language, ui.t("language")))
        val langRow = ui.hbox()
        for ((code, name) in languages) {
            langRow.addView(ui.chip(name, p.lang == code) {
                if (p.lang != code) {
                    p.lang = code
                    act.applyTheme()
                }
            }, ui.lp(WRAP, WRAP, 0f, 3))
        }
        box.addView(langRow)

        // ---- Theme ----
        box.addView(header(R.drawable.ic_palette, ui.t("theme")))
        var i = 0
        while (i < presets.size) {
            val row = ui.hbox()
            row.addView(presetCard(presets[i]), ui.lp(0, WRAP, 1f, 3))
            if (i + 1 < presets.size) {
                row.addView(presetCard(presets[i + 1]), ui.lp(0, WRAP, 1f, 3))
            } else {
                row.addView(View(act), ui.lp(0, 0, 1f, 3))
            }
            box.addView(row, ui.lp(MATCH, WRAP))
            i += 2
        }

        val card = ui.card()
        card.addView(ui.label(ui.t("accent"), 13f))
        val hs = HorizontalScrollView(act)
        hs.isHorizontalScrollBarEnabled = false
        val pal = ui.hbox()
        pal.setPadding(0, ui.dp(8), 0, ui.dp(2))
        for (c in palette) {
            val sw = View(act)
            sw.background = ui.rect(c, if (c == p.accent) p.text else 0x55888888, if (c == p.accent) 2 else 1)
            sw.setOnClickListener {
                p.accent = c
                act.applyTheme()
            }
            pal.addView(sw, ui.lp(ui.dp(38), ui.dp(38), 0f, 3))
        }
        hs.addView(pal)
        card.addView(hs)
        val lpCard = ui.lp(MATCH, WRAP)
        lpCard.topMargin = ui.dp(6)
        box.addView(card, lpCard)

        // ---- Shape ----
        box.addView(header(R.drawable.ic_tune, ui.t("shape")))
        val shape = ui.card()
        val preview = View(act)
        preview.background = ui.rect(p.accent)
        shape.addView(seekRow(ui.t("radius"), 0, 32, p.radius, "dp", { v ->
            val d = android.graphics.drawable.GradientDrawable()
            d.setColor(p.accent)
            d.cornerRadius = ui.dp(v).toFloat()
            preview.background = d
        }) { p.radius = it; act.applyTheme() })
        val pl = ui.lp(ui.dp(64), ui.dp(40))
        pl.topMargin = ui.dp(6)
        shape.addView(preview, pl)
        box.addView(shape, ui.lp(MATCH, WRAP))

        // ---- Editor ----
        box.addView(header(R.drawable.ic_text, ui.t("editor_set")))
        val ed = ui.card()
        ed.addView(seekRow(ui.t("font_size"), 8, 28, p.fontSize, "sp", null) { p.fontSize = it; act.applyTheme() })
        ed.addView(seekRow(ui.t("tab_size"), 2, 8, p.tabSize, "", null) { p.tabSize = it; act.applyTheme() })
        ed.addView(ui.switchRow(ui.t("line_numbers"), "", p.lineNumbers) { p.lineNumbers = it; act.applyTheme() })
        ed.addView(ui.switchRow(ui.t("word_wrap"), "", p.wordWrap) { p.wordWrap = it; act.applyTheme() })
        ed.addView(ui.switchRow(ui.t("syntax"), "", p.highlight) { p.highlight = it; act.applyTheme() })
        ed.addView(ui.switchRow(ui.t("autosave"), "", p.autoSave) { p.autoSave = it })
        ed.addView(ui.switchRow(ui.t("autocomplete"), ui.t("autocomplete_sub"), p.autoComplete) { p.autoComplete = it })
        ed.addView(ui.switchRow(ui.t("syntax_check"), "", p.syntaxCheck) { p.syntaxCheck = it })
        val posRow = ui.hbox()
        posRow.setPadding(ui.dp(2), ui.dp(8), ui.dp(2), ui.dp(8))
        posRow.addView(ui.label(ui.t("tabs_pos"), 14f), ui.lp(0, WRAP, 1f))
        posRow.addView(ui.chip(ui.t("pos_top"), !p.tabsBottom) {
            if (p.tabsBottom) {
                p.tabsBottom = false
                act.applyTheme()
            }
        }, ui.lp(WRAP, WRAP, 0f, 3))
        posRow.addView(ui.chip(ui.t("pos_bottom"), p.tabsBottom) {
            if (!p.tabsBottom) {
                p.tabsBottom = true
                act.applyTheme()
            }
        }, ui.lp(WRAP, WRAP, 0f, 3))
        ed.addView(posRow)
        ed.addView(ui.switchRow(ui.t("auto_scroll"), ui.t("auto_scroll_sub"), p.autoScroll) { p.autoScroll = it; act.applyTheme() })
        ed.addView(seekRow(ui.t("visible_lines"), 0, 20, p.visibleLines, "", null) { p.visibleLines = it; act.applyTheme() })
        ed.addView(ui.label(ui.t("vl_hint"), 11f, ui.dim))
        box.addView(ed, ui.lp(MATCH, WRAP))

        // ---- Font ----
        box.addView(header(R.drawable.ic_text, ui.t("font")))
        val fc = ui.card()
        val sample = ui.label("The quick brown fox 0O1lI {}[]() => #", 14f)
        sample.typeface = ui.codeFont
        fc.addView(sample)
        val fs = HorizontalScrollView(act)
        fs.isHorizontalScrollBarEnabled = false
        val frow = ui.hbox()
        frow.setPadding(0, ui.dp(10), 0, ui.dp(4))
        for ((k, name) in FontUtil.builtins) {
            frow.addView(ui.chip(name, p.fontFamily == k) {
                p.fontFamily = k
                act.applyTheme()
            }, ui.lp(WRAP, WRAP, 0f, 3))
        }
        val have = FontUtil.installed(act)
        for (f in have) {
            val key = "file:" + f.absolutePath
            frow.addView(ui.chip(f.nameWithoutExtension, p.fontFamily == key) {
                p.fontFamily = key
                act.applyTheme()
            }, ui.lp(WRAP, WRAP, 0f, 3))
        }
        fs.addView(frow)
        fc.addView(fs)
        val dl = ui.hbox()
        val dls = HorizontalScrollView(act)
        dls.isHorizontalScrollBarEnabled = false
        for ((id, name) in FontUtil.downloadable) {
            if (have.any { it.nameWithoutExtension == id }) continue
            dl.addView(ui.chip("⬇ $name") {
                ui.toast(ui.t("wait"))
                FontUtil.download(act, act.repoName(), id) { ok, msg ->
                    act.runOnUiThread {
                        if (ok) {
                            p.fontFamily = "file:$msg"
                            act.applyTheme()
                        } else {
                            ui.toast(ui.t("font_fail") + " (" + msg + ")")
                        }
                    }
                }
            }, ui.lp(WRAP, WRAP, 0f, 3))
        }
        dls.addView(dl)
        fc.addView(dls)
        fc.addView(ui.button(ui.t("font_add"), false, R.drawable.ic_add) {
            val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
            i.addCategory(Intent.CATEGORY_OPENABLE)
            i.type = "*/*"
            act.launch(i) { data ->
                val uri = data?.data
                if (uri != null) {
                    try {
                        var name = "custom.ttf"
                        act.contentResolver.query(uri, null, null, null, null)?.use { c ->
                            val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                            if (idx >= 0 && c.moveToFirst()) name = c.getString(idx)
                        }
                        val out = File(FontUtil.dir(act), File(name).name)
                        act.contentResolver.openInputStream(uri)?.use { ins -> out.outputStream().use { o -> ins.copyTo(o) } }
                        p.fontFamily = "file:" + out.absolutePath
                        act.applyTheme()
                    } catch (e: Exception) {
                        ui.toast(e.message ?: "Error")
                    }
                }
            }
        }, ui.lp(MATCH, WRAP, 0f, 2))
        box.addView(fc, ui.lp(MATCH, WRAP))

        // ---- Storage ----
        box.addView(header(R.drawable.ic_storage, ui.t("storage")))
        val sc = ui.card()
        sc.addView(ui.label(ui.t("ws_path"), 12f, ui.dim))
        sc.addView(ui.label(act.workspaceDir.absolutePath, 13f, p.text, true))
        val granted = act.hasStorageAccess()
        val gl = ui.label(if (granted) ui.t("granted") else ui.t("not_granted"), 12f, if (granted) 0xFF98C379.toInt() else ui.danger)
        gl.setPadding(0, ui.dp(8), 0, ui.dp(4))
        sc.addView(gl)
        if (!granted) sc.addView(ui.button(ui.t("grant"), true, R.drawable.ic_storage) { act.requestStorage() }, ui.lp(WRAP, WRAP, 0f, 2))
        val srow = ui.hbox()
        srow.setPadding(0, ui.dp(8), 0, 0)
        srow.addView(ui.chip(ui.t("ws_default"), p.workspacePath.isBlank()) { setWorkspace("") }, ui.lp(WRAP, WRAP, 0f, 3))
        srow.addView(ui.chip("/sdcard/XDroid", p.workspacePath == "/storage/emulated/0/XDroid") {
            setWorkspace("/storage/emulated/0/XDroid")
        }, ui.lp(WRAP, WRAP, 0f, 3))
        srow.addView(ui.chip(ui.t("ws_custom")) {
            ui.prompt(ui.t("ws_path"), ui.t("path_hint"), p.workspacePath.ifBlank { ui.t("path_hint") }) { s ->
                if (s.isNotBlank()) setWorkspace(s)
            }
        }, ui.lp(WRAP, WRAP, 0f, 3))
        val sh = HorizontalScrollView(act)
        sh.isHorizontalScrollBarEnabled = false
        sh.addView(srow)
        sc.addView(sh)
        box.addView(sc, ui.lp(MATCH, WRAP))

        // ---- Output ----
        box.addView(header(R.drawable.ic_list, ui.t("output_sec")))
        val oc = ui.card()
        oc.addView(ui.switchRow(ui.t("keep_output"), ui.t("keep_output_sub"), p.keepOutput) { p.keepOutput = it })
        box.addView(oc, ui.lp(MATCH, WRAP))

        // ---- Advanced colours ----
        box.addView(header(R.drawable.ic_palette, ui.t("advanced")))
        val adv = ui.card()
        adv.addView(colorRow(ui.t("c_accent"), { p.accent }, { p.accent = it }))
        adv.addView(colorRow(ui.t("c_bg"), { p.bg }, { p.bg = it }))
        adv.addView(colorRow(ui.t("c_surface"), { p.surface }, { p.surface = it }))
        adv.addView(colorRow(ui.t("c_text"), { p.text }, { p.text = it }))
        box.addView(adv, ui.lp(MATCH, WRAP))

        // ---- Reset + About ----
        val rl = ui.lp(MATCH, WRAP)
        rl.topMargin = ui.dp(18)
        box.addView(ui.button(ui.t("reset"), false, R.drawable.ic_refresh) {
            ui.confirm(ui.t("reset_q")) {
                p.reset()
                L.lang = "en"
                act.applyTheme()
            }
        }, rl)

        box.addView(header(R.drawable.ic_info, ui.t("about")))
        val ab = ui.card()
        val abHead = ui.hbox()
        abHead.addView(ui.label("X", 26f, p.accent, true))
        abHead.addView(ui.label("-Droid", 26f, p.text, true))
        ab.addView(abHead)
        ab.addView(ui.label("Version 1.0", 11f, ui.dim))
        val abBy = ui.hbox()
        abBy.setPadding(0, ui.dp(10), 0, ui.dp(2))
        abBy.addView(ui.iconView(R.drawable.ic_person, p.accent, 20))
        val abT = ui.label(ui.t("made_by") + " ", 13f, ui.dim)
        abT.setPadding(ui.dp(8), 0, 0, 0)
        abBy.addView(abT)
        abBy.addView(ui.label("Syntax X", 15f, p.accent, true))
        ab.addView(abBy)
        ab.addView(ui.label(ui.t("about_text"), 12f, ui.dim))
        box.addView(ab, ui.lp(MATCH, WRAP))

        // keep the scroll position after a theme/setting change recreates the activity
        val y = p.settingsScroll
        if (y > 0) {
            p.settingsScroll = 0
            view.viewTreeObserver.addOnGlobalLayoutListener(object : ViewTreeObserver.OnGlobalLayoutListener {
                override fun onGlobalLayout() {
                    if (box.height > y) {
                        view.scrollTo(0, y)
                        view.viewTreeObserver.removeOnGlobalLayoutListener(this)
                    }
                }
            })
        }
    }

    private fun setWorkspace(path: String) {
        if (path.isEmpty()) {
            p.workspacePath = ""
            act.applyTheme()
            return
        }
        val ok = try {
            val f = File(path)
            f.mkdirs()
            f.isDirectory && f.canWrite()
        } catch (e: Exception) {
            false
        }
        if (!ok) {
            ui.toast(ui.t("path_fail"))
            if (!act.hasStorageAccess()) act.requestStorage()
        } else {
            p.workspacePath = path
            act.applyTheme()
        }
    }

    private fun presetCard(pr: Preset): View {
        val c = ui.vbox()
        c.setPadding(ui.dp(12), ui.dp(12), ui.dp(12), ui.dp(12))
        val current = pr.accent == p.accent && pr.bg == p.bg
        c.background = ui.ripple(ui.rect(pr.bg, if (current) pr.accent else pr.text and 0x33FFFFFF or 0x33000000, if (current) 2 else 1))
        c.addView(ui.label(ui.t(pr.key), 12f, pr.text, true))
        val dots = ui.hbox()
        dots.setPadding(0, ui.dp(8), 0, 0)
        for (col in intArrayOf(pr.accent, pr.surface, pr.text)) {
            val d = View(act)
            d.background = ui.rect(col, 0x55888888, 1)
            dots.addView(d, ui.lp(ui.dp(18), ui.dp(18), 0f, 2))
        }
        c.addView(dots)
        c.setOnClickListener {
            p.setColors(pr.accent, pr.bg, pr.surface, pr.text)
            act.applyTheme()
        }
        return c
    }

    private fun colorRow(title: String, get: () -> Int, set: (Int) -> Unit): View {
        val col = ui.vbox()
        col.setPadding(0, ui.dp(6), 0, ui.dp(4))
        col.addView(ui.label(title, 12f, ui.dim))
        val row = ui.hbox()
        val sw = View(act)
        sw.background = ui.rect(get(), 0x88888888.toInt(), 1)
        row.addView(sw, ui.lp(ui.dp(38), ui.dp(38), 0f, 2))
        val e = ui.edit("#RRGGBB", hex(get()))
        e.setSingleLine(true)
        row.addView(e, ui.lp(0, WRAP, 1f, 2))
        row.addView(ui.button(ui.t("set")) {
            val c = parse(e.text.toString().trim())
            if (c == null) {
                ui.toast(ui.t("bad_hex"))
            } else {
                set(c or 0xFF000000.toInt())
                act.applyTheme()
            }
        }, ui.lp(WRAP, WRAP, 0f, 2))
        col.addView(row, ui.lp(MATCH, WRAP))
        return col
    }

    private fun seekRow(
        title: String, min: Int, max: Int, cur: Int, unit: String,
        live: ((Int) -> Unit)?, onSet: (Int) -> Unit
    ): View {
        val box = ui.vbox()
        box.setPadding(0, ui.dp(4), 0, ui.dp(2))
        val lab = ui.label("$title: $cur$unit", 13f)
        box.addView(lab, ui.lp(MATCH, WRAP))
        val sb = SeekBar(act)
        sb.max = max - min
        sb.progress = cur - min
        sb.progressTintList = ColorStateList.valueOf(p.accent)
        sb.thumbTintList = ColorStateList.valueOf(p.accent)
        sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, v: Int, fromUser: Boolean) {
                lab.text = "$title: ${v + min}$unit"
                if (fromUser && live != null) live(v + min)
            }

            override fun onStartTrackingTouch(s: SeekBar?) {}

            override fun onStopTrackingTouch(s: SeekBar?) {
                if (s != null) onSet(s.progress + min)
            }
        })
        box.addView(sb, ui.lp(MATCH, WRAP))
        return box
    }
}
