package io.github.dakingeman.browserlab

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View
import kotlin.math.max
import kotlin.math.min

/** Draws the pointer, the lit link, small hints and the Tune panel on top of the page. Never takes touches. */
class SteerOverlay(context: Context) : View(context) {
    companion object {
        // R225: the pointer and the frame round a lit link were tuned on the Odin (R100-R160) so they read on any page; their
        // lines keep those widths, named here so they are never mistaken for slips. Everything else is on the rulebook.
        /** The dark line outside the frame (its gap and width), the thin dark line inside it, the colour ring between them. */
        /** The frame round a lit link: its corner, 2 out from the link. */ const val FRAME_R = 6f
        /** R280-B: the hover outline's line, thinner than the frame's 2.5. */ const val HOVER_W = 1.25f
        const val OUT_GAP = 2f; const val OUT_W = Design.Size.EDGE; const val IN_GAP = 1.65f; const val IN_W = 0.8f; const val RING_W = 2.5f
        /** The pointer's centre dot and its dark edge; the bigger dot while steering inside a large lit thing. */
        const val DOT_R = 2f; const val DOT_EDGE_R = 3f; const val STEER_DOT_R = 3.5f; const val STEER_DOT_EDGE_R = 5.5f
        /** A long press: the circle round a press with nothing lit, and how far the frame sinks. */
        const val HOLD_R = Design.Space.L; const val SINK = 3f
        /** The scroll bar: 4 wide (6 while a jump runs), 8 from the screen's ends and its right edge, at least a control long. */
        const val RAIL_W = Design.Space.XS; const val RAIL_HOT = Design.Size.RING_S; const val RAIL_M = Design.Space.S; const val RAIL_MIN = Design.Size.CONTROL
        /** The page's mark: a flag 12 by 8 with a 3 point; the line for "where you were" is 12 by 2. */
        const val FLAG_W = Design.Space.M; const val FLAG_H = Design.Space.S; const val FLAG_TIP = 3f
        /** The loading line along the top (3, like every line along the top) and the light that runs along it. */
        const val LOAD_H = 3f; const val GLOW_W = 140f
        /** Notes beside the scroll bar and over a lit control are pills: 40 and 36 high. */
        const val NOTE_H = 40f; const val HINT_H = Design.Size.TILE
        /** The lab's own Tune panel. */
        const val TUNE_W = 336f
    }
    private val dp = resources.displayMetrics.density
    private val sp = dp * resources.configuration.fontScale

    var pointerX = 0f
    var pointerY = 0f
    var dotAlpha = 0f
    var showPointer = false           // the small dot inside a lit link, while the stick is steering
    var shape: Shape? = null          // the outline to draw: pointer ring, frame, or in between
    var ghost: Shape? = null; var ghostAlpha = 0f
    var calm = false                  // Android's "Remove animations": the loading line keeps still
    var topBusy = false               // R107: the top centre is taken (quick search or the tab pill)
    var avoid: RectF? = null          // R107: the note card; the slider chip keeps clear of it   // a frame letting go after a far jump (R100)
    var fade = 1f                     // 1 = pointer and frame fully there, 0 = hidden (after a rest, or when a finger is used)
    var restFade = 1f                 // R279: the free pointer ring alone (not a lit link's frame) fades with "Pointer hides: Instantly / 1 s"
    var colour = Color.WHITE          // pointer and highlight colour
    var highlight: Box? = null        // the lit thing's box, only used to place the hint chip
    /** R280-B (Emre: in Free, "a tiny little highlight on the things the cursor touches… like when you hover something with
     *  your mouse"): a faint Pine outline round the link under the pointer, much lighter than the frame. Fades in and out. */
    var hover: Box? = null
    var hoverAlpha = 0f
    var held = false                  // A is held: the lit link and the pointer answer in the same frame
    var quiet = false                 // R323 (Emre: the thimble's highlight "very subtle … to hide the easter egg"): a faint thin ring only
    // R158 (Emre: "a small animation that shows that something is being long pressed"): while A is held on the page, a thin
    // ring round the press fills up to the moment it counts as a long press. It waits 150 ms, so a tap never shows it.
    var holdFrom = 0L; var holdX = 0f; var holdY = 0f; var holdMs = 500L
    var chipHeld = false              // the slider is held: the chip turns Pine, so you can see left and right now belong to it
    var chip = ""                     // a short hint next to the lit control, e.g. for a slider
    var chipAlpha = 1f                // R115: the resting reminder fades in; slider hints are always full
    var labelTitle = ""
    var labelSub = ""
    var labelAlpha = 0f               // 0..1
    var edge = 0                      // -1 top, 1 bottom: the end of the page a jump went to
    var edgeAlpha = 0f
    var loadLine = 0f                 // how far the page has loaded, 0..1, drawn as a thin Pine line along the top
    /** R138: Pine, or Dusk in a private tab: the bar, the mark and the chosen row follow the tab you're in. */
    var accent = Look.PINE
    /** The loading line: Pine, or the lifted Dusk in a private tab so it reads over the private line. */
    var loadColour = Look.PINE
    /** The scroll bar at rest: light grey, or the lifted Dusk in a private tab (the same brightness, so it reads the same on any page). */
    var railRest = Look.RAIL
    var loadAlpha = 0f                // the line fades out once the page is in
    var stillLoading = ""             // after 3 s: the site's name, for the "Still loading" sign
    var loadDone = false              // the page is in: the line fills and fades, the moving light stops
    var loadMs = 0L                   // how long it has been loading, for the sign's little animation

