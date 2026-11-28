package io.github.dakingeman.browserlab

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.view.View
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.sin

/** Thimble's colours and shapes for the menu (round 83 design, brand kit round 82). */
object Look {
    /** R219: the page colour under everything (Settings, the start page, the menu's backdrop). */
    /** R279 (I4, tester: an OLED mode "like Inlay has"): Pure black. Thimble's grounds go true black; cards and raised parts
     *  keep the same measured step over the ground as in the usual look (1.24 : 1 and 1.46 : 1), so nothing melts into it, and
     *  every word keeps at least its usual contrast. Pine stays the accent. Set once at start (changing it restarts the screen). */
    @JvmStatic var black = false
    val BASE get() = if (black) 0xFF000000.toInt() else 0xFF16171B.toInt()
    val PANEL get() = if (black) 0xFF000000.toInt() else 0xFF1E2024.toInt()
    val SURFACE get() = if (black) 0xFF1C1D20.toInt() else 0xFF272A2F.toInt()
    val RAISED get() = if (black) 0xFF292A2D.toInt() else 0xFF32353C.toInt()
    const val TEXT = 0xFFEFF0F2.toInt()
    const val MUTED = 0xFFAAAEB6.toInt()
    /** Dark ink, for words on a Pine fill. */
    const val INK = 0xFF111216.toInt()
    const val PINE = 0xFF1F9E86.toInt()
    /** R215: the tile behind the ghost of a private start page (Dusk, deep). */
    const val DUSK_TILE = 0xFF2E2A40.toInt()
    /** Pine lifted for small words, so they pass 4.5 : 1 on every menu surface (Pine itself is 4.3 : 1 on a card). */
    const val PINE_TEXT = 0xFF3DB89F.toInt()
    /** R160: "worth a look" (the find highlight's amber; 9.6 : 1 on a panel) and "danger" (11 % lighter than the B badge red; 5.6 : 1 on a panel). */
    const val WARN = 0xFFE8B85A.toInt()
    const val DANGER = 0xFFEF8577.toInt()
    /** The same two at about 12 % over a card, for the check's own box. */
    const val WARN_BOX = 0xFF3A3427.toInt()
    const val DANGER_BOX = 0xFF3D2A2A.toInt()
    /** R128: private tabs. Dusk takes Pine's place there (4.6 : 1 on a panel, Pine is 4.9 : 1); its lifted cut is for small words. */
    const val DUSK = 0xFF8B78E6.toInt()
    const val DUSK_TEXT = 0xFFB3A6F5.toInt()
    /** Dusk at about 13 % over the surface: a lit private thing's fill. */
    const val DUSK_LIT = 0xFF2B2740.toInt()
    /** R225: Danger at a third over the surface, the fill of a hold that removes something: white words stay 6.8 : 1 on it. */
    const val DANGER_FILL = 0xFF694847.toInt()
    /** R226: the dim behind quick search (ink at 72 %), a filter with nothing in it, the quiet edge of a tab card at rest
     *  (white at 28 %), the ground under a tab's picture (and a private one's), the stack behind a folder of pages. */
    const val SCRIM = 0xB8111216.toInt()
    const val FAINT = 0xFF7E828A.toInt()
    /** On black the card's edge is white at 30 % (2.5 : 1 against the ground, as the usual 28 % is on the usual ground). */
    val CARD_EDGE get() = if (black) 0x4DFFFFFF else 0x47FFFFFF
    val PIC_GROUND get() = if (black) 0xFF101114.toInt() else 0xFF1F2125.toInt()
    const val DUSK_GROUND = 0xFF1B1924.toInt()
    const val DUSK_REST = 0xFF24212F.toInt()
    const val DUSK_CARRIED = 0xFF3A3360.toInt()
    /** Dusk and Pine at 60 %: the edge of a private thing at rest, and of a picked row. */
    const val DUSK_EDGE = 0x998B78E6.toInt()
    const val PINE_EDGE = 0x991F9E86.toInt()
    const val STACK_BACK = 0xFF555A64.toInt()
    const val STACK_MID = 0xFF858B96.toInt()
    /** R226: the faint light over the start page's loading outline (white at 6 %). */
    const val SHINE = 0x10FFFFFF
    /** R225: the scroll bar at rest on a page: a light grey that reads on light and dark pages alike. */
    const val RAIL = 0xFFB9BDC5.toInt()
    /** R225: the soft light that runs along the loading line (white at 55 %). */
    const val GLOW = 0x8CFFFFFF.toInt()
    /** R139: the dark edge under every line along the top of the screen (black at 40 %). */
    const val TOP_EDGE = 0x66000000
    /** A line along the top: [colour] 3 dp, the dark edge 1 dp under it. */
    fun topLine(dp: Float, colour: Int) = android.graphics.drawable.LayerDrawable(arrayOf(
        android.graphics.drawable.ColorDrawable(TOP_EDGE), android.graphics.drawable.ColorDrawable(colour))).apply { setLayerInsetBottom(1, (Design.Size.HAIRLINE * dp).toInt()) }
    /** R192 (Emre: the highlight "feels a little bit floaty… needs to be visible and very easy to track, not flimsy"): the old
     *  highlight no longer fades out behind the new one (two things lit at once read as drifting); it is simply where you are. */
    const val FADE = 0
    /** R192: the ring around the chosen thing, in dp. Was 2. */
    const val RING = 3f
    /** R226: the menu panel's top corners: 20, kept from R216 (it sits on the screen's foot, nothing nests in its corner). */
    const val MENU_CORNER = 20f
    /** R192: only the ring, drawn over a card's contents (its picture), so the whole ring is always in sight. [w] in dp. */
    fun ringOver(dp: Float, radius: Float, w: Float, colour: Int): StateListDrawable = StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_focused), GradientDrawable().apply { setColor(0); cornerRadius = radius * dp; setStroke(Math.round(w * dp), colour) })
        addState(intArrayOf(), android.graphics.drawable.ColorDrawable(0))
    }
    /** Pine at 13 % over the surface: the lit thing's fill. */
    const val LIT = 0xFF253A39.toInt()
    /** Pine at 22 % over the surface: a ticked row while picking several (R110). A touch stronger than [LIT], so "ticked" and "where I am" never look alike. */
    const val PICKED = 0xFF254442.toInt()
    /** R151: Pine at 40 %: a card that is picked up and being carried (Move). Clearly stronger than "chosen" ([LIT]). */
    const val LIFTED = 0xFF245852.toInt()

    /** A row in a list (History, R110): no fill at rest, so the words carry the page; the Pine ring is "where I am", the Pine tint is "ticked". */
    fun row(dp: Float, radius: Float = 12f): StateListDrawable {
        fun b(fill: Int, line: Int) = GradientDrawable().apply { setColor(fill); cornerRadius = radius * dp; if (line != 0) setStroke((RING * dp).toInt(), line) }
        return StateListDrawable().apply {
            setExitFadeDuration(FADE)
            addState(intArrayOf(android.R.attr.state_focused, android.R.attr.state_activated), b(PICKED, PINE))
            addState(intArrayOf(android.R.attr.state_focused), b(LIT, PINE))
            addState(intArrayOf(android.R.attr.state_pressed), b(RAISED, 0))
            addState(intArrayOf(android.R.attr.state_activated), b(PICKED, 0))
            addState(intArrayOf(), b(0, 0))
        }
    }

    /** R134: a private tab's box. At rest a faint Dusk edge, so private tabs read as private before you reach them; chosen, the Dusk ring. */
    fun duskBox(dp: Float, radius: Float = Design.Corner.M, rest: Int = DUSK_REST, edge: Boolean = true): StateListDrawable {
        fun b(fill: Int, line: Int, w: Float) = GradientDrawable().apply { setColor(fill); cornerRadius = radius * dp; if (w > 0f) setStroke((w * dp).toInt(), line) }
        return StateListDrawable().apply {
            setExitFadeDuration(FADE)
            addState(intArrayOf(android.R.attr.state_focused, android.R.attr.state_activated), b(DUSK_CARRIED, DUSK, RING + 1f))
            addState(intArrayOf(android.R.attr.state_focused), b(DUSK_LIT, DUSK, RING))
            addState(intArrayOf(android.R.attr.state_pressed), b(RAISED, DUSK, Design.Size.RING_S))
            addState(intArrayOf(android.R.attr.state_activated), b(DUSK_LIT, DUSK_EDGE, Design.Size.EDGE))
            addState(intArrayOf(), b(rest, DUSK_EDGE, if (edge) Design.Size.EDGE else 0f))
        }
    }

    /** A box that shows plainly when it is the chosen one: a Pine ring and a faint Pine fill. Same look for touch and controller. */
    fun box(dp: Float, radius: Float = Design.Corner.M, rest: Int = SURFACE, restLine: Int = 0): StateListDrawable {
        fun b(fill: Int, line: Int, w: Float = Design.Size.RING_S) = GradientDrawable().apply { setColor(fill); cornerRadius = radius * dp; if (line != 0) setStroke((w * dp).toInt(), line) }
        return StateListDrawable().apply {
            setExitFadeDuration(FADE)
            // R151: activated = the card a menu belongs to (quiet Pine tint, faint edge); chosen and activated = picked up, being carried
            addState(intArrayOf(android.R.attr.state_focused, android.R.attr.state_activated), GradientDrawable().apply { setColor(LIFTED); cornerRadius = radius * dp; setStroke(((RING + 1f) * dp).toInt(), PINE) })
            addState(intArrayOf(android.R.attr.state_focused), b(LIT, PINE, RING))
            addState(intArrayOf(android.R.attr.state_pressed), b(RAISED, PINE))
            addState(intArrayOf(android.R.attr.state_activated), GradientDrawable().apply { setColor(PICKED); cornerRadius = radius * dp; setStroke((Design.Size.EDGE * dp).toInt(), PINE_EDGE) })
            addState(intArrayOf(), b(rest, restLine))
        }
    }

    /** The menu's own panel: solid, rounded at the top, with a light edge so it reads on any page. */
    fun panel(dp: Float) = GradientDrawable().apply {
        setColor(PANEL); val r = MENU_CORNER * dp
        cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
        setStroke((Design.Size.EDGE * dp).toInt(), Design.Veil.RIM)
    }
}

