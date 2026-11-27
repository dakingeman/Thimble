package io.github.dakingeman.browserlab

import android.animation.ValueAnimator
import android.content.Context
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.widget.OverScroller
import kotlin.math.abs
import android.view.animation.DecelerateInterpolator
import android.widget.LinearLayout
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * R190 (R188-C, Emre's pick): the tab cards. With [cols] at 0 it is the one row it always was. With [cols] set, the same cards,
 * in the same order, wrap into rows of that many: each card is drawn smaller as a whole (picture, name and corners together),
 * so [cols] of them fill [gridW]. No more than [maxH] high: the rows scroll inside it so the card in focus is always in full view.
 */
class TabGrid(context: Context) : LinearLayout(context) {
    var cols = 0; set(v) { if (field != v) { field = v; if (v == 0) { scrollTo(0, 0); for (k in 0 until childCount) getChildAt(k).apply { scaleX = 1f; scaleY = 1f } }; requestLayout() } }
    var gridW = 0
    var maxH = 0
    /** How far apart cards sit in the row (their left margin there). */
    var gap = 0
    private var s = 1f; private var pitchX = 0f; private var pitchY = 0f; private var contentH = 0
    private var anim: ValueAnimator? = null

    // R192 (Emre: "I can't scroll through the tabs with my finger"): a finger drags the rows and can flick them; a tap still opens a card
    private val fling = OverScroller(context)
    private val cfg = ViewConfiguration.get(context)
    private var vt: VelocityTracker? = null
    private var downY = 0f; private var lastY = 0f; private var carryY = 0f; private var dragging = false
    private fun maxScroll() = max(0, contentH - height)
    private fun track(ev: MotionEvent) { val t = vt ?: VelocityTracker.obtain().also { vt = it }; t.addMovement(ev) }
    private fun startDrag(y: Float) { dragging = true; lastY = y; carryY = 0f; parent?.requestDisallowInterceptTouchEvent(true) }
    private fun endTouch(flick: Boolean) {
        if (dragging && flick) vt?.let { t -> t.computeCurrentVelocity(1000, cfg.scaledMaximumFlingVelocity.toFloat()); val vy = -t.yVelocity
            if (abs(vy) > cfg.scaledMinimumFlingVelocity) { fling.fling(0, scrollY, 0, vy.toInt(), 0, 0, 0, maxScroll()); postInvalidateOnAnimation() } }
        dragging = false; vt?.recycle(); vt = null
    }
    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (cols <= 0 || maxScroll() == 0) return super.onInterceptTouchEvent(ev)
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> { vt?.recycle(); vt = null; track(ev); downY = ev.y; anim?.cancel()
                // a finger on rows that are still coasting stops them (and that touch opens nothing)
                if (!fling.isFinished) { fling.abortAnimation(); startDrag(ev.y) } else dragging = false }
            MotionEvent.ACTION_MOVE -> { track(ev); if (!dragging && abs(ev.y - downY) > cfg.scaledTouchSlop) startDrag(ev.y) }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> endTouch(false)
        }
        return dragging
    }
    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (cols <= 0 || maxScroll() == 0) return super.onTouchEvent(ev)
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> track(ev)
            MotionEvent.ACTION_MOVE -> { track(ev)
                if (!dragging && abs(ev.y - downY) > cfg.scaledTouchSlop) startDrag(ev.y)
                if (dragging) { carryY += lastY - ev.y; lastY = ev.y; val d = carryY.toInt(); carryY -= d
                    if (d != 0) scrollTo(0, (scrollY + d).coerceIn(0, maxScroll())) } }
            MotionEvent.ACTION_UP -> { track(ev); endTouch(true) }
            MotionEvent.ACTION_CANCEL -> endTouch(false)
        }
        return true
    }
    override fun computeScroll() { if (fling.computeScrollOffset()) { scrollTo(0, fling.currY.coerceIn(0, maxScroll())); postInvalidateOnAnimation() } }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        if (cols <= 0 || childCount == 0) { super.onMeasure(widthMeasureSpec, heightMeasureSpec); return }
        var cw = 0; var ch = 0
        for (k in 0 until childCount) { val c = getChildAt(k); val p = c.layoutParams
            c.measure(MeasureSpec.makeMeasureSpec(p.width, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(p.height, MeasureSpec.EXACTLY))
            cw = max(cw, p.width); ch = max(ch, p.height) }
        // exactly as wide as the row it sits in, so there is nothing to scroll sideways (Emre, R191: "a little bit of left and right scrolling")
        val pv = parent as? View
        val w = if (pv != null && pv.width > 0) pv.width - pv.paddingLeft - pv.paddingRight else if (gridW > 0) gridW else MeasureSpec.getSize(widthMeasureSpec)
        val inner = w - paddingLeft - paddingRight
        s = min(1f, inner.toFloat() / (cols * (cw + gap) - gap))      // cols cards and the gaps between them fill the room exactly
        pitchX = (cw + gap) * s; pitchY = (ch + gap) * s
        val rows = ceil(childCount / cols.toFloat()).toInt()
        contentH = (rows * pitchY - gap * s).toInt() + paddingTop + paddingBottom
        setMeasuredDimension(w, if (maxH > 0) min(contentH, maxH) else contentH)
    }
    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        if (cols <= 0 || childCount == 0) { super.onLayout(changed, l, t, r, b); return }
        for (k in 0 until childCount) { val c = getChildAt(k)
            val x = paddingLeft + ((k % cols) * pitchX).toInt(); val y = paddingTop + ((k / cols) * pitchY).toInt()
            c.pivotX = 0f; c.pivotY = 0f; c.scaleX = s; c.scaleY = s
            c.layout(x, y, x + c.measuredWidth, y + c.measuredHeight) }
        scrollTo(0, scrollY.coerceIn(0, max(0, contentH - height)))
        (findFocus() ?: return).let { f -> childOf(f)?.let { show(it, false) } }
    }
    private fun childOf(v: View): View? { var c: View? = v; while (c != null && c.parent !== this) c = c.parent as? View; return c }
    override fun requestChildFocus(child: View?, focused: View?) {
        super.requestChildFocus(child, focused)
        if (cols > 0 && child != null) { if (isLaidOut && !isLayoutRequested) show(child, true) else post { show(child, false) } }
    }
    /** Brings a card's whole row into view, with a little of the next row peeking in below when there is one. */
    fun show(child: View, glide: Boolean) {
        if (cols <= 0 || height == 0) return
        val top = child.top - paddingTop; val bottom = child.top + (child.height * s).toInt() + paddingBottom
        var y = scrollY
        if (top < y) y = top else if (bottom > y + height) y = bottom - height
        y = y.coerceIn(0, max(0, contentH - height))
        if (!fling.isFinished) fling.abortAnimation()
        if (y == scrollY) return
        anim?.cancel()
        if (!glide) { scrollTo(0, y); return }
        anim = ValueAnimator.ofInt(scrollY, y).apply { duration = Design.Motion.STANDARD; interpolator = Design.Motion.ARRIVE; addUpdateListener { scrollTo(0, it.animatedValue as Int) }; start() }
    }
}
