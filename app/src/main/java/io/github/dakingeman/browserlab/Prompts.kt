package io.github.dakingeman.browserlab

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View

/**
 * R115/R116: button prompts, drawn with Inlay's own button badges ([Badges]) and its wide handheld picture.
 *  - The strip along the bottom shows only the few buttons that do something where you are. A button you have used a
 *    few times in a place drops out of the strip there; "Hold for every button" always stays.
 *  - Hold ☰ (or tap it) for every button in this place, with the handheld picture lighting the ones that do something.
 */
object Prompts {
    /** [badges]: Inlay badge keys (A B X Y LB RB LT RT LS RS START SELECT DPAD); none means [label] stands alone.
     *  [codes]: the presses that count as using it. [lit]: the parts of the handheld picture it lights. */
    class Item(val badges: List<String>, val label: String, val hold: Boolean = false, val codes: IntArray = intArrayOf(), val lit: Set<String> = emptySet(), val sub: String = "", val short: String = "") {
        val id get() = badges.joinToString(" ").ifEmpty { label }
    }
    class Place(val strip: List<Item>, val moving: List<Item>, val doing: List<Item>, val title: String)

    private const val A = KeyEvent.KEYCODE_BUTTON_A; private const val B = KeyEvent.KEYCODE_BUTTON_B
    private const val X = KeyEvent.KEYCODE_BUTTON_X; private const val Y = KeyEvent.KEYCODE_BUTTON_Y
    private const val L1 = KeyEvent.KEYCODE_BUTTON_L1; private const val R1 = KeyEvent.KEYCODE_BUTTON_R1
    private const val L2 = KeyEvent.KEYCODE_BUTTON_L2; private const val R2 = KeyEvent.KEYCODE_BUTTON_R2
    private val DPAD = setOf("Dup", "Ddown", "Dleft", "Dright")
    private fun b(vararg k: String) = k.toList()
    private fun i(badges: List<String>, label: String, vararg codes: Int) = Item(badges, label, false, codes, lit(badges))
    private fun h(badges: List<String>, label: String, vararg codes: Int) = Item(badges, label, true, codes, lit(badges))
    private fun lit(badges: List<String>) = badges.flatMap { if (it == "DPAD") DPAD else listOf(it) }.toSet()

    /** A row of the every-button panel: what it does, and a quieter second line (the hold, or how to press it). */
    /** [short]: R271, a shorter second line for narrow screens (4:3), used only when [sub] would be cut */
    private fun m(badges: List<String>, label: String, sub: String = "", short: String = "") = Item(badges, label, false, intArrayOf(), lit(badges), sub, short)
    private const val CLICK = "Click the stick"

    /** R191 (R187-6): the seven rules every place follows, as the other side of the button sheet. */
    /** R223: a Settings button row: the strip says what A does there ("Save", "Choose", "Restore"). */
    fun act(verb: String, groups: Boolean): String {
        val key = "settings-act-$verb" + if (groups) "-g" else ""
        if (key !in places) places[key] = Place(
            listOfNotNull(i(b("DPAD"), "Move"), i(b("A"), verb, A), if (groups) i(b("LT", "RT"), "Groups", L2, R2) else null, i(b("B"), if (groups) "Sections" else "Back", B)),
            listOf(m(b("DPAD"), "Move", "Up and down"), m(b("LT", "RT"), "Previous or next group", "In this section"), m(b("LB", "RB"), "Next section", "From anywhere")),
            listOf(m(b("A"), verb), m(b("B"), "Back to the sections"), m(b("Y"), "Close Settings")),
            "In Settings")
        return key
    }

    val rules = Place(listOf(),
        listOf(m(b("A"), "Does it", "Hold for more"), m(b("B"), "One step back"), m(b("X"), "The second action", "Hold to remove or close"), m(b("Y"), "The menu", "Or closes everything at once")),
        listOf(m(b("SELECT"), "Answers a note, or undoes"), m(b("LB", "RB"), "Previous or next"), m(b("LT", "RT"), "Smaller or bigger", "In the menu: Private or your tabs")),
        "The same everywhere")

