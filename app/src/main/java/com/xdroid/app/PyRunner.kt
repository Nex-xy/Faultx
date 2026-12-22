package com.xdroid.app

import android.os.Handler
import android.os.Looper
import com.chaquo.python.Python
import java.io.File
import java.util.concurrent.LinkedBlockingQueue

interface PyOut { fun write(s: String) }
interface PyIn { fun readLine(): String }

/** Python থেকে আসা আউটপুট ব্যাচ করে UI থ্রেডে পাঠায় */
class PyOutImpl(private val sink: (String) -> Unit) : PyOut {
    private val handler = Handler(Looper.getMainLooper())
    private val sb = StringBuilder()
    private var scheduled = false
    private val flushR = Runnable { flush() }

    override fun write(s: String) {
        synchronized(sb) {
            sb.append(s)
            if (!scheduled) {
                scheduled = true
                handler.postDelayed(flushR, 40)
            }
        }
    }

    fun flush() {
        val t = synchronized(sb) {
            val x = sb.toString()
            sb.setLength(0)
            scheduled = false
            x
        }
        if (t.isNotEmpty()) sink(t)
    }
}

class PyInImpl(private val q: LinkedBlockingQueue<String>) : PyIn {
    override fun readLine(): String =
        try { q.take() } catch (e: InterruptedException) { "" }
}

object PyRunner {
    private val queue = LinkedBlockingQueue<String>()
    private val ui = Handler(Looper.getMainLooper())

    @Volatile
    var running = false

    fun sendInput(line: String) {
        queue.put(line + "\n")
    }

    fun run(file: File, sink: (String) -> Unit, done: () -> Unit) {
        if (running) return
        running = true
        queue.clear()
        val out = PyOutImpl(sink)
        Thread {
            try {
                val py = Python.getInstance()
                py.getModule("runner").callAttr("run", file.absolutePath, out, PyInImpl(queue))
            } catch (e: Throwable) {
                out.write("\n[Internal error] " + e.toString() + "\n")
            } finally {
                running = false
                ui.post {
                    out.flush()
                    done()
                }
            }
        }.start()
    }

    fun repl(line: String, sink: (String) -> Unit, done: (Boolean) -> Unit) {
        if (running) return
        running = true
        val out = PyOutImpl(sink)
        Thread {
            var more = false
            try {
                more = Python.getInstance().getModule("runner")
                    .callAttr("repl_push", line, out).toBoolean()
            } catch (e: Throwable) {
                out.write("[Error] " + e.toString() + "\n")
            } finally {
                running = false
                val m = more
                ui.post {
                    out.flush()
                    done(m)
                }
            }
        }.start()
    }

    fun stop() {
        queue.put("")
        Thread {
            try {
                Python.getInstance().getModule("runner").callAttr("stop")
            } catch (e: Throwable) {
            }
        }.start()
    }
}
