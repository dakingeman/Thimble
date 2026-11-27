package io.github.dakingeman.browserlab

import android.graphics.Bitmap
import org.json.JSONObject
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * R265, test builds only: how readable the page really is, measured from the pixels on screen (the way the eye sees it),
 * whatever the site's code says its colours are. Text over photos, pictures drawn as backgrounds, things drawn on a canvas:
 * all measured the same way.
 *
 * Text: the ground is the most common shade inside its line box, the ink the shade furthest from it. Below 3 to 1 (2.2 to 1
 * for big or bold words, where thin edges blur the measurement) it is called hard to read.
 * Pictures and icons: the shade furthest from the ground around them. Below 1.6 to 1 they all but vanish.
 */
object PixelAudit {
    class Hit(val kind: String, val x: Int, val y: Int, val w: Int, val h: Int, val ratio: Double, val words: String, val note: String)

    private fun lin(c: Int): Double { val v = c / 255.0; return if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4) }
    private fun lum(p: Int): Double = 0.2126 * lin((p shr 16) and 255) + 0.7152 * lin((p shr 8) and 255) + 0.0722 * lin(p and 255)
    private fun ratio(a: Double, b: Double) = (max(a, b) + 0.05) / (min(a, b) + 0.05)

    private fun shades(b: Bitmap, l: Int, t: Int, r: Int, bt: Int): DoubleArray {
        val w = r - l; val h = bt - t; if (w <= 0 || h <= 0) return DoubleArray(0)
        val step = max(1, sqrt(w * h / 2500.0).toInt())
        val out = ArrayList<Double>()
        var y = t; while (y < bt) { var x = l; while (x < r) { out.add(lum(b.getPixel(x, y))); x += step }; y += step }
        return out.toDoubleArray().also { it.sort() }
    }
    private fun mode(s: DoubleArray): Pair<Double, Double> {
        if (s.isEmpty()) return 0.0 to 0.0
        val bins = IntArray(48); val sums = DoubleArray(48)
        s.forEach { v -> val k = min(47, (v.pow(1 / 2.4) * 48).toInt()); bins[k]++; sums[k] += v }
        val k = bins.indices.maxBy { bins[it] }
        return sums[k] / bins[k] to bins[k].toDouble() / s.size
    }
    private fun pct(s: DoubleArray, q: Double) = if (s.isEmpty()) 0.0 else s[min(s.size - 1, max(0, (q * (s.size - 1)).toInt()))]

    fun run(json: String, bmp0: Bitmap, top: Int): Pair<String, List<Hit>> {
        val bmp = if (bmp0.config == Bitmap.Config.HARDWARE) bmp0.copy(Bitmap.Config.ARGB_8888, false) else bmp0
        val o = JSONObject(json); val items = o.optJSONArray("items") ?: return "no items" to emptyList()
        val k = o.optDouble("dpr", bmp.width.toDouble() / max(1, o.optInt("W", bmp.width)))
        val hits = ArrayList<Hit>(); var nText = 0; var nPic = 0
        for (i in 0 until items.length()) { val it = items.getJSONObject(i)
            val l = max(0, (it.getInt("x") * k).toInt()); val t = max(0, (it.getInt("y") * k).toInt() - top)
            val r = min(bmp.width, ((it.getInt("x") + it.getInt("w")) * k).toInt()); val bt = min(bmp.height, ((it.getInt("y") + it.getInt("h")) * k).toInt() - top)
            if (r - l < 6 || bt - t < 6) continue
            when (it.getString("k")) {
                "t" -> { nText++
                    val s = shades(bmp, l, t, r, bt); val (ground, _) = mode(s)
                    // the ink is whichever end of the shades stands furthest from the ground (light words on blue, dark on yellow)
                    val hi = pct(s, 0.995); val lo = pct(s, 0.005); val ink = if (ratio(ground, hi) >= ratio(ground, lo)) hi else lo
                    val big = it.optInt("fs") >= 24 || (it.optInt("b") == 1 && it.optInt("fs") >= 18)
                    val rt = ratio(ground, ink)
                    if (rt < (if (big) 2.2 else 3.0)) hits.add(Hit("text", l, t, r - l, bt - t, rt, it.optString("s"), "g=%.3f i=%.3f".format(ground, ink))) }
                else -> { nPic++
                    val pad = max(4, (6 * k).toInt())
                    val ring = shades(bmp, max(0, l - pad), max(0, t - pad), min(bmp.width, r + pad), min(bmp.height, bt + pad))
                    val (ground, share) = mode(ring)
                    val inner = shades(bmp, l, t, r, bt)
                    val rt = max(ratio(ground, pct(inner, 0.995)), ratio(ground, pct(inner, 0.005)))
                    if (share > 0.2 && rt < 1.6) hits.add(Hit(it.getString("k"), l, t, r - l, bt - t, rt, "", "g=%.3f".format(ground))) }
            }
        }
        val list = hits.take(20).joinToString("; ") { "${it.kind}@${it.x},${it.y},${it.w}x${it.h} ${"%.2f".format(it.ratio)} ${it.note}" + (if (it.words.isNotEmpty()) " \"${it.words}\"" else "") }
        return "pixels ${bmp.width}x${bmp.height} k=${"%.2f".format(k)} top=$top: text $nText, hard to read ${hits.count { it.kind == "text" }} | pictures and icons $nPic, vanishing ${hits.count { it.kind != "text" }}" + (if (hits.isEmpty()) "" else " | $list") + (o.optString("why").takeIf { it.isNotEmpty() }?.let { " | left out $it" } ?: "") to hits
    }
}
