package io.github.dakingeman.browserlab

import android.content.Context
import android.graphics.Rect
import android.view.Choreographer
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.ScrollView
import kotlin.math.abs
import kotlin.math.exp

/**
 * R135: rows that scroll to keep the chosen thing in view glide there instead of jumping, so the eye can follow.
 * The highlight still moves in the first frame (that is the response); only the row's own movement follows behind it.
 * A little of the next thing always stays in sight ([lead]), so the row starts moving before the highlight reaches its edge.
 *
 * The movement is a critically damped spring: it starts softly (about 3 px in the first frame), never overshoots, and
 * settles in about a quarter of a second. A new step while one is under way keeps the speed it has, so holding the
 * D-pad or pressing quickly gives one smooth run instead of a stutter at every press.
 */
object RowGlide {
    /** How stiff the spring is, per second. 18 settles a one-card move in about 0.25 s with a calm top speed. */
    const val W = 22.0
    /** Stiffness while you tap quickly (lag behind a moving target is about twice its speed divided by this). */
    const val FAST = 42.0
    /** Android's "Remove animations": the row jumps, as before. */
    fun calm(c: Context) = android.provider.Settings.Global.getFloat(c.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
}

/** One spring along one axis, driven by the display's frames. */
class RowSpring(private val get: () -> Int, private val set: (Int) -> Unit) : Choreographer.FrameCallback {
    private var x = 0.0; private var v = 0.0; private var target = 0.0
    private var last = 0L; private var running = false
    /** R136: a new step while it is still moving makes it stiffer, so fast tapping is followed closely and the chosen thing never runs off screen. */
    private var w = RowGlide.W
    fun to(t: Int) {
        if (!running) { x = get().toDouble(); v = 0.0; w = RowGlide.W } else w = RowGlide.FAST
        target = t.toDouble()
        if (!running) { running = true; last = 0L; Choreographer.getInstance().postFrameCallback(this) }
    }
    fun stop() { if (running) { running = false; Choreographer.getInstance().removeFrameCallback(this) } }
    override fun doFrame(now: Long) {
        if (!running) return
        if (last == 0L) { last = now; Choreographer.getInstance().postFrameCallback(this); return }
        var dt = (now - last) / 1e9; last = now
        if (dt > 0.05) dt = 0.05                          // a long dropped frame never throws the row
        // exact step of a critically damped spring (no overshoot, stable at any frame rate)
        val e = exp(-w * dt); val d = x - target
        val nd = (d + (v + w * d) * dt) * e
        val nv = (v - (v + w * d) * w * dt) * e
        x = target + nd; v = nv
        if (abs(nd) < 0.5 && abs(nv) < 8.0) { set(target.toInt()); running = false; return }
        set(Math.round(x).toInt())
        Choreographer.getInstance().postFrameCallback(this)
    }
}

open class GlideH(context: Context) : HorizontalScrollView(context) {
    var lead = 0
    /** The next move lands at once (opening the menu, a section rebuilt): nothing should slide in from somewhere else. */
    var snap = false
    private var own = false
    private val spring = RowSpring({ scrollX }) { scrollTo(it, 0) }
    override fun computeScrollDeltaToGetChildRectOnScreen(rect: Rect?): Int = if (own) super.computeScrollDeltaToGetChildRectOnScreen(rect) else 0
    override fun requestChildFocus(child: View?, focused: View?) {
        super.requestChildFocus(child, focused)
        val f = focused ?: return
        if (isLaidOut && f.isLaidOut && !isLayoutRequested) bring(f) else post { if (f.hasFocus() || f.isFocused) bring(f) }
    }
    override fun onDetachedFromWindow() { spring.stop(); super.onDetachedFromWindow() }
    /** R191: the tab grid fills this row exactly and scrolls its own rows up and down; sideways it stays put. */
    var still = false
    override fun onInterceptTouchEvent(ev: android.view.MotionEvent?): Boolean = if (still) false else super.onInterceptTouchEvent(ev)
    override fun onTouchEvent(ev: android.view.MotionEvent?): Boolean = if (still) false else super.onTouchEvent(ev)
    fun bring(f: View) {
        if (still) { spring.stop(); if (scrollX != 0) scrollTo(0, 0); return }
        val r = Rect(); f.getDrawingRect(r); try { offsetDescendantRectToMyCoords(f, r) } catch (_: IllegalArgumentException) { return }
        r.left -= lead; r.right += lead
        own = true; val d = computeScrollDeltaToGetChildRectOnScreen(r); own = false
        val max = maxOf(0, (getChildAt(0)?.width ?: 0) - (width - paddingLeft - paddingRight))
        val to = (scrollX + d).coerceIn(0, max)
        if (snap || RowGlide.calm(context)) { snap = false; spring.stop(); scrollTo(to, 0); return }
        if (to != scrollX) spring.to(to) else spring.stop()
    }
}

open class GlideV(context: Context) : ScrollView(context) {
    var lead = 0
    var snap = false
    private var own = false
    private val spring = RowSpring({ scrollY }) { scrollTo(0, it) }
    override fun computeScrollDeltaToGetChildRectOnScreen(rect: Rect?): Int = if (own) super.computeScrollDeltaToGetChildRectOnScreen(rect) else 0
    override fun requestChildFocus(child: View?, focused: View?) {
        super.requestChildFocus(child, focused)
        val f = focused ?: return
        if (isLaidOut && f.isLaidOut && !isLayoutRequested) bring(f) else post { if (f.hasFocus() || f.isFocused) bring(f) }
    }
    override fun onDetachedFromWindow() { spring.stop(); super.onDetachedFromWindow() }
    /** Jumps straight to the top (a new section): no glide from where the last one was. */
    fun top() { spring.stop(); scrollTo(0, 0) }
    fun bring(f: View) {
        val r = Rect(); f.getDrawingRect(r); try { offsetDescendantRectToMyCoords(f, r) } catch (_: IllegalArgumentException) { return }
        r.top -= lead; r.bottom += lead
        own = true; val d = computeScrollDeltaToGetChildRectOnScreen(r); own = false
        val max = maxOf(0, (getChildAt(0)?.height ?: 0) - (height - paddingTop - paddingBottom))
        val to = (scrollY + d).coerceIn(0, max)
        if (snap || RowGlide.calm(context)) { snap = false; spring.stop(); scrollTo(0, to); return }
        if (to != scrollY) spring.to(to) else spring.stop()
    }
}