    // R119: Thimble's own scroll bar. Tune "rail": 0 S1 quiet, 1 S2 says Top or End after a jump, 2 S3 also marks where you were
    var railStyle = 0
    var railAlpha = 0f                // fades in when the page moves, out after a rest
    var railPos = 0f                  // how far down the page, 0..1
    var railLen = 1f                  // how much of the page the screen shows, 0..1
    var railHot = 0f                  // 0..1: Pine and a little wider while a jump runs
    var railChipY = -1f; var railChipIcon = 0; var railChipBadge = false     // R124: where the note sits (fixed), and what leads it
    var railChip = ""; var railChipAlpha = 0f        // S2, S3: "Top of the page" / "End of the page" beside the bar
    var railMark = -1f; var railMarkAlpha = 0f       // S3: where you were, 0..1 down the page
    var railTrail = -1f                              // S3: while jumping, where the jump started, 0..1
    var railPin = -1f                                // R120: this page's mark (it opens here), 0..1; always shown with the bar
    /** R123: the mark sits under the bar, as you see it: the bar lights up, and holding R takes the mark away. */
    fun pinUnderBar(): Boolean {
        if (railPin < 0f || height <= 0) return false
        val th = height - 2 * RAIL_M * dp; val len = maxOf(RAIL_MIN * dp, railLen * th).coerceAtMost(th)
        return kotlin.math.abs((th - len) * (railPin - railPos)) <= len / 2f
    }
    var railOnPin = 0f                               // R122: 0..1, the page sits at its mark: the bar turns Pine under the flag
    private val railBadges by lazy { Badges(dp).apply { scale = 1.5f } }

    // the Tune panel
    var tune: Tune? = null
    var tuneOpen = false
    var tuneRow = 0
    var tuneNote = ""

    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bold = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    private fun a(v: Int) = (v * fade.coerceIn(0f, 1f) * mul).toInt()

    private fun mix(c1: Int, c2: Int, t: Float): Int {
        fun ch(c: Int, sh: Int) = (c shr sh) and 0xFF
        fun m(sh: Int) = (ch(c1, sh) + (ch(c2, sh) - ch(c1, sh)) * t).toInt().coerceIn(0, 255)
        return (m(24) shl 24) or (m(16) shl 16) or (m(8) shl 8) or m(0)
    }

