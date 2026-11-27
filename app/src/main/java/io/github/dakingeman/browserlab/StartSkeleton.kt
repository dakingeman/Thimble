package io.github.dakingeman.browserlab

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.view.View
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * R124: the start page's own outline, drawn in exactly its places (the search box, the heading line, the recent-page cards
 * with a title line and a site line in each), with a soft light passing over it while the real page loads. It sits under
 * the launch logo on the cover, so when the cover lifts nothing moves: the real words simply arrive where the lines were.
 */
class StartSkeleton(context: Context) : View(context) {
    companion object { /** R226: the light that passes over the outline while it loads. */ const val SHINE_W = 220f }
    var cards = 0
    /** R210: the "Kept out so far" line shows under the search, which puts everything below it one line (and its gap) lower. */
    var kept = false
    /** R210: the search engine's icon shows in the box, so the words start further in. */
    var engine = false
    private val dp = resources.displayMetrics.density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shine = Paint(Paint.ANTI_ALIAS_FLAG)
    private val r = RectF()
    private val born = SystemClock.uptimeMillis()

    override fun onDraw(c: Canvas) {
        // The page's own unit: Firefox lays the start page out in whole CSS pixels across the screen (R96)
        val w = width.toFloat(); if (w <= 0f) return
        val k = w / (w / dp).roundToInt().toFloat()
        val col = minOf(w, 760 * k); val left = (w - col) / 2f + 24 * k; val inner = col - 48 * k
        val shapes = ArrayList<Pair<RectF, Float>>()
        // the search box beside the logo, and a short line where its placeholder words go
        shapes += RectF(left + 72 * k, 36 * k, left + inner, 84 * k) to 24 * k
        val lines = ArrayList<RectF>()
        val words = left + 72 * k + (if (engine) Design.Size.CONTROL else Design.Space.XL) * k
        lines += RectF(words, 56 * k, words + 190 * k, 64 * k)
        // the quiet "Kept out so far" line: 12 under the search row, one body line (20) high, starting where the search words start
        val keptH = if (kept) (Design.Space.M + Design.Type.lineHeight(Design.Type.BODY)) * k else 0f
        if (kept) lines += RectF(words, 100 * k + 6 * k, words + 210 * k, 100 * k + 14 * k)
        if (cards > 0) {
            // "Pick up where you left off"
            val headTop = 32 * k + 56 * k + keptH + Design.Space.XXL * k
            lines += RectF(left + 4 * k, headTop + 6 * k, left + 4 * k + 160 * k, headTop + 14 * k)
            val gap = Design.Space.M * k; val cols = max(1, ((inner + gap) / (208 * k + gap)).toInt()); val cw = (inner - gap * (cols - 1)) / cols
            val gridTop = headTop + Design.Type.lineHeight(Design.Type.BODY) * k + Design.Space.M * k
            for (i in 0 until cards) {
                val x = left + (i % cols) * (cw + gap); val y = gridTop + (i / cols) * (64 * k + gap)
                shapes += RectF(x, y, x + cw, y + 64 * k) to Design.Corner.L * k
                lines += RectF(x + 16 * k, y + 17 * k, x + 16 * k + cw * 0.58f, y + 27 * k)        // the page's name
                lines += RectF(x + 16 * k, y + 40 * k, x + 16 * k + cw * 0.36f, y + 48 * k)        // its site
            }
        }
        fill.color = Look.SURFACE
        for ((s, rad) in shapes) c.drawRoundRect(s, rad, rad, fill)
        fill.color = Look.RAISED
        for (l in lines) c.drawRoundRect(l, l.height() / 2f, l.height() / 2f, fill)
        // a soft light passes over the lines, left to right, once every 1.2 s: it is loading, never stuck
        val band = SHINE_W * dp; val t = ((SystemClock.uptimeMillis() - born) % 1200L) / 1200f
        val x = -band + t * (w + 2 * band)
        shine.shader = LinearGradient(x, 0f, x + band, 0f, intArrayOf(android.graphics.Color.TRANSPARENT, Look.SHINE, android.graphics.Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
        for ((s, rad) in shapes) c.drawRoundRect(s, rad, rad, shine)
        if (visibility == VISIBLE && (parent as? View)?.visibility == VISIBLE) postInvalidateOnAnimation()
    }
}
