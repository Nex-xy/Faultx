package com.xdroid.app

import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.chaquo.python.Python
import java.io.BufferedWriter
import java.io.File

/** Real Android shell (/system/bin/sh) + built-in `python file.py` and `pip` commands. */
class TerminalPage(private val act: MainActivity) {
    private val ui = act.ui
    private val p = act.prefs
    val view: LinearLayout = ui.vbox()
    private val out = TextView(act)
    private val scroll = ScrollView(act)
    private val input = EditText(act)
    private val prompt = ui.label("$", 14f, p.accent, true)
    private val handler = Handler(Looper.getMainLooper())
    private var proc: Process? = null
    private var writer: BufferedWriter? = null
    private var cwd: File = act.workspaceDir
    private val history = ArrayList<String>()
    private var hIdx = 0
    private var pyFromTerm = false
    private val ansi = Regex("\u001B\\[[0-9;?]*[A-Za-z]")

    init {
        view.setBackgroundColor(p.bg)

        val top = ui.hbox()
        top.setPadding(ui.dp(8), ui.dp(2), ui.dp(8), ui.dp(2))
        top.setBackgroundColor(p.surface)
        top.addView(ui.iconBtn(R.drawable.ic_stop, ui.danger) { stopAll() }, ui.lp(ui.dp(44), ui.dp(44)))
        top.addView(ui.iconBtn(R.drawable.ic_copy, p.text) {
            UiBridge.clipboardSet(out.text.toString())
            ui.toast(ui.t("copied"))
        }, ui.lp(ui.dp(44), ui.dp(44)))
        top.addView(ui.iconBtn(R.drawable.ic_clear, p.text) { out.text = "" }, ui.lp(ui.dp(44), ui.dp(44)))
        top.addView(ui.iconBtn(R.drawable.ic_refresh, p.text) { restartShell() }, ui.lp(ui.dp(44), ui.dp(44)))
        view.addView(top, ui.lp(MATCH, WRAP))

        out.typeface = ui.codeFont
        out.textSize = p.fontSize.toFloat()
        out.setTextColor(p.text)
        out.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10))
        out.setTextIsSelectable(true)
        out.text = ui.t("term_welcome")
        if (!File(act.binDir, "busybox").exists()) out.append(ui.t("tools_hint"))
        scroll.addView(out)
        view.addView(scroll, ui.lp(MATCH, 0, 1f))

        // quick keys
        val qs = HorizontalScrollView(act)
        qs.isHorizontalScrollBarEnabled = false
        val qr = ui.hbox()
        qr.setPadding(ui.dp(6), ui.dp(4), ui.dp(6), 0)
        qr.setBackgroundColor(p.surface)
        fun q(t: String, a: () -> Unit) {
            qr.addView(ui.key(t, a), ui.lp(WRAP, WRAP, 0f, 1))
        }
        q("ls") { run("ls -la") }
        q("pwd") { run("pwd") }
        q("/sdcard") { run("cd /sdcard") }
        q("storage") { run("storage") }
        q("python") { input.setText("python "); input.setSelection(input.text.length) }
        q("pip") { input.setText("pip install "); input.setSelection(input.text.length) }
        q("pip list") { run("pip list") }
        q("clear") { out.text = "" }
        qr.addView(ui.iconBtn(R.drawable.ic_up, p.text) { hist(-1) }, ui.lp(ui.dp(40), ui.dp(36)))
        qr.addView(ui.iconBtn(R.drawable.ic_down, p.text) { hist(1) }, ui.lp(ui.dp(40), ui.dp(36)))
        qs.addView(qr)
        view.addView(qs, ui.lp(MATCH, WRAP))

        val row = ui.hbox()
        row.setBackgroundColor(p.surface)
        row.setPadding(ui.dp(8), ui.dp(6), ui.dp(4), ui.dp(6))
        prompt.setPadding(ui.dp(4), 0, ui.dp(8), 0)
        row.addView(prompt, ui.lp(WRAP, WRAP))
        input.setTextColor(p.text)
        input.setHintTextColor(ui.dim)
        input.hint = ui.t("term_hint")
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

        startShell()
    }

    private fun append(raw: String) {
        val s = ansi.replace(raw, "")
        out.append(s)
        if (out.length() > 200000) {
            val t = out.text
            out.text = t.subSequence(t.length - 120000, t.length)
        }
        scroll.post { scroll.scrollTo(0, out.bottom) }
    }

    private fun alive(): Boolean =
        try {
            proc?.exitValue()
            false
        } catch (e: IllegalThreadStateException) {
            true
        } catch (e: Exception) {
            false
        }

    private fun startShell() {
        try {
            val pb = ProcessBuilder("/system/bin/sh")
            pb.directory(act.workspaceDir)
            pb.redirectErrorStream(true)
            val env = pb.environment()
            env["HOME"] = act.workspaceDir.absolutePath
            env["TERM"] = "dumb"
            env["PATH"] = act.binDir.absolutePath + ":/system/bin:/system/xbin"
            env["TMPDIR"] = act.cacheDir.absolutePath
            env["PYTHONIOENCODING"] = "utf-8"
            val pr = pb.start()
            proc = pr
            writer = pr.outputStream.bufferedWriter()
            cwd = act.workspaceDir
            Thread {
                try {
                    val r = pr.inputStream.reader()
                    val buf = CharArray(2048)
                    while (true) {
                        val n = r.read(buf)
                        if (n < 0) break
                        val s = String(buf, 0, n)
                        handler.post { append(s) }
                    }
                } catch (e: Exception) {
                }
                handler.post { append("\n[shell exited]\n") }
            }.start()
        } catch (e: Exception) {
            append("Shell unavailable: " + e.message + "\n")
        }
    }

    private fun restartShell() {
        try {
            proc?.destroy()
        } catch (e: Exception) {
        }
        startShell()
    }

    private fun stopAll() {
        if (PyRunner.running) {
            PyRunner.stop()
        } else {
            restartShell()
        }
    }

    private fun hist(d: Int) {
        if (history.isEmpty()) return
        hIdx = (hIdx + d).coerceIn(0, history.size)
        val t = if (hIdx >= history.size) "" else history[hIdx]
        input.setText(t)
        input.setSelection(t.length)
    }

    private fun submit() {
        val line = input.text.toString()
        input.setText("")
        if (PyRunner.running && pyFromTerm) {
            append(line + "\n")
            PyRunner.sendInput(line)
            return
        }
        if (line.isBlank()) return
        run(line.trim())
    }

    private fun run(cmd: String) {
        history.add(cmd)
        hIdx = history.size
        append("$ " + cmd + "\n")
        val parts = cmd.split(Regex("\\s+"))
        val head = parts[0]
        when {
            cmd == "clear" -> out.text = ""
            head == "python" || head == "python3" -> runPython(cmd, parts)
            head == "tools" -> tools(parts)
            head == "storage" -> {
                append(if (act.hasStorageAccess()) "Storage access: granted\nTry: cd /sdcard && ls\n" else "Storage access not granted. Opening the permission screen...\n")
                if (!act.hasStorageAccess()) act.requestStorage()
            }
            head == "pip" || head == "pip3" -> runPip(parts)
            else -> shell(cmd)
        }
    }

    private fun shell(cmd: String) {
        if (!alive()) startShell()
        if (cmd == "cd" || cmd.startsWith("cd ")) {
            val arg = cmd.removePrefix("cd").trim()
            val t = if (arg.isEmpty() || arg == "~") act.workspaceDir
            else if (arg.startsWith("/")) File(arg) else File(cwd, arg)
            if (t.isDirectory) cwd = t.canonicalFile
        }
        try {
            val w = writer
            if (w != null) {
                w.write(cmd + "\n")
                w.flush()
            }
        } catch (e: Exception) {
            append("[error] " + e.message + "\n")
        }
    }

    private fun tools(parts: List<String>) {
        if (parts.size > 1 && parts[1] == "install") {
            val sink = PyOutImpl { s -> append(s) }
            Thread {
                var ok = false
                try {
                    ok = Python.getInstance().getModule("xshell")
                        .callAttr("install_tools", act.binDir.absolutePath, repoName(), sink).toBoolean()
                } catch (e: Throwable) {
                    sink.write("[error] " + e.toString() + "\n")
                }
                handler.post {
                    sink.flush()
                    if (ok) restartShell()
                }
            }.start()
        } else {
            append("usage: tools install   (adds ls, grep, sed, awk, tar, wget, vi... like Termux)\n")
        }
    }

    private fun runPython(cmd: String, parts: List<String>) {
        if (parts.size < 2) {
            append("usage: python script.py | python -c \"code\" | python -m pip install name\n")
            return
        }
        if (parts[1] == "--version" || parts[1] == "-V") {
            append("Python 3.11 (Chaquopy)\n")
            return
        }
        if (parts.size >= 3 && parts[1] == "-m" && parts[2] == "pip") {
            runPip(listOf("pip") + parts.drop(3))
            return
        }
        if (parts[1] == "-c") {
            var code = cmd.substring(cmd.indexOf("-c") + 2).trim()
            if (code.length >= 2 && (code.first() == '"' || code.first() == '\'') && code.last() == code.first()) {
                code = code.substring(1, code.length - 1)
            }
            if (PyRunner.running) {
                append(ui.t("busy_stop") + "\n")
                return
            }
            val tmp = File(cwd, ".xd_cmd.py")
            tmp.writeText(code + "\n")
            pyFromTerm = true
            PyRunner.run(tmp, { append(it) }) {
                tmp.delete()
                pyFromTerm = false
            }
            return
        }
        val f = if (parts[1].startsWith("/")) File(parts[1]) else File(cwd, parts[1])
        if (!f.isFile) {
            append("python: can't open file '" + parts[1] + "'\n")
            return
        }
        if (PyRunner.running) {
            append(ui.t("busy_stop") + "\n")
            return
        }
        pyFromTerm = true
        PyRunner.run(f, { append(it) }) {
            pyFromTerm = false
        }
    }

    private fun repoName(): String {
        val r = p.repo
        if (r.isNotBlank()) return r
        return try {
            act.assets.open("repo.txt").bufferedReader().use { it.readText().trim() }
        } catch (e: Exception) {
            ""
        }
    }

    private fun runPip(parts: List<String>) {
        val sub = if (parts.size > 1) parts[1] else ""
        val site = act.siteDir.absolutePath
        val libs = act.libsDir.absolutePath
        val repo = repoName()
        val sink = PyOutImpl { s -> append(s) }
        Thread {
            try {
                val py = Python.getInstance()
                val xp = py.getModule("xpip")
                val xl = py.getModule("xlib")
                when (sub) {
                    "install" -> for (n in parts.drop(2)) {
                        if (!n.startsWith("-")) xl.callAttr("smart_install", n, repo, libs, site, sink)
                    }
                    "uninstall" -> for (n in parts.drop(2)) {
                        if (!n.startsWith("-")) {
                            val ok = xl.callAttr("remove_pack", n, libs).toBoolean() ||
                                xp.callAttr("uninstall", n, site).toBoolean()
                            sink.write(if (ok) "Removed $n\n" else "$n is not installed by you\n")
                        }
                    }
                    "list" -> {
                        for (s in xl.callAttr("list_packs", libs).toString().trim('[', ']').split(",")) {
                            if (s.isNotBlank()) sink.write(s.trim().trim('"') + "  (library pack)\n")
                        }
                        for (s in xp.callAttr("list_installed", site).asList()) sink.write(s.toString() + "\n")
                        for (s in xp.callAttr("list_bundled", site).asList()) sink.write(s.toString() + "  (built-in)\n")
                    }
                    else -> sink.write("usage: pip install|uninstall|list <name>\n")
                }
            } catch (e: Throwable) {
                sink.write("[error] " + e.toString() + "\n")
            }
            handler.post { sink.flush() }
        }.start()
    }
}
