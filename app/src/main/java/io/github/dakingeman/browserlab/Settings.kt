package io.github.dakingeman.browserlab

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * R126: Thimble's Settings, built from the R26 layout and wording that Emre approved, in today's look: sections on the left,
 * the section's settings on the right, Pine for "where I am" and "on". Every row changes something real.
 * The controller: up and down move, left and right change the value, A switches or steps, LB and RB change section, B goes back.
 */
class SettingsPage(context: Context, private val host: Host) : FrameLayout(context) {

    interface Host {
        fun value(key: String): Int
        fun set(key: String, v: Int)
        fun addOn(which: Int): Pair<Boolean, String?>          // on, version
        fun toggleAddOn(which: Int, done: () -> Unit)
        val version: String
        /** R222: A on a button row ("Save", "Choose", "Restore now"). */
        fun action(key: String, row: View) {}
        /** R222: a hint that changes ("Last saved: today, 19:50"); null = the item's own. */
        fun hint(key: String): String? = null
        /** R289: a row whose name changes (a group's name); null = the item's own. */
        fun title(key: String): String? = null
        /** R289: your group number [i] (its name and the sites that always open in it), or null. */
        fun group(i: Int): Pair<String, List<String>>? = null
    }

    /** One setting. [kind]: CHOICE (a few named options), STEPS (1 to n), TOGGLE, SWATCH (colours), INFO (words only), ADDON,
     *  ACTION (a button: A does [value]), CHIPS (what's in and what isn't, as small chips under the words). */
    class Item(val key: String, val title: String, val hint: String, val kind: Int, val options: List<String> = emptyList(),
               val count: Int = options.size, val colours: IntArray = IntArray(0), val value: String = "", val addOn: Int = -1,
               /** R138: a row that only applies sometimes (Open with: Switch-style buttons only). */
               val shown: () -> Boolean = { true },
               /** R222: CHIPS rows: what's never in (drawn with a cross after the ticked [options]). */
               val never: List<String> = emptyList(),
               /** R330: a picture at the row's start (Settings › About › Also by Emre: the other app's icon). */
               val icon: Int = 0,
               /** R330 (Emre: "the others should have those icons you showed"): a small icon at the row's end instead of the
                *  A button: a link out, or a way into a page of its own. A on the row still does it. */
               val trail: Int = -1)
    /** [groups] (R223): the first row of each group of rows, and the group's small heading. LT and RT jump between them. */
    class Section(val name: String, val glyph: Int, val items: List<Item>, val note: String = "", val groups: Map<String, String> = emptyMap())