    /**
     * R119/R121: a slim, solid bar at the right edge, on a faint track. Marks sit in their own lane just left of it, never on
     * top of the bar, so nothing is ever drawn see-through over something else.
     * R225: on the rulebook: 8 from the ends and the edge (were 10 and 6), at least 48 long (was 44).
     */
    private fun drawRail(canvas: Canvas) {
        val m = RAIL_M * dp; val top = m; val bot = height - m; val th = bot - top
        val w = RAIL_W * dp + RAIL_HOT * dp * railHot
        val right = width - m; val left = right - w
        val len = maxOf(RAIL_MIN * dp, railLen * th).coerceAtMost(th)
        val y0 = top + (th - len) * railPos.coerceIn(0f, 1f)
        val al = railAlpha.coerceIn(0f, 1f)
        val lane = right - (RAIL_W + RAIL_HOT + Design.Space.XS) * dp       // the marks' lane ends 4 left of the widest bar
        val tw = RAIL_W * dp; val tr = tw / 2f
        fun at(f: Float) = top + (th - len) * f.coerceIn(0f, 1f) + len / 2f
        // the track: faint, the whole height, so the bar's length and place read at a glance
        fill.color = Color.WHITE; fill.alpha = (255 * (0.07f + 0.05f * railHot) * al).toInt()
        rect.set(right - tw, top, right, bot); canvas.drawRoundRect(rect, tr, tr, fill)
        // S3: while a jump runs, the stretch it covers glows on the track
        if (railStyle == 2 && railTrail >= 0f && railHot > 0.01f) {
            val a1 = at(railTrail); val a2 = y0 + len / 2f
            rect.set(right - tw, minOf(a1, a2), right, maxOf(a1, a2))
            fill.color = accent; fill.alpha = (110 * railHot * al).toInt(); canvas.drawRoundRect(rect, tr, tr, fill)
        }
        // the bar: solid, with a hairline edge so it reads on light pages and dark ones alike
        rect.set(left, y0, right, y0 + len)
        fill.color = mix(railRest, accent, maxOf(railHot, railOnPin)); fill.alpha = (255 * al).toInt()
        canvas.drawRoundRect(rect, w / 2f, w / 2f, fill)
        val hl = Design.Size.HAIRLINE * dp
        stroke.color = Color.BLACK; stroke.alpha = (90 * al).toInt(); stroke.strokeWidth = hl
        canvas.drawRoundRect(rect.left - hl / 2f, rect.top - hl / 2f, rect.right + hl / 2f, rect.bottom + hl / 2f, w / 2f + hl / 2f, w / 2f + hl / 2f, stroke)
        // S3's way back: a thin white line in the lane, with the way back beside it
        if (railStyle == 2 && railMark >= 0f && railMarkAlpha > 0.01f) {
            val my = at(railMark); val ma = railMarkAlpha * al; val lh = Design.Size.RING_S * dp
            rect.set(lane - FLAG_W * dp, my - lh / 2f, lane, my + lh / 2f)
            fill.color = Color.WHITE; fill.alpha = (220 * ma).toInt(); canvas.drawRoundRect(rect, lh / 2f, lh / 2f, fill)
            railChipAt(canvas, my, "Back to where you were", ma, lane - (FLAG_W + Design.Space.S) * dp, true)
        }
        // this page's mark: a solid Pine flag in the lane, pointing at the bar, edged so it never melts into the page
        if (railPin >= 0f) {
            val py = at(railPin)          // R122: where the middle of the bar is when the page sits at the mark
            flag(lane - FLAG_W * dp, py, FLAG_W * dp, FLAG_H * dp)
            fill.color = accent; fill.alpha = (255 * al).toInt(); canvas.drawPath(flagPath, fill)
            stroke.color = Look.INK; stroke.alpha = (200 * al).toInt(); stroke.strokeWidth = Design.Size.EDGE * dp; stroke.strokeJoin = Paint.Join.ROUND
            canvas.drawPath(flagPath, stroke)
        }
        // R124: a note stays where it was said (at the mark), it never rides along with the bar
        if (railChip.isNotEmpty() && railChipAlpha > 0.01f) railChipAt(canvas, if (railChipY >= 0f) railChipY else y0 + len / 2f, railChip, railChipAlpha * al, lane - (FLAG_W + Design.Space.S) * dp, railChipBadge, railChipIcon)
    }

    /** The page's mark: a flag [w] by [h] from [x], its point to the right at [cy], its other corners rounded. */
    private fun flag(x: Float, cy: Float, w: Float, h: Float) {
        val tip = FLAG_TIP * dp; val r = tip
        flagPath.rewind()
        flagPath.moveTo(x + r, cy - h / 2f); flagPath.lineTo(x + w - tip, cy - h / 2f); flagPath.lineTo(x + w, cy); flagPath.lineTo(x + w - tip, cy + h / 2f)
        flagPath.lineTo(x + r, cy + h / 2f); flagPath.quadTo(x, cy + h / 2f, x, cy + h / 2f - r); flagPath.lineTo(x, cy - h / 2f + r); flagPath.quadTo(x, cy - h / 2f, x + r, cy - h / 2f); flagPath.close()
    }

    /** Where the middle of the bar is now, and where the mark's flag sits (screen pixels down). */
    private fun railAt(f: Float): Float { val m = RAIL_M * dp; val th = height - 2 * m; val len = maxOf(RAIL_MIN * dp, railLen * th).coerceAtMost(th); return m + (th - len) * f.coerceIn(0f, 1f) + len / 2f }
    fun barCentreY(): Float = railAt(railPos)
    fun pinY(): Float = railAt(railPin)

    private val chipTitle = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    private val flagPath = android.graphics.Path()

