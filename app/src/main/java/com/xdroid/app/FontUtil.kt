package com.xdroid.app

import android.content.Context
import android.graphics.Typeface
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

object FontUtil {
    val builtins = linkedMapOf(
        "monospace" to "Monospace",
        "serif-monospace" to "Serif Mono",
        "sans-serif" to "Sans",
        "serif" to "Serif",
        "casual" to "Casual",
        "cursive" to "Cursive"
    )

    /** id -> display name. Files are published as font-<id>.ttf in the repo Release. */
    val downloadable = linkedMapOf(
        "JetBrainsMono" to "JetBrains Mono",
        "FiraCode" to "Fira Code",
        "SourceCodePro" to "Source Code Pro",
        "Hack" to "Hack",
        "RobotoMono" to "Roboto Mono"
    )

    private var cacheKey = ""
    private var cacheTf: Typeface? = null

    fun dir(ctx: Context): File {
        val d = File(ctx.filesDir, "fonts")
        d.mkdirs()
        return d
    }

    fun installed(ctx: Context): List<File> =
        (dir(ctx).listFiles() ?: emptyArray<File>()).filter { it.isFile }.sortedBy { it.name.lowercase() }

    fun load(ctx: Context, p: Prefs): Typeface {
        val key = p.fontFamily
        if (key == cacheKey && cacheTf != null) return cacheTf!!
        var tf: Typeface = Typeface.MONOSPACE
        try {
            tf = if (key.startsWith("file:")) {
                val f = File(key.removePrefix("file:"))
                if (f.isFile) Typeface.createFromFile(f) else Typeface.MONOSPACE
            } else {
                Typeface.create(key, Typeface.NORMAL)
            }
        } catch (e: Exception) {
            tf = Typeface.MONOSPACE
        }
        cacheKey = key
        cacheTf = tf
        return tf
    }

    /** Runs on a background thread. cb(success, message). */
    fun download(ctx: Context, repo: String, id: String, cb: (Boolean, String) -> Unit) {
        Thread {
            try {
                val url = URL("https://github.com/$repo/releases/download/libs/font-$id.ttf")
                val c = url.openConnection() as HttpURLConnection
                c.connectTimeout = 20000
                c.readTimeout = 60000
                c.instanceFollowRedirects = true
                if (c.responseCode != 200) {
                    cb(false, "HTTP " + c.responseCode)
                    return@Thread
                }
                val out = File(dir(ctx), "$id.ttf")
                c.inputStream.use { ins -> out.outputStream().use { o -> ins.copyTo(o) } }
                cb(true, out.absolutePath)
            } catch (e: Exception) {
                cb(false, e.message ?: "error")
            }
        }.start()
    }
}