    private val dp = resources.displayMetrics.density
    private var leftW = LEFT_W
    private var sideGap = Design.Space.XL
    /** R138: buttons named in a hint show as their badges. */
    private val inline = Badges(dp)
    val sections: List<Section> = listOf(
        Section("Browsing", GLOBE, listOf(
            // R149: like other browsers, your tabs come back; the tab you were on opens unless you'd rather start fresh
            // R310 (Emre: "we can start tidying things up"): every hint the gist in one line (measured on the Odin), and the rows
            // in groups that say what they're about: find sits with pages, the two app rows have their own group
            // R330 (Emre: "a simple way for users to make thimble their default browser", like Inlay's keyboard row): Android's
            // own question; once Thimble is the default, A opens Android's default apps list to change it back
            Item("defbrowser", "Default browser", "", ACTION, value = "Choose"),
            Item("open", "When Thimble opens", "Your tabs always come back. Start page adds a new one", CHOICE, listOf("Where I left off", "Start page")),
            Item("search", "Search with", "For anything you type that isn\u2019t an address", CHOICE, listOf("DuckDuckGo", "Startpage", "Brave Search", "Google")),
            Item("suggest", "Search suggestions", "From your tabs, history and search. Never in private tabs", CHOICE, listOf("On", "Off")),
            Item("pagesize", "Page size", "How much of a page fits. {LT} and {RT} change it too", CHOICE, Tune.PAGE_NAMES),
            // R156: Emre: find through quick search, and a button in the menu too, "but offer a setting to choose"
            Item("findbtn", "Find on page", "{LS} click finds words. The menu can add a button too", CHOICE, listOf("Quick search", "Quick search and the menu")),
            // R172 (Emre: some want pages translated by themselves, some want the choice): asks first, learns "always" per language
            Item("trans", "Translate pages", "Ask first asks once per language. Pick it again to reset", CHOICE, listOf("Ask first", "Always", "Only the button")),
            Item("applinks", "Sites with their own app", "Links to a site you gave an app open in that app", CHOICE, listOf("Open the app", "Stay in Thimble")),
            // R283 (Emre: the root build was picked on a GitHub release): the file picker, now with a way to turn it off
            Item("apkpick", "Pick the right app file", "Offers the file made for this device", TOGGLE, count = 2),
            // R234: nothing closes for good; a kept tab (hold A on its card) never moves, and stays in memory
            Item("rest", "Tidy tabs", "Untouched tabs move to Resting. Nothing closes for good", CHOICE, Rest.PACE_NAMES),
            // R289 (Emre: "how do we allow users to access and tweak this"): every group and the sites that always open in it
            // R309 (Emre: "a little bit confusing"): one row per group with its sites and Add on it, New group last
            Item("grp0", "", "", ACTION, value = "Add", shown = { host.group(0) != null }),
            Item("grp1", "", "", ACTION, value = "Add", shown = { host.group(1) != null }),
            Item("grp2", "", "", ACTION, value = "Add", shown = { host.group(2) != null }),
            Item("grp3", "", "", ACTION, value = "Add", shown = { host.group(3) != null }),
            Item("grp4", "", "", ACTION, value = "Add", shown = { host.group(4) != null }),
            Item("grp5", "", "", ACTION, value = "Add", shown = { host.group(5) != null }),
            Item("grp6", "", "", ACTION, value = "Add", shown = { host.group(6) != null }),
            Item("grp7", "", "", ACTION, value = "Add", shown = { host.group(7) != null }),
            Item("grp_add", "New group", "", ACTION, value = "Make"),
            Item("notes", "Notes from Thimble", "What Thimble kept out, or needs from you", CHOICE, listOf("All", "Only questions", "Off"))
        ), groups = mapOf("defbrowser" to "Start and search", "pagesize" to "Pages", "applinks" to "Apps and files", "rest" to "Tabs", "grp0" to "Groups", "notes" to "Notes")),
        Section("Controls", GAMEPAD, listOf(
            // R138: like Inlay. Automatic goes by the controller's maker; the badges everywhere follow this
            Item("icons", "Button icons", "Automatic reads your controller. The Odin gets Xbox buttons", CHOICE, listOf("Automatic", "Xbox", "PlayStation", "Switch")),
            Item("abswap", "Open with", "A and B swap when you leave Settings", CHOICE, listOf("Bottom (B)", "Right (A)"), shown = { Pad.style == Pad.SWITCH }),
            Item("scroll", "Scroll speed", "How fast the right stick scrolls at a full push", STEPS, count = 10),
            Item("pointer", "Pointer speed", "How fast the left stick moves the pointer", STEPS, count = 10),
            Item("steer", "Steering", "Magnetic: links catch the pointer. Hop: it jumps between them", CHOICE, listOf("Free", "Magnetic", "Hop")),
            // R311: only with Magnetic steering, the one way it does anything
            Item("magnet", "Magnet pull", "How strongly links catch the pointer", CHOICE, listOf("Off", "Light", "Medium", "Strong"), shown = { host.value("steer") == 1 }),
            Item("hide", "Pointer hides", "The left stick always brings it back", CHOICE, listOf("Now", "1 s", "2 s", "4 s", "8 s", "Never")),
        ), groups = mapOf("icons" to "Buttons", "scroll" to "Sticks", "steer" to "Pointer")),
        // R303 (Emre: "I don't know if controls is the best place"): what you hear and feel gets its own section, like Android's
        // Sound and vibration. R302-A: sounds are on at first, quietly, and play on silent too (handhelds sit on silent)
        Section("Sound and vibration", VOLUME_G, listOf(
            Item("sounds", "Sounds", "Quiet sounds as you move and choose. Like Android follows silent mode", CHOICE, listOf("Like Android", "On", "Off")),
            Item("soundvol", "Sound volume", "Your device's volume still applies", STEPS, count = 5, shown = { host.value("sounds") != 2 }),
            Item("buzz", "Vibration", "A short click when the frame lands on a link or a hold takes effect", CHOICE, listOf("Off", "Light", "Medium", "Strong"))
        )),
        Section("Look", EYE, listOf(
            // R137: moved here from Controls, with plainer choices and a way to hide the strip altogether
            // R279 (I4, tester: "an OLED mode like Inlay has"): true black behind Thimble's own screens
            // R313 (tidy-up): one-line hints; Button names joins the other menu rows
            Item("black", "Pure black", "True black for OLED screens. Needs a quick restart", TOGGLE, count = 2),
            Item("hints", "Button hints", "The strip at the bottom. Hold {START} to see every button", CHOICE, listOf("Fade as I learn", "Always", "Only ☰", "Hidden")),
            Item("rail", "Scroll bar", "Way back: click {RS} again after a jump to return", CHOICE, listOf("Quiet", "Says where", "Way back")),
            // R236 (R234-I1): the menu's sections as icons; the one on show always keeps its name
            Item("secicons", "Button names", "Icons only shows just the icons on the menu\u2019s buttons", CHOICE, listOf("Automatic", "Icons only", "Names always")),
            // R155: Emre: "allow users to choose if they want to have snapshots for tabs or not"
            Item("tabpics", "Pictures of your tabs", "A small picture of each page on its tab", TOGGLE, count = 2),
            // R157: Emre: screenshot "only what can be seen" or "the entire page"; the hold does the other one
            Item("shot", "Screenshot button", "What the menu\u2019s camera takes. Hold {A} on it for the other", CHOICE, listOf("This screen", "Whole page")),
            Item("colour", "Highlight colour", "The pointer and the frame around links", SWATCH, colours = Tune.COLOURS, count = Tune.COLOURS.size),
            Item("size", "Pointer size", "", CHOICE, listOf("Small", "Medium", "Large"))
        ), groups = mapOf("black" to "Screen", "secicons" to "Menu", "colour" to "Pointer")),
        // R315 (tidy-up): every hint the gist in one line, measured on the Odin
        Section("Privacy", Glyph.SHIELD, listOf(
            Item("track", "Tracker blocking", "Strict blocks more, but can break the odd site", CHOICE, listOf("Standard", "Strict", "Off")),
            Item("wipe", "Forget history each time Thimble starts", "Clears the pages you visited. Your tabs stay", TOGGLE, count = 2)
        )),
        Section("Add-ons", PUZZLE, listOf(
            Item("a0", "uBlock Origin", "by Raymond Hill · Blocks ads, trackers and known bad sites", ADDON, addOn = 0),
            Item("a1", "I still don’t care about cookies", "by OhMyGuus · Closes cookie pop-ups the blocker misses", ADDON, addOn = 1),
            Item("a2", "Dark pages", "Dark Reader’s engine · Light sites turn dark", ADDON, addOn = 2)
        ), "Each add-on keeps its own maker and licence, and updates itself."),
        // R222 (R221-A, Emre: "A for all three"): your tabs, settings and lists in one file you can bring back
        Section("Backup", Glyph.BACKUP, listOf(
            Item("bk_save", "Save a backup now", "One file in Download › Thimble › Backups", ACTION, value = "Save"),
            Item("bkauto", "Save one by itself", "Keeps its newest ${Backup.KEEP}. Ones you save stay", CHOICE, listOf("Off", "Weekly", "Daily")),
            Item("bk_what", "What goes in", "", CHIPS, listOf("Tabs", "Settings", "History", "Start page", "Downloads list", "Page marks", "Page fixes"), never = listOf("Private tabs", "Sign-ins", "Passwords")),
            Item("bk_restore", "Restore a backup", "Pick one, then choose what comes back", ACTION, value = "Choose"),
        ), groups = mapOf("bk_save" to "Saving", "bk_restore" to "Restoring")),
        // R330 (Emre: "this is how about mes should be done"): the app at the top, what you do here, the other app as a card,
        // the licences on their own page, and who made it as one quiet line at the bottom
        Section("About", INFO_G, listOf(
            // R286 (Emre: "1. A")
            Item("updcheck", "Tell me about new versions", "Asks GitHub once a day. Nothing else is sent", TOGGLE, count = 2),
            // R272 (R264): the welcome card again, to take the quick start or the full tour
            Item("tour", "Tour", "The quick start or the full tour, again", ACTION, value = "Start"),
            Item("code", "Code and changes", "github.com/dakingeman/thimble", ACTION, trail = Glyph.OUT),
            Item("issue", "Report a problem", "Opens a new issue on GitHub", ACTION, trail = Glyph.OUT),
            Item("licences", "Licences", "Thimble is GPL 3.0. Firefox\u2019s engine, add-ons and icons", ACTION, trail = Glyph.CHEVRON),
            Item("inlay", "Inlay", "A keyboard you type on with your controller", ACTION, trail = Glyph.OUT, icon = R.drawable.about_inlay),
        ), note = "Made by Emre. Code written by Claude, Anthropic\u2019s AI. Free and open source.", groups = mapOf("inlay" to "Also by Emre"))
    )

