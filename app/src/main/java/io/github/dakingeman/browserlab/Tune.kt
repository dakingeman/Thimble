package io.github.dakingeman.browserlab

import android.content.SharedPreferences

/** The numbers that can be changed while testing, kept between runs. Each row is one line in the Tune panel. */
class Tune(private val prefs: SharedPreferences) {

    class Row(val key: String, val label: String, val hint: String, val count: Int, val default: Int, val lab: Boolean = false, val text: (Int) -> String)

    /** Every setting. R126: the real ones live in Settings; the Tune panel (View) keeps only the lab experiments ([rows]). */
    val all = listOf(
        Row("pointer", "Pointer speed", "How fast the left stick moves the pointer.", 10, 4) { "${it + 1} of 10" },
        Row("scroll", "Scroll speed", "How fast the right stick scrolls at a full push.", 10, 3) { "${it + 1} of 10" },
        Row("magnet", "Magnet pull", "How strongly links slow down and catch the pointer.", 4, 2) { listOf("Off", "Light", "Medium", "Strong")[it] },
        // R279 (tester: "lingers around a little too long even at the 2 s option"): Instant and 1 s added in front. Saved values
        // from before (0 = 2 s … 3 = Never) move up two, once, in [init] below
        Row("hide", "Pointer hides", "How long the pointer stays when you don’t use it. The left stick brings it back.", 6, 3) { listOf("Instantly", "After 1 s", "After 2 s", "After 4 s", "After 8 s", "Never")[it] },
        Row("size", "Pointer size", "How big the pointer is.", 3, 1) { listOf("Small", "Medium", "Large")[it] },
        Row("colour", "Highlight colour", "The colour of the pointer and of the frame around links.", 4, 0) { COLOUR_NAMES[it] },
        Row("motion", "Highlight motion", "How the frame moves from one link to the next. A: as before. B: a spring that keeps its speed when you change direction. C: the side it heads for leads, and far jumps grow in place.", 3, 2, lab = true) { listOf("A  As before", "B  Spring", "C  Stretch")[it] },
        Row("notes", "Notes from Thimble", "Short notes on what Thimble kept out, or what it needs from you.", 3, 0) { listOf("All", "Only questions", "Off")[it] },
        Row("menu2", "Menu layout", "The row under the tabs. A: a row of buttons, the shortest menu. B: tiles, icon above name.", 2, 0) { listOf("A  Row", "B  Tiles")[it] },
        Row("rail", "Scroll bar", "S1: a quiet bar. S2: it also says Top or End after a jump. S3: it also marks where you were; click R again to go back.", 3, 2) { listOf("S1  Quiet", "S2  Says where", "S3  Way back")[it] },
        Row("hints", "Button hints", "What the strip along the bottom shows. ☰ always shows every button.", 4, 0) { listOf("Fade as I learn", "Always", "Only ☰", "Hidden")[it] },
        Row("buzz", "Vibration", "A short click you feel when the frame lands on a link or a hold takes effect.", 4, 2) { listOf("Off", "Light", "Medium", "Strong")[it] },
        Row("sounds", "Sounds", "", 3, 1) { listOf("Like Android", "On", "Off")[it] },
        Row("soundvol", "Sound volume", "", 5, 2) { listOf("1", "2", "3", "4", "5")[it] },
        Row("steer", "Steering", "Free: a plain pointer. Magnetic: links catch the pointer. Hop: the stick jumps from link to link.", 3, 1) { listOf("Free", "Magnetic", "Hop")[it] },
        Row("scrollway", "Scrolling (Firefox)", "Finger: the engine moves the page like a finger. Page: the page scrolls itself, as in build 11. Glide: Firefox’s own smooth scrolling follows the stick (R137: measured the same as Finger at 120 Hz, but trails the stick).", 3, 0, lab = true) { listOf("Finger", "Page", "Glide")[it] },
        Row("search", "Search with", "", 4, 0) { listOf("DuckDuckGo", "Startpage", "Brave Search", "Google")[it] },
        // R230: what you type in quick search is sent to the search engine for suggestions (never from a private tab)
        Row("suggest", "Search suggestions", "", 2, 0) { listOf("On", "Off")[it] },
        Row("track", "Tracker blocking", "", 3, 0) { listOf("Standard", "Strict", "Off")[it] },
        Row("wipe", "Forget history", "", 2, 0) { listOf("Off", "On")[it] },
        Row("open", "When Thimble opens", "", 2, 0) { listOf("Where I left off", "Start page")[it] },
        Row("tabpics", "Pictures of your tabs", "", 2, 1) { listOf("Off", "On")[it] },
        // R283: offer the right app file on a page with several
        Row("apkpick", "App files", "", 2, 1) { listOf("Off", "On")[it] },
        Row("updcheck", "New versions", "", 2, 1) { listOf("Off", "On")[it] },
        // R279 (I4): Pure black, for OLED screens (Thimble's own screens only)
        Row("black", "Pure black", "", 2, 0) { listOf("Off", "On")[it] },
        Row("findbtn", "Find on page", "", 2, 1) { listOf("Quick search", "Quick search and the menu")[it] },
        Row("trans", "Translate pages", "", 3, 0) { listOf("Ask first", "Always", "Only the button")[it] },
        // R228 (R227-G): a link to a site you've set an app for (YouTube, Reddit…) opens that app, or stays in Thimble
        Row("applinks", "Sites with their own app", "", 2, 0) { listOf("Open the app", "Stay in Thimble")[it] },
        // R234 (R233-3, Emre: "Allow users to define in the settings"): how long an unopened tab waits before it goes to Resting
        Row("rest", "Tidy tabs", "", 6, Rest.DEFAULT) { Rest.PACE_NAMES[it] },
        // R236 (Emre: "allow users to select if they want the icon look without text whenever"): Automatic shows names while they fit
        Row("secicons", "Button names", "", 3, 0) { listOf("Automatic", "Icons only", "Names always")[it] },
        Row("shot", "Screenshot button", "", 2, 0) { listOf("This screen", "Whole page")[it] },
        // R138: button icons as Inlay draws them, and which button opens things on Switch-style buttons
        Row("bkauto", "Save a backup by itself", "", 3, 1) { listOf("Off", "Weekly", "Daily")[it] },          // R222: weekly by default (Emre's pick, R221)
        Row("icons", "Button icons", "", 4, 0) { listOf("Automatic", "Xbox", "PlayStation", "Switch")[it] },
        Row("abswap", "Open with", "", 2, 0) { listOf("Bottom button", "Right button")[it] },
        Row("engine", "Engine", "Which engine shows the pages. Firefox’s is the one being proved; Android’s is the Chrome engine Brave also uses. Changing it restarts the app.", 2, 0, lab = true) { listOf("Firefox", "Android")[it] }
    )
    val rows = all.filter { it.lab }
    init {
        if (prefs.getInt("hidev", 1) < 2) { val e = prefs.edit(); if (prefs.contains("hide")) e.putInt("hide", (prefs.getInt("hide", 1) + 2).coerceAtMost(5)); e.putInt("hidev", 2).apply() }
    }
    private val values = IntArray(all.size) { i -> prefs.getInt(all[i].key, all[i].default).coerceIn(0, all[i].count - 1) }