/** Small line icons drawn in code, so they stay sharp at any size. The thimble is the brand kit's small icon, nail cut out. */
class Glyph(context: Context, private val kind: Int) : View(context) {
    var color = Look.TEXT
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val f = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(c: Canvas) {
        // inside its padding, so a big touch target can carry a small mark (the close mark on a tab card)
        val iw = width - paddingLeft - paddingRight; val ih = height - paddingTop - paddingBottom
        val s = minOf(iw, ih).toFloat()
        c.save(); c.translate(paddingLeft + (iw - s) / 2f, paddingTop + (ih - s) / 2f)
        p.color = color; f.color = color
        if (kind == THIMBLE) { c.scale(s / 384f, s / 384f); c.translate(-64f, -64f); c.drawPath(thimble, f); c.restore(); return }
        if (kind == BUG) {      // R295: the thimble's thumb as a bug, for the crash note
            c.scale(s / Logo.BUG_SIDE, s / Logo.BUG_SIDE); c.translate(-Logo.BUG_X, -Logo.BUG_Y)
            c.drawPath(Logo.bugBody, f); p.strokeWidth = Logo.BUG_LINE; c.drawPath(Logo.bugLines, p); c.restore(); return }
        c.scale(s / 24f, s / 24f)
        // the close mark on a card stays a little quieter than the rest: the card is the main thing
        p.strokeWidth = if (kind == CLOSE) 1.75f else 2.25f
        lucide[kind]?.let { c.drawPath(it, p) }
        c.restore()
    }

