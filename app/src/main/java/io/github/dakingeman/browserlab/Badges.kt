package io.github.dakingeman.browserlab

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import com.caverock.androidsvg.RenderOptions
import com.caverock.androidsvg.SVG
import org.json.JSONObject
import kotlin.math.min

/**
 * R116: Inlay's button badges, brought over as they are (Inlay's BadgePainter, Xbox style, the buttons as printed on a
 * wide handheld like the Odin). Same dark plate, 30 % white edge, coloured A B X Y, the Menu and View glyphs, the stick
 * from above, the D-pad cross, the HOLD capsule. Drawn in code, so they are sharp at any size.
 */
/**
 * R138: which buttons the badges show. Automatic goes by the controller's maker (Sony: PlayStation, Nintendo: Switch,
 * everything else, the Odin included: Xbox); Settings → Controls → Button icons can pick one. Keys are always the jobs
 * Android names (A is the bottom button's job, as Android numbers them); a style draws the button you really press.
 */
object Pad {
    const val XBOX = 1; const val PS = 2; const val SWITCH = 3
    /** Settings: 0 Automatic, 1 Xbox, 2 PlayStation, 3 Switch. */
    var choice = 0
    /** What Automatic found on the last controller used. */
    var detected = XBOX
    /** Settings → "Open with": the right button opens, the bottom one goes back (Switch-style buttons only). */
    var swapAB = false
    val style get() = if (choice in 1..3) choice else detected
    /** A and B trade jobs: only ever with Switch-style buttons, so every other layout stays exactly as it was.
     *  R139: it changes only in [apply] (Thimble starts, Settings closes), never while you're changing it. */
    var swapped = false; private set
    /** Returns true when the swap changed. */
    fun apply(): Boolean { val n = style == SWITCH && swapAB; val c = n != swapped; swapped = n; return c }
    /** The position a job sits on (bottom A, right B, left X, top Y), after the swap. */
    fun position(k: String) = if (swapped) when (k) { "A" -> "B"; "B" -> "A"; else -> k } else k
    fun fromVendor(v: Int) = when (v) { 0x054C -> PS; 0x057E -> SWITCH; else -> XBOX }
}