    operator fun get(key: String): Int = values[all.indexOfFirst { it.key == key }]
    fun set(key: String, v: Int) { val i = all.indexOfFirst { it.key == key }; values[i] = v.coerceIn(0, all[i].count - 1); prefs.edit().putInt(key, values[i]).apply() }
    fun value(row: Int) = values[all.indexOf(rows[row])]

    /** Moves a row one step; returns false at either end. */
    fun change(row: Int, step: Int): Boolean {
        val i = all.indexOf(rows[row])
        val v = (values[i] + step).coerceIn(0, all[i].count - 1)
        if (v == values[i]) return false
        values[i] = v
        prefs.edit().putInt(all[i].key, v).apply()
        return true
    }

    /** Page size is changed with LT and RT, so it has no row: 0 is 100 %, 1 is 85 %, 2 is 70 %. */
    var page = prefs.getInt("page", 0).coerceIn(0, PAGE_NAMES.size - 1)
        private set
    fun setPage(v: Int) { page = v.coerceIn(0, PAGE_NAMES.size - 1); prefs.edit().putInt("page", page).apply() }
    fun changePage(step: Int): Boolean {
        val v = (page + step).coerceIn(0, PAGE_NAMES.size - 1)
        if (v == page) return false
        page = v
        prefs.edit().putInt("page", v).apply()
        return true
    }
    val pageName get() = PAGE_NAMES[page]

    // dp per second at a full push. Each step is 20 % faster than the one before: 7 stays about where it was (900),
    // 10 is about 1550, so the top of the range is really fast. (Build 11: 10 was only a third faster than 7.)
    val pointerSpeed get() = 300f * Math.pow(1.2, this["pointer"].toDouble()).toFloat()
    val scrollSpeed get() = 600f + 300f * this["scroll"]             // dp per second at a full push
    val glideRise get() = 0.045f                                     // seconds for scrolling to pick up speed
    val glideFall get() = 0f                                         // letting go stops the page at once: no coasting
    val magnetSlow get() = floatArrayOf(1f, 0.75f, 0.6f, 0.45f)[this["magnet"]]      // speed kept while on or near a link
    val magnetNear get() = floatArrayOf(0f, 8f, 10f, 14f)[this["magnet"]]           // dp: where the slowing starts
    val magnetReach get() = floatArrayOf(0f, 20f, 32f, 48f)[this["magnet"]]         // dp: how close to stop for a link to catch the pointer
    val hideAfter get() = longArrayOf(2000L, 2000L, 2000L, 4000L, 8000L, 0L)[this["hide"]]   // milliseconds until the pointer rests; 0 is never
    /** R279: when the free pointer ring fades from sight. Instantly and 1 s fade the ring sooner, but a lit link's frame stays
     *  until [hideAfter], so A still opens only what you can see. */
    val ringAfter get() = longArrayOf(250L, 1000L, 2000L, 4000L, 8000L, 0L)[this["hide"]]
    val pointerRadius get() = floatArrayOf(8f, 10f, 13f)[this["size"]]              // dp
    val colour get() = COLOURS[this["colour"]]
    val pageWiden get() = floatArrayOf(1f, 1f / 0.85f, 1f / 0.70f)[page]            // how much wider the page is laid out
    val buzzMs get() = longArrayOf(0L, 16L, 28L, 45L)[this["buzz"]]                 // how long the motor runs at full strength

    companion object {
        val COLOUR_NAMES = listOf("White", "Yellow", "Green", "Blue")
        val COLOURS = intArrayOf(0xFFFFFFFF.toInt(), 0xFFFFD60A.toInt(), 0xFF32D74B.toInt(), 0xFF4DA3FF.toInt())
        val PAGE_NAMES = listOf("100 %", "85 %", "70 %")
    }
}