    companion object {
        const val THIMBLE = 0; const val RELOAD = 1; const val SHARE = 2; const val PLUS = 3; const val MOON = 4; const val DOWN = 5; const val GEAR = 6; const val LOCK = 7; const val CLOSE = 8; const val SLIDERS = 9; const val HISTORY = 10; const val PRIVATE = 11; const val CHECK = 12; const val CHEVRON = 13; const val SHIELD = 14; const val COOKIE = 15; const val BACK = 16; const val MARK = 17; const val GLOBE = 18; const val PUZZLE = 19; const val GAMEPAD = 20; const val EYE = 21; const val INFO = 22
        // R147: the kinds of file on the Downloads page (Lucide package, film, image, music, file-text, archive)
        const val APP = 23; const val FILM = 24; const val IMAGE = 25; const val MUSIC = 26; const val FILE = 27; const val ARCHIVE = 28; const val LISTX = 29; const val TRASH = 30; const val MOVE = 31; const val COPY = 32; const val LINK = 33
        // R151: hold-A menus (Lucide clipboard, square-plus, layers, list-checks)
        const val PASTE = 34; const val NEWTAB = 35; const val BEHIND = 36; const val PICK = 37
        // R156: find on page and screenshots (Lucide search, camera)
        const val SEARCH = 38; const val CAMERA = 39
        // R172: translate pages (Lucide languages)
        const val TRANSLATE = 40
        const val PIPETTE = 41      // R176: Fix a part (Lucide "pipette")
        const val SCISSORS = 42     // R179: Snip (Lucide "scissors")
        const val BACKUP = 43       // R222: Backup (Lucide "archive-restore")
        const val BOOK = 44         // R231: reader view (Lucide "book-open")
        const val PIN = 45          // R234: Keep this tab (Lucide "pin")
        const val ZAP = 46          // R272: the welcome card's Quick start (Lucide "zap")
        const val GRAD = 47         // R272: the welcome card's Full tour (Lucide "graduation-cap")
        const val BUG = 48          // R295: the crash note's bug, made from the thimble's thumb (Logo.bugBody)
        const val VOLUME = 49       // R303: Settings › Sound and vibration (Lucide "volume-2")
        const val OUT = 50          // R330: Settings › About, a link that opens on GitHub (Lucide "external-link")

        /** R102-C: Lucide icons (lucide.dev, ISC licence), 24-unit grid, drawn at line 2.25 with round ends like the logo. */
        private val lucide: Map<Int, android.graphics.Path> by lazy { (mapOf(
            RELOAD to "M21 12a9 9 0 1 1-9-9c2.52 0 4.93 1 6.74 2.74L21 8|M21 3v5h-5",
            SHARE to "M15.0 5.0a3.0 3.0 0 1 0 6.0 0a3.0 3.0 0 1 0 -6.0 0|M3.0 12.0a3.0 3.0 0 1 0 6.0 0a3.0 3.0 0 1 0 -6.0 0|M15.0 19.0a3.0 3.0 0 1 0 6.0 0a3.0 3.0 0 1 0 -6.0 0|M8.59 13.51L15.42 17.49|M15.41 6.51L8.59 10.49",
            PLUS to "M5 12h14|M12 5v14",
            MOON to "M12 3a6 6 0 0 0 9 9 9 9 0 1 1-9-9Z",
            DOWN to "M12 17V3|m6 11 6 6 6-6|M19 21H5",
            GEAR to "M12.22 2h-.44a2 2 0 0 0-2 2v.18a2 2 0 0 1-1 1.73l-.43.25a2 2 0 0 1-2 0l-.15-.08a2 2 0 0 0-2.73.73l-.22.38a2 2 0 0 0 .73 2.73l.15.1a2 2 0 0 1 1 1.72v.51a2 2 0 0 1-1 1.74l-.15.09a2 2 0 0 0-.73 2.73l.22.38a2 2 0 0 0 2.73.73l.15-.08a2 2 0 0 1 2 0l.43.25a2 2 0 0 1 1 1.73V20a2 2 0 0 0 2 2h.44a2 2 0 0 0 2-2v-.18a2 2 0 0 1 1-1.73l.43-.25a2 2 0 0 1 2 0l.15.08a2 2 0 0 0 2.73-.73l.22-.39a2 2 0 0 0-.73-2.73l-.15-.08a2 2 0 0 1-1-1.74v-.5a2 2 0 0 1 1-1.74l.15-.09a2 2 0 0 0 .73-2.73l-.22-.38a2 2 0 0 0-2.73-.73l-.15.08a2 2 0 0 1-2 0l-.43-.25a2 2 0 0 1-1-1.73V4a2 2 0 0 0-2-2z|M9.0 12.0a3.0 3.0 0 1 0 6.0 0a3.0 3.0 0 1 0 -6.0 0",
            LOCK to "M5.0 11.0h14.0a2.0 2.0 0 0 1 2.0 2.0v7.0a2.0 2.0 0 0 1 -2.0 2.0h-14.0a2.0 2.0 0 0 1 -2.0 -2.0v-7.0a2.0 2.0 0 0 1 2.0 -2.0z|M7 11V7a5 5 0 0 1 10 0v4",
            CLOSE to "M18 6 6 18|m6 6 12 12",
            PRIVATE to "M10.733 5.076a10.744 10.744 0 0 1 11.205 6.575 1 1 0 0 1 0 .696 10.747 10.747 0 0 1-1.444 2.49|M14.084 14.158a3 3 0 0 1-4.242-4.242|M17.479 17.499a10.75 10.75 0 0 1-15.417-5.151 1 1 0 0 1 0-.696 10.75 10.75 0 0 1 4.446-5.143|m2 2 20 20",
            CHECK to "M20 6 9 17l-5-5",
            CHEVRON to "m9 18 6-6-6-6",
            SHIELD to "M20 13c0 5-3.5 7.5-7.66 8.95a1 1 0 0 1-.67-.01C7.5 20.5 4 18 4 13V6a1 1 0 0 1 1-1c2 0 4.5-1.2 6.24-2.72a1.17 1.17 0 0 1 1.52 0C14.51 3.81 17 5 19 5a1 1 0 0 1 1 1z",
            GLOBE to "M12 2a10 10 0 1 0 0 20a10 10 0 1 0 0-20|M12 2a14.5 14.5 0 0 0 0 20 14.5 14.5 0 0 0 0-20|M2 12h20",
            PUZZLE to "M15.39 4.39a1 1 0 0 0 1.68-.474 2.5 2.5 0 1 1 3.014 3.015 1 1 0 0 0-.474 1.68l1.683 1.682a2.414 2.414 0 0 1 0 3.414L19.61 15.39a1 1 0 0 1-1.68-.474 2.5 2.5 0 1 0-3.014 3.015 1 1 0 0 1 .474 1.68l-1.683 1.682a2.414 2.414 0 0 1-3.414 0L8.61 19.61a1 1 0 0 0-1.68.474 2.5 2.5 0 1 1-3.014-3.015 1 1 0 0 0 .474-1.68l-1.683-1.682a2.414 2.414 0 0 1 0-3.414L4.39 8.61a1 1 0 0 1 1.68.474 2.5 2.5 0 1 0 3.014-3.015 1 1 0 0 1-.474-1.68l1.683-1.682a2.414 2.414 0 0 1 3.414 0z",
            GAMEPAD to "M6 11h4|M8 9v4|M15 12h.01|M18 10h.01|M17.32 5H6.68a4 4 0 0 0-3.978 3.59c-.006.052-.01.101-.017.152C2.604 9.416 2 14.456 2 16a3 3 0 0 0 3 3c1 0 1.5-.5 2-1l1.414-1.414A2 2 0 0 1 9.828 16h4.344a2 2 0 0 1 1.414.586L17 18c.5.5 1 1 2 1a3 3 0 0 0 3-3c0-1.545-.604-6.584-.685-7.258-.007-.05-.011-.1-.017-.151A4 4 0 0 0 17.32 5z",
            EYE to "M2.062 12.348a1 1 0 0 1 0-.696 10.75 10.75 0 0 1 19.876 0 1 1 0 0 1 0 .696 10.75 10.75 0 0 1-19.876 0|M12 9a3 3 0 1 0 0 6a3 3 0 1 0 0-6",
            INFO to "M12 2a10 10 0 1 0 0 20a10 10 0 1 0 0-20|M12 16v-4|M12 8h.01",
            MARK to "m19 21-7-4-7 4V5a2 2 0 0 1 2-2h10a2 2 0 0 1 2 2v16z",
            COOKIE to "M12 2a10 10 0 1 0 10 10 4 4 0 0 1-5-5 4 4 0 0 1-5-5|M8.5 8.5v.01|M16 15.5v.01|M12 12v.01|M11 17v.01|M7 14v.01",
            BACK to "m12 19-7-7 7-7|M19 12H5",
            HISTORY to "M3 12a9 9 0 1 0 9-9 9.75 9.75 0 0 0-6.74 2.74L3 8|M3 3v5h5|M12 7v5l4 2",
            APP to "M11 21.73a2 2 0 0 0 2 0l7-4A2 2 0 0 0 21 16V8a2 2 0 0 0-1-1.73l-7-4a2 2 0 0 0-2 0l-7 4A2 2 0 0 0 3 8v8a2 2 0 0 0 1 1.73z|M12 22V12|M3.3 7l7.703 4.734a2 2 0 0 0 1.994 0L20.7 7|M7.5 4.27l9 5.15",
            FILM to "M5 3h14a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2z|M7 3v18|M3 7.5h4|M3 12h18|M3 16.5h4|M17 3v18|M17 7.5h4|M17 16.5h4",
            IMAGE to "M5 3h14a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2z|M9 7a2 2 0 1 0 0 4a2 2 0 1 0 0-4|M21 15l-3.086-3.086a2 2 0 0 0-2.828 0L6 21",
            MUSIC to "M9 18V5l12-2v13|M6 15a3 3 0 1 0 0 6a3 3 0 1 0 0-6|M18 13a3 3 0 1 0 0 6a3 3 0 1 0 0-6",
            FILE to "M15 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7Z|M14 2v4a2 2 0 0 0 2 2h4|M10 9H8|M16 13H8|M16 17H8",
            ARCHIVE to "M3 3h18a1 1 0 0 1 1 1v3a1 1 0 0 1-1 1H3a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1z|M4 8v11a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8|M10 12h4",
            LISTX to "M11 12H3|M16 6H3|M16 18H3|M19 10l-4 4|M15 10l4 4",
            TRASH to "M3 6h18|M19 6v14c0 1-1 2-2 2H7c-1 0-2-1-2-2V6|M8 6V4c0-1 1-2 2-2h4c1 0 2 1 2 2v2|M10 11v6|M14 11v6",
            MOVE to "M8 3L4 7l4 4|M4 7h16|M16 21l4-4-4-4|M20 17H4",
            COPY to "M10 8h10a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H10a2 2 0 0 1-2-2V10a2 2 0 0 1 2-2z|M4 16c-1.1 0-2-.9-2-2V4c0-1.1.9-2 2-2h10c1.1 0 2 .9 2 2",
            PASTE to "M9 2h6a1 1 0 0 1 1 1v2a1 1 0 0 1-1 1H9a1 1 0 0 1-1-1V3a1 1 0 0 1 1-1z|M16 4h2a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2h2",
            NEWTAB to "M5 3h14a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2z|M8 12h8|M12 8v8",
            BEHIND to "M12.83 2.18a2 2 0 0 0-1.66 0L2.6 6.08a1 1 0 0 0 0 1.83l8.58 3.91a2 2 0 0 0 1.66 0l8.58-3.9a1 1 0 0 0 0-1.83Z|M22 17.65l-9.17 4.16a2 2 0 0 1-1.66 0L2 17.65|M22 12.65l-9.17 4.16a2 2 0 0 1-1.66 0L2 12.65",
            PICK to "M3 17l2 2 4-4|M3 7l2 2 4-4|M13 6h8|M13 12h8|M13 18h8",
            TRANSLATE to "m5 8 6 6|m4 14 6-6 2-3|M2 5h12|M7 2h1|m22 22-5-10-5 10|M14 18h6",
            PIPETTE to "m12 9-8.414 8.414A2 2 0 0 0 3 18.828v1.344a2 2 0 0 1-.586 1.414A2 2 0 0 1 3.828 21h1.344a2 2 0 0 0 1.414-.586L15 12|m18 9 .4.4a1 1 0 1 1-3 3l-3.8-3.8a1 1 0 1 1 3-3l.4.4 3.4-3.4a1 1 0 1 1 3 3z|m2 22 .414-.414",
            BACKUP to "M3 3h18a1 1 0 0 1 1 1v3a1 1 0 0 1-1 1H3a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1z|M4 8v11a2 2 0 0 0 2 2h2|M20 8v11a2 2 0 0 1-2 2h-2|M9 15l3-3 3 3|M12 12v9",
            OUT to "M15 3h6v6|M10 14 21 3|M18 13v6a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h6",
            VOLUME to "M11 4.702a.705.705 0 0 0-1.203-.498L6.413 7.587A1.4 1.4 0 0 1 5.416 8H3a1 1 0 0 0-1 1v6a1 1 0 0 0 1 1h2.416a1.4 1.4 0 0 1 .997.413l3.383 3.384A.705.705 0 0 0 11 19.298z|M16 9a5 5 0 0 1 0 6|M19.364 18.364a9 9 0 0 0 0-12.728",
            BOOK to "M12 7v14|M3 18a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1h5a4 4 0 0 1 4 4 4 4 0 0 1 4-4h5a1 1 0 0 1 1 1v13a1 1 0 0 1-1 1h-6a3 3 0 0 0-3 3 3 3 0 0 0-3-3z",
            ZAP to "M4 14a1 1 0 0 1-.78-1.63l9.9-10.2a.5.5 0 0 1 .86.46l-1.92 6.02A1 1 0 0 0 13 10h7a1 1 0 0 1 .78 1.63l-9.9 10.2a.5.5 0 0 1-.86-.46l1.92-6.02A1 1 0 0 0 11 14z",
            GRAD to "M21.42 10.922a1 1 0 0 0-.019-1.838L12.83 5.18a2 2 0 0 0-1.66 0L2.6 9.08a1 1 0 0 0 0 1.832l8.57 3.908a2 2 0 0 0 1.66 0z|M22 10v6|M6 12.5V16a6 3 0 0 0 12 0v-3.5",
            PIN to "M12 17v5|M9 10.76a2 2 0 0 1-1.11 1.79l-1.78.9A2 2 0 0 0 5 15.24V16a1 1 0 0 0 1 1h12a1 1 0 0 0 1-1v-.76a2 2 0 0 0-1.11-1.79l-1.78-.9A2 2 0 0 1 15 10.76V7a1 1 0 0 1 1-1 2 2 0 0 0 0-4H8a2 2 0 0 0 0 4 1 1 0 0 1 1 1z",
            SCISSORS to "M6 3a3 3 0 1 0 0 6a3 3 0 1 0 0-6|M6 15a3 3 0 1 0 0 6a3 3 0 1 0 0-6|M20 4 8.12 15.88|M14.47 14.48 20 20|M8.12 8.12 12 12",
            SEARCH to "M19 11a8 8 0 1 1-16 0a8 8 0 1 1 16 0|M21 21l-4.3-4.3",
            CAMERA to "M14.5 4h-5L7 7H4a2 2 0 0 0-2 2v9a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2V9a2 2 0 0 0-2-2h-3l-2.5-3z|M15 13a3 3 0 1 1-6 0a3 3 0 1 1 6 0",
            LINK to "M10 13a5 5 0 0 0 7.54.54l3-3a5 5 0 0 0-7.07-7.07l-1.72 1.71|M14 11a5 5 0 0 0-7.54-.54l-3 3a5 5 0 0 0 7.07 7.07l1.71-1.71",
            SLIDERS to "M21 4L14 4|M10 4L3 4|M21 12L12 12|M8 12L3 12|M21 20L16 20|M12 20L3 20|M14 2L14 6|M8 10L8 14|M16 18L16 22"
        ) + GroupIcons.PATHS).mapValues { SvgPath.parse(it.value) } }

        /** The small icon from the brand kit (version 2: one line, the thumb coming out below it, the nail cut out), in the logo's 512 units. */
        val thimble: Path get() = Logo.small
    }
}

