package com.xdroid.app

import android.content.Intent
import android.os.Environment
import android.provider.OpenableColumns
import android.text.TextUtils
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** In-memory clipboard for copy / cut / paste between folders. */
object FileClip {
    var files: List<File> = emptyList()
    var cut = false
}

class FilesPage(private val act: MainActivity) {
    private val ui = act.ui
    private val p = act.prefs
    val view: LinearLayout = ui.vbox()
    var dir: File = act.workspaceDir
    private val pathTv = ui.label("", 12f, p.text, true)
    private val list = ui.vbox()
    private val sv = ScrollView(act)
    private val fmt = SimpleDateFormat("d MMM, HH:mm", Locale.getDefault())

    private val normalBar = ui.hbox()
    private val selBar = ui.hbox()
    private val countTv = ui.label("", 14f, p.text, true)
    private lateinit var pasteBtn: ImageView
    private val selected = LinkedHashSet<String>()
    private var selecting = false
    private var shownDir = ""

    init {
        view.setBackgroundColor(p.bg)

        // ---- normal bar ----
        normalBar.setPadding(ui.dp(8), ui.dp(2), ui.dp(4), ui.dp(2))
        normalBar.setBackgroundColor(p.surface)
        normalBar.addView(ui.iconBtn(R.drawable.ic_up, p.accent) { up() }, ui.lp(ui.dp(44), ui.dp(44)))
        pathTv.setSingleLine(true)
        pathTv.ellipsize = TextUtils.TruncateAt.START
        pathTv.setOnClickListener { locations() }
        normalBar.addView(pathTv, ui.lp(0, WRAP, 1f))
        pasteBtn = ui.iconBtn(R.drawable.ic_paste, p.accent) { paste() }
        normalBar.addView(pasteBtn, ui.lp(ui.dp(42), ui.dp(44)))
        normalBar.addView(ui.iconBtn(R.drawable.ic_search, p.text) { searchFiles() }, ui.lp(ui.dp(42), ui.dp(44)))
        normalBar.addView(ui.iconBtn(R.drawable.ic_storage, p.text) { locations() }, ui.lp(ui.dp(42), ui.dp(44)))
        normalBar.addView(ui.iconBtn(R.drawable.ic_add, p.accent) { addMenu() }, ui.lp(ui.dp(42), ui.dp(44)))
        view.addView(normalBar, ui.lp(MATCH, WRAP))

        // ---- selection bar ----
        selBar.setPadding(ui.dp(4), ui.dp(2), ui.dp(4), ui.dp(2))
        selBar.setBackgroundColor(p.surface)
        selBar.addView(ui.iconBtn(R.drawable.ic_close, p.text) { exitSelect() }, ui.lp(ui.dp(44), ui.dp(44)))
        countTv.setPadding(ui.dp(4), 0, 0, 0)
        selBar.addView(countTv, ui.lp(0, WRAP, 1f))
        selBar.addView(ui.iconBtn(R.drawable.ic_select, p.accent) { selectAll() }, ui.lp(ui.dp(42), ui.dp(44)))
        selBar.addView(ui.iconBtn(R.drawable.ic_copy, p.text) { clipSelected(false) }, ui.lp(ui.dp(42), ui.dp(44)))
        selBar.addView(ui.iconBtn(R.drawable.ic_cut, p.text) { clipSelected(true) }, ui.lp(ui.dp(42), ui.dp(44)))
        selBar.addView(ui.iconBtn(R.drawable.ic_zip, p.text) { zipSelected() }, ui.lp(ui.dp(42), ui.dp(44)))
        selBar.addView(ui.iconBtn(R.drawable.ic_delete, ui.danger) { deleteSelected() }, ui.lp(ui.dp(42), ui.dp(44)))
        selBar.visibility = android.view.View.GONE
        view.addView(selBar, ui.lp(MATCH, WRAP))

        list.setPadding(ui.dp(8), ui.dp(8), ui.dp(8), ui.dp(16))
        sv.addView(list)
        view.addView(sv, ui.lp(MATCH, 0, 1f))
    }

    // ================= navigation =================
    fun canGoUp(): Boolean = dir.parentFile != null && dir.absolutePath != "/"

    fun up() {
        val par = dir.parentFile
        if (par != null) {
            selected.clear()
            selecting = false
            dir = par
            refresh()
        }
    }

