package io.github.dakingeman.browserlab

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View

/**
 * R163 (Emre: "the little icon next to it matched the icon of the tab that I just closed"): the closed tab's own site icon in
 * the note's tile. Several tabs closed at once show as a small fanned stack of their icons (at most three), so the picture
 * itself says "more than one".
 */
class NoteIcon(context: Context) : View(context) {
    private val dp = resources.displayMetrics.density
    private val tile = Paint(Paint.ANTI_ALIAS_FLAG)
    private val img = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val letter = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; isFakeBoldText = true }
    private val box = RectF(); private val clip = Path()
    var hosts: List<String> = emptyList(); set(v) { field = v.take(3); invalidate() }

    override fun onDraw(c: Canvas) {
        val n = hosts.size; if (n == 0) return
        val w = width.toFloat(); val h = height.toFloat()
        // R224: the tile's corner is the note tile's (8); a smaller card in a stack shrinks its corner with it, and the thin gap
        // round it (2) has its corner plus the gap, so the curves stay parallel
        val rad = Design.Corner.S * dp
        if (n == 1) { draw(c, hosts[0], RectF(0f, 0f, w, h), rad, 255); return }
        // a stack: the newest at the front (bottom left), the others peek out above and to the right, a little dimmer
        val s = w * 0.74f; val step = (w - s) / 2f
        for (k in n - 1 downTo 0) {
            val o = step * k
            val r = RectF(o, h - s - o, o + s, h - o)
            // a thin gap in the card's colour keeps each icon apart from the one behind it
            val g = Design.Size.RING_S * dp; val small = rad * s / w
            tile.color = Look.PANEL; tile.alpha = 255; c.drawRoundRect(RectF(r.left - g, r.top - g, r.right + g, r.bottom + g), small + g, small + g, tile)
            draw(c, hosts[k], r, small, if (k == 0) 255 else if (k == 1) 210 else 150)
        }
    }

    private fun draw(c: Canvas, host: String, r: RectF, rad: Float, a: Int) {
        val own = host.isEmpty() || host == "127.0.0.1"
        val b = if (own) null else SiteIcons.get(host)
        tile.color = Look.RAISED; tile.alpha = a; c.drawRoundRect(r, rad, rad, tile)
        when {
            own -> {          // Thimble's own page: the thimble, as in the tab row
                val s = r.width() * 0.66f
                c.save(); c.translate(r.centerX() - s / 2f, r.centerY() - s / 2f); c.scale(s / 384f, s / 384f); c.translate(-64f, -64f)
                tile.color = Look.PINE; tile.alpha = a; c.drawPath(Glyph.thimble, tile); c.restore()
            }
            b != null -> {
                c.save(); clip.reset(); clip.addRoundRect(r, rad, rad, Path.Direction.CW); c.clipPath(clip)
                img.alpha = a; c.drawBitmap(b, null, r, img); c.restore()
            }
            else -> {
                letter.color = Look.TEXT; letter.alpha = a; letter.textSize = r.height() * 0.48f
                c.drawText(host.removePrefix("www.").first().uppercase(), r.centerX(), r.centerY() - (letter.ascent() + letter.descent()) / 2f, letter)
            }
        }
    }
}