    private fun readerPlace(cols: Int, saying: Boolean) = Place(
        listOf(i(b("LT", "RT"), if (cols == 2) "Turn the page" else "Page up or down", L2, R2), i(b("LB", "RB"), "Text size", L1, R1),
            i(b("X"), if (cols == 2) "One column" else "Two columns", X), i(b("B"), "Back to the page", B)),
        listOf(m(b("LT", "RT"), if (cols == 2) "Turn the page" else "Page up or down"), m(b("LS"), "Move the pointer"), m(b("RS"), "Scroll", "One column")),
        listOf(m(b("LB", "RB"), "Text size", "Smaller or bigger"), m(b("X"), "One or two columns"), m(b("Y"), "Menu"), m(b("B"), "Back to the page")),
        "In reader view")

    val places: MutableMap<String, Place> = hashMapOf(
        "page" to Place(
            listOf(i(b("A"), "Open", A), i(b("B"), "Back", B), i(b("X"), "New tab", X), i(b("Y"), "Menu", Y)),
            listOf(m(b("LS"), "Move the pointer"), m(b("RS"), "Scroll"), m(b("RS"), "Jump to the top or end", CLICK), m(b("RS"), "Mark this spot", "Hold the stick: opens here next time", "Hold: opens here next time"), m(b("LB", "RB"), "Switch tabs", "Hold Select too: move this tab"), m(b("LT", "RT"), "Page size", "Smaller or bigger")),
            listOf(m(b("A"), "Open", "Hold: more on a link, drag elsewhere", "Hold: more on links, or drag"), m(b("B"), "Back", "Hold to go forward"), m(b("X"), "New tab", "Hold to close tabs, one a second"), m(b("X", "LB", "RB"), "Skip a tab", "While holding X"), m(b("Y"), "Menu", "Hold for Settings"), m(b("LS"), "Search in a new tab", CLICK), m(b("SELECT"), "Answer a note or undo", "When a note is on screen")),
            "On a page"),
        "menu" to Place(
            listOf(i(b("A"), "Open", A), i(b("X"), "New tab", X), i(b("LT", "RT"), "Sections", L2, R2), i(b("B"), "Close", B)),
            listOf(m(b("DPAD", "LS"), "Move"), m(b("LS"), "Type an address", CLICK), m(b("LB", "RB"), "Switch tabs", "In this section"), m(b("LT", "RT"), "Private, your tabs, your groups"), m(b("A"), "Change a group", "Hold on its name")),
            listOf(m(b("A"), "Open", "Hold on a tab or the address for more"), m(b("A"), "Screenshot", "On the camera. Hold for the other kind"), m(b("X"), "New tab", "Hold on a tab to close it"), m(b("X"), "Close a whole section", "Hold on its name"), m(b("B", "Y"), "Close the menu")),
            "In the menu"),
        // R234: inside Resting (R233-D2)
        "menu-rest" to Place(
            listOf(i(b("A"), "Open it", A), i(b("X"), "Back to Tabs", X), i(b("LT", "RT"), "Sections", L2, R2), i(b("B"), "Close", B)),
            listOf(m(b("DPAD", "LS"), "Move"), m(b("LT", "RT"), "Private, your tabs, your groups, Resting")),
            listOf(m(b("A"), "Open it", "Back in Tabs, as it was"), m(b("X"), "Back to Tabs", "Hold on a tab to close it"), m(b("B", "Y"), "Close the menu")),
            "In Resting"),
        // R236: New group and a group's icon, where the tabs were
        "menu-fold" to Place(
            listOf(i(b("A"), "Pick", A), i(b("B"), "Back", B)),
            listOf(m(b("DPAD", "LS"), "Move")),
            listOf(m(b("A"), "Pick"), m(b("B"), "Back to the menu"), m(b("Y"), "Close the menu")),
            "Making a group"),
        // R236: naming a group in quick search's box
        "quick-name" to Place(
            listOf(i(b(), "Enter on the keyboard saves the name"), i(b("B"), "Back", B)),
            listOf(m(b(), "Type with the keyboard")),
            listOf(m(b("Enter"), "Save the name"), m(b("B"), "Back, nothing changes")),
            "Naming a group"),
        "tab-pick" to Place(
            listOf(i(b("A"), "Select", A), h(b("A"), "More", A), i(b("X"), "Close", X), i(b("B"), "Done", B)),
            listOf(m(b("DPAD", "LS"), "Move")),
            listOf(m(b("A"), "Select or unselect", "Hold for Select all"), m(b("X"), "Close them", "Select brings them back"), m(b("B"), "Done"), m(b("Y"), "Close the menu")),
            "While selecting tabs"),
        "menu-hold" to Place(
            listOf(i(b("X"), "Keep holding to close them all")),
            listOf(m(b("X"), "Let go to keep them")),
            listOf(),
            "Closing a section"),
        "tools" to Place(
            listOf(i(b("A"), "Switch", A), i(b("B"), "Back", B)),
            listOf(m(b("DPAD", "LS"), "Move")),
            listOf(m(b("A"), "Switch on or off"), m(b("B"), "Back to your tabs"), m(b("Y"), "Close the menu")),
            "In Page tools"),
        "site" to Place(
            listOf(i(b("LT", "RT"), "Page size"), i(b("A"), "Switch", A), i(b("B"), "Back", B)),
            listOf(m(b("DPAD", "LS"), "Move")),
            listOf(m(b("LT", "RT"), "Smaller or bigger", "Just this site"), m(b("A"), "Switch", "On Page size: back to normal"), m(b("B"), "Back to Page tools"), m(b("Y"), "Close the menu")),
            "In This site"),
        "history" to Place(
            listOf(i(b("A"), "Open", A), h(b("A"), "More", A), i(b("X"), "New tab", X), i(b("B"), "Menu", B)),
            listOf(m(b("DPAD", "LS"), "Move"), m(b("LB", "RB"), "Jump a day", "Earlier or later")),
            listOf(m(b("A"), "Open", "Hold for more: copy, share, select"), m(b("X"), "Open in a new tab", "Hold to remove"), m(b("SELECT"), "Undo", "When a note offers it"), m(b("B"), "Back to the menu"), m(b("Y"), "Close History")),
            "In History"),
        "pick" to Place(
            listOf(i(b("A"), "Select", A), i(b("X"), "Open in tabs", X), h(b("X"), "Remove", X), i(b("B"), "Done", B)),
            listOf(m(b("DPAD", "LS"), "Move"), m(b("LB", "RB"), "Jump a day", "Earlier or later")),
            listOf(m(b("A"), "Select or unselect"), m(b("X"), "Open them in tabs", "Hold to remove them"), m(b("B"), "Done")),
            "While selecting"),
        "downloads" to Place(
            listOf(i(b("A"), "Open", A), h(b("A"), "More", A), i(b("X"), "Share", X), i(b("B"), "Menu", B)),
            listOf(m(b("DPAD", "LS"), "Move", "Left for the filters"), m(b("LB", "RB"), "Next filter", "From anywhere")),
            listOf(m(b("A"), "Open it", "Hold for more: share, its page, delete"), m(b("X"), "Share it", "Hold to delete the file"), m(b("SELECT"), "Undo", "When a note offers it"), m(b("B"), "Back to the menu"), m(b("Y"), "Close Downloads")),
            "In Downloads"),
        "pop" to Place(
            listOf(i(b("DPAD"), "Choose"), i(b("A"), "Do it", A), i(b("B"), "Close", B)),
            listOf(m(b("DPAD", "LS"), "Choose", "Up and down")),
            listOf(m(b("A"), "Do it"), m(b("B"), "Close the menu", "Back where you were")),
            "In a menu"),
        "tab-move" to Place(
            listOf(i(b("DPAD"), "Move it"), i(b("A"), "Put it down", A), i(b("B"), "Put it back", B)),
            listOf(m(b("DPAD"), "Move the tab", "Left and right"), m(b("LB", "RB"), "Move the tab")),
            listOf(m(b("A"), "Put it here"), m(b("B"), "Put it back where it was")),
            "Moving a tab"),
        "dl-pick" to Place(
            listOf(i(b("A"), "Select", A), h(b("A"), "More", A), i(b("X"), "Share", X), h(b("X"), "Delete", X), i(b("B"), "Done", B)),
            listOf(m(b("DPAD", "LS"), "Move")),
            listOf(m(b("A"), "Select or unselect", "Hold for everything that fits them"), m(b("X"), "Share them", "Hold to delete them"), m(b("SELECT"), "Undo", "When a note offers it"), m(b("B"), "Done")),
            "While selecting files"),
        // R224: no files to open, hold or share (none yet, or none of this kind): only the way round and the way out
        "downloads-empty" to Place(
            listOf(i(b("B"), "Menu", B), i(b("Y"), "Close", Y)),
            listOf(m(b("DPAD"), "Pick a filter", "Up and down")),
            listOf(m(b("B"), "Back to the menu"), m(b("Y"), "Close Downloads")),
            "In Downloads"),
        "downloads-filters-empty" to Place(
            listOf(i(b("DPAD"), "Pick a filter"), i(b("B"), "Menu", B)),
            listOf(m(b("DPAD"), "Pick a filter", "Up and down"), m(b("LB", "RB"), "Next filter", "From anywhere")),
            listOf(m(b("B"), "Back to the menu"), m(b("Y"), "Close Downloads")),
            "In Downloads"),
        "downloads-filters" to Place(
            listOf(i(b("DPAD"), "Pick a filter"), i(b("A"), "Files", A), i(b("B"), "Menu", B)),
            listOf(m(b("DPAD"), "Pick a filter", "Up and down"), m(b("DPAD"), "Back to the files", "Right")),
            listOf(m(b("A"), "Back to the files"), m(b("B"), "Back to the menu"), m(b("Y"), "Close Downloads")),
            "In Downloads"),
        "settings-list" to Place(
            listOf(i(b("DPAD"), "Pick a section"), i(b("A"), "Open", A), i(b("B"), "Back", B)),
            listOf(m(b("DPAD"), "Pick a section", "Up and down"), m(b("DPAD"), "Go into it", "Right"), m(b("LB", "RB"), "Next section", "From anywhere")),
            listOf(m(b("A"), "Go into the section"), m(b("B"), "Back", "To where you opened Settings from"), m(b("Y"), "Close Settings")),
            "In Settings"),
        "settings-edit" to Place(
            listOf(i(b("DPAD"), "Choose"), i(b("A"), "Done", A), i(b("B"), "Cancel", B)),
            listOf(m(b("DPAD"), "Choose an option", "Left and right")),
            listOf(m(b("A"), "Keep it"), m(b("B"), "Put it back")),
            "Changing a setting"),
        "settings" to Place(
            listOf(i(b("DPAD"), "Change"), i(b("A"), "Switch", A), i(b("B"), "Sections", B)),
            listOf(m(b("DPAD"), "Move", "Up and down"), m(b("DPAD"), "Change it", "Left and right, at once"), m(b("LB", "RB"), "Next section", "From anywhere")),
            listOf(m(b("A"), "Switch on or off", "Or the next choice"), m(b("B"), "Back to the sections"), m(b("Y"), "Close Settings")),
            "In Settings"),
        // R223: a section with groups of rows: the triggers jump from group to group
        "settings-groups" to Place(
            listOf(i(b("DPAD"), "Change"), i(b("A"), "Switch", A), i(b("LT", "RT"), "Groups", L2, R2), i(b("B"), "Sections", B)),
            listOf(m(b("DPAD"), "Move", "Up and down"), m(b("DPAD"), "Change it", "Left and right, at once"), m(b("LT", "RT"), "Previous or next group", "In this section"), m(b("LB", "RB"), "Next section", "From anywhere")),
            listOf(m(b("A"), "Switch on or off", "Or the next choice"), m(b("B"), "Back to the sections"), m(b("Y"), "Close Settings")),
            "In Settings"),
        "find" to Place(
            listOf(i(b("LB", "RB"), "Previous · Next", L1, R1), i(b("B"), "Done", B)),
            listOf(m(b("LS"), "Move the pointer"), m(b("RS"), "Scroll")),
            listOf(m(b("LB", "RB"), "Previous or next match"), m(b("B"), "Done", "The matches stop showing")),
            "Finding on the page"),
        // R243 (Emre: "make sure the button hints are easy to follow and clean"): the bar at the bottom shows A, X, B and the
        // LB / RB boxes, so the strip only adds what the bar doesn't: the D-pad's fine-tuning
        "text-pick" to Place(
            listOf(i(b("DPAD"), "Fine-tune")),
            listOf(m(b("DPAD"), "Fine-tune, a word at a time", "Left and right: the end · up and down: the start"), m(b("LB", "RB"), "Smaller or bigger", "Word, name or code, sentence, paragraph"), m(b("RS"), "Scroll")),
            listOf(m(b("A"), "Copy it"), m(b("X"), "More", "Search for it, translate, share"), m(b("B"), "Cancel")),
            "Picking text"),
        "text-more" to Place(
            listOf(i(b("DPAD"), "Choose")),
            listOf(m(b("DPAD"), "Choose", "Left and right")),
            listOf(m(b("A"), "Do it"), m(b("B"), "Back to picking")),
            "Picking text"),
        "part-pick" to Place(
            listOf(i(b("DPAD"), "Move"), i(b("LB", "RB"), "Less · More", L1, R1), i(b("A"), "Choose", A), i(b("B"), "Done", B)),
            listOf(m(b("DPAD"), "Move to the next part"), m(b("LB", "RB"), "Less or more of the page", "RB takes in more, LB less"), m(b("RS"), "Scroll")),
            listOf(m(b("A"), "Choose its colours"), m(b("X"), "Reset every part here", "Hold for a second: all dark again"), m(b("B"), "Done")),
            "Fixing a part"),
        "snip-pick" to Place(
            listOf(i(b("DPAD"), "Move"), i(b("A"), "Snip", A), i(b("B"), "Done", B)),
            listOf(m(b("DPAD"), "Move to the next part"), m(b("LB", "RB"), "Less or more of the page", "RB takes in more, LB less"), m(b("RS"), "Scroll")),
            listOf(m(b("A"), "Snip it", "Hidden on this site from now on"), m(b("SELECT"), "Undo the last snip"), m(b("B"), "Done")),
            "Snipping a part"),
        "snip-some" to Place(
            listOf(i(b("DPAD"), "Move"), i(b("A"), "Snip", A), i(b("X"), "Your snips", X), i(b("B"), "Done", B)),
            listOf(m(b("DPAD"), "Move to the next part"), m(b("LB", "RB"), "Less or more of the page", "RB takes in more, LB less"), m(b("RS"), "Scroll")),
            listOf(m(b("A"), "Snip it", "Hidden on this site from now on"), m(b("SELECT"), "Undo the last snip"), m(b("X"), "Your snips", "Hide, show or remove what you snipped"), m(b("B"), "Done")),
            "Snipping a part"),
        "snip-tour" to Place(
            listOf(i(b("DPAD"), "Next"), i(b("A"), "Hide or show", A), h(b("X"), "Remove", X), i(b("B"), "Back", B)),
            listOf(m(b("DPAD"), "The next or the one before", "The first stop is all of them"), m(b("LB", "RB"), "The one before or the next"), m(b("RS"), "Scroll")),
            listOf(m(b("A"), "Hide it or show it", "A hidden part looks faded here"), m(b("X"), "Remove it", "Hold for a second"), m(b("SELECT"), "Put back what you removed"), m(b("B"), "Back to snipping")),
            "Your snips"),
        "snip-hold" to Place(
            listOf(i(b("X"), "Keep holding to remove")),
            listOf(m(b("X"), "Let go to keep it")),
            listOf(),
            "Removing"),
        "part-look" to Place(
            listOf(i(b("DPAD"), "Change"), i(b("A"), "Keep", A), i(b("B"), "Back", B)),
            listOf(m(b("DPAD"), "Change the look", "Left and right, live on the page"), m(b("DPAD"), "Just this one or all like it", "Up and down, when it has twins")),
            listOf(m(b("A"), "Keep it", "Remembered for this site"), m(b("B"), "Put it back")),
            "Choosing its colours"),
        // R231 (R230-C1/C2): reader view, two columns or one, reading aloud or not
        "reader-2" to readerPlace(2, false), "reader-1" to readerPlace(1, false), "reader-2-say" to readerPlace(2, true), "reader-1-say" to readerPlace(1, true),
        "quick" to Place(
            listOf(i(b(), "Enter on the keyboard searches"), i(b("B"), "Close", B)),
            listOf(m(b(), "Type with the keyboard")),
            listOf(m(b("Enter"), "Search in a new tab"), m(b("B"), "Close quick search")),
            "In quick search")
    )

