package com.xdroid.app

import android.content.Context
import android.graphics.Rect
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.ScrollView

/** ScrollView with: optional auto-scroll-to-cursor, and pinch-to-zoom callbacks. */
class FollowScroll(ctx: Context) : ScrollView(ctx) {
    var follow = true
    var onScale: ((Float) -> Unit)? = null
    var onScaleEnd: (() -> Unit)? = null

    private val det = ScaleGestureDetector(ctx, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(d: ScaleGestureDetector): Boolean {
            onScale?.invoke(d.scaleFactor)
            return true
        }

        override fun onScaleEnd(d: ScaleGestureDetector) {
            onScaleEnd?.invoke()
        }
    })

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        det.onTouchEvent(ev)
        if (det.isInProgress) return true
        return super.dispatchTouchEvent(ev)
    }

    override fun requestChildRectangleOnScreen(child: View, rectangle: Rect, immediate: Boolean): Boolean =
        if (follow) super.requestChildRectangleOnScreen(child, rectangle, immediate) else false
}

class FollowHScroll(ctx: Context) : HorizontalScrollView(ctx) {
    var follow = true
    override fun requestChildRectangleOnScreen(child: View, rectangle: Rect, immediate: Boolean): Boolean =
        if (follow) super.requestChildRectangleOnScreen(child, rectangle, immediate) else false
}

/** ScrollView that never grows beyond maxH (used inside bottom sheets). */
class MaxHeightScroll(ctx: Context, private val maxH: Int) : ScrollView(ctx) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, View.MeasureSpec.makeMeasureSpec(maxH, View.MeasureSpec.AT_MOST))
    }
}