    /**
     * R124: a note beside the scroll bar, in the same dress as the tab pill: panel ground, soft edge, a clear first part and a
     * quieter second part (split at " · "). [icon]: 1 the Pine flag, 2 the flag as an outline (the mark has gone).
     * Its right edge is at [right]; it is centred on [cy] but always fully on screen. It eases in from 8 away.
     * R225: a 40 pill, 16 in at the ends, 8 between its parts, words 14, the floating rim.
     */
    private fun railChipAt(canvas: Canvas, cy: Float, words: String, alpha: Float, right: Float, badge: Boolean, icon: Int = 0) {
        val parts = words.split(" · ", limit = 2); val title = parts[0]; val sub = parts.getOrElse(1) { "" }
        val pad = Design.Space.L * dp; val h = NOTE_H * dp; val gap = Design.Space.S * dp; val edge = Design.Space.S * dp
        text.textAlign = Paint.Align.LEFT; text.textSize = Design.Type.BODY * sp
        text.typeface = chipTitle; val tw = text.measureText(title)
        text.typeface = Typeface.DEFAULT; val sw = if (sub.isEmpty()) 0f else text.measureText(sub)
        val lead = if (badge) railBadges.width("RS") + gap else if (icon > 0) FLAG_W * dp + gap else 0f
        val w = pad + lead + tw + (if (sub.isEmpty()) 0f else gap + sw) + pad
        val a = alpha.coerceIn(0f, 1f); val ease = 1f - (1f - a) * (1f - a)
        val rr = right - (1f - ease) * Design.Space.S * dp
        val y = (cy - h / 2f).coerceIn(edge, height - edge - h)
        rect.set(rr - w, y, rr, y + h)
        rim(canvas, h / 2f, a)
        var x = rect.left + pad; val my = y + h / 2f
        if (badge) { val sl = canvas.saveLayerAlpha(rect, (255 * a).toInt()); railBadges.draw(canvas, listOf("RS"), x, my); canvas.restoreToCount(sl); x += lead }
        else if (icon > 0) {
            flag(x, my, FLAG_W * dp, FLAG_H * dp)
            if (icon == 1) { fill.color = accent; fill.alpha = (255 * a).toInt(); canvas.drawPath(flagPath, fill) }
            else { stroke.color = Look.MUTED; stroke.alpha = (255 * a).toInt(); stroke.strokeWidth = Design.Size.EDGE * dp; stroke.strokeJoin = Paint.Join.ROUND; canvas.drawPath(flagPath, stroke) }
            x += lead
        }
        val base = my - (text.ascent() + text.descent()) / 2f
        text.typeface = chipTitle; text.color = Look.TEXT; text.alpha = (255 * a).toInt(); canvas.drawText(title, x, base, text)
        if (sub.isNotEmpty()) { text.typeface = Typeface.DEFAULT; text.color = Look.MUTED; text.alpha = (255 * a).toInt(); canvas.drawText(sub, x + tw + gap, base, text) }
        text.typeface = Typeface.DEFAULT
    }

    /** R225: a floating card in [rect]: the panel, and the quiet rim (1.5 in Veil.RIM) every floating thing has. */
    private fun rim(canvas: Canvas, corner: Float, a: Float, ring: Int = 0) {
        fill.color = Look.PANEL; fill.alpha = (255 * a).toInt(); canvas.drawRoundRect(rect, corner, corner, fill)
        val e = (if (ring != 0) Design.Size.RING_S else Design.Size.EDGE) * dp
        stroke.color = if (ring != 0) ring else Design.Veil.RIM; stroke.alpha = ((if (ring != 0) 255 else Design.Veil.RIM ushr 24) * a).toInt(); stroke.strokeWidth = e
        canvas.drawRoundRect(rect.left + e / 2f, rect.top + e / 2f, rect.right - e / 2f, rect.bottom - e / 2f, corner - e / 2f, corner - e / 2f, stroke)
    }

    /** Breaks a sentence into lines that fit [maxWidth]; at most [maxLines]. */
    private fun wrap(s: String, size: Float, maxWidth: Float, maxLines: Int): List<String> {
        val out = ArrayList<String>(); var line = ""
        for (word in s.split(' ')) {
            val t = if (line.isEmpty()) word else "$line $word"
            if (widthOf(t, size) <= maxWidth || line.isEmpty()) line = t
            else { out.add(line); line = word; if (out.size == maxLines) break }
        }
        if (out.size < maxLines && line.isNotEmpty()) out.add(line)
        return out
    }

    private fun write(canvas: Canvas, s: String, x: Float, y: Float, size: Float, color: Int, align: Paint.Align, strong: Boolean = false, alpha: Int = 255) {
        text.textSize = size * sp; text.color = color; text.alpha = alpha; text.textAlign = align; text.typeface = if (strong) bold else Typeface.DEFAULT
        canvas.drawText(s, x, y, text)
    }
    /** R225: where words of [size] sit so their middle is at [cy] (no more hand-set baselines). */
    private fun baseFor(size: Float, cy: Float, strong: Boolean = false): Float { text.textSize = size * sp; text.typeface = if (strong) bold else Typeface.DEFAULT; return cy - (text.ascent() + text.descent()) / 2f }

    private fun widthOf(s: String, size: Float, strong: Boolean = false): Float { text.textSize = size * sp; text.typeface = if (strong) bold else Typeface.DEFAULT; return text.measureText(s) }


