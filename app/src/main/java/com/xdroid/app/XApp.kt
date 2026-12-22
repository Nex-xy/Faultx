package com.xdroid.app

import android.app.Application
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import java.io.File

class XApp : Application() {
    override fun onCreate() {
        super.onCreate()
        UiBridge.app = this
        try {
            if (!Python.isStarted()) Python.start(AndroidPlatform(this))
            val site = File(filesDir, "site-packages")
            site.mkdirs()
            val libs = File(filesDir, "libs")
            libs.mkdirs()
            val py = Python.getInstance()
            py.getModule("runner").callAttr("setup", site.absolutePath)
            py.getModule("xlib").callAttr("activate", libs.absolutePath)
            var repo = Prefs(this).repo
            if (repo.isBlank()) {
                repo = try {
                    assets.open("repo.txt").bufferedReader().use { it.readText().trim() }
                } catch (e: Exception) {
                    ""
                }
            }
            py.getModule("xlib").callAttr("configure", repo, libs.absolutePath, site.absolutePath)
            val bin = File(filesDir, "bin")
            bin.mkdirs()
            py.getModule("xshell").callAttr("configure", bin.absolutePath)
        } catch (e: Throwable) {
            e.printStackTrace()
        }
    }
}
