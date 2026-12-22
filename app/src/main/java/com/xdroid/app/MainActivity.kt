package com.xdroid.app

import android.app.Activity
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.graphics.Rect
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.io.File

class MainActivity : Activity() {
    lateinit var prefs: Prefs
    lateinit var ui: Ui
    lateinit var workspaceDir: File
    lateinit var siteDir: File
    lateinit var libsDir: File
    lateinit var binDir: File
    lateinit var editor: EditorPage
    lateinit var console: ConsolePage
    lateinit var terminal: TerminalPage
    lateinit var files: FilesPage
    lateinit var packages: PackagesPage
    lateinit var settings: SettingsPage

    private lateinit var content: FrameLayout
    private lateinit var nav: LinearLayout
    private lateinit var titleTv: TextView
    private lateinit var runBtn: View
    private lateinit var pages: List<View>
    private val navIcons = ArrayList<ImageView>()
    private val navLabels = ArrayList<TextView>()
    private val navCells = ArrayList<LinearLayout>()
    private var tab = 0
    private var kbOpen = false
    private var resultCb: ((Intent?) -> Unit)? = null

    private val titles = listOf("t_editor", "t_output", "t_terminal", "t_files", "t_libs", "t_settings")
    private val icons = listOf(
        R.drawable.ic_code, R.drawable.ic_list, R.drawable.ic_terminal,
        R.drawable.ic_folder, R.drawable.ic_extension, R.drawable.ic_settings
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DisplayBridge.host = this
        prefs = Prefs(this)
        L.lang = prefs.lang
        ui = Ui(this, prefs)
        val defWs = File(getExternalFilesDir(null) ?: filesDir, "workspace")
        var ws = defWs
        if (prefs.workspacePath.isNotBlank()) {
            val c = File(prefs.workspacePath)
            try {
                c.mkdirs()
                if (c.isDirectory && c.canWrite()) ws = c
            } catch (e: Exception) {
            }
        }
        workspaceDir = ws
        workspaceDir.mkdirs()
        siteDir = File(filesDir, "site-packages")
        siteDir.mkdirs()
        libsDir = File(filesDir, "libs")
        libsDir.mkdirs()
        binDir = File(filesDir, "bin")
        binDir.mkdirs()
        seedWorkspace()
        styleWindow()

        editor = EditorPage(this)
        console = ConsolePage(this)
        terminal = TerminalPage(this)
        files = FilesPage(this)
        packages = PackagesPage(this)
        settings = SettingsPage(this)
        pages = listOf(editor.view, console.view, terminal.view, files.view, packages.view, settings.view)

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(prefs.bg)

        // top app bar
        val top = ui.hbox()
        top.setBackgroundColor(prefs.surface)
        top.setPadding(ui.dp(16), ui.dp(6), ui.dp(10), ui.dp(6))
        val logo = ui.label("X", 20f, prefs.accent, true)
        logo.setOnClickListener { showAbout() }
        top.addView(logo, ui.lp(WRAP, WRAP))
        titleTv = ui.label("", 18f, prefs.text, true)
        titleTv.setPadding(ui.dp(2), 0, 0, 0)
        top.addView(titleTv, ui.lp(0, WRAP, 1f))
        runBtn = ui.button(ui.t("run"), true, R.drawable.ic_play) { runCurrent() }
        top.addView(runBtn, ui.lp(WRAP, WRAP))
        root.addView(top, ui.lp(MATCH, WRAP))

        content = FrameLayout(this)
        root.addView(content, ui.lp(MATCH, 0, 1f))

        // bottom navigation (icons + tiny labels)
        nav = LinearLayout(this)
        nav.orientation = LinearLayout.HORIZONTAL
        nav.setBackgroundColor(prefs.surface)
        for (i in icons.indices) {
            val cell = LinearLayout(this)
            cell.orientation = LinearLayout.VERTICAL
            cell.gravity = Gravity.CENTER
            cell.setPadding(0, ui.dp(8), 0, ui.dp(6))
            val iv = ImageView(this)
            val tv = ui.label(ui.t(titles[i]), 9f, prefs.text)
            tv.gravity = Gravity.CENTER
            tv.setSingleLine(true)
            cell.addView(iv, LinearLayout.LayoutParams(ui.dp(24), ui.dp(24)))
            cell.addView(tv, ui.lp(WRAP, WRAP))
            cell.setOnClickListener { select(i) }
            nav.addView(cell, ui.lp(0, WRAP, 1f))
            navIcons.add(iv)
            navLabels.add(tv)
            navCells.add(cell)
        }
        root.addView(nav, ui.lp(MATCH, WRAP))
        setContentView(root)

        // hide the nav bar while the keyboard is open
        val decor = window.decorView
        decor.viewTreeObserver.addOnGlobalLayoutListener {
            val r = Rect()
            decor.getWindowVisibleDisplayFrame(r)
            val diff = decor.rootView.height - r.height()
            val open = diff > ui.dp(150)
            nav.visibility = if (open) View.GONE else View.VISIBLE
            if (open != kbOpen) {
                kbOpen = open
                editor.onKeyboard(open)
            }
        }

        val last = File(prefs.lastFile)
        editor.open(if (prefs.lastFile.isNotEmpty() && last.isFile) last else File(workspaceDir, "main.py"))
        select(prefs.tab.coerceIn(0, pages.size - 1))

        if (!prefs.askedStorage) {
            prefs.askedStorage = true
            content.post {
                ui.confirm(ui.t("storage_ask"), ui.t("allow")) { requestStorage() }
            }
        }
    }

