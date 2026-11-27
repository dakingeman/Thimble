package io.github.dakingeman.browserlab

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View

/** R134 (R133-M): while X is held on a tab section, its count turns into Inlay's X badge with Thimble's white hold ring filling round it. */
class XRing(context: Context) : View(context) {
    var progress = 0f; set(v) { field = v.coerceIn(0f, 1f); invalidate() }
    /** R157: the button the ring belongs to (X for closing, Y for Settings). */
    var key = "X"
    private val dp = resources.displayMetrics.density
    private val badges = Badges(dp)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val r = RectF()
    override fun onDraw(c: Canvas) {
        val cx = width / 2f; val cy = height / 2f; // R226: the ring every hold fills: 3 wide (was 2.5), its track white at 12 %
        val w = Look.RING * dp; val rad = minOf(width, height) / 2f - w / 2f
        p.strokeWidth = w
        r.set(cx - rad, cy - rad, cx + rad, cy + rad)
        p.color = Design.Veil.LIFT; c.drawOval(r, p)
        p.color = android.graphics.Color.WHITE; c.drawArc(r, -90f, 360f * progress, false, p)
        badges.draw(c, listOf(key), cx - badges.width(key) / 2f, cy)
    }
}
