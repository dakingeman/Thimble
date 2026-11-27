package io.github.dakingeman.browserlab

import android.content.Context
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.os.SystemClock
import android.view.View
import kotlin.math.pow

/**
 * R134 (designed R130–R133; version 2 shapes from [Logo] since R208): Thimble's logo as a live sign of how well you're covered. The thumb is always there (Pine, or the
 * ghost in a private tab); the two white lines are the thimble. Inner line: Firefox's tracker blocking. Outer line: the ad blocker.
 * When one turns on, its line forms from the top middle down both sides around the thumb (560 ms, inner first, the outer 220 ms
 * later); when it turns off, it draws back up (420 ms, the outer first). It only moves when the state changes.
 */
class ProtectionMark(context: Context) : View(context) {
    var ghost = false; set(v) { if (field != v) { field = v; invalidate() } }

    private class Line(var value: Float) { var from = value; var to = value; var at = 0L; var going = false }
    private val inner = Line(1f); private val outer = Line(1f)
    private var known = false
    // R208: where the whole mark sits (see lift). It glides on its own clock, so there is always room above for a line's first dot:
    // more lines coming: it settles at once (RISE_IN) and the lines form around it; lines going: it waits for the outer line to be nearly gone.
    private var riseFrom = 0f; private var riseTo = 0f; private var riseAt = 0L; private var riseDur = 1L; private var riseValue = 0f

    /** Sets what is on. The first time it just shows it; after that a change animates. */
    fun show(trackers: Boolean, ads: Boolean, animate: Boolean = true) {
        val now = SystemClock.uptimeMillis()
        fun set(l: Line, on: Boolean, delay: Long) {
            val t = if (on) 1f else 0f
            if (!known || !animate) { l.value = t; l.from = t; l.to = t; return }
            if (l.to == t) return
            l.from = l.value; l.to = t; l.going = !on; l.at = now + delay
        }
        // coming on: inner first; going off: outer first
        val anyOn = (trackers && inner.to < 1f) || (ads && outer.to < 1f)
        val outerWas = outer.to
        set(inner, trackers, if (anyOn) 0L else OGAP)
        set(outer, ads, if (anyOn) GAP else 0L)
        val target = lift(inner.to, outer.to)
        if (!known || !animate) { riseFrom = target; riseTo = target; riseValue = target }
        else if (target != riseTo) {
            riseFrom = riseValue; riseTo = target
            if (target > riseValue) { riseAt = now; riseDur = RISE_IN } else { riseAt = if (outer.to < outerWas) outer.at + RISE_WAIT else now; riseDur = RISE_OUT }
        }
        known = true
        invalidate()
    }

    private fun ease(l: Line, now: Long): Float {
        val dur = if (l.going) ODUR else DUR
        val x = ((now - l.at).toFloat() / dur).coerceIn(0f, 1f)
        val k = if (l.going) inOut(x) else inOut(x) * 0.15f + (1f - (1f - x).pow(3)) * 0.85f
        l.value = l.from + (l.to - l.from) * k
        return x
    }
    private fun inOut(x: Float) = if (x < .5f) 4 * x * x * x else 1 - (-2 * x + 2).pow(3) / 2

    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = Logo.LW; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; color = INK }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val seg = Path(); private val m = Matrix()

    override fun onDraw(c: Canvas) {
        val now = SystemClock.uptimeMillis()
        val a = ease(inner, now); val b = ease(outer, now)
        // R208: the logo fills the same share of its square as before; its visual middle is the square's middle
        val s = minOf(width, height) / Logo.MBOX
        c.save()
        c.translate((width - Logo.MBOX * s) / 2f, (height - Logo.MBOX * s) / 2f)
        c.scale(s, s); c.translate(-Logo.MBOX_X, -Logo.MBOX_Y)
        val x = ((now - riseAt).toFloat() / riseDur).coerceIn(0f, 1f)
        riseValue = riseFrom + (riseTo - riseFrom) * (if (riseTo > riseFrom) 1f - (1f - x).pow(3) else inOut(x))
        // never closer to the top of the square than ROOM while the outer line shows, whatever was interrupted
        if (outer.value > 0.002f) riseValue = maxOf(riseValue, ROOM)
        c.translate(0f, riseValue)
        drawLine(c, OUT, outer.value); drawLine(c, IN, inner.value)
        if (ghost) {
            val small = width <= 32
            fill.color = Look.DUSK; c.drawPath(Logo.ghost, fill)
            fill.color = INK
            val dx = if (small) Logo.EYE_S_DX else Logo.EYE_DX; val rx = if (small) Logo.EYE_S_RX else Logo.EYE_RX; val ry = if (small) Logo.EYE_S_RY else Logo.EYE_RY
            c.drawOval(Logo.CX - dx - rx, Logo.EYE_Y - ry, Logo.CX - dx + rx, Logo.EYE_Y + ry, fill); c.drawOval(Logo.CX + dx - rx, Logo.EYE_Y - ry, Logo.CX + dx + rx, Logo.EYE_Y + ry, fill)
        } else {
            fill.color = Look.PINE; c.drawPath(Logo.thumb, fill)
            fill.color = INK; c.drawPath(Logo.nail, fill)
        }
        c.restore()
        if (a < 1f || b < 1f || x < 1f) postInvalidateOnAnimation()
    }

    private fun drawLine(c: Canvas, halves: List<PathMeasure>, k: Float) {
        if (k <= 0.002f) return
        ink.alpha = (255 * (k / 0.08f).coerceIn(0f, 1f)).toInt()      // R135: the tip fades in and out, so the last dot never pops
        for (pm in halves) { seg.reset(); pm.getSegment(0f, pm.length * k, seg, true); c.drawPath(seg, ink) }
    }

    companion object {
        /**
         * R135: the mark stays centred in its place whatever is showing. R208, in the version 2 shapes: the thumb alone spans
         * [Logo.TOP] to [Logo.FOOT]; each line adds [Logo.STEP] above it, and nothing reaches below the thumb any more.
         * This is where it rests for what is on; between two states it glides there on its own clock (R208, see riseTo).
         */
        fun lift(inner: Float, outer: Float): Float { val any = maxOf(inner, outer); val top = Logo.TOP - Logo.STEP * any - Logo.STEP * outer; return (Logo.TOP - 2 * Logo.STEP + Logo.FOOT) / 2f - (top + Logo.FOOT) / 2f }
        const val DUR = 560L; const val GAP = 220L; const val ODUR = 420L; const val OGAP = 160L
        const val RISE_IN = 300L; const val RISE_OUT = 400L; const val RISE_WAIT = 240L; const val ROOM = -13f
        private const val INK = Look.TEXT
        // each half starts at the top middle and ends at a foot
        private val IN by lazy { Logo.innerHalves.map { PathMeasure(it, false) } }
        private val OUT by lazy { Logo.outerHalves.map { PathMeasure(it, false) } }
    }
}