    fun showAbout() {
        val s = ui.sheet("")
        val head = ui.hbox()
        head.addView(ui.label("X", 40f, prefs.accent, true))
        head.addView(ui.label("-Droid", 40f, prefs.text, true))
        s.body.addView(head, ui.lp(WRAP, WRAP))
        s.body.addView(ui.label("Version 1.0", 12f, ui.dim))
        val by = ui.hbox()
        by.setPadding(0, ui.dp(14), 0, ui.dp(4))
        by.addView(ui.iconView(R.drawable.ic_person, prefs.accent, 22))
        val t = ui.label(ui.t("made_by") + " ", 14f, ui.dim)
        t.setPadding(ui.dp(8), 0, 0, 0)
        by.addView(t)
        by.addView(ui.label("Syntax X", 16f, prefs.accent, true))
        s.body.addView(by, ui.lp(WRAP, WRAP))
        s.body.addView(ui.label(ui.t("about_text"), 12f, ui.dim))
        s.show()
    }

    fun repoName(): String {
        val r = prefs.repo
        if (r.isNotBlank()) return r
        return try {
            assets.open("repo.txt").bufferedReader().use { it.readText().trim() }
        } catch (e: Exception) {
            ""
        }
    }

    fun hasStorageAccess(): Boolean =
        if (Build.VERSION.SDK_INT >= 30) Environment.isExternalStorageManager()
        else Build.VERSION.SDK_INT < 23 ||
            checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED

    fun requestStorage() {
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                if (!Environment.isExternalStorageManager()) {
                    try {
                        startActivity(
                            Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName"))
                        )
                    } catch (e: Exception) {
                        startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                    }
                }
            } else if (Build.VERSION.SDK_INT >= 23) {
                requestPermissions(
                    arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE), 5
                )
            }
        } catch (e: Exception) {
            ui.toast(e.message ?: "Error")
        }
    }

    @Suppress("DEPRECATION")
    private fun styleWindow() {
        window.statusBarColor = prefs.surface
        window.navigationBarColor = prefs.surface
        var flags = window.decorView.systemUiVisibility
        val light = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        flags = if (ui.isLight(prefs.surface)) flags or light else flags and light.inv()
        window.decorView.systemUiVisibility = flags
    }

    private fun seedWorkspace() {
        val main = File(workspaceDir, "main.py")
        if (!main.exists()) {
            main.writeText(Samples.all["hello"] ?: "print('Hello')\n")
        }
    }

    fun select(i: Int) {
        tab = i
        prefs.tab = i
        content.removeAllViews()
        content.addView(pages[i], FrameLayout.LayoutParams(MATCH, MATCH))
        titleTv.text = ui.t(titles[i])
        runBtn.visibility = if (i == 0 || i == 1) View.VISIBLE else View.GONE
        for (n in icons.indices) {
            val sel = n == i
            val c = if (sel) prefs.accent else ui.dim
            navIcons[n].setImageDrawable(ui.icon(icons[n], c))
            navLabels[n].setTextColor(c)
            navCells[n].background = if (sel) ui.rect((prefs.accent and 0xFFFFFF) or 0x22000000) else null
        }
        if (i == 3) files.refresh()
        if (i == 4) {
            packages.scrollTop()
            packages.refresh()
        }
    }

    fun runCurrent() {
        val f = editor.file
        if (f == null) {
            ui.toast(ui.t("open_first"))
            return
        }
        if (PyRunner.running) {
            ui.toast(ui.t("busy_stop"))
            select(1)
            return
        }
        if (prefs.autoSave) editor.save(false) else editor.saveIfDirty()
        select(1)
        console.runFile(f)
    }

    fun applyTheme() {
        editor.saveIfDirty()
        prefs.settingsScroll = if (tab == 5) settings.view.scrollY else 0
        recreate()
    }

    fun launch(intent: Intent, cb: (Intent?) -> Unit) {
        resultCb = cb
        startActivityForResult(intent, 77)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 77 && resultCode == RESULT_OK) resultCb?.invoke(data)
        resultCb = null
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (tab == 3 && files.back()) {
            // handled
        } else if (tab != 0) {
            select(0)
        } else {
            super.onBackPressed()
        }
    }

    override fun onResume() {
        super.onResume()
        if (::files.isInitialized && tab == 3) files.refresh()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (DisplayBridge.host === this) {
            DisplayBridge.dismiss()
            DisplayBridge.host = null
        }
    }

    override fun onPause() {
        super.onPause()
        if (::editor.isInitialized) editor.saveIfDirty()
    }
}