    private var mul = 1f
    private fun outline(canvas: Canvas, sh: Shape, alpha: Float) {
        mul = alpha * (sh.frame + (1f - sh.frame) * restFade.coerceIn(0f, 1f))
        // R323 (Emre: "shouldnt have a square highlight"): on a hidden thing the pointer fades out as it settles; the page's own hint takes over
        if (quiet) { mul *= (1f - sh.frame * 1.5f).coerceIn(0f, 1f); if (mul <= 0.01f) return }
        // one outline: the round pointer, the frame around a link, or on its way from one to the other
        rect.set(sh.l, sh.t, sh.r, sh.b)
        val rad = min(sh.rad, min(rect.width(), rect.height()) / 2f)
        if (sh.frame > 0.01f) { fill.color = colour; fill.alpha = a(((if (held) 90 else 40) * sh.frame).toInt()); canvas.drawRoundRect(rect, rad, rad, fill) }
        // a dark line outside and a thin one inside keep it readable on any page, and neither covers what is inside
        val out = OUT_GAP * dp; val inn = IN_GAP * dp
        rect.inset(-out, -out); stroke.color = Color.BLACK; stroke.alpha = a(210); stroke.strokeWidth = OUT_W * dp; canvas.drawRoundRect(rect, rad + out, rad + out, stroke)
        rect.inset(out + inn, out + inn); stroke.strokeWidth = IN_W * dp; canvas.drawRoundRect(rect, max(0f, rad - inn), max(0f, rad - inn), stroke)
        rect.inset(-inn, -inn); stroke.color = colour; stroke.alpha = a(255); stroke.strokeWidth = RING_W * dp; canvas.drawRoundRect(rect, rad, rad, stroke)
        // the pointer's centre dot fades away as the ring opens up into a frame
        if (sh.frame < 0.99f) {
            val d = 1f - sh.frame
            fill.color = Color.BLACK; fill.alpha = a((220 * d).toInt()); canvas.drawCircle(pointerX, pointerY, DOT_EDGE_R * dp, fill)
            fill.color = colour; fill.alpha = a((255 * d).toInt()); canvas.drawCircle(pointerX, pointerY, DOT_R * dp, fill)
        }
        mul = 1f
    }

