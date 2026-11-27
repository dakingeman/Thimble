package io.github.dakingeman.browserlab

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * R211 (Emre: GitHub's icon "is really hard to see… there should be a rule in place"): a site's icon must be readable
 * on Thimble's dark surfaces, whatever the site sends.
 *
 * The rule, measured on the icon itself: enough of it must stand out from a card (3 : 1 against [Look.SURFACE], the
 * rule for shapes). An icon that doesn't is one of two kinds:
 *  - one dark colour on a see-through ground (GitHub's mark): it is redrawn in Thimble's light ink, same shape. That is
 *    what such sites do themselves for dark mode, when they bother.
 *  - anything else (several dark colours, or a dark picture with no see-through parts): its colours are lifted by the
 *    essence rule (R213): hue and saturation stay exactly as they are, only lightness moves, and only as far as needed for
 *    the icon to read. In a dark picture the darkest tone stays put and the lightest rises, so a sign on a dark tile shows
 *    (R212, Emre: "just a white frame doesn't really help").
 *  - only if that still doesn't read: its own colours on a light plate.
 * Icons that already read well are returned untouched. The fetcher also prefers a version of the icon that reads as it
 * is (a site's dark-mode icon, its home-screen icon), see [best].
 */
object IconCare {
    /** How much of an icon's box must stand out, or how much of its painted part. */
    const val OF_BOX = 0.06f
    const val OF_PAINT = 0.25f
    const val CONTRAST = 3.0
    const val PLATE = Look.TEXT

    private fun lin(v: Int): Double { val x = v / 255.0; return if (x <= 0.03928) x / 12.92 else ((x + 0.055) / 1.055).pow(2.4) }
    private fun lum(c: Int) = 0.2126 * lin(c shr 16 and 0xFF) + 0.7152 * lin(c shr 8 and 0xFF) + 0.0722 * lin(c and 0xFF)
    private fun contrast(a: Int, b: Int): Double { val x = lum(a); val y = lum(b); return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05) }
    private fun over(px: Int, under: Int): Int {
        val a = (px ushr 24) / 255f
        fun mix(s: Int) = ((px shr s and 0xFF) * a + (under shr s and 0xFF) * (1 - a)).toInt()
        return (0xFF shl 24) or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
    }

    class Reading(val ofBox: Float, val ofPaint: Float, val oneColour: Boolean, val seeThrough: Float) {
        val readable get() = ofBox >= OF_BOX || ofPaint >= OF_PAINT
    }

    /** Looks at the icon (at 48 px at most, that is plenty) and says how much of it stands out from a card. */
    fun read(src: Bitmap, surface: Int = Look.SURFACE): Reading {
        val n = minOf(48, src.width, src.height).coerceAtLeast(1)
        val small = if (src.width == n && src.height == n) src else Bitmap.createScaledBitmap(src, n, n, true)
        val px = IntArray(n * n); small.getPixels(px, 0, n, 0, 0, n, n)
        var paint = 0; var stand = 0; var r = 0L; var g = 0L; var b = 0L
        for (p in px) { if (p ushr 24 < 128) continue; paint++; r += p shr 16 and 0xFF; g += p shr 8 and 0xFF; b += p and 0xFF
            if (contrast(over(p, surface), surface) >= CONTRAST) stand++ }
        if (paint == 0) return Reading(0f, 0f, false, 1f)
        val mr = r / paint; val mg = g / paint; val mb = b / paint; var near = 0
        for (p in px) { if (p ushr 24 < 128) continue
            val dr = (p shr 16 and 0xFF) - mr; val dg = (p shr 8 and 0xFF) - mg; val db = (p and 0xFF) - mb
            if (sqrt((dr * dr + dg * dg + db * db).toDouble()) <= 20.0) near++ }
        return Reading(stand / px.size.toFloat(), stand / paint.toFloat(), near >= paint * 0.9f, 1f - paint / px.size.toFloat())
    }

    /** Of several versions of one site's icon, the one to keep: one that reads as it is before one that needs help, then the sharper one. */
    fun score(b: Bitmap): Int = (if (try { read(b).readable } catch (_: Exception) { false }) 1000 else 0) + minOf(b.width, 192)
    fun best(all: List<Bitmap>): Bitmap? = all.maxByOrNull { score(it) }

    /** Hue (0..1), saturation and lightness of a colour. */
    fun hsl(p: Int): FloatArray {
        val r = (p shr 16 and 0xFF) / 255f; val g = (p shr 8 and 0xFF) / 255f; val b = (p and 0xFF) / 255f
        val mx = maxOf(r, g, b); val mn = minOf(r, g, b); val l = (mx + mn) / 2f; val d = mx - mn
        if (d < 1e-5f) return floatArrayOf(0f, 0f, l)
        val sat = d / (1f - kotlin.math.abs(2f * l - 1f))
        val h = when (mx) { r -> ((g - b) / d + (if (g < b) 6f else 0f)); g -> (b - r) / d + 2f; else -> (r - g) / d + 4f } / 6f
        return floatArrayOf(h, sat.coerceIn(0f, 1f), l)
    }
    private fun rgb(h: Float, s: Float, l: Float): Int {
        val c = (1f - kotlin.math.abs(2f * l - 1f)) * s; val x = c * (1f - kotlin.math.abs((h * 6f) % 2f - 1f)); val m = l - c / 2f
        val (r, g, b) = when ((h * 6f).toInt() % 6) { 0 -> Triple(c, x, 0f); 1 -> Triple(x, c, 0f); 2 -> Triple(0f, c, x); 3 -> Triple(0f, x, c); 4 -> Triple(x, 0f, c); else -> Triple(c, 0f, x) }
        fun ch(v: Float) = ((v + m) * 255f + 0.5f).toInt().coerceIn(0, 255)
        return (ch(r) shl 16) or (ch(g) shl 8) or ch(b)
    }

    /** The lightness (0..1) of the icon's darkest and lightest painted tones (its 5 % and 95 % marks). */
    fun range(src: Bitmap): Pair<Float, Float>? {
        val w = src.width; val h = src.height; val px = IntArray(w * h); src.getPixels(px, 0, w, 0, 0, w, h)
        val ls = ArrayList<Float>(); for (p in px) if (p ushr 24 >= 128) ls += hsl(p)[2]
        if (ls.isEmpty()) return null
        ls.sort(); return ls[(ls.size * 0.05f).toInt()] to ls[minOf(ls.size - 1, (ls.size * 0.95f).toInt())]
    }

    /**
     * The essence rule. Every painted pixel keeps its hue, its saturation and its place in the icon's own order from dark
     * to light; that order, [a]..[b], is moved onto [lo]..[hi]. Nothing else about a colour changes.
     */
    fun lift(src: Bitmap, a: Float, b: Float, lo: Float, hi: Float): Bitmap {
        val w = src.width; val h = src.height; val px = IntArray(w * h); src.getPixels(px, 0, w, 0, 0, w, h)
        val flat = b - a < 0.03f
        for (i in px.indices) { val p = px[i]; if (p ushr 24 == 0) continue
            val c = hsl(p); val t = if (flat) 1f else ((c[2] - a) / (b - a)).coerceIn(0f, 1f)
            px[i] = (p and android.graphics.Color.BLACK) or rgb(c[0], c[1], lo + t * (hi - lo)) }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }

    /** The icon as Thimble shows it: itself when it reads well, else redrawn light or set on a light plate. */
    fun readable(src: Bitmap): Bitmap {
        val seen = try { read(src) } catch (_: Exception) { return src }
        if (seen.readable) return src
        val w = src.width; val h = src.height
        if (seen.oneColour && seen.seeThrough >= 0.08f) {
            // one dark colour on a see-through ground: the same shape in light ink
            val px = IntArray(w * h); src.getPixels(px, 0, w, 0, 0, w, h)
            val ink = Look.TEXT and 0xFFFFFF
            for (i in px.indices) px[i] = (px[i] and android.graphics.Color.BLACK) or ink
            return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
        }
        // R213 (Emre: "keep the essence… still recognizable"): only lightness moves, and only as far as needed. Hue and
        // saturation of every pixel stay exactly as they are. The search runs on a small copy; the result is applied once.
        val small = if (w > 48) Bitmap.createScaledBitmap(src, 48, 48, true) else src
        val (a, b) = range(small) ?: return src
        if (seen.seeThrough >= 0.08f) {
            // shapes on a see-through ground: every colour has to read, so the icon's whole range of light and dark moves up together
            val span = minOf(b - a, 0.2f); var lo = a
            while (lo + span <= 0.96f) { lo += 0.02f; if (read(lift(small, a, b, lo, lo + span)).ofPaint >= 0.9f) return lift(src, a, b, lo, lo + span) }
        } else {
            // a picture with no see-through parts: its darkest tone stays where it is, its lightest rises until the picture reads
            var hi = b
            while (hi <= 0.94f) { hi += 0.02f; if (read(lift(small, a, b, a, hi)).readable) return lift(src, a, b, a, hi) }
        }
        // its own colours, on a light plate (corner a little under a quarter, the icon at three quarters)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val c = Canvas(out)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG); p.color = PLATE
        c.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), w * 0.22f, h * 0.22f, p)
        c.drawBitmap(src, null, RectF(w * 0.125f, h * 0.125f, w * 0.875f, h * 0.875f), p)
        return out
    }
}
