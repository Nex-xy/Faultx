package com.xdroid.app

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.widget.Toast
import java.io.File

/** Python (xdroid.py) থেকে কল হওয়া Android ফাংশন */
object UiBridge {
    lateinit var app: Application
    private val h = Handler(Looper.getMainLooper())

    @JvmStatic
    fun toast(s: String) {
        h.post { Toast.makeText(app, s, Toast.LENGTH_SHORT).show() }
    }

    @Suppress("DEPRECATION")
    @JvmStatic
    fun vibrate(ms: Long) {
        val v = app.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
        v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    @JvmStatic
    fun clipboardSet(s: String) {
        h.post {
            val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("X-Droid", s))
        }
    }

    @JvmStatic
    fun clipboardGet(): String {
        val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val c = cm.primaryClip
        if (c == null || c.itemCount == 0) return ""
        return c.getItemAt(0).coerceToText(app)?.toString() ?: ""
    }

    @JvmStatic
    fun deviceInfo(): String =
        "Brand: ${Build.BRAND}\nModel: ${Build.MODEL}\nAndroid: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})\n" +
            "ABI: ${Build.SUPPORTED_ABIS.joinToString()}"

    @JvmStatic
    fun battery(): Int {
        val bm = app.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        return bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    }

    @JvmStatic
    fun workspace(): String {
        val custom = Prefs(app).workspacePath
        if (custom.isNotBlank()) return custom
        return File(app.getExternalFilesDir(null) ?: app.filesDir, "workspace").absolutePath
    }
}