    override fun onDraw(canvas: Canvas) {
        val hv = hover
        if (fade > 0.01f && hv != null && hoverAlpha > 0.01f) {
            val g = OUT_GAP * dp; val k = hoverAlpha.coerceIn(0f, 1f)
            rect.set(hv.l - g, hv.t - g, hv.r + g, hv.b + g)
            val rad = min(FRAME_R * dp, min(rect.width(), rect.height()) / 2f)
            fill.color = colour; fill.alpha = a((18 * k).toInt()); canvas.drawRoundRect(rect, rad, rad, fill)
            stroke.color = colour; stroke.alpha = a((150 * k).toInt()); stroke.strokeWidth = HOVER_W * dp; canvas.drawRoundRect(rect, rad, rad, stroke)
        }
        val gh = ghost
        if (fade > 0.01f && gh != null && ghostAlpha > 0.01f) outline(canvas, gh, ghostAlpha)
        val sh = shape
        if (fade > 0.01f && sh != null) outline(canvas, sh, 1f)
        val hb = highlight
        if (fade > 0.99f && hb != null && chip.isNotEmpty()) {
            val grow = OUT_GAP * dp; val m = Design.Space.S * dp
            // R164 (Emre: "black on green is a little hard to read"): always the app's dark card with light words and the
            // controller's own button badges; holding a slider is shown by a Pine edge, never by filling the card
            // R225: a 36 pill, words 14, 12 in at the ends, 8 from the lit thing and the screen's edges
            chipPaint.textSize = Design.Type.BODY * sp; chipPaint.typeface = bold
            val pad = Design.Space.M * dp
            val tw = chipBadges.richWidth(chip, chipPaint); val cw = tw + 2 * pad; val ch = HINT_H * dp
            var cx = (hb.cx - cw / 2f).coerceIn(m, (width - cw - m).coerceAtLeast(m))
            var cy = hb.t - grow - m - ch
            if (cy < m) cy = hb.b + grow + m          // no room above: go below
            // R107: never over the note card: try the other side, then beside it
            avoid?.let { a -> if (RectF.intersects(a, RectF(cx, cy, cx + cw, cy + ch))) { val other = if (cy < hb.t) hb.b + grow + m else hb.t - grow - m - ch; cy = if (other >= m && !RectF.intersects(a, RectF(cx, other, cx + cw, other + ch))) other else cy; if (RectF.intersects(a, RectF(cx, cy, cx + cw, cy + ch))) cx = a.right + m } }
            rect.set(cx, cy, cx + cw, cy + ch)
            val ca = chipAlpha.coerceIn(0f, 1f)
            rim(canvas, ch / 2f, ca, if (chipHeld) accent else 0)
            chipPaint.color = Look.TEXT; chipPaint.alpha = (255 * ca).toInt()
            chipBadges.drawRich(canvas, chip, cx + pad, cy + ch / 2f - (chipPaint.ascent() + chipPaint.descent()) / 2f, chipPaint)
            if (ca < 1f) postInvalidateOnAnimation()
        }
        if (dotAlpha > 0.01f && fade > 0.01f) {    // a small dot while steering inside a big lit thing; it fades in and out, never pops
            fill.color = Color.BLACK; fill.alpha = a((220 * dotAlpha).toInt()); canvas.drawCircle(pointerX, pointerY, STEER_DOT_EDGE_R * dp, fill)
            fill.color = colour; fill.alpha = a((255 * dotAlpha).toInt()); canvas.drawCircle(pointerX, pointerY, STEER_DOT_R * dp, fill)
        }
        if (edge != 0 && edgeAlpha > 0.01f) {          // arriving at the top or bottom: a thin line along that edge, gone in a quarter of a second
            val lw = width * 0.32f; val lh = Design.Size.RING_S * dp; val y = if (edge < 0) Design.Space.XS * dp else height - Design.Space.XS * dp - lh
            rect.set(width / 2f - lw / 2f, y, width / 2f + lw / 2f, y + lh)
            fill.color = colour; fill.alpha = (edgeAlpha * 0.55f * 255).toInt(); canvas.drawRoundRect(rect, lh / 2f, lh / 2f, fill)
        }
        if (holdFrom != 0L && !tuneOpen && !quiet) drawHold(canvas)      // R323: the thimble shows its own fill (its lines), never the long-press ring
        if (railAlpha > 0.01f && !tuneOpen) drawRail(canvas)
        if (loadAlpha > 0.01f && !tuneOpen) {           // loading: always visible, even with every bar hidden
            val h = LOAD_H * dp; val end = width * loadLine.coerceIn(0.04f, 1f); rect.set(0f, 0f, end, h)
            // R139 rule for every line along the top: full-strength colour, and a 1 dark edge under it so it reads on white pages too
            fill.color = Look.TOP_EDGE; fill.alpha = (Look.TOP_EDGE ushr 24) * (255 * loadAlpha).toInt() / 255; canvas.drawRect(0f, h, end - h / 2f, h + Design.Size.HAIRLINE * dp, fill)
            fill.color = loadColour; fill.alpha = (255 * loadAlpha).toInt(); canvas.drawRoundRect(rect, h / 2f, h / 2f, fill)
            if (!loadDone && !calm) {                    // a soft light running along the line: the page is still working
                val band = GLOW_W * dp; val x = ((loadMs % 1400L) / 1400f) * (end + band) - band
                val clear = Color.argb(0, Color.red(Look.GLOW), Color.green(Look.GLOW), Color.blue(Look.GLOW))
                glow.shader = android.graphics.LinearGradient(x, 0f, x + band, 0f, intArrayOf(clear, Look.GLOW, clear), null, android.graphics.Shader.TileMode.CLAMP)
                glow.alpha = (255 * loadAlpha).toInt()
                canvas.save(); canvas.clipRect(0f, 0f, end, h); canvas.drawRoundRect(rect, h / 2f, h / 2f, glow); canvas.restore()
                postInvalidateOnAnimation()
            }
        }
        // R225: the old centred label (title over a line) is gone; nothing had shown it since R162, when notes took over
        if (stillLoading.isNotEmpty() && !tuneOpen && !topBusy) drawStillLoading(canvas)
        if (tuneOpen) drawTune(canvas)
    }

