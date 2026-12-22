package com.xdroid.app

import android.graphics.BitmapFactory
import android.widget.ImageView
import java.io.File

object ImagePreview {
    val exts = setOf("png", "jpg", "jpeg", "webp", "bmp", "gif")

    fun isImage(f: File): Boolean = f.isFile && f.extension.lowercase() in exts

    fun decode(f: File, maxSide: Int): android.graphics.Bitmap? {
        return try {
            val o = BitmapFactory.Options()
            o.inJustDecodeBounds = true
            BitmapFactory.decodeFile(f.absolutePath, o)
            var sample = 1
            while (o.outWidth / sample > maxSide || o.outHeight / sample > maxSide) sample *= 2
            val o2 = BitmapFactory.Options()
            o2.inSampleSize = sample
            BitmapFactory.decodeFile(f.absolutePath, o2)
        } catch (e: Throwable) {
            null
        }
    }

    fun show(act: MainActivity, f: File) {
        val ui = act.ui
        val s = ui.sheet(f.name)
        val bmp = decode(f, 1600)
        if (bmp != null) {
            val iv = ImageView(act)
            iv.setImageBitmap(bmp)
            iv.adjustViewBounds = true
            iv.scaleType = ImageView.ScaleType.FIT_CENTER
            s.body.addView(iv, ui.lp(MATCH, WRAP))
        } else {
            s.body.addView(ui.label("Cannot open image", 13f, ui.danger))
        }
        s.show()
    }
}
