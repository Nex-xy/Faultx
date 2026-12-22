package com.xdroid.app

import android.content.Context

class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("xdroid_prefs", Context.MODE_PRIVATE)

    var accent: Int
        get() = sp.getInt("accent", 0xFFE50914.toInt())
        set(v) { sp.edit().putInt("accent", v).apply() }
    var bg: Int
        get() = sp.getInt("bg", 0xFF000000.toInt())
        set(v) { sp.edit().putInt("bg", v).apply() }
    var surface: Int
        get() = sp.getInt("surface", 0xFF121212.toInt())
        set(v) { sp.edit().putInt("surface", v).apply() }
    var text: Int
        get() = sp.getInt("text", 0xFFEDEDED.toInt())
        set(v) { sp.edit().putInt("text", v).apply() }

    /** কোণার রেডিয়াস (dp). ডিফল্ট 0 = চতুর্ভুজ */
    var radius: Int
        get() = sp.getInt("radius", 0)
        set(v) { sp.edit().putInt("radius", v).apply() }
    var fontSize: Int
        get() = sp.getInt("fontSize", 14)
        set(v) { sp.edit().putInt("fontSize", v).apply() }
    var tabSize: Int
        get() = sp.getInt("tabSize", 4)
        set(v) { sp.edit().putInt("tabSize", v).apply() }

    var lineNumbers: Boolean
        get() = sp.getBoolean("lineNumbers", true)
        set(v) { sp.edit().putBoolean("lineNumbers", v).apply() }
    var wordWrap: Boolean
        get() = sp.getBoolean("wordWrap", false)
        set(v) { sp.edit().putBoolean("wordWrap", v).apply() }
    var highlight: Boolean
        get() = sp.getBoolean("highlight", true)
        set(v) { sp.edit().putBoolean("highlight", v).apply() }
    var autoSave: Boolean
        get() = sp.getBoolean("autoSave", true)
        set(v) { sp.edit().putBoolean("autoSave", v).apply() }

    /** File tabs position in the editor: false = top, true = bottom */
    var tabsBottom: Boolean
        get() = sp.getBoolean("tabsBottom", false)
        set(v) { sp.edit().putBoolean("tabsBottom", v).apply() }
    /** Scroll the editor to follow the cursor while typing */
    var autoScroll: Boolean
        get() = sp.getBoolean("autoScroll", true)
        set(v) { sp.edit().putBoolean("autoScroll", v).apply() }
    /** Lines visible in the editor while the keyboard is open (0 = auto) */
    var visibleLines: Int
        get() = sp.getInt("visibleLines", 0)
        set(v) { sp.edit().putInt("visibleLines", v).apply() }
    /** Keep output of previous runs in the Output tab (default off) */
    var keepOutput: Boolean
        get() = sp.getBoolean("keepOutput", false)
        set(v) { sp.edit().putBoolean("keepOutput", v).apply() }

    var fontFamily: String
        get() = sp.getString("fontFamily", "monospace") ?: "monospace"
        set(v) { sp.edit().putString("fontFamily", v).apply() }
    /** "" = default app folder, otherwise an absolute path (e.g. /storage/emulated/0/XDroid) */
    var workspacePath: String
        get() = sp.getString("workspacePath", "") ?: ""
        set(v) { sp.edit().putString("workspacePath", v).apply() }
    var autoComplete: Boolean
        get() = sp.getBoolean("autoComplete", true)
        set(v) { sp.edit().putBoolean("autoComplete", v).apply() }
    var syntaxCheck: Boolean
        get() = sp.getBoolean("syntaxCheck", true)
        set(v) { sp.edit().putBoolean("syntaxCheck", v).apply() }
    var askedStorage: Boolean
        get() = sp.getBoolean("askedStorage", false)
        set(v) { sp.edit().putBoolean("askedStorage", v).apply() }
    var settingsScroll: Int
        get() = sp.getInt("settingsScroll", 0)
        set(v) { sp.edit().putInt("settingsScroll", v).apply() }

    var lang: String
        get() = sp.getString("lang", "en") ?: "en"
        set(v) { sp.edit().putString("lang", v).apply() }

    var repo: String
        get() = sp.getString("repo", "") ?: ""
        set(v) { sp.edit().putString("repo", v).apply() }

    var tab: Int
        get() = sp.getInt("tab", 0)
        set(v) { sp.edit().putInt("tab", v).apply() }
    var lastFile: String
        get() = sp.getString("lastFile", "") ?: ""
        set(v) { sp.edit().putString("lastFile", v).apply() }

    fun setColors(accent: Int, bg: Int, surface: Int, text: Int) {
        sp.edit().putInt("accent", accent).putInt("bg", bg)
            .putInt("surface", surface).putInt("text", text).apply()
    }

    fun reset() {
        val last = lastFile
        val ask = askedStorage
        sp.edit().clear().apply()
        lastFile = last
        askedStorage = ask
    }
}