    /** How many times a button has to be used in a place before its hint there steps back. */
    const val LEARNED = 6
}

/** The strip along the bottom. Same height whatever it shows, so the page above never moves (R96 rule). */
class PromptBar(context: Context, private val prefs: SharedPreferences, counts: Boolean = true) : View(context) {
    companion object {
        /** R224: the strip's one height: a 24 badge with 8 above and below (was 42). */
        const val HEIGHT = Design.Size.ICON + 2 * Design.Space.S
    }
    private val dp = resources.displayMetrics.density
    private val sp = dp * resources.configuration.fontScale
    val badges = Badges(dp).apply { scale = 1.85f }           // Inlay's badges at 24 dp tall
    var place = "page"; private set
    /** 0 learning (hints step back), 1 always all, 2 only "hold for every button". */
    var mode = 0
        set(v) { field = v; invalidate() }
    private val downAt = HashMap<Int, Long>()
    private val downPlace = HashMap<Int, String>()
    private val launches = prefs.getInt("launches", 0)
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG)

    init { setBackgroundColor(Look.BASE); if (counts) prefs.edit().putInt("launches", launches + 1).apply() }

    /** R231: a page can stand in for another place (reader view shows its own buttons where "page" would be). */
    var swap: ((String) -> String)? = null
    fun show(p: String) { val q = swap?.invoke(p) ?: p; if (q != place) { place = q; invalidate() } }

    private fun countKey(it: Prompts.Item, at: String) = "$at|${it.id}|${it.hold}"
    private fun learned(it: Prompts.Item) = prefs.getInt(countKey(it, place), 0) >= Prompts.LEARNED

    /** Every controller press comes here: a use of a button the strip shows counts towards learning it. */
    fun used(code: Int, down: Boolean) {
        val now = SystemClock.uptimeMillis()
        // counted where the press began: Y opens the menu on the way down, but it was learned on the page
        if (down) { downAt[code] = now; downPlace[code] = place; return }
        val held = now - (downAt.remove(code) ?: now) >= 450L
        val at = downPlace.remove(code) ?: place
        val hit = Prompts.places[at]?.strip?.firstOrNull { code in it.codes && it.hold == held } ?: return
        val k = countKey(hit, at); val n = prefs.getInt(k, 0)
        if (n < Prompts.LEARNED) { prefs.edit().putInt(k, n + 1).apply(); if (n + 1 == Prompts.LEARNED) postDelayed({ invalidate() }, 600) }
    }

    /** True when the strip no longer shows this press in this place: a gentle reminder may show beside the highlight instead. */
    fun isLearned(place: String, id: String) = Prompts.places[place]?.strip?.firstOrNull { it.id == id && !it.hold }?.let { prefs.getInt(countKey(it, place), 0) >= Prompts.LEARNED } ?: false

    // R224: the strip's words are 14, the quiet way to every button too (was 13); 8 from a badge to its words, 24 between hints (was 28)
    private fun labelPaint() = txt.apply { typeface = Typeface.DEFAULT; textSize = Design.Type.BODY * sp; color = Look.TEXT; textAlign = Paint.Align.LEFT }
    private fun mutedPaint() = txt.apply { typeface = Typeface.DEFAULT; textSize = Design.Type.BODY * sp; color = Look.MUTED; textAlign = Paint.Align.LEFT }
    private val toText get() = Design.Space.S * dp
    private val between get() = Design.Space.XL * dp

    private fun itemW(it: Prompts.Item): Float {
        val bw = if (it.badges.isEmpty()) 0f else (if (it.hold) badges.heldWidth(it.badges) else badges.width(it.badges)) + toText
        return bw + labelPaint().measureText(it.label) + between
    }

    override fun onDraw(c: Canvas) {
        val all = Prompts.places[place]?.strip ?: emptyList()
        val items = when (mode) { 1 -> all; 2 -> emptyList(); else -> all.filterNot { learned(it) } }
        val cy = height / 2f
        val long = "Hold for every button  ·  these hints fade as you learn them"; val short = "Hold for every button"
        fun tailW(t: String) = mutedPaint().measureText(t) + toText + badges.width("START") + Design.Space.XL * dp
        val left = Design.Space.XL * dp
        val wanted = left + items.sumOf { itemW(it).toDouble() }.toFloat() + Design.Space.L * dp
        val tail = if (mode == 0 && launches < 3 && items.isNotEmpty() && wanted + tailW(long) <= width) long else short
        // the right side shortens first, then hints drop from the end: nothing ever overlaps
        val shown = items.toMutableList()
        while (shown.isNotEmpty() && left + shown.sumOf { itemW(it).toDouble() }.toFloat() + Design.Space.L * dp + tailW(tail) > width) shown.removeAt(shown.size - 1)
        var x = left
        for (it in shown) {
            if (it.badges.isNotEmpty()) x = badges.draw(c, it.badges, x, cy, it.hold) + toText
            val p = labelPaint(); c.drawText(it.label, x, cy - (p.ascent() + p.descent()) / 2f, p)
            x += p.measureText(it.label) + between
        }
        // the way to every button, always there
        val p = mutedPaint(); p.textAlign = Paint.Align.RIGHT
        val tx = width - Design.Space.XL * dp
        c.drawText(tail, tx, cy - (p.ascent() + p.descent()) / 2f, p)
        badges.draw(c, listOf("START"), tx - p.measureText(tail) - toText - badges.width("START"), cy)
    }
}

