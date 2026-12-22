package com.xdroid.app

import android.app.Dialog
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.widget.FrameLayout
import android.widget.ImageView
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicReference

/** Full-screen Display window used by pygame lite / turtle lite (called from Python via xdisplay.py). */
object DisplayBridge {
    @Volatile
    var host: MainActivity? = null

    private class Frame(val w: Int, val h: Int, val d: ByteArray)

    private var dialog: Dialog? = null
    private var iv: ImageView? = null
    private var bmp: Bitmap? = null
    private val events = ConcurrentLinkedQueue<String>()
    private val pending = AtomicReference<Frame?>(null)

    @Volatile
    private var closedFlag = true

    @JvmStatic
    fun show(w: Int, h: Int, title: String) {
        val a = host ?: return
        events.clear()
        closedFlag = false
        a.runOnUiThread { build(a, w, h) }
    }

    private fun build(a: MainActivity, w: Int, h: Int) {
        try {
            dialog?.setOnDismissListener(null)
            dialog?.dismiss()
        } catch (e: Exception) {
        }
        val d = Dialog(a, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        val root = FrameLayout(a)
        root.setBackgroundColor(Color.BLACK)
        val v = ImageView(a)
        v.scaleType = ImageView.ScaleType.FIT_CENTER
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        b.eraseColor(Color.BLACK)
        bmp = b
        v.setImageBitmap(b)
        v.setOnTouchListener { view, ev ->
            val m = Matrix()
            if ((view as ImageView).imageMatrix.invert(m)) {
                val pts = floatArrayOf(ev.x, ev.y)
                m.mapPoints(pts)
                val t = when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> "d"
                    MotionEvent.ACTION_MOVE -> "m"
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> "u"
                    else -> null
                }
                if (t != null && events.size < 400) events.add("$t,${pts[0]},${pts[1]}")
            }
            true
        }
        root.addView(v, FrameLayout.LayoutParams(MATCH, MATCH))
        val close = a.ui.iconBtn(R.drawable.ic_close, Color.WHITE) { dismiss() }
        close.background = a.ui.rect(0x99000000.toInt())
        val lp = FrameLayout.LayoutParams(a.ui.dp(46), a.ui.dp(46), Gravity.TOP or Gravity.END)
        lp.setMargins(0, a.ui.dp(10), a.ui.dp(10), 0)
        root.addView(close, lp)
        d.setContentView(root)
        d.setOnDismissListener {
            closedFlag = true
            events.add("q,0,0")
        }
        d.setOnKeyListener { _, code, ev ->
            if (code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN) {
                false
            } else {
                if (events.size < 400) events.add("k,$code,${if (ev.action == KeyEvent.ACTION_DOWN) 1 else 0}")
                true
            }
        }
        dialog = d
        iv = v
        d.show()
    }

    @JvmStatic
    fun frame(w: Int, h: Int, data: ByteArray) {
        val a = host ?: return
        val had = pending.getAndSet(Frame(w, h, data))
        if (had == null) {
            a.runOnUiThread {
                val f = pending.getAndSet(null)
                if (f != null) apply(f)
            }
        }
    }

    private fun apply(f: Frame) {
        var b = bmp
        if (b == null || b.width != f.w || b.height != f.h) {
            b = Bitmap.createBitmap(f.w, f.h, Bitmap.Config.ARGB_8888)
            bmp = b
            iv?.setImageBitmap(b)
        }
        if (f.d.size >= f.w * f.h * 4) {
            b!!.copyPixelsFromBuffer(ByteBuffer.wrap(f.d))
            iv?.invalidate()
        }
    }

    @JvmStatic
    fun poll(): String {
        val sb = StringBuilder()
        while (true) {
            val e = events.poll() ?: break
            if (sb.isNotEmpty()) sb.append('\n')
            sb.append(e)
        }
        return sb.toString()
    }

    @JvmStatic
    fun isClosed(): Boolean = closedFlag

    @JvmStatic
    fun close() {
        closedFlag = true
        host?.runOnUiThread { dismiss() }
    }

    fun dismiss() {
        try {
            dialog?.dismiss()
        } catch (e: Exception) {
        }
    }
}