class Badges(private val dp: Float) {
    var scale = 1f
    private val plate = Color.parseColor("#F20A0A0D")
    private val edge = Color.parseColor("#4DFFFFFF")
    private val ink = Color.WHITE
    private val face = mapOf("A" to Color.parseColor("#6CC24A"), "B" to Color.parseColor("#F0503C"),
        "X" to Color.parseColor("#3E9BFF"), "Y" to Color.parseColor("#F5C518"))
    private val strokeBadge = 1.3f; private val hairline = 1f

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.create("sans-serif", Typeface.BOLD) }
    private val glyph = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }

    val radius get() = 6.5f * dp * scale
    val height get() = radius * 2
    val gap get() = 3f * dp * scale

    private fun shoulderPaint() = label.apply { textSize = 7f * dp * scale; letterSpacing = 0f }
    private fun isStick(k: String) = k == "LS" || k == "RS"
    /** LB RB LT RT, and any other word key (Enter) drawn the same way, as a text pill. */
    private fun isShoulder(k: String) = k == "LB" || k == "RB" || k == "LT" || k == "RT" || (k.length > 2 && k != "START" && k != "SELECT" && k != "DPAD")

    /** R138: the shoulder's name as the controller prints it (Xbox LB, PlayStation L1, Switch L). */
    private fun shoulderText(k: String) = when (Pad.style) {
        Pad.PS -> when (k) { "LB" -> "L1"; "RB" -> "R1"; "LT" -> "L2"; "RT" -> "R2"; else -> k }
        Pad.SWITCH -> when (k) { "LB" -> "L"; "RB" -> "R"; "LT" -> "ZL"; "RT" -> "ZR"; else -> k }
        else -> k
    }
    /** Next to the stick drawing: L or R (PlayStation says L3 and R3). */
    private fun stickText(k: String) = if (Pad.style == Pad.PS) k.take(1) + "3" else k.take(1)

    /** One badge's width. Keys: A B X Y LB RB LT RT LS RS START SELECT DPAD. */
    fun width(k: String): Float = when {
        isStick(k) -> height + maxOf(shoulderPaint().measureText(stickText("L")), shoulderPaint().measureText(stickText("R"))) + 6f * dp * scale   // L and R pills the same width
        isShoulder(k) -> shoulderPaint().measureText(shoulderText(k)) + 8f * dp * scale
        else -> height
    }
    /** Several badges side by side (LB RB). */
    fun width(keys: List<String>) = keys.sumOf { width(it).toDouble() }.toFloat() + gap * (keys.size - 1).coerceAtLeast(0)

    private fun holdPaint() = label.apply { textSize = 6.5f * dp * scale; letterSpacing = 0.14f }
    private val holdPad get() = 2f * dp * scale
    private fun holdLabelWidth() = holdPad + 5f * dp * scale + holdPaint().measureText("HOLD").also { label.letterSpacing = 0f } + 4f * dp * scale
    fun heldWidth(keys: List<String>) = holdLabelWidth() + width(keys) + holdPad
    val heldHeight get() = height + 2 * holdPad

    /** Draws badges from [left], centred on [cy]; held ones sit in Inlay's HOLD capsule. Returns the right edge. */
    fun draw(c: Canvas, keys: List<String>, left: Float, cy: Float, held: Boolean = false, accent: Int = Look.PINE_TEXT): Float {
        if (!held) { var x = left; keys.forEachIndexed { i, k -> x = one(c, k, x, cy, true) + if (i < keys.lastIndex) gap else 0f }; return x }
        val w = heldWidth(keys); val h = heldHeight
        val box = RectF(left, cy - h / 2, left + w, cy + h / 2)
        fill.color = plate; c.drawRoundRect(box, h / 2, h / 2, fill)
        ring.strokeWidth = hairline * dp * scale; ring.color = edge; val e = ring.strokeWidth / 2f
        c.drawRoundRect(box.left + e, box.top + e, box.right - e, box.bottom - e, h / 2 - e, h / 2 - e, ring)
        val p = holdPaint().apply { color = accent; textAlign = Paint.Align.LEFT }
        c.drawText("HOLD", box.left + holdPad + 5f * dp * scale, cy - (p.descent() + p.ascent()) / 2f, p)
        p.textAlign = Paint.Align.CENTER; p.letterSpacing = 0f
        var x = box.right - holdPad - width(keys)
        keys.forEachIndexed { i, k -> x = one(c, k, x, cy, false) + if (i < keys.lastIndex) gap else 0f }
        return box.right
    }

    private fun one(c: Canvas, k: String, left: Float, cy: Float, edged: Boolean): Float {
        if (k == "DPAD") return dpad(c, left, cy)
        val w = width(k); val r = radius
        val box = RectF(left, cy - r, left + w, cy + r)
        fill.color = plate; c.drawRoundRect(box, r, r, fill)
        ring.color = edge; ring.strokeWidth = hairline * dp * scale; val e = ring.strokeWidth / 2f
        if (edged) c.drawRoundRect(box.left + e, box.top + e, box.right - e, box.bottom - e, r - e, r - e, ring)
        val cx = left + w / 2f
        glyph.strokeWidth = strokeBadge * dp * scale; glyph.color = ink
        if (isStick(k)) {
            val sx = left + r
            c.drawCircle(sx, cy, r * 0.62f, glyph)
            fill.color = ink; c.drawCircle(sx, cy, r * 0.3f, fill)
            val p = shoulderPaint().apply { color = ink; textAlign = Paint.Align.LEFT }
            c.drawText(stickText(k), sx + r * 0.62f + 2.5f * dp * scale, cy - (p.descent() + p.ascent()) / 2f, p)
            p.textAlign = Paint.Align.CENTER
            return box.right
        }
        if (isShoulder(k)) { val p = shoulderPaint().apply { color = ink }; c.drawText(shoulderText(k), cx, cy - (p.descent() + p.ascent()) / 2f, p); return box.right }
        val g = r * 0.48f
        when (k) {
            // Start: Xbox Menu and PlayStation Options are three lines; Switch is a plus (Inlay's BadgePainter)
            "START" -> if (Pad.style == Pad.SWITCH) { c.drawLine(cx - g, cy, cx + g, cy, glyph); c.drawLine(cx, cy - g, cx, cy + g, glyph) }
                else for (i in -1..1) c.drawLine(cx - g * 0.9f, cy + i * g * 0.62f, cx + g * 0.9f, cy + i * g * 0.62f, glyph)
            // Select: Switch minus, PlayStation Create (three short rays)
            "SELECT" -> if (Pad.style == Pad.SWITCH) c.drawLine(cx - g, cy, cx + g, cy, glyph) else if (Pad.style == Pad.PS) {
                val len = g * 0.95f; val bottom = cy + len / 2f
                for (deg in listOf(-22.0, 0.0, 22.0)) {
                    val a = Math.toRadians(deg); val off = if (deg == 0.0) 0f else g * 0.62f * Math.signum(deg).toFloat()
                    val bx = cx + off; val by = bottom + (if (deg == 0.0) 0f else len * 0.12f)
                    c.drawLine(bx, by, bx + (len * Math.sin(a)).toFloat(), by - (len * Math.cos(a)).toFloat(), glyph)
                }
            } else {                                                                                                        // View: a window in front of another
                val gg = g * 0.9f; val q = gg * 1.15f; val fx = cx + gg - q; val fy = cy + gg - q
                c.drawRect(fx, fy, cx + gg, cy + gg, glyph)
                val bx = cx - gg; val by = cy - gg; val sw = glyph.strokeWidth
                c.drawPath(Path().apply { moveTo(bx, fy - sw); lineTo(bx, by); lineTo(bx + q, by); lineTo(bx + q, fy - sw) }, glyph)
            }
            "A", "B", "X", "Y" -> faceButton(c, Pad.position(k), cx, cy, g)
            else -> letter(c, k, cx, cy, ink)
        }
        return box.right
    }

    private val facePs = mapOf("A" to Color.parseColor("#8FB4FF"), "B" to Color.parseColor("#FF6B6B"),
        "X" to Color.parseColor("#F59BD5"), "Y" to Color.parseColor("#4DD6B5"))       // cross, circle, square, triangle
    private fun letter(c: Canvas, t: String, cx: Float, cy: Float, colour: Int) {
        label.textSize = 8.5f * dp * scale; label.letterSpacing = 0f; label.color = colour
        c.drawText(t, cx, cy - (label.descent() + label.ascent()) / 2f, label)
    }
    /** A face button by its position (A bottom, B right, X left, Y top), drawn the way [Pad.style] prints it (Inlay's BadgePainter). */
    private fun faceButton(c: Canvas, pos: String, cx: Float, cy: Float, g: Float) {
        when (Pad.style) {
            Pad.PS -> {
                glyph.color = facePs.getValue(pos)
                when (pos) {
                    "A" -> { val k = g * 0.88f; c.drawLine(cx - k, cy - k, cx + k, cy + k, glyph); c.drawLine(cx + k, cy - k, cx - k, cy + k, glyph) }
                    // optical balance: the square a little smaller, the triangle a little bigger and on its visual centre
                    "B" -> c.drawCircle(cx, cy, g * 0.98f, glyph)
                    "X" -> c.drawRect(cx - g * 0.8f, cy - g * 0.8f, cx + g * 0.8f, cy + g * 0.8f, glyph)
                    else -> { val t = g * 1.1f; val h = t * 1.73f; val top = cy - h * 0.55f
                        c.drawPath(Path().apply { moveTo(cx, top); lineTo(cx + t, top + h); lineTo(cx - t, top + h); close() }, glyph) }
                }
                glyph.color = ink
            }
            // Nintendo prints the letters the other way round: bottom B, right A, left Y, top X
            Pad.SWITCH -> letter(c, when (pos) { "A" -> "B"; "B" -> "A"; "X" -> "Y"; else -> "X" }, cx, cy, ink)
            else -> letter(c, pos, cx, cy, face[pos] ?: ink)
        }
    }

    // ---- R138: words with badges in them ------------------------------------------------------------
    // "{X} opens another", "{LB RB} to go through them", "{hold X} to close". Every note, pill and hint that names a
    // button shows the badge itself, in the style of the controller in your hands.
    private class Token(val keys: List<String>, val held: Boolean)
    private fun parse(s: String): List<Any> {
        val out = ArrayList<Any>(); var at = 0
        for (m in TOKEN.findAll(s)) {
            if (m.range.first > at) out.add(s.substring(at, m.range.first))
            val w = m.groupValues[1].trim().split(' ').filter { it.isNotEmpty() }
            if (w.firstOrNull() == "hold") out.add(Token(w.drop(1), true)) else out.add(Token(w, false))
            at = m.range.last + 1
        }
        if (at < s.length) out.add(s.substring(at))
        return out
    }
    /** Badges sized to sit beside words of [p]'s size: a little taller than a capital letter. */
    private fun fit(p: Paint) { scale = p.textSize * 1.32f / (13f * dp) }
    private fun tokenWidth(t: Token) = if (t.held) heldWidth(t.keys) else width(t.keys)
    private val tokenGap get() = 1.5f * dp * scale      // the words' own spaces do most of the spacing
    fun richWidth(s: String, p: Paint): Float {
        if (!s.contains('{')) return p.measureText(s)
        val keep = scale; fit(p)
        val w = parse(s).sumOf { (if (it is Token) tokenWidth(it) + 2 * tokenGap else p.measureText(it as String)).toDouble() }.toFloat()
        scale = keep; return w
    }
    /** Draws [s] from [x] on [baseline] with [p] (LEFT aligned); the badges sit on the words' middle. Returns the right edge. */
    fun drawRich(c: Canvas, s: String, x: Float, baseline: Float, p: Paint): Float {
        if (!s.contains('{')) { c.drawText(s, x, baseline, p); return x + p.measureText(s) }
        val keep = scale; fit(p)
        val cy = baseline + (p.ascent() + p.descent()) / 2f
        var at = x
        for (part in parse(s)) {
            if (part is Token) {
                at += tokenGap
                val w = tokenWidth(part)
                val layer = if (p.alpha < 255) c.saveLayerAlpha(at, cy - heldHeight, at + w, cy + heldHeight, p.alpha) else -1
                draw(c, part.keys, at, cy, part.held)
                if (layer >= 0) c.restoreToCount(layer)
                at += w + tokenGap
            } else { val t = part as String; c.drawText(t, at, baseline, p); at += p.measureText(t) }
        }
        scale = keep; return at
    }
    /** For a TextView: the same words with each {token} replaced by a badge that follows the text's size. */
    fun spanned(s: String): CharSequence {
        if (!s.contains('{')) return s
        val b = android.text.SpannableStringBuilder()
        for (part in parse(s)) {
            if (part is Token) { val st = b.length; b.append("\uFFFC"); b.setSpan(Span(part), st, b.length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
            else b.append(part as String)
        }
        return b
    }
    private inner class Span(val t: Token) : android.text.style.ReplacementSpan() {
        override fun getSize(p: Paint, text: CharSequence?, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int {
            val keep = scale; fit(p); val w = tokenWidth(t) + 2 * tokenGap; val hh = (if (t.held) heldHeight else height) / 2f; scale = keep
            if (fm != null) {
                p.getFontMetricsInt(fm)
                val mid = (fm.ascent + fm.descent) / 2f
                fm.ascent = minOf(fm.ascent, (mid - hh - 1).toInt()); fm.top = minOf(fm.top, fm.ascent)
                fm.descent = maxOf(fm.descent, (mid + hh + 1).toInt()); fm.bottom = maxOf(fm.bottom, fm.descent)
            }
            return kotlin.math.ceil(w).toInt()
        }
        override fun draw(c: Canvas, text: CharSequence?, start: Int, end: Int, x: Float, top: Int, y: Int, bottom: Int, p: Paint) {
            val keep = scale; fit(p)
            val cy = y + (p.ascent() + p.descent()) / 2f
            this@Badges.draw(c, t.keys, x + tokenGap, cy, t.held)
            scale = keep
        }
    }
    companion object { private val TOKEN = Regex("\\{([^}]+)\\}") }

    /** Inlay's D-pad badge with the whole cross showing: it means "the D-pad", not one direction. */
    private fun dpad(c: Canvas, left: Float, cy: Float): Float {
        val r = radius; val cx = left + r
        fill.color = plate; ring.color = edge; ring.strokeWidth = hairline * dp * scale
        c.drawCircle(cx, cy, r, fill); c.drawCircle(cx, cy, r - ring.strokeWidth / 2, ring)
        val a = r * 0.62f; val t = r * 0.22f
        fill.color = ink
        c.drawPath(Path().apply {
            moveTo(cx - t, cy - a); lineTo(cx + t, cy - a); lineTo(cx + t, cy - t); lineTo(cx + a, cy - t)
            lineTo(cx + a, cy + t); lineTo(cx + t, cy + t); lineTo(cx + t, cy + a); lineTo(cx - t, cy + a)
            lineTo(cx - t, cy + t); lineTo(cx - a, cy + t); lineTo(cx - a, cy - t); lineTo(cx - t, cy - t); close()
        }, fill)
        return left + height
    }
}

/** R116: Inlay's wide handheld picture (Xbox labels, like the Odin), with chosen buttons lit by the picture's own press rules. */
class HandheldPicture(context: Context) {
    private val svg: SVG? = runCatching { context.assets.open("devices/wide-xbox.svg").use { SVG.getFromInputStream(it) }.apply { setDocumentWidth("100%"); setDocumentHeight("100%") } }.getOrNull()
    private val css: JSONObject? = runCatching { JSONObject(context.assets.open("devices/wide-xbox.json").bufferedReader().use { it.readText() }) }.getOrNull()
    val aspect: Float get() = svg?.documentViewBox?.let { it.width() / it.height() } ?: 1.6f
    private var cache: android.graphics.Bitmap? = null; private var cacheKey = ""

    /** Draws the picture into [box], the buttons in [lit] (A, B, X, Y, LB, RB, LT, RT, LS, RS, Dup, Ddown, Dleft, Dright, START, SELECT) in [accent]. */
    fun draw(c: Canvas, box: RectF, lit: Set<String>, accent: Int) {
        val pic = svg ?: return
        val w = box.width().toInt(); val h = box.height().toInt(); if (w <= 0 || h <= 0) return
        val colour = String.format("#%06X", accent and 0xFFFFFF)
        // each D-pad arm carries its own copy of the cross: only the first copy is kept, so two lit arms both show (Inlay, 30 Oct 2026)
        val armCopy = Regex("^\\.([A-Za-z]+)(\\d+)\\{display:inline\\}$")
        val arms = setOf("Dup", "Ddown", "Dleft", "Dright")
        val first = (lit intersect arms).mapNotNull { k -> css?.optString(k)?.lines()?.firstNotNullOfOrNull { armCopy.matchEntire(it.trim()) }?.groupValues?.get(2)?.toInt() }.minOrNull()
        val sheet = lit.mapNotNull { k -> css?.optString(k)?.takeIf { it.isNotEmpty() }?.let { r ->
            if (k !in arms || first == null) r else r.lines().filterNot { l -> armCopy.matchEntire(l.trim())?.groupValues?.get(2)?.toInt()?.let { it != first } == true }.joinToString("\n") } }
            .joinToString("\n").replace("ACC", colour)
        val key = "$w|$h|$sheet"
        if (key != cacheKey || cache == null) {
            if (cache?.width != w || cache?.height != h) { cache?.recycle(); cache = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888) }
            cache!!.eraseColor(0)
            val o = RenderOptions.create().viewPort(0f, 0f, w.toFloat(), h.toFloat()); if (sheet.isNotEmpty()) o.css(sheet)
            pic.renderToCanvas(Canvas(cache!!), o); cacheKey = key
        }
        c.drawBitmap(cache!!, box.left, box.top, null)
    }
}