/**
 * R117: every button in the place you are, as a calm two-column sheet. Inlay's badges sit in one column so every label
 * starts on the same line; a quieter second line says what holding (or clicking the stick) does. Sized from its
 * content, always above the strip, and the close hint never changes while it is open (no badge arriving late).
 */
class ButtonMap(context: Context) : View(context) {
    private val dp = resources.displayMetrics.density
    private val sp = dp * resources.configuration.fontScale
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val r = RectF()
    private val badges = Badges(dp).apply { scale = 1.85f }       // the same 24 dp badges as the strip
    var place = "page"
    var rules = false                  // R191: the other side of the sheet, the rules that hold everywhere (LB or RB turns it)
    var held = true                    // opened by holding ☰ (closes on letting go) or by a tap (stays until ☰ or B)

    init { visibility = INVISIBLE; isClickable = true; isFocusable = false }
    companion object {
        /** R224: the dim behind the sheet (82 % of Look.INK), a one-line row (two-line rows are a control high), the widest sheet. */
        const val SCRIM = 0xD1
        const val ROW_ONE = 40f
        const val MOST_W = 840f
    }

    private fun font(size: Float, color: Int, weight: Int = 400) = p.apply {
        typeface = Typeface.create(Typeface.DEFAULT, weight, false); textSize = size * sp; color.also { this.color = it }; textAlign = Paint.Align.LEFT
    }
    private fun badgeW(it: Prompts.Item) = if (it.badges.isEmpty()) 0f else badges.width(it.badges)