    private val chipBadges by lazy { Badges(dp) }
    private val chipPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.LEFT }
    /** R159-C "Press" (Emre's pick, R160): the frame sinks in a little and thickens as you hold, then springs back once with a
     *  Pine flash. R225: the two looks he didn't pick (fill, button ring) are gone from the code. */
    private fun drawHold(canvas: Canvas) {
        val t = android.os.SystemClock.uptimeMillis() - holdFrom
        val wait = 150L; val span = holdMs - wait
        if (t < wait) { postInvalidateOnAnimation(); return }
        val p = ((t - wait) / span.toFloat()).coerceAtMost(1f)
        val ease = 1f - (1f - p) * (1f - p)
        val after = (t - holdMs).coerceAtLeast(0L)                   // once it counts: a short settle, then gone
        if (after > 220L) return
        val out = if (after > 0) 1f - after / 220f else 1f
        val sh = shape
        // the shape the press belongs to: the lit frame, or a pointer-sized circle round the press
        val hr = HOLD_R * dp
        if (sh != null && sh.frame > 0.5f) rect.set(sh.l, sh.t, sh.r, sh.b) else rect.set(holdX - hr, holdY - hr, holdX + hr, holdY + hr)
        val rad = if (sh != null && sh.frame > 0.5f) min(sh.rad, min(rect.width(), rect.height()) / 2f) else hr
        val sink = SINK * dp * (if (after > 0) 1f - after / 220f else ease)
        rect.inset(sink, sink)
        val w = RING_W * dp + Design.Size.RING_S * dp * ease
        stroke.strokeWidth = w + Design.Size.RING_S * dp; stroke.color = Color.BLACK; stroke.alpha = (170 * out).toInt(); canvas.drawRoundRect(rect, rad, rad, stroke)
        stroke.strokeWidth = w; stroke.color = accent; stroke.alpha = (255 * out).toInt(); canvas.drawRoundRect(rect, rad, rad, stroke)
        if (after > 0) { fill.color = accent; fill.alpha = (110 * out).toInt(); canvas.drawRoundRect(rect, rad, rad, fill) }
        postInvalidateOnAnimation()
    }

    /** "Still loading": the logo mid-animation (the thumb sending out its two lines, R84), the words, and the site. Solid, never see-through.
     *  R225: a 48 pill 16 from the top, a 32 mark 16 in, 8 before the words; "Still loading" 16 bold, the site 14. */
    private fun drawStillLoading(canvas: Canvas) {
        val icon = Design.Space.XXL * dp; val gap = Design.Space.S * dp; val pad = Design.Space.L * dp
        val title = "Still loading"; val site = stillLoading
        val w = pad + icon + gap + widthOf(title, Design.Type.TITLE, true) + gap + widthOf(site, Design.Type.BODY) + pad
        val h = Design.Size.CONTROL * dp; val left = (width - w) / 2f; val top = Design.Space.L * dp
        rect.set(left, top, left + w, top + h)
        rim(canvas, h / 2f, 1f)
        // the icon, in the logo's own units: thumb at (256, 254) r 49, lines at r 90 and 138; one loop is 0.96 s
        val k = icon / 330f; val ox = left + pad - 91f * k; val oy = top + (h - icon) / 2f - 72f * k
        canvas.save(); canvas.translate(ox, oy); canvas.scale(k, k)
        val t = (loadMs % 960L).toFloat()
        fun arc(r: Float, a: Float) {
            if (a <= 0.01f) return
            stroke.color = Look.TEXT; stroke.alpha = (255 * a).toInt(); stroke.strokeWidth = 34f; stroke.strokeCap = Paint.Cap.ROUND
            rect.set(256f - r, 254f - r, 256f + r, 254f + r); canvas.drawArc(rect, -138f, 96f, false, stroke)
        }
        val out = if (t > 720f) 1f - (t - 720f) / 240f else 1f
        arc(90f, ((t - 0f) / 120f).coerceIn(0f, 1f) * out)
        arc(138f, ((t - 240f) / 120f).coerceIn(0f, 1f) * out)
        stroke.strokeCap = Paint.Cap.BUTT
        fill.color = Look.PINE; fill.alpha = 255; canvas.drawPath(thumbPath, fill)
        fill.color = Look.TEXT; canvas.drawPath(nailPath, fill)
        canvas.restore()
        val tx = left + pad + icon + gap; val by = baseFor(Design.Type.TITLE, top + h / 2f, true)
        write(canvas, title, tx, by, Design.Type.TITLE, Look.TEXT, Paint.Align.LEFT, true)
        write(canvas, site, tx + widthOf(title, Design.Type.TITLE, true) + gap, by, Design.Type.BODY, Look.MUTED, Paint.Align.LEFT)
        postInvalidateOnAnimation()
    }

    private val thumbPath by lazy {
        val p = android.graphics.Path(); val r = 49f + 6f
        p.addArc(RectF(256f - r, 254f - r, 256f + r, 254f + r), 180f, 180f)
        p.lineTo(256f + r + 6f, 392f); p.lineTo(256f - r - 6f, 392f); p.close(); p
    }
    private val nailPath by lazy {
        android.graphics.Path().apply {
            moveTo(223f, 254f); arcTo(RectF(223f, 221f, 289f, 287f), 180f, 180f, false)
            lineTo(289f, 270f); quadTo(256f, 288f, 223f, 270f); close()
        }
    }

    /** A plain panel on the right: one row per number, a control high, changed with left and right like Inlay's settings.
     *  R225: the lab's panel on the rulebook too: rows like Settings' (corner 8, the app's ring), words 14, notes 12. */
    private fun drawTune(canvas: Canvas) {
        val t = tune ?: return
        val pw = minOf(TUNE_W * dp, width * 0.6f); val left = width - pw
        val pad = Design.Space.L * dp; val head = Design.Size.CONTROL * dp; val inset = Design.Space.S * dp
        fill.color = Look.PANEL; fill.alpha = 255; canvas.drawRect(left, 0f, width.toFloat(), height.toFloat(), fill)      // fully solid: no page text showing through
        fill.color = Design.Veil.EDGE; canvas.drawRect(left, 0f, left + Design.Size.HAIRLINE * dp, height.toFloat(), fill)
        val title = "Tune"
        val tb = baseFor(Design.Type.TITLE, head / 2f, true)
        write(canvas, title, left + pad, tb, Design.Type.TITLE, Look.TEXT, Paint.Align.LEFT, true)
        if (tuneNote.isNotEmpty()) {
            // the note sits to the right of the title and never runs into it: if it is too long, only its first part is shown
            val room = pw - 2f * pad - widthOf(title, Design.Type.TITLE, true) - pad
            val note = if (widthOf(tuneNote, Design.Type.CAPTION) <= room) tuneNote else tuneNote.substringBefore("  ·  ")
            if (widthOf(note, Design.Type.CAPTION) <= room) write(canvas, note, width - pad, tb, Design.Type.CAPTION, Look.MUTED, Paint.Align.RIGHT)
        }
        val foot = 3 * Design.Space.XL * dp                // room for two lines about the row, and one about the buttons
        val rowH = minOf(Design.Size.CONTROL * dp, (height - head - foot) / t.rows.size)
        var y = head
        val ring = Look.RING * dp; val corner = Design.Corner.S * dp
        for (i in t.rows.indices) {
            val row = t.rows[i]; val sel = i == tuneRow
            rect.set(left + inset, y + Design.Size.RING_S * dp, width - inset, y + rowH - Design.Size.RING_S * dp)
            if (sel) {
                // R111: the chosen row looks like the chosen thing everywhere else in Thimble: the ring on the lit fill
                fill.color = Look.LIT; fill.alpha = 255; canvas.drawRoundRect(rect, corner, corner, fill)
                rect.inset(ring / 2f, ring / 2f); stroke.color = accent; stroke.alpha = 255; stroke.strokeWidth = ring; canvas.drawRoundRect(rect, corner - ring / 2f, corner - ring / 2f, stroke)
            }
            val midY = y + rowH / 2f
            val base = baseFor(Design.Type.BODY, midY)
            val inner = left + inset + Design.Space.M * dp
            write(canvas, row.label, inner, base, Design.Type.BODY, Look.TEXT, Paint.Align.LEFT)
            val v = t.value(i); val value = row.text(v)
            val right = width - inset - Design.Space.M * dp
            val textRight = if (sel) right - Design.Space.L * dp else right
            val tw = widthOf(value, Design.Type.BODY, sel)
            write(canvas, value, textRight, baseFor(Design.Type.BODY, midY, sel), Design.Type.BODY, if (sel) Look.TEXT else Look.MUTED, Paint.Align.RIGHT, sel)
            var leftEdge = textRight - tw
            if (row.key == "colour") {          // show the colour itself next to its name: a 12 dot, 8 before the name
                fill.color = Tune.COLOURS[v]; fill.alpha = 255
                canvas.drawCircle(leftEdge - (Design.Space.S + Design.Space.M / 2f) * dp, midY, Design.Space.M * dp / 2f, fill)
                leftEdge -= (2 * Design.Space.S + Design.Space.M) * dp
            }
            if (sel) {                          // small arrows show which way there is more to choose
                fill.color = Color.WHITE
                if (v < row.count - 1) { fill.alpha = 255; arrow(canvas, right - Design.Space.XS * dp, midY, 1f) }
                if (v > 0) { fill.alpha = 255; arrow(canvas, leftEdge - Design.Space.M * dp, midY, -1f) }
            }
            y += rowH
        }
        // what the chosen row does, in plain words
        val line = Design.Type.lineHeight(Design.Type.CAPTION) * dp
        val about = wrap(t.rows[tuneRow.coerceIn(0, t.rows.size - 1)].hint, Design.Type.CAPTION, pw - 2f * pad, 2)
        val last = height - Design.Space.M * dp
        for (i in about.indices) write(canvas, about[i], left + pad, last - line - Design.Space.S * dp - (about.size - 1 - i) * line, Design.Type.CAPTION, Look.TEXT, Paint.Align.LEFT)
        write(canvas, "Up, Down choose  ·  Left, Right change  ·  View closes", left + pad, last, Design.Type.CAPTION, Look.MUTED, Paint.Align.LEFT)
    }

    private val tri = android.graphics.Path()
    private fun arrow(canvas: Canvas, cx: Float, cy: Float, dir: Float) {
        val w = SettingsPage.ARROW_H * dp; val h = SettingsPage.ARROW_H * dp
        tri.reset(); tri.moveTo(cx + dir * w, cy); tri.lineTo(cx - dir * w * 0.6f, cy - h); tri.lineTo(cx - dir * w * 0.6f, cy + h); tri.close()
        canvas.drawPath(tri, fill)
    }
}
