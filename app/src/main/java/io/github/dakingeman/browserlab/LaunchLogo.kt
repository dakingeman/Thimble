package io.github.dakingeman.browserlab

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * The logo animation drawn by the app itself, from the first frame of a launch (R94: "open up quite snappy").
 * The shapes are the brand kit's (version 2 since R208, from [Logo]); the timing is R73-B (lines grow in 260 ms since R153).
 * It sits exactly where the start page draws its logo, so when the page takes over nothing moves.
 * R208: the lines now end above the thumb's base, so each line grows down its side to its own foot and the thumb stays out below.
 */
class LaunchLogo(context: Context) : View(context) {
    var startedAt = 0L                 // uptime when it started; 0 = show the finished logo
    /** R135: the finished logo shows the lines the start page under it will start with (bits: 1 the inner line, 2 the outer line). */
    var lines = 3; set(v) { if (field != v) { field = v; invalidate() } }
    val done get() = startedAt == 0L || android.os.SystemClock.uptimeMillis() - startedAt >= END

    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = Logo.LW; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; color = Look.TEXT }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    override fun onDraw(c: Canvas) {
        val s = min(width, height) / Logo.BOX
        c.save(); c.scale(s, s); c.translate(-Logo.BOX_X, -Logo.BOX_Y)
        val t = if (startedAt == 0L) END.toFloat() else (android.os.SystemClock.uptimeMillis() - startedAt).toFloat()
        // the inner line leaves the tip on beat 1, the outer on beat 2; after half a beat's pause both grow into the thimble
        val g2 = Logo.INNER; val g1 = Logo.OUTER
        val a = when { t < TC -> null; t < TC + 2 * D + PAUSE -> Triple(g2.sig, cl((t - TC) / 100f), Logo.INNER_FROM + (g2.r - Logo.INNER_FROM) * sineOut((t - TC) / D)); else -> Triple(g2.sig + (g2.full - g2.sig) * sine((t - TC - 2 * D - PAUSE) / GROW), 1f, g2.r) }
        val b = when { t < TC + D -> null; t < TC + 2 * D + PAUSE + 40 -> Triple(g1.sig, cl((t - TC - D) / 80f), Logo.OUTER_FROM + (g1.r - Logo.OUTER_FROM) * sineOut((t - TC - D) / D)); else -> Triple(g1.sig + (g1.full - g1.sig) * sine((t - TC - 2 * D - PAUSE - 40) / GROW), 1f, g1.r) }
        val still = startedAt == 0L
        if (still) c.translate(0f, ProtectionMark.lift(if ((lines and 1) != 0) 1f else 0f, if ((lines and 2) != 0) 1f else 0f))
        if (!still || (lines and 2) != 0) b?.let { drawLine(c, g1, it.first, it.second, it.third) }
        if (!still || (lines and 1) != 0) a?.let { drawLine(c, g2, it.first, it.second, it.third) }
        val p = when { t < P0 -> 0f; t < TC -> sineOut((t - P0) / 80f); else -> 1f - sine((t - TC) / 160f) }
        val k = 1f - 0.10f * p
        c.save(); c.translate(Logo.CX, Logo.CY); c.scale(k, k); c.translate(-Logo.CX, -Logo.CY)
        fill.color = Look.PINE; c.drawPath(Logo.thumb, fill)
        fill.color = Look.TEXT; c.drawPath(Logo.nail, fill)
        if (p > 0.004f) { fill.color = android.graphics.Color.BLACK; fill.alpha = (255 * 0.16f * p).toInt(); c.drawPath(Logo.thumb, fill); fill.alpha = 255 }
        c.restore(); c.restore()
        if (!done) postInvalidateOnAnimation()
    }

    /** One line, [len] long along its path from the top: a signal arc while short, then down its sides to its feet. */
    private fun drawLine(c: Canvas, g: Logo.Arch, len: Float, op: Float, rr: Float) {
        if (len <= 0.01f || op <= 0f) return
        line.alpha = (255 * op).toInt()
        val path = Path(); val cx = Logo.CX; val cy = Logo.CY
        if (len <= g.lq) {
            val th = len / g.r * 180f / PI.toFloat()
            rect.set(cx - rr, cy - rr, cx + rr, cy + rr); path.addArc(rect, -90f - th, 2f * th)
        } else {
            val k = min(1f, (len - g.lq) / g.ll); val x = g.px + (g.b - g.px) * k; val y = cy - g.py + (g.end - cy + g.py) * k
            path.moveTo(cx - x, y); path.lineTo(cx - g.px, cy - g.py)
            rect.set(cx - g.r, cy - g.r, cx + g.r, cy + g.r); path.arcTo(rect, -180f + DEG, 180f - 2f * DEG, false)
            path.lineTo(cx + x, y)
        }
        c.drawPath(path, line)
    }

    companion object {
        private const val DEG = 4f                                     // every side leans 4 degrees
        const val D = 170f; const val P0 = 115f; const val TC = D; const val GROW = 260f; const val PAUSE = D / 2f      // R153: about 30 % quicker (END 1240 → 895 ms): opening felt slow (Emre)
        const val END = (TC + 2 * D + PAUSE + 40 + GROW).toLong()
        private fun cl(x: Float) = x.coerceIn(0f, 1f)
        private fun sine(x: Float) = (-(cos(PI.toFloat() * cl(x)) - 1f) / 2f)
        private fun sineOut(x: Float) = sin(cl(x) * PI.toFloat() / 2f)
    }
}