    override fun onDraw(c: Canvas) {
        val here = Prompts.places[place] ?: return
        val pl = if (rules) Prompts.rules else here
        // R224: the dim behind the sheet is Thimble's ink at 82 %
        p.color = (SCRIM shl 24) or (Look.INK and 0xFFFFFF); p.style = Paint.Style.FILL; c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), p)
        // R224: 24 in at the sides and 16 at the top and foot, 32 between the columns, a 32 title line, 16 round the line under
        // it, 24 for the column names (with 24 and 24 the rows of a full sheet were squeezed until their words touched)
        val pad = Design.Space.XL * dp; val padY = Design.Space.L * dp; val gutter = Design.Space.XXL * dp
        val rows = maxOf(pl.moving.size, pl.doing.size)
        val twoLine = (pl.moving + pl.doing).any { it.sub.isNotEmpty() }
        val head = Design.Space.XXL * dp                               // title line
        val rule = Design.Space.L * dp                                 // space around the hairline under it
        val colHead = Design.Space.XL * dp
        val room = height - PromptBar.HEIGHT * dp - Design.Space.XL * dp       // always above the strip, with a margin
        val rowWant = (if (twoLine) Design.Size.CONTROL else ROW_ONE) * dp
        val rowH = minOf(rowWant, (room - 2 * padY - head - rule - colHead) / rows).coerceAtLeast(Design.Size.TILE * dp)
        val pw = minOf(width - 2 * Design.Space.XL * dp, MOST_W * dp)
        val ph = 2 * padY + head + rule + colHead + rows * rowH
        val left = (width - pw) / 2f; val top = Design.Space.M * dp + ((room - ph) / 2f).coerceAtLeast(0f)
        r.set(left, top, left + pw, top + ph)
        // a floating sheet like the menus: corner 16 and the quiet rim (1.5 in Veil.RIM, was 1)
        val cr = Design.Corner.L * dp; val e = Design.Size.EDGE * dp
        p.color = Look.PANEL; c.drawRoundRect(r, cr, cr, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = e; p.color = Design.Veil.RIM
        c.drawRoundRect(r.left + e / 2f, r.top + e / 2f, r.right - e / 2f, r.bottom - e / 2f, cr - e / 2f, cr - e / 2f, p); p.style = Paint.Style.FILL

        // title, and the way out (the same words however it was opened: nothing swaps in late)
        val tf = font(Design.Type.HEADING, Look.TEXT, Design.Type.STRONG)
        val titleBase = top + padY + head / 2f - (tf.ascent() + tf.descent()) / 2f      // in the middle of its line
        c.drawText(pl.title, left + pad, titleBase, p)
        run {      // R191: what the bumpers turn the sheet to
            var x = left + pad + font(Design.Type.HEADING, Look.TEXT, Design.Type.STRONG).measureText(pl.title) + Design.Space.L * dp
            val f = font(Design.Type.BODY, Look.MUTED); val cy = titleBase + (f.ascent() + f.descent()) / 2f
            x = badges.draw(c, listOf("LB", "RB"), x, cy) + Design.Space.S * dp
            font(Design.Type.BODY, Look.MUTED); c.drawText(if (rules) here.title else "The same everywhere", x, titleBase, p)
        }
        run {
            val f = font(Design.Type.BODY, Look.MUTED)
            val cy = titleBase + (f.ascent() + f.descent()) / 2f
            val gapB = Design.Space.S * dp
            val wOr = f.measureText("or"); val wClose = f.measureText("to close")
            var x = left + pw - pad - (badges.width("START") + gapB + wOr + gapB + badges.width("B") + gapB + wClose)
            x = badges.draw(c, listOf("START"), x, cy) + gapB
            font(Design.Type.BODY, Look.MUTED); c.drawText("or", x, titleBase, p); x += wOr + gapB
            x = badges.draw(c, listOf("B"), x, cy) + gapB
            font(Design.Type.BODY, Look.MUTED); c.drawText("to close", x, titleBase, p)
        }
        val ruleY = top + padY + head + rule / 2f
        p.color = Design.Veil.LIFT; c.drawRect(left + pad, ruleY, left + pw - pad, ruleY + Design.Size.HAIRLINE * dp, p)

        val colW = (pw - 2 * pad - gutter) / 2f
        val colTop = top + padY + head + rule
        // a quiet line between the two columns
        p.color = Design.Veil.EDGE; c.drawRect(left + pad + colW + gutter / 2f, colTop + Design.Space.XS * dp, left + pad + colW + gutter / 2f + Design.Size.HAIRLINE * dp, top + ph - padY, p)
        fun col(x: Float, name: String, list: List<Prompts.Item>) {
            val bcol = (pl.moving + pl.doing).maxOf { badgeW(it) }   // the same in both columns: they mirror each other
            val tx = x + bcol + Design.Space.M * dp                    // the words share one left edge; badges hang 12 to its left
            val avail = colW - bcol - Design.Space.M * dp
            // R191: words never leave their column: a little smaller first, then cut with an ellipsis
            // R271: a row with a shorter wording tries that before any cut (4:3 screens cut two hints mid-word)
            fun fit(t: String, alt: String = ""): String { val size = p.textSize; val w = p.measureText(t); if (w > avail) p.textSize *= (avail / w).coerceAtLeast(0.86f)
                if (p.measureText(t) <= avail) return t
                var u = t
                if (alt.isNotEmpty()) { p.textSize = size; u = alt; val w2 = p.measureText(alt); if (w2 > avail) p.textSize *= (avail / w2).coerceAtLeast(0.86f); if (p.measureText(alt) <= avail) return alt }
                return android.text.TextUtils.ellipsize(u, android.text.TextPaint(p), avail, android.text.TextUtils.TruncateAt.END).toString() }
            font(Design.Type.CAPTION, Look.MUTED, Design.Type.STRONG); c.drawText(name, tx, colTop + Design.Space.L * dp, p)
            var yy = colTop + colHead
            for (it in list) {
                val cy = yy + rowH / 2f
                if (it.badges.isNotEmpty()) badges.draw(c, it.badges, tx - Design.Space.M * dp - badgeW(it), cy)   // right-aligned: every badge the same gap from its words
                val lab = font(Design.Type.TITLE, Look.TEXT)
                if (it.sub.isEmpty()) c.drawText(fit(it.label), tx, cy - (lab.ascent() + lab.descent()) / 2f, lab)
                else {
                    val la = -lab.ascent(); val sub = Design.Type.CAPTION * sp; val gap = Design.Space.XS * dp
                    val block = la + lab.descent() + gap + sub
                    val base1 = cy - block / 2f + la
                    val ld = lab.descent(); c.drawText(fit(it.label), tx, base1, lab)
                    font(Design.Type.CAPTION, Look.MUTED); c.drawText(fit(it.sub, it.short), tx, base1 + ld + gap + sub * 0.8f, p)
                }
                yy += rowH
            }
        }
        col(left + pad, if (rules) "The four buttons" else "Get around", pl.moving)
        col(left + pad + colW + gutter, if (rules) "The rest" else "Do things", pl.doing)
    }
}