    /** Back button: returns true if it handled the press inside the Files tab. */
    fun back(): Boolean {
        if (selecting) {
            exitSelect()
            return true
        }
        val ws = act.workspaceDir.absolutePath
        val cur = dir.absolutePath
        return if (cur == ws) {
            false
        } else if (cur.startsWith("$ws/")) {
            up()
            true
        } else {
            dir = act.workspaceDir
            refresh()
            true
        }
    }

    private fun locations() {
        val items = ArrayList<MenuItem>()
        items.add(MenuItem(R.drawable.ic_home, ui.t("workspace")) { goTo(act.workspaceDir) })
        items.add(MenuItem(R.drawable.ic_storage, ui.t("phone_storage")) { goTo(Environment.getExternalStorageDirectory()) })
        items.add(MenuItem(R.drawable.ic_download, ui.t("downloads")) {
            goTo(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS))
        })
        items.add(MenuItem(R.drawable.ic_folder, ui.t("app_files")) { goTo(act.filesDir) })
        items.add(MenuItem(R.drawable.ic_search, ui.t("go_path")) {
            ui.prompt(ui.t("go_path"), "/sdcard/...", dir.absolutePath) { s -> goTo(File(s)) }
        })
        ui.menu(ui.t("locations"), items)
    }

    private fun goTo(f: File) {
        if (f.isDirectory) {
            selected.clear()
            selecting = false
            dir = f
            refresh()
        } else {
            ui.toast(ui.t("no_access"))
        }
    }

    // ================= listing =================
    private fun human(n: Long): String = when {
        n < 1024 -> "$n B"
        n < 1024 * 1024 -> "${n / 1024} KB"
        else -> "${n / (1024 * 1024)} MB"
    }

    private fun ext(f: File): String = f.extension.lowercase()

    private fun updateBars() {
        normalBar.visibility = if (selecting) android.view.View.GONE else android.view.View.VISIBLE
        selBar.visibility = if (selecting) android.view.View.VISIBLE else android.view.View.GONE
        countTv.text = "${selected.size} " + ui.t("n_selected")
        pasteBtn.visibility = if (FileClip.files.isNotEmpty()) android.view.View.VISIBLE else android.view.View.GONE
    }

    fun refresh() {
        val keepY = if (shownDir == dir.absolutePath) sv.scrollY else 0
        shownDir = dir.absolutePath
        list.removeAllViews()
        pathTv.text = dir.absolutePath
        updateBars()
        val raw = dir.listFiles()
        if (raw == null) {
            val c = ui.card()
            c.addView(ui.label(ui.t("no_access"), 13f, ui.dim))
            c.addView(ui.button(ui.t("grant"), true, R.drawable.ic_storage) { act.requestStorage() }, ui.lp(WRAP, WRAP, 0f, 6))
            list.addView(c, ui.lp(MATCH, WRAP))
            return
        }
        val items = raw.sortedWith(compareBy<File>({ !it.isDirectory }, { it.name.lowercase() }))
        if (items.isEmpty()) {
            val e = ui.label(ui.t("empty_folder"), 13f, ui.dim)
            e.setPadding(ui.dp(8), ui.dp(20), ui.dp(8), 0)
            list.addView(e)
            return
        }
        for (f in items) {
            val isSel = selected.contains(f.absolutePath)
            val row = ui.hbox()
            row.setPadding(ui.dp(12), ui.dp(10), ui.dp(4), ui.dp(10))
            row.background = if (isSel) ui.ripple(ui.rect((p.accent and 0xFFFFFF) or 0x33000000, p.accent, 1)) else ui.ripple(ui.rect(p.surface))
            val e = ext(f)
            val iconRes = when {
                selecting -> if (isSel) R.drawable.ic_checkbox else R.drawable.ic_checkbox_blank
                f.isDirectory -> R.drawable.ic_folder
                e == "py" -> R.drawable.ic_code
                ImagePreview.isImage(f) -> R.drawable.ic_image
                e == "zip" -> R.drawable.ic_zip
                else -> R.drawable.ic_file
            }
            val tint = when {
                selecting -> if (isSel) p.accent else ui.dim
                f.isDirectory -> p.accent
                e == "py" -> 0xFF61AFEF.toInt()
                ImagePreview.isImage(f) -> 0xFF98C379.toInt()
                else -> ui.dim
            }
            row.addView(ui.iconView(iconRes, tint, 26))
            val col = ui.vbox()
            col.setPadding(ui.dp(12), 0, ui.dp(6), 0)
            val name = ui.label(f.name, 14f)
            name.setSingleLine(true)
            name.ellipsize = TextUtils.TruncateAt.MIDDLE
            col.addView(name)
            val sub = (if (f.isDirectory) "" else human(f.length()) + "  ") + fmt.format(Date(f.lastModified()))
            col.addView(ui.label(sub, 11f, ui.dim))
            row.addView(col, ui.lp(0, WRAP, 1f))
            if (!selecting) row.addView(ui.iconBtn(R.drawable.ic_more, ui.dim) { menu(f) }, ui.lp(ui.dp(40), ui.dp(40)))
            row.setOnClickListener { if (selecting) toggle(f) else open(f) }
            row.setOnLongClickListener {
                if (selecting) toggle(f) else startSelect(f)
                true
            }
            val lpRow = ui.lp(MATCH, WRAP)
            lpRow.bottomMargin = ui.dp(6)
            list.addView(row, lpRow)
        }
        if (keepY > 0) sv.post { sv.scrollTo(0, keepY) }
    }

    // ================= selection =================
    private fun startSelect(f: File) {
        selecting = true
        selected.add(f.absolutePath)
        refresh()
    }

    private fun toggle(f: File) {
        if (!selected.remove(f.absolutePath)) selected.add(f.absolutePath)
        if (selected.isEmpty()) selecting = false
        refresh()
    }

    private fun exitSelect() {
        selected.clear()
        selecting = false
        refresh()
    }

    private fun selectAll() {
        for (f in dir.listFiles() ?: emptyArray<File>()) selected.add(f.absolutePath)
        refresh()
    }

    private fun selectedFiles(): List<File> = selected.map { File(it) }.filter { it.exists() }

    private fun deleteSelected() {
        val files = selectedFiles()
        if (files.isEmpty()) return
        ui.confirm(ui.t("delete_n") + "\n(" + files.size + ")", ui.t("delete")) {
            for (f in files) {
                act.editor.closeIfInside(f)
                f.deleteRecursively()
            }
            exitSelect()
        }
    }

    private fun clipSelected(cut: Boolean) {
        val files = selectedFiles()
        if (files.isEmpty()) return
        FileClip.files = files
        FileClip.cut = cut
        ui.toast("${files.size} " + ui.t(if (cut) "cut_n" else "copy_n"))
        exitSelect()
    }

    private fun uniqueDest(d: File, name: String): File {
        var f = File(d, name)
        if (!f.exists()) return f
        val base = File(name).nameWithoutExtension
        val ex = File(name).extension
        var i = 1
        while (true) {
            f = File(d, base + " (copy" + (if (i > 1) " $i" else "") + ")" + (if (ex.isNotEmpty()) ".$ex" else ""))
            if (!f.exists()) return f
            i++
        }
    }

    private fun paste() {
        val items = FileClip.files
        if (items.isEmpty()) return
        val cut = FileClip.cut
        val target = dir
        Thread {
            var n = 0
            for (f in items) {
                if (!f.exists()) continue
                if (f.isDirectory && (target.absolutePath == f.absolutePath || target.absolutePath.startsWith(f.absolutePath + "/"))) continue
                val dest = uniqueDest(target, f.name)
                try {
                    if (cut) {
                        if (!f.renameTo(dest)) {
                            f.copyRecursively(dest, false)
                            f.deleteRecursively()
                        }
                        act.runOnUiThread { act.editor.retarget(f, dest) }
                    } else {
                        f.copyRecursively(dest, false)
                    }
                    n++
                } catch (e: Exception) {
                }
            }
            if (cut) FileClip.files = emptyList()
            act.runOnUiThread {
                ui.toast(ui.t("pasted") + ": $n")
                refresh()
            }
        }.start()
    }

    private fun zipSelected() {
        val files = selectedFiles()
        if (files.isEmpty()) return
        ui.prompt(ui.t("zip_name"), "archive.zip", "archive.zip") { n ->
            if (n.isEmpty()) return@prompt
            val name = if (n.endsWith(".zip")) n else "$n.zip"
            val out = uniqueDest(dir, File(name).name)
            val base = dir
            Thread {
                var ok = true
                try {
                    ZipOutputStream(out.outputStream().buffered()).use { z ->
                        for (f in files) addZip(z, f, base, out)
                    }
                } catch (e: Exception) {
                    ok = false
                }
                act.runOnUiThread {
                    ui.toast(if (ok) ui.t("zip_done") + ": " + out.name else "Error")
                    exitSelect()
                }
            }.start()
        }
    }

    private fun addZip(z: ZipOutputStream, f: File, base: File, skip: File) {
        if (f.absolutePath == skip.absolutePath) return
        val rel = f.relativeTo(base).path
        if (f.isDirectory) {
            z.putNextEntry(ZipEntry("$rel/"))
            z.closeEntry()
            f.listFiles()?.forEach { addZip(z, it, base, skip) }
        } else {
            z.putNextEntry(ZipEntry(rel))
            f.inputStream().use { it.copyTo(z) }
            z.closeEntry()
        }
    }

    private fun extract(f: File) {
        val parent = f.parentFile ?: dir
        Thread {
            var ok = true
            try {
                val dest = uniqueDest(parent, f.nameWithoutExtension)
                dest.mkdirs()
                val root = dest.canonicalPath
                ZipInputStream(f.inputStream().buffered()).use { zin ->
                    var e = zin.nextEntry
                    while (e != null) {
                        val t = File(dest, e.name)
                        if (t.canonicalPath.startsWith(root)) {
                            if (e.isDirectory) {
                                t.mkdirs()
                            } else {
                                t.parentFile?.mkdirs()
                                t.outputStream().use { zin.copyTo(it) }
                            }
                        }
                        zin.closeEntry()
                        e = zin.nextEntry
                    }
                }
            } catch (e: Exception) {
                ok = false
            }
            act.runOnUiThread {
                ui.toast(if (ok) ui.t("extracted") else "Error")
                refresh()
            }
        }.start()
    }

    // ================= search inside files =================
    private fun searchFiles() {
        ui.prompt(ui.t("search_files"), ui.t("search_hint"), "") { q ->
            if (q.isEmpty()) return@prompt
            ui.toast(ui.t("searching"))
            val root = dir
            Thread {
                val res = ArrayList<Triple<File, Int, String>>()
                val exts = setOf("py", "txt", "md", "json", "csv", "yml", "yaml", "xml", "html", "js", "css", "ini", "cfg", "toml", "sh", "log", "kt", "java")
                fun walk(d: File, depth: Int) {
                    if (res.size >= 300 || depth > 8) return
                    val ls = d.listFiles() ?: return
                    for (f in ls) {
                        if (res.size >= 300) return
                        if (f.name.startsWith(".")) continue
                        if (f.isDirectory) {
                            walk(f, depth + 1)
                        } else if (f.extension.lowercase() in exts && f.length() < 1_000_000) {
                            try {
                                var n = 0
                                f.forEachLine { l ->
                                    n++
                                    if (res.size < 300 && l.contains(q, true)) res.add(Triple(f, n, l.trim().take(70)))
                                }
                            } catch (e: Exception) {
                            }
                        }
                    }
                }
                walk(root, 0)
                act.runOnUiThread {
                    if (res.isEmpty()) {
                        ui.toast(ui.t("no_results"))
                    } else {
                        val items = res.map { (f, line, snip) ->
                            MenuItem(R.drawable.ic_code, f.relativeTo(root).path + ":" + line + "   " + snip) {
                                act.editor.open(f)
                                act.select(0)
                                act.editor.findFromOutside(q, line)
                            }
                        }
                        ui.menu(res.size.toString() + " " + ui.t("results_n"), items)
                    }
                }
            }.start()
        }
    }

    // ================= single item actions =================
    private fun open(f: File) {
        when {
            f.isDirectory -> {
                dir = f
                refresh()
            }
            ImagePreview.isImage(f) -> ImagePreview.show(act, f)
            else -> {
                act.editor.open(f)
                act.select(0)
            }
        }
    }

    private fun addMenu() {
        val items = ArrayList<MenuItem>()
        items.add(MenuItem(R.drawable.ic_file, ui.t("new_file")) { newFile() })
        items.add(MenuItem(R.drawable.ic_folder, ui.t("new_folder")) { newFolder() })
        items.add(MenuItem(R.drawable.ic_import, ui.t("import")) { importFile() })
        if (FileClip.files.isNotEmpty()) {
            items.add(MenuItem(R.drawable.ic_paste, ui.t("paste") + " (" + FileClip.files.size + ")") { paste() })
        }
        items.add(MenuItem(R.drawable.ic_select, ui.t("select_mode")) {
            selecting = true
            refresh()
        })
        ui.menu(dir.name, items)
    }

    private fun menu(f: File) {
        val items = ArrayList<MenuItem>()
        items.add(MenuItem(R.drawable.ic_folder, ui.t("open")) { open(f) })
        if (f.isFile && ext(f) == "py") {
            items.add(MenuItem(R.drawable.ic_play, ui.t("run")) {
                act.editor.open(f)
                act.runCurrent()
            })
        }
        if (f.isFile && ext(f) == "zip") items.add(MenuItem(R.drawable.ic_zip, ui.t("extract")) { extract(f) })
        items.add(MenuItem(R.drawable.ic_select, ui.t("select_mode")) { startSelect(f) })
        items.add(MenuItem(R.drawable.ic_edit, ui.t("rename")) { rename(f) })
        if (f.isFile) items.add(MenuItem(R.drawable.ic_export, ui.t("export")) { export(f) })
        items.add(MenuItem(R.drawable.ic_delete, ui.t("delete"), true) { delete(f) })
        ui.menu(f.name, items)
    }

    private fun newFile() {
        ui.prompt(ui.t("new_file"), "name.py", "") { n ->
            if (n.isEmpty()) return@prompt
            try {
                File(dir, File(n).name).createNewFile()
                refresh()
            } catch (e: Exception) {
                ui.toast(e.message ?: "Error")
            }
        }
    }

    private fun newFolder() {
        ui.prompt(ui.t("new_folder"), "folder", "") { n ->
            if (n.isEmpty()) return@prompt
            File(dir, File(n).name).mkdirs()
            refresh()
        }
    }

    private fun rename(f: File) {
        ui.prompt(ui.t("rename"), "name", f.name) { n ->
            if (n.isEmpty()) return@prompt
            val nf = File(f.parentFile, File(n).name)
            if (nf.exists()) {
                ui.toast(ui.t("exists"))
            } else if (f.renameTo(nf)) {
                act.editor.retarget(f, nf)
                refresh()
            }
        }
    }

    private fun delete(f: File) {
        ui.confirm(ui.t("confirm_delete") + "\n" + f.name, ui.t("delete")) {
            act.editor.closeIfInside(f)
            f.deleteRecursively()
            refresh()
        }
    }

    private fun importFile() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE)
        i.type = "*/*"
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        act.launch(i) { data ->
            val uris = ArrayList<android.net.Uri>()
            val clip = data?.clipData
            if (clip != null) {
                for (k in 0 until clip.itemCount) uris.add(clip.getItemAt(k).uri)
            } else if (data?.data != null) {
                uris.add(data.data!!)
            }
            var n = 0
            for (uri in uris) {
                try {
                    var name = "imported"
                    act.contentResolver.query(uri, null, null, null, null)?.use { c ->
                        val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0 && c.moveToFirst()) name = c.getString(idx)
                    }
                    act.contentResolver.openInputStream(uri)?.use { ins ->
                        File(dir, File(name).name).outputStream().use { o -> ins.copyTo(o) }
                    }
                    n++
                } catch (e: Exception) {
                    ui.toast(e.message ?: "Error")
                }
            }
            refresh()
            if (n > 0) ui.toast(ui.t("imported") + ": $n")
        }
    }

    private fun export(f: File) {
        val i = Intent(Intent.ACTION_CREATE_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE)
        i.type = "*/*"
        i.putExtra(Intent.EXTRA_TITLE, f.name)
        act.launch(i) { data ->
            val uri = data?.data
            if (uri != null) {
                try {
                    act.contentResolver.openOutputStream(uri)?.use { o ->
                        f.inputStream().use { it.copyTo(o) }
                    }
                    ui.toast(ui.t("exported"))
                } catch (e: Exception) {
                    ui.toast(e.message ?: "Error")
                }
            }
        }
    }
}