    var section = 0; private set
    /** R279: the section that holds the setting [key], and its row once that section is on show. */
    fun sectionOf(key: String) = sections.indexOfFirst { s -> s.items.any { it.key == key } }
    fun rowOf(key: String): View? = rows.firstOrNull { (it.tag as? Item)?.key == key }
    val rows = ArrayList<View>()                   // the focusable rows of the section on show
    /** R223: the rows that start a group (under a small heading), in order. Empty: the section has no groups. */
    val groupStarts = ArrayList<View>()
    private val list: LinearLayout
    private lateinit var leftCol: View
    private lateinit var rightCol: View
    /** R134: the row being changed (A pressed on it), and its value before, for B. */
    val editing: View? = null
    private val scroll: GlideV
    private val tabs = ArrayList<LinearLayout>()
    private val title: TextView
    /** R330: About's own heading: Thimble's icon, name, what it is and the version. */
    private lateinit var aboutTop: View
    private val foot: TextView

    init {
        setBackgroundColor(Look.BASE); isClickable = true; focusable = View.NOT_FOCUSABLE; defaultFocusHighlightEnabled = false
        // R244 (launch audit): Settings was drawn for the Odin's wide screen only. On a narrower window (a 4:3 pocket handheld,
        // a phone held upright, half a split screen) the list of sections takes less room, and under 520 wide it is icons only.
        val wide = Screen.w(context) / dp
        leftW = if (wide >= 700f) LEFT_W else if (wide >= 520f) LEFT_NARROW else LEFT_ICONS
        sideGap = if (wide >= 520f) Design.Space.XL else Design.Space.M
        val iconsOnly = leftW == LEFT_ICONS
        val left = LinearLayout(context).apply {
            leftCol = this
            orientation = LinearLayout.VERTICAL
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                // R219: the page's name at the top of the type scale (24), its icon an icon (24), one header height on both sides (48)
                addView(Glyph(context, Glyph.GEAR), LinearLayout.LayoutParams((Design.Size.ICON * dp).toInt(), (Design.Size.ICON * dp).toInt()))
                if (!iconsOnly) addView(text("Settings", Design.Type.DISPLAY, Look.TEXT, true), LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginStart = (Design.Space.M * dp).toInt() })
            }, LinearLayout.LayoutParams(MATCH_PARENT, (HEAD_H * dp).toInt()))
            // R244: the sections sit in a column that scrolls, so on a short screen the last one (About) can still be reached
            val tabsBox = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            sections.forEachIndexed { i, s ->
                val tab = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                    setPadding((Design.Space.L * dp).toInt(), 0, (Design.Space.L * dp).toInt(), 0); isClickable = true
                    isFocusable = true; isFocusableInTouchMode = true; defaultFocusHighlightEnabled = false; tag = i
                    setOnClickListener { show(i) }
                    setOnFocusChangeListener { _, _ -> paintTabs() }
                    // R279 (tester: the sections "need to touch them twice"): a touch switches at once. A focusable-in-touch view
                    // spends its first tap on taking the focus, so the tap is handled here instead
                    setOnTouchListener(tapper { show(i); requestFocus() })
                    // R219: icon 16 in from the edge and 12 before the name, so the name stays where it was (48 in)
                    addView(Glyph(context, s.glyph).apply { tag = "g" }, LinearLayout.LayoutParams((Design.Size.ICON_S * dp).toInt(), (Design.Size.ICON_S * dp).toInt()))
                    addView(text(s.name, Design.Type.TITLE, Look.MUTED).apply { tag = "t"; if (iconsOnly) visibility = View.GONE }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginStart = (Design.Space.M * dp).toInt() })
                    addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
                    addView(Glyph(context, Glyph.CHEVRON).apply { tag = "go"; color = Look.PINE_TEXT; visibility = View.INVISIBLE }, LinearLayout.LayoutParams((Design.Size.ICON_XS * dp).toInt(), (Design.Size.ICON_XS * dp).toInt()))
                }
                tabs += tab
                tabsBox.addView(tab, LinearLayout.LayoutParams(MATCH_PARENT, (Design.Size.CONTROL * dp).toInt()).apply { topMargin = ((if (i == 0) Design.Space.L else SECTION_GAP) * dp).toInt() })
            }
            addView(android.widget.ScrollView(context).apply { isVerticalScrollBarEnabled = false; overScrollMode = View.OVER_SCROLL_NEVER; isFillViewport = true; isFocusable = false
                addView(tabsBox, android.widget.FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)) }, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        }
        title = text("", Design.Type.HEADING, Look.TEXT, true).apply { gravity = Gravity.CENTER_VERTICAL }
        foot = body(Look.MUTED)
        list = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 0, 0, (Design.Space.XL * dp).toInt()) }
        // R135: a long section glides to the chosen row (and keeps a little of the next in sight) instead of jumping
        scroll = object : GlideV(context) { override fun getSolidColor() = Look.BASE }.apply {
            lead = (Design.Size.ROW * dp).toInt()
            isVerticalScrollBarEnabled = false; isFocusable = false; addView(list)
            isVerticalFadingEdgeEnabled = true; setFadingEdgeLength((Design.Space.L * dp).toInt())
        }
        val right = LinearLayout(context).apply {
            rightCol = this
            orientation = LinearLayout.VERTICAL
            addView(title, LinearLayout.LayoutParams(MATCH_PARENT, (HEAD_H * dp).toInt()).apply { marginStart = (Design.Space.L * dp).toInt() })
            addView(aboutHead().apply { visibility = View.GONE; aboutTop = this }, LinearLayout.LayoutParams(MATCH_PARENT, (HEAD_H * dp).toInt()).apply { marginStart = (Design.Space.L * dp).toInt() })
            addView(scroll, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f).apply { topMargin = (Design.Space.L * dp).toInt() })
        }
        addView(LinearLayout(context).apply {
            // R219: 24 in from the sides, 16 from the top; the first section and the first setting both start 80 down (16 + 48 + 16)
            orientation = LinearLayout.HORIZONTAL; setPadding((sideGap * dp).toInt(), (Design.Space.L * dp).toInt(), (sideGap * dp).toInt(), 0)
            addView(left, LinearLayout.LayoutParams((leftW * dp).toInt(), MATCH_PARENT))
            addView(View(context).apply { setBackgroundColor(Design.Veil.EDGE) }, LinearLayout.LayoutParams((Design.Size.HAIRLINE * dp).toInt(), MATCH_PARENT).apply { marginStart = (Design.Space.S * dp).toInt(); bottomMargin = (Design.Space.XL * dp).toInt() })
            addView(right, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f).apply { marginStart = (sideGap * dp).toInt() })
        })
        show(0)
    }

    private fun text(t: String, size: Float, colour: Int, bold: Boolean = false) = TextView(context).apply {
        text = t; textSize = size; setTextColor(colour); includeFontPadding = false
        if (bold) typeface = Typeface.create(Typeface.DEFAULT, 600, false)
    }
    /** R219: words that can run to two lines: 14 on a 20 line, the rulebook's pair (was 13 with a 1.2 or 1.25 multiplier). */
    private fun body(colour: Int) = text("", Design.Type.BODY, colour).apply { lineHeight = (Design.Type.lineHeight(Design.Type.BODY) * dp).toInt() }

    /** R222: true while the right side shows rows of its own (choosing what a restore brings back) instead of a section's. */
    var custom = false; private set
    /** R222: shows [items] on the right under [heading]; the section on the left stays as it is. B goes back to the section. */
    fun showItems(heading: String, items: List<Item>, note: String = "") {
        custom = true; fill(heading, items, note, emptyMap())
    }

    /** Shows section [i]; its rows are built fresh so every value is the real one. */
    fun show(i: Int) {
        section = i.coerceIn(0, sections.size - 1)
        custom = false
        paintTabs()
        val s = sections[section]
        fill(s.name, s.items, s.note, s.groups)
    }

    private fun fill(heading: String, items: List<Item>, note: String, groups: Map<String, String>) {
        val s = Section(heading, 0, items, note)
        title.text = s.name
        list.removeAllViews(); rows.clear(); groupStarts.clear()
        // R330 (Emre: the scrolled list "cuts the top of the thimble logo"): About's app header takes the heading's place and stays
        // put; only the rows under it scroll
        val about = !custom && heading == "About"
        title.visibility = if (about) View.GONE else View.VISIBLE; aboutTop.visibility = if (about) View.VISIBLE else View.GONE
        // R139: every row is built; one that doesn't apply right now is only hidden, so showing it later moves nothing else
        var waiting: String? = null
        for (it in s.items) {
            // R309: a heading waits for the first row of its group that shows (Groups heads New group while there are none)
            groups[it.key]?.let { g -> waiting = g }
            // R223 (Emre: "Next group of rows"): a small heading over each group, like History's "Recently closed"; 24 above it
            // (none over the first), 8 under it to its first row
            (if (it.shown()) waiting else null)?.let { g -> waiting = null; list.addView(text(g, Design.Type.BODY, Look.TEXT, true).apply { tag = GROUP; lineHeight = (Design.Type.lineHeight(Design.Type.BODY) * dp).toInt() },
                LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { marginStart = (Design.Space.L * dp).toInt(); bottomMargin = (Design.Space.S * dp).toInt(); topMargin = if (list.childCount == 0) 0 else (GROUP_GAP * dp).toInt() }) }
            val r = row(it); if (it.shown() && list.childCount > 0 && list.getChildAt(list.childCount - 1).tag == GROUP) groupStarts += r; r.visibility = if (it.shown()) View.VISIBLE else View.GONE; if (it.shown()) rows += r; list.addView(r, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = (Design.Space.S * dp).toInt() }) }
        if (s.note.isNotEmpty()) { foot.text = s.note; (foot.parent as? android.view.ViewGroup)?.removeView(foot); list.addView(foot, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = (Design.Space.L * dp).toInt(); marginStart = (Design.Space.L * dp).toInt() }) }
        scroll.top()
    }

    /** R127: the section list is where you start. The section you're on has a soft fill; while the list itself has the
     *  focus it also gets the Pine ring every focused thing in Thimble has. */
    private fun paintTabs() {
        val inList = tabs.any { it.isFocused }
        // R134 (R129-S): the part you're in is bright, the other part steps back
        // R209: the side you are not in steps back, but stays readable: at 0.70 its quietest words are 4.6 : 1 on the page (0.45 gave 2.6 : 1)
        if (::leftCol.isInitialized) { leftCol.alpha = if (inList || findFocus() == null) 1f else RESTING; rightCol.alpha = if (inList) RESTING else 1f }
        tabs.forEachIndexed { k, t ->
            val on = k == section; val lit = on && t.isFocused
            (t.findViewWithTag<View>("go"))?.visibility = if (lit) View.VISIBLE else View.INVISIBLE
            // R219: the chosen section has the same ring as every chosen thing in Thimble (3, it was 2) on the same fill (Look.LIT)
            t.background = if (!on) null else if (lit) android.graphics.drawable.GradientDrawable().apply {
                setColor(Look.LIT); cornerRadius = Design.Corner.M * dp; setStroke((Look.RING * dp).toInt(), Look.PINE)
            } else android.graphics.drawable.LayerDrawable(arrayOf(
                android.graphics.drawable.GradientDrawable().apply { setColor(Look.SURFACE); cornerRadius = Design.Corner.M * dp },
                android.graphics.drawable.GradientDrawable().apply { setColor(Look.PINE); cornerRadius = Design.Corner.pill(STRIPE_W) * dp })).apply {
                    // the Pine stripe: "you're in this section" (Emre's pick, R210). 4 wide, 24 high, 4 in from the edge, 8 before the icon
                    setLayerSize(1, (STRIPE_W * dp).toInt(), (Design.Size.ICON * dp).toInt()); setLayerGravity(1, Gravity.START or Gravity.CENTER_VERTICAL); setLayerInsetLeft(1, (Design.Space.XS * dp).toInt())
                }
            (t.findViewWithTag<TextView>("t")).setTextColor(if (on) Look.TEXT else Look.MUTED)
            (t.findViewWithTag<Glyph>("g")).apply { color = if (on) Look.PINE_TEXT else Look.MUTED; invalidate() }
        }
    }

    /** R330: About's top: Thimble's icon, its name and what it is, and the version in a small pill. Words only, never chosen. */
    private fun aboutHead(): View = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        setPadding(0, 0, (Design.Space.L * dp).toInt(), 0)
        addView(android.widget.ImageView(context).apply { setImageDrawable(context.applicationInfo.loadIcon(context.packageManager)) },
            LinearLayout.LayoutParams((HEAD_ICON * dp).toInt(), (HEAD_ICON * dp).toInt()))
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(text("Thimble", Design.Type.HEADING, Look.TEXT, true))
            addView(text("A browser made for controllers", Design.Type.BODY, Look.MUTED), LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = (Design.Space.XS * dp).toInt() })
        }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = (Design.Space.L * dp).toInt() })
        if (host.version.isNotEmpty()) addView(text("Version ${host.version}", Design.Type.BODY, Look.MUTED).apply {
            gravity = Gravity.CENTER; setPadding((Design.Space.M * dp).toInt(), 0, (Design.Space.M * dp).toInt(), 0)
            background = android.graphics.drawable.GradientDrawable().apply { setColor(Look.SURFACE); cornerRadius = Design.Corner.pill(PILL_H) * dp }
        }, LinearLayout.LayoutParams(WRAP_CONTENT, (PILL_H * dp).toInt()).apply { marginStart = (Design.Space.L * dp).toInt() })
    }

    /** R223: where LT ([step] -1) or RT (+1) goes from the row [from]: the next group's first row, or back to this group's
     *  first row (LT inside a group). Past the last group it comes round to the first, and the other way. A section without
     *  groups has one: its first row, and RT goes to the last row. */
    fun jump(from: View, step: Int): View? {
        val i = rows.indexOf(from); if (i < 0 || rows.isEmpty()) return rows.firstOrNull()
        val starts = groupStarts.map { rows.indexOf(it) }.filter { it >= 0 }.ifEmpty { listOf(0) }
        val stops = if (groupStarts.isEmpty()) listOf(0, rows.size - 1).distinct() else starts
        val to = if (step > 0) stops.firstOrNull { it > i } ?: stops.first() else stops.lastOrNull { it < i } ?: stops.last()
        return rows.getOrNull(to)?.takeIf { it !== from }
    }
    /** R223: the heading over [row], when it starts a group. */
    fun headingOver(row: View): View? { val k = list.indexOfChild(row); return list.getChildAt(k - 1)?.takeIf { it.tag == GROUP } }

    /** The section's own row in the list on the left. */
    fun tab(i: Int = section): View = tabs[i]
    fun isTab(v: View?) = v != null && v in tabs
    /** Called when the focus moves, so the bright part follows you. */
    fun zoneChanged() = paintTabs()

    /** R139: a row came or went (Open with follows Button icons). Only that row appears or hides; the rest stay exactly where they are. */
    fun refreshShown() {
        if (visibility != View.VISIBLE) return
        rows.clear()
        for (k in 0 until list.childCount) {
            val r = list.getChildAt(k); val it = r.tag as? Item ?: continue
            val on = it.shown(); if (on) rows += r
            val want = if (on) View.VISIBLE else View.GONE
            if (r.visibility != want) r.visibility = want
        }
    }

    private fun row(it: Item): View {
        val ctl = Control(context, it)
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            // R219: corner 16 like every card in the app (was 14); at least a control and its 12 above and below high (64, was 68)
            background = Look.row(dp, Design.Corner.L); minimumHeight = ((CTL_H + 2 * Design.Space.M) * dp).toInt()
            setPadding((Design.Space.L * dp).toInt(), (Design.Space.M * dp).toInt(), (Design.Space.L * dp).toInt(), (Design.Space.M * dp).toInt())
            isFocusable = true; isFocusableInTouchMode = true; defaultFocusHighlightEnabled = false; tag = it
            setOnClickListener { _ -> press(this) }
            setOnFocusChangeListener { v, _ -> refresh(v) }          // the chosen option turns Pine the moment you land on the row
            // R279 (testers: a touch "selects the next button index", and "it always selects the button first"): a touch on an
            // option picks that option at once; a touch elsewhere on the row lands on it (and flips a switch or presses a button)
            val row = this
            setOnTouchListener(tapper { x, y -> requestFocus(); touched(row, ctl, x, y) })
            val words = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                val head = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                    addView(text(host.title(it.key) ?: it.title, Design.Type.TITLE, Look.TEXT, true))
                    if (it.kind == ADDON) host.addOn(it.addOn).second?.let { v -> addView(text(v, Design.Type.BODY, Look.MUTED), LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginStart = (Design.Space.S * dp).toInt() }) }
                }
                addView(head)
                val said = host.hint(it.key) ?: it.hint
                if (said.isNotEmpty()) addView(body(Look.MUTED).apply { text = inline.spanned(said) }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = (Design.Space.XS * dp).toInt() })
            }
            // R26 rule: a wide choice sits on its own line under the words, so the words never get squeezed into a column
            // the right column's inner width: the screen less the page's sides, the left column, the line and its gaps, the row's paddings
            val room = Screen.w(context) - (2 * sideGap + leftW + Design.Space.S + Design.Size.HAIRLINE + sideGap + 2 * Design.Space.L) * dp
            // R279 (tester: "always putting these option menus below the description"): every choice, steps and colour row puts its
            // control under the words, so they all line up; switches, buttons and plain values stay on the right
            val wide = it.kind == CHOICE || it.kind == STEPS || it.kind == SWATCH || ctl.want() > room * 0.45f
            if (it.kind == CHIPS) {
                // R222: the chips sit under the words: ticks for what goes in, crosses for what never does
                orientation = LinearLayout.VERTICAL; gravity = Gravity.START
                addView(words, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
                addView(ChipRow(context, (Design.Space.XS * dp).toInt()).apply {
                    it.options.forEach { n -> addView(chip(n, true)) }; it.never.forEach { n -> addView(chip(n, false)) }
                }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = (Design.Space.S * dp).toInt() })
            } else if (wide) {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.START
                addView(words, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
                // R244: never wider than the column: a choice with more options than fit shows the chosen one and its neighbours
                addView(ctl, LinearLayout.LayoutParams(ctl.want().coerceAtMost(room.toInt().coerceAtLeast((SWITCH_W * dp).toInt())), (CTL_H * dp).toInt()).apply { topMargin = (Design.Space.M * dp).toInt() })
            } else {
                if (it.icon != 0) addView(android.widget.ImageView(context).apply { setImageResource(it.icon) },
                    LinearLayout.LayoutParams((ROW_ICON * dp).toInt(), (ROW_ICON * dp).toInt()).apply { marginEnd = (Design.Space.L * dp).toInt() })
                addView(words, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
                if (it.trail >= 0) addView(Glyph(context, it.trail).apply { color = Look.MUTED },
                    LinearLayout.LayoutParams((Design.Size.ICON_S * dp).toInt(), (Design.Size.ICON_S * dp).toInt()).apply { marginStart = (Design.Space.XL * dp).toInt() })
                else if (it.kind != INFO || it.value.isNotEmpty()) addView(ctl, LinearLayout.LayoutParams(ctl.want(), (CTL_H * dp).toInt()).apply { marginStart = (Design.Space.XL * dp).toInt() })
            }
        }
    }

    /** R222: one chip: 24 high, a pill, a 16 tick (Pine) or cross (quiet) 4 in, the name at 12, 8 after it. */
    private fun chip(name: String, inside: Boolean) = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        background = android.graphics.drawable.GradientDrawable().apply { setColor(Look.SURFACE); cornerRadius = Design.Corner.pill(CHIP_H) * dp }
        setPadding((Design.Space.XS * dp).toInt(), 0, (Design.Space.S * dp).toInt(), 0); minimumHeight = (CHIP_H * dp).toInt()
        addView(Glyph(context, if (inside) Glyph.CHECK else Glyph.CLOSE).apply { color = if (inside) Look.PINE_TEXT else Look.MUTED }, LinearLayout.LayoutParams((Design.Size.ICON_XS * dp).toInt(), (Design.Size.ICON_XS * dp).toInt()))
        addView(text(name, Design.Type.CAPTION, if (inside) Look.TEXT else Look.MUTED), LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginStart = (Design.Space.XS * dp).toInt() })
    }

    /** R279: a tap (a touch that didn't move far): [act] runs when the finger lifts, so a scroll never picks anything. */
    private fun tapper(act: (Float, Float) -> Unit) = object : View.OnTouchListener {
        var dx = 0f; var dy = 0f; var live = false
        val slop = android.view.ViewConfiguration.get(context).scaledTouchSlop
        override fun onTouch(v: View, e: android.view.MotionEvent): Boolean {
            when (e.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> { dx = e.x; dy = e.y; live = true; v.isPressed = true }
                android.view.MotionEvent.ACTION_MOVE -> if (kotlin.math.hypot(e.x - dx, e.y - dy) > slop) { live = false; v.isPressed = false }
                android.view.MotionEvent.ACTION_UP -> { v.isPressed = false; if (live) { live = false; act(e.x, e.y) } }
                android.view.MotionEvent.ACTION_CANCEL -> { live = false; v.isPressed = false }
            }
            return true
        }
    }
    private fun tapper(act: () -> Unit) = tapper { _, _ -> act() }

    /** R279: a tap at ([x], [y]) on [row]: on its control, the option under the finger; anywhere else, a switch flips and a
     *  button presses, while a choice only gets the focus (so a stray touch on the words never changes anything). */
    private fun touched(row: View, ctl: Control, x: Float, y: Float) {
        val it = row.tag as? Item ?: return
        val l = ctl.left.toFloat(); val t = ctl.top.toFloat()
        val onCtl = x >= l && x <= l + ctl.width && y >= t - Design.Space.S * dp && y <= t + ctl.height + Design.Space.S * dp
        when (it.kind) {
            INFO, CHIPS -> return
            ACTION, TOGGLE, ADDON -> press(row)
            else -> if (onCtl) { val n = ctl.at(x - l); if (n != null && n != current(it)) { host.set(it.key, n.coerceIn(0, it.count - 1)) }; refresh(row) }
        }
    }

    private fun current(it: Item): Int = when (it.kind) {
        ADDON -> if (host.addOn(it.addOn).first) 1 else 0
        INFO, ACTION, CHIPS -> 0
        else -> host.value(it.key)
    }

    /** Left or right on a row: one step, stopping at the ends. Returns false when nothing changed. */
    fun step(v: View, d: Int): Boolean {
        val it = v.tag as? Item ?: return false
        if (it.kind == INFO || it.kind == ACTION || it.kind == CHIPS) return false
        if (it.kind == TOGGLE || it.kind == ADDON) return false          // R127: switches change with A only; left goes back to the list
        val n = (current(it) + d).coerceIn(0, it.count - 1)
        if (n == current(it)) return false
        host.set(it.key, n); refresh(v); return true
    }

    /** A on a row: a switch flips, a choice moves to the next option (round from the last to the first). */
    fun press(v: View) {
        val it = v.tag as? Item ?: return
        when (it.kind) {
            INFO, CHIPS -> return
            ACTION -> host.action(it.key, v)
            ADDON -> host.toggleAddOn(it.addOn) { refresh(v) }
            TOGGLE -> { host.set(it.key, 1 - current(it)); refresh(v) }
            else -> { host.set(it.key, (current(it) + 1) % it.count); refresh(v) }
        }
    }

    private fun refresh(v: View) { (v as? LinearLayout)?.let { r -> (0 until r.childCount).map { r.getChildAt(it) }.filterIsInstance<Control>().forEach { it.invalidate() } } }

    /** The value side of a row, drawn: segments, steps, a switch, colour dots or a quiet value. */
    private inner class Control(context: Context, val item: Item) : View(context) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private val r = RectF()
        /** R279: where each option was drawn last ([lefts], [rights], [index]), and the "more this way" ends, for touch. */
        private val hits = ArrayList<FloatArray>()
        /** The option under [x] (in the control's own coordinates), or null. */
        fun at(x: Float): Int? {
            when (item.kind) {
                CHOICE -> { hits.firstOrNull { x >= it[0] && x < it[1] }?.let { return it[2].toInt() }
                    // the ‹ › ends: one step that way
                    val v = current(item); return if (x < (hits.firstOrNull()?.get(0) ?: 0f)) v - 1 else if (x >= (hits.lastOrNull()?.get(1) ?: width.toFloat())) v + 1 else null }
                STEPS -> { val bw = STEP_W * dp; val gap = Design.Space.XS * dp; val all = item.count * bw + (item.count - 1) * gap
                    if (x > all + gap) return null
                    return (x / (bw + gap)).toInt().coerceIn(0, item.count - 1) }
                SWATCH -> { val i = ((x / dp - CTL_H / 2f) / Design.Size.TILE + 0.5f).toInt(); return i.coerceIn(0, item.count - 1) }
            }
            return null
        }
        private val clip = android.graphics.Path()
        private fun font(size: Float, colour: Int, bold: Boolean) = p.apply {
            textSize = size * resources.displayMetrics.scaledDensity; color = colour; textAlign = Paint.Align.CENTER
            typeface = if (bold) Typeface.create(Typeface.DEFAULT, 600, false) else Typeface.DEFAULT; style = Paint.Style.FILL
        }
        /** R262: the room each side of a word. 20 when there's space; on a narrow column (4:3) it shrinks evenly, down to 16
         *  (still clear of the arrows), before options start to wait off the ends. */
        private var pad = SEG_PAD
        private fun segW(s: String) = font(Design.Type.BODY, 0, false).measureText(s) + 2 * pad * dp
        /** R219: the steps: bars 8 wide and 20 high, 4 apart. The arrow room in front of the count is the gap to the bars (8 when resting). */
        private fun stepsW() = item.count * STEP_W * dp + (item.count - 1) * Design.Space.XS * dp
        /** The count ("10 of 10") with room for an arrow and a 4 gap on both sides, so the right arrow is never cut off (it was, until lab 327). */
        private fun labelRoom() = font(Design.Type.BODY, 0, true).measureText("${item.count} of ${item.count}") + 2 * (Design.Space.XS + ARROW + 1f) * dp
        /** ‹ › at either side of the chosen option while it is being changed: left and right change it now. */
        fun chevrons(c: Canvas, l: Float, rr: Float, cy: Float, colour: Int = android.graphics.Color.WHITE) {
            val k = ARROW_H * dp; p.style = Paint.Style.STROKE; p.strokeWidth = Design.Size.RING_S * dp; p.strokeCap = Paint.Cap.ROUND; p.color = colour
            val path = android.graphics.Path()
            path.moveTo(l + k * .8f, cy - k); path.lineTo(l, cy); path.lineTo(l + k * .8f, cy + k)
            path.moveTo(rr - k * .8f, cy - k); path.lineTo(rr, cy); path.lineTo(rr - k * .8f, cy + k)
            c.drawPath(path, p); p.style = Paint.Style.FILL
        }

        fun want(): Int = when (item.kind) {
            CHOICE -> { pad = SEG_PAD; (item.options.sumOf { segW(it).toDouble() } + 2 * SEG_IN * dp).toInt() }
            STEPS -> (stepsW() + STEPS_GAP * dp + labelRoom()).toInt()
            TOGGLE, ADDON -> (SWITCH_W * dp).toInt()
            SWATCH -> (((item.count - 1) * Design.Size.TILE + CTL_H) * dp).toInt()
            // R222: a button: the A badge 8 in, the verb, 16 after it (R221-A)
            ACTION -> (Design.Space.S * dp + inline.richWidth("{A}", font(Design.Type.BODY, 0, true)) + Design.Space.S * dp + font(Design.Type.BODY, 0, true).measureText(item.value) + Design.Space.L * dp).toInt()
            CHIPS -> 0
            else -> (font(Design.Type.BODY, 0, false).measureText(item.value) + Design.Space.XS * dp).toInt()
        }

        override fun onDraw(c: Canvas) {
            val h = height.toFloat(); val w = width.toFloat(); val cy = h / 2f
            val on = (parent as? View)?.isFocused == true
            val edit = on            // R139: the chosen row changes with left and right, so it shows its arrows
            val v = current(item)
            when (item.kind) {
                ACTION -> {
                    r.set(0f, 0f, w, h); p.color = if (on) Look.PINE else Look.RAISED; c.drawRoundRect(r, h / 2f, h / 2f, p)
                    val f = font(Design.Type.BODY, if (on) Look.INK else Look.TEXT, true); f.textAlign = Paint.Align.LEFT
                    val base = cy - (f.ascent() + f.descent()) / 2f
                    val x = inline.drawRich(c, "{A}", Design.Space.S * dp, base, f)
                    c.drawText(item.value, x + Design.Space.S * dp, base, f)
                }
                CHOICE -> {
                    r.set(0f, 0f, w, h); p.color = Look.SURFACE; c.drawRoundRect(r, h / 2f, h / 2f, p)
                    // R262: more options than the column has room for (4:3, a narrow window): show only whole options round the chosen
                    // one, never half a word (R244 slid the row and cut "DuckDuckGo" off). The gaps shrink to 16 first; a small ‹ or ›
                    // at the pill's end says more options wait that way. Left and right still step through all of them.
                    val n = item.options.size
                    val tw = item.options.map { font(Design.Type.BODY, 0, false).measureText(it) }
                    fun need(a: Int, b: Int, pd: Float): Float {
                        var t = 2 * SEG_IN * dp + (if (a > 0) EDGE * dp else 0f) + (if (b < n - 1) EDGE * dp else 0f)
                        for (i in a..b) t += tw[i] + 2 * pd * dp
                        return t
                    }
                    var a = v; var b = v; var grew = true
                    while (grew) { grew = false
                        if (b < n - 1 && need(a, b + 1, SEG_MIN) <= w) { b++; grew = true }
                        if (a > 0 && need(a - 1, b, SEG_MIN) <= w) { a--; grew = true }
                    }
                    val lead = if (a > 0) EDGE * dp else 0f; val tail = if (b < n - 1) EDGE * dp else 0f
                    var words = 0f; for (i in a..b) words += tw[i]
                    pad = ((w - 2 * SEG_IN * dp - lead - tail - words) / (2 * (b - a + 1)) / dp).coerceIn(SEG_MIN, SEG_PAD)
                    val used = need(a, b, pad) - 2 * SEG_IN * dp - lead - tail
                    var x = SEG_IN * dp + lead + ((w - 2 * SEG_IN * dp - lead - tail) - used) / 2f
                    hits.clear()
                    for (i in a..b) { val s = item.options[i]
                        val sw = tw[i] + 2 * pad * dp
                        hits += floatArrayOf(x, x + sw, i.toFloat())
                        if (i == v) { r.set(x, SEG_IN * dp, x + sw, h - SEG_IN * dp); p.color = if (on) Look.PINE else Look.RAISED; c.drawRoundRect(r, r.height() / 2f, r.height() / 2f, p) }
                        // R244: ink on Pine, as on every other Pine button (white on Pine measured 3.3 to 1; ink is 5.6)
                        val f = font(Design.Type.BODY, if (i == v) (if (on) Look.INK else Look.TEXT) else Look.MUTED, i == v)
                        c.drawText(s, x + sw / 2f, cy - (f.ascent() + f.descent()) / 2f, f)
                        if (edit && i == v) chevrons(c, x + CHEV_IN * dp, x + sw - CHEV_IN * dp, cy, Look.INK)
                        x += sw
                    }
                    // the "more this way" marks: one quiet arrow each, centred in its 16 at the pill's end
                    val k = ARROW_H * dp; p.style = Paint.Style.STROKE; p.strokeWidth = Design.Size.RING_S * dp; p.strokeCap = Paint.Cap.ROUND; p.color = Look.MUTED
                    if (a > 0) { val ax = SEG_IN * dp + (EDGE * dp - ARROW * dp) / 2f + ARROW * dp
                        c.drawLine(ax, cy - k, ax - ARROW * dp, cy, p); c.drawLine(ax - ARROW * dp, cy, ax, cy + k, p) }
                    if (b < n - 1) { val ax = w - SEG_IN * dp - (EDGE * dp - ARROW * dp) / 2f - ARROW * dp
                        c.drawLine(ax, cy - k, ax + ARROW * dp, cy, p); c.drawLine(ax + ARROW * dp, cy, ax, cy + k, p) }
                    p.style = Paint.Style.FILL
                }
                STEPS -> {
                    val bw = STEP_W * dp; val gap = Design.Space.XS * dp; val bh = Design.Size.ICON_S * dp
                    for (i in 0 until item.count) {
                        val x = i * (bw + gap); r.set(x, cy - bh / 2f, x + bw, cy + bh / 2f)
                        p.color = if (i <= v) (if (on) Look.PINE else Look.MUTED) else Look.SURFACE; c.drawRoundRect(r, Design.Corner.ICON * dp, Design.Corner.ICON * dp, p)
                    }
                    // R303 (Emre: "looks a little bit crammed"): the count starts a clear gap after the bars, always in the same place,
                    // with its arrows around it (the left arrow used to touch the last bar)
                    val f = font(Design.Type.BODY, Look.TEXT, true); f.textAlign = Paint.Align.LEFT
                    val g = Design.Space.XS * dp; val start = item.count * (bw + gap) - gap + STEPS_GAP * dp
                    val words = "${v + 1} of ${item.count}"; val tx = start + (ARROW + 1f) * dp + g
                    c.drawText(words, tx, cy - (f.ascent() + f.descent()) / 2f, f)
                    if (edit) chevrons(c, start, tx + f.measureText(words) + g + ARROW * dp, cy)
                }
                TOGGLE, ADDON -> {
                    val tw = SWITCH_W * dp; val th = SWITCH_H * dp; r.set(w - tw, cy - th / 2f, w, cy + th / 2f)
                    p.color = if (v == 1) Look.PINE else Look.RAISED; c.drawRoundRect(r, th / 2f, th / 2f, p)
                    val kx = if (v == 1) r.right - th / 2f else r.left + th / 2f
                    p.color = if (v == 1) android.graphics.Color.WHITE else Look.MUTED; c.drawCircle(kx, cy, th / 2f - Design.Space.XS * dp, p)
                }
                SWATCH -> {
                    if (edit) { r.set(0f, 0f, w, h); p.color = Look.SURFACE; c.drawRoundRect(r, h / 2f, h / 2f, p) }
                    item.colours.forEachIndexed { i, col ->
                        // R219: dots 36 apart, the first and last on the pill's round ends' centres: a 24 dot, round the chosen one a 2 ring 3 away,
                        // which leaves 3 between the ring and the pill's edge (17 inside 20)
                        val cx = (CTL_H / 2f + i * Design.Size.TILE) * dp
                        p.style = Paint.Style.FILL; p.color = col; c.drawCircle(cx, cy, Design.Size.ICON * dp / 2f, p)
                        if (i == v) { p.style = Paint.Style.STROKE; p.strokeWidth = Design.Size.RING_S * dp; p.color = if (on) Look.PINE_TEXT else Look.TEXT; c.drawCircle(cx, cy, (Design.Size.ICON / 2f + 3f + Design.Size.RING_S / 2f) * dp, p); p.style = Paint.Style.FILL }
                    }
                }
                else -> { val f = font(Design.Type.BODY, Look.MUTED, false); f.textAlign = Paint.Align.RIGHT; c.drawText(item.value, w, cy - (f.ascent() + f.descent()) / 2f, f) }
            }
        }
    }

    companion object {
        /** R303: the gap between the steps' bars and their count. */
        const val STEPS_GAP = Design.Space.L
        /** R330: About's own sizes: the app icon at the top, the version pill, the other app's icon in its row. */
        const val HEAD_ICON = Design.Size.CONTROL; const val PILL_H = 32f; const val ROW_ICON = 48f
        const val CHOICE = 0; const val STEPS = 1; const val TOGGLE = 2; const val SWATCH = 3; const val INFO = 4; const val ADDON = 5; const val ACTION = 6; const val CHIPS = 7
        /** R222: a chip in a CHIPS row (24 high, a pill). */
        const val CHIP_H = Design.Size.ICON
        /** R222: seven sections (Backup joined) fill the column exactly when they touch: 16 + 48 + 16 + 7 × 48 = 416 of the
         *  Odin's 437. Only the chosen one has a fill, so no gap is ever seen; at 4 apart the last one's ring was cut off. */
        const val SECTION_GAP = 0f
        /** R223: above a group's heading: this and the row's own 8 under it make 24 (Space.XL). */
        const val GROUP_GAP = Design.Space.L
        const val GROUP = "group"
        /** R209: how far the side you are not in steps back. Measured: Muted words at this strength are 4.6 : 1 on the page. */
        const val RESTING = Design.Dim.RESTING
        // section glyphs, kept here so Glyph's own list stays the menu's
        /** R219, Settings' own sizes (dp), all on the rulebook's grid. */
        /** R244: the sections' column on a window under 700 wide, and under 520 (icons only: a section's 16, its icon, its 16). */
        const val LEFT_NARROW = 184f; const val LEFT_ICONS = 2 * Design.Space.L + Design.Size.ICON_S
        const val LEFT_W = 240f; const val HEAD_H = Design.Size.CONTROL; const val CTL_H = 40f; const val STRIPE_W = Design.Space.XS
        /** A choice: the pill's 4 inside its 40 (the chosen segment is a 32 pill in the 40 one, corners 16 in 20), 20 each side of a word. */
        const val SEG_IN = Design.Space.XS; const val SEG_PAD = 20f; const val SEG_MIN = Design.Space.L; const val EDGE = Design.Space.L
        /** The arrows sit 6 in from the chosen segment's ends: 2 inside its own 4 inset, clear of its curve. */
        const val CHEV_IN = SEG_IN + Design.Size.RING_S
        /** R219: 8, so ten bars, the count and its arrows fit beside the words with the hint on one line (measured on the Odin). */
        const val STEP_W = Design.Space.S; /** An arrow: 8 high (4 each way from its point), 3.2 deep. */
        const val ARROW_H = Design.Space.XS; const val ARROW = ARROW_H * 0.8f; const val SWITCH_W = Design.Size.CONTROL; const val SWITCH_H = 28f
        const val GLOBE = 18; const val PUZZLE = 19; const val GAMEPAD = 20; const val EYE = 21; const val INFO_G = 22; const val VOLUME_G = Glyph.VOLUME
    }
}