/** A tick box for picking several (R110): empty ring, Pine with a tick, or Pine with a dash when only some of a folder is ticked. */
class CheckMark(context: Context) : View(context) {
    private val dp = resources.displayMetrics.density
    var state = 0
        set(v) { if (field != v) { field = v; invalidate() } }
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val r = RectF(); private val path = Path()
    override fun onDraw(c: Canvas) {
        val s = minOf(width, height).toFloat(); val x = (width - s) / 2f; val y = (height - s) / 2f; val rad = s * 0.3f
        if (state == 0) {
            val k = Design.Size.HAIRLINE * dp; r.set(x + k, y + k, x + s - k, y + s - k)
            p.style = Paint.Style.STROKE; p.strokeWidth = Design.Size.EDGE * dp; p.color = Look.MUTED; c.drawRoundRect(r, rad, rad, p)
            return
        }
        r.set(x, y, x + s, y + s); p.style = Paint.Style.FILL; p.color = Look.PINE; c.drawRoundRect(r, rad, rad, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = s * 0.125f; p.color = Look.INK
        val u = s / 24f; path.reset()
        if (state == 1) { path.moveTo(x + 18.5f * u, y + 7.5f * u); path.lineTo(x + 10f * u, y + 16.5f * u); path.lineTo(x + 5.5f * u, y + 12f * u) }
        else { path.moveTo(x + 7f * u, y + 12f * u); path.lineTo(x + 17f * u, y + 12f * u) }
        c.drawPath(path, p)
    }
}

/** Two cards peeking out behind a site's icon: this row holds several pages (R110). Drawn behind an icon that sits bottom-left. */
class StackBack(context: Context) : View(context) {
    private val dp = resources.displayMetrics.density
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val r = RectF()
    override fun onDraw(c: Canvas) {
        val s = Design.Size.ICON * dp; val rad = s * 0.24f; val step = Look.RING * dp
        p.style = Paint.Style.FILL
        p.color = Look.STACK_BACK; r.set(2f * step, height - s - 2f * step, 2f * step + s, height - 2f * step); c.drawRoundRect(r, rad, rad, p)
        p.color = Look.STACK_MID; r.set(step, height - s - step, step + s, height - step); c.drawRoundRect(r, rad, rad, p)
    }
}
