package io.github.dakingeman.browserlab

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.Choreographer
import android.view.Gravity
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.EditText
import android.widget.Button
import android.widget.ScrollView
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.app.ActivityManager
import android.net.Uri
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Browser Lab: one screen that shows real websites and lets a controller steer them in three ways,
 * so the best way can be picked by feel. A test tool, not the browser itself.
 */
class MainActivity : Activity(), Choreographer.FrameCallback {

    private enum class Mode(val title: String, val sub: String) {
        FREE("1 · Free pointer", "The left stick moves a pointer"),
        MAGNET("2 · Magnetic pointer", "The pointer catches on links · the D-pad hops"),
        HOP("3 · Hop", "Stick or D-pad jumps from link to link")
    }

    /** Something on the page that can be pressed. Its box is in page pixels, or in screen pixels when it is stuck to the screen. */
    private class Target(var box: Box, val fixed: Boolean, val kind: Int, val block: Int, val part: Int = 0)    // part: a piece of a video's own controls (1 play, 2 time bar, 3 sound, 4 volume, 5 full screen)

    private lateinit var page: Page
    private var home = ASSET_HOME          // the start page, without its query
    private var practice = ASSET_HOME      // the steering practice page (the PC test tool's "home")
    private var playedLogo = false
    private lateinit var cover: FrameLayout
    private lateinit var launchLogo: LaunchLogo
    private var engineNote = ""
    private lateinit var overlay: SteerOverlay
    private lateinit var hints: PromptBar          // R115: the button strip (was a line of text)
    /** R279 (tester: the strip "won't go away" over a YouTube video): while a video plays or a page is full screen, the strip folds
     *  away and the page gets its room. A press shows this floating copy over the page for a moment instead, so the video never
     *  jumps; the menu, Settings and every panel still get their buttons. Pausing or leaving the video brings the strip back. */
    private lateinit var hintsFloat: PromptBar
    private var hintsFolded = false
    private var hintsPeekUntil = 0L
    private lateinit var buttonMap: ButtonMap      // R115: every button in this place, while ☰ is held
    private var mapDownAt = 0L
    private var litSince = 0L; private var litWas = -1
    private lateinit var tune: Tune
    private var vibrator: Vibrator? = null
    private var dp = 1f
    private var mode = Mode.MAGNET

    // what the sticks and triggers say right now
    private var lx = 0f; private var ly = 0f; private var rx = 0f; private var ry = 0f
    private var hatX = 0f; private var hatY = 0f
    private var ltHeld = false; private var rtHeld = false
    private var keyDir: Dir? = null
    private var keyTap: Dir? = null                 // a D-pad press that may already be over before the next frame looks
    private var lastTriggerAt = 0L
    private var lastHoverAt = 0L
    private var hoverNudge = 1f
    private var barShownAt = 0L; private var barFocus = -1
    private var deadPush = 0f; private var stuckFromY = 0; private var stuckLogged = false

    // the pointer, in screen pixels of the page area. While the page scrolls it travels with the page, so it can leave the screen.
    private var px = 0f; private var py = 0f
    private var homeX = 0f; private var homeY = 0f  // the last spot on screen the pointer was steered to
    private var anchored = false                    // riding along with the page right now
    private var anchorX = 0f; private var anchorY = 0f
    private var lastUseAt = 0L
    private var scrollRestAt = 0L                   // R154: the last moment the right stick (or its jump) was moving the page
    private var sleeping = false                    // a finger touched the screen: pointer and frame stay away until the controller is used
    private var fade = 1f
    private var restFade = 1f
    private var headX = 0f; private var headY = 0f  // which way the pointer was last steered

    // which reading of the page the targets come from, and which of them the page is watching for us
    private var gen = 0
    private var trackSent = -2; private var trackGen = -1

    // test hooks: stick values sent from the PC, and how even the frames were while scrolling
    private var simUntil = 0L
    private var simLx = 0f; private var simLy = 0f; private var simRx = 0f; private var simRy = 0f
    private var refresh = 60f
    private var statFrames = 0; private var statTime = 0f; private var statWorst = 0f; private var statLate = 0
    private var pointerPlaced = false
    private var stickActive = false
    private var holdTime = 0f                       // seconds the left stick has been at a full push
    private var pushTime = 0f                       // seconds it has been pushed at all
    private var maxL = 1f; private var maxR = 1f    // the longest reading each stick has given: 1 for a round stick, up to 1.41 for a square one
    private val morph = Morph()                     // the pointer ring flowing into the frame around a link and back
    private val spring = SpringMorph()              // R100: the same with weight (Tune: Highlight motion B and C)
    private val snapL = Snapback(); private val snapR = Snapback()
    private var bounceL = false
    private val pushBins = IntArray(10)             // how far the left stick is usually pushed (frames per tenth of its travel)
    private var hzNote = ""
    private var snapT = -1f
    private var snapFromX = 0f; private var snapFromY = 0f; private var snapToX = 0f; private var snapToY = 0f

    // links and buttons on the page
    private var targets: List<Target> = emptyList()
    private var boxes: List<Box> = emptyList()      // the same targets, where they are on screen this frame
    private var catchable: List<Box> = emptyList()  // the same, with videos and very big things left out
    private var focus = -1
    private var scale = 0f                          // screen pixels per page unit, from the last reading
    private var innerScroll = false                 // the pointer is over something that scrolls by itself (a list, a pop-up)
    private var fixedLayer = false                  // the pointer is over something stuck to the screen
    private var queryPending = false
    private var lastQueryAt = 0L
    private var lastQueryStart = 0L
    private var dirty = true

    // scrolling
    private var posX = 0f; private var posY = 0f
    private val glide = Glide()                     // the right stick's scroll speed, smoothed
    private var latch: ScrollOn? = null             // what this push of the right stick scrolls; kept until the stick rests or turns
    private var latchSideways = false               // the push it was chosen for led sideways
    private var pickId = 0
    private var pushHeld = 0f                       // seconds the right stick has been pushed all the way
    private var seenSX = 0; private var seenSY = 0  // to notice when the page moved for any reason (a finger, the page itself)
    private var scrollMovedAt = 0L
    private var needRead = false
    private var restSince = 0L
    private var innerCan = 0                        // which ways the list under the pointer can still move (1 up, 2 down, 4 left, 8 right)
    private var innerMoving = false
    private var stale = false                       // a list moved inside the page: link places are out of date until the page is read again
    private var staleAt = 0L
    private var aimed = true                        // the pointer was put where it is on purpose (not carried there by the page)
    private var pushStuck = false
    private var stuckFor = 0f
    private var wasScrolling = false
    private var jumpT = -1f                         // the jump to the top or bottom, 0..1 while it runs
    private var jumpFrom = 0f; private var jumpTo = 0f
    private var jumpEdge = 0; private var edgeAt = 0L
    // R119: the scroll bar. railMarkY: S3's "where you were" (screen pixels down the page), -1 when there is none
    private var railLastY = -1f; private var railMovedAt = 0L
    private var railChipText = ""; private var railChipAt = 0L
    private var railMarkY = -1f; private var railMarkAt = 0L; private var railGoalY = -1f
    // R120: a mark on a page (hold the right stick): the page opens there next time
    private var rsDownAt = 0L; private var rsHeld = false
    private var railNote = ""; private var railNoteAt = 0L
    private var pinKey = ""; private var pinCss = -1f
    private var wasOnPin = false; private var pinHintKey = ""
    private var frameCalmUntil = 0L      // R123: a new tab or another tab: the frame appears in place, it never slides over from the last one
    private var reopenAfterLoad = false
    private var markVeilAt = 0L          // R121: a marked page is loading behind the veil; it lifts once the page sits at the mark
    private val marks by lazy { getSharedPreferences("marks", MODE_PRIVATE) }
    private var hopScroll = 0f
    private var pendingDir: Dir? = null
    private var pendingSince = 0L
    private var lastStuckHintAt = 0L

    // held directions
    private var heldDir: Dir? = null
    private var stickDir: Dir? = null
    private var nextRepeatAt = 0L
    private var repeatGap = 150L

    // sliders: the one that left and right belong to right now
    private var sliderBox: Box? = null
    /** A slider you have taken hold of with A: only then do left and right change it. Otherwise they move past it,
     *  so the parts beside it (a video's volume, the next setting) can always be reached. Kept as the slider's page spot. */
    private var grabBox: Box? = null; private var grabPart = 0

    private var aDown = false
    private var bDownAt = 0L; private var bHeld = false
    private var xDownAt = 0L; private var xHeld = false
    private var xNextAt = 0L             // R124: X is still held after closing a tab: when the next one closes
    private var rsArmed = false          // R124: the stick was at rest when it was pressed: only then can a hold set a mark
    private var railNoteY = -1f; private var railNotePin = false; private var railNoteIcon = 0; private var railNoteBadge = false
    private var coverSince = 0L; private var coverSawStart = false
    private lateinit var shelf: LinearLayout
    private lateinit var sink: View
    /** R151: the screen's main layer (page, menu, panels); hold-A menus sit on top of it. */
    private lateinit var stageHost: FrameLayout
    private lateinit var hold: android.widget.ImageView
    /**
     * R136: a Page tools change loads the page again. Instead of the page going blank and building itself up, a picture of it
     * stays on screen until the new page has drawn, then the picture fades away (0.26 s) and the change is simply there.
     * A change that needs no reload (dark pages on) cross-fades the same way.
     */
    private var holdAt = 0L
    /** R137: the card that asked for the reload says so while it happens; a thin Pine line along the top follows the loading. */
    private var holdTag: String? = null
    private lateinit var loadLine: View
    private var loadShown = 0f
    private fun loadLineFrame() {
        val g = page as? GeckoPage ?: return
        if (holdAt == 0L) return
        val want = (g.progress / 100f).coerceIn(0.08f, 0.92f)
        loadShown += (want - loadShown) * 0.18f                      // eases towards how far the page has loaded
        if (loadLine.visibility != View.VISIBLE) { loadLine.visibility = View.VISIBLE; loadLine.alpha = 1f; loadShown = 0.08f }
        loadLine.scaleX = loadShown
    }
    /**
     * R272 (R264 idea, Emre: "I guess A?"): a tab that let go of its memory (or slept since Thimble started) loads again when you
     * come back to it. Its last picture (the one its card in the menu shows) stays on screen until the page has drawn, instead
     * of a dark screen for about two seconds. Test switch thimble.test/restpic/0 or 1 turns it off and on, to compare.
     */
    private var restHold = false
    private var restDoneAt = 0L           // R272: when the woken page finished loading; the picture lifts once it is drawn and back at its spot
    private var restPicOn = true
    private fun first0() = launchAt != 0L || cover.visibility == View.VISIBLE
    private fun restPicture(g: GeckoPage) {
        if (!restPicOn || calm || isStart(g.url)) return
        val t0 = SystemClock.uptimeMillis()
        val b = g.url?.let { TabPics.getNow(picKey(it)) } ?: return
        // R272: only a picture of this screen's shape (a picture from another screen size would look stretched)
        val vw = page.view.width; val vh = page.view.height
        if (vw <= 0 || vh <= 0 || kotlin.math.abs(b.width.toFloat() / b.height - vw.toFloat() / vh) > 0.02f) { Log.i(TAG, "rest picture: skipped, other shape ${b.width}x${b.height}"); return }
        hold.animate().cancel(); hold.setImageBitmap(b); hold.alpha = 1f; hold.visibility = View.VISIBLE
        // R272: the picture is the tab, so the tab-switch dip must not darken it
        veil.animate().cancel(); veil.alpha = 0f; veilFrom = 0L
        holdAt = SystemClock.uptimeMillis(); restHold = true; restDoneAt = 0L
        Log.i(TAG, "rest picture: shown while ${hostOf(g.url)} loads again (read in ${SystemClock.uptimeMillis() - t0} ms)")
        // R272: the small picture shows at once; the full-size one replaces it a moment later, so the text is sharp
        val at = holdAt
        TabPics.getFull(picKey(g.url ?: return)) { full -> if (full == null) return@getFull
            if (!restHold || holdAt != at || kotlin.math.abs(full.width.toFloat() / full.height - vw.toFloat() / vh) > 0.02f) return@getFull
            hold.setImageBitmap(full); Log.i(TAG, "rest picture: sharp one in after ${SystemClock.uptimeMillis() - at} ms") }
    }
    /** R272: the picture goes the moment you do something (scroll, a button, a finger), so it never stands in for the live page. */
    private fun liftRest(why: String) {
        if (!restHold) return
        restHold = false; restDoneAt = 0L; (page as? GeckoPage)?.wakeY = -1
        Log.i(TAG, "rest picture: lifted early ($why)"); releaseHold(0L)
    }
    private fun holdPage(tag: String? = null, then: () -> Unit) {
        val g = page as? GeckoPage
        if (g == null || isStart(page.url) || calm) { then(); return }
        holdTag = tag
        g.snapshot { b ->
            if (b != null) { hold.animate().cancel(); hold.setImageBitmap(b); hold.alpha = 1f; hold.visibility = View.VISIBLE; holdAt = SystemClock.uptimeMillis()
                hold.postDelayed({ if (holdAt != 0L && SystemClock.uptimeMillis() - holdAt >= 3900L) releaseHold(0L) }, 4000L) }
            then()
        }
    }
    /** Called once a change is done: if it loaded nothing again (it applied live), the picture lets go after a moment. */
    private fun holdSettle() { val g = page as? GeckoPage ?: return; if (holdAt != 0L && g.reloadedAt < holdAt) releaseHold(220L) }
    private fun releaseHold(after: Long) {
        if (holdAt == 0L) return
        holdAt = 0L
        if (holdTag != null) { holdTag = null; fillShelfIfOpen() }      // the card shows its setting again
        if (loadLine.visibility == View.VISIBLE) { loadLine.animate().cancel(); loadLine.animate().scaleX(1f).setDuration(Design.Motion.STANDARD).withEndAction { loadLine.animate().alpha(0f).setDuration(Design.Motion.STANDARD).withEndAction { loadLine.visibility = View.GONE; loadLine.scaleX = 0f }.start() }.start() }
        hold.animate().cancel()
        hold.animate().alpha(0f).setStartDelay(after).setDuration(Design.Motion.SLOW).setInterpolator(Design.Motion.ARRIVE)
            .withEndAction { hold.visibility = View.GONE; hold.setImageDrawable(null) }.start()
    }

    /**
     * R137: Back and Forward are dimmed and stepped over when there is nowhere to go, like Page tools' unusable cards. If the
     * highlight was on one that just ran out, it moves to the other first (or the address), so it never lands on nothing.
     */
    private fun navState() {
        val back = addrRow.findViewWithTag<View>("back") ?: return; val fwd = addrRow.findViewWithTag<View>("forward") ?: return
        val canB = page.canGoBack(); val canF = page.canGoForward()
        fun set(v: View, can: Boolean, other: View, otherCan: Boolean) {
            v.alpha = if (can) 1f else 0.38f
            if (!can && v.isFocused && shelf.visibility == View.VISIBLE) choose(if (otherCan) other else address)
            v.isFocusable = can; v.isFocusableInTouchMode = can
        }
        set(back, canB, fwd, canF); set(fwd, canF, back, canB)
        if (shelf.visibility == View.VISIBLE) (if (narrowMenu) 1 else 0).let { gi -> groups.getOrNull(gi)?.let { r -> if (r.isNotEmpty() && r.any { it === back || it === fwd || it === address }) { groups[gi] = addrRowViews() } } }
    }

    /** R136: before a list is rebuilt, the choice waits out of sight; the rebuild then puts it back. Nothing lights up in between. */
    private fun park() { val f = window.currentFocus; if (f != null && f !== sink) sink.requestFocus() }
    private lateinit var address: EditText
    private lateinit var shelfList: LinearLayout
    private var shelfDownloads = false
    private var shelfFilledAt = 0L
    private var shownDownloads = -1
    private val darkOff = HashSet<String>()
    private var aX = 0f; private var aY = 0f; private var aTime = 0L
    private var labelUntil = 0L
    private var lastFrame = 0L
    private var running = false

    /** R153: when this launch began, for the launch timing lines in the log. */
    private var launchAt = 0L
    override fun attachBaseContext(base: android.content.Context) { super.attachBaseContext(Lab.wrap(base)) }

    /** R244: how wide the window is, as the layouts see it: 0 narrow (under 520), 1 middling (under 700), 2 wide. */
    private fun widthClass(): Int = (Screen.w(this) / resources.displayMetrics.density).let { if (it < 520f) 0 else if (it < 700f) 1 else 2 }
    private var builtFor = -1
    /** A phone turned round, or a split screen dragged: when the window changes its width class the screen is built again for it. */
    override fun onConfigurationChanged(c: android.content.res.Configuration) {
        super.onConfigurationChanged(c)
        window.decorView.post { if (builtFor >= 0 && widthClass() != builtFor && !isFinishing) { Log.i(TAG, "window changed its width class: building the screen again"); intent = Intent(Intent.ACTION_MAIN); recreate() } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        launchAt = SystemClock.uptimeMillis()
        GeckoPage.launchT0 = android.os.Process.getStartUptimeMillis()      // test only (R154): the timeline starts when the app's process does
        super.onCreate(savedInstanceState)
        labWake()
        GeckoPage.mark("Thimble’s screen starting")
        // R127, R286 (Emre: "2. A"): a crash is written down (addresses and paths taken out), and the next start offers to copy it
        val crashFile = java.io.File(filesDir, CrashNote.FILE)
        if (crashFile.exists()) { crashWaiting = try { crashFile.readText() } catch (_: Exception) { null }; crashWaiting?.lines()?.take(40)?.forEach { Log.e(TAG, "last crash: $it") }; crashFile.delete() }
        val before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { th, e ->
            try {
                val t = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm 'UTC'", java.util.Locale.ROOT).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }.format(java.util.Date())
                crashFile.writeText(CrashNote.report(appVersion(), Build.VERSION.RELEASE ?: "", "${Build.MANUFACTURER} ${Build.MODEL}", t, Log.getStackTraceString(e)))
                Log.e(TAG, "crash", e)
            } catch (_: Throwable) {}
            before?.uncaughtException(th, e)
        }
        dp = resources.displayMetrics.density
        builtFor = widthClass()
        morph.unit = dp; spring.unit = dp
        vibrator = getSystemService(Vibrator::class.java)
        tune = Tune(getSharedPreferences("tune", MODE_PRIVATE))
        ApkHelp.isTv = packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_LEANBACK)      // R283: TV builds only for TVs
        // R282: what Android's autofill does for Thimble's pages (shown, hidden, nothing to offer), for the log
        if (Build.VERSION.SDK_INT >= 26) runCatching { getSystemService(android.view.autofill.AutofillManager::class.java)?.registerCallback(object : android.view.autofill.AutofillManager.AutofillCallback() {
            override fun onAutofillEvent(view: View, virtualId: Int, event: Int) { Log.i(TAG, "autofill event: box $virtualId ${when (event) { EVENT_INPUT_SHOWN -> "offer shown"; EVENT_INPUT_HIDDEN -> "offer hidden"; EVENT_INPUT_UNAVAILABLE -> "nothing to offer"; else -> "event $event" }}") }
        }) }
        // R279 (I4): Pure black is read before anything is built, so every surface is made in it; the window's own ground too
        Look.black = blackPretend ?: (tune["black"] == 1); LocalServer.black = Look.black
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Look.BASE))
        Pad.choice = tune["icons"]; Pad.swapAB = tune["abswap"] == 1; Pad.apply()
        val hz = fastestScreen()
        if (hz > 0f) refresh = hz

        mode = Mode.values()[tune["steer"]]
        LocalServer.start(assets)
        LocalServer.gamePrefs = getSharedPreferences("game", MODE_PRIVATE)      // R308: Thread the needle's best scores
        LocalServer.onSound = { c -> runOnUiThread { Sounds.Cue.values().firstOrNull { it.name == c }?.let { if (inGame()) play(it) } } }
        LocalServer.readerPrefs = getSharedPreferences("reader", MODE_PRIVATE)      // R231: your place in each article
        page = if (tune["engine"] == 0) GeckoPage(this, events, BG) else WebPage(this, events, BG)
        (page as? GeckoPage)?.startUrlFor = { startUrl() }
        (page as? GeckoPage)?.desktopFor = { k, p -> Sites.desktop(this, k, p) }
        (page as? GeckoPage)?.ownColours = { h -> h in darkOff }
        home = if (page is GeckoPage) LocalServer.start else ASSET_HOME
        practice = if (page is GeckoPage) LocalServer.home else ASSET_HOME
        (page as? GeckoPage)?.let { it.useFinger = tune["scrollway"] == 0; it.useGlide = tune["scrollway"] == 2 }
        darkOff.addAll(getSharedPreferences("dark", MODE_PRIVATE).getStringSet("off", emptySet()) ?: emptySet())
        engineNote = page.engineName

        overlay = SteerOverlay(this)
        overlay.tune = tune
        hzNote = if (hz > 0f) "${hz.roundToInt()} Hz" else ""
        val sticks = getSharedPreferences("sticks", MODE_PRIVATE)
        maxL = sticks.getFloat("maxL", 1f).coerceIn(1f, 1.42f); maxR = sticks.getFloat("maxR", 1f).coerceIn(1f, 1.42f)
        overlay.tuneNote = hzNote
        applyLook()
        buildShelf()
        val stage = FrameLayout(this).also { stageHost = it }.apply {
            // R136: an invisible place to park the choice while a list is rebuilt, so it never passes through another button on the way
            addView(View(this@MainActivity).apply { isFocusable = true; isFocusableInTouchMode = true; defaultFocusHighlightEnabled = false; sink = this }, FrameLayout.LayoutParams(1, 1))
            addView(page.view, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            // R136: a picture of the page held over it while it loads again after a Page tools change, then faded away
            addView(android.widget.ImageView(this@MainActivity).apply { scaleType = android.widget.ImageView.ScaleType.FIT_XY; visibility = View.GONE; isClickable = false; hold = this }, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            // R323 (Emre: "could we maybe include a subtle blur"): a soft copy of the page behind quick search, see quickBlurIn
            addView(android.widget.ImageView(this@MainActivity).apply { scaleType = android.widget.ImageView.ScaleType.FIT_XY; visibility = View.GONE; isClickable = false; alpha = 0f; quickBlur = this }, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            // R105c: a quick soft dip over the page when a tab closes or opens, so the change never hard-cuts
            addView(View(this@MainActivity).apply { setBackgroundColor(BG); alpha = 0f; isClickable = false }.also { veil = it }, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            // the launch cover: Thimble's base colour over the engine while it starts, so its first blank frames never show.
            // It lifts once the start page has painted; the start page itself begins in the same colour and fades in (R94).
            cover = buildCover()
            addView(cover, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            // R158: the panel reaches 6 dp below the screen, so its outline's bottom edge is off screen (the page showed through it)
            addView(shelf, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM).apply { bottomMargin = -(SHELF_SINK * dp).toInt() })
            addView(buildHistory(), FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            addView(buildDownloads(), FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            addView(buildSettings(), FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            // R156 (Emre: quick search "blends into the background page"): the page dims behind it, and the bar sits just above
            // the keyboard, riding up with it (any keyboard: Android says how tall it is); with no keyboard on screen it waits at the bottom
            quickScrim = View(this@MainActivity).apply { setBackgroundColor(Look.SCRIM); visibility = View.GONE; alpha = 0f; isClickable = true; setOnClickListener { closeQuick() } }
            addView(quickScrim, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            addView(buildQuickOpts(), FrameLayout.LayoutParams((QUICK_W * dp).toInt().coerceAtMost((Screen.w(this@MainActivity) * 0.9f).toInt()), (Design.Size.CONTROL * dp).toInt(), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = ((QUICK_H + Design.Space.L + Design.Space.S) * dp).toInt() })
            // R230 (R229-H-A): suggestions while you type, in the same place, growing upwards
            addView(buildSug(), FrameLayout.LayoutParams((QUICK_W * dp).toInt().coerceAtMost((Screen.w(this@MainActivity) * 0.9f).toInt()), WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = ((QUICK_H + Design.Space.L + Design.Space.S) * dp).toInt() })
            shotFlash = View(this@MainActivity).apply { setBackgroundColor(android.graphics.Color.WHITE); visibility = View.GONE; alpha = 0f }
            addView(shotFlash, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            addView(buildFindBar(), FrameLayout.LayoutParams(WRAP_CONTENT, (Design.Size.ROW * dp).toInt(), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = (Design.Space.L * dp).toInt() })
            addView(buildPartBar(), FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = (Design.Space.L * dp).toInt() })
            addView(buildQuick(), FrameLayout.LayoutParams((QUICK_W * dp).toInt().coerceAtMost((Screen.w(this@MainActivity) * 0.9f).toInt()), WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = (Design.Space.L * dp).toInt() })
            // R134 (R129-M2): a thin Dusk line along the top while you're in a private tab.
            // R138: it sits under the loading line and is a calm track (45 %), so a load still shows plainly across it in the lifted Dusk.
            // R139: solid Dusk with the dark edge (readable on any page); while a page loads it steps back to a faint track and the
            // loading line fills it in the same Dusk, so when the load ends the two meet and the line is simply whole again
            addView(View(this@MainActivity).apply { background = Look.topLine(dp, Look.DUSK); visibility = View.GONE; duskLine = this }, FrameLayout.LayoutParams(MATCH_PARENT, ((SteerOverlay.LOAD_H + Design.Size.HAIRLINE) * dp).toInt(), Gravity.TOP))
            addView(this@MainActivity.overlay, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            // R137: a thin Pine line along the top while a Page tools change loads the page again
            addView(View(this@MainActivity).apply { background = Look.topLine(dp, Look.PINE); pivotX = 0f; scaleX = 0f; visibility = View.GONE; loadLine = this }, FrameLayout.LayoutParams(MATCH_PARENT, ((SteerOverlay.LOAD_H + Design.Size.HAIRLINE) * dp).toInt(), Gravity.TOP))
            addView(TabPill(this@MainActivity).also { pill = it }, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = ((Design.Space.L - TabPill.ROOM) * dp).toInt() })      // 16 dp from the top of the screen to the pill (drawn 2 dp inside its view)
            addView(buildNoteBar(), FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.BOTTOM or Gravity.START).apply { leftMargin = (Design.Space.L * dp).toInt(); bottomMargin = (Design.Space.L * dp).toInt() })
            addView(buildTourBar(), FrameLayout.LayoutParams((TOUR_W * dp).toInt(), WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = (Design.Space.L * dp).toInt() })
        }
        hints = PromptBar(this, getSharedPreferences("prompts", MODE_PRIVATE))
        hintSwap()          // R234: Resting has its own buttons where the menu's would be
        buttonMap = ButtonMap(this).apply { elevation = SHEET_Z * dp }      // above the menu, History and quick search
        stage.addView(buttonMap, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(BG)
            addView(stage, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(hints, LinearLayout.LayoutParams(MATCH_PARENT, (PromptBar.HEIGHT * dp).toInt()))     // one height, always (R224: 40, was 42)
        }
        hintsFloat = PromptBar(this, getSharedPreferences("prompts", MODE_PRIVATE), counts = false).apply { alpha = 0f; visibility = View.INVISIBLE; elevation = NOTE_Z * dp }
        stage.addView(hintsFloat, FrameLayout.LayoutParams(MATCH_PARENT, (PromptBar.HEIGHT * dp).toInt(), Gravity.BOTTOM))
        // R98b: the window lays out edge to edge, so when the keyboard brings up Android's navigation strip the page is not
        // pushed up by its 24 dp (measured: page 983 -> 928 px for one frame each time, the squash in build 36's recording).
        if (Build.VERSION.SDK_INT >= 30) window.setDecorFitsSystemWindows(false)
        // R244, test only: the pretended handheld's screen sits in the middle of this one, black around it
        if (Lab.on && Lab.dpi > 0) { window.decorView.setBackgroundColor(android.graphics.Color.BLACK)
            setContentView(root, FrameLayout.LayoutParams(Lab.w, Lab.h, Gravity.CENTER)) } else
        setContentView(root)
        // R110 hard rule: Android's own "focused" wash is never drawn (it lit the whole screen when a panel itself got chosen).
        // Three locks: the theme turns it off for everything, this turns it off on whatever gets chosen, and focusGuard moves on from a bare panel.
        window.decorView.viewTreeObserver.addOnGlobalFocusChangeListener { _, f -> focusGuard(f) }
        SiteIcons.dir = java.io.File(cacheDir, "icons")
        TabPics.dir = java.io.File(filesDir, "tabpics")
        TabPics.changed = { if (shelf.visibility == View.VISIBLE) invalidateAll(tabStrip) }
        SiteIcons.changed = { pill.invalidate(); if (shelf.visibility == View.VISIBLE) invalidateAll(tabStrip); if (quick.visibility == View.VISIBLE && !quickFind && quickName == null) showEngine() }
        SiteIcons.want(engineHosts[tune["search"].coerceIn(0, 3)])      // R127: the search engine icon for quick search
        // lab check (R98b): every size change of the window, the page and the hint bar goes to the log, so a resize can't hide
        window.decorView.addOnLayoutChangeListener { v, l, t, r, b, ol, ot, or_, ob -> if (b - t != ob - ot) Log.i(TAG, "size decor ${b - t} (was ${ob - ot})") }
        page.view.addOnLayoutChangeListener { v, l, t, r, b, ol, ot, or_, ob -> if (b - t != ob - ot || t != ot) Log.i(TAG, "size page $t..$b (was $ot..$ob)") }
        hints.addOnLayoutChangeListener { v, l, t, r, b, ol, ot, or_, ob -> if (b - t != ob - ot || t != ot) Log.i(TAG, "size hints $t..$b (was $ot..$ob)") }
        // R98: the window never shrinks for the keyboard. A shrinking window makes Firefox stretch its last picture for a
        // frame and redraw (the flicker and the up-and-down shake in Emre's recording). Instead the keyboard lies over the
        // page; the menu rides up with it, frame by frame with the keyboard's own animation, and the page is told how much
        // is covered, so the box being typed in is kept in view.
        if (Build.VERSION.SDK_INT >= 30) {
            root.setWindowInsetsAnimationCallback(object : android.view.WindowInsetsAnimation.Callback(DISPATCH_MODE_CONTINUE_ON_SUBTREE) {
                // Android hands over the keyboard's END position before its animation starts; acting on it put the menu at
                // the top for one frame (R98b, frame 395 of build 38's recording). While the keyboard moves, only its own
                // animation steps move the menu.
                override fun onPrepare(a: android.view.WindowInsetsAnimation) { if (a.typeMask and WindowInsets.Type.ime() != 0) imeMoving = true }
                override fun onProgress(ins: WindowInsets, run: MutableList<android.view.WindowInsetsAnimation>): WindowInsets { keyboardAt(ins.getInsets(WindowInsets.Type.ime()).bottom, false); return ins }
                override fun onEnd(a: android.view.WindowInsetsAnimation) { if (a.typeMask and WindowInsets.Type.ime() != 0) imeMoving = false; root.rootWindowInsets?.let { keyboardAt(it.getInsets(WindowInsets.Type.ime()).bottom, true) } }
            })
            root.setOnApplyWindowInsetsListener { v, ins -> if (!imeMoving) keyboardAt(ins.getInsets(WindowInsets.Type.ime()).bottom, true); v.onApplyWindowInsets(ins) }
        }

        // The page holds Android's "focus" from the start. Otherwise the first D-pad key after a touch is swallowed by
        // Android itself (it uses that key to hand focus to something) and the press does nothing.
        page.view.requestFocus()
        // R126: Settings that act from the start: tracker blocking, and a fresh history when that is asked for
        // R366 (Emre: clearing should really clear): a fresh history also empties the start page's "Pick up where you left off" cards
        // and Recently closed, which still showed where you had been. Your open tabs stay.
        if (tune["wipe"] == 1) try { history.clear(); getSharedPreferences("recent", MODE_PRIVATE).edit().putString("list", "[]").apply(); (page as? GeckoPage)?.forgetClosed() } catch (_: Exception) { }
        applyTracking()
        if (page is GeckoPage) playedLogo = true          // the launch cover plays the logo; the start page shows it still
        // R150: opening straight onto the tab you were on: the cover is plain graphite (no start page outline, no logo) and
        // lifts the moment that page has drawn, so the start page never shows in between
        if (page is GeckoPage && tune["open"] == 0 && (page as GeckoPage).resumesOnPage()) { resumeCover = true; skeleton.visibility = View.GONE; launchLogo.visibility = View.GONE
            // R153: the picture of that page, if it's the same page, from the very first frame
            val want = (page as GeckoPage).resumeUrl()
            if (want != null && want == getSharedPreferences("tabs", MODE_PRIVATE).getString("snapUrl", null) && snapFile.exists())
                try { android.graphics.BitmapFactory.decodeFile(snapFile.path)?.let { b -> snapView?.setImageBitmap(b); snapView?.visibility = View.VISIBLE; Log.i(TAG, "launch: showing the picture of the page you were on") } } catch (_: Exception) { } }
        // R222 (R221-C): a fresh install (no tabs ever written) asks once whether you've used Thimble before
        val freshInstall = !getSharedPreferences("tabs", MODE_PRIVATE).contains("list") && !getSharedPreferences("backup", MODE_PRIVATE).getBoolean("welcomed", false)
        if (page is GeckoPage) (page as GeckoPage).startWithTabs(startUrl(), tune["open"] == 0) else page.load(startUrl())
        // R234: tabs you haven't opened for a while go to Resting, once the start is over
        cover.postDelayed({ tidyTabs() }, 4000L)
        // R272: a practice page left from a tour that never finished (Thimble was closed during it) goes, quietly
        cover.postDelayed({ (page as? GeckoPage)?.let { g -> for (k in g.tabCount - 1 downTo 0) if (g.tabCount > 1 && g.tabUrl(k)?.let { it.startsWith("http://127.0.0.1:") && it.contains("/tour.html") } == true) g.closeTabAt(k, remember = false) } }, Design.Motion.SLOW)
        // R278 (Emre: asking "Used Thimble before?" makes no sense to someone opening Thimble for the very first time): a fresh
        // install goes straight to the welcome card. Only when a Thimble backup is already on the device does it offer to bring it back
        if (freshInstall) cover.postDelayed({ firstStart() }, 3500L)
        reopenSettingsAt?.let { k -> reopenSettingsAt = null; stageHost.postDelayed({ settingsAgainAt(k) }, 300L) }
        // R154 (Emre: something in the middle was lit at once when Thimble opened): nothing is lit until you reach for it
        cover.postDelayed({ if (cover.visibility == View.VISIBLE && cover.alpha == 1f) { if (launchAt != 0L) { Log.i(TAG, "launch: cover lifts at the 3 s limit (the page is still loading)"); launchAt = 0L }; liftCover(0L) } }, 3000L)   // never stuck: lifts by 3 s whatever happens
        if (page !is GeckoPage) cover.visibility = View.GONE
        else launchLogo.startedAt = SystemClock.uptimeMillis()   // the logo plays here, from the first frame
        testHook(intent)
        linkHook(intent)
        (page.view as? QuietGeckoView)?.preIme = { e -> startPreIme(e) }      // R232: suggestions under the start page box
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); labWake(); testHook(intent); linkHook(intent) }
    // R265, test builds only: opening Browser Lab from the PC switches the Odin's screen on (it sleeps after 30 minutes, even on the
    // charger), and keeps it on while tests arrive; 10 minutes after the last one it may sleep again as usual. Never in a release build.
    private val labSleep = Runnable { window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); Log.i(TAG, "lab: screen may sleep again") }
    private fun labWake() {
        if (!Lab.on) return
        try {
            if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
            val pm = getSystemService(POWER_SERVICE) as android.os.PowerManager
            if (!pm.isInteractive) {
                @Suppress("DEPRECATION") pm.newWakeLock(android.os.PowerManager.SCREEN_BRIGHT_WAKE_LOCK or android.os.PowerManager.ACQUIRE_CAUSES_WAKEUP or android.os.PowerManager.ON_AFTER_RELEASE, "thimble:labwake").acquire(5000L)
                Log.i(TAG, "lab: screen woken")
            }
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            window.decorView.removeCallbacks(labSleep); window.decorView.postDelayed(labSleep, 10 * 60_000L)
        } catch (e: Exception) { Log.i(TAG, "lab: wake failed $e") } }

    /**
     * R228 (R227-A, Emre: links from other apps open in a new tab): a link sent to Thimble by Android (Open with, Thimble as the
     * default browser, Share, a web search). It opens in a new tab, or in the tab that already has it. Handled once.
     */
    private fun linkHook(i: Intent?) {
        if (i == null || i.getBooleanExtra("thimble.done", false) || i.hasExtra("url")) return   // "url": the test tool's own steps
        val u = when (i.action) {
            Intent.ACTION_VIEW -> i.dataString?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
            Intent.ACTION_SEND -> i.getStringExtra(Intent.EXTRA_TEXT)?.let { t -> Regex("https?://\\S+").find(t)?.value ?: t.trim().takeIf { it.isNotEmpty() }?.let { searchUrl(it) } }
            Intent.ACTION_WEB_SEARCH -> i.getStringExtra(android.app.SearchManager.QUERY)?.trim()?.takeIf { it.isNotEmpty() }?.let { searchUrl(it) }
            else -> null
        } ?: return
        i.putExtra("thimble.done", true)
        Log.i(TAG, "link from another app (${i.action?.substringAfterLast('.')}): ${u.take(80)}")
        closeShelf(); if (hist.visibility == View.VISIBLE) closeHistory(); if (dlUp()) closeDownloads(); if (settings.visibility == View.VISIBLE) closeSettings()
        openTab(u, apps = false)          // you chose Thimble for it: it never bounces back to an app
    }

    /**
     * R228 (R227-B, Emre's tabs had the Guardian, IKEA and Obtainium open three times each): [u] opens in a new tab, unless a tab
     * already has it; then Thimble goes to that tab and a note offers a second one. [apps]: a site with its own app opens there.
     */
    private fun openTab(u: String, apps: Boolean = true, background: Boolean = false) {
        val g = page as? GeckoPage
        if (apps && openInApp(u) { openTab(u, apps = false, background = background) }) return
        val at = g?.findOpen(u) ?: -1
        if (g != null && at >= 0) {
            if (!background && at != g.tabIndex) { g.showTab(at); showTabs() }
            alreadyNote(at, u); return
        }
        if (background && g != null) { g.openInBackground(u); pill.showTabs(tabList(g), secAt(g)); return }
        if (page.newTab(u)) showTabs() else page.load(u)
    }
    private fun alreadyNote(at: Int, u: String) {
        val g = page as? GeckoPage ?: return
        postNote(Note("open", "${SystemClock.uptimeMillis()}", "Already open", g.tabTitle(at), question = true, yes = "Open another", no = "Keep one",
            oneTap = true, hosts = listOf(hostOf(u))) { yes -> if (yes) { if (page.newTab(u)) showTabs() } })
    }

    /** R228 (R227-G): what the user last asked to keep in Thimble after an app took it (so "Open here" doesn't bounce again). */
    private var stayHere: String? = null
    /** R228: a note to show when Thimble is in front again ("Opened in YouTube · Open here"). */
    private var backNote: Note? = null
    /**
     * R228 (R227-G): opens [u] in the app Android uses for that site (YouTube, Reddit, a shop's app…), only when the user has one
     * set for it: Android's "require a non-browser" rule never picks a browser or asks. A note names the app; Select brings the
     * page to Thimble instead ([here]). Settings › Browsing › Sites with their own app can keep everything in Thimble.
     */
    private fun openInApp(u: String, here: () -> Unit): Boolean {
        if (tune["applinks"] != 0 || Build.VERSION.SDK_INT < 30 || u == stayHere) return false
        val i = Intent(Intent.ACTION_VIEW, Uri.parse(u)).addCategory(Intent.CATEGORY_BROWSABLE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REQUIRE_NON_BROWSER)
        val ri = try { packageManager.queryIntentActivities(Intent(Intent.ACTION_VIEW, Uri.parse(u)).addCategory(Intent.CATEGORY_BROWSABLE), 0)
            .firstOrNull { it.activityInfo.packageName != packageName && packageManager.getLaunchIntentForPackage(it.activityInfo.packageName) != null && !isBrowser(it.activityInfo.packageName) } } catch (_: Exception) { null }
        val app = try { ri?.loadLabel(packageManager)?.toString() } catch (_: Exception) { null }
        // the app's own icon in the note's tile, like a downloaded app's (R166)
        val pic = try { ri?.loadIcon(packageManager)?.let { d -> android.graphics.Bitmap.createBitmap(96, 96, android.graphics.Bitmap.Config.ARGB_8888).also { b -> d.setBounds(0, 0, 96, 96); d.draw(android.graphics.Canvas(b)) } } } catch (_: Exception) { null }
        return try {
            startActivity(i)
            Log.i(TAG, "opened in an app ($app): ${u.take(80)}")
            // the note waits until you're back in Thimble (it would run out while the app is in front)
            backNote = Note("app", "${SystemClock.uptimeMillis()}", "Opened in ${app ?: "its app"}", hostOf(u), question = true, yes = "Open here", no = "Fine",
                oneTap = true, hosts = if (pic == null) listOf(hostOf(u)) else emptyList(), pic = pic) { yes -> if (yes) { stayHere = u; here() } }
            true
        } catch (_: android.content.ActivityNotFoundException) { false } catch (e: Exception) { Log.i(TAG, "app link: $e"); false }
    }
    /** An app that opens any web address (a browser), not one made for a site. */
    private fun isBrowser(pkg: String) = packageManager.queryIntentActivities(Intent(Intent.ACTION_VIEW, Uri.parse("https://thimble.invalid/")).addCategory(Intent.CATEGORY_BROWSABLE), 0)
        .any { it.activityInfo.packageName == pkg }

    /**
     * Test hooks, so a build can be checked on the Odin from the PC before it is handed over. They only steer this
     * test app: open a page, hold the sticks a certain way for a moment, switch the way of steering, write the state to the log.
     */
    private fun testHook(i: Intent?) {
        if (i == null) return
        // R244 (launch audit): these switches are for test builds only. In a release build they don't exist: another app or a web
        // page could otherwise send them (close tabs, forget history, open pages).
        if (!Lab.on) return
        // R264, test only: pretend Android's text size is bigger: https://thimble.test/font/1.3, and /font/off
        i.getStringExtra("url")?.takeIf { it.startsWith("https://thimble.test/font/") }?.let { u ->
            Lab.pretendFont(this, u.removePrefix("https://thimble.test/font/").toFloatOrNull() ?: 0f)
            Log.i(TAG, "pretend font ${Lab.font}"); intent = Intent(Intent.ACTION_MAIN); recreate(); return }
        // R244, test only: pretend to be another handheld: https://thimble.test/screen/1280x960@320, and /screen/off
        i.getStringExtra("url")?.takeIf { it.startsWith("https://thimble.test/screen/") }?.let { u ->
            val m = Regex("(\\d+)x(\\d+)@(\\d+)").find(u)
            if (m != null) Lab.pretend(this, m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt()) else Lab.pretend(this, 0, 0, 0)
            Log.i(TAG, "pretend screen ${Lab.w}x${Lab.h}@${Lab.dpi}"); intent = Intent(Intent.ACTION_MAIN); recreate(); return }
        if (i.getStringExtra("url") == "https://thimble.test/basics") { page.load(LocalServer.start.replace("start.html", "test-basics.html")); return }
        // R247, test only: the "didn't open" page as it looks for a cause: https://thimble.test/error/<kind>/<net>/<tries>
        i.getStringExtra("url")?.takeIf { it.startsWith("https://thimble.test/error/") }?.let { u -> val p = u.removePrefix("https://thimble.test/error/").split('/')
            (page as? GeckoPage)?.errorPreview(p.getOrElse(0) { "offline" }, p.getOrElse(1) { "wifioff" }, p.getOrElse(2) { "0" }.toIntOrNull() ?: 0); return }
        if (i.getStringExtra("url") == "https://thimble.test/media") { page.load(LocalServer.start.replace("start.html", "test-media.html")); return }
        // R261, test only: a page that asks for its location as it opens, with buttons for the microphone and notifications
        if (i.getStringExtra("url") == "https://thimble.test/perms") { page.load(LocalServer.start.replace("start.html", "test-perms.html")); return }
        // test only: show the launch cover again, still, for 4 s, to compare it with the start page under it
        if (i.getStringExtra("url") == "https://thimble.test/cover") {
            cover.animate().cancel(); cover.alpha = 1f; cover.visibility = View.VISIBLE; launchLogo.startedAt = 0L; coverLifting = true
            cover.postDelayed({ cover.visibility = View.GONE; coverLifting = false }, 4000L); return
        }
        // test only (R208): play the launch logo again in its place, to film it: https://thimble.test/launch
        if (i.getStringExtra("url") == "https://thimble.test/launch") {
            cover.animate().cancel(); cover.alpha = 1f; cover.visibility = View.VISIBLE; skeleton.visibility = View.VISIBLE; launchLogo.visibility = View.VISIBLE
            launchLogo.lines = 3; launchLogo.startedAt = SystemClock.uptimeMillis(); launchLogo.invalidate(); coverLifting = true
            cover.postDelayed({ launchLogo.startedAt = 0L; cover.visibility = View.GONE; coverLifting = false }, LaunchLogo.END + 1200L); return
        }
        // R243, test only: put the pointer at a spot on the screen: https://thimble.test/pointer/1230,650
        i.getStringExtra("url")?.takeIf { it.startsWith("https://thimble.test/pointer/") }?.let { u -> u.substringAfterLast('/').split(",").let { v -> px = v[0].toFloat(); py = v[1].toFloat(); dirty = true; Log.i(TAG, "test pointer $px,$py") }; return }
        // test only (R110): really hold a button, through the same path as the controller: https://thimble.test/hold/X/700
        i.getStringExtra("url")?.let { u -> if (u.startsWith("https://thimble.test/hold/")) {
            val parts = u.removePrefix("https://thimble.test/hold/").split("/")
            val keys = parts[0].split("+")
            val code = KeyEvent.keyCodeFromString("KEYCODE_BUTTON_${keys[0]}"); val ms = parts.getOrNull(1)?.toLongOrNull() ?: 700L
            val t0 = SystemClock.uptimeMillis()
            fun ev(action: Int, c: Int = code) = KeyEvent(t0, SystemClock.uptimeMillis(), action, c, 0, 0, -1, 0, 0, InputDevice.SOURCE_GAMEPAD)
            dispatchKeyEvent(ev(KeyEvent.ACTION_DOWN)); page.view.postDelayed({ dispatchKeyEvent(ev(KeyEvent.ACTION_UP)) }, ms)
            // R193: two buttons together (hold/SELECT+R1/2500): the second goes down 200 ms after the first and comes up 300 ms before it
            keys.getOrNull(1)?.let { k2 -> val c2 = KeyEvent.keyCodeFromString("KEYCODE_BUTTON_$k2")
                page.view.postDelayed({ dispatchKeyEvent(ev(KeyEvent.ACTION_DOWN, c2)) }, 200L); page.view.postDelayed({ dispatchKeyEvent(ev(KeyEvent.ACTION_UP, c2)) }, ms - 300L) }
            return
        } }
        // test only: close this tab, as holding X does (R105c)
        // test only (R170): https://thimble.test/tr/info, /tr/<from or auto>/<to>, /tr/original
        i.getStringExtra("url")?.takeIf { it.startsWith("https://thimble.test/tr/") }?.let { u -> (page as? GeckoPage)?.let { g -> val p = u.removePrefix("https://thimble.test/tr/").split("/")
            when { p[0] == "delete" && p.size > 1 -> org.mozilla.geckoview.TranslationsController.RuntimeTranslation.manageLanguageModel(org.mozilla.geckoview.TranslationsController.RuntimeTranslation.ModelManagementOptions.Builder().languageToManage(p[1]).operation(org.mozilla.geckoview.TranslationsController.RuntimeTranslation.DELETE).operationLevel(org.mozilla.geckoview.TranslationsController.RuntimeTranslation.LANGUAGE).build()).accept({ Log.i(TAG, "translate: deleted ${p[1]}") }, { e -> Log.i(TAG, "translate: delete failed $e") })
                p[0] == "reset" -> { trPrefs.edit().clear().apply(); trOffered.clear() }; p[0] == "info" -> g.translateInfo(); p[0] == "original" -> g.showOriginal(); p.size >= 2 -> g.translate(p[0].takeIf { it != "auto" }, p[1]) } }; return }
        // test only (R176): https://thimble.test/part/open, /part/probe, /part/reset
        i.getStringExtra("url")?.takeIf { it.startsWith("https://thimble.test/part/") }?.let { u -> when (val w = u.removePrefix("https://thimble.test/part/")) {
            "open" -> partOpen(); "snip" -> partOpen("snip"); "snipreset" -> page.call("SNIP_RESET", "") { r -> Log.i(TAG, "snip reset -> $r") }
            "reset" -> page.call("PART_RESET", "") { r -> Log.i(TAG, "part reset -> $r") }
            else -> page.call("PART_" + w.uppercase(), "") { r -> Log.i(TAG, "part $w -> $r") } }; return }
        if (i.getStringExtra("url") == "https://thimble.test/close") { closeTabAt(page.tabIndex); return }
        // test only (R159): every tab in the log, and closing one by its number (Claude cleans up its own test tabs)
        // test only (R209): takes Claude's own closed test tabs back out of Recently closed: /forgetclosed/<words in the address or title>
        i.getStringExtra("url")?.takeIf { it.startsWith("https://thimble.test/forgetclosed/") }?.let { u ->
            val arg = Uri.decode(u.substringAfter("/forgetclosed/")).lowercase()
            (page as? GeckoPage)?.let { g -> val n = g.closed.size; if (arg.length >= 4) g.closed.removeAll { (it.url ?: "").lowercase().contains(arg) || it.title.lowercase().contains(arg) }
                Log.i(TAG, "test forget closed '$arg': ${n - g.closed.size} gone, ${g.closed.size} left: " + g.closed.joinToString(" | ") { it.title.take(24) }) }
            return }
        // test only (R161): takes Claude's test visits back out of the start page and History: /forgethost/<host> or /forgeturl/<enc url>
        i.getStringExtra("url")?.takeIf { it.startsWith("https://thimble.test/forget") }?.let { u ->
            val arg = Uri.decode(u.substringAfter("/forget").substringAfter('/'))
            val byHost = u.startsWith("https://thimble.test/forgethost/")
            val keep = recent().filter { (k, _) -> if (byHost) hostOf(k) != arg.removePrefix("www.") else k != arg }
            val a = org.json.JSONArray(); keep.forEach { (k, t) -> a.put(JSONObject().put("u", k).put("t", t)) }
            getSharedPreferences("recent", MODE_PRIVATE).edit().putString("list", a.toString()).apply()
            if (byHost) { history.removeHost(arg); history.removeHost("www.$arg"); history.removeHost(arg.removePrefix("www.")) }
            else history.writableDatabase.delete("visits", "url = ?", arrayOf(arg))
            Log.i(TAG, "test forget $arg (start page now ${keep.size})")
            if (isStart(page.url)) page.load(startUrl()); return }
        if (i.getStringExtra("url") == "https://thimble.test/tablist") { (page as? GeckoPage)?.let { g -> for (k in 0 until g.tabCount) Log.i(TAG, "tab $k${if (k == g.tabIndex) "*" else ""} ${g.tabUrl(k)?.take(70)} | ${g.tabTitle(k).take(40)}") }; return }
        // test only (R269): Android's own timing of every frame Thimble draws (menus, pill, notes; not the page, which the engine draws):
        // /frames/start, then /frames/stop writes how many frames came and how many missed their moment
        i.getStringExtra("url")?.takeIf { it.startsWith("https://thimble.test/frames/") }?.let { u -> framesWatch(u.endsWith("/start")); return }
        // test only (R271): a private tab, exactly as the menu's + in Private opens one
        // R272, test only: the welcome card (and so the quick start and the tour) as a new user sees it
        i.getStringExtra("url")?.takeIf { it.startsWith("https://thimble.test/black/") }?.let { u -> blackPretend = u.endsWith("/1"); snapFile.delete(); Log.i(TAG, "pure black (test): $blackPretend"); intent = Intent(Intent.ACTION_MAIN); recreate(); return }
        // R279, test only: show the hint bar in another way for now, without touching the saved setting: https://thimble.test/hintsmode/0
        i.getStringExtra("url")?.takeIf { it.startsWith("https://thimble.test/hintsmode/") }?.let { u -> hintsTestMode = u.substringAfterLast('/').toIntOrNull()?.coerceIn(0, 3); Log.i(TAG, "hints mode (test): $hintsTestMode"); return }
        i.getStringExtra("url")?.takeIf { it.startsWith("https://thimble.test/playing/") }?.let { u -> playPretend = u.endsWith("/1"); Log.i(TAG, "playing (test): $playPretend"); return }
        // R286, test only: the update note as if GitHub had a newer Thimble (https://thimble.test/update/1.1), and a real crash (/crash)
        i.getStringExtra("url")?.takeIf { it.startsWith("https://thimble.test/update/") }?.let { u -> updateLook(Updates.Release(u.substringAfterLast('/'), "", listOf(ApkHelp.Item("https://thimble.invalid/thimble-${u.substringAfterLast('/')}.apk", "thimble.apk", "24.0 MB")))); return }
        i.getStringExtra("url")?.takeIf { it.startsWith("https://thimble.test/crashnote/") }?.let { u -> getSharedPreferences("update", MODE_PRIVATE).edit().putBoolean("gh", u.endsWith("/gh")).apply()
            crashWaiting = CrashNote.report(appVersion(), Build.VERSION.RELEASE ?: "", "${Build.MANUFACTURER} ${Build.MODEL}", "test", "java.lang.IllegalStateException: test crash (R289)\n\tat io.github.dakingeman.browserlab.MainActivity.test(MainActivity.kt:1)"); crashOffer(); return }
        // R289, test only: a careful note with two more waiting behind it (nothing happens when it is answered)
        i.getStringExtra("url")?.takeIf { it.startsWith("https://thimble.test/groupspretend/") }?.let { u ->
            groupsPretend = if (u.endsWith("/1")) listOf(Groups.Group("t1", "Tech", "code", mutableListOf("github.com", "stackoverflow.com", "xda-developers.com")),
                Groups.Group("t2", "Watch", "tv", mutableListOf("youtube.com")), Groups.Group("t3", "Guides", "scroll-text")) else null
            settingsAgainAt("grp_add"); return }
        i.getStringExtra("url")?.takeIf { it.startsWith("https://thimble.test/settingsat/") }?.let { u -> settingsAgainAt(u.substringAfterLast('/')); return }
        // R302, test only: why Thimble's sounds are on or off, and each sound once (https://thimble.test/soundinfo, /soundall)
        if (i.getStringExtra("url") == "https://thimble.test/restaway") { restAway.run(); return }      // test only (R304): as if away 3 minutes
        // test only (R305): how many tabs stay loaded, and what Thimble keeps on disk
        i.getStringExtra("url")?.takeIf { it.startsWith("https://thimble.test/livecap/") }?.let { u -> (page as? GeckoPage)?.liveCap = u.substringAfterLast('/').toIntOrNull() ?: -1; Log.i(TAG, "live cap ${u.substringAfterLast('/')}"); return }
        i.getStringExtra("url")?.takeIf { it.startsWith("https://thimble.test/tier/") }?.let { u -> val n = u.substringAfterLast('/').toIntOrNull() ?: -1
            getSharedPreferences("lab", MODE_PRIVATE).edit().putInt("tier", n).commit(); Log.i(TAG, "tier $n from the next start"); return }
        // test only (R305): Claude's test tabs: /perftabs/<n> opens n more (3 s apart), /perftabs/0 closes them all and takes their visits out again
        i.getStringExtra("url")?.takeIf { it.startsWith("https://thimble.test/perftabs/") }?.let { u -> val g = page as? GeckoPage ?: return; val n = u.substringAfterLast('/').toIntOrNull() ?: 0
            if (n > 0) { if (perfStart == 0L) { perfStart = System.currentTimeMillis(); perfRecent = getSharedPreferences("recent", MODE_PRIVATE).getString("list", "[]") }
                for (k in 0 until n) stageHost.postDelayed({ g.perfOpen(PERF_SITES[(g.perfCount()) % PERF_SITES.size]); Log.i(TAG, "perf tab ${g.perfCount()} open, ${g.loadedCount()} loaded, free ${freeMb()} MB") }, 3000L * k) }
            else { val gone = g.perfCloseAll()
                // R309: only the test tabs' own visits go (it took out everything since the test began, Emre's own browsing too)
                if (perfStart > 0L) { var d = 0; perfVisits.forEach { u -> d += history.writableDatabase.delete("visits", "at >= ? AND url = ?", arrayOf(perfStart.toString(), u)) }
                    // the start page's recent list: the test's pages leave it; your own stay, topped up from the list as it was before
                    val before = try { org.json.JSONArray(perfRecent ?: "[]").let { a -> (0 until a.length()).map { a.getJSONObject(it).optString("u") to a.getJSONObject(it).optString("t") } } } catch (_: Exception) { emptyList() }
                    val mine = recent().filter { it.first !in perfVisits }; val merged = (mine + before.filter { b -> b.first !in perfVisits && mine.none { it.first == b.first } }).take(12)
                    val a = org.json.JSONArray(); merged.forEach { (k, t) -> a.put(JSONObject().put("u", k).put("t", t)) }
                    perfVisits.clear(); getSharedPreferences("recent", MODE_PRIVATE).edit().putString("list", a.toString()).apply()
                    Log.i(TAG, "perf: $gone test tabs closed, $d test visits taken out, start page as before"); perfStart = 0L }
                fillShelfIfOpen() }
            return }
        // test only (R328): R327-A protections off or on for a before/after: /protect/off, /protect/on (back on at the next start)
        i.getStringExtra("url")?.takeIf { it.startsWith("https://thimble.test/protect/") }?.let { u -> val on = u.endsWith("/on")
            val st = GeckoPage.runtime(this).settings
            st.contentBlocking.setAntiTracking(if (on) GeckoPage.ANTI_TRACKING else org.mozilla.geckoview.ContentBlocking.AntiTracking.DEFAULT)
            st.contentBlocking.setBounceTrackingProtectionMode(if (on) 1 else 0); st.setGlobalPrivacyControl(on)
            Log.i(TAG, "test protect: " + (if (on) "on" else "off")); return }
        // test only (R328): the last page load times: /loads (and /loads/clear)
        i.getStringExtra("url")?.takeIf { it.startsWith("https://thimble.test/loads") }?.let { u ->
            synchronized(GeckoPage.loadTimes) { Log.i(TAG, "test loads: " + GeckoPage.loadTimes.joinToString(" ")); if (u.endsWith("/clear")) GeckoPage.loadTimes.clear() }
            return }
        // test only (R327): reads engine settings into the log: /prefs/<name>,<name>…
        i.getStringExtra("url")?.takeIf { it.startsWith("https://thimble.test/prefs/") }?.let { u ->
            val names = u.removePrefix("https://thimble.test/prefs/").split(",").filter { it.isNotBlank() }
            org.mozilla.geckoview.GeckoPreferenceController.getGeckoPrefs(names).accept({ l -> Log.i(TAG, "test prefs: " + l?.joinToString { "${it.pref}=${it.value} (default ${it.defaultValue})" }) }, { e -> Log.i(TAG, "test prefs failed: $e") })
            return }
        // test only (R323): takes Claude's own test games back out of the best scores: /gameforget/<from>/<to> (times in ms)
        i.getStringExtra("url")?.takeIf { it.startsWith("https://thimble.test/gameforget/") }?.let { u -> val p = u.removePrefix("https://thimble.test/gameforget/").split("/")
            val from = p.getOrNull(0)?.toLongOrNull() ?: return; val to = p.getOrNull(1)?.toLongOrNull() ?: Long.MAX_VALUE
            val gp = getSharedPreferences("game", MODE_PRIVATE)
            gp.all.keys.filter { it.startsWith("scores:") }.forEach { key -> val arr = try { org.json.JSONArray(gp.getString(key, "[]")) } catch (_: Exception) { return@forEach }
                val keep = org.json.JSONArray(); var gone = 0
                for (n in 0 until arr.length()) { val o = arr.getJSONObject(n); if (o.optLong("t") in from..to) gone++ else keep.put(o) }
                gp.edit().putString(key, keep.toString()).apply(); Log.i(TAG, "test game forget $key: $gone gone, left ${keep}") }
            return }
        // test only (R308): Thread the needle prototype in a test tab of Claude's own: /game/A, /game/B, /game/C or /game/all
        i.getStringExtra("url")?.takeIf { it.startsWith("https://thimble.test/game/") }?.let { u -> val g = page as? GeckoPage ?: return; val k = u.substringAfterLast('/')
            if (perfStart == 0L) { perfStart = System.currentTimeMillis(); perfRecent = getSharedPreferences("recent", MODE_PRIVATE).getString("list", "[]") }
            (if (k == "all") listOf("C", "B", "A") else listOf(k)).forEachIndexed { n, f -> stageHost.postDelayed({ g.perfOpen(LocalServer.start.replace("start.html", "game.html?feel=$f")) }, 1500L * n) }; Log.i(TAG, "game prototype $k"); return }
        // test only (R313): the test tab on screen as a computer sees it (never one of yours)
        if (i.getStringExtra("url")?.startsWith("https://thimble.test/testdesktop") == true) { (page as? GeckoPage)?.let { g -> g.perfDesktop = !i.getStringExtra("url")!!.endsWith("/0"); if (g.onPerfTab()) g.showDesktop(g.perfDesktop) }; return }
        // test only (R313): any address in a test tab of Claude's own, closed again with /perftabs/0 (https://thimble.test/testtab/<address>)
        i.getStringExtra("url")?.takeIf { it.startsWith("https://thimble.test/testtab/") }?.let { u -> val g = page as? GeckoPage ?: return
            if (perfStart == 0L) { perfStart = System.currentTimeMillis(); perfRecent = getSharedPreferences("recent", MODE_PRIVATE).getString("list", "[]") }
            val to = Uri.decode(u.removePrefix("https://thimble.test/testtab/")).let { if (it == "start") startUrl() else it }; g.perfOpen(to); Log.i(TAG, "test tab $to"); return }
        // test only (R306): a situation test page in a test tab of Claude's own (closed again with /perftabs/0)
        i.getStringExtra("url")?.takeIf { it.startsWith("https://thimble.test/sit/") }?.let { u -> val g = page as? GeckoPage ?: return; val k = u.substringAfterLast('/')
            if (perfStart == 0L) { perfStart = System.currentTimeMillis(); perfRecent = getSharedPreferences("recent", MODE_PRIVATE).getString("list", "[]") }
            g.perfOpen(if (k == "crash") "about:crashcontent" else LocalServer.start.replace("start.html", "test-sit.html?k=$k")); Log.i(TAG, "situation $k"); return }
        if (i.getStringExtra("url") == "https://thimble.test/gohome") { moveTaskToBack(true); return }      // test only (R306): as if Home was pressed
        if (i.getStringExtra("url") == "https://thimble.test/letgo") { engineLetGo(); Log.i(TAG, "engine asked to let go"); return }
        if (i.getStringExtra("url") == "https://thimble.test/memnow") { Log.i(TAG, "mem now: free ${freeMb()} MB, app own ${android.os.Debug.getPss() / 1024} MB, ${(page as? GeckoPage)?.loadedCount()} of ${page.tabCount} tabs loaded | ${DeviceFit.line()}"); return }
        if (i.getStringExtra("url") == "https://thimble.test/storage") { Thread { val d = java.io.File(applicationInfo.dataDir)
            fun size(f: java.io.File): Long = if (f.isFile) f.length() else (f.listFiles()?.sumOf { size(it) } ?: 0L)
            fun parts(f: java.io.File, depth: Int, pre: String) { f.listFiles()?.map { it to size(it) }?.filter { it.second > 1_048_576L }?.sortedByDescending { it.second }?.take(8)?.forEach { (x, b) ->
                Log.i(TAG, "storage: $pre${x.name} ${b / 1024 / 1024} MB"); if (depth > 0 && x.isDirectory) parts(x, depth - 1, "$pre${x.name}/") } }
            parts(d, 3, ""); Log.i(TAG, "storage done | " + DeviceFit.line()) }.start(); return }
        if (i.getStringExtra("url") == "https://thimble.test/soundinfo") { sounds.mode = tune["sounds"]; Log.i(TAG, "sounds: ${sounds.why()} on=${sounds.on()}"); return }
        i.getStringExtra("url")?.takeIf { it.startsWith("https://thimble.test/soundpretend/") }?.let { u -> sounds.pretend = u.endsWith("/1"); Log.i(TAG, "sounds pretend on: ${sounds.pretend}"); return }
        if (i.getStringExtra("url") == "https://thimble.test/soundall") { Sounds.Cue.values().forEachIndexed { k, c -> stageHost.postDelayed({ snd(c) }, 400L * k) }; return }
        if (i.getStringExtra("url") == "https://thimble.test/notesdemo") {
            postNote(Note("forget", "demo", "Forget example.com?", "Signs you out and clears what it saved", question = true, yes = "Forget", no = "Keep it", glyph = Glyph.TRASH, careful = true) { yes -> Log.i(TAG, "notes demo answered: $yes") })
            postNote(Note("demo1", "${SystemClock.uptimeMillis()}", "Page saved", "In Pictures › Thimble", glyph = Glyph.IMAGE))
            postNote(Note("demo2", "${SystemClock.uptimeMillis() + 1}", "Backup saved", "Download › Thimble › Backups", glyph = Glyph.BACKUP)); return }
        if (i.getStringExtra("url") == "https://thimble.test/crash") { page.view.post { throw IllegalStateException("test crash (R286) at https://example.com/secret?x=1 in /storage/emulated/0/Download/a.apk") }; return }
        // R282, test only: ask Android's autofill by hand for the focused box (https://thimble.test/autofillask)
        i.getStringExtra("url")?.takeIf { it == "https://thimble.test/autofillask" }?.let { Log.i(TAG, "autofill ask: ${(page as? GeckoPage)?.autofillAsk()}"); return }
        // R281, test only: what autofill sees on this page (https://thimble.test/autofill)
        i.getStringExtra("url")?.takeIf { it == "https://thimble.test/autofill" }?.let { Log.i(TAG, "autofill: ${(page as? GeckoPage)?.autofillReport()}"); return }
        // R279, test only: act as if the keyboard took no room (as Inlay's Split does): https://thimble.test/kbroom/none, /kbroom/real
        i.getStringExtra("url")?.takeIf { it.startsWith("https://thimble.test/kbroom/") }?.let { u -> kbPretendNone = u.endsWith("/none"); Log.i(TAG, "keyboard room: ${if (kbPretendNone) "pretend none" else "as reported"}"); return }
        i.getStringExtra("url")?.takeIf { it.startsWith("https://thimble.test/restpic/") }?.let { u -> restPicOn = u.endsWith("/1"); Log.i(TAG, "rest picture: $restPicOn"); return }
        if (i.getStringExtra("url") == "https://thimble.test/firstrun") { closeShelf(); showWelcome(); return }
        if (i.getStringExtra("url") == "https://thimble.test/tourstep") { tourDid(tourStep); return }
        if (i.getStringExtra("url") == "https://thimble.test/privatetab") { (page as? GeckoPage)?.let { openPrivate(it) }; return }
        // test only (R266): asks "Forget <site>?" for the tab on screen, exactly as Page tools does (Claude tests it on its own test site)
        if (i.getStringExtra("url") == "https://thimble.test/askforget") { (page as? GeckoPage)?.let { g -> hostOf(g.url).takeIf { it.isNotEmpty() }?.let { forgetSiteAsk(g, it) } }; return }
        // test only (R266): closes a tab without keeping it in Recently closed (big test runs must not push Emre's own entries out)
        i.getStringExtra("url")?.takeIf { it.startsWith("https://thimble.test/quietclose/") }?.let { u -> val g = page as? GeckoPage ?: return
            u.substringAfterLast('/').toIntOrNull()?.let { k -> Log.i(TAG, "quiet close $k ${g.tabUrl(k)?.take(60)} -> ${g.closeTabAt(k, remember = false)}") }; pill.showTabs(tabList(g), secAt(g)); return }
        i.getStringExtra("url")?.takeIf { it.startsWith("https://thimble.test/closeat/") }?.let { u -> u.substringAfterLast('/').toIntOrNull()?.let { closeTabAt(it) }; return }
        // test only (R160): open the link menu for any address, as if A was held on it: https://thimble.test/linkmenu/<encoded url>[/<encoded link words>]
        i.getStringExtra("url")?.takeIf { it.startsWith("https://thimble.test/linkmenu/") }?.let { u -> val parts = u.removePrefix("https://thimble.test/linkmenu/").split("/")
            popClose(); linkMenuOpen(Uri.decode(parts[0]), null, parts.getOrNull(1)?.let { Uri.decode(it) }, at = overlay.width * 0.3f to overlay.height * 0.18f); return }
        // test only (R159): Claude tests in its own tab, never in Emre's: https://thimble.test/newtab/<encoded address>
        i.getStringExtra("url")?.takeIf { it.startsWith("https://thimble.test/newtab/") }?.let { u -> closeShelf(); page.newTab(Uri.decode(u.removePrefix("https://thimble.test/newtab/"))); return }
        // test only: a page that opens a pop-up by itself (R103)
        if (i.getStringExtra("url") == "https://thimble.test/darktest") { page.load(LocalServer.start.replace("start.html", "test-dark.html")); return }
        if (i.getStringExtra("url") == "https://thimble.test/popup") { page.load(LocalServer.start.replace("start.html", "test-popup.html")); return }
        if (i.getStringExtra("url") == "https://thimble.test/find") { findMark(true); return }
        if (i.getStringExtra("url") == "https://thimble.test/settings") { openSettings(); return }
        if (i.getStringExtra("url") == "https://thimble.test/downloads") { closeShelf(); openDownloads(); return }
        if (i.getStringExtra("url") == "https://thimble.test/history") { closeShelf(); openHistory(); return }        // R220, test only
        if (i.getStringExtra("url") == "https://thimble.test/firststart") { closeShelf(); firstStart(force = true); return }       // R278, test only
        if (i.getStringExtra("url") == "https://thimble.test/welcomeback") { closeShelf(); welcomeBack(force = true); return }        // R222, test only
        // test only: the hold-X delete for the chosen download (lab_run can't hold a button)
        if (i.getStringExtra("url") == "https://thimble.test/dl/delete" && dlUp()) { dlDelete(dlFocused()); return }
        if (i.getStringExtra("url") == "https://thimble.test/dl/next" && dlUp()) { dlFilterStep(1); return }
        if (i.getStringExtra("url") == "https://thimble.test/dl/menu" && dlUp()) { dlMenuOpen(dlFocused()); return }
        // test only: the holds lab_run can't do (hold A on a tab card; Select held with a bumper on a page)
        if (i.getStringExtra("url") == "https://thimble.test/tab/menu" && shelf.visibility == View.VISIBLE) { val t = shelf.findFocus()?.tag as? String
            if (t?.startsWith("secG") == true) groupMenuOpen(t.removePrefix("secG")) else t?.removePrefix("tab")?.toIntOrNull()?.let { tabMenuOpen(it) }; return }
        i.getStringExtra("url")?.takeIf { it.startsWith("https://thimble.test/tab/carry/") }?.let { carryTab(it.substringAfterLast('/').toIntOrNull() ?: 1); window.decorView.postDelayed({ pill.carryEnd() }, 1500L); return }
        // test only (R156): words into quick search, as if typed
        i.getStringExtra("url")?.takeIf { it.startsWith("https://thimble.test/type/") }?.let { u -> if (quick.visibility == View.VISIBLE) { quickBox.setText(Uri.decode(u.removePrefix("https://thimble.test/type/"))); quickBox.setSelection(quickBox.text.length) }; return }
        // test only (R153): keep the picture of the page now, as leaving Thimble does
        if (i.getStringExtra("url") == "https://thimble.test/snap") { keepSnapshot(); return }
        // test only (R151): the D-pad's stick-like signal on its own for 120 ms (the Odin sends it with every D-pad press): https://thimble.test/hat/down
        i.getStringExtra("url")?.takeIf { it.startsWith("https://thimble.test/hat/") }?.let { u ->
            when (u.substringAfterLast('/')) { "up" -> hatY = -1f; "down" -> hatY = 1f; "left" -> hatX = -1f; else -> hatX = 1f }
            window.decorView.postDelayed({ hatX = 0f; hatY = 0f }, 120L); return }
        // test only: removes Claude's test files (gitignore-main*.zip) that Thimble saved, list or not
        if (i.getStringExtra("url") == "https://thimble.test/dl/cleanup") {
            val n = try { contentResolver.delete(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, "${android.provider.MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?", arrayOf("gitignore-main%.zip")) } catch (e: Exception) { -1 }
            (page as? GeckoPage)?.let { g -> g.downloads.removeAll { it.name.startsWith("gitignore-main") }; g.keepDownloads() }
            Log.i(TAG, "test cleanup removed $n files"); if (dlUp()) fillDownloads(); return }
        // test only (R234): https://thimble.test/restat/<i> sends tab i to Resting as if untouched for the set time (Claude's own test tabs only)
        i.getStringExtra("url")?.takeIf { it.startsWith("https://thimble.test/restat/") }?.let { u -> (page as? GeckoPage)?.let { g ->
            u.substringAfterLast('/').split(',').mapNotNull { it.toIntOrNull() }.forEach { g.ageTab(it) }; tidyTabs(force = true) }; return }
        // test only (R232): a start page in a new tab (Claude's own test tab), and typing into the menu's address
        // R239, test only: Look → Tab sections (0 Automatic, 1 Icons only, 2 Names always)
        i.getStringExtra("url")?.takeIf { it.startsWith("https://thimble.test/secicons/") }?.let { u -> tune.set("secicons", u.substringAfterLast('/').toIntOrNull() ?: 0); fillShelfIfOpen(); Log.i(TAG, "test secicons ${tune["secicons"]}"); return }
        // R239, test only: make n ready-named test groups, or clear the ones made here
        i.getStringExtra("url")?.takeIf { it.startsWith("https://thimble.test/testgroups/") }?.let { u -> (page as? GeckoPage)?.let { g ->
            val w = u.substringAfterLast('/')
            if (w == "clear") { val ready = Groups.READY.map { it.first }.toSet(); while (true) { val t = g.groups.firstOrNull { it.name in ready && g.inSec(it.id).isEmpty() } ?: break; g.deleteGroup(t.id) }; testGroupIds.clear() }
            else Groups.READY.take(w.toIntOrNull() ?: 0).forEach { (n, ic) -> testGroupIds.add(g.newGroup(n, ic).id) }
            fillShelfIfOpen(); Log.i(TAG, "test groups: ${g.groups.map { it.name }}") }; return }
        if (i.getStringExtra("url") == "https://thimble.test/newstart") { closeShelf(); page.newTab(startUrl()); return }
        i.getStringExtra("url")?.let { u -> if (u.startsWith("https://thimble.test/addr/")) { val t = Uri.decode(u.removePrefix("https://thimble.test/addr/"))
            if (shelf.visibility != View.VISIBLE) openShelf(); address.postDelayed({ address.requestFocus(); address.setText(t); address.setSelection(address.text.length); showKeyboard() }, 400); return } }
        // test only (R231): reader view for the page on screen: https://thimble.test/reader
        if (i.getStringExtra("url") == "https://thimble.test/reader") { readerOpen(); return }
        // test only (R228): a link sent by another app, as Android sends it: https://thimble.test/linkin/<encoded address>
        i.getStringExtra("url")?.let { u -> if (u.startsWith("https://thimble.test/linkin/")) { linkHook(Intent(Intent.ACTION_VIEW, Uri.parse(Uri.decode(u.removePrefix("https://thimble.test/linkin/"))))); return } }
        // test only (R127): a quick search, as if typed: https://thimble.test/quick/reddit
        i.getStringExtra("url")?.let { u -> if (u.startsWith("https://thimble.test/quick/")) { val q = Uri.decode(u.removePrefix("https://thimble.test/quick/")); window.decorView.postDelayed({ quickGo(q) }, 100); return } }
        i.getStringExtra("url")?.let { u -> if (u.startsWith("https://thimble.test/engine/")) { tune.set("search", u.removePrefix("https://thimble.test/engine/").toIntOrNull() ?: 0); return } }
        // test only (R193): https://thimble.test/tips/reset: the tips that go away once learned start again (after a test learned them)
        if (i.getStringExtra("url") == "https://thimble.test/tips/reset") { tipPrefs.edit().clear().apply(); Log.i(TAG, "tips: reset"); return }
        // test only (R192): a finger on the screen, through the window like a real one. https://thimble.test/swipe/<x%>/<y1%>/<y2%>/<ms>
        // drags from y1 to y2 (and lifts at speed, so a quick one flicks); https://thimble.test/tap/<x%>/<y%> taps.
        i.getStringExtra("url")?.let { u -> if (u.startsWith("https://thimble.test/swipe/") || u.startsWith("https://thimble.test/tap/")) {
            val tap = u.startsWith("https://thimble.test/tap/")
            val q = u.substringAfter(if (tap) "/tap/" else "/swipe/").split("/").mapNotNull { it.toFloatOrNull() }
            if (q.size >= 2) { val dv = window.decorView; val x = dv.width * q[0] / 100f; val y1 = dv.height * q[1] / 100f
                val y2 = if (tap) y1 else dv.height * (q.getOrNull(2) ?: q[1]) / 100f; val ms = if (tap) 60L else (q.getOrNull(3) ?: 300f).toLong().coerceIn(40L, 3000L)
                val t0 = SystemClock.uptimeMillis(); val n = (ms / 8L).toInt().coerceAtLeast(2)
                fun send(act: Int, y: Float, at: Long) { val ev = MotionEvent.obtain(t0, at, act, x, y, 0); ev.source = InputDevice.SOURCE_TOUCHSCREEN; dv.dispatchTouchEvent(ev); ev.recycle() }
                send(MotionEvent.ACTION_DOWN, y1, t0)
                for (k in 1..n) dv.postDelayed({ send(MotionEvent.ACTION_MOVE, y1 + (y2 - y1) * k / n, SystemClock.uptimeMillis()) }, ms * k / n)
                dv.postDelayed({ send(MotionEvent.ACTION_UP, y2, SystemClock.uptimeMillis()); Log.i(TAG, "touch: ${if (tap) "tap" else "swipe"} done, grid at ${tabStrip.scrollY}") }, ms + 10L) }
            return } }
        // test only (R272): a sideways finger, for swiping notes: https://thimble.test/hswipe/<y%>/<x1%>/<x2%>/<ms>
        i.getStringExtra("url")?.takeIf { it.startsWith("https://thimble.test/hswipe/") }?.let { u ->
            val q = u.removePrefix("https://thimble.test/hswipe/").split("/").mapNotNull { it.toFloatOrNull() }
            if (q.size >= 3) { val dv = window.decorView; val y = dv.height * q[0] / 100f; val x1 = dv.width * q[1] / 100f; val x2 = dv.width * q[2] / 100f
                val ms = (q.getOrNull(3) ?: 200f).toLong().coerceIn(40L, 3000L); val t0 = SystemClock.uptimeMillis(); val n = (ms / 8L).toInt().coerceAtLeast(2)
                fun send(act: Int, x: Float, at: Long) { val ev = MotionEvent.obtain(t0, at, act, x, y, 0); ev.source = InputDevice.SOURCE_TOUCHSCREEN; dv.dispatchTouchEvent(ev); ev.recycle() }
                send(MotionEvent.ACTION_DOWN, x1, t0)
                for (k in 1..n) dv.postDelayed({ send(MotionEvent.ACTION_MOVE, x1 + (x2 - x1) * k / n, SystemClock.uptimeMillis()) }, ms * k / n)
                dv.postDelayed({ send(MotionEvent.ACTION_UP, x2, SystemClock.uptimeMillis()); Log.i(TAG, "touch: hswipe done") }, ms + 10L) }
            return }
        // test only (R143): https://thimble.test/probe/<x%>/<y%>: what the page has at that point, written to the log
        // R264, test only: https://thimble.test/audit: what's still hard to read in dark pages on this screen, written to the log
        // R264, test only: background tabs rest or not (/restbg/0 or /1); /trim/<n> acts as if Android said memory is low, keeping n recent tabs
        i.getStringExtra("url")?.takeIf { it.startsWith("https://thimble.test/restbg/") }?.let { u -> (page as? GeckoPage)?.restBg = u.endsWith("/1"); Log.i(TAG, "rest background tabs ${u.endsWith("/1")}"); return }
        i.getStringExtra("url")?.takeIf { it.startsWith("https://thimble.test/trim/") }?.let { u -> (page as? GeckoPage)?.trim(u.substringAfterLast('/').toIntOrNull() ?: 3); return }
        // R265, test only: https://thimble.test/vaudit: where every word, icon and picture on screen is, written to the log in
        // pieces ("rects k/n ..."), so the screenshot taken right after can be measured pixel by pixel on the PC side
        if (i.getStringExtra("url") == "https://thimble.test/vaudit") { val g = page as? GeckoPage ?: return
            g.call("VIS_RECTS", "", 6000L) { r -> if (r == null) { Log.i(TAG, "pixels: no answer"); return@call }
                g.snapshot { b -> if (b == null) { Log.i(TAG, "pixels: no picture"); return@snapshot }
                    val at = IntArray(2); g.view.getLocationOnScreen(at)
                    Thread { try { Log.i(TAG, PixelAudit.run(r, b, 0).first + " | view at ${at[0]},${at[1]} size ${g.view.width}x${g.view.height} config ${b.config}") } catch (e: Exception) { Log.i(TAG, "pixels failed: $e") } }.start() } }
            return }
        if (i.getStringExtra("url") == "https://thimble.test/audit") { (page as? GeckoPage)?.call("VIS_AUDIT", "", 6000L) { Log.i(TAG, "audit $it") }; return }
        if (i.getStringExtra("url") == "https://thimble.test/darkimgs") { page.load(LocalServer.start.replace("start.html", "test-darkimgs.html")); return }
        // test only (R265): https://thimble.test/probe/text/<word>: how the first piece of text containing <word> is drawn
        i.getStringExtra("url")?.takeIf { it.startsWith("https://thimble.test/probe/text/") }?.let { u -> val w = android.net.Uri.decode(u.removePrefix("https://thimble.test/probe/text/"))
            page.call("TEXTLOOK", org.json.JSONObject.quote(w)) { Log.i(TAG, "probe text $it") }; return }
        i.getStringExtra("url")?.let { u -> if (u.startsWith("https://thimble.test/probe/")) { val p = u.removePrefix("https://thimble.test/probe/").removePrefix("stack/").removePrefix("looks/").removePrefix("iconwhy/").removePrefix("inputs/").split("/")
            page.call(if (u.contains("/stack")) "STACK" else if (u.contains("/iconwhy")) "ICONWHY" else if (u.contains("/looks")) "LOOKS" else if (u.contains("/inputs")) "INPUTS" else "PROBE", "${(p.getOrNull(0)?.toFloatOrNull() ?: 50f) / 100f},${(p.getOrNull(1)?.toFloatOrNull() ?: 50f) / 100f}") { Log.i(TAG, "probe $it") }; return } }
        // test only (R141): https://thimble.test/dark/<0|1>: dark pages off or on, live in every tab
        i.getStringExtra("url")?.let { u -> if (u.startsWith("https://thimble.test/dark/")) { (page as? GeckoPage)?.setDark(u.endsWith("/1")); fillShelfIfOpen(); return } }
        // test only: pick the scroll bar style (R119 recordings): https://thimble.test/rail/0..2
        i.getStringExtra("url")?.let { u -> if (u.startsWith("https://thimble.test/rail/")) { tune.set("rail", u.removePrefix("https://thimble.test/rail/").toIntOrNull() ?: 0); showLabel("Scroll bar", tune.all.first { it.key == "rail" }.text(tune["rail"])); return } }
        // test only: pick the highlight motion (R100 comparison recordings)
        i.getStringExtra("url")?.let { u -> if (u.startsWith("https://thimble.test/motion/")) { tune.set("motion", u.removePrefix("https://thimble.test/motion/").toIntOrNull() ?: 2); showLabel("Highlight motion", tune.rows.first { it.key == "motion" }.text(tune["motion"])); return } }
        i.getStringExtra("url")?.let { u -> if (u == "home") page.load(practice) else if (u == "start") page.load(startUrl()) else if (u.startsWith("https://") || u.startsWith("http://")) page.load(u) }
        if (i.hasExtra("mode")) { val m = Mode.values(); mode = m[i.getIntExtra("mode", 1).coerceIn(0, m.size - 1)]; tune.set("steer", mode.ordinal); showLabel(mode.title, mode.sub) }
        if (i.hasExtra("ms")) {
            simLx = i.getFloatExtra("lx", 0f).coerceIn(-1f, 1f); simLy = i.getFloatExtra("ly", 0f).coerceIn(-1f, 1f)
            simRx = i.getFloatExtra("rx", 0f).coerceIn(-1f, 1f); simRy = i.getFloatExtra("ry", 0f).coerceIn(-1f, 1f)
            simUntil = SystemClock.uptimeMillis() + i.getIntExtra("ms", 0).coerceIn(0, 10000)
        }
        if (i.hasExtra("lag")) (page as? GeckoPage)?.lag = i.getIntExtra("lag", 2).coerceIn(0, 6)
        if (i.getBooleanExtra("dump", false)) dump()
    }

    private fun dump() {
        val w = overlay.width.toFloat(); val h = overlay.height.toFloat(); val now = SystemClock.uptimeMillis()
        val f = if (focus in boxes.indices) boxes[focus] else null
        val o = JSONObject()
        o.put("mode", mode.name); o.put("url", page.url ?: ""); o.put("screen", "${w.toInt()}x${h.toInt()}"); o.put("hz", refresh.toDouble())
        o.put("scroll", "${page.scrollX},${page.scrollY}"); o.put("max", "${page.maxScrollX()},${page.maxScrollY()}")
        o.put("pointer", "${px.roundToInt()},${py.roundToInt()}"); o.put("ready", ready(now, w, h)); o.put("fade", fade.toDouble())
        o.put("targets", targets.size); o.put("onScreen", boxes.count { onScreen(it, w, h) })
        o.put("lit", if (f == null) "none" else "${f.l.roundToInt()},${f.t.roundToInt()},${f.r.roundToInt()},${f.b.roundToInt()}")
        o.put("litKind", if (focus in targets.indices) targets[focus].kind else -1)
        o.put("stickMax", "${"%.2f".format(maxL)},${"%.2f".format(maxR)}"); o.put("pushBins", pushBins.joinToString(","))
        o.put("engine", page.engineName); o.put("tabs", "${page.tabIndex + 1}/${page.tabCount}"); o.put("scale", scale.toDouble())
        (page as? GeckoPage)?.let { g -> o.put("engineScroll", g.reported); o.put("uBlock", g.uBlock); o.put("downloads", g.downloads.size) }
        o.put("memMB", memoryMb()); o.put("memBy", memoryBy()); o.put("memApp", memoryApp())
        window.decorView.findFocus().let { f -> o.put("chosen", if (f == null) "none" else "${f.javaClass.simpleName}:${f.tag ?: ""}:${f.width}x${f.height}"); o.put("wash", f != null && f.defaultFocusHighlightEnabled) }
        o.put("veil", veil.alpha.toDouble()); if (hist.visibility == View.VISIBLE) o.put("picking", "${histSelecting}/${histPicked.size}")
        if (targets.size <= 24) o.put("list", targets.mapIndexed { i, t -> val b = boxes.getOrNull(i); "${t.kind}/${t.part}@" + (if (b == null) "-" else "${b.l.roundToInt()},${b.t.roundToInt()},${b.r.roundToInt()},${b.b.roundToInt()}") }.joinToString(" "))
        o.put("latch", latch?.name ?: "none"); o.put("inner", innerScroll); o.put("innerCan", innerCan); o.put("stale", stale); o.put("gen", gen)
        Log.i(TAG, "state $o")
    }

    /** What the engine tells us: a new page, the lit link moving, a note to show. */
    private val events = object : Page.Events {
        override fun pageStarted() {
            closeFind()             // R156: another page or tab: the find bar goes
            dropWaiting(LinkKey.site(page.url))     // R260: what another page asked for goes with it
            if (!inReader()) readerQuiet()      // R231: reading aloud stops when you leave reader view
            if (::sug.isInitialized && sugHost == SugHost.START) sugClear(showOpts = false)      // R232: a new page: the start box's list goes
            frameCalmUntil = SystemClock.uptimeMillis() + 220L
            privateLine()
            // R121: a marked page loads behind the veil and appears already at its mark, never at the top first
            (page as? GeckoPage)?.let { g -> val u = g.loadingUrl ?: g.url
                if (g.loadingSince > 0L && isStart(u)) coverSawStart = true
                if (g.loadingSince > 0L && !g.isPrivate && u?.contains('#') != true && markKey(u).isNotEmpty() && marks.contains(markKey(u))) {
                    veil.animate().cancel(); veilFrom = 0L; markVeilAt = SystemClock.uptimeMillis()
                    // R136: while the page's own picture is held over it (a Page tools change), that picture is the cover: no dimming
                    if (holdAt == 0L) veil.animate().alpha(1f).setDuration(Design.Motion.FAST).setInterpolator(Design.Motion.ARRIVE).start()
                } }
            SiteIcons.want(hostOf(page.url))
            leavingAt = 0L
            targets = emptyList(); boxes = emptyList(); catchable = emptyList(); focus = -1; pendingDir = null; hopScroll = 0f
            morph.step(null, Long.MIN_VALUE + 3, 0f); spring.step(null, Long.MIN_VALUE + 3, 0f)     // R109: a new page or tab starts with no frame carried over
            innerScroll = false; fixedLayer = false; sliderBox = null; dirty = true
            innerCan = 0; innerMoving = false; stale = false; latch = null; glide.stop(); anchored = false; jumpT = -1f
            gen = 0; trackSent = -2; scale = 0f
        }
        override fun pageFinished() { shelfAheadSoon()
            // R272: a tab that let go comes back behind its picture; the picture fades once the page itself has loaded (not the blank one before it)
            if (restHold && holdAt != 0L && page.url != "about:blank" && restDoneAt == 0L) restDoneAt = SystemClock.uptimeMillis()
            syncStartProt()
            // R231: reader view says its own buttons (one or two columns, as you left it); any other page has the usual ones
            if (inReader()) page.view.postDelayed({ if (inReader()) page.call("READER_KEY", "\"state\"") { r -> runOnUiThread {
                try { r?.let { org.json.JSONObject(it) }?.let { st -> readerCols = st.optInt("cols", readerCols) } } catch (_: Exception) {}; readerHints(); if (tourReading) tourSub.text = tourReaderLine() } } }, 400)
            else if (hints.place.startsWith("reader")) readerHints()
            if (shelf.visibility == View.VISIBLE && !address.hasFocus()) { address.setText(shownAddress()); fillShelf(0L) }      // R137: the tab card's name too      // R136: the open menu follows the page
            if (holdAt != 0L && markVeilAt == 0L && (page as? GeckoPage)?.let { it.reloadedAt >= holdAt } == true) releaseHold(140L)      // R136: the new page has drawn: the picture fades
            if (reopenAfterLoad && isStart(page.url)) { reopenAfterLoad = false; (page as? GeckoPage)?.let { g -> reopenBatch?.let { b -> reopenBatch = null; offerReopenAll(g, b) } ?: offerReopen(g) } }
            // R120: a marked page opens at its mark (not when the address asks for a part of the page itself, after a #)
            // R150: not when the "finish" only came from pressing a download link (the page never left)
            (page as? GeckoPage)?.let { g -> val fromDownload = SystemClock.uptimeMillis() - g.downloadStartedAt < 3000L
                if (!fromDownload && !g.isPrivate && g.url?.contains('#') != true && marks.contains(markKey(g.url))) { findMark(true) } else if (g.url != "about:blank") page.view.postDelayed({ liftMarkVeil() }, 80) }      // the empty page a tab passes through on its way never lifts the cover
            (page as? GeckoPage)?.let { g -> val host = hostOf(g.url); page.call("ICON", "0") { r -> val hint = r?.takeIf { it.startsWith("\"") }?.let { org.json.JSONTokener(it).nextValue() as? String }; SiteIcons.want(host, hint) } }
            // R103 (P1): after a page loads, what the thimble kept out of it, once per site per day
            (page as? GeckoPage)?.let { g -> val u = g.url; page.view.postDelayed({
                val n = g.blocked; if (n > 0 && u == g.url && !isStart(u)) {
                    val site = try { android.net.Uri.parse(u).host?.removePrefix("www.") ?: "" } catch (_: Exception) { "" }
                    postNote(Note("kept", site, if (n == 1) "Kept out 1 tracker" else "Kept out $n trackers", "on $site"))
                } }, 700L) }
            if (siteSize() != 2) applyPageSize(); dirty = true
            (page as? GeckoPage)?.takeIf { !it.isPrivate && it.url !in it.failed && it.url?.startsWith("data:") != true }?.let { g -> val t = g.tabTitle(g.tabIndex).takeIf { it != g.url } ?: ""; remember(g.url, t); g.url?.let { u -> if ((u.startsWith("https://") || u.startsWith("http://")) && !u.startsWith("http://127.0.0.1")) { history.add(u, t, hostOf(u)); if (g.onPerfTab()) perfVisits += u } } }
        }
        override fun linkMoved(g: Int, i: Int, x0: Double, y0: Double, x1: Double, y1: Double) {
            if (g == gen && i in targets.indices && scale > 0f) {
                val k = scale
                if (x1 - x0 < 1.0 || y1 - y0 < 1.0) { targets[i].box = Box(-1e7f, -1e7f, -1e7f + 1f, -1e7f + 1f); if (focus == i) focus = -1 }
                else targets[i].box = Box(x0.toFloat() * k, y0.toFloat() * k, x1.toFloat() * k, y1.toFloat() * k)
            }
        }
        // R105: what the engine reports (downloads, an add-on failing) is a note, never a big label
        override fun note(title: String, sub: String) { postNote(Note("info", "${SystemClock.uptimeMillis()}", title, sub)); if (shelf.visibility == View.VISIBLE) fillShelf() }
        override fun tabOpened() { showTabs(); if (shelf.visibility == View.VISIBLE) fillShelf() }
        // R148 (Emre): a finished download can be opened straight from its note; an app installs. Select does it.
        override fun downloaded(title: String, sub: String, verb: String, file: Any, open: () -> Unit) {
            val g = (file as? GeckoPage.Download)?.let { dlGlyph(dlKind(it)) } ?: Glyph.DOWN
            val w = (file as? GeckoPage.Download)?.let { dlWatches[watchKey(it)] }
            (file as? GeckoPage.Download)?.takeIf { dlKind(it) == 1 && it.uri != null }?.let { d -> apkCheckThenNote(d, title, sub, verb, g, open, w); return }
            (file as? GeckoPage.Download)?.let { dlWatches.remove(watchKey(it)) }
            val saved = Note("dl-saved", "${SystemClock.uptimeMillis()}", title, sub, question = true, yes = verb, no = "Later", oneTap = true, glyph = g) { yes -> if (yes) openWithNote(title, open) }
            // R252: a saved picture or video shows itself in the note: the menu's picture at once, then one read from the file
            saved.photo = w?.note?.photo
            (file as? GeckoPage.Download)?.takeIf { dlKind(it) == 2 || dlKind(it) == 3 }?.let { d ->
                DlThumbs.get(this@MainActivity, d.uri, dlKind(d)) { DlThumbs.get(this@MainActivity, d.uri, dlKind(d)) {}?.let { th -> saved.photo = th.b; notePhoto(saved) } }?.let { th -> saved.photo = th.b } }
            swapNote(w?.note, saved)
            // R247: "Share picture" / "Share video": saved, then handed on at once
            (file as? GeckoPage.Download)?.let { d -> if (shareAfter.remove(watchKey(d))) dlShare(d) }
            if (shelf.visibility == View.VISIBLE) fillShelf()
            if (dlUp()) fillDownloads()
        }
        override fun openFile(d: Any) { (d as? GeckoPage.Download)?.let { dlOpen(it) } }
        override fun translateChanged() { trChanged() }
        override fun translateOffer() { trOffer() }
        // R168: the download shows as a live note from its first byte (the APK helper's own note turns into it)
        override fun downloadStarted(d: Any) {
            val dl = d as? GeckoPage.Download ?: return
            val key = watchKey(dl)
            val w = dlWatches[key] ?: DlWatch(dl.name, dlGlyph(dlKind(dl))).also { dlWatches[key] = it; postNote(it.note) }
            w.d = dl
            if (shelf.visibility == View.VISIBLE) fillShelf()
        }
        override fun downloadFailed(tag: String, title: String, why: String) {
            val w = dlWatches.remove(tag)
            swapNote(w?.note, Note("dl-failed", "${SystemClock.uptimeMillis()}", title, why, glyph = Glyph.CLOSE))
            if (shelf.visibility == View.VISIBLE) fillShelf()
            if (dlUp()) fillDownloads()
        }
        override fun held(link: String?, image: String?, words: String?, video: String?) {
            holdOpening = true
            // R247: a video the page's script didn't see (the engine's own hold): its menu all the same
            if (video != null && link == null && image == null) (page as? GeckoPage)?.let { mediaMenuOpen(it, Media.video(video), null) }
            else linkMenuOpen(link, image, words)
        }
        override fun openInApp(u: String, here: () -> Unit) = this@MainActivity.openInApp(u, here)
        override fun alreadyOpen(i: Int, u: String) { showTabs(); alreadyNote(i, u) }
        override fun routed(group: String, u: String, undo: () -> Unit) { routedNote(group, u, undo) }
        override fun startTyping(text: String?) = this@MainActivity.startTyping(text)
        override fun leaving() { trJob?.let { j -> if (!j.done && j.g === page && j.tab === (page as? GeckoPage)?.tabKey()) { j.done = true; j.live.over = true } }; closeFind(); focus = -1; grabBox = null; leavingAt = SystemClock.uptimeMillis(); dirty = true; notes.clear(leavingAt); showNote() }
        override fun ask(kind: String, target: String, done: (Boolean) -> Unit) {
            val host = try { android.net.Uri.parse(target).host?.removePrefix("www.") } catch (_: Exception) { null }
            val site = try { android.net.Uri.parse(page.url).host?.removePrefix("www.") ?: "" } catch (_: Exception) { "" }
            postNote(Note("popup", site, "Pop-up kept out", if (host.isNullOrEmpty()) "This site tried to open a window" else "This site tried to open $host", question = true, yes = "Open it", no = "Keep out") { yes ->
                done(yes) })
        }
        // R244 (launch audit): what a page can ask, shown Thimble's way. One menu in the middle of the screen: B always backs out.
        override fun siteSays(host: String, message: String, buttons: List<String>, done: (Int) -> Unit) {
            var answered = false
            if (shelf.visibility == View.VISIBLE) closeShelf()
            val head = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.VERTICAL; val pd = (Design.Space.M * dp).toInt(); setPadding(pd, (Design.Space.S * dp).toInt(), pd, (Design.Space.S * dp).toInt())
                addView(text(host, Design.Type.CAPTION, Look.MUTED))
                addView(text(message.trim().take(600), Design.Type.TITLE, Look.TEXT).apply { isSingleLine = false; maxLines = 8 }, lp(MATCH_PARENT, WRAP_CONTENT, 0f, Design.Space.XS)) }
            val acts = buttons.mapIndexed { i, b -> PopAct(if (b.startsWith("Stop this page")) Glyph.SHIELD else if (i == 0) Glyph.CHECK else Glyph.CLOSE, b) { answered = true; done(i) } }
            val c = android.graphics.Rect(0, 0, stageHost.width, stageHost.height)
            popOpen("site", null, null, acts, c, PopAt.CENTRE, header = head, minW = (SITE_POP_W * dp).toInt()) { stageHost.post { if (!answered) { answered = true; done(-1) } } }
            popHeldA = false
        }
        override fun siteList(title: String, items: List<Triple<String, Boolean, Int>>, many: Boolean, done: (List<Int>?) -> Unit) {
            var answered = false
            if (shelf.visibility == View.VISIBLE) closeShelf()
            val on = items.map { it.second }.toBooleanArray()
            val acts = ArrayList<PopAct>(); val place = ArrayList<Int>()
            items.forEachIndexed { i, (label, sel, what) ->
                if (what == 1) acts += PopAct(Glyph.CHECK, label.ifBlank { " " }, heading = true) { }
                else if (what == 2) acts += PopAct(Glyph.CHECK, label.ifBlank { " " }, off = true) { }
                else if (many) { lateinit var me: PopAct
                    me = PopAct(Glyph.CHECK, label.ifBlank { " " }, tone = null, keep = true, mark = sel) { on[i] = !on[i]; me.mark = on[i]; me.icon?.alpha = if (on[i]) 1f else 0f; tick() }
                    acts += me; place += i }
                else { acts += PopAct(Glyph.CHECK, label.ifBlank { " " }, mark = sel) { answered = true; done(listOf(i)) }; place += i } }
            if (many) acts += PopAct(Glyph.CHECK, "Done", tone = Look.PINE_TEXT) { answered = true; done(on.indices.filter { on[it] }) }
            if (acts.none { !it.heading && !it.off }) { done(null); return }
            val c = android.graphics.Rect(0, 0, stageHost.width, stageHost.height)
            val first = if (many) 0 else place.indexOfFirst { items[it].second }.coerceAtLeast(0)
            popOpen("site", null, title.trim().ifEmpty { null }, acts, c, PopAt.CENTRE, minW = (SITE_POP_W * dp).toInt(), start = first) { stageHost.post { if (!answered) { answered = true; done(null) } } }
            popHeldA = false
        }
        override fun siteAsks(host: String, message: String, start: String, secret: Boolean, done: (String?) -> Unit) {
            if (shelf.visibility == View.VISIBLE) closeShelf()
            if (quick.visibility == View.VISIBLE) closeQuick()
            var answered = false
            quickNameHint = if (secret) "Password" else "Type here"; quickAskText = message.trim().take(160).ifEmpty { host }; quickNameEmpty = true
            quickName = { w -> if (!answered) { answered = true; done(w) } }; quickNameCancel = { if (!answered) { answered = true; done(null) } }
            openQuick()
            if (quick.visibility != View.VISIBLE) { quickName = null; quickNameCancel = null; quickAskText = ""; quickNameEmpty = false; if (!answered) { answered = true; done(null) }; return }
            if (secret) quickBox.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            quickBox.setText(start); quickBox.setSelection(quickBox.text.length)
        }
        override fun siteFiles(mime: Array<String>, many: Boolean, done: (List<android.net.Uri>?) -> Unit) {
            filesDone?.invoke(null); filesDone = done
            try {
                startActivityForResult(Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType(if (mime.size == 1) mime[0] else "*/*").apply {
                    if (mime.size > 1) putExtra(Intent.EXTRA_MIME_TYPES, mime); if (many) putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true) }, RQ_FILES)
            } catch (_: Exception) { filesDone = null; done(null); showLabel("No file picker here", "Android’s Files app is needed to pick a file") }
        }
        /**
         * R244: a page's date or time box. Thimble's own picker, not Android's dialog: one line for each part (day, month, year),
         * UP and DOWN between them, LEFT and RIGHT turn the one you are on, LB and RB turn it further. The whole date reads in
         * words above, so nobody has to work out whether 03/04 is March or April.
         */
        override fun siteDate(kind: String, start: String, done: (String?) -> Unit) {
            var answered = false
            if (shelf.visibility == View.VISIBLE) closeShelf()
            val C = java.util.Calendar.getInstance().apply { set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0) }
            if (kind == "week") { C.firstDayOfWeek = java.util.Calendar.MONDAY; C.minimalDaysInFirstWeek = 4 }
            // what the box holds already is where the picker opens
            try {
                Regex("^(\\d{4})-W(\\d{2})").find(start)?.let { m -> C.setWeekDate(m.groupValues[1].toInt(), m.groupValues[2].toInt(), java.util.Calendar.MONDAY) }
                    ?: Regex("^(\\d{4})-(\\d{2})(?:-(\\d{2}))?").find(start)?.let { m -> C.set(m.groupValues[1].toInt(), m.groupValues[2].toInt() - 1, m.groupValues[3].toIntOrNull() ?: 1) }
                Regex("(\\d{2}):(\\d{2})").find(start)?.let { m -> C.set(java.util.Calendar.HOUR_OF_DAY, m.groupValues[1].toInt()); C.set(java.util.Calendar.MINUTE, m.groupValues[2].toInt()) }
            } catch (_: Exception) { }
            fun two(n: Int) = n.toString().padStart(2, '0')
            val Y = java.util.Calendar.YEAR; val M = java.util.Calendar.MONTH; val D = java.util.Calendar.DAY_OF_MONTH
            val H = java.util.Calendar.HOUR_OF_DAY; val MI = java.util.Calendar.MINUTE; val W = java.util.Calendar.WEEK_OF_YEAR
            fun iso() = when (kind) {
                "month" -> "${C.get(Y)}-${two(C.get(M) + 1)}"
                "week" -> "${C.getWeekYear()}-W${two(C.get(W))}"
                "time" -> "${two(C.get(H))}:${two(C.get(MI))}"
                "datetime" -> "${C.get(Y)}-${two(C.get(M) + 1)}-${two(C.get(D))}T${two(C.get(H))}:${two(C.get(MI))}"
                else -> "${C.get(Y)}-${two(C.get(M) + 1)}-${two(C.get(D))}" }
            val loc = java.util.Locale.getDefault()
            fun clock() = android.text.format.DateFormat.getTimeFormat(this@MainActivity).format(C.time)
            fun words() = when (kind) {
                "month" -> java.text.SimpleDateFormat("LLLL yyyy", loc).format(C.time)
                "week" -> "Week ${C.get(W)} of ${C.getWeekYear()}"
                "time" -> clock()
                "datetime" -> java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM, loc).format(C.time) + ", " + clock()
                else -> java.text.DateFormat.getDateInstance(java.text.DateFormat.FULL, loc).format(C.time) }
            // each part: its name, its place in the calendar, the bigger step, and whether it goes round (31 back to 1) or on
            class Part(val name: String, val field: Int, val big: Int, val round: Boolean, val show: () -> String)
            val day = Part("Day", D, 7, true) { C.get(D).toString() }
            val month = Part("Month", M, 3, true) { java.text.SimpleDateFormat("LLLL", loc).format(C.time) }
            val year = Part("Year", Y, 10, false) { C.get(Y).toString() }
            val hour = Part("Hour", H, 6, true) { two(C.get(H)) }
            val minute = Part("Minute", MI, 10, true) { two(C.get(MI)) }
            val week = Part("Week", W, 4, true) { C.get(W).toString() }
            // day, month and year in the order this device writes a date
            val dmy = try { android.text.format.DateFormat.getDateFormatOrder(this@MainActivity).toList().mapNotNull { when (it) { 'd' -> day; 'M' -> month; 'y' -> year; else -> null } }.takeIf { it.size == 3 } } catch (_: Exception) { null } ?: listOf(day, month, year)
            val parts = when (kind) { "month" -> listOf(month, year); "week" -> listOf(week, year); "time" -> listOf(hour, minute); "datetime" -> dmy + listOf(hour, minute); else -> dmy }
            val said = text(words(), Design.Type.TITLE, Look.TEXT)
            val head = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.VERTICAL; val pd = (Design.Space.M * dp).toInt(); setPadding(pd, (Design.Space.S * dp).toInt(), pd, (Design.Space.S * dp).toInt())
                addView(text(when (kind) { "month" -> "Month"; "week" -> "Week"; "time" -> "Time"; "datetime" -> "Date and time"; else -> "Date" }, Design.Type.CAPTION, Look.MUTED))
                addView(said, lp(MATCH_PARENT, WRAP_CONTENT, 0f, Design.Space.XS)) }
            val acts = ArrayList<PopAct>()
            fun fresh() { said.text = words(); parts.forEachIndexed { k, p -> acts[k].value?.text = p.show() } }
            parts.forEachIndexed { k, p ->
                acts += PopAct(Glyph.CHECK, p.name, keep = true, mark = false, turn = { by ->
                    val n = if (by == 2 || by == -2) p.big * (by / 2) else by
                    if (p.round) C.roll(p.field, n) else C.add(p.field, n.coerceIn(1 - C.get(p.field), 9999 - C.get(p.field)))
                    fresh() }) {
                    // A on a part moves on to the next one, and from the last to Done: set, press, set, press
                    pop?.rows?.getOrNull(k + 1)?.let { choose(it, true) } }
            }
            acts += PopAct(Glyph.CHECK, "Done", tone = Look.PINE_TEXT) { answered = true; done(iso()) }
            if (start.isNotBlank()) acts += PopAct(Glyph.CLOSE, "Clear") { answered = true; done("") }
            val c = android.graphics.Rect(0, 0, stageHost.width, stageHost.height)
            popOpen("site", null, null, acts, c, PopAt.CENTRE, header = head, minW = (SITE_POP_W * dp).toInt()) { stageHost.post { if (!answered) { answered = true; done(null) } } }
            popHeldA = false; fresh()
        }
        // R260 (R260-1 D): what a site may use. Asked in the middle right after a press; otherwise it waits in This site.
        override fun pressedLately() = SystemClock.uptimeMillis() - lastPressAt < 8000L
        override fun siteWants(host: String, kind: String, private: Boolean, done: (Int) -> Unit) {
            // R261: never over the menu, Settings, History, Downloads or another question: then it waits like the quiet ones
            if (shelf.visibility == View.VISIBLE || hist.visibility == View.VISIBLE || dlUp() || settings.visibility == View.VISIBLE || quick.visibility == View.VISIBLE || pop != null)
                siteWantsLater(host, kind, private, done)
            else askPerm(host, kind, private, done)
        }
        override fun siteWantsLater(host: String, kind: String, private: Boolean, done: (Int) -> Unit) {
            val same = permAsks.firstOrNull { it.host == host && it.kind == kind }
            if (same != null) { val was = same.done; same.done = { a -> was(a); done(a) } }      // R261: asked again: one question, the note shows again
            else permAsks.add(PermAsk(host, kind, private, done))
            // R261: Select asks right here (the note looked like it could be answered and couldn't); left alone it stays in This site
            postNote(Note("perm-$host-$kind", host, Perms.wants(kind), host, question = true, yes = "Answer", oneTap = true, glyph = permGlyph(kind), ms = PERM_NOTE_MS,
                lapse = { }, answer = { yes -> if (yes) stageHost.post { askWaiting(host) } }))
        }
        override fun androidPerms(perms: Array<String>, done: (Boolean) -> Unit) {
            val need = perms.filter { checkSelfPermission(it) != android.content.pm.PackageManager.PERMISSION_GRANTED }
            if (need.isEmpty()) { done(true); return }
            androidPermDone?.invoke(false); androidPermDone = done
            requestPermissions(need.toTypedArray(), REQ_PERMS)
        }
        override fun siteDone() {
            if (pop?.kind == "site") popClose()
            if (quickNameCancel != null && quick.visibility == View.VISIBLE) closeQuick()
        }
        override fun openOutside(uri: String, pressed: Boolean): Boolean {
            val i = try { if (uri.startsWith("intent:")) Intent.parseUri(uri, Intent.URI_INTENT_SCHEME).apply { addCategory(Intent.CATEGORY_BROWSABLE); component = null; selector = null }
                else Intent(Intent.ACTION_VIEW, Uri.parse(uri)) } catch (_: Exception) { return false }
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            // an app link that has nowhere to go here falls back to the web page it names, if it names one
            val fallback = try { i.getStringExtra("browser_fallback_url")?.takeIf { it.startsWith("https://") || it.startsWith("http://") } } catch (_: Exception) { null }
            val app = try { packageManager.resolveActivity(i, 0)?.takeIf { it.activityInfo.packageName != packageName }?.loadLabel(packageManager)?.toString() } catch (_: Exception) { null }
            if (app == null) { if (fallback != null) page.load(fallback) else showLabel("Nothing here opens this link", uri.substringBefore(':') + " links need an app for them"); return false }
            fun go() { try { startActivity(i) } catch (_: Exception) { showLabel("Nothing here opens this link", "") } }
            // a link you pressed goes straight there; a page acting by itself has to ask first
            if (pressed) go() else postNote(Note("outside", "${SystemClock.uptimeMillis()}", "Open $app?", "This page wants to", question = true, yes = "Open", no = "Not now") { yes -> if (yes) go() })
            return true
        }
        // R272: the page comes back behind a still picture of the "didn't open" page (as Page tools reloads do, R136)
        override fun reopen(go: () -> Unit) { holdPage(null, go) }
        override fun quietFrame() {
            targets = emptyList(); boxes = emptyList(); catchable = emptyList(); focus = -1; pendingDir = null
            morph.step(null, Long.MIN_VALUE + 3, 0f); spring.step(null, Long.MIN_VALUE + 3, 0f)
            overlay.held = false; overlay.quiet = false; sleepPointer(); restFade = 0f; overlay.restFade = 0f; dirty = true; overlay.invalidate()
            quietUntil = SystemClock.uptimeMillis() + 2500L      // R323 (lab 512): letting go of A woke the ring over the hand-off; it stays away until the game is up
        }
        override fun netSettings(which: String) {
            val i = if (which == "air") Intent(android.provider.Settings.ACTION_AIRPLANE_MODE_SETTINGS) else Intent(android.provider.Settings.ACTION_WIFI_SETTINGS)
            try { startActivity(i) } catch (_: Exception) { try { startActivity(Intent(android.provider.Settings.ACTION_WIRELESS_SETTINGS)) } catch (_: Exception) { showLabel("Couldn’t open the settings", "") } }
        }
        // R244: Thimble's own "didn't open" page has nothing the steering can read. Whatever frame the page before left is cleared.
        override fun pageFailed() {
            snd(Sounds.Cue.FAIL)
            // R272: tried again and it still didn't open: the "didn't open" page is drawn at once, so the held picture fades into it
            if (holdAt != 0L && ((page as? GeckoPage)?.reloadedAt ?: 0L) >= holdAt) releaseHold(160L)
            targets = emptyList(); boxes = emptyList(); catchable = emptyList(); focus = -1; pendingDir = null; hopScroll = 0f
            morph.step(null, Long.MIN_VALUE + 3, 0f); spring.step(null, Long.MIN_VALUE + 3, 0f); dirty = true
        }
        override fun tabsChanged() { privateLine(); if (shelf.visibility == View.VISIBLE) fillShelf() else shelfAheadSoon(); (page as? GeckoPage)?.let { g -> g.url?.let { u -> if (!g.isPrivate) history.retitle(u, g.tabTitle(g.tabIndex).takeIf { it != u } ?: ""); recentRetitle(u, g.realTitle()) } } }
    }

    /** Asks the screen for its fastest refresh rate (120 Hz on the Odin 2 Portal), so movement is as smooth as the panel allows. */
    @Suppress("DEPRECATION")
    private fun fastestScreen(): Float {
        return try {
            val d = if (Build.VERSION.SDK_INT >= 30) display else windowManager.defaultDisplay
            val cur = d?.mode ?: return 0f
            val best = d.supportedModes.filter { it.physicalWidth == cur.physicalWidth && it.physicalHeight == cur.physicalHeight }.maxByOrNull { it.refreshRate } ?: cur
            window.attributes = window.attributes.apply { preferredDisplayModeId = best.modeId }
            best.refreshRate
        } catch (_: Exception) { 0f }
    }

    /** R111: Android's "Remove animations" is on: Thimble's own motion goes too (things change at once; only fades stay). */
    private var calm = false
    override fun onResume() { super.onResume(); noteDone.postDelayed({ if (running) { crashOffer(); updateLook() } }, 4000L); calm = !android.animation.ValueAnimator.areAnimatorsEnabled(); pill.calm = calm; overlay.calm = calm; page.resume(); immersive(); running = true; lastFrame = 0L; Choreographer.getInstance().postFrameCallback(this)
        backNote?.let { n -> backNote = null; window.decorView.postDelayed({ postNote(n) }, Design.Motion.SLOW) }
        window.decorView.postDelayed({ tidyTabs() }, 2000L) }
    /** R264: Android says memory is getting short: the tabs you haven't looked at for longest let go of theirs (see [GeckoPage.trim]). */
    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        val g = page as? GeckoPage ?: return
        Log.i(TAG, "memory: Android says $level")
        when {
            level >= android.content.ComponentCallbacks2.TRIM_MEMORY_MODERATE -> g.trim(1)              // in the background, about to be cleared away
            level == android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL || level == android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> g.trim(3)
        }
    }
    /**
     * R304 (Emre: "doesn't use up a lot of memory especially if it's not being used if it's in the background"): three minutes
     * after you leave Thimble, every tab but the one you were on lets go of its memory, as Android's warnings already make it do.
     * They keep their place and come back as you open them. Tabs playing sound, with words typed in, or private stay as they are.
     * A quick look at another app (under three minutes) changes nothing.
     */
    private val restAway = Runnable { (page as? GeckoPage)?.let { Log.i(TAG, "memory: away for ${RESTAWAY_MS / 60000} min"); it.trim(0); engineLetGo() } }
    private var awayAt = 0L; private var awayCpu = 0L
    private var perfStart = 0L; private val perfVisits = HashSet<String>(); private var perfRecent: String? = null
    override fun onStop() { super.onStop(); awayAt = SystemClock.uptimeMillis(); awayCpu = android.os.Process.getElapsedCpuTime()
        if (::stageHost.isInitialized) { stageHost.removeCallbacks(restAway); stageHost.postDelayed(restAway, RESTAWAY_MS) } }
    override fun onStart() { super.onStart(); if (::stageHost.isInitialized) stageHost.removeCallbacks(restAway)
        // test only (R305): what Thimble did while you were away
        if (Lab.on && awayAt > 0L) { val s0 = (SystemClock.uptimeMillis() - awayAt) / 1000; Log.i(TAG, "away ${s0} s: app used ${android.os.Process.getElapsedCpuTime() - awayCpu} ms of CPU, ${(page as? GeckoPage)?.loadedCount()} of ${page.tabCount} tabs loaded, free ${freeMb()} MB"); awayAt = 0L } }
    override fun onPause() { openingLive?.over = true; openingLive = null; running = false; Choreographer.getInstance().removeFrameCallback(this); letGo(); keepSnapshot(); page.pause()
        // R222: one backup by itself when it's due (weekly by default), after the tabs were written down, off the main thread
        if (!Backup.frozen) Backup.autoIfDue(this, tune["bkauto"], history, appVersion(), getSharedPreferences("tabs", MODE_PRIVATE).getString("list", "[]")!!.length > 2 || history.list("", 1).isNotEmpty())
        super.onPause() }

    /**
     * R153: the page you're on is kept as a picture when Thimble goes to the background. Next time it opens on that page
     * (Where I left off), the picture is there from the first frame and the live page takes over the moment it has drawn,
     * so opening feels instant instead of waiting ~1.5 s for the engine and the network. Never for a private tab or the start page.
     */
    private val snapFile get() = java.io.File(filesDir, "last-page.jpg")
    private fun keepSnapshot() {
        val g = page as? GeckoPage ?: return
        val u = g.shownUrl()
        val forLaunch = !g.isPrivate && u != null && !isStart(u)
        // R155: the same picture goes on the tab's card in the menu (start pages too; never private tabs)
        val forTab = tabPicsOn() && !g.isPrivate && u != null
        if (!forLaunch) snapFile.delete()
        if ((!forLaunch && !forTab) || cover.visibility == View.VISIBLE) return
        // R272: never while the page is still behind its dark-mode veil (the picture came out dimmed)
        if (g.darkVeiled) { Log.i(TAG, "picture: skipped, the page is still turning dark"); return }
        val shown = g.shownCount
        g.snapshot { b -> if (b == null) return@snapshot
            if (g.shownCount != shown || g.shownUrl() != u) return@snapshot          // the tab changed while the picture was taken
            if (forTab) TabPics.put(picKey(u), b)
            if (forLaunch) Thread { try { val tmp = java.io.File(filesDir, "last-page.tmp")
                java.io.FileOutputStream(tmp).use { b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 88, it) }
                if (tmp.renameTo(snapFile)) getSharedPreferences("tabs", MODE_PRIVATE).edit().putString("snapUrl", u).commit() } catch (_: Exception) { } }.start() }
    }
    /** R155: tab pictures on (Settings → Look → Pictures of your tabs). */
    private fun tabPicsOn() = page is GeckoPage && tune["tabpics"] == 1
    private fun picKey(u: String) = if (isStart(u)) "start" else TabPics.key(u)
    private var snapView: android.widget.ImageView? = null
    /** R154: the picture is also kept while you browse, 1.5 s after the page last moved or changed, so it is there however
     *  Thimble is closed (swiped away, or stopped by Android before it could take one on the way out). */
    private var snapKey = ""; private var snapDueAt = 0L
    private fun snapWhenStill(now: Long) {
        val g = page as? GeckoPage ?: return
        val key = "${g.shownCount}|${g.url}|${page.scrollX},${page.scrollY}"
        if (key != snapKey) { snapKey = key; snapDueAt = now + 1500L; return }
        if (snapDueAt == 0L || now < snapDueAt) return
        if (g.loadingSince == 0L && g.drawn && !g.darkVeiled && cover.visibility != View.VISIBLE) { snapDueAt = 0L; keepSnapshot() } else snapDueAt = now + 1000L
    }
    override fun onDestroy() { tts?.shutdown(); page.destroy(); super.onDestroy() }
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) { immersive(); if (!page.view.hasFocus()) page.view.requestFocus() } else letGo()
    }

    /** Forget every held button and stick, e.g. when a list picker or the keyboard takes over. */
    private fun letGo() {
        releaseA()
        if (::pill.isInitialized) pill.carryEnd(selectCarried); selectHeld = false; carryStep = 0; flickStep = 0; flickAt = -1
        lx = 0f; ly = 0f; rx = 0f; ry = 0f; hatX = 0f; hatY = 0f; keyDir = null; heldDir = null; stickDir = null; stickActive = false; snapT = -1f
        glide.stop(); jumpT = -1f; latch = null; anchored = false
        page.release()
        if (innerMoving) { innerMoving = false; page.call("INNER_VEL", "0,0", null); dirty = true }
    }

    @Suppress("DEPRECATION")
    private fun immersive() {
        if (Build.VERSION.SDK_INT >= 30) {
            window.insetsController?.let {
                it.hide(WindowInsets.Type.systemBars())
                it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
        }
    }

    private fun applyLook() { overlay.colour = tune.colour }

    /** Lays the page out wider and shows it smaller, the way "70 %" does in a desktop browser. Tall pop-ups then fit the screen. */
    private fun applyPageSize() {
        // R241: a site can keep its own size (Sites); every other site follows Settings → Page size. A desktop site sets its own width.
        val f = Sites.SIZES[siteSize()]
        val desk = (page as? GeckoPage)?.desktopHere == true
        // R324 (Emre: "85 is more zoomed in than 100"): every size is a step from the site's own 100 %. A site that sets its own
        // width (PCGamingWiki) is shrunk or grown from that width, not from the screen's, so 85 % is always smaller than 100 %.
        val wide = if (f == 1f || desk || page.view.width == 0 || isStart(page.url)) "0" else      // R124: Thimble's own start page keeps its size; the launch picture matches it
            "${(page.view.width / dp).roundToInt()},${(f * 100).roundToInt()}"      // whole numbers only: a call mixing a whole number and a decimal never reaches the page
        Log.i(TAG, "page size ${Sites.SIZE_NAMES[siteSize()]} desk=$desk sends $wide")
        page.call("PAGE_SIZE", wide, null)
        dirty = true
    }

    // ---------------------------------------------------------------- controller input

    private fun fromController(source: Int) =
        source and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD ||
            source and InputDevice.SOURCE_JOYSTICK == InputDevice.SOURCE_JOYSTICK ||
            source and InputDevice.SOURCE_DPAD == InputDevice.SOURCE_DPAD

    /** R138: Automatic button icons follow the controller you last used (by its maker). */
    private var padDevice = -1
    private fun notePad(deviceId: Int) {
        if (deviceId == padDevice) return
        padDevice = deviceId
        val d = InputDevice.getDevice(deviceId) ?: return
        val was = Pad.style
        Pad.detected = Pad.fromVendor(d.vendorId)
        if (Pad.style != was) badgesChanged()
    }
    /** The badges' look changed: everything that draws them draws again. */
    private fun badgesChanged() {
        if (::hints.isInitialized) { hints.requestLayout(); hints.invalidate() }
        if (::buttonMap.isInitialized) buttonMap.invalidate()
        if (::pill.isInitialized) { pill.requestLayout(); pill.invalidate() }
        if (::noteBar.isInitialized && notes.shown != null) showNote()
        if (::shelf.isInitialized && shelf.visibility == View.VISIBLE) fillShelf(0L)
    }
    private var padSwapping = false

    override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
        if (shooting) return true
        if (fromController(ev.source)) notePad(ev.deviceId)
        if (ev.source and InputDevice.SOURCE_JOYSTICK == InputDevice.SOURCE_JOYSTICK && ev.action == MotionEvent.ACTION_MOVE) {
            lx = ev.getAxisValue(MotionEvent.AXIS_X); ly = ev.getAxisValue(MotionEvent.AXIS_Y)
            rx = ev.getAxisValue(MotionEvent.AXIS_Z); ry = ev.getAxisValue(MotionEvent.AXIS_RZ)
            hatX = ev.getAxisValue(MotionEvent.AXIS_HAT_X); hatY = ev.getAxisValue(MotionEvent.AXIS_HAT_Y)
            // R323-P1: reaching for a stick or the D-pad sends the tab pill away at once
            if (::pill.isInitialized && (abs(lx) > 0.35f || abs(ly) > 0.35f || abs(rx) > 0.35f || abs(ry) > 0.35f || hatX != 0f || hatY != 0f)) pill.leave()
            val lt = max(ev.getAxisValue(MotionEvent.AXIS_LTRIGGER), ev.getAxisValue(MotionEvent.AXIS_BRAKE))
            val rt = max(ev.getAxisValue(MotionEvent.AXIS_RTRIGGER), ev.getAxisValue(MotionEvent.AXIS_GAS))
            // R135: a trigger pulled is handled exactly like the LT/RT key, so the menu, Settings and History get it first
            // and the page only zooms when nothing is open (the Odin's triggers only send this signal, not a key)
            if (!ltHeld && lt > 0.6f) { ltHeld = true; trigger(KeyEvent.KEYCODE_BUTTON_L2) } else if (ltHeld && lt < 0.3f) ltHeld = false
            if (!rtHeld && rt > 0.6f) { rtHeld = true; trigger(KeyEvent.KEYCODE_BUTTON_R2) } else if (rtHeld && rt < 0.3f) rtHeld = false

            return true        // every stick signal is ours, so Android never adds its own moves
        }
        return super.dispatchGenericMotionEvent(ev)
    }

    /** A real finger on the screen: the pointer and the frame get out of the way at once. (Our own A presses don't pass through here.) */
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) lastPressAt = SystemClock.uptimeMillis()      // R260: a finger on the page counts as a press
        if (restHold && ev.actionMasked == MotionEvent.ACTION_DOWN) liftRest("touch")
        // R151: a tap outside an open hold-A menu closes it, and goes no further
        pop?.let { p -> if (ev.actionMasked == MotionEvent.ACTION_DOWN) { val r = android.graphics.Rect(); p.box.getGlobalVisibleRect(r)
            if (!r.contains(ev.rawX.toInt(), ev.rawY.toInt())) { popClose(back = true); return true } } }
        if (::quick.isInitialized && quick.visibility == View.VISIBLE && ev.actionMasked == MotionEvent.ACTION_DOWN) {
            val r = android.graphics.Rect(); quick.getGlobalVisibleRect(r)
            if (!r.contains(ev.rawX.toInt(), ev.rawY.toInt()) && ev.rawY < Screen.h(this@MainActivity) * 0.55f) { closeQuick(); return true }   // a tap on the page closes it (the lower part is the keyboard)
        }
        if (shelf.visibility == View.VISIBLE && ev.actionMasked == MotionEvent.ACTION_DOWN) {
            val loc = IntArray(2); shelf.getLocationOnScreen(loc)
            if (ev.rawY < loc[1]) { closeShelf(); return true }       // a tap on the page above the menu closes it, and goes no further
        }
        if (ev.actionMasked == MotionEvent.ACTION_DOWN && !overlay.tuneOpen) sleeping = true
        return super.dispatchTouchEvent(ev)
    }

    /** R135: a trigger pull as a key press. If the device turns out to send real LT/RT keys too, the keys win from then on. */
    private var trigKeys = false; private var trigAxisAt = 0L; private var trigSynth = false
    private fun trigger(code: Int) {
        if (trigKeys) return
        trigAxisAt = SystemClock.uptimeMillis()
        val t = trigAxisAt
        trigSynth = true
        try {
            dispatchKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_DOWN, code, 0, 0, -1, 0, 0, InputDevice.SOURCE_GAMEPAD))
            dispatchKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_UP, code, 0, 0, -1, 0, 0, InputDevice.SOURCE_GAMEPAD))
        } finally { trigSynth = false }
    }

    @Deprecated("Deprecated in Java")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQ_PERMS) return
        val d = androidPermDone; androidPermDone = null
        d?.invoke(grantResults.isNotEmpty() && grantResults.all { it == android.content.pm.PackageManager.PERMISSION_GRANTED })
    }

    override fun dispatchKeyEvent(ev: KeyEvent): Boolean {
        // R260: a site may only interrupt right after a press on the page: A (or a finger). B, the menu and the other buttons don't count.
        if (ev.action == KeyEvent.ACTION_DOWN && ev.keyCode == KeyEvent.KEYCODE_BUTTON_A) lastPressAt = SystemClock.uptimeMillis()
        if (shooting) { if (ev.action == KeyEvent.ACTION_DOWN && (ev.keyCode == KeyEvent.KEYCODE_BUTTON_B || ev.keyCode == KeyEvent.KEYCODE_BACK)) shooting = false; return true }
        if (fromController(ev.source)) notePad(ev.deviceId)
        // R302: the presses that have a sound (A, B, a tab switch); a D-pad step is heard where it lands (choose)
        if (ev.action == KeyEvent.ACTION_DOWN && fromController(ev.source) && !(Pad.swapped && !padSwapping && (ev.keyCode == KeyEvent.KEYCODE_BUTTON_A || ev.keyCode == KeyEvent.KEYCODE_BUTTON_B))) soundKey(ev)
        if (ev.action == KeyEvent.ACTION_UP && ev.keyCode == KeyEvent.KEYCODE_BUTTON_A && fromController(ev.source) && !(Pad.swapped && !padSwapping)) soundKeyUp()
        if (restHold && ev.action == KeyEvent.ACTION_DOWN) liftRest("button")
        // R323-P1: any button but the bumpers (and Select, which carries a tab along them) sends the tab pill away at once
        if (ev.action == KeyEvent.ACTION_DOWN && ::pill.isInitialized && ev.keyCode != KeyEvent.KEYCODE_BUTTON_L1 && ev.keyCode != KeyEvent.KEYCODE_BUTTON_R1 && ev.keyCode != KeyEvent.KEYCODE_BUTTON_SELECT) pill.leave()
        // R138: Switch-style buttons with "Open with: Right button": A and B trade jobs here, before anything reads them
        if (Pad.swapped && !padSwapping && fromController(ev.source) && (ev.keyCode == KeyEvent.KEYCODE_BUTTON_A || ev.keyCode == KeyEvent.KEYCODE_BUTTON_B)) {
            val other = if (ev.keyCode == KeyEvent.KEYCODE_BUTTON_A) KeyEvent.KEYCODE_BUTTON_B else KeyEvent.KEYCODE_BUTTON_A
            padSwapping = true
            try { return dispatchKeyEvent(KeyEvent(ev.downTime, ev.eventTime, ev.action, other, ev.repeatCount, ev.metaState, ev.deviceId, ev.scanCode, ev.flags, ev.source)) }
            finally { padSwapping = false }
        }
        val code = ev.keyCode
        val down = ev.action == KeyEvent.ACTION_DOWN
        if ((code == KeyEvent.KEYCODE_BUTTON_L2 || code == KeyEvent.KEYCODE_BUTTON_R2) && !trigSynth && InputDevice.getDevice(ev.deviceId)?.isVirtual == false) {
            // a real trigger key: from now on the keys drive the triggers; the very first one may follow its own pull, already handled
            val fresh = !trigKeys; trigKeys = true
            if (fresh && SystemClock.uptimeMillis() - trigAxisAt < 200L) return true
        }
        // R115: ☰ shows every button in this place: held, it closes when you let go; tapped, it stays until ☰ or B
        if (fromController(ev.source)) {
            if (code == KeyEvent.KEYCODE_BUTTON_START) {
                // R195: the lab's own panel (Tune) opens with Select held and ☰. Holding Select by itself now means one thing only: pick up this tab.
                if (down && selectHeld && ev.repeatCount == 0) { selectCarried = true; pill.carryEnd(false); openTune(); return true }
                if (ev.repeatCount == 0) {
                    if (down) { if (buttonMap.visibility == View.VISIBLE) { buttonMap.visibility = View.INVISIBLE; mapDownAt = 0L } else { buttonMap.place = hints.place; buttonMap.rules = false; buttonMap.held = true; buttonMap.visibility = View.VISIBLE; buttonMap.invalidate(); mapDownAt = SystemClock.uptimeMillis(); tick() } }
                    else if (mapDownAt != 0L && SystemClock.uptimeMillis() - mapDownAt >= 350L) { buttonMap.visibility = View.INVISIBLE; mapDownAt = 0L }
                    else if (mapDownAt != 0L) { buttonMap.held = false; buttonMap.invalidate() }
                }
                return true
            }
            if (buttonMap.visibility == View.VISIBLE) { if (down && (code == KeyEvent.KEYCODE_BUTTON_B || code == KeyEvent.KEYCODE_BACK)) { buttonMap.visibility = View.INVISIBLE; mapDownAt = 0L }
                // R191 (R187-6): the bumpers turn the sheet over: this place, or the seven rules that hold everywhere
                else if (down && ev.repeatCount == 0 && (code == KeyEvent.KEYCODE_BUTTON_L1 || code == KeyEvent.KEYCODE_BUTTON_R1)) { buttonMap.rules = !buttonMap.rules; buttonMap.invalidate(); tick() }
                return true }
            if (ev.repeatCount == 0) hints.used(code, down)
            if (down && hintsFolded) hintsPeekUntil = SystemClock.uptimeMillis() + HINT_PEEK
        }
        // quick search is open: B closes it; everything else belongs to the keyboard and the search box
        if (quick.visibility == View.VISIBLE) {
            if ((code == KeyEvent.KEYCODE_BUTTON_B || code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_BUTTON_THUMBL) && fromController(ev.source)) { if (down) quickBack(); return true }
            if (code == KeyEvent.KEYCODE_BACK) { if (!down) quickBack(); return true }
            if (code == KeyEvent.KEYCODE_BUTTON_A && fromController(ev.source)) { if (!down) { quickBox.requestFocus(); getSystemService(InputMethodManager::class.java)?.showSoftInput(quickBox, InputMethodManager.SHOW_IMPLICIT) }; return true }
            return super.dispatchKeyEvent(ev)
        }
        // R151: a hold-A menu is open, wherever it is: it owns every button until it closes (popOpen)
        if (pop != null) {
            if (!fromController(ev.source) && code != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(ev)
            if (down && ev.repeatCount > 0) return true
            popKey(code, down)
            return true
        }
        // R176: fixing a part of the page: the D-pad, LB, RB, A, B and X are the picker's (the sticks still scroll and steer)
        if (partMode != 0) {
            if (page !== partPage) partClose(quiet = true)
            else if (code == KeyEvent.KEYCODE_BACK || (fromController(ev.source) && code in PART_KEYS)) { if (ev.repeatCount > 0 && down) return true; if (partKey(code, down)) return true }      // R243: a key text picking doesn't use ends it and goes on as usual
        }
        // R126: Settings is open: up and down move, left and right change, A switches, LB and RB change section, B goes back
        if (settings.visibility == View.VISIBLE) {
            if (!fromController(ev.source) && code != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(ev)
            if (down && ev.repeatCount > 0) return true
            when (code) {
                // R127: B steps back out of a section to the list; from the list it closes Settings. Y always closes.
                // R139: B steps back to the sections; from the sections it leaves Settings (back to the menu). Y always closes.
                KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BACK -> if (down) { if (settings.isTab(settings.findFocus())) closeSettings(toMenu = settingsFromMenu) else if (settings.custom) { backupSectionBack(); tick() } else { settingsList(); tick() } }
                KeyEvent.KEYCODE_BUTTON_Y -> if (down) closeSettings()
                KeyEvent.KEYCODE_DPAD_LEFT -> menuKey(Dir.LEFT, down, ::settingsMove)
                KeyEvent.KEYCODE_DPAD_RIGHT -> menuKey(Dir.RIGHT, down, ::settingsMove)
                KeyEvent.KEYCODE_DPAD_UP -> menuKey(Dir.UP, down, ::settingsMove)
                KeyEvent.KEYCODE_DPAD_DOWN -> menuKey(Dir.DOWN, down, ::settingsMove)
                KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1 -> if (down) settingsSection(if (code == KeyEvent.KEYCODE_BUTTON_L1) -1 else 1)
                KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.KEYCODE_BUTTON_R2 -> if (down) settingsJump(if (code == KeyEvent.KEYCODE_BUTTON_L2) -1 else 1)
                // R139: in a section, A flips a switch or steps a choice on; left and right change the chosen row straight away
                KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> if (down) { settings.findFocus()?.let { f ->
                    if (settings.isTab(f)) settingsEnter() else { settings.press(f); tick() } } }
            }
            return true
        }
        // R147: Downloads is open: up and down move, LB and RB filter, A opens, X shares, hold X deletes, B back to the menu, Y closes
        if (dlUp()) {
            if (!fromController(ev.source) && code != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(ev)
            if (code == KeyEvent.KEYCODE_BUTTON_SELECT) { if (down && notes.shown?.let { it.key.startsWith("dl") && it.question } == true) answerNote(true); return true }
            if (down && ev.repeatCount > 0) return true          // a held D-pad repeats through the frame loop, as in Settings
            when (code) {
                KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BACK -> if (down) { if (dlSelecting) { dlSelect(false); tick() } else closeDownloads(toMenu = true) }
                KeyEvent.KEYCODE_BUTTON_Y -> if (down) closeDownloads()
                KeyEvent.KEYCODE_DPAD_UP -> menuKey(Dir.UP, down, ::dlMove)
                KeyEvent.KEYCODE_DPAD_DOWN -> menuKey(Dir.DOWN, down, ::dlMove)
                KeyEvent.KEYCODE_DPAD_LEFT -> menuKey(Dir.LEFT, down, ::dlMove)
                KeyEvent.KEYCODE_DPAD_RIGHT -> menuKey(Dir.RIGHT, down, ::dlMove)
                KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1 -> if (down) { stepRepeat = ev.repeatCount > 0; try { dlFilterStep(if (code == KeyEvent.KEYCODE_BUTTON_L1) -1 else 1) } finally { stepRepeat = false } }
                // a tap opens on release; a hold opens the menu beside the file (R148), like History's hold A
                // R152: while picking, A ticks at once (on the press); a hold still opens the menu
                KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> if (dlInFilters()) { if (down) dlMove(Dir.RIGHT) }
                    else if (down) { dlADownAt = SystemClock.uptimeMillis(); dlAHeld = false; if (dlSelecting) dlToggle(dlFocused()) }
                    else if (dlADownAt != 0L) { val held = dlAHeld; dlADownAt = 0L; if (!held && !dlSelecting) dlOpen(dlFocused()) }
                KeyEvent.KEYCODE_BUTTON_X -> if (dlInFilters()) { } else if (down) { dlXAt = SystemClock.uptimeMillis(); dlXHeld = false } else { if (dlXAt != 0L && !dlXHeld) { if (dlSelecting) dlSharePicked() else dlShare(dlFocused()) }; dlXAt = 0L }
            }
            return true
        }
        // R107: History is open: its own buttons, never the page's
        if (hist.visibility == View.VISIBLE) {
            if (!fromController(ev.source) && code != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(ev)
            if (code == KeyEvent.KEYCODE_BUTTON_SELECT) { if (down && notes.shown?.key?.startsWith("hist") == true) answerNote(true); return true }
            if (histSearch.hasFocus() && imeShowing()) return super.dispatchKeyEvent(ev)      // typing a search: the keyboard has it
            if (down && ev.repeatCount > 0) return true
            when (code) {
                // B: while picking it ends picking (nothing is lost but the ticks); otherwise it closes History
                KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_BUTTON_Y -> if (down) { if (histSelecting && code != KeyEvent.KEYCODE_BUTTON_Y) { histSelect(false); tick() } else closeHistory(toMenu = code != KeyEvent.KEYCODE_BUTTON_Y) }
                KeyEvent.KEYCODE_DPAD_LEFT -> menuKey(Dir.LEFT, down, ::histMove)
                KeyEvent.KEYCODE_DPAD_RIGHT -> menuKey(Dir.RIGHT, down, ::histMove)
                KeyEvent.KEYCODE_DPAD_UP -> menuKey(Dir.UP, down, ::histMove)
                KeyEvent.KEYCODE_DPAD_DOWN -> menuKey(Dir.DOWN, down, ::histMove)
                KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1 -> if (down) histJumpDay(if (code == KeyEvent.KEYCODE_BUTTON_L1) -1 else 1)
                KeyEvent.KEYCODE_BUTTON_X -> if (down) { histXAt = SystemClock.uptimeMillis(); histXHeld = false } else if (histXAt != 0L) { if (!histXHeld) { if (histSelecting) histOpenPicked() else histOpen(newTab = true) }; histXAt = 0L }
                // while picking, A ticks or unticks at once, on the press (R110); otherwise a tap opens and a hold starts picking
                KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> if (histSelecting) { if (down) histToggle(hist.findFocus()) }
                else if (down) { histADownAt = SystemClock.uptimeMillis(); histAHeld = false } else if (histADownAt != 0L && !histAHeld.also { histADownAt = 0L }) {
                    val f = hist.findFocus()
                    if (f === histSearch) { getSystemService(InputMethodManager::class.java)?.showSoftInput(histSearch, InputMethodManager.SHOW_IMPLICIT) } else f?.performClick()
                }
            }
            return true
        }
        // R156: the find bar: LB and RB step through the matches, B ends it; everything else works on the page as usual
        if (findText != null && fromController(ev.source) && shelf.visibility != View.VISIBLE && hist.visibility != View.VISIBLE && !dlUp() && settings.visibility != View.VISIBLE && quick.visibility != View.VISIBLE && pop == null) {
            when (code) {
                KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1 -> { if (down && ev.repeatCount == 0) findStep(code == KeyEvent.KEYCODE_BUTTON_L1); return true }
                KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BACK -> { if (down && ev.repeatCount == 0) closeFind(); return true }
            }
        }
        // the menu is a plain Android panel: the D-pad and A work the usual way there; B and Y close it, X opens a new tab
        if (shelf.visibility == View.VISIBLE) {
            if (code == KeyEvent.KEYCODE_BUTTON_Y && (ev.repeatCount > 0 || !down)) {
                // R138: the Y that opened the menu is still held (its repeats used to close the menu again); letting go keeps it open
                if (!down) yDownAt = 0L
                return true
            }
            // R152: Select answers the note in the corner here too (Undo after closing tabs)
            if (code == KeyEvent.KEYCODE_BUTTON_SELECT) { if (down && ev.repeatCount == 0 && notes.shown?.oneTap == true) answerNote(true); return true }
            // R150: carrying a tab: left/right or LB/RB move it, A puts it down, B puts it back where it was
            if (tabMoving >= 0) {
                if (down && ev.repeatCount > 0) return true
                when (code) {
                    // R152: the D-pad goes through menuKey like everywhere else, so its stick-like second signal can't also move the highlight
                    KeyEvent.KEYCODE_DPAD_LEFT -> menuKey(Dir.LEFT, down, ::tabMoveDir)
                    KeyEvent.KEYCODE_DPAD_RIGHT -> menuKey(Dir.RIGHT, down, ::tabMoveDir)
                    KeyEvent.KEYCODE_DPAD_UP -> menuKey(Dir.UP, down, ::tabMoveDir)
                    KeyEvent.KEYCODE_DPAD_DOWN -> menuKey(Dir.DOWN, down, ::tabMoveDir)
                    KeyEvent.KEYCODE_BUTTON_L1 -> if (down) tabMoveStep(-1)
                    KeyEvent.KEYCODE_BUTTON_R1 -> if (down) tabMoveStep(+1)
                    KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> if (!down) { if (menuADownAt != 0L) menuADownAt = 0L else tabMoveEnd(true) }
                    KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_BUTTON_Y -> if (down) tabMoveEnd(false)
                }
                return true
            }
            // test only (R154): every A in the menu, to find the first A that did nothing after moving with the D-pad
            if (code == KeyEvent.KEYCODE_BUTTON_A || code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER) {
                val f0 = shelf.findFocus()
                Log.i(TAG, "menu A ${if (down) "down" else "up"} rep=${ev.repeatCount} src=${ev.source} focus=${f0?.tag ?: f0?.javaClass?.simpleName} touchMode=${window.decorView.isInTouchMode} held=$menuAHeld heldDir=$heldDir keyDir=$keyDir hat=$hatX,$hatY")
            }
            // R154: picking tabs: X closes the ticked ones, B is Done; LB/RB and LT/RT rest so the row can't change under you
            if (tabPicking && fromController(ev.source)) {
                when (code) {
                    KeyEvent.KEYCODE_BUTTON_X -> { if (down && ev.repeatCount == 0) tabClosePicked(); return true }
                    KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BACK -> { if (down) tabPickEnd(); return true }
                    KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.KEYCODE_BUTTON_R2 -> return true
                }
            }
            if (code == KeyEvent.KEYCODE_BUTTON_B || code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_BUTTON_Y) {
                // R111: B steps back out of a folded group first; Y always closes
                if (down) { if (menuFold != null && code != KeyEvent.KEYCODE_BUTTON_Y) menuFoldBack() else closeShelf() }
                return true
            }
            // R279 (I3, tester: a quick way from the tab cards up to the address): a press of the left stick, the button that
            // starts a search everywhere else, jumps to the address with the keyboard up. Nothing in the menu used it before.
            if (code == KeyEvent.KEYCODE_BUTTON_THUMBL && fromController(ev.source)) {
                if (down && ev.repeatCount == 0 && menuFold == null && tabMoving < 0 && !tabPicking) { choose(address, user = true); showKeyboard(); tick() }
                return true
            }
            // a press while nothing in the shelf is chosen goes nowhere: it must never reach the page behind (that re-ran a download)
            if (shelf.findFocus().let { it == null || it === shelf || it === shelfList }) { if (down) choose(homeSpot()); return true }
            // Hard rule: while the shelf is open, every direction and every press belongs to the shelf, never to the page.
            // The D-pad (keys or the stick-like signal the Odin's D-pad also sends) and the left stick move between its rows here.
            if (!fromController(ev.source) && code != KeyEvent.KEYCODE_DPAD_CENTER && code != KeyEvent.KEYCODE_ENTER) return super.dispatchKeyEvent(ev)
            if (down && ev.repeatCount > 0) return true
            // the bumpers switch tabs here too; the shelf stays open on the tab you land on
            // R134: LT and RT move between the tab sections (Private, your tabs); the row below shows that section's tabs
            if (code == KeyEvent.KEYCODE_BUTTON_L2 || code == KeyEvent.KEYCODE_BUTTON_R2) {
                // R241: in a site's own row, LT and RT change its size, as they do on the page
                if (down && menuFold == "site") pageSize(if (code == KeyEvent.KEYCODE_BUTTON_L2) +1 else -1)
                if (down && menuFold == null && page is GeckoPage) {
                    // Private sits on the left, then your tabs, your own groups (R236), then Resting (R234) while it holds any
                    val g0 = page as GeckoPage
                    val keys = listOf("P", "") + g0.groups.map { it.id } + (if (g0.resting.isEmpty()) emptyList() else listOf("R"))
                    val at = keys.indexOf(menuSec()).coerceAtLeast(0)
                    val to = (at + if (code == KeyEvent.KEYCODE_BUTTON_L2) -1 else 1).coerceIn(0, keys.size - 1)
                    if (to != at) { val k = keys[to]; menuPrivate = k == "P"; menuResting = k == "R"; menuGroup = k.takeIf { it.startsWith("g") }
                        fillShelf(0L); choose(homeSpot()); hints.show("menu"); tick(); snd(Sounds.Cue.SECTION) }
                }
                return true
            }
            if (code == KeyEvent.KEYCODE_BUTTON_L1 || code == KeyEvent.KEYCODE_BUTTON_R1) {
                val g0 = page as? GeckoPage
                if (menuResting) return true          // R234: resting tabs aren't open, so there's nothing to switch to
                if (down && g0 != null && g0.curSec != menuSec()) { val first = g0.inSec(menuSec()).firstOrNull(); if (first != null) { g0.showTab(first); address.setText(shownAddress()); fillShelf(0L); choose(homeSpot()) }; return true }
                if (down && (g0?.switchWithin(if (code == KeyEvent.KEYCODE_BUTTON_L1) -1 else 1) ?: page.switchTab(if (code == KeyEvent.KEYCODE_BUTTON_L1) -1 else 1))) {
                    address.setText(shownAddress())
                    fillShelf(0L)
                    choose(homeSpot())
                }
                return true
            }
            when (code) {
                KeyEvent.KEYCODE_DPAD_LEFT -> menuKey(Dir.LEFT, down, ::shelfMove)
                KeyEvent.KEYCODE_DPAD_RIGHT -> menuKey(Dir.RIGHT, down, ::shelfMove)
                KeyEvent.KEYCODE_DPAD_UP -> menuKey(Dir.UP, down, ::shelfMove)
                KeyEvent.KEYCODE_DPAD_DOWN -> menuKey(Dir.DOWN, down, ::shelfMove)
                KeyEvent.KEYCODE_BUTTON_X -> if (down) { menuXAt = SystemClock.uptimeMillis(); menuXHeld = false } else if (menuXAt != 0L) {
                    // R364: let go while a tab's close ring is showing: nothing happens (the hold is called off, no new tab)
                    if (!menuXHeld && tabRing != null) { tabRingOff(); menuXHeld = true }
                    if (!menuXHeld) { if (secRing != null) { fillShelf(0L); hints.show("menu") } else if (menuResting) { menuResting = false; fillShelf(0L); choose(homeSpot()); hints.show("menu") } else if (menuPrivate) (page as? GeckoPage)?.let { menuPrivateTab(it) } else menuNewTab() }
                    menuXAt = 0L }
                // R150: on a tab card a hold opens its menu (like a file in Downloads); a tap opens the tab, as you let go
                KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> if (down) {
                    // R156 (Emre: the first A sometimes did nothing): an earlier hold's "held" mark was still set when its release
                    // went to the menu that hold opened, so the next tap was taken for that hold ending. Every fresh press starts clean.
                    menuAHeld = false; menuADownAt = 0L
                    // R151: hold A on a tab card or the address opens its menu
                    val f = shelf.findFocus()
                    if ((f?.tag as? String)?.let { it.startsWith("tab") || it.startsWith("secG") } == true || f === address || f?.tag == "snap") { menuADownAt = SystemClock.uptimeMillis(); menuAHeld = false }
                } else {
                    val held = menuAHeld; menuADownAt = 0L; menuAHeld = false
                    if (!held) { val f = shelf.findFocus(); if (f === address) showKeyboard() else f?.performClick() }
                }
            }
            return true
        }
        if (code == KeyEvent.KEYCODE_BACK && !fromController(ev.source)) {
            if (ev.action == KeyEvent.ACTION_UP) {
                if (overlay.tuneOpen) closeTune()
                else if ((page as? GeckoPage)?.fullScreen == true) (page as GeckoPage).exitFullScreen()
                else if (page.canGoBack()) page.goBack() else if (backToOpener()) Unit else if (!isStart(page.url)) page.load(startUrl()) else finish()
            }
            return true
        }
        if (!fromController(ev.source) || code !in OURS) return super.dispatchKeyEvent(ev)
        if (down && ev.repeatCount > 0) return true          // repeats are timed here, not by Android
        val now = SystemClock.uptimeMillis()
        // R103: a question from Thimble. Select steps onto it (the page keeps every other button); then A or B answer it
        if (noteEngaged) {
            if (down) when (code) {
                KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER -> if (notes.shown?.careful == true) carefulHold() else answerNote(true)
                KeyEvent.KEYCODE_BUTTON_X -> if (notes.shown?.alt?.isNotEmpty() == true) { carefulLetGo(); answerAlt() }
                KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_BUTTON_SELECT -> if (code == KeyEvent.KEYCODE_BUTTON_SELECT) { noteEngaged = false; carefulLetGo(); showNote() } else { carefulLetGo(); answerNote(false) }
            } else if (code == KeyEvent.KEYCODE_BUTTON_A || code == KeyEvent.KEYCODE_DPAD_CENTER) carefulLetGo()
            return true
        }
        // R168: a second Select right after Download/Install ("did it take?") lands on the note that answered it, not on Tune
        if (code == KeyEvent.KEYCODE_BUTTON_SELECT && notes.shown?.live != null && SystemClock.uptimeMillis() - liveFrom < 1500L && !overlay.tuneOpen) return true
        if (code == KeyEvent.KEYCODE_BUTTON_SELECT && notes.shown?.question == true && !overlay.tuneOpen && shelf.visibility != View.VISIBLE) {
            if (down) { if (notes.shown?.oneTap == true && notes.shown?.careful != true) answerNote(true) else { noteEngaged = true; tick(); showNote() } }
            return true
        }
        if (tourStep >= 0 && tourKey(code, down)) return true
        if (ownScreen() && screenKey(code, down)) return true
        when (code) {
            KeyEvent.KEYCODE_DPAD_LEFT -> setKeyDir(Dir.LEFT, down)
            KeyEvent.KEYCODE_DPAD_RIGHT -> setKeyDir(Dir.RIGHT, down)
            KeyEvent.KEYCODE_DPAD_UP -> setKeyDir(Dir.UP, down)
            KeyEvent.KEYCODE_DPAD_DOWN -> setKeyDir(Dir.DOWN, down)
            // R150: Select held with LB or RB carries this tab along the row (the pill shows it).
            // R195: the pill shows the tab picked up from the moment Select goes down (liftTab), and says which buttons move it.
            KeyEvent.KEYCODE_BUTTON_SELECT -> if (down) { if (ev.repeatCount == 0) { selectHeld = true; selectCarried = false; selectAt = SystemClock.uptimeMillis(); liftTab() } }
                // R191 (R187-4): Select only answers a note or undoes. Speed and steering live in Settings, Controls. The lab's
                // own panel (Tune) opens with Select held and ☰ (R195; it was a two-second hold), and Select closes it.
                else if (selectHeld) { val carried = selectCarried; val tap = SystemClock.uptimeMillis() - selectAt < 350L
                    selectHeld = false; selectCarried = false; carryStep = 0; pill.carryEnd(carried, tap); if (carried) snd(Sounds.Cue.DROP)
                    if (!carried && overlay.tuneOpen) closeTune() }
                // R163: a release whose press was taken by something else (a note's Undo, a page's own Select) does nothing here
            else -> if (overlay.tuneOpen) {
                if (down && (code == KeyEvent.KEYCODE_BUTTON_B || code == KeyEvent.KEYCODE_BACK)) closeTune()
            } else if (inReader() && readerKey(code, down, ev.repeatCount)) { } else when (code) {
                KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER -> if (down) pressA() else releaseA()
                // tap B: back · hold B: forward
                KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BACK -> if ((page as? GeckoPage)?.fullScreen == true) { if (down) { (page as GeckoPage).exitFullScreen(); showLabel("Full screen off", "") } }
                    else if (grabBox != null && isGrabbed(focus)) { if (down) letGoSlider(true) }
                    else if (down) { bDownAt = now; bHeld = false } else if (bDownAt != 0L) { if (!bHeld) goBack(); bDownAt = 0L }
                // tap X: new tab · hold X: close this tab
                KeyEvent.KEYCODE_BUTTON_X -> if (down) { xDownAt = now; xHeld = false; xNextAt = 0L } else if (xDownAt != 0L) { if (!xHeld) newTab(); xDownAt = 0L; xNextAt = 0L; pill.chain(0L, 0L) }
                // R139 (Emre): tap Y: the menu, as you let go · hold Y: Settings straight away, the menu never shows
                // R156 (Emre: the menu should appear faster): it opens on the press, not the release. Held on, Settings takes its place.
                KeyEvent.KEYCODE_BUTTON_Y -> if (down) { if (ev.repeatCount == 0) { yDownAt = now; openShelf() } } else yDownAt = 0L
                // R124: with X held, the bumpers move on to another tab without closing this one, and the count starts again there
                // R193 (Emre: "long-hold the bumpers to move… the tab quicker"): with Select held, a held bumper keeps carrying the tab along
                // R194 (Emre: "long holding the bumpers to quickly scroll through the tabs"): a tap switches as always; kept held, the pill
                // runs along the row by itself and the page waits; letting go opens the tab the pill is on
                KeyEvent.KEYCODE_BUTTON_L1 -> if (down) { if (selectHeld) carryStart(-1, now) else { switchTab(-1); xSkip(now); flickStart(-1, now) } } else { if (carryStep < 0) carryStep = 0; flickEnd(-1) }
                KeyEvent.KEYCODE_BUTTON_R1 -> if (down) { if (selectHeld) carryStart(+1, now) else { switchTab(+1); xSkip(now); flickStart(+1, now) } } else { if (carryStep > 0) carryStep = 0; flickEnd(+1) }
                KeyEvent.KEYCODE_BUTTON_L2 -> if (down) pageSize(+1)
                KeyEvent.KEYCODE_BUTTON_R2 -> if (down) pageSize(-1)
                // click R: top (pushed down: end) · hold R: mark this spot, or take the mark away when you are on it
                KeyEvent.KEYCODE_BUTTON_THUMBR -> if (down) { if (rsDownAt == 0L) { rsDownAt = now; rsHeld = false; rsArmed = hypot(rx, ry) < 0.35f; railMovedAt = now } }
                    else if (rsDownAt != 0L) { if (!rsHeld) jump(); rsDownAt = 0L }
                KeyEvent.KEYCODE_BUTTON_THUMBL -> if (down) { if (isStart(page.url) && page is GeckoPage) startSearch() else openQuick() }
            }
        }
        return true
    }

    /** Holding B or X: the second job fires at once when the hold is long enough, so it never waits for the release. */
    /** R138: when Y went down on the page (0 once it is let go): held long enough, Settings opens in the menu's place. */
    private var yDownAt = 0L
    private var yRing: XRing? = null
    /** R138: badges inside words (notes, pills, History's bar), sized to the words around them. */
    private val inline by lazy { Badges(dp) }
    private fun holds(now: Long) {
        // R157 (Emre: hold Y "shows the menu" first): a press can't know it will be a hold, so the menu still opens at once.
        // From 140 ms of holding, the choice moves to Settings and a Y ring fills on it: the hold is visibly on its way there.
        if (yDownAt != 0L && shelf.visibility == View.VISIBLE && pop == null && menuFold == null && now - yDownAt >= 140L) {
            val sb = shelf.findViewWithTag<LinearLayout>("settings")
            if (sb != null) {
                if (yRing == null) { choose(sb); (sb.getChildAt(0) as? Glyph)?.visibility = View.GONE
                    yRing = XRing(this).apply { key = "Y" }.also { sb.addView(it, 0, LinearLayout.LayoutParams((Design.Size.ICON * dp).toInt(), (Design.Size.ICON * dp).toInt())) } }
                yRing?.progress = (now - yDownAt - 140L) / (HOLD - 140f)
            }
        } else if (yDownAt == 0L && yRing != null) {
            // let go early: the ring goes, and the choice goes back to your tab
            yRing?.let { r -> (r.parent as? LinearLayout)?.let { p -> p.removeView(r); (p.getChildAt(0) as? Glyph)?.visibility = View.VISIBLE } }; yRing = null
            if (shelf.visibility == View.VISIBLE) choose(homeSpot())
        }
        if (yDownAt != 0L && now - yDownAt >= HOLD) {
            yDownAt = 0L
            yRing = null
            if (shelf.visibility == View.VISIBLE && pop == null && menuFold == null) { closeShelf(); openSettings(); tick() }
            else if (shelf.visibility != View.VISIBLE && hist.visibility != View.VISIBLE && !dlUp() && settings.visibility != View.VISIBLE && quick.visibility != View.VISIBLE) { openSettings(); tick() }
        }
        // R124: holds belong to the page. With a panel open they are dropped, so a button let go elsewhere can never fire here later
        if (shelf.visibility == View.VISIBLE || hist.visibility == View.VISIBLE || dlUp() || settings.visibility == View.VISIBLE || quick.visibility == View.VISIBLE || overlay.tuneOpen) {
            if (xDownAt != 0L || xNextAt != 0L) { xDownAt = 0L; xNextAt = 0L; pill.chain(0L, 0L) }; rsDownAt = 0L }
        if (rsDownAt != 0L && now - rsDownAt > 4000L) rsDownAt = 0L          // a press whose release got lost never blocks scrolling
        if (rsDownAt != 0L && rsArmed && !rsHeld && now - rsDownAt >= HOLD) { rsHeld = true; markHere(); tourHit("mark"); tick(); snd(Sounds.Cue.HOLD) }
        if (xDownAt != 0L && xHeld && xNextAt != 0L && now >= xNextAt) { closeTabAt(page.tabIndex); tick(); xArm(now) }
        if (bDownAt != 0L && !bHeld && now - bDownAt >= HOLD) { bHeld = true; if (!page.goForward()) pill.showText("Nothing further forward"); tick() }
        if (xDownAt != 0L && !xHeld && now - xDownAt >= HOLD) {
            xHeld = true
            xArm(now)
            closeTabAt(page.tabIndex)
            tick()
        }
    }

    /** Closes a tab. The last one becomes a fresh start page, the way browsers do it, so a close always does something. */
    /** X stays held: the next tab closes a second after this one, for as long as there is one to close. */
    private fun xArm(now: Long) {
        val g = page as? GeckoPage
        if (g != null && g.tabCount >= 2) { xNextAt = now + CHAIN; pill.chain(now + 120L, xNextAt) } else { xNextAt = 0L; pill.chain(0L, 0L) }
    }
    private fun xSkip(now: Long) {
        if (xDownAt == 0L) return
        xHeld = true; val g = page as? GeckoPage
        if (g != null && g.tabCount >= 2) { xNextAt = now + CHAIN; pill.chain(now, xNextAt) }
    }

    private fun closeTabAt(i: Int) {
        val g = page as? GeckoPage
        if (g != null && g.tabCount > 1) snd(Sounds.Cue.CLOSE_TAB)
        if (g == null || g.tabCount <= 1) {
            // R124: nothing to close when the only tab is already a start page: it says so and nothing flashes
            if (isStart(page.url)) { pill.chain(0L, 0L); pill.showText("Nothing to close · This is your only tab"); return }
            // the tab is named "Start page" at once; the start page's own outline fades in over the old page, the page changes
            // behind it, and it lifts once the real page has drawn in the same places
            val fresh = startUrl()
            g?.keepCurrent()                     // R125: the page you closed can come back, as with any other tab
            g?.renameFresh(fresh)
            if (g != null) pill.showTabs(tabList(g), secAt(g))
            if (shelf.visibility == View.VISIBLE) { address.setText(""); fillShelf(0L) }      // the menu's address agrees too
            reopenAfterLoad = g != null; startCover { page.load(fresh) }      // the offer comes once the start page is in: a page change clears notes
            return
        }
        // R105c: the page dips for 70 ms, the tab goes, the next one comes up out of the dip in 150 ms; its icon shrinks out of the pill
        val wasPrivate = g.tabPrivate(i); val wasSec = g.secOf(i); val secIdx = g.inSec(wasSec).indexOf(i)
        val gone = if (wasSec == g.curSec) tabList(g).getOrNull(secIdx) else null
        veil.animate().cancel()
        veil.animate().alpha(0.6f).setDuration(Design.Motion.FAST).setInterpolator(Design.Motion.LEAVE).withEndAction {
            if (g.closeTabAt(i)) { pill.showTabs(tabList(g), secAt(g), closed = gone, closedAt = if (gone != null) secIdx else -1); if (!wasPrivate) offerReopen(g) }
            veilFrom = SystemClock.uptimeMillis()
            // R110: the menu shows the tabs as they are now (it used to redraw before the tab had gone, and kept the old cards)
            if (shelf.visibility == View.VISIBLE) { address.setText(shownAddress()); fillShelf(0L); homeSpot().let { it.requestFocusFromTouch() || it.requestFocus() } }      // and you are on the tab that is showing now
        }.start()
    }

    private fun tabsLine() = "Tab ${page.tabIndex + 1} of ${page.tabCount}  ·  LB RB switch  ·  X new  ·  hold X close"

    private fun newTab() {
        // R124: the start page's outline fades in over the page (90 ms), the new tab opens behind it, and the outline lifts once
        // the real start page has drawn in the same places. No dimmed old page, no empty frame.
        if (page !is GeckoPage) { pill.showText("Tabs need Firefox’s engine"); return }
        (page as? GeckoPage)?.takeIf { it.isPrivate }?.let { g -> openPrivate(g); return }
        startCover { if (page.newTab(startUrl())) (page as? GeckoPage)?.let { g -> pill.showTabs(tabList(g), secAt(g), opened = secAt(g)) } }
    }

    private var selectHeld = false; private var selectCarried = false; private var selectAt = 0L
    /** R195: Select is down on a page with more than one tab: the pill comes up with this tab picked up, with a tick. */
    private fun liftTab() {
        val g = page as? GeckoPage ?: return
        if (overlay.tuneOpen || xDownAt != 0L) return
        val list = tabList(g); if (list.size < 2) return
        pill.lift(list, secAt(g)); tick(); syncStartProt(); snd(Sounds.Cue.LIFT)
    }
    /** R150: the tab you're on moves one place; the pill shows the row with it in its new place. */
    private fun carryTab(step: Int): Boolean {
        selectCarried = true
        val g = page as? GeckoPage ?: return false
        val before = g.tabIndex; val n = g.moveTab(before, step)
        if (n != before) tourHit("carry")
        if (n == before) {
            // R195: said inside the pill while the row stays in view (it used to swap the whole pill for a line of text)
            if (pill.carrying && pill.isShowing()) { pill.carryStop(step < 0); tick() } else pill.showText(if (step < 0) "This tab is already first" else "This tab is already last")
            snd(Sounds.Cue.EDGE); return false
        }
        tick(); snd(Sounds.Cue.SLOT); val list = tabList(g); val at = secAt(g)
        if (!tipPrefs.getBoolean("carried", false)) tipPrefs.edit().putBoolean("carried", true).apply()      // learned: the pill stops saying how
        pill.carry(list, at, (at - step).coerceIn(0, list.size - 1)); syncStartProt()
        return true
    }
    /** R193: a bumper held while Select is held: the first step at once, the next after 0.4 s, then one every 0.17 s (each
     *  step's slide in the pill takes 0.16 s, so the row is seen moving, never jumping). Stops at either end of the row. */
    private var carryStep = 0; private var carryNextAt = 0L
    private fun carryStart(step: Int, now: Long) { if (carryTab(step)) { carryStep = step; carryNextAt = now + 400L } else carryStep = 0 }
    private fun carryFrame(now: Long) {
        if (carryStep == 0) return
        if (!selectHeld) { carryStep = 0; return }
        if (now >= carryNextAt) { if (carryTab(carryStep)) carryNextAt = now + 170L else carryStep = 0 }
    }
    /**
     * R194: a bumper kept held. The first press has already switched one tab (a tap is unchanged). After 0.4 s the pill goes on
     * along the row, a step every 0.17 s and a little quicker as it goes (0.09 s at most), and only the pill moves: no page is
     * opened on the way, so nothing flashes past. It stops at either end of the row. Letting go opens the tab it is on.
     */
    private var flickStep = 0; private var flickNextAt = 0L; private var flickGap = 170L; private var flickAt = -1
    private fun flickStart(step: Int, now: Long) { if (xDownAt != 0L) return; flickStep = step; flickNextAt = now + 400L; flickGap = 170L; flickAt = -1 }
    private fun flickFrame(now: Long) {
        if (flickStep == 0 || now < flickNextAt) return
        val g = page as? GeckoPage; if (g == null || selectHeld || xDownAt != 0L) { flickStep = 0; flickAt = -1; return }
        val n = g.inSec(g.curSec).size
        if (flickAt < 0) flickAt = secAt(g)
        val to = (flickAt + flickStep).coerceIn(0, n - 1)
        flickGap = max(90L, (flickGap * 0.92f).toLong()); flickNextAt = now + flickGap
        if (to == flickAt) return                                   // at the end of the row: it waits there
        flickAt = to; tick(); pill.showTabs(tabList(g), flickAt, flick = true)
    }
    private fun flickEnd(step: Int) {
        if (flickStep != step) return
        flickStep = 0; val at = flickAt; flickAt = -1; if (at < 0) return
        val g = page as? GeckoPage ?: return
        val target = g.inSec(g.curSec).getOrNull(at)
        if (target != null && target != g.tabIndex) g.showTab(target)
        showTabs()
    }
    /** R193 (Emre: "make sure people are aware that they can move it like that"): while you switch tabs the pill says
     *  "Hold Select to move" in place of the section's name: on its first eight appearances, and never again once you have
     *  carried a tab. Said where it is used, and gone once it is learned. */
    private val tipPrefs by lazy { getSharedPreferences("tips", MODE_PRIVATE) }
    private fun carryHint(tabs: Int): Boolean {
        if (tabs < 2 || tipPrefs.getBoolean("carried", false)) return false
        val n = tipPrefs.getInt("carryHint", 0); if (n >= 8) return false
        if (!pill.isShowing()) tipPrefs.edit().putInt("carryHint", n + 1).apply()
        return true
    }

    private fun switchTab(step: Int) {
        tourHit("switch")
        val g = page as? GeckoPage
        if (g != null) {
            // R134: LB and RB stay in the section you're in; the menu's LT and RT go between sections
            if (g.switchWithin(step)) showTabs(carryHint(g.inSec(g.curSec).size))
            else pill.showText(if (g.isPrivate) "Only one private tab · {X} opens another" else "Only one tab · {X} opens another")
            return
        }
        if (page.switchTab(step)) showTabs()
        else if (page.tabCount <= 1) pill.showText("Only one tab · {X} opens another") else pill.showText("Tabs need Firefox’s engine")
    }

    /** R272 (Emre: "these screens should just allow a simple controller navigation (as well as work with direct touch ofc), make
     *  sure these kinds of screens always work this way"): Thimble's own pages that the steering add-on can't reach ("didn't open",
     *  "kept out") are moved round like a menu. The D-pad and the left stick go from button to button (sent to the page as arrow
     *  keys), A presses the button in the ring (sent as Enter); the page's own script draws the ring. Touch works as on any page. */
    private fun ownScreen() = (page as? GeckoPage)?.let { it.errorShown() || it.gameShown() } == true && shelf.visibility != View.VISIBLE && !overlay.tuneOpen
    /** R308: the game is on screen and has the buttons (no menu or Settings over it). */
    private fun inGame() = (page as? GeckoPage)?.gameShown() == true && shelf.visibility != View.VISIBLE && settings.visibility != View.VISIBLE && !overlay.tuneOpen
    private var onOwnScreen = false
    private var quietUntil = 0L      // R323: the way into the game; no pointer until then
    private fun screenKey(code: Int, down: Boolean): Boolean { if (Lab.on && down) Log.i(TAG, "own screen: key $code"); return when (code) {
        KeyEvent.KEYCODE_DPAD_LEFT -> { menuKey(Dir.LEFT, down, ::screenStep); true }
        KeyEvent.KEYCODE_DPAD_RIGHT -> { menuKey(Dir.RIGHT, down, ::screenStep); true }
        KeyEvent.KEYCODE_DPAD_UP -> { menuKey(Dir.UP, down, ::screenStep); true }
        KeyEvent.KEYCODE_DPAD_DOWN -> { menuKey(Dir.DOWN, down, ::screenStep); true }
        KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER -> { if (down && !inGame()) tick(); pageKey(KeyEvent.KEYCODE_ENTER, if (down) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP); true }
        // R308: in the game B is the game's own (stop, then leave); it never goes Back past it
        KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BACK -> if (inGame()) { pageKey(KeyEvent.KEYCODE_ESCAPE, if (down) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP); true } else false
        else -> false
    } }
    private fun screenStep(d: Dir) {
        val k = when (d) { Dir.LEFT -> KeyEvent.KEYCODE_DPAD_LEFT; Dir.RIGHT -> KeyEvent.KEYCODE_DPAD_RIGHT; Dir.UP -> KeyEvent.KEYCODE_DPAD_UP; Dir.DOWN -> KeyEvent.KEYCODE_DPAD_DOWN }
        tick(); pageKey(k, KeyEvent.ACTION_DOWN); pageKey(k, KeyEvent.ACTION_UP)
    }
    private fun pageKey(code: Int, action: Int) { val t = SystemClock.uptimeMillis()
        page.key(KeyEvent(t, t, action, code, 0, 0, android.view.KeyCharacterMap.VIRTUAL_KEYBOARD, 0, 0, InputDevice.SOURCE_KEYBOARD)) }

    private fun setKeyDir(d: Dir, down: Boolean) {
        val now = SystemClock.uptimeMillis()
        // R252: the echo of a hat press that already moved only joins it (no second step)
        if (down) { if (!pad.keyDown(d, now)) { keyDir = d; if (heldDir == null) heldDir = d } else { keyDir = d; keyTap = d } }
        else { pad.keyUp(d); if (keyDir == d) keyDir = null }
    }
    /**
     * R136: in the menu, Settings and History a D-pad press moves at once, on the press itself, not on the next frame:
     * every press is one step, however fast you tap. Holding still repeats (in [shelfDirections]). The Odin's D-pad also
     * sends a stick-like signal for the same press; that one is matched to the press and never makes a second step.
     */
    /** R252: the Odin's D-pad sends each press as a key and as a hat signal; [PadMerge] makes each press count once. */
    private val pad = PadMerge()
    private fun menuKey(d: Dir, down: Boolean, move: (Dir) -> Unit) {
        val now = SystemClock.uptimeMillis()
        if (down) {
            val moves = pad.keyDown(d, now)
            keyDir = d; keyTap = null
            if (heldDir != d) { heldDir = d; holdCrossed = false; if (moves) move(d); nextRepeatAt = now + 380; repeatGap = 150 }
        } else { pad.keyUp(d); if (keyDir == d) { keyDir = null; keyTap = null; if (heldDir == d && pad.hatOwn != d) heldDir = null } }
    }

    private fun goBack() {
        if (page.canGoBack()) page.goBack()
        else if (backToOpener()) Unit
        else if (!isStart(page.url)) page.load(startUrl())
    }
    /** R163 (Emre: "people can easily return after checking something with virustotal"): B on the first page of a tab opened
     *  from another tab closes it and goes back to that tab, the way Chrome does. It can be reopened like any closed tab. */
    private fun backToOpener(): Boolean {
        val g = page as? GeckoPage ?: return false
        val name = g.openerName() ?: return false
        if (!g.closeTab()) return false
        pill.showText("Back to $name")
        return true
    }

    /** [keepHeld]: R272, from Settings: the press that changed it is still down, so it must not count again as a new one. */
    private fun setMode(m: Mode, keepHeld: Boolean = false) {
        mode = m
        releaseA()
        val w = overlay.width.toFloat(); val h = overlay.height.toFloat()
        wake(SystemClock.uptimeMillis(), w, h)
        if (mode == Mode.HOP) {
            // start on the link nearest to where the pointer was
            val on = boxes.indices.filter { onScreen(boxes[it], w, h) && targets[it].kind != MEDIA }
            focus = on.minByOrNull { boxes[it].distanceTo(px, py) } ?: -1
        } else if (focus in boxes.indices) {
            val b = boxes[focus]; px = b.cx.coerceIn(0f, w); py = b.cy.coerceIn(0f, h)
        }
        // R272 (Emre: "its jumping again with dpad and the stick, i cant select magnetic"): clearing these while the D-pad or
        // stick that changed Steering in Settings was still held made that same push count as a new one (Free → Hop)
        snapT = -1f; if (!keepHeld) { heldDir = null; stickDir = null; pendingDir = null }; placed()
        showLabel(mode.title, mode.sub)
        tick()
    }

    /** LT makes the page smaller (more fits, tall pop-ups too), RT makes it bigger again. */
    private fun pageSize(step: Int) {
        val now = SystemClock.uptimeMillis()
        if (now - lastTriggerAt < 180) return                 // a trigger can arrive as a button and as pressure: count it once
        lastTriggerAt = now
        // R241 (R240-B): LT and RT change this site's size, and Thimble remembers it for the site
        val k = siteKey()
        if (k.isEmpty()) { if (tune.changePage(step)) applyPageSize(); pill.showText("Page size ${tune.pageName}"); return }
        val v = (siteSize() - step).coerceIn(0, Sites.SIZES.size - 1)
        if (v != siteSize()) { Sites.setSize(this, k, (page as? GeckoPage)?.isPrivate == true, v, Sites.fromTune(tune.page)); applyPageSize() }
        pill.showText("Page size ${Sites.SIZE_NAMES[siteSize()]}  ·  $k")
        if (menuFold == "site") fillShelf(0L)
    }
    /** R241: what the This site card says: what this site keeps for itself, in a few words. */
    // ---------------------------------------------------------------- R260: what a site may use
    private class PermAsk(val host: String, val kind: String, val private: Boolean, var done: (Int) -> Unit)
    private val permAsks = ArrayList<PermAsk>()
    private var lastPressAt = 0L
    private var androidPermDone: ((Boolean) -> Unit)? = null
    private fun permGlyph(kind: String) = when (kind) { Perms.LOCATION -> GroupIcons.kind("map-pin"); Perms.MIC -> GroupIcons.kind("mic")
        Perms.NOTIFY -> GroupIcons.kind("bell"); else -> Glyph.CAMERA }
    /** The question in the middle (R260-P1), the page's own question look (R244): the site, what it wants, three answers; B is Not now. */
    private fun askPerm(host: String, kind: String, private: Boolean, done: (Int) -> Unit) {
        var answered = false
        val give: (Int) -> Unit = { a -> if (!answered) { answered = true
            // notifications need Android's own yes as well (Android 13 and later), asked right after yours
            if (kind == Perms.NOTIFY && (a == Perms.ONCE || a == Perms.ALWAYS) && android.os.Build.VERSION.SDK_INT >= 33)
                events.androidPerms(arrayOf("android.permission.POST_NOTIFICATIONS")) { }
            done(a) } }
        if (shelf.visibility == View.VISIBLE) closeShelf()
        val head = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; val pd = (Design.Space.M * dp).toInt(); setPadding(pd, (Design.Space.S * dp).toInt(), pd, (Design.Space.S * dp).toInt())
            addView(text(host, Design.Type.CAPTION, Look.MUTED))
            addView(text(Perms.title(kind), Design.Type.TITLE, Look.TEXT, true), lp(MATCH_PARENT, WRAP_CONTENT, 0f, Design.Space.XS))
            addView(text(Perms.sub(kind), Design.Type.BODY, Look.MUTED), lp(MATCH_PARENT, WRAP_CONTENT, 0f, Design.Space.XS)) }
        val acts = ArrayList<PopAct>()
        acts += PopAct(permGlyph(kind), "Allow this time") { give(Perms.ONCE) }
        if (!private) acts += PopAct(Glyph.CHECK, "Always on this site") { give(Perms.ALWAYS) }
        acts += PopAct(Glyph.CLOSE, "Not now") { give(Perms.NOT_NOW) }
        val c = android.graphics.Rect(0, 0, stageHost.width, stageHost.height)
        popOpen("site", null, null, acts, c, PopAt.CENTRE, header = head, minW = (SITE_POP_W * dp).toInt()) { stageHost.post { give(Perms.NOT_NOW) } }
        popHeldA = false
    }
    /** R260: This site was opened: what this site asked for while you were busy is asked now, one after another. */
    private fun askWaiting(host: String) {
        val a = permAsks.firstOrNull { it.host == host } ?: return
        permAsks.remove(a)
        askPerm(a.host, a.kind, a.private) { r -> a.done(r); stageHost.postDelayed({ askWaiting(host) }, Design.Motion.STANDARD) }
    }
    /** R260: questions from other pages go when the page changes; nothing is kept for them. */
    private fun dropWaiting(host: String) {
        val gone = permAsks.filter { it.host != host }; permAsks.removeAll(gone.toSet()); gone.forEach { it.done(Perms.DROPPED) }
    }

    private fun siteSays(g: GeckoPage, own: Boolean): String {
        val parts = ArrayList<String>()
        if (g.darkOn) parts.add(if (own) "Its own colours" else if (g.darkByOwn) "Its own dark look" else "Dark")
        if (siteSize() != Sites.fromTune(tune.page)) parts.add(Sites.SIZE_NAMES[siteSize()])
        if (g.desktopHere) parts.add("Desktop")
        val host = LinkKey.site(page.url)
        permAsks.firstOrNull { it.host == host }?.let { return Perms.wants(it.kind) }
        if (!g.isPrivate) Perms.kept(this, host).forEach { (k, v) -> parts.add("${Perms.name(k)} ${v.lowercase()}") }
        return parts.joinToString(" · ").ifEmpty { "Size, desktop site" }
    }
    /** R241: whether this site keeps anything of its own (its colours, size or desktop site). */
    private fun siteChanged(g: GeckoPage, own: Boolean) = own || siteSize() != Sites.fromTune(tune.page) || g.desktopHere ||
        permAsks.any { it.host == LinkKey.site(page.url) } || (!g.isPrivate && Perms.kept(this, LinkKey.site(page.url)).isNotEmpty())
    /** R241: the site on screen as [Sites] keys it ("" for the start page and Thimble's own pages). */
    private fun siteKey(): String = if (isStart(page.url)) "" else Sites.key(page.url)
    /** R241: the place in [Sites.SIZES] the page on screen is drawn at. */
    private fun siteSize(): Int = Sites.size(this, siteKey(), (page as? GeckoPage)?.isPrivate == true) ?: Sites.fromTune(tune.page)

    // ---------------------------------------------------------------- R120: marks on a page

    /** The same page, whatever came after # or tracking tags. */
    private fun markKey(u: String?): String {
        if (u.isNullOrEmpty() || isStart(u)) return ""
        return try {
            val p = android.net.Uri.parse(u.substringBefore('#'))
            val keep = p.queryParameterNames.filterNot { it.startsWith("utm_") || it == "fbclid" || it == "gclid" || it == "ref" }
            val b = p.buildUpon().clearQuery(); keep.sorted().forEach { k -> p.getQueryParameters(k).forEach { b.appendQueryParameter(k, it) } }
            b.build().toString().removeSuffix("/")
        } catch (_: Exception) { u.substringBefore('#') }
    }

    /** A note beside the scroll bar. It stays where it is said: at the mark's flag ([atPin]), or where the bar is now. */
    private fun railSay(words: String, atPin: Boolean = false, icon: Int = 0, badge: Boolean = false, y: Float = -1f) {
        railNote = words; railNoteAt = SystemClock.uptimeMillis(); railChipText = ""; railMarkY = -1f
        railNotePin = atPin; railNoteIcon = icon; railNoteBadge = badge
        railNoteY = if (y >= 0f) y else overlay.barCentreY()
    }

    /** Hold R: marks this spot, moves the mark here, or (when the bar is lit: the mark is under it) takes it away. */
    private fun markHere() {
        val g = page as? GeckoPage ?: return
        if (g.isPrivate) { railSay("Private tabs keep no marks"); return }
        val key = markKey(g.url); if (key.isEmpty()) { railSay("This page can’t keep a mark"); return }
        syncPos()
        if (pinCss >= 0f && overlay.pinUnderBar()) { removeMark(true); return }
        page.call("MARK_GET", "") { r ->
            val o = try { r?.let { JSONObject(it) } } catch (_: Exception) { null }
            if (scale <= 0f) return@call
            syncPos()
            val css = posY / scale
            val maxY = page.maxScrollY().toFloat()
            val j = (o ?: JSONObject()).put("y", css.toDouble()).put("fr", if (maxY > 0f) (posY / maxY).toDouble() else 0.0)
            marks.edit().putString(key, j.toString()).apply()
            pinKey = key; pinCss = css
            railSay("Marked · This page opens here", atPin = true, icon = 1)
        }
    }

    private fun liftMarkVeil() {
        if (markVeilAt == 0L) return
        Log.i(TAG, "mark cover lifts after ${SystemClock.uptimeMillis() - markVeilAt} ms from " + Throwable().stackTrace.drop(1).take(3).joinToString(" < ") { "${it.methodName}:${it.lineNumber}" })
        markVeilAt = 0L; veil.animate().cancel()
        releaseHold(60L)                     // R136: the page is back at its mark: the held picture fades now, not before
        veil.animate().alpha(0f).setDuration(Design.Motion.STANDARD).setInterpolator(Design.Motion.ARRIVE).start()
    }

    private fun removeMark(here: Boolean) {
        val y = if (overlay.railPin >= 0f) overlay.pinY() else -1f
        marks.edit().remove(markKey(page.url)).apply(); pinCss = -1f
        railSay(if (here) "Mark removed · Hold again to put it back" else "Mark removed", icon = 2, y = y); railMovedAt = SystemClock.uptimeMillis()
        if (!here) note("Mark removed")
    }

    /**
     * Finds this page's mark by its words; [go]: also takes the page there. R124: the page says where the marked line is and
     * where it is scrolled to now, both in its own units. The page is sent to that exact place, and looked at again until it
     * really sits there twice in a row: a page that is still settling (pictures loading, a reopened tab going back to where
     * it was) is caught and put right before the cover lifts.
     */
    private fun findMark(go: Boolean, tries: Int = 0, looks: Int = 0, good: Int = 0) {
        val key = markKey(page.url); val s = marks.getString(key, null) ?: run { if (go) liftMarkVeil(); return }
        val o = try { JSONObject(s) } catch (_: Exception) { if (go) liftMarkVeil(); return }
        // one piece of text: Firefox's bridge won't carry a list that mixes words and numbers
        val args = JSONObject.quote(JSONObject().put("t", o.optString("t")).put("off", o.optDouble("off", 0.0)).put("f", o.optString("f")).put("h", o.optString("h")).put("ho", o.optDouble("ho", 0.0)).toString())
        page.call("MARK_FIND", args) { r ->
            Log.i(TAG, "mark find go=$go looks=$looks veil=${markVeilAt != 0L} -> $r")
            if (markKey(page.url) != key) return@call
            // a page that has only just loaded may not be listening yet: ask again, a few times, quickly
            if (r == null && tries < 5) { page.view.postDelayed({ if (markKey(page.url) == key) findMark(go, tries + 1, looks, good) }, 300); return@call }
            val a = try { r?.let { org.json.JSONArray(it) } } catch (_: Exception) { null }
            val maxY = page.maxScrollY().toFloat()
            // a tab that has just come back hasn't told us its page size yet: look again shortly, never give up straight away
            if (scale <= 0f) { if (go && looks < 14) page.view.postDelayed({ if (markKey(page.url) == key) findMark(true, 0, looks + 1, good) else liftMarkVeil() }, 110) else if (go) liftMarkVeil(); return@call }
            val css = if (a != null) a.getDouble(0).toFloat() else if (maxY > 0f) o.optDouble("fr", 0.0).toFloat() * maxY / scale else { if (go) liftMarkVeil(); return@call }
            pinCss = max(0f, css)
            if (!go) return@call
            val goal = (css * scale).coerceIn(0f, max(0f, maxY))
            syncPos()
            val at = if (a != null) a.getDouble(1).toFloat() * scale else posY
            val words = if (a != null) "Opened at your mark" else "Opened near your mark · The page has changed"
            if (markVeilAt != 0L) {
                val off = abs(goal - at) > 1.5f * scale
                if (off) { val gp = page as? GeckoPage; gp?.exact = true; page.scrollTo(page.scrollX, goal.roundToInt()); gp?.exact = false }
                if (looks < 14 && a != null && (off || good < 2)) page.view.postDelayed({ if (markKey(page.url) == key) findMark(true, 0, looks + 1, if (off) 0 else good + 1) else liftMarkVeil() }, 110)      // three steady looks: a reopened tab going back to its old place is caught
                else page.view.postDelayed({ liftMarkVeil(); railSay(words, atPin = true, icon = 1) }, 60)      // the word arrives with the page, not before it
                return@call
            }
            if (abs(goal - at) > 8f * dp) { glide.stop(); hopScroll = 0f; latch = ScrollOn.PAGE; restSince = 0L; posY = at; jumpTo = goal; jumpT = 0f; jumpEdge = 0; overlay.edge = 0 }
            railSay(words, atPin = true, icon = 1)
        }
    }

    /** A click on the right stick: straight to the top. With the stick pushed down while clicking: straight to the bottom. */
    private fun jump() {
        tourHit("jump")
        val toBottom = ry > 0.5f
        val maxY = page.maxScrollY().toFloat()
        syncPos()
        val now0 = SystemClock.uptimeMillis()
        // R119 S3: right where a jump landed, a second click goes back to where you were
        if (tune["rail"] == 2 && railMarkY >= 0f && now0 - railMarkAt < 8000L && abs(posY - railGoalY) < overlay.height * 0.25f && jumpT < 0f) {
            val back = railMarkY.coerceIn(0f, maxY); railMarkY = -1f; railGoalY = -1f
            glide.stop(); hopScroll = 0f; pendingDir = null; latch = ScrollOn.PAGE; restSince = 0L
            jumpTo = back; jumpT = 0f; jumpEdge = 0; overlay.edge = 0; railChipText = ""; snd(Sounds.Cue.JUMP); return
        }
        val goal = if (toBottom) maxY else 0f
        if (maxY <= 0f || abs(goal - posY) < 1f) return
        if (tune["rail"] == 2) { railMarkY = posY; railMarkAt = now0; railGoalY = goal }
        glide.stop(); hopScroll = 0f; pendingDir = null
        if (innerMoving) { innerMoving = false; page.call("INNER_VEL", "0,0", null) }
        latch = ScrollOn.PAGE; restSince = 0L
        jumpTo = goal; jumpT = 0f; jumpEdge = if (toBottom) 1 else -1; overlay.edge = jumpEdge; edgeAt = SystemClock.uptimeMillis(); snd(Sounds.Cue.JUMP)
    }

    // ---------------------------------------------------------------- the menu (Y): Thimble's design, round 83

    /** The menu's rows, top to bottom; each is the things in it, left to right. Up and down move between rows, left and right along one. */
    private val groups = ArrayList<List<View>>()
    private lateinit var tabsLabel: TextView
    private lateinit var tabStrip: TabGrid
    private lateinit var tabScroll: GlideH
    private lateinit var quickRow: LinearLayout
    private lateinit var quickScroll: android.widget.HorizontalScrollView
    private lateinit var quickGrid: LinearLayout
    private lateinit var toolsGrid: LinearLayout
    /** R111 (layout A): which folded group is open in the row under the tabs; null = the main row. */
    private var menuFold: String? = null
    private lateinit var addrRow: LinearLayout
    private lateinit var keptCount: TextView
    private lateinit var menuNote: TextView
    private var showDownloads = false
    private var wasHidden = false; private var imeWasUp = false; private var imeFullWas = false; private var leaveArmedAt = 0L
    private var typing = false; private var typingAt = 0L; private var typingShape: Shape? = null
    private var leavingAt = 0L      // a link was followed: nothing is lit until the next page starts (or 1.5 s, if it never does: a download)
    private var menuXAt = 0L; private var menuXHeld = false
    /** R134: which tab section the menu shows: your tabs, or private tabs. LT and RT switch it. */
    private var menuPrivate = false
    /** R234 (R233-D1, Emre "1. A"): the menu shows Resting, the third section, next to Tabs. */
    private var menuResting = false
    /** R236: the group the menu shows (null = not a group). */
    private var menuGroup: String? = null
    /** The section the menu shows: "P" private, "" Tabs, "R" Resting, or a group's id (GeckoPage.inSec's keys). */
    private fun menuSec(): String = if (menuPrivate) "P" else if (menuResting) "R" else menuGroup ?: ""
    private fun secTag(key: String) = when (key) { "P" -> "secP"; "" -> "secT"; "R" -> "secR"; else -> "secG$key" }
    /** Notes about what you did in the menu, shown above it (R152 closed tabs; R234 resting and kept tabs). */
    private val MENU_NOTES = setOf("closed", "rested", "keeptab", "group", "moved", "always", "route")
    private var restBatch: List<GeckoPage.Resting> = emptyList()
    private var restSub = ""
    private var lastTidy = 0L

    /** R234: moves the tabs you haven't opened for a while to Resting (Settings → Browsing → Tidy tabs). At most once an hour.
     *  The note waits for the next time you open the menu (Emre: "2. A … as long as it doesn't clash with anything"). */
    private fun tidyTabs(force: Boolean = false) {
        val g = page as? GeckoPage ?: return
        if (!g.ready || isFinishing) return
        val now = SystemClock.uptimeMillis()
        if (!force && lastTidy != 0L && now - lastTidy < Rest.EVERY_MS) return
        lastTidy = now
        val b = g.tidy(Rest.pace(tune["rest"]))
        if (b.isEmpty()) return
        Log.i(TAG, "tidy: ${b.size} tabs went to Resting")
        restBatch = b + restBatch; restSub = Rest.noteSub(tune["rest"])
        pill.showTabs(tabList(g), secAt(g))
        if (shelf.visibility == View.VISIBLE) { fillShelf(0L); restNote() }
    }
    private fun restNote() {
        val g = page as? GeckoPage ?: return
        val b = restBatch; if (b.isEmpty()) return
        restBatch = emptyList()
        postNote(Note("rested", "${SystemClock.uptimeMillis()}", Rest.noteTitle(b.size), restSub, question = true, yes = "Undo", no = "Leave them resting", oneTap = true, glyph = Glyph.MOON, hosts = b.map { hostOf(it.url) }) { yes ->
            if (yes) { g.undoRest(b.filter { it in g.resting }); if (menuResting && g.resting.isEmpty()) menuResting = false
                if (shelf.visibility == View.VISIBLE) { fillShelf(0L); choose(homeSpot()) }; pill.showTabs(tabList(g), secAt(g)) } })
    }
    // ---------------------------------------------------------------- R236: your own groups (R235, R236-G1–G4)

    private var foldTab = -1            // the tab that moves into the group being made (-1: none)
    private var foldGroup: String? = null   // the group whose icon is being picked

    /** R236 (R234-I1, Emre: "2. A … allow users to select if they want the icon look without text whenever"): when the
     *  sections don't fit beside History, Downloads and Settings, they show as icons, the one on show keeping its name; then
     *  those three lose their names too. Settings → Look → Tab sections: Icons only does it always. Measured before the
     *  first frame, so nothing jumps. */
    private val testGroupIds = ArrayList<String>()
    private fun fitSections() {
        val chips = (0 until secLine.childCount).map { secLine.getChildAt(it) }.filter { (it.tag as? String)?.startsWith("sec") == true }
        val chosen = secTag(menuSec())
        fun names(all: Boolean) = chips.forEach { c -> c.findViewWithTag<View>("secName")?.visibility = if (all || c.tag == chosen) View.VISIBLE else View.GONE }
        fun labels(on: Boolean) = (0 until quickGrid.childCount).forEach { k -> quickGrid.getChildAt(k).findViewWithTag<View>("qName")?.visibility = if (on) View.VISIBLE else View.GONE }
        // R239: Look → Tab sections. Automatic: names while they fit, then the buttons' names, then the sections' names step aside
        // (the one on show keeps its name). Icons only: just the one on show is named. Names always: every section keeps its name.
        val mode = tune["secicons"]
        // R273 (Emre): Icons only also takes the words off History, Downloads and Settings
        labels(mode != 1); names(mode != 1)
        val room = (overlay.width.takeIf { it > 0 } ?: Screen.w(this@MainActivity)) - (2 * MENU_INSET * dp).toInt()
        fun need(): Int {
            secLine.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
            val q = if (quickGrid.parent === secRow) { quickGrid.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED); quickGrid.measuredWidth + (Design.Space.L * dp).toInt() } else 0
            return secLine.measuredWidth + q
        }
        val n0 = need(); if (n0 > room || mode == 1) labels(false)
        val n1 = need(); if (n1 > room && mode == 0) names(false)
        // still too many: the sections glide like the tab row, to whichever one you're on
        secScroll.snap = true; chips.firstOrNull { it.tag == chosen }?.let { c -> secScroll.post { secScroll.snap = true; secScroll.bring(c) } }
    }

    /** R236-G1: the New group fold, where the tabs were: ready names (each brings its icon), or Type a name. [forTab]: a tab
     *  that moves into the new group. */
    private fun groupFoldOpen(forTab: Int?) {
        if (page !is GeckoPage) return
        foldTab = forTab ?: -1; foldGroup = null; menuFold = "newgroup"; fillShelf(0L)
        toolsGrid.findViewWithTag<View>("fold0")?.let { choose(it) }; hints.show("menu-fold")
    }
    /** R236-G4 → Change icon: the icon set (R234-I2) where the tabs were, the group's own icon marked. */
    private fun iconFoldOpen(gid: String) {
        val g = page as? GeckoPage ?: return; val gr = g.groupById(gid) ?: return
        foldGroup = gid; menuFold = "icons"; fillShelf(0L)
        (toolsGrid.findViewWithTag<View>("ic:${gr.icon}") ?: toolsGrid.findViewWithTag("fold0")).let { choose(it) }; hints.show("menu-fold")
    }
    private fun foldFill(g: GeckoPage) {
        fun pillOf(tag: String, icon: Int, label: String, act: () -> Unit) = pressable(LinearLayout(this), tag, Design.Corner.pill(SettingsPage.CTL_H), act).apply {
            background = Look.box(dp, Design.Corner.pill(SettingsPage.CTL_H), Look.SURFACE); orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding((Design.Space.M * dp).toInt(), 0, (Design.Space.L * dp).toInt(), 0)
            addView(Glyph(this@MainActivity, icon).apply { color = Look.TEXT }, LinearLayout.LayoutParams((Design.Size.ICON_S * dp).toInt(), (Design.Size.ICON_S * dp).toInt()))
            addView(text(label, Design.Type.BODY, Look.TEXT), lp(WRAP_CONTENT, WRAP_CONTENT, Design.Space.S))
        }
        fun row(cells: List<View>, gap: Float = Design.Space.S) = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            cells.forEachIndexed { k, v -> addView(v, LinearLayout.LayoutParams(WRAP_CONTENT, (SettingsPage.CTL_H * dp).toInt()).apply { marginStart = if (k == 0) 0 else (gap * dp).toInt() }) } }
        if (menuFold == "newgroup") {
            menuLabel = "New group  ·  its icon comes with the name"; menuLabelShow()
            val all = Groups.READY.mapIndexed { k, (name, icon) -> pillOf("fold$k", GroupIcons.kind(icon), name) { makeGroup(name, icon) } } +
                pillOf("foldType", GroupIcons.kind("keyboard"), "Type a name") { typeGroupName() }
            listOf(all.take(5), all.drop(5)).forEach { cells -> toolsGrid.addView(row(cells), lp(MATCH_PARENT, WRAP_CONTENT, 0f, if (toolsGrid.childCount == 0) 0f else Design.Space.S)); groups.add(cells) }
            return
        }
        val gr = g.groupById(foldGroup) ?: return
        menuLabel = "Icon for ${gr.name}"; menuLabelShow()
        // three rows of the seven kinds, each kind under its small name (R234-I2), so the set fits where the tabs were
        val sets = Groups.ICONS
        listOf(sets.subList(0, 2), sets.subList(2, 5), sets.subList(5, 7)).forEachIndexed { r, part ->
            val tiles = ArrayList<View>()
            val line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            part.forEachIndexed { k, (name, icons) ->
                val block = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL
                    addView(text(name, Design.Type.CAPTION, Look.MUTED), lp(WRAP_CONTENT, WRAP_CONTENT, 0f, 0f))
                    addView(LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL
                        icons.forEachIndexed { n, ic ->
                            val t = pressable(FrameLayout(this@MainActivity), "ic:$ic", Design.Corner.M) {
                                g.setGroupIcon(gr.id, ic); menuFold = null; foldGroup = null; showMenuOn(gr.id) }.apply {
                                background = Look.box(dp, Design.Corner.M, Look.SURFACE); contentDescription = ic; isActivated = ic == gr.icon
                                addView(Glyph(this@MainActivity, GroupIcons.kind(ic)).apply { color = if (ic == gr.icon) Look.TEXT else Look.MUTED },
                                    FrameLayout.LayoutParams((Design.Size.ICON * dp).toInt(), (Design.Size.ICON * dp).toInt(), Gravity.CENTER))
                            }
                            addView(t, LinearLayout.LayoutParams((SettingsPage.CTL_H * dp).toInt(), (SettingsPage.CTL_H * dp).toInt()).apply { marginStart = if (n == 0) 0 else (Design.Space.S * dp).toInt() }); tiles.add(t)
                        }
                    }, lp(WRAP_CONTENT, WRAP_CONTENT, 0f, Design.Space.XS))
                }
                line.addView(block, lp(WRAP_CONTENT, WRAP_CONTENT, if (k == 0) 0f else Design.Space.XL))
            }
            toolsGrid.addView(line, lp(MATCH_PARENT, WRAP_CONTENT, 0f, if (r == 0) 0f else Design.Space.M)); groups.add(tiles)
        }
    }
    /** Opens the menu (if it isn't) on group [gid], with its chip chosen. */
    private fun showMenuOn(gid: String?, chooseTab: Int = -1) {
        if (shelf.visibility != View.VISIBLE) openShelf()
        menuPrivate = false; menuResting = false; menuGroup = gid; menuFold = null; fillShelf(0L)
        ((if (chooseTab >= 0) tabStrip.findViewWithTag<View>("tab$chooseTab") else null) ?: secRow.findViewWithTag(secTag(gid ?: "")))?.let { choose(it) } ?: choose(homeSpot())
        hints.show("menu")
    }
    private fun makeGroup(name: String, icon: String) {
        val g = page as? GeckoPage ?: return
        val gr = g.newGroup(name, icon); val t = foldTab; foldTab = -1; menuFold = null
        Log.i(TAG, "group: made ${gr.name} (${gr.icon})")
        if (t >= 0) moveTabTo(t, gr.id)
        else { showMenuOn(gr.id); postNote(Note("group", "${SystemClock.uptimeMillis()}", "Made ${gr.name}", "Hold {A} on a tab to move it in", glyph = GroupIcons.kind(gr.icon))) }
    }
    /** "Type a name" (new group) or Rename ([rename] = the group's id): quick search's box takes the name. */
    private fun typeGroupName(rename: String? = null) {
        val g = page as? GeckoPage ?: return
        val ft = foldTab; val old = rename?.let { g.groupById(it) }
        menuFold = null; closeShelf()
        quickNameHint = if (old != null) "New name for ${old.name}" else "Name the group"
        quickName = { w -> if (old != null) { g.renameGroup(old.id, w); showMenuOn(old.id) } else { foldTab = ft; makeGroup(w, Groups.iconFor(w)) } }
        openQuick()
    }
    /** Moves tab [i] into group [gid] (null = Tabs), shows that section, and offers to send its site there every time. */
    private fun moveTabTo(i: Int, gid: String?) {
        val g = page as? GeckoPage ?: return
        val ref = g.tabRef(i); val was = g.moveToGroup(i, gid); val u = g.tabUrl(i); val site = if (u == null || isStart(u)) "" else hostOf(u)
        val gr = g.groupById(gid); val name = gr?.name ?: "Tabs"; val glyph = gr?.let { GroupIcons.kind(it.icon) } ?: Glyph.BEHIND
        showMenuOn(gid, i); pill.showTabs(tabList(g), secAt(g))
        if (gr != null && site.isNotEmpty() && !g.routedHere(i)) {
            shelf.post { nextTimeOpen(g, ref, gr, site, u, name, glyph) }
        }
        else postNote(Note("moved", "${SystemClock.uptimeMillis()}", "Moved to $name", site.ifEmpty { "Start page" }, question = true, yes = "Undo", no = "Keep it there", oneTap = true, glyph = glyph) { yes ->
            if (yes) { val j = g.indexOfRef(ref); if (j >= 0) { g.moveToGroup(j, was); if (shelf.visibility == View.VISIBLE) showMenuOn(was, j) } } })
    }
    /** R309-B (Emre: "select the whole GitHub domain"); R317: right on the tab, how much of its site opens in [gr] next time.
     *  Falls back to a note when the tab's card isn't on screen. */
    private fun nextTimeOpen(g: GeckoPage, ref: Any?, gr: Groups.Group, site: String, u: String?, name: String, glyph: Int, title: String = "Moved to $name \u00b7 and next time?") {
        val j = g.indexOfRef(ref); val card = if (j >= 0) shelf.findViewWithTag<View>("tab$j") else null
        if (card == null || shelf.visibility != View.VISIBLE || pop != null) {
            postNote(Note("moved", "${SystemClock.uptimeMillis()}", "Moved to $name", "Always open $site there?", question = true, yes = "Always", no = "Just this tab", oneTap = true, glyph = glyph) { yes ->
                if (yes) alwaysOpen(site, gr.id) })
            return
        }
        val part = Groups.part(u)
        val acts = ArrayList<PopAct>()
        acts += PopAct(GroupIcons.kind("globe"), "All of $site") { alwaysOpen(site, gr.id) }
        if (part != null) acts += PopAct(GroupIcons.kind("corner-down-right"), "Only this page") { alwaysOpen(part.first, gr.id) }
        acts += PopAct(Glyph.CHECK, "Just this tab") {}
        popOpen("moved", card, title, acts, rectIn(card), PopAt.ABOVE) { if (shelf.visibility == View.VISIBLE && tabMoving < 0) hints.show("menu") }
    }
    /** "Always open [site] in" group [gid]: the rule, every open tab of the site moves there, and one note with Undo. */
    private fun alwaysOpen(site: String, gid: String, after: (() -> Unit)? = null) {
        val g = page as? GeckoPage ?: return; val gr = g.groupById(gid) ?: return
        val undo = g.alwaysOpen(site, gid) ?: return
        Log.i(TAG, "group: $site always opens in ${gr.name}")
        if (shelf.visibility == View.VISIBLE) { fillShelf(0L); choose(homeSpot()) }; pill.showTabs(tabList(g), secAt(g))
        after?.invoke()
        postNote(Note("always", "${SystemClock.uptimeMillis()}", "${Groups.said(site)} opens in ${gr.name}", "From any tab or app", question = true, yes = "Undo", no = "Keep it", oneTap = true, glyph = GroupIcons.kind(gr.icon)) { yes ->
            if (yes) { undo(); if (shelf.visibility == View.VISIBLE) { fillShelf(0L); choose(homeSpot()) }; after?.invoke() } })
    }
    /** R236-G2: Move to group: the groups (not the one it's in), Tabs when it's in a group, and New group. */
    private fun moveMenuOpen(i: Int) {
        val g = page as? GeckoPage ?: return; val card = shelf.findViewWithTag<View>("tab$i") ?: return
        val here = g.tabGroup(i); val acts = ArrayList<PopAct>()
        val site = g.tabUrl(i)?.takeUnless { isStart(it) }?.let { hostOf(it) }?.takeIf { it.isNotEmpty() }
        if (here != null && site != null && !g.routedHere(i)) g.groupById(here)?.let { gr -> val ref = g.tabRef(i); val u = g.tabUrl(i)
            acts += PopAct(GroupIcons.kind("corner-down-right"), "Open here next time\u2026") { shelf.post { nextTimeOpen(g, ref, gr, site, u, gr.name, GroupIcons.kind(gr.icon), "Next time, in ${gr.name}") } } }
        g.groups.filter { it.id != here }.forEach { gr -> acts += PopAct(GroupIcons.kind(gr.icon), gr.name) { moveTabTo(i, gr.id) } }
        if (here != null) acts += PopAct(Glyph.BEHIND, "Tabs") { moveTabTo(i, null) }
        acts += PopAct(Glyph.PLUS, "New group") { groupFoldOpen(i) }
        popOpen("move", card, "Put it in", acts, rectIn(card), PopAt.ABOVE) { if (shelf.visibility == View.VISIBLE && tabMoving < 0) hints.show("menu") }
    }
    /** R236-G4: hold A on a group: rename it, change its icon, stop a site opening there, or delete it. */
    private fun groupMenuOpen(gid: String) {
        val g = page as? GeckoPage ?: return; val gr = g.groupById(gid) ?: return
        val chip = secRow.findViewWithTag<View>("secG$gid") ?: return
        val acts = ArrayList<PopAct>()
        acts += PopAct(GroupIcons.kind("pencil"), "Rename") { typeGroupName(gid) }
        acts += PopAct(GroupIcons.kind(gr.icon), "Change icon") { iconFoldOpen(gid) }
        // R317: the group's sites are looked after in one place (Settings › Browsing › Groups); here, the way there
        acts += PopAct(Glyph.PLUS, "Add sites\u2026") { val n = g.groups.indexOfFirst { it.id == gid }; closeShelf(); settingsAgainAt(if (n in 0..7) "grp$n" else "grp_add") }
        gr.sites.toList().forEach { site -> acts += PopAct(Glyph.TRASH, "Remove ${Groups.said(site)}", danger = true) {
            g.stopOpening(site, gid); fillShelf(0L); choose(secRow.findViewWithTag("secG$gid") ?: homeSpot())
            postNote(Note("always", "${SystemClock.uptimeMillis()}", "${Groups.said(site)} opens anywhere", "No longer always in ${gr.name}", question = true, yes = "Undo", no = "Keep it", oneTap = true, glyph = GroupIcons.kind(gr.icon)) { yes ->
                if (yes) { g.alwaysOpen(site, gid); if (shelf.visibility == View.VISIBLE) fillShelf(0L) } }) } }
        acts += PopAct(Glyph.TRASH, "Delete group", danger = true) {
            val undo = g.deleteGroup(gid) ?: return@PopAct
            menuGroup = null; fillShelf(0L); choose(homeSpot()); pill.showTabs(tabList(g), secAt(g))
            postNote(Note("group", "${SystemClock.uptimeMillis()}", "Deleted ${gr.name}", "Its tabs went back to Tabs", question = true, yes = "Undo", no = "Keep it deleted", oneTap = true, glyph = Glyph.TRASH) { yes ->
                if (yes) { undo(); if (shelf.visibility == View.VISIBLE) showMenuOn(gid) } })
        }
        popOpen("group", chip, null, acts, rectIn(chip), PopAt.ABOVE) { if (shelf.visibility == View.VISIBLE) hints.show("menu") }
    }
    /** Hold X on a group: its tabs close (Undo brings them back); the group stays. */
    private fun closeGroupTabs(gid: String) {
        val g = page as? GeckoPage ?: return
        val b = g.closeMany(g.inSec(gid)); secRing = null
        fillShelf(0L); choose(homeSpot()); hints.show("menu"); pill.showTabs(tabList(g), secAt(g)); closedNote(g, b)
    }
    /** A page went to the group its site always opens in: one note, and Select opens it where you asked for it instead. */
    private fun routedNote(group: String, u: String, undo: () -> Unit) {
        val g = page as? GeckoPage ?: return
        val icon = g.groups.firstOrNull { it.name == group }?.icon
        showTabs(); if (shelf.visibility == View.VISIBLE) { fillShelf(0L); choose(homeSpot()) }
        postNote(Note("route", "${SystemClock.uptimeMillis()}", "Opened in $group", hostOf(u), question = true, yes = "Open here instead", no = "Keep it there", oneTap = true, glyph = icon?.let { GroupIcons.kind(it) } ?: Glyph.BEHIND) { yes ->
            if (yes) { undo(); showTabs() } })
    }

    /** R234: A on a resting card: it goes back to Tabs as it was, and opens. */
    private fun restOpen(k: Int) {
        val g = page as? GeckoPage ?: return; val r = g.resting.getOrNull(k) ?: return
        menuResting = false; menuPrivate = false
        if (g.wakeResting(r) >= 0) { closeShelf(); showTabs() }
    }
    /** R234: hold X on a resting card closes it (into Recently closed, like any tab), with Undo. */
    private fun restClose(k: Int) {
        val g = page as? GeckoPage ?: return; val r = g.resting.getOrNull(k) ?: return
        val c = g.closeResting(r) ?: return
        if (g.resting.isEmpty()) menuResting = false
        fillShelf(0L); hints.show("menu"); choose(tabStrip.findViewWithTag("rest${k.coerceAtMost(g.resting.size - 1)}") ?: homeSpot())
        postNote(Note("closed", "${SystemClock.uptimeMillis()}", "Closed 1 tab", "Also in History", question = true, yes = "Undo", no = "Keep closed", oneTap = true, glyph = Glyph.CLOSE, hosts = listOf(hostOf(r.url))) { yes ->
            if (yes) { g.unclose(c, r, k); if (shelf.visibility == View.VISIBLE) { fillShelf(0L); choose(homeSpot()) } } })
    }
    private lateinit var secRow: LinearLayout
    /** R239: the sections themselves, in a row that glides like the tab row when they don't all fit; History, Downloads and
     *  Settings sit outside it, so they can never be pushed off the screen. */
    private lateinit var secLine: LinearLayout
    private lateinit var secScroll: GlideH
    private lateinit var toolsMark: ProtectionMark
    private var secRing: XRing? = null
    private var tabRing: CloseBar? = null; private var tabRingCard: View? = null; private var tabRingSite: CharSequence? = null
    /** R365-B: the hold-X line on a tab card goes, and the card's words, brightness and close mark come back. */
    private fun tabRingOff() { val r = tabRing ?: return; val c = tabRingCard as? FrameLayout; tabRing = null; tabRingCard = null
        (r.parent as? android.view.ViewGroup)?.removeView(r)
        if (c != null) { c.clipToOutline = false; for (k in 0 until c.childCount) c.getChildAt(k).alpha = 1f
            c.findViewWithTag<View>("cardx")?.alpha = if (c.hasFocus() || c.isFocused) 1f else 0.5f
            tabRingSite?.let { t -> c.findViewWithTag<TextView>("cardsite")?.text = t } }
        tabRingSite = null }
    private var duskLine: View? = null
    private fun privateLine() {
        val dusk = (page as? GeckoPage)?.isPrivate == true
        duskLine?.visibility = if (dusk) View.VISIBLE else View.GONE
        // R138: in a private tab the scroll bar, the mark, Fine-tune's chosen row and the loading line are Dusk too
        overlay.accent = if (dusk) Look.DUSK else Look.PINE
        overlay.loadColour = if (dusk) Look.DUSK else Look.PINE
        // R139: the bar at rest in real Dusk (the lifted cut read as grey-white); its dark hairline keeps it clear on light pages
        overlay.railRest = if (dusk) Look.DUSK else Look.RAIL
        if (::loadLine.isInitialized) loadLine.background = Look.topLine(dp, overlay.loadColour)
        overlay.invalidate()
    }
    private var noteUntil = 0L

    private fun lp(w: Int, h: Int, start: Float = 0f, top: Float = 0f) = LinearLayout.LayoutParams(w, h).apply { marginStart = (start * dp).toInt(); topMargin = (top * dp).toInt() }

    /**
     * R152: the bar that takes the search box's place while you're picking several (History, Downloads). Neutral like the box
     * it replaces, with the Pine ring for "picking"; the buttons are plain badge-and-words on it (no grey chips on a tint),
     * 15 sp, full-strength text, so they read at a glance.
     */
    private fun pickBar(count: TextView, keys: List<Triple<String, String, () -> Unit>>, high: Float = Design.Size.CONTROL) = LinearLayout(this).apply {
        // R220: a pill of its own height (it was corner 22 whatever its height, clamped in the menu's 40 row) with the app's ring;
        // its buttons are pills 4 inside it (corner = the bar's less 4), so the two curves run side by side at any height
        val inner = high - 2 * PICK_IN
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        background = android.graphics.drawable.GradientDrawable().apply { setColor(Look.SURFACE); cornerRadius = Design.Corner.pill(high) * dp; setStroke((Look.RING * dp).toInt(), Look.PINE) }
        setPadding((Design.Space.L * dp).toInt(), 0, (PICK_IN * dp).toInt(), 0); visibility = View.INVISIBLE; alpha = 0f
        addView(CheckMark(this@MainActivity).apply { state = 1 }, LinearLayout.LayoutParams((Design.Size.ICON_S * dp).toInt(), (Design.Size.ICON_S * dp).toInt()))
        addView(count, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = (Design.Space.M * dp).toInt() })
        keys.forEach { (k, what, act) ->
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                background = Look.box(dp, Design.Corner.inner(Design.Corner.pill(high), PICK_IN), 0); setPadding((Design.Space.M * dp).toInt(), 0, (Design.Space.M * dp).toInt(), 0)
                isClickable = true; focusable = View.NOT_FOCUSABLE; setOnClickListener { act() }
                addView(text("", Design.Type.TITLE, Look.TEXT).apply { text = inline.spanned(k) })
                addView(text(what, Design.Type.TITLE, Look.TEXT), lp(WRAP_CONTENT, WRAP_CONTENT, Design.Space.S))
            }, LinearLayout.LayoutParams(WRAP_CONTENT, (inner * dp).toInt()).apply { marginStart = (PICK_IN * dp).toInt() })
        }
    }

    private fun text(t: String, size: Float, colour: Int, bold: Boolean = false) = TextView(this).apply {
        text = t; textSize = size; setTextColor(colour); maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
        if (bold) typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, 600, false)
        includeFontPadding = false
    }

    /** Anything in the menu you can choose: one clear look for "chosen" (Pine ring), one for pressed, the same for touch and controller. */
    private fun <T : View> pressable(v: T, name: String, radius: Float = 12f, act: () -> Unit): T = v.apply {
        tag = name; isFocusable = true; isClickable = true; defaultFocusHighlightEnabled = false
        background = Look.box(dp, radius); setOnClickListener { act() }
    }

    private fun iconButton(kind: Int, name: String, act: () -> Unit) = pressable(FrameLayout(this), name, 24f, act).apply {
        addView(Glyph(this@MainActivity, kind), FrameLayout.LayoutParams((Design.Size.ICON * dp).toInt(), (Design.Size.ICON * dp).toInt(), Gravity.CENTER))
    }

    /** A chip in the quick row: a small icon, a name and, when it has one, its state ("On", "2"). */
    private fun chip(kind: Int, name: String, label: String, state: String, act: () -> Unit) = pressable(LinearLayout(this), name, 24f, act).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        setPadding((Design.Space.L * dp).toInt(), 0, (Design.Space.L * dp).toInt(), 0)
        addView(Glyph(this@MainActivity, kind).apply { color = Look.MUTED }, LinearLayout.LayoutParams((Design.Size.ICON_S * dp).toInt(), (Design.Size.ICON_S * dp).toInt()))
        addView(text(label, Design.Type.BODY, Look.TEXT).apply { tag = "qName" }, lp(WRAP_CONTENT, WRAP_CONTENT, Design.Space.S))
        if (state.isNotEmpty()) addView(text(state, Design.Type.BODY, Look.MUTED), lp(WRAP_CONTENT, WRAP_CONTENT, Design.Space.S))
    }

    /** R112 (layout A): a button in the row under the tabs. All of them share the row evenly, each with its icon and name centred as one group. */
    private fun evenChip(kind: Int, name: String, label: String, state: String, more: Boolean, act: () -> Unit) = pressable(LinearLayout(this), name, 24f, act).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
        addView(Glyph(this@MainActivity, kind).apply { color = if (kind == Glyph.THIMBLE) Look.PINE else Look.MUTED }, LinearLayout.LayoutParams((Design.Size.ICON_S * dp).toInt(), (Design.Size.ICON_S * dp).toInt()))
        addView(text(label, Design.Type.BODY, Look.TEXT), lp(WRAP_CONTENT, WRAP_CONTENT, Design.Space.S))
        if (state.isNotEmpty()) addView(text(state, Design.Type.BODY, Look.MUTED), lp(WRAP_CONTENT, WRAP_CONTENT, Design.Space.S))
        if (more) addView(Glyph(this@MainActivity, Glyph.CHEVRON).apply { color = Look.MUTED }, LinearLayout.LayoutParams((Design.Size.ICON_XS * dp).toInt(), (Design.Size.ICON_XS * dp).toInt()).apply { marginStart = (Design.Space.XS * dp).toInt() })
    }

    /** R112 (layout B): a tile, the icon above its name, the two centred as one block by what you see (the icon's lines and the letters), not by their boxes. */
    private fun tile(kind: Int, name: String, label: String, state: String, act: () -> Unit) = pressable(LinearLayout(this), name, 14f, act).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
        addView(Glyph(this@MainActivity, kind).apply { color = if (kind == Glyph.THIMBLE) Look.PINE else Look.MUTED }, LinearLayout.LayoutParams((Design.Size.ICON_S * dp).toInt(), (Design.Size.ICON_S * dp).toInt()))
        addView(text(if (state.isEmpty()) label else "$label  ·  $state", Design.Type.CAPTION, Look.TEXT), lp(WRAP_CONTENT, WRAP_CONTENT, 0f, Design.Space.XS))
        setPadding(0, (TILE_NUDGE * dp).toInt(), 0, 0)
    }

    /** R112: one thing in Page tools, built like a tab card: its name, and under it what it is set to. Pine when it is on. */
    private fun toolCard(kind: Int, name: String, title: String, state0: String, on: Boolean, flip: Boolean = false, act: () -> Unit) = pressable(LinearLayout(this), name, 14f, act).apply {
        val state = if (holdTag == name && holdAt != 0L) "Loading the page again…" else state0
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        setPadding((Design.Space.L * dp).toInt(), 0, (Design.Space.L * dp).toInt(), 0)
        addView(Glyph(this@MainActivity, kind).apply { color = if (on) Look.PINE_TEXT else Look.MUTED; if (flip) rotation = 180f }, LinearLayout.LayoutParams((Design.Size.ICON * dp).toInt(), (Design.Size.ICON * dp).toInt()))
        addView(LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.VERTICAL
            addView(text(title, Design.Type.BODY, Look.TEXT, true)); addView(text(state, Design.Type.CAPTION, if (on) Look.PINE_TEXT else Look.MUTED), lp(MATCH_PARENT, WRAP_CONTENT, 0f, Design.Space.XS))
        }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = (Design.Space.L * dp).toInt() })
    }

    /**
     * R250 (R250-1 A, Emre: "A"): forget one site. Its sign-ins (cookies), what it stored on the device and its cached files
     * go; Thimble's own settings for it (colours, size) and your History stay. Asked once, because it can't be undone.
     */
    private fun forgetSiteAsk(g: GeckoPage, host: String) {
        val site = LinkCheck.site(host)
        if (site.isEmpty()) return
        closeShelf()
        postNote(Note("forget", "${SystemClock.uptimeMillis()}", "Forget $site?", "Signs you out and clears what it saved", question = true, yes = "Forget", no = "Keep it", glyph = Glyph.TRASH, careful = true) { yes ->
            if (!yes) return@Note
            Perms.reset(this, site)      // R260: what it was allowed goes too
            g.forgetSite(site) { ok ->
                Log.i(TAG, "forget site: ${if (ok) "done" else "failed"}")
                // the page loads again first (leaving a page clears its notes), then the note says it's done
                if (ok) { if (hostOf(g.url) == host) g.reload()
                    stageHost.postDelayed({ postNote(Note("forgot", "${SystemClock.uptimeMillis()}", "Forgot $site", "You’re signed out there", glyph = Glyph.TRASH)) }, 700L) }
                else postNote(Note("forgot", "${SystemClock.uptimeMillis()}", "Couldn’t forget $site", "Try again", glyph = Glyph.CLOSE)) }
        })
    }

    /** Out of Page tools, back to the tabs, on the Page tools button. */
    private fun menuFoldBack() { if (menuFold == "site") { menuFold = "tools"; fillShelf(0L); toolsGrid.findViewWithTag<View>("darksite")?.let { choose(it) }; hints.show("tools"); return }
        val was = menuFold; val gid = foldGroup; menuFold = null; foldTab = -1; foldGroup = null; fillShelf(0L)
        (if (was == "tools") addrRow.findViewWithTag<View>("tools") else secRow.findViewWithTag(if (was == "icons" && gid != null) "secG$gid" else "secNew"))?.let { choose(it) }; hints.show("menu") }
    /**
     * Closes a whole section. Private tabs are forgotten and you stay in the menu, on your tabs.
     * R135: closing your tabs never quits the app: the menu closes on a fresh start page, and Select brings them all back.
     */
    private fun closeSection(private: Boolean) {
        val g = page as? GeckoPage ?: return
        val batch = g.closeSection(private, startUrl())
        secRing = null
        if (!private) {
            closeShelf()
            if (batch.isNotEmpty()) reopenBatch = batch
            reopenAfterLoad = batch.isNotEmpty()
            pill.showTabs(tabList(g), secAt(g))
            return
        }
        menuPrivate = g.isPrivate
        address.setText(shownAddress()); fillShelf(0L); choose(homeSpot()); hints.show("menu")
        showLabel("Private tabs forgotten", "")
    }
    /** R135: the tabs a whole-section close took, until the note about them is answered or goes. */
    private var reopenBatch: List<GeckoPage.Closed>? = null

    private fun openTools() { if (page !is GeckoPage) return; menuFold = "tools"; fillShelf(0L); toolsGrid.findViewWithTag<View>("dark")?.let { choose(it) }; hints.show("tools") }
    /** The outer line of the protection sign: the ad blocker. While it is still installing it counts as on (it will be in a moment). */
    /** R135: before Firefox has said whether the ad blocker is on (the first second after launch), the last known answer stands, so the logo never plays a change that didn't happen. */
    private fun adsOn(g: GeckoPage): Boolean {
        val p = getSharedPreferences("prot", MODE_PRIVATE)
        if (g.uBlock == "not checked") return p.getBoolean("ads", true)
        val on = g.blockerOn || g.uBlock == "installing"
        if (p.getBoolean("ads", true) != on) p.edit().putBoolean("ads", on).apply()
        return on
    }

    private fun buildShelf() {
        address = object : EditText(this) {
            // R232: the suggestions under the menu's address get their buttons first (R3 in, D-pad, A, B), like quick search's
            override fun onKeyPreIme(keyCode: Int, event: KeyEvent): Boolean = (sugHost == SugHost.ADDR && sugKey(keyCode, event)) || super.onKeyPreIme(keyCode, event)
        }.apply {
            hint = "Search or type an address"
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(a: CharSequence?, b: Int, c: Int, d: Int) {}
                override fun onTextChanged(a: CharSequence?, b: Int, c: Int, d: Int) {}
                override fun afterTextChanged(e: android.text.Editable?) { if (!sugFilling && hasFocus()) sugTypedIn(SugHost.ADDR, e?.toString() ?: "") }
            })
            setOnFocusChangeListener { _, has -> if (!has && sugHost == SugHost.ADDR) sugClear()
                // R317-D: landing on it shows the whole address, chosen, ready to type over; leaving puts the short one back
                sugFilling = true
                if (has) { setText(fullAddress()); selectAll() } else setText(Addr.short(fullAddress()))
                sugFilling = false }
            setSingleLine(); textSize = Design.Type.TITLE
            setTextColor(Look.TEXT); setHintTextColor(Look.MUTED)
            imeOptions = EditorInfo.IME_ACTION_GO or EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_FLAG_NO_FULLSCREEN
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
            setSelectAllOnFocus(true)
            setOnEditorActionListener { _, action, e -> if (action == EditorInfo.IME_ACTION_GO || e?.keyCode == KeyEvent.KEYCODE_ENTER) { go(text.toString()); true } else false }
            setOnClickListener { showKeyboard() }
            // R226: the address pill's words start 16 in (were 20), like History's search box
            tag = "addr"; background = Look.box(dp, Design.Corner.pill(Design.Size.CONTROL)); defaultFocusHighlightEnabled = false
            setPadding((Design.Space.L * dp).toInt(), 0, (Design.Space.L * dp).toInt(), 0)
        }
        trCode = text("", Design.Type.CAPTION, Look.MUTED, true).apply { fontFeatureSettings = "tnum" }
        trIcon = Glyph(this, Glyph.TRANSLATE)
        trChip = pressable(LinearLayout(this), "translate", 20f) { trChipPress() }.apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            // R218: the small chip: its icon sits in the pill's round end (12 all round in 40), 8 to the words, 16 after them
            setPadding((Design.Space.M * dp).toInt(), 0, (Design.Space.L * dp).toInt(), 0)
            addView(trIcon, LinearLayout.LayoutParams((Design.Size.ICON_XS * dp).toInt(), (Design.Size.ICON_XS * dp).toInt()))
            addView(trCode, lp(WRAP_CONTENT, WRAP_CONTENT, Design.Space.S))
            visibility = View.GONE; contentDescription = "Translate this page"
        }
        // R180 (Emre): the site's snips, switched off and on from the address. Only there when something on the site is snipped;
        // off shows the original page and the chip stays, in its off look
        snipCount = text("", Design.Type.CAPTION, Look.PINE_TEXT, true).apply { fontFeatureSettings = "tnum" }
        snipIcon = Glyph(this, Glyph.SCISSORS).apply { color = Look.PINE_TEXT }
        snipChip = pressable(LinearLayout(this), "snipchip", 20f) { snipSwitch(null) }.apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding((Design.Space.M * dp).toInt(), 0, (Design.Space.L * dp).toInt(), 0)
            addView(snipIcon, LinearLayout.LayoutParams((Design.Size.ICON_XS * dp).toInt(), (Design.Size.ICON_XS * dp).toInt()))
            addView(snipCount, lp(WRAP_CONTENT, WRAP_CONTENT, Design.Space.S))
            background = Look.box(dp, 20f, Look.RAISED)
            visibility = View.GONE
        }
        // R231 (R230-C1/C2, Firefox's way): a book in the address when the page can be read in reader view; Pine while it is
        rdIcon = Glyph(this, Glyph.BOOK)
        rdChip = pressable(LinearLayout(this), "reader", 20f) { readerSwitch() }.apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding((Design.Space.M * dp).toInt(), 0, (Design.Space.L * dp).toInt(), 0)
            addView(rdIcon, LinearLayout.LayoutParams((Design.Size.ICON_XS * dp).toInt(), (Design.Size.ICON_XS * dp).toInt()))
            addView(text("Reader", Design.Type.CAPTION, Look.MUTED, true).also { rdWord = it }, lp(WRAP_CONTENT, WRAP_CONTENT, Design.Space.S))
            background = Look.box(dp, 20f, Look.RAISED)
            visibility = View.GONE; contentDescription = "Reader view"
        }
        addrChips = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            // R273 (Emre: the reader label didn't follow the address's curve): no gap after the last chip, so its round end sits
            // 4 dp inside the address's round end on every side (24 dp corner outside, 20 inside)
            addView(rdChip, LinearLayout.LayoutParams(WRAP_CONTENT, (SettingsPage.CTL_H * dp).toInt()))
            addView(snipChip, LinearLayout.LayoutParams(WRAP_CONTENT, (SettingsPage.CTL_H * dp).toInt()).apply { marginStart = (Design.Space.S * dp).toInt() })
            addView(trChip, LinearLayout.LayoutParams(WRAP_CONTENT, (SettingsPage.CTL_H * dp).toInt()).apply { marginStart = (Design.Space.S * dp).toInt() }) }
        keptCount = text("0", Design.Type.BODY, Look.TEXT, true)
        val thimble = pressable(LinearLayout(this), "kept", 24f) { sayKept() }.apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding((Design.Space.L * dp).toInt(), 0, (Design.Space.L * dp).toInt(), 0)
            addView(Glyph(this@MainActivity, Glyph.THIMBLE).apply { color = Look.PINE }, LinearLayout.LayoutParams((Design.Size.ICON * dp).toInt(), (Design.Size.ICON * dp).toInt()))
            addView(keptCount, lp(WRAP_CONTENT, WRAP_CONTENT, 8f))
        }
        val h48 = (Design.Size.CONTROL * dp).toInt()
        toolsMark = ProtectionMark(this)
        narrowMenu = Screen.w(this) / dp < NARROW_MENU
        addrRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            // R134 (R129-M1): getting around on the left, the page's own actions on the right, Page tools last
            addView(iconButton(Glyph.BACK, "back") { if (page.canGoBack()) page.goBack() }.apply { contentDescription = "Back" }, lp(h48, h48))      // R136: the menu stays open; the page changes above it
            addView(iconButton(Glyph.BACK, "forward") { page.goForward() }.apply { getChildAt(0)?.rotation = 180f; contentDescription = "Forward" }, lp(h48, h48, 8f))
            // R172 (Emre): Translate lives inside the address, at its right end: it's about the page, like the address itself.
            // The address text always stops before it, so the two never touch
            addrBox = FrameLayout(this@MainActivity).apply {
                addView(address, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
                addView(addrChips, FrameLayout.LayoutParams(WRAP_CONTENT, (SettingsPage.CTL_H * dp).toInt(), Gravity.END or Gravity.CENTER_VERTICAL).apply { marginEnd = (Design.Space.XS * dp).toInt() })
            }
            // R244 (launch audit): on a narrow window (a phone held upright, a small square handheld) the buttons left the
            // address no room at all. There it gets a line of its own above them, and the buttons spread out below.
            if (narrowMenu) addView(View(this@MainActivity), LinearLayout.LayoutParams(0, 1, 1f))
            else addView(addrBox, LinearLayout.LayoutParams(0, h48, 1f).apply { marginStart = (Design.Space.S * dp).toInt() })
            addView(iconButton(Glyph.RELOAD, "reload") { holdPage { page.reload() } }.apply { contentDescription = "Reload" }, lp(h48, h48, 8f))
            // R156: find on page (when Settings → Browsing → Find on page says so) and a screenshot of the page
            addView(iconButton(Glyph.SEARCH, "find") { closeShelf(); openQuick(find = true) }.apply { contentDescription = "Find on this page" }, lp(h48, h48, 8f))
            addView(iconButton(Glyph.CAMERA, "snap") { takeScreenshot() }.apply { contentDescription = "Screenshot of this page" }, lp(h48, h48, 8f))
            addView(iconButton(Glyph.SHARE, "share") { share() }.apply { contentDescription = "Share this page" }, lp(h48, h48, 8f))
            addView(pressable(FrameLayout(this@MainActivity), "tools", 24f) { openTools() }.apply {
                addView(toolsMark, FrameLayout.LayoutParams((Design.Size.ICON * dp).toInt(), (Design.Size.ICON * dp).toInt(), Gravity.CENTER))   // R218: 24 like the row's other icons (was 26)
            }, lp(h48, h48, 8f))
            // R112: the lone thimble-and-number button is gone from here: what Thimble does on a page now lives together in Page tools
        }
        menuNote = text("", Design.Type.BODY, Look.TEXT).apply { visibility = View.GONE; maxLines = 2 }
        tabsLabel = text("Tabs", Design.Type.BODY, Look.MUTED)      // R218: 14 (was 13)
        secRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        tabStrip = TabGrid(this).apply { orientation = LinearLayout.HORIZONTAL; gap = (Design.Space.S * dp).toInt() }
        // R111: a row that has more to one side fades out at that side, so "there is more this way" is plain to see
        // R135: it glides to the chosen tab and keeps a little of the next one in sight
        fun strip() = object : GlideH(this) { override fun getSolidColor() = Look.PANEL }.apply {
            lead = (STRIP_LEAD * dp).toInt()
            isHorizontalScrollBarEnabled = false; isFocusable = false; overScrollMode = View.OVER_SCROLL_NEVER
            isHorizontalFadingEdgeEnabled = true; setFadingEdgeLength((Design.Space.XL * dp).toInt())
        }
        // R153: 6 dp of room all round the tab row (taken back with margins, so nothing moves) for the carried card's lift and shadow
        tabStrip.apply { val pd = (LIFT_ROOM * dp).toInt(); setPadding(pd, pd, pd, pd); clipChildren = false; clipToPadding = false }
        tabScroll = strip().apply { isFillViewport = false; clipToPadding = false; addView(tabStrip) }
        secLine = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        secScroll = strip().apply { isFillViewport = false; addView(secLine) }
        quickRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        quickScroll = strip().apply { addView(quickRow) }
        quickScroll.visibility = View.GONE         // R112: the row under the tabs no longer scrolls; it is a grid that always fits
        quickGrid = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        toolsGrid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE }
        shelfList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; focusable = View.NOT_FOCUSABLE; defaultFocusHighlightEnabled = false }
        shelf = LinearLayout(this).apply {
            addOnLayoutChangeListener { _, _, t, _, b, _, ot, _, ob -> if (b - t != ob - ot && ::noteBar.isInitialized) noteBar.post { noteAboveMenu() } }
            orientation = LinearLayout.VERTICAL
            background = Look.panel(dp)
            // R218: one inset all round, 16 (it was 16 at the top, 20 at the sides, 22 at the bottom). The bottom adds what hangs
            // below the screen's edge (SHELF_SINK), so what you see is 16 there too
            val ins = (MENU_INSET * dp).toInt()
            setPadding(ins, ins, ins, ((MENU_INSET + SHELF_SINK) * dp).toInt())
            if (narrowMenu) addView(addrBox, LinearLayout.LayoutParams(MATCH_PARENT, (Design.Size.CONTROL * dp).toInt()).apply { bottomMargin = (Design.Space.S * dp).toInt() })
            addView(addrRow, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(menuNote, lp(MATCH_PARENT, WRAP_CONTENT, Design.Space.XS, Design.Space.M))
            addView(tabsLabel, lp(MATCH_PARENT, WRAP_CONTENT, Design.Space.XS, Design.Space.L))
            addView(secRow, lp(MATCH_PARENT, WRAP_CONTENT, 0f, Design.Space.M))
            // the tab row's lift room (LIFT_ROOM all round) is taken back with margins, so the cards line up with everything else
            addView(tabScroll, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { val m = (LIFT_ROOM * dp).toInt(); topMargin = ((Design.Space.S - LIFT_ROOM) * dp).toInt(); marginStart = -m; marginEnd = -m })
            addView(quickScroll, lp(MATCH_PARENT, WRAP_CONTENT, 0f, 10f))
            addView(quickGrid, lp(MATCH_PARENT, WRAP_CONTENT, 0f, 10f))
            addView(toolsGrid, lp(MATCH_PARENT, WRAP_CONTENT, 0f, 8f))
            addView(shelfList, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            visibility = View.GONE
            isClickable = true                                   // touches don't fall through to the page...
            focusable = View.NOT_FOCUSABLE                       // ...but the panel itself is never "chosen": only what is in it
            defaultFocusHighlightEnabled = false
            elevation = FLOAT_Z * dp
        }
    }

    private fun liftCover(after: Long) {
        if (coverLifting) return
        coverLifting = true
        cover.animate().alpha(0f).setStartDelay(after).setDuration(Design.Motion.FAST).setInterpolator(Design.Motion.ARRIVE)
            .withEndAction { cover.visibility = View.GONE; coverLifting = false; coverSince = 0L }.start()
    }

    /** R124: a start page is on its way (a new tab, or the last tab closed): its outline covers the change. */
    private fun startCover(then: () -> Unit) {
        skeleton.cards = recent().take(6).size; skeletonExtras(); skeleton.invalidate()
        launchLogo.startedAt = 0L; launchLogo.lines = protNow().let { if (startShown < 0) it else startShown }; launchLogo.invalidate()
        coverLifting = true; coverSawStart = false
        cover.animate().cancel()
        if (cover.visibility != View.VISIBLE) { cover.alpha = 0f; cover.visibility = View.VISIBLE }
        cover.animate().alpha(1f).setStartDelay(0L).setDuration(if (calm) 0L else Design.Motion.FAST).setInterpolator(Design.Motion.ARRIVE)
            .withEndAction { then(); coverLifting = false; coverSince = SystemClock.uptimeMillis() }.start()
    }
    private var coverLifting = false

    /**
     * The launch cover (R94): it draws the start page's top row itself, in exactly the page's place (logo 56 dp at the
     * left, the search bar beside it), with the logo animation playing from the very first frame. When the logo has
     * finished and the real start page has painted underneath, the cover fades in 0.14 s: the logo and search bar don't
     * move, only the recent pages appear. Same numbers as start.html: column at most 760 wide, 24 in from its sides, 32 down.
     */
    private lateinit var skeleton: StartSkeleton
    /** R210: the outline follows what the start page will really show: the "Kept out so far" line and the search engine's icon. */
    private fun skeletonExtras() {
        skeleton.kept = try { (page as? GeckoPage)?.keptCounts()?.let { (t, p) -> t > 0 || p > 0 } ?: false } catch (_: Exception) { false }
        skeleton.engine = try { SiteIcons.get(engineHost()) != null } catch (_: Exception) { false }
    }
    private var resumeCover = false
    private fun buildCover(): FrameLayout {
        launchLogo = LaunchLogo(this)
        skeleton = StartSkeleton(this).apply { cards = recent().take(6).size }; skeletonExtras()
        // The page's own unit: Firefox lays the start page out in whole CSS pixels across the screen (832 on the Odin),
        // so its scale is width / that, not Android's dp. Measured on the Odin (R96): with dp the cover was 1 to 2 px off.
        val w = Screen.w(this@MainActivity).toFloat()
        val k = w / Math.round(w / dp).toFloat()
        val col = minOf(w, 760 * k); val left = (w - col) / 2f + 24 * k
        return FrameLayout(this).apply {
            setBackgroundColor(BG); isClickable = true
            addView(android.widget.ImageView(this@MainActivity).apply { scaleType = android.widget.ImageView.ScaleType.FIT_XY; visibility = View.GONE; snapView = this }, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            addView(skeleton, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            addView(launchLogo, FrameLayout.LayoutParams(Math.round(56 * k), Math.round(56 * k)).apply { leftMargin = Math.round(left); topMargin = Math.round(32 * k) })
        }
    }

    /** The start page, with the pages you were on and, the first time after the app opens, the logo playing (L4). */
    /** R186 (Emre): on the start page the quick-search button goes to the page's own search box (it does the same job there). */
    /** R232: while you type in the start page box, R3 and then the D-pad, A and B pick from its suggestions before the keyboard sees them. */
    private fun startPreIme(e: KeyEvent): Boolean = sugHost == SugHost.START && sug.visibility == View.VISIBLE && sugKey(e.keyCode, e)
    private fun startSearch() {
        page.call("START_BOX", "") { r -> runOnUiThread { val o = partJson(r)
            if (o == null || o.optInt("ok") != 1) { openQuick(); return@runOnUiThread }
            tick(); tapAt((o.optDouble("x") * page.view.width).toFloat(), (o.optDouble("y") * page.view.height).toFloat()) } }
    }
    /** The search engine's icon and the quick-search button's badge, as pictures the start page can show in its search box. */
    private fun startPics() {
        fun png(b: Bitmap) = java.io.ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        try { val e = SiteIcons.get(engineHost()); if (e == null) { SiteIcons.want(engineHost()); LocalServer.pics.remove("pic-engine.png") } else LocalServer.pics["pic-engine.png"] = png(e) } catch (_: Exception) {}
        try { val bd = Badges(dp).apply { scale = 2f }; val w = kotlin.math.ceil(bd.width(listOf("LS"))).toInt() + 4; val h = kotlin.math.ceil(bd.height).toInt() + 4
            val bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); bd.draw(android.graphics.Canvas(bm), listOf("LS"), 2f, h / 2f)
            LocalServer.pics["pic-ls.png"] = png(bm) } catch (_: Exception) {}
    }
    private fun startUrl(): String {
        if (page !is GeckoPage) return home
        startPics()
        val list = org.json.JSONArray(); recent().filter { (u, t) -> (page as GeckoPage).keptOut[u] == null && t != "Page kept out" && t != "Page didn’t open" && !(page as GeckoPage).failed.containsKey(u) }.take(6).forEach { (u, t) -> list.put(JSONObject().put("u", u).put("t", t)) }
        val play = if (!playedLogo) "&play=1" else ""
        playedLogo = true
        // R154: what Thimble has kept out so far, for the quiet line under the search
        val k = (page as GeckoPage).keptCounts().let { (t, p) -> "&kt=$t&kp=$p" }
        return home + "?r=" + Uri.encode(list.toString()) + "&s=" + Uri.encode(searchUrl("")) + play + protArgs() + k
    }
    private fun isStart(u: String?) = u != null && (u == home || u.startsWith("$home?"))
    // R153: the empty page a new tab passes through (about:blank) never shows in the address bar
    // R319 (Emre: switching tabs with the bumpers, "the URL bar kind of clears itself for a small first fraction of a second"):
    // a tab being woken says about:blank for a moment; the address it's going to is the one to show
    private fun fullAddress() = LocalServer.realUrl((page as? GeckoPage)?.let { g -> g.tabUrl(g.tabIndex) } ?: page.url)?.takeIf { !isStart(it) && it != "about:blank" && !(it.startsWith("http://127.0.0.1:") && it.contains("/tour.html")) } ?: ""
    /** R317-D (Emre: "Let's do D"): the menu's address reads as the site and the page ("youtube.com › watch"); the whole
     *  address, tracking bits and all, only once you're on it to change it. */
    private fun shownAddress(): String = fullAddress().let { if (::address.isInitialized && address.hasFocus()) it else Addr.short(it) }
    /** R134: a private tab's start page: the ghost, what a private tab does and doesn't do, and none of your history. */
    private fun privateStartUrl(): String = if (page !is GeckoPage) home else home + "?pv=1&s=" + Uri.encode(searchUrl("")) + protArgs()
    /** The start page's protection sign: what it is now (2 both lines, 1 inner only, 0 none) and what the last start page showed, so it moves only on a change. */
    /** R135: what the start pages last showed. A new start page (and the outline over it) starts from this, then moves if it changed. */
    private var startShown = -1
    /** R136: the two lines are separate: bit 1 the inner line (Firefox's tracker blocking), bit 2 the outer line (the ad blocker). */
    private fun trackersOn() = tune["track"] != 2
    private fun protNow(): Int = (if (trackersOn()) 1 else 0) + ((page as? GeckoPage)?.let { if (adsOn(it)) 2 else 0 } ?: 2)
    private fun fillShelfIfOpen() { if (shelf.visibility == View.VISIBLE) fillShelf(0L) }
    private fun protArgs(): String {
        if (page !is GeckoPage) return ""
        val now = protNow()
        return "&pr=$now&pp=${if (startShown < 0) now else startShown}"
    }
    /** R135: the start page on screen (even one opened before the change, or behind the menu) moves to the state now. */
    private fun syncStartProt() {
        if (page !is GeckoPage || !isStart(page.url)) return
        val now = protNow(); page.call("PROT", now.toString(), null); startShown = now
    }

    /** The last pages opened, newest first: address and title. Kept on the device only; the start page shows them. */
    private fun recent(): List<Pair<String, String>> = try {
        val a = org.json.JSONArray(getSharedPreferences("recent", MODE_PRIVATE).getString("list", "[]"))
        // R153: a page reached through a redirect (Distilled beverage → Liquor) is one page, so it shows once
        (0 until a.length()).map { a.getJSONObject(it).let { o -> o.getString("u") to o.optString("t") } }
            .distinctBy { (u, t) -> if (t.isBlank()) u else hostOf(u) + "\n" + t }
    } catch (_: Exception) { emptyList() }

    /** R266: the start page's cards follow the name a page gives itself, once it arrives (never a name the tab carried from before). */
    private fun recentRetitle(u: String, t: String) {
        if (t.isEmpty() || t == u) return
        val a = try { org.json.JSONArray(getSharedPreferences("recent", MODE_PRIVATE).getString("list", "[]")) } catch (_: Exception) { return }
        val o = (0 until a.length()).map { a.getJSONObject(it) }.firstOrNull { it.optString("u") == u } ?: return
        if (o.optString("t") == t) return
        o.put("t", t.take(120)); getSharedPreferences("recent", MODE_PRIVATE).edit().putString("list", a.toString()).apply()
    }
    private fun remember(u: String?, title: String) {
        if (u == null || !(u.startsWith("https://") || u.startsWith("http://")) || u.startsWith("http://127.0.0.1")) return
        // R244: a page that didn't open is not somewhere to pick up from
        if ((page as? GeckoPage)?.let { it.failed.containsKey(u) || it.keptOut[u] != null } == true || title == "Page didn’t open" || title == "Page kept out") return
        val keep = recent().filter { it.first != u }.take(11)
        val a = org.json.JSONArray(); a.put(JSONObject().put("u", u).put("t", title.take(120)))
        keep.forEach { (k, t) -> a.put(JSONObject().put("u", k).put("t", t)) }
        getSharedPreferences("recent", MODE_PRIVATE).edit().putString("list", a.toString()).apply()
    }

    /** The page is really on screen: the launch cover has gone and the current page has drawn something. */
    private fun pageShows(): Boolean {
        if (::cover.isInitialized && cover.visibility == View.VISIBLE) return false
        val g = page as? GeckoPage ?: return true
        return g.painted || g.loadingSince == 0L || SystemClock.uptimeMillis() - g.loadingSince > 2500L
    }

    /** The dot inside a lit link only helps inside big things (a card, a picture link): on a link the frame alone says where you are. */
    private fun dotWanted(lit: Int) = lit in boxes.indices && boxes[lit].let { it.w > 160f * dp && it.h > 72f * dp }

    private var keyboardPx = -1
    private var imeMoving = false
    /** Where the keyboard's top edge is, from the bottom of the screen; [settled] once it has finished moving. */
    private fun keyboardAt(bottom: Int, settled: Boolean) {
        // R279 (B4, tester: with Inlay's Split the box sat "squeezed between the two halves"): a keyboard that leaves the app
        // its whole screen (Inlay's Split halves in the corners, floating keyboards) tells Android it covers nothing, so the
        // inset is 0 while it's up. Then quick search docks at the top, clear of the keys wherever they are; it comes back down
        // as soon as a keyboard says how tall it is (switching layouts while typing included)
        val imeUp = Build.VERSION.SDK_INT >= 30 && window.decorView.rootWindowInsets?.isVisible(WindowInsets.Type.ime()) == true
        val floats = imeUp && (bottom < KB_ROOM_MIN * dp || kbPretendNone)
        if ((bottom >= KB_ROOM_MIN * dp && !kbPretendNone) || !imeUp || settled) {
            if (floats != kbFloat) { kbFloat = floats; Log.i(TAG, "keyboard: ${if (floats) "takes no room (inset $bottom), quick search docks at the top" else "takes ${bottom}px, quick search rides on it"}"); quickDock() }
        }
        val over = if (kbFloat) 0 else max(0, bottom - hints.height)                 // how much of the page area (above the hint bar) it covers
        // R280 (Emre, with Split: the menu "moves up and there is a black gap… Can we have it so the split keyboard goes on top
        // of the y menu instead?"): the menu moves only as far as the box being typed in, and the first rows of its suggestions,
        // need to stay above the keys. Usually that's nothing: the keyboard covers the tab cards, which aren't needed while typing
        shelf.translationY = -shelfLift(bottom, over).toFloat()
        if (::quick.isInitialized) { quick.translationY = -over.toFloat()      // R156: quick search rides on top of the keyboard
            // it fades in over the keyboard's first 48 dp of rise, frame by frame with it (an animation restarted every frame never ran)
            if (over > 0 && quick.visibility == View.VISIBLE && quick.alpha < 1f) { quick.animate().cancel(); quick.alpha = max(quick.alpha, (over / (48 * dp)).coerceIn(0f, 1f)) }
            if (::quickOpts.isInitialized) { quickOpts.translationY = quick.translationY; quickOpts.alpha = quick.alpha }
            if (::sug.isInitialized && sugHost == SugHost.QUICK) { sug.translationY = quick.translationY; sug.alpha = quick.alpha } }
        // R232: the start page box's list goes with the keyboard (B puts the keyboard away; the box keeps its focus)
        if (::sug.isInitialized && sugHost == SugHost.START && settled && bottom == 0 && sug.visibility == View.VISIBLE) sugClear(showOpts = false)
        if (::sug.isInitialized && sugHost == SugHost.ADDR && settled && sug.visibility == View.VISIBLE) sugShow(sugItems)
        if (settled && over != keyboardPx) {
            keyboardPx = over
            if (over > 0 && scale > 0f && shelf.visibility != View.VISIBLE && quick.visibility != View.VISIBLE) page.call("KEEP_FIELD", "${over / scale}", null)
        }
    }

    /** R279 (B4): where quick search, its options and its suggestions sit: riding on the keyboard (bottom), or docked at the
     *  top when the keyboard takes no room. Same box, same order of things; only the side of the screen changes. */
    private var kbFloat = false
    private var kbPretendNone = false
    private var hintsTestMode: Int? = null      // R279, test only
    private var playPretend = false             // R279, test only: https://thimble.test/playing/1 or /0
    private fun quickTop() = (window.decorView.rootWindowInsets?.getInsets(WindowInsets.Type.systemBars())?.top ?: 0) + (Design.Space.L * dp).toInt()
    private fun quickDock() {
        if (!::quick.isInitialized || !::quickOpts.isInitialized) return
        val c = Gravity.CENTER_HORIZONTAL
        (quick.layoutParams as? FrameLayout.LayoutParams)?.let {
            if (kbFloat) { it.gravity = Gravity.TOP or c; it.topMargin = quickTop(); it.bottomMargin = 0 }
            else { it.gravity = Gravity.BOTTOM or c; it.topMargin = 0; it.bottomMargin = hints.height + (Design.Space.L * dp).toInt() }
            quick.layoutParams = it }
        (quickOpts.layoutParams as? FrameLayout.LayoutParams)?.let {
            if (kbFloat) { it.gravity = Gravity.TOP or c; it.topMargin = quickTop() + ((QUICK_H + Design.Space.M) * dp).toInt(); it.bottomMargin = 0 }
            else { it.gravity = Gravity.BOTTOM or c; it.topMargin = 0; it.bottomMargin = hints.height + ((16 + 64 + 12 + 4) * dp).toInt() }
            quickOpts.layoutParams = it }
        if (kbFloat) { quick.translationY = 0f; quickOpts.translationY = 0f }
        if (::sug.isInitialized && sugHost == SugHost.QUICK && sug.visibility == View.VISIBLE) sugShow(sugItems)
    }

    /** R280: how far the menu must rise for the text box in it (and two suggestion rows under the address) to clear the keys. */
    private fun shelfLift(bottom: Int, over: Int): Int {
        if (over <= 0 || shelf.visibility != View.VISIBLE) return 0
        val f = shelf.findFocus() as? android.widget.EditText ?: return 0
        val at = IntArray(2); f.getLocationInWindow(at)
        val restBottom = at[1] - shelf.translationY + f.height        // where the box's bottom is with the menu at rest
        val extra = if (f === address) (Design.Space.S + 2 * (Design.Size.CONTROL + ROW_GAP)) * dp else Design.Space.M * dp
        val keysTop = window.decorView.height - bottom
        return (restBottom + extra - keysTop).toInt().coerceIn(0, over)
    }

    private fun hostOf(u: String?) = Uri.parse(u ?: "").host?.removePrefix("www.") ?: ""
    /** R139: the site's name at the end of a title is already on the line below: "Quilting - Wikipedia" → "Quilting". */
    private fun cardTitle(t: String, host: String): String {
        if (host.isEmpty()) return t
        val base = shortSite(host).substringBefore('.').lowercase()
        val m = Regex("^(.{3,}?)\\s+[-–—|·:]\\s+([^-–—|·:]{2,40})$").find(t) ?: return t
        val tail = m.groupValues[2].lowercase().filter { it.isLetterOrDigit() }
        return if (tail.isNotEmpty() && (tail.contains(base) || base.contains(tail))) m.groupValues[1].trim() else t
    }
    /** R139: "en.wikipedia.org" → "wikipedia.org", "old.reddit.com" → "reddit.com", "bbc.co.uk" stays. */
    private fun shortSite(h: String): String {
        val p = h.split('.'); if (p.size <= 2) return h
        val two = p.takeLast(2).joinToString(".")
        val cc = p[p.size - 2] in setOf("co", "com", "org", "net", "ac", "gov", "or", "ne", "gv") && p.last().length == 2
        return if (cc) p.takeLast(3).joinToString(".") else two
    }

    /** The thimble button: how many trackers Firefox kept out of this page. Said inside the menu, so nothing covers it. */
    private fun sayKept() {
        val n = (page as? GeckoPage)?.blocked
        note(when { n == null -> "Counting trackers needs Firefox’s engine."; n == 0 -> "No trackers on this page so far."; n == 1 -> "Kept out 1 tracker on this page."; else -> "Kept out $n trackers on this page." })
    }

    /** A short message inside the menu. R112: it takes the place of the row's label for four seconds, in the same line,
     *  so the menu never grows and shrinks around it (it used to add a line and push everything down). */
    private fun note(t: String) { menuSay = t; noteUntil = SystemClock.uptimeMillis() + 4000; menuLabelShow() }
    private var menuSay = ""; private var menuLabel = ""
    private fun menuLabelShow() { tabsLabel.text = menuSay.ifEmpty { menuLabel }; tabsLabel.setTextColor(if (menuSay.isEmpty()) Look.MUTED else Look.TEXT) }

    private fun share() {
        val u = page.url?.takeIf { !isStart(it) } ?: run { note("Nothing to share on the start page."); return }
        closeShelf()
        try { startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, Addr.clean(u)), "Share this page")) }
        catch (_: Exception) { showLabel("Nothing to share with", "No app on this device takes links") }
    }

    /** D-pad, the D-pad's stick-like signal and the left stick move around the menu; holding repeats. */
    private fun shelfDirections(now: Long, move: (Dir) -> Unit = ::shelfMove) {
        if (noteUntil != 0L && now > noteUntil) { noteUntil = 0L; menuSay = ""; menuLabelShow() }
        // R252: the hat that is only the echo of a key press doesn't count (it used to make one press two steps)
        val hat = pad.hat(when { hatX < -0.5f -> Dir.LEFT; hatX > 0.5f -> Dir.RIGHT; hatY < -0.5f -> Dir.UP; hatY > 0.5f -> Dir.DOWN; else -> null }, now)
        val m = if (bounceL) 0f else hypot(lx, ly)
        if (m < 0.3f) stickDir = null
        else if (m > 0.5f || stickDir != null) {
            if (abs(ly) > abs(lx) * 1.2f) stickDir = if (ly < 0) Dir.UP else Dir.DOWN
            else if (abs(lx) > abs(ly) * 1.2f) stickDir = if (lx < 0) Dir.LEFT else Dir.RIGHT
        }
        val current = keyDir ?: hat ?: stickDir
        val tap = keyTap; keyTap = null
        if (tap != null && current == null && heldDir == null) move(tap)
        if (current != heldDir) { heldDir = current; holdCrossed = false; if (current != null) { move(current); nextRepeatAt = now + 380; repeatGap = 150 } }
        else if (current != null && now >= nextRepeatAt) { stepRepeat = true; try { if (!holdCrossed) move(current) } finally { stepRepeat = false }; repeatGap = max(70L, (repeatGap * 0.92f).toLong()); nextRepeatAt = now + repeatGap }
    }
    /** R153: true while a held direction repeats. A fresh press at the end of a list loops round; a held one stops there,
     *  so holding the D-pad never races round and round past what you wanted. */
    private var stepRepeat = false
    /** R157 (Emre: holding left along the tabs "shoots over" into the section names): a held direction never crosses into another
     *  row or area. Crossings happen on a fresh press only, and once one has happened the rest of that hold does nothing. */
    private var holdCrossed = false

    /** Where the menu opens: on the tab you are in. */
    private fun homeSpot(): View = (if (menuFold == "site") toolsGrid.findViewWithTag<View>("sitesize") else if (menuFold == "tools") toolsGrid.findViewWithTag<View>("dark") else if (menuFold != null) (toolsGrid.findViewWithTag<View>("fold0") ?: (page as? GeckoPage)?.groupById(foldGroup)?.icon?.let { toolsGrid.findViewWithTag<View>("ic:$it") }) else (tabStrip.findViewWithTag("tab${page.tabIndex}") ?: tabStrip.getChildAt(0))) ?: address

    /**
     * Puts the choice on [v]. [user] is a D-pad step: the old highlight fades out behind the new one (the eye sees where it came
     * from). Anything else (the menu opening, a list rebuilt, LT/RT) lands with no fade at all, so nothing else ever lights up.
     */
    /** R302: Thimble's sounds, and when the last D-pad step came (a step that lands somewhere is heard as Move). */
    private val sounds by lazy { Sounds(this) }
    private var lastDirAt = 0L
    /**
     * R305 (Emre: B closing the menu played two sounds, "that should be a hard rule"): one press is one sound. A, B and the
     * bumpers say Choose, Back and Tab only when nothing more particular answered the same press: theirs waits until the
     * press has been handled (the same frame), and a particular sound (the menu closing, a hold, a tick) takes its place.
     * [Sounds] adds a second guard: never two sounds within [Sounds.ONE_MS].
     */
    private var pressCue: Sounds.Cue? = null
    private val pressSay = Runnable { pressCue?.let { pressCue = null; play(it) } }
    private var lastChooseAt = 0L
    private fun snd(c: Sounds.Cue) { pressCue = null; play(c) }
    private fun pressSnd(c: Sounds.Cue) { pressCue = c; if (c == Sounds.Cue.CHOOSE) lastChooseAt = SystemClock.uptimeMillis(); stageHost.removeCallbacks(pressSay); stageHost.post(pressSay) }
    private var lastPlayAt = 0L
    private var lastChooseHeardAt = 0L
    private fun play(c: Sounds.Cue) { sounds.mode = tune["sounds"]; sounds.level = tune["soundvol"]
        val now = SystemClock.uptimeMillis()
        if (now - lastPlayAt < Sounds.ONE_MS) { if (Lab.on) Log.i(TAG, "sound $c left out (${now - lastPlayAt} ms after the last)"); return }
        if (sounds.on() && sounds.play(c)) { lastPlayAt = now; if (c == Sounds.Cue.CHOOSE) lastChooseHeardAt = now; Log.i(TAG, "sound $c") } }
    private fun soundKey(ev: KeyEvent) {
        when (ev.keyCode) {
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> lastDirAt = SystemClock.uptimeMillis()
            KeyEvent.KEYCODE_BUTTON_A -> if (ev.repeatCount == 0 && !aOnSetting() && !inGame()) {      // R308: the game makes its own sounds
                // R313 (Emre: holding A on a tab "sounds like things are being double pressed"): where A can be held, Choose waits
                // for the release, and a hold that took effect (its own sound) means no Choose at all
                if (holdCanFollow()) { aChooseDownAt = SystemClock.uptimeMillis(); aChoosePending = true } else pressSnd(Sounds.Cue.CHOOSE) }
            KeyEvent.KEYCODE_BUTTON_B -> if (ev.repeatCount == 0 && !inGame()) pressSnd(Sounds.Cue.BACK)
            KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1 -> if (ev.repeatCount == 0 && shelf.visibility != View.VISIBLE && settings.visibility != View.VISIBLE && !selectHeld) pressSnd(Sounds.Cue.TAB)
        }
    }
    private var aChoosePending = false; private var aChooseDownAt = 0L
    /** Where a held A does something else (the menu's cards, a page's links, History and Downloads): the action is on release. */
    private fun holdCanFollow(): Boolean = pop == null && settings.visibility != View.VISIBLE && quick.visibility != View.VISIBLE && !ownScreen() ||
        pop != null      // a small menu acts on release too, so its Choose comes then, and a menu it opens is heard as that menu (Pop) instead
    private fun soundKeyUp() {
        if (!aChoosePending) return
        aChoosePending = false
        if (lastPlayAt >= aChooseDownAt) return      // the hold (or whatever answered) already made the sound
        pressSnd(Sounds.Cue.CHOOSE)
    }
    /** R303: A on a setting that changes (a choice, a switch, steps) is heard as that change, not as Choose as well. */
    private fun aOnSetting(): Boolean {
        if (settings.visibility != View.VISIBLE) return false
        val k = (currentFocus?.tag as? SettingsPage.Item)?.kind ?: return false
        return k == SettingsPage.CHOICE || k == SettingsPage.TOGGLE || k == SettingsPage.STEPS || k == SettingsPage.SWATCH || k == SettingsPage.ADDON
    }
    /** R303: the next small menu was opened by a hold, so it's heard as the hold taking effect. */
    private var holdOpening = false
    private fun choose(v: View, user: Boolean = false) {
        if (v.requestFocusFromTouch() || v.requestFocus()) { tick(); if (SystemClock.uptimeMillis() - lastDirAt < 220L) snd(Sounds.Cue.MOVE) }
        if (!user) window.decorView.jumpDrawablesToCurrentState()
    }

    /**
     * One step around the menu. The rows are fixed, so a step always lands somewhere sensible: never on the page behind.
     * R152 (Emre: up and down "jumps in ways that seem a bit unpredictable"): every row remembers where you last were in it,
     * and up or down puts you back there, the way TV menus do. Up and down go straight between the address row, your tabs
     * and the buttons below; the section names (Private, Tabs) are LT/RT's, and Left from the first tab reaches them.
     */
    private val rowMemory = HashMap<String, Any?>()
    /** A row's name for [rowMemory], so it survives the menu being rebuilt or folded. */
    private fun rowKey(g: List<View>) = when { g.any { it === address } -> "addr"; isSecRow(g) -> "sec"; isTabRow(g) -> "tabs"; else -> g.firstOrNull()?.tag?.toString() ?: "?" }
    private fun isSecRow(g: List<View>) = g.any { it.tag == "secP" || it.tag == "secT" }
    private fun isTabRow(g: List<View>) = g.any { (it.tag as? String)?.startsWith("tab") == true || it.tag == "newtab" }
    private fun shelfMove(d: Dir) {
        val f = shelf.findFocus()
        val row = groups.indexOfFirst { g -> g.any { it === f } }
        if (row < 0) { choose(homeSpot()); return }
        // R324 (Emre: Right from the address sometimes did nothing): the rows are written down when the menu is filled, and a chip
        // in the address (reader, translate, snips) can hide afterwards. A step only ever lands on something that is there now.
        val g0 = groups[row]; val g = g0.filter { it === f || (it.isShown && it.isFocusable) }; val i = g.indexOf(f)
        if (d.dx != 0) {
            val to = g.getOrNull(i + d.dx)
            // Left from the first tab: up to the section names, the one on show
            if (to == null && d.dx < 0 && isTabRow(g) && !stepRepeat) groups.firstOrNull { isSecRow(it) }?.let { s -> (s.firstOrNull { (it.tag == "secP") == menuPrivate } ?: s.first()).let { choose(it, true); rowMemory[rowKey(s)] = it.tag; holdCrossed = true } }
            // R155: with pictures, Private and Tabs and the buttons share one line: left and right cross between them
            if (to == null && tabPicsOn() && menuFold == null && !stepRepeat) {
                val quickRow = groups.firstOrNull { q -> q.any { it.tag == "history" } }
                if (d.dx < 0 && quickRow != null && g0 === quickRow) { groups.firstOrNull { isSecRow(it) }?.let { s -> s.last().let { choose(it, true); rowMemory[rowKey(s)] = it.tag } }; return }
                if (d.dx > 0 && isSecRow(g) && quickRow != null) { quickRow.first().let { choose(it, true); rowMemory[rowKey(quickRow)] = it.tag }; return }
            }
            // R153: short rows loop round at their ends (a fresh press); the tab row doesn't, so you never lose your place in a long row
            val wrapTo = if (to == null && !stepRepeat && !isTabRow(g) && g.size in 2..8 && !(d.dx < 0 && isTabRow(g))) g[if (d.dx > 0) 0 else g.size - 1] else null
            (to ?: wrapTo)?.let { choose(it, true); rowMemory[rowKey(g)] = it.tag }
            return
        }
        // R190: the tabs as a grid: up and down move a row inside it before they leave it; down from a row with a shorter
        // row below goes to that row's last card
        if (tabStrip.cols > 0 && isTabRow(g)) { val c = tabStrip.cols; val j = i + d.dy * c
            if (j in g.indices) { choose(g[j], true); rowMemory[rowKey(g)] = g[j].tag; return }
            if (d.dy > 0 && i / c < (g.size - 1) / c) { choose(g.last(), true); rowMemory[rowKey(g)] = g.last().tag; return } }
        // R238: with pictures, up from the top row of tabs goes to whatever sits right above the card on the shared line
        // (a section chip or a button), not always to the buttons
        if (d.dy < 0 && isTabRow(g) && tabPicsOn() && menuFold == null && f != null) {
            val secs = groups.firstOrNull { isSecRow(it) }.orEmpty()
            val line = (secs + groups.firstOrNull { q -> q.any { it.tag == "history" } }.orEmpty()).filter { it.isShown }
            val loc = IntArray(2); f.getLocationOnScreen(loc); val cx = loc[0] + f.width / 2
            // under the section names, up lands on the section you're in rather than its neighbour
            line.minByOrNull { v -> v.getLocationOnScreen(loc); abs(loc[0] + v.width / 2 - cx) }
                ?.let { n -> if (n in secs) secs.firstOrNull { it.tag == secTag(menuSec()) && it.isShown } ?: n else n }?.let { t ->
                rowMemory[rowKey(g)] = f.tag; choose(t, true); groups.firstOrNull { it.any { v -> v === t } }?.let { rowMemory[rowKey(it)] = t.tag }; return }
        }
        // R153: up from the top row goes round to the bottom one and back (a fresh press; a held one stops at the end)
        var r = row + d.dy
        // R155: with pictures, down from Private or Tabs goes to your tabs, just below them (the buttons share their line)
        if (isSecRow(g) && d.dy > 0 && tabPicsOn()) groups.indexOfFirst { isTabRow(it) }.takeIf { it >= 0 }?.let { r = it }
        if (r !in groups.indices && !stepRepeat) r = if (d.dy > 0) 0 else groups.size - 1
        if (!isSecRow(g)) while (groups.getOrNull(r)?.let { isSecRow(it) } == true) r += d.dy      // up and down pass the section names
        if (r !in groups.indices && !stepRepeat) { r = if (d.dy > 0) 0 else groups.size - 1; while (groups.getOrNull(r)?.let { isSecRow(it) } == true) r += d.dy }
        if (r == row) return
        val to = groups.getOrNull(r) ?: return
        val kept = rowMemory[rowKey(to)]?.let { t -> to.firstOrNull { it.tag == t && it.isShown } }
        val target = kept ?: to.firstOrNull { it.tag == "tab${page.tabIndex}" } ?: run {
            val loc = IntArray(2); f!!.getLocationOnScreen(loc); val cx = loc[0] + f.width / 2
            to.minByOrNull { v -> v.getLocationOnScreen(loc); abs(loc[0] + v.width / 2 - cx) }
        }
        rowMemory[rowKey(g)] = f?.tag
        target?.let { choose(it, true); rowMemory[rowKey(to)] = it.tag }
    }

    // ---------------------------------------------------------------- quick search (left stick click), like Ctrl+T in Zen

    private lateinit var quick: LinearLayout
    private lateinit var quickBox: EditText
    private lateinit var quickIcon: android.widget.ImageView
    private lateinit var quickMark: View
    private val engineNames = listOf("DuckDuckGo", "Startpage", "Brave Search", "Google")
    private val engineHosts = listOf("duckduckgo.com", "www.startpage.com", "search.brave.com", "www.google.com")
    private fun engineHost() = engineHosts[tune["search"].coerceIn(0, 3)]
    /** The engine's icon, if it has arrived; asks for it otherwise (kept on the device after the first time). */
    private fun showEngine() {
        val b = SiteIcons.get(engineHost())
        if (b == null) SiteIcons.want(engineHost())
        quickIcon.setImageBitmap(b); quickIcon.visibility = if (b != null) View.VISIBLE else View.GONE
        quickMark.visibility = if (b != null) View.GONE else View.VISIBLE
        quickBox.hint = "Search ${listOf("DuckDuckGo", "Startpage", "Brave", "Google")[tune["search"].coerceIn(0, 3)]}, or type an address"
    }
    private var quickImeSeen = false
    private var quickImeGoneAt = 0L

    /** A search bar that drops in over whatever page you're on; what you search opens in a new tab, so this page stays as it is. */
    // ---------------------------------------------------------------- notes from Thimble (R86, R87, built R103)

    private val notes = Notes()
    private lateinit var pill: TabPill
    private lateinit var veil: View
    /** When the veil started waiting for the new tab to draw; 0 = not waiting. It lifts once the tab has drawn, or after 400 ms. */
    private var veilFrom = 0L
    private var veilDownAt = 0L
    private var pillFreshAt = 0L
    /** R106: undo for a closed tab: a note that one press of Select answers. Ignored, it leaves; the tab stays in Recently closed. */
    private fun offerReopen(g: GeckoPage) {
        val c = g.closed.lastOrNull() ?: return
        val name = if (isStart(c.url)) "Start page" else shortSite(hostOf(c.url)).ifBlank { c.title }
        postNote(Note("closed", "${SystemClock.uptimeMillis()}", "Tab closed", name, question = true, yes = "Reopen", no = "Keep closed", oneTap = true, hosts = listOf(hostOf(c.url))) { yes ->
            if (yes && c in g.closed) reopenTab(g, c) })
    }

    /** R135: the same note for a whole section of your tabs: one press of Select brings every one back, in order. */
    private fun offerReopenAll(g: GeckoPage, b: List<GeckoPage.Closed>) {
        val n = b.size
        postNote(Note("closed", "${SystemClock.uptimeMillis()}", if (n == 1) "Tab closed" else "$n tabs closed", "Also in History", question = true, yes = "Reopen all", no = "Keep closed", oneTap = true, hosts = b.asReversed().map { hostOf(it.url) }) { yes ->
            if (yes) { g.reopenAll(b.filter { it in g.closed }); pill.showTabs(tabList(g), secAt(g)) } })
    }

    private fun reopenTab(g: GeckoPage, c: GeckoPage.Closed? = g.closed.lastOrNull()) {
        if (c == null) { pill.showText("No closed tabs"); return }
        val marked = !isStart(c.url) && markKey(c.url).isNotEmpty() && marks.contains(markKey(c.url))
        veil.animate().cancel(); if (marked) { veilFrom = 0L; markVeilAt = SystemClock.uptimeMillis() }
        veil.animate().alpha(if (marked) 1f else 0.6f).setDuration(Design.Motion.FAST).setInterpolator(Design.Motion.LEAVE).withEndAction {
            // R125: when the only tab is the start page the closed one left behind, the page comes back in its place
            val lone = g.tabCount == 1 && isStart(page.url)
            if (g.reopen(c)) {
                if (lone) { val s = (0 until g.tabCount).firstOrNull { isStart(g.tabUrl(it)) }; if (s != null) g.closeTabAt(s, remember = false) }; if (markVeilAt == 0L) veilFrom = SystemClock.uptimeMillis(); pill.showTabs(tabList(g), secAt(g), opened = secAt(g)) } else veil.alpha = 0f
        }.start()
    }

    /** R134: the pill shows the tabs of the section you're in (your tabs, or private ones), and where you are among them. */
    private fun tabList(g: GeckoPage): List<TabPill.Tab> { pill.dusk = g.isPrivate; return g.inSec(g.curSec).map { i -> val u = g.tabUrl(i); TabPill.Tab(if (isStart(u)) "" else hostOf(u), if (isStart(u)) "Start page" else g.tabTitle(i)) } }
    private fun secAt(g: GeckoPage) = g.inSec(g.curSec).indexOf(g.tabIndex).coerceAtLeast(0)
    private fun invalidateAll(v: View) { v.invalidate(); (v as? android.view.ViewGroup)?.let { g -> for (k in 0 until g.childCount) invalidateAll(g.getChildAt(k)) } }

    /** R105: the tab pill: every tab's site icon, the current one ringed, its title and "2 of 4". */
    private fun showTabs(hint: Boolean = false) {
        val g = page as? GeckoPage ?: return
        pill.showTabs(tabList(g), secAt(g), hint = hint); syncStartProt()
    }
    private var noteEngaged = false
    private var noteOn: Note? = null
    private var liveFrom = 0L; private var liveShown = -1f
    private lateinit var noteBar: LinearLayout
    private lateinit var noteHost: FrameLayout
    private var noteSwept = false   // R272: the note on screen was just swiped off
    private lateinit var noteTitle: TextView
    private lateinit var noteSub: TextView
    private lateinit var noteAsk: LinearLayout
    private lateinit var noteYes: TextView
    private lateinit var noteNo: TextView
    private lateinit var noteAlt: TextView
    private lateinit var noteHint: TextView

    private lateinit var noteTile: FrameLayout
    private lateinit var noteWords: LinearLayout
    private val noteTileWarn by lazy { android.graphics.drawable.GradientDrawable().apply { setColor(Look.WARN_BOX); cornerRadius = Design.Corner.inner(NOTE_CORNER, Design.Space.L) * dp } }
    /** R289: how many more notes wait after this one, as a small "+2" on the card's corner. */
    private lateinit var noteMore: TextView
    /** R289: when A went down on a careful note (0 = not held). */
    private var carefulDownAt = 0L
    private val noteTileBg by lazy { android.graphics.drawable.GradientDrawable().apply { setColor(Look.RAISED); cornerRadius = Design.Corner.inner(NOTE_CORNER, Design.Space.L) * dp } }

    /** A small solid card at the bottom left: never see-through over a site, never over Thimble's own bars.
     *  R148-A (Emre's pick): bigger, calmer words (17 over 14), the note's own mark in a tile instead of the logo, and what
     *  Select does as a real Pine button with dark words (5.6 : 1). Nothing else on it. */
    private fun buildNoteBar(): View {
        // R224: the note's buttons are Settings' button pills: 40 high, words 14 bold, the badge 8 in, 16 after the words
        fun pill(t: String, main: Boolean) = text(t, Design.Type.BODY, if (main) Look.INK else Look.TEXT, true).apply {
            gravity = Gravity.CENTER; setPadding((Design.Space.S * dp).toInt(), 0, (Design.Space.L * dp).toInt(), 0); minHeight = (NOTE_TILE * dp).toInt()
            background = android.graphics.drawable.GradientDrawable().apply { setColor(if (main) Look.PINE else Look.RAISED); cornerRadius = Design.Corner.pill(NOTE_TILE) * dp }
            isClickable = true; focusable = View.NOT_FOCUSABLE
        }
        noteTitle = text("", Design.Type.TITLE, Look.TEXT, true).apply { isSingleLine = true }
        noteSub = text("", Design.Type.BODY, Look.MUTED).apply { isSingleLine = true; fontFeatureSettings = "tnum"; ellipsize = android.text.TextUtils.TruncateAt.END }
        noteHint = pill("", true).apply { setOnClickListener { if (notes.shown?.oneTap == true) answerNote(true) else { noteEngaged = true; showNote() } } }
        noteYes = pill("Open it", true).apply { setOnClickListener { if (notes.shown?.careful != true) answerNote(true) }; setOnLongClickListener { if (notes.shown?.careful == true) { answerNote(true); true } else false } }
        noteNo = pill("Keep out", false).apply { setOnClickListener { answerNote(false) } }
        noteAlt = pill("", false).apply { visibility = View.GONE; setOnClickListener { answerAlt() } }
        noteAsk = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            addView(noteYes, lp(WRAP_CONTENT, WRAP_CONTENT, 0f)); addView(noteAlt, lp(WRAP_CONTENT, WRAP_CONTENT, Design.Space.S)); addView(noteNo, lp(WRAP_CONTENT, WRAP_CONTENT, Design.Space.S))
        }
        val words = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; addView(noteTitle); addView(noteSub, lp(WRAP_CONTENT, WRAP_CONTENT, 0f, Design.Space.XS)) }
        noteWords = words
        noteTile = FrameLayout(this).apply { background = noteTileBg }
        noteBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            // R224: 16 all round (was 14), so the card's corner 24 and the tile's 8 nest; a 40 tile and its 16s make 72
            val pd = (Design.Space.L * dp).toInt(); setPadding(pd, pd, pd, pd)
            minimumHeight = ((NOTE_TILE + 2 * Design.Space.L) * dp).toInt()
            background = noteBack(false); elevation = 0f
            addView(noteTile, LinearLayout.LayoutParams((NOTE_TILE * dp).toInt(), (NOTE_TILE * dp).toInt()))
            addView(words, lp(WRAP_CONTENT, WRAP_CONTENT, Design.Space.M).apply { width = WRAP_CONTENT })
            addView(noteHint, lp(WRAP_CONTENT, WRAP_CONTENT, Design.Space.XL))
            addView(noteAsk, lp(WRAP_CONTENT, WRAP_CONTENT, Design.Space.XL))
            visibility = View.GONE; isClickable = true; focusable = View.NOT_FOCUSABLE      // touch only: buttons answer it, it is never "chosen"
            setOnClickListener { if (notes.shown?.question == true) { noteEngaged = true; showNote() } }
        }
        // R107: the rules below set this holder's alpha; the card's own fade in and out stays untouched
        // R290-D (Emre's pick): the count as a light badge, button-size words in ink (16.4 : 1, measured), so the page behind never matters
        noteMore = text("", Design.Type.BODY, Look.INK, true).apply {
            gravity = Gravity.CENTER; visibility = View.GONE; fontFeatureSettings = "tnum"
            setPadding((Design.Space.S * dp).toInt(), 0, (Design.Space.S * dp).toInt(), 0); minWidth = (NOTE_MORE_H * dp).toInt(); minHeight = (NOTE_MORE_H * dp).toInt()
            background = android.graphics.drawable.GradientDrawable().apply { setColor(Look.TEXT); cornerRadius = NOTE_MORE_HALF * dp; setStroke((NOTE_MORE_EDGE * dp).toInt(), Look.BASE) }
        }
        noteHost = FrameLayout(this).apply {
            clipChildren = false; clipToPadding = false
            addView(noteBar, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.BOTTOM or Gravity.START).apply { topMargin = (NOTE_MORE_HALF * dp).toInt(); rightMargin = (NOTE_MORE_HALF * dp).toInt() })
            addView(noteMore, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.TOP or Gravity.END))
        }
        // R261 (Emre: "can I maybe swipe it away with my finger instead of having to wait?"): a finger flicks a note away, left or
        // right. It goes as if left to wait (questions answer no), so nothing is chosen by accident; a note showing a running
        // download springs back, its download carries on in Downloads.
        noteBar.setOnTouchListener(object : View.OnTouchListener {
            var x0 = 0f; var t0 = 0L; var moved = false
            override fun onTouch(v: View, e: MotionEvent): Boolean {
                val n = notes.shown ?: return false
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> { x0 = e.rawX; t0 = SystemClock.uptimeMillis(); moved = false; noteHost.animate().cancel(); return true }
                    // R272 (Emre: "it should be like a smooth disappearing motion in either direction"): the whole note moves (its holder, which
                    // fills nothing, so no edge cuts it off) and fades as it goes, reaching nothing at about its own width
                    MotionEvent.ACTION_MOVE -> { val dx = e.rawX - x0; if (Math.abs(dx) > Design.Space.S * dp) moved = true
                        if (moved) { noteHost.translationX = dx; noteBar.alpha = (1f - Math.abs(dx) / (noteBar.width.coerceAtLeast(1) * 1.1f)).coerceIn(0f, 1f) }; return true }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        val dx = e.rawX - x0; val ms = (SystemClock.uptimeMillis() - t0).coerceAtLeast(1L)
                        val away = moved && n.live == null && (Math.abs(dx) > noteBar.width * 0.3f || Math.abs(dx) / ms > NOTE_FLICK * dp)
                        if (away) {
                            // R272: it carries on at the speed the finger gave it, slowing to a stop just past the screen's edge, fading out
                            val room = (noteHost.parent as? View)?.width ?: overlay.width
                            val to = if (dx < 0) -(noteHost.left + noteHost.width + Design.Space.XL * dp) else (room - noteHost.left + Design.Space.XL * dp)
                            val speed = (Math.abs(dx) / ms).coerceAtLeast(NOTE_FLICK * dp)
                            val dur = (Math.abs(to - noteHost.translationX) / speed * 1.5f).toLong().coerceIn(140L, Design.Motion.SLOW)
                            noteBar.animate().alpha(0f).setDuration(dur).setInterpolator(android.view.animation.DecelerateInterpolator()).start()
                            noteHost.animate().translationX(to).setDuration(dur).setInterpolator(android.view.animation.DecelerateInterpolator(1.5f))
                                .withEndAction { noteHost.translationX = 0f; if (notes.shown === n) { noteSwept = true; answerNote(false) } else noteBar.alpha = 1f }.start()
                        } else {
                            noteHost.animate().translationX(0f).setDuration(Design.Motion.STANDARD).setInterpolator(Design.Motion.ARRIVE).start()
                            noteBar.animate().alpha(1f).setDuration(Design.Motion.STANDARD).setInterpolator(Design.Motion.ARRIVE).start()
                        }
                        return true }
                }
                return false
            }
        })
        return noteHost
    }

    /** R149: the card, and on a note you can act on, a quiet line along its foot that shortens as its time runs out. */
    private inner class NoteBack : android.graphics.drawable.Drawable() {
        var ring = false; set(v) { if (field != v) { field = v; invalidateSelf() } }
        var part = -1f; set(v) { if (field != v) { field = v; invalidateSelf() } }       // -1: no line
        var sweep = -1f; set(v) { if (field != v) { field = v; invalidateSelf() } }      // R168: 0..1 phase of the "working on it" sweep; -1 off
        /** R289: Pine, or amber on a careful note (its ring and time line). */
        var tone = Look.PINE; set(v) { if (field != v) { field = v; invalidateSelf() } }
        private val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG); private val r = android.graphics.RectF()
        override fun draw(c: android.graphics.Canvas) {
            // R224: a floating card like the others: corner 24, the quiet rim (1.5, Veil.RIM), the small ring (2) while you answer it
            val b = bounds; val rad = NOTE_CORNER * dp
            r.set(b); p.style = android.graphics.Paint.Style.FILL; p.color = Look.PANEL; c.drawRoundRect(r, rad, rad, p)
            val sw = (if (ring) Design.Size.RING_S else Design.Size.EDGE) * dp
            r.inset(sw / 2f, sw / 2f); p.style = android.graphics.Paint.Style.STROKE; p.strokeWidth = sw; p.color = if (ring) tone else Design.Veil.RIM
            c.drawRoundRect(r, rad - sw / 2f, rad - sw / 2f, p)
            if (part >= 0f) {   // R163-A (Emre's pick): a rail from the icon's edge to the button's edge, in its own row
                // R224: 4 high, from the card's 16 inset to its 16 inset, 12 above the card's foot
                val h = Design.Space.XS * dp; val x0 = b.left + Design.Space.L * dp; val x1 = b.right - Design.Space.L * dp; val y = b.bottom - Design.Space.M * dp - h
                p.style = android.graphics.Paint.Style.FILL
                r.set(x0, y, x1, y + h); p.color = Design.Veil.LIFT; c.drawRoundRect(r, h / 2f, h / 2f, p)
                if (sweep >= 0f) {      // R168: a short Pine piece that runs along the rail, eased, while the end can't be told yet
                    val seg = (x1 - x0) * 0.28f; val e = sweep * sweep * (3f - 2f * sweep)
                    val a = (x0 - seg + (x1 - x0 + seg) * e).coerceAtLeast(x0); val z = (x0 + (x1 - x0 + seg) * e).coerceAtMost(x1)
                    if (z > a) { r.set(a, y, z, y + h); p.color = Look.PINE; c.drawRoundRect(r, h / 2f, h / 2f, p) }
                } else if (part > 0f) { r.set(x0, y, x0 + (x1 - x0) * part, y + h); p.color = tone; c.drawRoundRect(r, h / 2f, h / 2f, p) }
            }
        }
        override fun setAlpha(a: Int) {}
        override fun setColorFilter(cf: android.graphics.ColorFilter?) {}
        @Deprecated("Deprecated in Java") override fun getOpacity() = android.graphics.PixelFormat.TRANSLUCENT
    }
    private val noteBg by lazy { NoteBack() }
    private fun noteBack(ring: Boolean) = noteBg.apply { this.ring = ring }

    /** R194: notes that are about the page on screen, so they stay with its tab (see [Notes.at]). The rest are Thimble's own. */
    private val pageNotes = setOf("kept", "popup", "tr-own", "tr-offer", "tr-done", "tr-fail", "tr-live", "apk-pick")
    private fun postNote(n: Note) {
        // R302: a note that needs an answer is heard (not Undo, which follows a press you just made); a finished download or backup too
        if (n.key == "dl-saved" || n.key == "bk-saved") snd(Sounds.Cue.DONE) else if (n.question && n.yes != "Undo") snd(Sounds.Cue.ASK) else if (!n.question) snd(Sounds.Cue.NOTE)
        if (n.tab == null && n.key in pageNotes) n.tab = (page as? GeckoPage)?.tabKey()
        // R148: an Undo you just caused comes first; a "Saved" note still waiting steps aside (its file is on the Downloads page)
        if (n.oneTap && n.yes == "Undo" && notes.shown?.key == "dl-saved") notes.answer(false, SystemClock.uptimeMillis())
        if (notes.post(n, SystemClock.uptimeMillis(), System.currentTimeMillis() / 86_400_000L)) showNote()
    }

    /** R252: the picture fills the note's tile, cut to its rounded corner. */
    private fun notePhotoTile(b: android.graphics.Bitmap) {
        noteTile.removeAllViews(); noteTile.background = noteTileBg; noteTile.clipToOutline = true
        noteTile.addView(android.widget.ImageView(this).apply { scaleType = android.widget.ImageView.ScaleType.CENTER_CROP; setImageBitmap(b) },
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
    }
    /** R252: a picture that arrives after its note is up goes into the tile now, if that note is still the one shown. */
    private fun notePhoto(n: Note) { if (notes.shown === n) n.photo?.let { notePhotoTile(it) } }

    /** R289: A held on a careful note: the button lights at once, and after [CAREFUL_MS] the answer is yes. Let go early: nothing. */
    private fun carefulHold() {
        val at = SystemClock.uptimeMillis(); carefulDownAt = at; val n = notes.shown
        (noteYes.background as? android.graphics.drawable.GradientDrawable)?.setColor(Look.WARN); noteYes.setTextColor(Look.INK); tick()
        noteDone.postDelayed({ if (carefulDownAt == at && notes.shown === n) { carefulDownAt = 0L; snd(Sounds.Cue.HOLD); answerNote(true) } }, CAREFUL_MS)
    }
    private fun carefulLetGo() {
        if (carefulDownAt == 0L) return; carefulDownAt = 0L
        if (notes.shown?.careful == true) { (noteYes.background as? android.graphics.drawable.GradientDrawable)?.setColor(Look.WARN_BOX); noteYes.setTextColor(Look.WARN) }
    }
    private fun answerAlt() { noteEngaged = false; tick(); notes.answerAlt(SystemClock.uptimeMillis()); showNote() }
    private fun answerNote(yes: Boolean) { noteEngaged = false; tick(); notes.answer(yes, SystemClock.uptimeMillis()); showNote() }

    /** Shows what [notes] says is current. A new note slides up from the bottom; a finished one slides down and fades. */
    /** R166-C: opens a downloaded app file on the device and says what installing it will do, before Android's own screen. */
    private fun apkCheckThenNote(d: GeckoPage.Download, title: String, sub: String, verb: String, g: Int, open: () -> Unit, w: DlWatch? = null) {
        w?.checking = true
        val t0 = SystemClock.uptimeMillis()
        fun postNote(n: Note) { dlWatches.remove(watchKey(d)); swapNote(w?.note, n) }
        val bundle = Regex("\\.(apks|xapk|apkm)$", RegexOption.IGNORE_CASE).containsMatchIn(d.name)
        // R169: a bundle (.apks, .xapk, .apkm) isn't something Android's installer can open; say so, and hand it to an installer app
        val plain = { if (bundle) postNote(Note("dl-saved", "${SystemClock.uptimeMillis()}", d.name, "An app bundle  ·  opens in an installer app like SAI", question = true, yes = "Open", no = "Later", oneTap = true, glyph = g) { yes -> if (yes) open() })
            else postNote(Note("dl-saved", "${SystemClock.uptimeMillis()}", title, sub, question = true, yes = verb, no = "Later", oneTap = true, glyph = g) { yes -> if (yes) openWithNote(title, open) }) }
        val app = applicationContext
        Thread {
            // R168: the file was also written to the cache as it arrived, so the check starts at once (no 30 MB copy first)
            val made = d.copy?.takeIf { it.exists() && it.length() == d.done }
            val tmp = made ?: java.io.File(cacheDir, "check.apk")
            val c = try {
                if (made == null) contentResolver.openInputStream(d.uri!!)?.use { i -> java.io.FileOutputStream(tmp).use { o -> i.copyTo(o, 1 shl 16) } }
                ApkHelp.check(app, tmp.path)
            } catch (e: Exception) { Log.i(TAG, "apk check failed: ${e.javaClass.simpleName}"); null } finally { tmp.delete(); d.copy = null }
            Log.i(TAG, "apk check took ${SystemClock.uptimeMillis() - t0} ms (copy made while downloading: ${made != null})")
            runOnUiThread {
                if (c == null && !bundle) { postNote(Note("dl-saved", "${SystemClock.uptimeMillis()}", "Can’t install ${d.name}", "The file isn’t a complete app (cut off or damaged)", glyph = Glyph.CLOSE)); return@runOnUiThread }
                if (c == null) { plain(); return@runOnUiThread }
                Log.i(TAG, "apk check ${c.pkg} ${c.version} -> ${c.kind}")
                val name = "${c.label} ${c.version}".trim()
                when (c.kind) {
                    ApkHelp.Kind.NEW -> postNote(Note("dl-saved", "${SystemClock.uptimeMillis()}", name, "A new app  ·  ${mbOf(d.done)}", question = true, yes = "Install", no = "Later", oneTap = true, glyph = g, pic = c.icon) { yes -> if (yes) openWithNote(name, open, c.icon) })
                    ApkHelp.Kind.UPDATE -> postNote(Note("dl-saved", "${SystemClock.uptimeMillis()}", name, "Updates the ${c.haveVersion} you have", question = true, yes = "Install", no = "Later", oneTap = true, glyph = g, pic = c.icon) { yes -> if (yes) openWithNote(name, open, c.icon) })
                    ApkHelp.Kind.SAME -> postNote(Note("dl-saved", "${SystemClock.uptimeMillis()}", name, "The same version you have", question = true, yes = "Install again", no = "Later", oneTap = true, glyph = g, pic = c.icon) { yes -> if (yes) openWithNote(name, open, c.icon) })
                    // Android refuses these with a bare "App not installed"; say why instead, and offer nothing that would fail
                    ApkHelp.Kind.OLDER -> postNote(Note("dl-saved", "${SystemClock.uptimeMillis()}", "Can’t install ${c.label}", "It’s older than the ${c.haveVersion} you have", glyph = Glyph.CLOSE, pic = c.icon))
                    ApkHelp.Kind.OTHER_MAKER -> postNote(Note("dl-saved", "${SystemClock.uptimeMillis()}", "Can’t update ${c.label}", "Made by a different maker than yours", glyph = Glyph.CLOSE, pic = c.icon))
                }
            }
        }.start()
    }
    /** R168: sizes count like GitHub and Windows do (1 MB = 1024 × 1024 bytes), so the note says the same size as the page you chose it on. */
    private fun mbOf(b: Long) = GeckoPage.mb(b)

    /**
     * R168 (Emre: "there needs to be like a loading state or some kind of visual confirmation"): a download is one card from
     * the press to the end. Download → "Starting the download…" (a moving sweep) → "Downloading · 12 of 33 MB" (the rail
     * fills) → "Checking the app…" → what installing will do. The card changes in place; it never slides away in between.
     */
    private inner class DlWatch(val title: String, val glyph: Int) {
        var d: GeckoPage.Download? = null
        var checking = false
        val live = Live("Starting the download…")
        val note = Note("dl-live", "w${SystemClock.uptimeMillis()}@${System.identityHashCode(this)}", title, live.sub, glyph = glyph, live = live)
        init { live.pull = {
            val x = d
            when {
                x == null -> { live.sub = "Starting the download…"; live.part = -1f }
                checking || x.finished -> { live.sub = if (dlKind(x) == 1) "Checking the app…" else "Saving…"; live.part = if (dlKind(x) == 1) -1f else 1f }
                x.total > 0 -> { live.sub = "Downloading  ·  ${liveSize(x.done, x.total)}"; live.part = (x.done.toFloat() / x.total).coerceIn(0f, 1f) }
                else -> { live.sub = "Downloading  ·  ${mbOf(x.done)}"; live.part = -1f }
            }
        } }
    }
    private val dlWatches = HashMap<String, DlWatch>()

    // ---------------------------------------------------------------- R172: translate pages (Firefox's own, on the device)

    private lateinit var addrBox: FrameLayout
    /** R244: the window is too narrow for the address and the buttons on one line. */
    private var narrowMenu = false
    private fun addrTopViews(): List<View> = listOf<View>(address, rdChip, snipChip, trChip).filter { it.isFocusable && it.visibility == View.VISIBLE }
    private lateinit var trChip: LinearLayout
    private lateinit var trIcon: Glyph
    private lateinit var trCode: TextView
    private val trPrefs by lazy { getSharedPreferences("translate", MODE_PRIVATE) }
    private val trOffered = HashSet<String>()            // languages the card has offered since Thimble opened
    private var trJob: TrJob? = null
    private var trChipState = ""
    private inner class TrJob(val g: GeckoPage, val from: String, val to: String) {
        val tab = g.tabKey(); var done = false; var size = -1L
        val live = Live("On ${ApkHelp.deviceWord()} · nothing leaves it", widest = "Getting the ${langName(from)} pack · once, 88 MB")
        val note = Note("tr-live", "tr${SystemClock.uptimeMillis()}", "Translating from ${langName(from)}", live.sub, glyph = Glyph.TRANSLATE, live = live).also { it.tab = tab }
        init { live.pull = {
            val ready = g.trInfo(g.indexOfKey(tab))?.isEngineReady == true
            live.sub = if (!ready && size > 0L) "Getting the ${langName(from)} pack · once, ${mbOf(size)}" else "On ${ApkHelp.deviceWord()} · nothing leaves it"; live.part = -1f
        } }
    }
    private fun langName(code: String?): String = code?.let { java.util.Locale.forLanguageTag(it).getDisplayLanguage(java.util.Locale.ENGLISH) }?.takeIf { it.isNotBlank() } ?: (code ?: "")
    private fun base(code: String?) = code?.substringBefore('-')?.lowercase() ?: ""

    /** The address row in step order: the chip comes right after the address, inside it. */
    private fun addrRowViews(): List<View> = (0 until addrRow.childCount).map { addrRow.getChildAt(it) }
        .flatMap { if (::addrBox.isInitialized && it === addrBox) listOf(address, rdChip, snipChip, trChip) else listOf(it) }
        .filter { it.isFocusable && it.visibility == View.VISIBLE }

    /** What the page on screen is: (its language, yours, translated now). Null when there's nothing to offer. */
    private fun trNow(): Triple<String, String, Boolean>? {
        val g = page as? GeckoPage ?: return null; val st = g.trInfo() ?: return null
        val pair = st.requestedTranslationPair
        val doc = st.detectedLanguages?.docLangTag; val you = st.detectedLanguages?.userLangTag ?: "en"
        if (pair?.fromLanguage != null && pair.toLanguage != null) return Triple(pair.fromLanguage!!, pair.toLanguage!!, true)
        if (doc == null || st.detectedLanguages?.isDocLangTagSupported != true || base(doc) == base(you)) return null
        return Triple(doc, you, false)
    }

    /** The chip: hidden when the page is in your language; its language when it could be translated; Pine and yours once translated. */
    private fun updateTrChip() {
        if (!::trChip.isInitialized) return
        val t = trNow()
        val show = t != null && page.url?.let { !isStart(it) } == true
        trChip.visibility = if (show) View.VISIBLE else View.GONE
        if (show) {
            val (from, to, done) = t
            trCode.text = (if (done) base(to) else base(from)).uppercase()
            trIcon.color = if (done) Look.PINE_TEXT else Look.TEXT; trIcon.invalidate()
            trCode.setTextColor(if (done) Look.PINE_TEXT else Look.MUTED)
            val want = if (done) "done" else "offer"
            if (trChipState != want) { trChipState = want; trChip.background = Look.box(dp, 20f, Look.RAISED) }      // the rest fill never looks like "chosen"; translated shows in the Pine icon and letters
            trChip.contentDescription = if (done) "Translated from ${langName(from)}. Show the original" else "Translate this page from ${langName(from)}"
        }
        addrPad()
    }
    /** The address text stops short of the chips at its end (snips, translate), whatever their width. */
    private fun addrPad() {
        val any = trChip.visibility == View.VISIBLE || snipChip.visibility == View.VISIBLE || rdChip.visibility == View.VISIBLE
        val end = if (any) { addrChips.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED); addrChips.measuredWidth + (Design.Space.M * dp).toInt() } else (Design.Space.L * dp).toInt()
        if (address.paddingEnd != end) address.setPaddingRelative((Design.Space.L * dp).toInt(), 0, end, 0)
    }

    // ---------------------------------------------------------------- R180: a site's snips, off and on
    private lateinit var addrChips: LinearLayout
    private lateinit var snipChip: LinearLayout
    private lateinit var snipIcon: Glyph
    private lateinit var snipCount: TextView
    private val snipKnown = HashMap<String, Pair<Int, Boolean>>()     // host -> (snips, off), so the chip shows at once when the menu opens
    private fun snipHost(): String = page.url?.let { u -> if (isStart(u)) "" else try { android.net.Uri.parse(u).host ?: "" } catch (_: Exception) { "" } } ?: ""
    private fun snipChipShow(n: Int, off: Boolean) {
        val was = snipChip.visibility == View.VISIBLE
        snipChip.visibility = if (n > 0) View.VISIBLE else View.GONE
        if (n > 0) {
            snipIcon.color = if (off) Look.MUTED else Look.PINE_TEXT; snipIcon.invalidate()
            snipCount.text = if (off) "Off" else "$n"; snipCount.setTextColor(if (off) Look.MUTED else Look.PINE_TEXT)
            snipChip.contentDescription = if (off) "Snips off: the original page. Hide the $n snipped ${if (n == 1) "part" else "parts"} again" else "$n snipped ${if (n == 1) "part" else "parts"} hidden. Show the original page"
        }
        addrPad()
        if (was != (n > 0) && shelf.visibility == View.VISIBLE) fillShelf(0L)      // the address row's steps change with it
    }
    /** What the page on screen says about its snips; the chip follows. */
    private fun updateSnipChip() {
        if (!::snipChip.isInitialized) return
        val host = snipHost()
        if (host.isEmpty() || page !is GeckoPage) { snipChipShow(0, false); return }
        snipKnown[host]?.let { (n, off) -> snipChipShow(n, off) }
        page.call("SNIP_STATE", "") { r -> runOnUiThread { val o = partJson(r) ?: return@runOnUiThread
            if (o.optInt("ok") != 1 || snipHost() != host) return@runOnUiThread
            val n = o.optInt("snips"); val off = o.optInt("off") == 1
            if (snipKnown[host] != (n to off)) { snipKnown[host] = n to off; snipChipShow(n, off) } } }
    }
    /** The switch, from the address chip or X in Snip: on hides the snipped parts, off shows the original page. Null flips it. */
    private fun snipSwitch(on: Boolean?) {
        val host = snipHost(); if (host.isEmpty()) return
        val want = on ?: (snipKnown[host]?.second ?: false)       // off now -> switch on, and the other way round
        tick()
        page.call("SNIP_SET", if (want) "1" else "0") { r -> runOnUiThread { val o = partJson(r) ?: return@runOnUiThread; Log.i(TAG, "snip set $want -> $r")
            if (o.optInt("ok") != 1) return@runOnUiThread
            val n = o.optInt("snips"); val off = o.optInt("off") == 1
            snipKnown[host] = n to off; snipChipShow(n, off)
            if (partMode == 1 && partKind == "snip") partShow(o)
            val parts = "$n ${if (n == 1) "part" else "parts"}"
            if (off) showLabel("Original page", "Your $parts ${if (n == 1) "stays" else "stay"} saved · switch snips on again to hide them")
            else showLabel("Snips on", "$parts hidden on this site") } }
    }

    private fun trChipPress() {
        val g = page as? GeckoPage ?: return; val (from, to, done) = trNow() ?: return
        if (done) { g.showOriginal(); return }
        closeShelf()
        // R191 (Emre: "if the page has its own English version… it kind of switches to English"): the button asks too, not only the first offer
        val pageUrl = g.url
        page.call("OWN_LANG2", base(to)) { r -> runOnUiThread {
            val own = r?.let { if (it.startsWith("\"")) try { org.json.JSONTokener(it).nextValue() as? String } catch (_: Exception) { null } else it }?.takeIf { it.startsWith("http") }
            Log.i(TAG, "translate: button $from>$to own=${own ?: "none"}")
            if (page.url != pageUrl) return@runOnUiThread
            if (own == null) { trStart(g, from, to, from = null); return@runOnUiThread }
            val u = Uri.parse(own); val where = (u.host?.removePrefix("www.") ?: "") + (u.path?.takeIf { it.length > 1 }?.let { if (it.length > 22) it.take(21) + "…" else it } ?: "")
            postNote(Note("tr-own", hostOf(pageUrl), "This site has its own ${langName(to)} page", where, question = true, yes = "Open it", no = "Not now", alt = "Translate here", altAnswer = { trStart(g, from, to, from = notes.shown) }, glyph = Glyph.TRANSLATE, ms = 12_000L, lapse = {}) { yes ->
                if (yes) page.load(own) }) } }
    }

    /** The engine says the page on screen could be translated: ask (once per language), do it (Always), or leave it to the button. */
    private fun trOffer() {
        updateTrChip()
        val g = page as? GeckoPage ?: return; val (from, to, done) = trNow() ?: return
        if (done || (trJob?.let { !it.done } == true)) return
        val lang = base(from)
        val mode = tune["trans"]
        if (mode == 1 || trPrefs.getString("lang.$lang", "") == "always") { trStart(g, from, to, from = null); return }
        if (mode == 2 || !trOffered.add(lang)) return
        val pageUrl = g.url
        // Emre's idea: when the site has its own page in your language, that comes first; Firefox's translation is one press away
        page.call("OWN_LANG2", base(to)) { r ->
            val own = r?.let { if (it.startsWith("\"")) try { org.json.JSONTokener(it).nextValue() as? String } catch (_: Exception) { null } else it }?.takeIf { it.startsWith("http") }
            if (page.url != pageUrl) return@call
            Log.i(TAG, "translate: offer $from>$to own=${own ?: "none"}")
            if (own != null) {
                val u = Uri.parse(own); val where = (u.host?.removePrefix("www.") ?: "") + (u.path?.takeIf { it.length > 1 }?.let { if (it.length > 22) it.take(21) + "…" else it } ?: "")
                postNote(Note("tr-own", hostOf(pageUrl), "This site has its own ${langName(to)} page", where, question = true, yes = "Open it", no = "Not now", alt = "Translate here", altAnswer = { trStart(g, from, to, from = notes.shown) }, glyph = Glyph.TRANSLATE, ms = 12_000L, lapse = {}) { yes ->
                    if (yes) page.load(own) })
            } else {
                postNote(Note("tr-offer", hostOf(pageUrl), "This page is in ${langName(from)}", "Translate it to ${langName(to)}?", question = true, yes = "Translate", no = "Not now", oneTap = true, glyph = Glyph.TRANSLATE, ms = 10_000L, lapse = {}) { yes ->
                    if (yes) trStart(g, from, to, from = notes.shown) })
            }
        }
    }

    /** One card from the press to the end, like downloads: getting the language pack (the first time), translating, done. */
    private fun trStart(g: GeckoPage, langFrom: String, to: String, from: Note?) {
        val j = TrJob(g, langFrom, to); trJob = j
        if (from != null && notes.shown === from) swapNote(from, j.note) else postNote(j.note)
        org.mozilla.geckoview.TranslationsController.RuntimeTranslation.checkPairDownloadSize(langFrom, to).accept({ n -> runOnUiThread { j.size = n ?: 0L } }, { _ -> })
        Log.i(TAG, "translate: start $langFrom>$to")
        g.translate(langFrom, to)
        noteDone.postDelayed({ if (trJob === j && !j.done) trEnd(j, false, "It took too long") }, 90_000L)
    }

    private fun trChanged() {
        updateTrChip()
        if (shelf.visibility == View.VISIBLE) fillShelf(0L)
        val j = trJob ?: return; if (j.done) return
        val st = j.g.trInfo(j.g.indexOfKey(j.tab)) ?: return
        if (st.error != null) { trEnd(j, false, st.error!!.take(40)); return }
        if (st.requestedTranslationPair?.toLanguage == j.to && st.hasVisibleChange == true) trEnd(j, true, "")
    }

    private fun trEnd(j: TrJob, ok: Boolean, why: String) {
        if (j.done) return; j.done = true
        Log.i(TAG, "translate: ${if (ok) "done" else "failed ($why)"} ${j.from}>${j.to}")
        if (!ok) { swapNote(j.note, Note("tr-fail", "f${SystemClock.uptimeMillis()}", "Couldn’t translate this page", why.ifEmpty { "Try again in a moment" }, glyph = Glyph.CLOSE)); return }
        val lang = base(j.from)
        val n = trPrefs.getInt("count.$lang", 0) + 1; trPrefs.edit().putInt("count.$lang", n).apply()
        val learn = tune["trans"] == 0 && n >= 2 && trPrefs.getString("lang.$lang", "") == "" && !trPrefs.getBoolean("asked.$lang", false)
        val host = hostOf(j.g.url)
        val card = if (learn) {
            trPrefs.edit().putBoolean("asked.$lang", true).apply()
            Note("tr-done", "d${SystemClock.uptimeMillis()}", "Translated from ${langName(j.from)}", "Translate ${langName(j.from)} pages by themselves?", question = true, yes = "Always", no = "Not now", oneTap = true, glyph = Glyph.TRANSLATE, ms = 10_000L, lapse = {}) { yes ->
                if (yes) { trPrefs.edit().putString("lang.$lang", "always").apply(); postNote(Note("info", "a${SystemClock.uptimeMillis()}", "${langName(j.from)} pages translate by themselves", "Settings › Browsing › Translate pages", glyph = Glyph.TRANSLATE)) } }
        } else Note("tr-done", "d${SystemClock.uptimeMillis()}", "Translated from ${langName(j.from)}", host, question = true, yes = "Show original", no = "Later", oneTap = true, glyph = Glyph.TRANSLATE) { yes -> if (yes) j.g.showOriginal() }
        swapNote(j.note, card)
    }
    /** R169: a download asked for from a menu shows its card at the press too, before the site has answered. */
    private fun downloadNow(g: GeckoPage, url: String, pic: android.graphics.Bitmap? = null): String {
        val name = try { Uri.decode(Uri.parse(url).lastPathSegment ?: "") } catch (_: Exception) { "" }.ifEmpty { "Download" }
        val app = Regex("\\.(apk|apks|xapk|apkm)$", RegexOption.IGNORE_CASE).containsMatchIn(name)
        val tag = "menu@${SystemClock.uptimeMillis()}"
        val w = DlWatch(if (app) ApkHelp.title(g.url, ApkHelp.Item(url, name, "")) else name, Glyph.DOWN); dlWatches[tag] = w
        w.note.photo = pic
        postNote(w.note)
        g.download(url, tag)
        return tag
    }
    private val MiB = 1_048_576L
    private fun watchKey(d: GeckoPage.Download) = d.tag.ifEmpty { "dl@${d.at}" }
    /** "12 of 33 MB", "4.2 of 8.0 MB", "310 of 900 KB": the same unit on both sides, and few digits, so it reads at a glance. */
    private fun liveSize(done: Long, total: Long) = when {
        total >= 10L * MiB -> "${done / MiB} of ${(total + MiB / 2) / MiB} MB"
        total >= MiB -> "%.1f of %.1f MB".format(done / MiB.toDouble(), total / MiB.toDouble())
        else -> "${done / 1024L} of ${(total / 1024L).coerceAtLeast(1L)} KB"
    }

    /** R168: [n] takes [old]'s place in the same card (or is posted, if [old] has gone). */
    private var morphNext = false
    private var noteWidthCarry = true
    private fun swapNote(old: Note?, n: Note) {
        // a two-button question hands over its place but not its width (the next card hugs its own words)
        if (old != null && old.question && !old.oneTap) { noteBar.minimumWidth = 0; noteWidthCarry = false }
        if (notes.swap(old, n, SystemClock.uptimeMillis(), System.currentTimeMillis() / 86_400_000L)) { if (old != null && noteOn === old) morphNext = true; showNote() }
    }
    /** R168: Install shows that something is happening until Android's installer is on screen (or 3 s at most). */
    private var openingLive: Live? = null
    private fun openWithNote(title: String, open: () -> Unit, pic: android.graphics.Bitmap? = null) {
        val l = Live("Opening the installer…").takeIf { title.isNotEmpty() }
        val was = notes.shown
        open()
        if (l == null || isFinishing) return
        if (!title.contains(".apk", true) && pic == null && was?.yes != "Install" && was?.yes != "Install again") return   // only apps go to an installer
        openingLive = l
        swapNote(was, Note("dl-open", "o${SystemClock.uptimeMillis()}", title, l.sub, glyph = Glyph.APP, pic = pic, live = l))
        noteDone.postDelayed({ l.over = true }, 3000L)
    }
    private val noteDone by lazy { android.os.Handler(mainLooper) }

    /** R286: what went wrong last time, waiting to be offered (once, a moment after the start). */
    private var crashWaiting: String? = null
    private fun crashOffer() {
        val r = crashWaiting ?: return; crashWaiting = null
        val copy = { try { getSystemService(android.content.ClipboardManager::class.java)?.setPrimaryClip(android.content.ClipData.newPlainText("Thimble bug report", r)); Log.i(TAG, "crash report copied (${r.length} letters)") } catch (_: Exception) {} }
        // R289 (Emre: "1. A but only if its really stable"): signed in to GitHub in Thimble: Report opens GitHub's new-issue page
        // already filled in, and Copy is the other button; anyone else gets Copy. Waiting never picks either.
        if (getSharedPreferences("update", MODE_PRIVATE).getBoolean("gh", false))
            postNote(Note("crash", "thimble", "Thimble closed unexpectedly", "Send the details to Thimble\u2019s GitHub", question = true, yes = "Report", no = "Not now", alt = "Copy", altAnswer = { copy() }, glyph = Glyph.BUG, ms = 15_000L, lapse = {}) { yes ->
                if (yes) { val g = page as? GeckoPage; if (g == null || !g.newTab(CrashNote.issueUrl(Updates.REPO, r))) copy() } })
        else postNote(Note("crash", "thimble", "Thimble closed unexpectedly", "Copy the details for a bug report", question = true, yes = "Copy", no = "Not now", oneTap = true, glyph = Glyph.BUG, ms = 15_000L) { yes -> if (yes) copy() })
    }

    /** R286 (Emre: "1. A"): once a day, a quiet look at GitHub for a newer Thimble; release builds only (previews and lab have no version number). */
    private var updAsking = false
    private fun updateLook(pretend: Updates.Release? = null) {
        if (pretend == null && (tune["updcheck"] == 0 || updAsking || appVersion().trim().firstOrNull()?.isDigit() != true || Lab.on)) return
        val up = getSharedPreferences("update", MODE_PRIVATE); val now = System.currentTimeMillis()
        if (pretend == null && !Updates.due(up.getLong("asked", 0L), now)) return
        updAsking = true
        Thread {
            val rel = pretend ?: Updates.fetch()
            if (pretend == null) up.edit().putLong("asked", System.currentTimeMillis()).apply()
            runOnUiThread {
                updAsking = false
                val have = if (pretend != null) "1.0" else appVersion()
                Log.i(TAG, "update look: have $have, GitHub ${rel?.version ?: "nothing"}")
                if (rel == null || !Updates.newer(have, rel.version)) return@runOnUiThread
                if (pretend == null && !Updates.offer(rel.version, up.getString("seen", "") ?: "", up.getLong("seenAt", 0L), now)) return@runOnUiThread
                up.edit().putString("seen", rel.version).putLong("seenAt", now).apply()
                val file = ApkHelp.pick(rel.files) ?: rel.files.first()
                postNote(Note("update", "thimble", "Thimble ${rel.version} is out", "A newer version" + (if (file.size.isNotEmpty()) "  ·  ${file.size}" else ""), question = true, yes = "Download", no = "Later", oneTap = true, glyph = Glyph.THIMBLE, ms = 15_000L) { yes ->
                    if (!yes) return@Note
                    val g = page as? GeckoPage ?: return@Note
                    val tag = "apk@${SystemClock.uptimeMillis()}"
                    val w = DlWatch("Thimble ${rel.version}", Glyph.DOWN); dlWatches[tag] = w
                    swapNote(notes.shown, w.note); g.download(file.url, tag)
                })
            }
        }.apply { isDaemon = true; name = "thimble-update" }.start()
    }

    /** R166-B: on a page with several app files, one note offers the one for this device (once per page). */
    private val apkOffered = HashSet<String>(); private var apkLookAt = 0L; private var apkLooks = 0; private var apkLookUrl = ""
    /** R289: whether you were signed in to GitHub the last time a GitHub page was open (yes or no only), for the crash note. */
    private var ghLookUrl = ""
    private fun ghLook() {
        val u = page.url ?: return
        if (u == ghLookUrl || (page as? GeckoPage)?.isPrivate == true) return
        val h = hostOf(u); if (h != "github.com" && !h.endsWith(".github.com")) return
        ghLookUrl = u
        page.call("GH_LOGIN", "") { r ->
            val v = r?.trim('"') ?: return@call
            if (v != "1" && v != "0") return@call
            getSharedPreferences("update", MODE_PRIVATE).edit().putBoolean("gh", v == "1").apply()
            Log.i(TAG, "github signed in: ${v == "1"}")
        }
    }
    private fun apkLook() {
        ghLook()
        val g = page as? GeckoPage ?: return
        val u = g.url ?: return
        if (!u.startsWith("http") || u in apkOffered) return
        if (u != apkLookUrl) { apkLookUrl = u; apkLooks = 0 }
        val now = SystemClock.uptimeMillis()
        if (apkLooks >= 20 || now - apkLookAt < 1500L) return      // files can arrive late (GitHub fills its list as you scroll); 30 s at most
        apkLookAt = now; apkLooks++
        page.call("APK_LINKS", "") { r ->
            val raw = r?.let { if (it.startsWith("\"")) try { org.json.JSONTokener(it).nextValue() as? String } catch (_: Exception) { null } else it } ?: return@call
            val obj = try { org.json.JSONObject(raw) } catch (_: Exception) { return@call }
            val arr = obj.optJSONArray("f") ?: return@call; val pageName = obj.optString("t")
            if (obj.optInt("p") == 1) { apkLooks--; return@call }      // R283: GitHub's full file list is still on its way
            if (arr.length() < 2 || page.url != u || u in apkOffered) return@call
            val items = (0 until arr.length()).map { arr.getJSONObject(it) }.map { ApkHelp.Item(it.optString("u"), it.optString("n"), it.optString("s"), it.optString("v"), it.optString("a")) }
            // R283: Thimble's choice and why, for the log; a clear file is offered, two or more that fit equally are offered as a choice
            val pick = ApkHelp.choose(items)
            Log.i(TAG, "apk look ${items.size} files: " + items.joinToString { "${it.name}=${ApkHelp.score(it)?.let { s -> "%.1f".format(s) } ?: "no"}${ApkHelp.tags(it.name).takeIf { t -> t.isNotEmpty() }?.joinToString("+", "[", "]") ?: ""}" } + " -> ${pick.best?.name ?: pick.why}")
            if (pick.best == null && pick.choices.isEmpty()) return@call
            if (pick.best == null && apkLooks < 3) return@call       // a list still filling in (GitHub's) gets a moment before a choice is offered
            if (tune["apkpick"] == 0) return@call
            apkOffered += u
            val best = pick.best
            if (best != null) {
                val sub = "The file for ${ApkHelp.deviceWord()}" + (if (best.size.isNotEmpty()) "  ·  ${best.size}" else "")
                Log.i(TAG, "apk offer ${best.name} of ${items.size}")
                postNote(Note("apk-pick", u, ApkHelp.title(u, best, pageName), sub, question = true, yes = "Download", no = "Not now", oneTap = true, glyph = Glyph.DOWN, ms = 12_000L) { yes -> if (yes) apkGet(g, u, best, pageName) })
            } else {
                Log.i(TAG, "apk offer a choice of ${pick.choices.size}: ${pick.choices.joinToString { it.name }}")
                postNote(Note("apk-pick", u, ApkHelp.title(u, pick.choices[0], pageName), "${pick.choices.size} files fit ${ApkHelp.deviceWord()}", question = true, yes = "Choose", no = "Not now", oneTap = true, glyph = Glyph.DOWN, ms = 12_000L) { yes -> if (yes) apkChoose(g, u, pick.choices, pageName) })
            }
        }
    }
    /** R283: downloads the chosen app file, with its live note. */
    private fun apkGet(g: GeckoPage, u: String, item: ApkHelp.Item, pageName: String) {
        val tag = "apk@${SystemClock.uptimeMillis()}"
        val w = DlWatch(ApkHelp.title(u, item, pageName), Glyph.DOWN); dlWatches[tag] = w
        swapNote(notes.shown, w.note)
        g.download(item.url, tag)
    }
    /** R283: files that fit equally (a FOSS and a Play build): each with what sets it apart, so the choice is easy to make. */
    private fun apkChoose(g: GeckoPage, u: String, choices: List<ApkHelp.Item>, pageName: String) {
        if (shelf.visibility == View.VISIBLE) closeShelf()
        val acts = choices.map { it2 ->
            val what = listOfNotNull(ApkHelp.flavour(it2.name)?.let { f -> f.replaceFirstChar { c -> c.uppercase() } }, it2.size.takeIf { s -> s.isNotEmpty() }).joinToString("  ·  ")
            PopAct(Glyph.DOWN, it2.name, sub = what.ifEmpty { null }) { apkGet(g, u, it2, pageName) } }
        val c = android.graphics.Rect(0, 0, stageHost.width, stageHost.height)
        popOpen("apk-choose", null, "Which file?", acts, c, PopAt.CENTRE, minW = (SITE_POP_W * dp).toInt())
        popHeldA = false
    }

    /** R152: with the menu open the note sits just above it. R237: and stays there when the menu changes height under it
     *  (a fold closing, a group's tabs arriving), so it never lies over the address. */
    private fun noteAboveMenu() {
        (noteBar.layoutParams as? FrameLayout.LayoutParams)?.let { lpN ->
            val want = if (shelf.visibility == View.VISIBLE && shelf.height > 0) shelf.height + (Design.Space.M * dp).toInt() else (Design.Space.L * dp).toInt()
            if (lpN.bottomMargin != want) { lpN.bottomMargin = want; noteBar.layoutParams = lpN } }
    }
    private fun showNote() {
        val n = notes.shown
        val swept = noteSwept; noteSwept = false
        if (n == null) {
            noteEngaged = false
            // R272: a note swiped away has already gone; it must not come back for a moment to leave a second time
            if (swept) { noteBar.animate().cancel(); noteBar.visibility = View.GONE; noteBar.alpha = 1f; noteBar.translationY = 0f }
            else if (noteOn != null) noteBar.animate().translationY(Design.Space.XL * dp).alpha(0f).setDuration(Design.Motion.FAST).setInterpolator(Design.Motion.LEAVE)
                .withEndAction { if (notes.shown == null) noteBar.visibility = View.GONE }.start()
            noteMore.visibility = View.GONE
            noteOn = null; return
        }
        val fresh = n !== noteOn
        val morph = fresh && morphNext && noteBar.visibility == View.VISIBLE; morphNext = false
        if (fresh && n.live != null) { liveFrom = SystemClock.uptimeMillis(); liveShown = -1f }
        noteOn = n
        // R152: with the menu open the note sits just above it (it was hidden behind the menu, so its Undo couldn't be seen)
        noteAboveMenu(); if (shelf.visibility == View.VISIBLE) shelf.post { noteAboveMenu() }
        noteHost.translationZ = NOTE_Z * dp
        // R110: in History the card keeps to the left column (its words shorten with "…" if need be), so it never lies over the list
        val inHist = ::hist.isInitialized && hist.visibility == View.VISIBLE
        val room = ((if (inHist) NOTE_ROOM_HIST else NOTE_ROOM) * dp).toInt()   // R161: notes stay small (Emre)
        noteSub.maxWidth = room
        // R148: a long name is shortened in the middle, by hand, so its ending (".apk") stays; Android's own middle cut-off
        // squeezed the title to the width of the line under it
        noteTitle.text = if ('{' in n.title) inline.spanned(n.title) else noteTitle.paint.let { pt ->
            if (pt.measureText(n.title) <= room) n.title else {
                var a = n.title.length / 2; var b = a
                while (a > 4 && pt.measureText(n.title.take(a) + "…" + n.title.drop(b)) > room) { a--; b++ }
                n.title.take(a) + "…" + n.title.drop(b)
            } }
        // the title's width is set exactly (its words, at most [room]): left to itself it took the width of the line under it
        (noteTitle.layoutParams as? LinearLayout.LayoutParams)?.let { lpT -> lpT.width = (noteTitle.paint.measureText(noteTitle.text.toString()) + TEXT_SLACK * dp).toInt().coerceAtMost(room); noteTitle.layoutParams = lpT }
        // R148: no "+1 more" any more; the next note simply follows
        noteSub.text = inline.spanned(n.live?.sub ?: n.sub); noteSub.visibility = if ((n.live?.sub ?: n.sub).isBlank()) View.GONE else View.VISIBLE
        // R168: while numbers count up the card keeps one width (the widest they'll get), so it never twitches
        noteSub.minWidth = n.live?.let { l -> noteSub.paint.measureText(l.widest.ifEmpty { "Downloading  ·  888 of 888 MB" }).toInt().coerceAtMost(room) } ?: 0
        if (fresh && n.photo != null) notePhotoTile(n.photo!!)
        else if (fresh && n.pic != null) {      // R166: an app's own icon, whole on the calm tile
            noteTile.removeAllViews(); noteTile.background = noteTileBg
            noteTile.addView(android.widget.ImageView(this).apply { setImageBitmap(n.pic) }, FrameLayout.LayoutParams((NOTE_PIC * dp).toInt(), (NOTE_PIC * dp).toInt(), Gravity.CENTER))
        } else if (fresh && n.hosts.isNotEmpty()) {
            noteTile.removeAllViews(); noteTile.background = null; noteTile.clipToOutline = false
            noteTile.addView(NoteIcon(this).apply { hosts = n.hosts }, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        } else if (fresh) { noteTile.background = if (n.careful) noteTileWarn else noteTileBg; noteTile.removeAllViews(); noteTile.addView(Glyph(this, n.glyph).apply { color = if (n.careful) Look.WARN else if (n.glyph == Glyph.THIMBLE || n.glyph == Glyph.BUG) Look.PINE else Look.TEXT },
            // R224: the thimble 24, every other mark 20 (they were 26 and 22 times a rounded-down density: 23 and 20 on the Odin)
            ((if (n.glyph == Glyph.THIMBLE || n.glyph == Glyph.BUG) Design.Size.ICON else Design.Size.ICON_S) * dp).toInt().let { gs -> FrameLayout.LayoutParams(gs, gs, Gravity.CENTER) }) }
        noteHint.visibility = if (n.question && !noteEngaged) View.VISIBLE else View.GONE
        noteHint.text = inline.spanned(if (n.oneTap) "{SELECT} ${n.yes}" else "{SELECT} Choose")
        noteAsk.visibility = if (n.question && noteEngaged) View.VISIBLE else View.GONE
        // R138: the buttons show as their badges (they used to be Pine letters), in the style of the controller in your hands
        if (n.question) { noteYes.text = inline.spanned(if (n.careful) "{A} Hold · ${n.yes}" else "{A} ${n.yes}"); noteNo.text = inline.spanned("{B} ${n.no}")
            noteAlt.visibility = if (n.alt.isNotEmpty()) View.VISIBLE else View.GONE; if (n.alt.isNotEmpty()) noteAlt.text = inline.spanned("{X} ${n.alt}") }
        // R289: a careful note's button is amber (words and fill from the warning pair, 6.7 : 1, measured); every other note keeps Pine
        for (b in listOf(noteYes, noteHint)) { (b.background as? android.graphics.drawable.GradientDrawable)?.setColor(if (n.careful) Look.WARN_BOX else Look.PINE); b.setTextColor(if (n.careful) Look.WARN else Look.INK) }
        val waitingMore = notes.more
        noteMore.text = "+$waitingMore"; noteMore.visibility = if (waitingMore > 0) View.VISIBLE else View.GONE
        noteBg.tone = if (n.careful) Look.WARN else Look.PINE
        noteBar.background = noteBack(noteEngaged)
        // R163-A: the time line has its own row under the words
        // R224: 16 under the words; with the time line, 12 + its 4 + 12 under it
        val padB = ((if ((n.question && !noteEngaged) || n.live != null) 2 * Design.Space.M + Design.Space.XS else Design.Space.L) * dp).toInt()
        if (noteBar.paddingBottom != padB) noteBar.setPadding(noteBar.paddingLeft, noteBar.paddingTop, noteBar.paddingRight, padB)
        // R168: a card that turns into the next step keeps at least its width, so it never jumps narrower and back
        noteBar.minimumWidth = if (morph) max(noteBar.minimumWidth, if (noteWidthCarry) noteBar.width else 0) else if (fresh) 0 else noteBar.minimumWidth
        noteWidthCarry = true
        // ...and the words take the spare room, so a button stays at the card's right edge, where it was
        (noteWords.layoutParams as? LinearLayout.LayoutParams)?.let { lw -> val stretch = noteBar.minimumWidth > 0
            if ((lw.weight > 0f) != stretch) { lw.weight = if (stretch) 1f else 0f; lw.width = if (stretch) 0 else WRAP_CONTENT; noteWords.layoutParams = lw } }
        if (morph) {
            // R168: the same card says what happens next; only its words and tile change, with a quick settle
            noteBar.animate().cancel(); noteBar.visibility = View.VISIBLE; noteBar.translationY = 0f; noteBar.alpha = 1f
            for (v in listOf<View>(noteTitle, noteSub, noteTile)) { v.animate().cancel(); v.alpha = 0.35f; v.animate().alpha(1f).setDuration(Design.Motion.FAST).setInterpolator(Design.Motion.ARRIVE).start() }
        } else if (fresh) {
            noteBar.animate().cancel(); noteBar.visibility = View.VISIBLE
            noteBar.translationY = Design.Space.XL * dp; noteBar.alpha = 0f
            noteBar.animate().translationY(0f).alpha(1f).setDuration(Design.Motion.STANDARD).setInterpolator(Design.Motion.ARRIVE).start()
        }
    }

    // ---------------------------------------------------------------- History (R106, built R107)

    private val history by lazy { History(this) }
    private lateinit var hist: FrameLayout
    private lateinit var histSearch: EditText
    private lateinit var histClosed: LinearLayout
    private lateinit var histList: LinearLayout
    private lateinit var histScroll: ScrollView
    private lateinit var histBar: LinearLayout
    private lateinit var histCount: TextView
    private lateinit var histLeft: View
    private val histRows = ArrayList<View>()          // the history rows, top to bottom (day headers are not rows)
    private val histDayStart = ArrayList<Int>()       // index in histRows where each day starts
    private var histXAt = 0L; private var histXHeld = false
    private var histADownAt = 0L; private var histAHeld = false

    private fun imeShowing() = Build.VERSION.SDK_INT >= 30 && window.decorView.rootWindowInsets?.isVisible(WindowInsets.Type.ime()) == true
    private fun quickHistSearchTyping() = histSearch.hasFocus() && imeShowing()

    private fun buildHistory(): View {
        histSearch = EditText(this).apply {
            hint = "Search your history"; setHintTextColor(Look.MUTED); setTextColor(Look.TEXT); textSize = Design.Type.TITLE; isSingleLine = true
            // R220: a pill of the header's height, its words 16 in (from 18)
            background = Look.box(dp, Design.Corner.pill(PAGE_HEAD)); setPadding((Design.Space.L * dp).toInt(), 0, (Design.Space.L * dp).toInt(), 0)
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH or android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI or android.view.inputmethod.EditorInfo.IME_FLAG_NO_FULLSCREEN
            addTextChangedListener(object : android.text.TextWatcher {
                override fun afterTextChanged(e: android.text.Editable?) { fillHistory() }
                override fun beforeTextChanged(a: CharSequence?, b: Int, c: Int, d: Int) {}
                override fun onTextChanged(a: CharSequence?, b: Int, c: Int, d: Int) {}
            })
            setOnEditorActionListener { _, _, _ -> getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(windowToken, 0); histRows.firstOrNull()?.let { choose(it) }; true }
        }
        histCount = text("", Design.Type.TITLE, Look.TEXT, true)
        histBar = pickBar(histCount, listOf(Triple("{X}", "Open in tabs") { histOpenPicked() }, Triple("{hold X}", "Remove") { histRemovePicked() }, Triple("{B}", "Done") { histSelect(false) }))
        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            addView(Glyph(this@MainActivity, Glyph.HISTORY), LinearLayout.LayoutParams((Design.Size.ICON * dp).toInt(), (Design.Size.ICON * dp).toInt()))
            addView(text("History", Design.Type.DISPLAY, Look.TEXT, true), lp(WRAP_CONTENT, WRAP_CONTENT, Design.Space.M))
            // R110: while picking several, the search box gives its place to a bar that says how many and what you can do; same box, so nothing moves
            addView(FrameLayout(this@MainActivity).apply { addView(histSearch, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)); addView(histBar, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)) },
                LinearLayout.LayoutParams(0, (PAGE_HEAD * dp).toInt(), 1f).apply { marginStart = (Design.Space.XXL * dp).toInt() })
        }
        histClosed = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        histList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 0, 0, (Design.Space.XL * dp).toInt()) }
        histScroll = object : ScrollView(this) { override fun getSolidColor() = BG }.apply {
            isVerticalScrollBarEnabled = false; addView(histList); isFocusable = false
            isVerticalFadingEdgeEnabled = true; setFadingEdgeLength((Design.Space.L * dp).toInt())        // rows fade under the top and bottom, never cut off mid-letter
        }
        val leftScroll = ScrollView(this).apply { isVerticalScrollBarEnabled = false; addView(histClosed); isFocusable = false }
        histLeft = leftScroll
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(leftScroll, LinearLayout.LayoutParams((HIST_LEFT_W * dp).toInt(), MATCH_PARENT))
            addView(histScroll, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f).apply { marginStart = (Design.Space.XL * dp).toInt() })
        }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            // R220: the same frame as Settings: 24 from the sides, 16 from the top, a 48 header, 16 to the lists
            setPadding((Design.Space.XL * dp).toInt(), (Design.Space.L * dp).toInt(), (Design.Space.XL * dp).toInt(), 0)
            addView(head, LinearLayout.LayoutParams(MATCH_PARENT, (PAGE_HEAD * dp).toInt()))
            addView(body, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f).apply { topMargin = (Design.Space.L * dp).toInt() })
        }
        // it takes every touch (nothing reaches the page behind) but can never be "chosen" itself: only what is in it (R110: that lit the whole screen)
        hist = FrameLayout(this).apply { setBackgroundColor(BG); addView(col); visibility = View.GONE; isClickable = true; focusable = View.NOT_FOCUSABLE; defaultFocusHighlightEnabled = false }
        return hist
    }

    // ---------------------------------------------------------------- R147: Downloads, its own page (R19 layout, today's look)

    private lateinit var dlPage: FrameLayout
    private lateinit var dlList: LinearLayout
    private lateinit var dlScroll: ScrollView
    private lateinit var dlHeadCount: TextView
    private lateinit var dlFilterCol: LinearLayout
    private class DlItem(val view: View, val d: GeckoPage.Download, val sub: TextView, val bar: DlBar?, val end: TextView, val check: CheckMark? = null, val slot: View? = null)
    /** R152: picking several files, the History way: hold A → Select several; A ticks; the bar on top says how many and what fits them. */
    private var dlSelecting = false
    private val dlPicked = LinkedHashSet<GeckoPage.Download>()
    private lateinit var dlBar: LinearLayout
    private lateinit var dlPickCount: TextView
    private lateinit var dlSavedNote: TextView
    private val dlItems = ArrayList<DlItem>()
    private var dlFilter = 0
    private var dlXAt = 0L; private var dlXHeld = false
    private var dlFilledAt = 0L
    private val dlHidden = HashSet<GeckoPage.Download>()        // deleted, but the note still offers Undo
    private val dlFilters = listOf("All", "Apps", "Videos", "Pictures", "Music", "Documents", "Zip files", "Screenshots")
    private fun dlUp() = ::dlPage.isInitialized && dlPage.visibility == View.VISIBLE

    /** Which filter a file belongs to (0 = only in All), by its type and, when the site didn't say, its ending. */
    private fun dlKind(d: GeckoPage.Download): Int {
        val ext = d.name.substringAfterLast('.', "").lowercase(); val m = d.mime.lowercase()
        return when {
            d.shot -> 7                                    // R158: Thimble's own screenshots have their own filter, apart from Pictures
            m == "application/vnd.android.package-archive" || ext in setOf("apk", "apks", "xapk", "apkm") -> 1
            m.startsWith("video/") || ext in setOf("mp4", "mkv", "webm", "mov", "avi", "m4v") -> 2
            m.startsWith("image/") || ext in setOf("png", "jpg", "jpeg", "gif", "webp", "avif", "heic") -> 3
            m.startsWith("audio/") || ext in setOf("mp3", "flac", "ogg", "opus", "wav", "m4a", "aac") -> 4
            m == "application/pdf" || m.startsWith("text/") || ext in setOf("pdf", "epub", "txt", "md", "doc", "docx", "odt", "xls", "xlsx", "ods", "ppt", "pptx", "csv", "cbz", "cbr", "mobi") -> 5
            ext in setOf("zip", "7z", "rar", "tar", "gz", "xz", "bz2", "zst", "tgz") || m.contains("zip") || m.contains("x-7z") || m.contains("rar") -> 6
            else -> 0
        }
    }
    private fun dlGlyph(k: Int) = when (k) { 1 -> Glyph.APP; 2 -> Glyph.FILM; 3 -> Glyph.IMAGE; 4 -> Glyph.MUSIC; 6 -> Glyph.ARCHIVE; 7 -> Glyph.CAMERA; else -> Glyph.FILE }
    /** R158: a screenshot reads as one ("Screenshot of wikipedia.org"), not as its long file name. */
    private fun dlTitle(d: GeckoPage.Download): String = if (!d.shot) d.name else {
        val host = dlSite(d.site.ifEmpty { "a page" })
        if (d.name.contains("(whole page)") || d.name.contains("screens)")) "Whole page of $host" else "Screenshot of $host"
    }
    private fun dlRunning(d: GeckoPage.Download) = !d.finished && !d.failed

    /** A thin progress line under a running download: a calm track and the part that's done in Pine. */
    private class DlBar(c: android.content.Context) : View(c) {
        var part = 0f; set(v) { if (field != v) { field = v; invalidate() } }
        private val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG); private val r = android.graphics.RectF()
        override fun onDraw(c: android.graphics.Canvas) {
            val h = height.toFloat(); r.set(0f, 0f, width.toFloat(), h); p.color = Look.RAISED; c.drawRoundRect(r, h / 2f, h / 2f, p)
            if (part > 0f) { r.right = width * part.coerceIn(0f, 1f); p.color = Look.PINE; c.drawRoundRect(r, h / 2f, h / 2f, p) }
        }
    }

    private fun buildDownloads(): View {
        dlHeadCount = text("", Design.Type.BODY, Look.MUTED)
        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            addView(Glyph(this@MainActivity, Glyph.DOWN), LinearLayout.LayoutParams((Design.Size.ICON * dp).toInt(), (Design.Size.ICON * dp).toInt()))
            addView(text("Downloads", Design.Type.DISPLAY, Look.TEXT, true), lp(WRAP_CONTENT, WRAP_CONTENT, Design.Space.M))
            // where the files are, said once, in words a person uses; while picking, the picking bar takes this place
            dlSavedNote = text("Saved in the Download folder", Design.Type.BODY, Look.MUTED)
            dlPickCount = text("", Design.Type.TITLE, Look.TEXT, true)
            dlBar = pickBar(dlPickCount, emptyList())
            addView(FrameLayout(this@MainActivity).apply {
                addView(dlSavedNote, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.END or Gravity.CENTER_VERTICAL))
                addView(dlBar, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            }, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f).apply { marginStart = (Design.Space.XXL * dp).toInt() })
        }
        dlFilterCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        dlList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 0, 0, (Design.Space.XL * dp).toInt()) }
        dlScroll = object : ScrollView(this) { override fun getSolidColor() = BG }.apply {
            isVerticalScrollBarEnabled = false; addView(dlList); isFocusable = false
            isVerticalFadingEdgeEnabled = true; setFadingEdgeLength((Design.Space.L * dp).toInt())
        }
        val right = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(dlHeadCount, lp(MATCH_PARENT, WRAP_CONTENT, LIST_IN))
            addView(dlScroll, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f).apply { topMargin = (Design.Space.M * dp).toInt() })
        }
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            // R220: the filter column as wide as Settings' sections (240, was 220), the same line beside it
            addView(dlFilterCol, LinearLayout.LayoutParams((SettingsPage.LEFT_W * dp).toInt(), MATCH_PARENT))
            addView(View(this@MainActivity).apply { setBackgroundColor(Design.Veil.EDGE) }, LinearLayout.LayoutParams((Design.Size.HAIRLINE * dp).toInt(), MATCH_PARENT).apply { marginStart = (Design.Space.S * dp).toInt(); bottomMargin = (Design.Space.XL * dp).toInt() })
            addView(right, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f).apply { marginStart = (Design.Space.XL * dp).toInt() })
        }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((Design.Space.XL * dp).toInt(), (Design.Space.L * dp).toInt(), (Design.Space.XL * dp).toInt(), 0)
            addView(head, LinearLayout.LayoutParams(MATCH_PARENT, (PAGE_HEAD * dp).toInt()))
            addView(body, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f).apply { topMargin = (Design.Space.L * dp).toInt() })
        }
        dlPage = FrameLayout(this).apply { setBackgroundColor(BG); addView(col); visibility = View.GONE; isClickable = true; focusable = View.NOT_FOCUSABLE; defaultFocusHighlightEnabled = false }
        return dlPage
    }

    private fun dlShown(): List<GeckoPage.Download> = ((page as? GeckoPage)?.downloads ?: emptyList<GeckoPage.Download>()).filter { it !in dlHidden }

    private val dlFilterViews = ArrayList<LinearLayout>()
    /** R159 (Emre: "a lot of empty categories… only show the areas that actually have downloads", "screenshots higher up…
     *  the order of this list should also be smart"): All first, then only the kinds you have, the one with the newest file
     *  first. The filter you're on stays listed even if it empties, so nothing jumps away under you. */
    private fun dlOrder(): List<Int> {
        val all = dlShown()
        val kinds = all.groupBy { dlKind(it) }.filterKeys { it in 1 until dlFilters.size }
            .entries.sortedByDescending { e -> e.value.maxOf { it.at } }.map { it.key }.toMutableList()
        if (dlFilter != 0 && dlFilter !in kinds) kinds.add(0, dlFilter)
        return listOf(0) + kinds
    }
    private var dlShownOrder: List<Int> = emptyList()
    /** Up/down and LB/RB: a fresh press loops round at the ends; a held one stops there (the R153/R157 rule). */
    private fun dlFilterBy(step: Int) {
        val o = dlOrder(); val at = o.indexOf(dlFilter).coerceAtLeast(0)
        var to = at + step
        if (to !in o.indices) { if (stepRepeat) return; to = (to + o.size) % o.size }
        dlFilterTo(o[to])
    }
    private fun dlInFilters() = dlFilterViews.any { it.isFocused }

    /** R148 (Emre): the filters on the left are reached with the D-pad or stick, like Settings' sections: left goes to them,
     *  up and down pick one (shown at once), right or A goes back into the files. LB and RB still switch from anywhere. */
    private fun dlPaintFilters() {
        val all = dlShown()
        if (dlFilterViews.isEmpty()) dlFilters.forEachIndexed { i, name ->
            val v = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; tag = "dlf$i"
                setPadding((Design.Space.L * dp).toInt(), 0, (Design.Space.L * dp).toInt(), 0)
                isFocusable = true; isClickable = true; defaultFocusHighlightEnabled = false
                setOnClickListener { dlFilterTo(i) }
                setOnFocusChangeListener { _, _ -> dlPaintFilters() }
                addView(text(name, Design.Type.TITLE, Look.MUTED).apply { tag = "t" }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
                addView(text("", Design.Type.BODY, Look.MUTED).apply { tag = "n"; fontFeatureSettings = "tnum" })
            }
            dlFilterViews += v
        }
        val order = dlOrder()
        if (order != dlShownOrder) {                 // only the kinds you have, newest first (R159)
            dlShownOrder = order
            val keep = dlFilterViews.firstOrNull { it.isFocused }
            dlFilterCol.removeAllViews()
            // R220: 48 high like Settings' sections (was 40), 4 apart
            order.forEachIndexed { k, i -> dlFilterCol.addView(dlFilterViews[i], LinearLayout.LayoutParams(MATCH_PARENT, (Design.Size.CONTROL * dp).toInt()).apply { topMargin = ((if (k == 0) 0f else Design.Space.XS) * dp).toInt() }) }
            keep?.takeIf { it.parent != null }?.requestFocus()
        }
        dlFilterViews.forEachIndexed { i, v ->
            val n = if (i == 0) all.size else all.count { dlKind(it) == i }
            val on = i == dlFilter; val lit = on && v.isFocused
            // R220: the same chosen look as Settings' sections: the app's ring on the shared fill; the stripe 4 × 24, 4 in
            v.background = if (!on) null else if (lit) android.graphics.drawable.GradientDrawable().apply {
                setColor(Look.LIT); cornerRadius = Design.Corner.M * dp; setStroke((Look.RING * dp).toInt(), Look.PINE)
            } else android.graphics.drawable.LayerDrawable(arrayOf(
                android.graphics.drawable.GradientDrawable().apply { setColor(Look.SURFACE); cornerRadius = Design.Corner.M * dp },
                android.graphics.drawable.GradientDrawable().apply { setColor(Look.PINE); cornerRadius = Design.Corner.pill(SettingsPage.STRIPE_W) * dp })).apply {
                    setLayerSize(1, (SettingsPage.STRIPE_W * dp).toInt(), (Design.Size.ICON * dp).toInt()); setLayerGravity(1, Gravity.START or Gravity.CENTER_VERTICAL); setLayerInsetLeft(1, (Design.Space.XS * dp).toInt()) }
            // an empty filter steps back but stays readable (4.65 : 1 on the page)
            val c = if (on) Look.TEXT else if (n == 0) Look.FAINT else Look.MUTED
            (v.findViewWithTag<TextView>("t")).apply { setTextColor(c); typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, if (on) 600 else 400, false) }
            (v.findViewWithTag<TextView>("n")).apply { text = if (n == 0) "" else n.toString(); setTextColor(c) }
        }
    }

    /** A file host shown as the site people know: GitHub keeps release files on githubusercontent.com. */
    private fun dlSite(h: String) = shortSite(h).let { if (it == "githubusercontent.com") "github.com" else it }

    private fun dlSub(d: GeckoPage.Download): String {
        val site = if (d.site.isEmpty()) "a page" else dlSite(d.site)          // "codeload.github.com" reads as "github.com"
        return when {
            d.shot -> "Screenshot  ·  Pictures › Thimble  ·  ${GeckoPage.mb(d.done)}"
            d.failed -> "$site  ·  Didn’t finish"
            d.finished -> "$site  ·  ${GeckoPage.mb(d.done)}"
            else -> buildString {
                append(site); append("  ·  "); append(GeckoPage.mb(d.done))
                if (d.total > 0) append(" of ${GeckoPage.mb(d.total)}")
                GeckoPage.timeLeft(d)?.let { append("  ·  $it") } ?: append("  ·  starting")
                d.speed()?.let { append("  ·  ${GeckoPage.mb(it)}/s") }
            }
        }
    }
    private fun dlEnd(d: GeckoPage.Download) = if (dlRunning(d)) (if (d.total > 0) "${(d.done * 100 / d.total)} %" else "")
        else java.text.SimpleDateFormat("HH:mm", java.util.Locale.UK).format(java.util.Date(d.at))

    /** One download (R19, built like a History row): the kind of file · its name over one quiet line · the time, in its own column. */
    private fun dlEntry(d: GeckoPage.Download): View {
        val sub = text(dlSub(d), Design.Type.BODY, Look.MUTED).apply { isSingleLine = true; ellipsize = android.text.TextUtils.TruncateAt.END }
        val end = text(dlEnd(d), Design.Type.BODY, Look.MUTED).apply { gravity = Gravity.END; fontFeatureSettings = "tnum" }
        val bar = if (dlRunning(d)) DlBar(this).apply { part = if (d.total > 0) d.done.toFloat() / d.total else 0f } else null
        val check = CheckMark(this).apply { state = if (d in dlPicked) 1 else 0 }
        val slot = FrameLayout(this).apply { addView(check, FrameLayout.LayoutParams((Design.Size.ICON_S * dp).toInt(), (Design.Size.ICON_S * dp).toInt(), Gravity.CENTER_VERTICAL or Gravity.START)) }
        val row = LinearLayout(this).apply {
            isFocusable = true; isClickable = true; defaultFocusHighlightEnabled = false
            // R220: rows like History's: corner 12 inside the sheet's 16 (4 apart), 12 in at the sides, 8 above and below the 48 tile (64)
            background = Look.row(dp, ROW_CORNER); orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding((Design.Space.M * dp).toInt(), (Design.Space.S * dp).toInt(), (Design.Space.M * dp).toInt(), (Design.Space.S * dp).toInt()); minimumHeight = ((DL_TILE + 2 * Design.Space.S) * dp).toInt()
            setOnClickListener { if (dlSelecting) dlToggle(d) else dlOpen(d) }
            isActivated = d in dlPicked
            addView(slot, LinearLayout.LayoutParams(if (dlSelecting) (SLOT_W * dp).toInt() else 0, (Design.Size.ICON_S * dp).toInt()))
            // R158: a picture of the file where there can be one (Emre asked for thumbnails), the kind's glyph otherwise
            addView(DlTile(this@MainActivity, Glyph(this@MainActivity, dlGlyph(dlKind(d))).apply { color = if (d.failed) Look.MUTED else Look.TEXT }, d.shot).also { tile ->
                if (d.finished && !d.failed) {
                    fun look() { DlThumbs.get(this@MainActivity, d.uri, dlKind(d)) { if (tile.isAttachedToWindow) look() }?.let { tile.thumb = it } }
                    look()
                }
            }, LinearLayout.LayoutParams((DL_TILE * dp).toInt(), (DL_TILE * dp).toInt()))
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                addView(text(dlTitle(d), Design.Type.TITLE, if (d.failed) Look.MUTED else Look.TEXT, true).apply { isSingleLine = true; ellipsize = android.text.TextUtils.TruncateAt.MIDDLE })
                addView(sub, lp(MATCH_PARENT, WRAP_CONTENT, 0f, Design.Space.XS))
                bar?.let { addView(it, LinearLayout.LayoutParams(MATCH_PARENT, (Design.Space.XS * dp).toInt()).apply { topMargin = (Design.Space.S * dp).toInt() }) }
            }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = (Design.Space.M * dp).toInt() })
            addView(end, LinearLayout.LayoutParams((TIME_W * dp).toInt(), WRAP_CONTENT).apply { marginStart = (Design.Space.L * dp).toInt() })
        }
        dlItems.add(DlItem(row, d, sub, bar, end, check, slot))
        return row
    }

    /** Builds the list for the filter on show. Something in it is always chosen afterwards, ideally the same file ([keep]). */
    private fun fillDownloads(keep: GeckoPage.Download? = null) {
        val had = keep ?: dlItems.firstOrNull { it.view === dlPage.findFocus() }?.d
        val hadIndex = dlItems.indexOfFirst { it.view === dlPage.findFocus() }
        if (dlMenuUp()) return          // R148: the list waits while the menu is open (the menu belongs to a row on it)
        val inFilters = dlInFilters()
        if (dlPage.hasFocus() && !inFilters) park()
        dlPaintFilters()
        // R158: screenshots live in Pictures › Thimble, so the corner says where each kind is kept
        dlSavedNote.text = when { dlFilter == 7 -> "Saved in Pictures › Thimble"; dlShown().any { it.shot } && dlFilter == 0 -> "Files in Download  ·  screenshots in Pictures › Thimble"; else -> "Saved in the Download folder" }
        dlList.removeAllViews(); dlItems.clear(); dlFilledAt = SystemClock.uptimeMillis()
        val list = dlShown().filter { dlFilter == 0 || dlKind(it) == dlFilter }
        dlHeadCount.text = when { list.isEmpty() -> ""; list.size == 1 -> "1 file"; else -> "${list.size} files" }
        if (list.isEmpty()) {
            dlList.addView(text(if (dlShown().isEmpty()) "Files you download show up here." else "No ${dlFilters[dlFilter].lowercase()} yet.", Design.Type.BODY, Look.MUTED), lp(MATCH_PARENT, WRAP_CONTENT, LIST_IN, Design.Space.S))
            choose(dlFilterViews[dlFilter]); dlPaintFilters()          // nothing to choose on the right: the filter itself is chosen
            dlHints(); return
        }
        var first = true
        fun group(name: String, at: Long?, items: List<GeckoPage.Download>) {
            if (items.isEmpty()) return
            dlList.addView(if (at == null) text(name, Design.Type.BODY, Look.TEXT, true) else dayHead(name, at), lp(MATCH_PARENT, WRAP_CONTENT, LIST_IN, if (first) 0f else Design.Space.XL)); first = false
            val box = sheet(); dlList.addView(box, lp(MATCH_PARENT, WRAP_CONTENT, 0f, Design.Space.S))
            items.forEach { box.addView(dlEntry(it), lp(MATCH_PARENT, WRAP_CONTENT, 0f, if (box.childCount == 0) 0f else ROW_GAP)) }
        }
        group("Downloading now", null, list.filter { dlRunning(it) })
        list.filter { !dlRunning(it) }.sortedByDescending { it.at }.groupBy { dayName(it.at) }.forEach { (day, items) -> group(day, items[0].at, items) }
        if (inFilters) { choose(dlFilterViews[dlFilter]); dlPaintFilters(); dlHints(); return }
        val back = dlItems.firstOrNull { it.d === had }?.view ?: dlItems.getOrNull(hadIndex.coerceAtLeast(0).coerceAtMost(dlItems.size - 1))?.view
        back?.let { choose(it) }
        dlHints()
    }

    /** R224: the strip offers only what works here. With no files (none at all, or none in this filter) there is nothing to open,
     *  hold or share, so it says how to pick a filter and how to leave. */
    private fun dlHints() {
        if (!dlUp()) return
        hints.show(when {
            dlSelecting -> "dl-pick"
            dlItems.isEmpty() -> if (dlShown().isEmpty()) "downloads-empty" else "downloads-filters-empty"
            dlInFilters() -> "downloads-filters"
            else -> "downloads"
        })
    }

    /** Four times a second while the page is open: running downloads update their words and line in place, so nothing you're on moves. */
    private fun dlRefresh(now: Long) {
        if (now - dlFilledAt < 250L) return
        dlFilledAt = now
        val running = dlShown().filter { dlRunning(it) }
        val shownRunning = dlItems.filter { it.bar != null }.map { it.d }
        if (running.toSet() != shownRunning.toSet()) { fillDownloads(); return }        // one finished or a new one started: the list is built again
        dlItems.forEach { it.sub.text = dlSub(it.d); it.end.text = dlEnd(it.d); it.bar?.part = if (it.d.total > 0) it.d.done.toFloat() / it.d.total else 0f }
    }

    private fun openDownloads() {
        letGo(); keyDir = null; keyTap = null; heldDir = null
        dlFilter = 0; dlXAt = 0L; dlXHeld = false
        dlSelecting = false; dlPicked.clear(); dlBar.visibility = View.INVISIBLE; dlBar.alpha = 0f; dlSavedNote.alpha = 1f
        fillDownloads()
        page.view.isFocusable = false
        overlay.visibility = View.INVISIBLE
        dlPage.visibility = View.VISIBLE
        dlItems.firstOrNull()?.let { choose(it.view) }
        dlHints()
        dlScroll.scrollTo(0, 0)
    }

    /** R149 (Emre): an Undo belongs to the page it was made on. Leaving that page keeps what you did, and the note goes. */
    private fun endNotesOf(prefix: String) { if (notes.shown?.live != null) return; val k = notes.shown?.key ?: return; if (k.startsWith(prefix) && k != "dl-saved") { notes.answer(false, SystemClock.uptimeMillis()); showNote() } }

    private fun closeDownloads(toMenu: Boolean = false) {
        popClose(); endNotesOf("dl-")
        dlSelecting = false; dlPicked.clear()
        dlPage.visibility = View.GONE
        if (toMenu) { backToMenu("downloads"); return }
        overlay.visibility = View.VISIBLE
        hints.show("page")
        pageTakesFocus(); page.view.requestFocus()      // R154: nothing lit until you reach for it
    }

    private fun dlFilterTo(n0: Int) {
        val n = n0.coerceIn(0, dlFilters.size - 1)
        if (n == dlFilter) return
        dlFilter = n; fillDownloads(); dlScroll.scrollTo(0, 0); tick()
    }
    /** LB and RB: the next filter, from anywhere; in the files you stay in the files. */
    private fun dlFilterStep(step: Int) {
        val inFiles = !dlInFilters(); val before = dlFilter
        dlFilterBy(step)
        if (dlFilter != before && inFiles) dlItems.firstOrNull()?.let { choose(it.view) }
    }

    private fun dlMove(d: Dir) {
        if (dlInFilters()) {
            when { d.dy != 0 -> dlFilterBy(d.dy); d.dx > 0 && !stepRepeat -> dlItems.firstOrNull()?.let { choose(it.view, true); dlPaintFilters(); hints.show("downloads"); holdCrossed = true } }
            return
        }
        if (d.dx < 0) { if (stepRepeat) return; choose(dlFilterViews[dlFilter], true); dlPaintFilters(); hints.show("downloads-filters"); holdCrossed = true; return }
        if (d.dy == 0) return
        val i = dlItems.indexOfFirst { it.view === dlPage.findFocus() }
        dlItems.getOrNull(if (i < 0) 0 else i + d.dy)?.view?.let { choose(it, true); it.requestRectangleOnScreen(android.graphics.Rect(0, -(Design.Space.XL * dp).toInt(), it.width, it.height + (Design.Space.XL * dp).toInt())) }
    }

    private fun dlFocused() = dlItems.firstOrNull { it.view === dlPage.findFocus() }?.d

    /** Still in the Download folder? (It can be deleted or moved with another app.) */
    private fun dlThere(d: GeckoPage.Download): Boolean {
        val u = d.uri ?: return false
        return try { contentResolver.query(u, arrayOf(android.provider.MediaStore.MediaColumns._ID), null, null, null)?.use { it.count > 0 } ?: false } catch (_: Exception) { false }
    }

    /** A: open it with the app that handles it; an app (APK) goes to Android's installer. */
    private fun dlOpen(d: GeckoPage.Download?) {
        d ?: return
        if (dlRunning(d)) { showLabel("Still downloading", d.name); return }
        if (d.failed) { showLabel("Download didn’t finish", "Try again"); return }
        if (!dlThere(d)) { showLabel("File not found", d.name); return }
        openDownload(d)
    }

    /** X: share the file with another app. */
    private fun dlShare(d: GeckoPage.Download?) {
        d ?: return
        val u = d.uri
        if (!d.finished || u == null || !dlThere(d)) { showLabel(if (dlRunning(d)) "Still downloading" else "Nothing to share", d.name); return }
        try {
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(d.mime).putExtra(Intent.EXTRA_STREAM, u)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), d.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) { showLabel("No app can take this file", d.name) }
    }

    /** Hold X: the file goes from the list at once and from the Download folder when the note leaves; Select brings it back until then. */
    private fun dlDelete(d: GeckoPage.Download?) {
        d ?: return
        val g = page as? GeckoPage ?: return
        if (dlRunning(d)) { showLabel("Still downloading", d.name); return }
        val i = dlItems.indexOfFirst { it.d === d }
        val next = dlItems.getOrNull(i + 1)?.d ?: dlItems.getOrNull(i - 1)?.d
        dlHidden += d; fillDownloads(next)
        postNote(Note("dl-gone", "${SystemClock.uptimeMillis()}", "Deleted ${d.name}", if (d.site.isEmpty()) "From the Download folder" else shortSite(d.site), question = true, yes = "Undo", no = "Delete", oneTap = true, glyph = dlGlyph(dlKind(d))) { yes ->
            dlHidden -= d
            if (!yes) g.deleteDownload(d)
            if (dlUp()) fillDownloads(if (yes) d else null)
        })
    }

    // ---------------------------------------------------------------- R151: one pop-up menu for every hold A

    /** One line in a hold-A menu. [danger]: it closes or removes something; those sit last, under a thin line. */
    private class PopAct(val glyph: Int, val label: String, val danger: Boolean = false, val tone: Int? = null, val keep: Boolean = false, val heading: Boolean = false, var mark: Boolean = true, val off: Boolean = false, val turn: ((Int) -> Unit)? = null, val sub: String? = null, val meta: String? = null, val act: () -> Unit) { var icon: View? = null; var value: TextView? = null }
    private class Pop(val kind: String, val box: LinearLayout, val rows: List<View>, val owner: View?, val done: () -> Unit)
    private enum class PopAt { ABOVE, RIGHT_END, POINT, CENTRE }
    private var pop: Pop? = null
    /** The A that opened the menu is still down: letting it go must not pick anything. A fresh press clears it. */
    private var popHeldA = false
    private var popPressed: View? = null

    /** Where [v] is on the screen's main layer. */
    private fun rectIn(v: View): android.graphics.Rect {
        val a = IntArray(2); val b = IntArray(2); v.getLocationInWindow(a); stageHost.getLocationInWindow(b)
        return android.graphics.Rect(a[0] - b[0], a[1] - b[1], a[0] - b[0] + v.width, a[1] - b[1] + v.height)
    }

    /**
     * R151 hard rule: a hold-A menu, wherever it opens, works one way. While it is open it owns every button and every
     * direction (keys, the D-pad's stick-like signal, the left stick): nothing behind it moves or reacts. Up and down choose,
     * A does it (on release, and never the release of the A that opened it), B or Y close it and put you back on [owner].
     * Whatever was held when it opened is let go, so no press carries in or out. The thing it belongs to is marked
     * ([owner] lit), or, with nothing to mark (a link on a page), named in the menu's top line ([title]).
     */
    private fun popOpen(kind: String, owner: View?, title: String?, acts: List<PopAct>, at: android.graphics.Rect, how: PopAt, minTop: Int = 0, header: View? = null, minW: Int = 0, start: Int = 0, footer: View? = null, done: () -> Unit = {}) {
        if (acts.none { !it.heading && !it.off }) return
        // R273 (Emre: "some flickering between the pages in the short tour"): one card to the next crossfades in place
        val handoff = kind.startsWith("quick-") && pop?.kind?.let { it == "welcome" || it.startsWith("quick-") } == true
        popKeep = handoff
        // R313: a menu that opens as the answer to a press already heard (Choose a moment ago) doesn't pop as well: one press, one sound
        val answers = !holdOpening && SystemClock.uptimeMillis() - lastChooseHeardAt < POP_AFTER_CHOOSE_MS
        if (!handoff && !answers) snd(if (holdOpening) Sounds.Cue.HOLD else Sounds.Cue.POP); holdOpening = false
        popClose()
        popKeep = false
        val oldBox = popKept; popKept = null
        letGo(); keyDir = null; keyTap = null; heldDir = null
        menuADownAt = 0L; menuXAt = 0L; dlADownAt = 0L; dlXAt = 0L; histADownAt = 0L; histXAt = 0L
        selectHeld = false; selectCarried = true
        val rows = ArrayList<View>()
        val box = LinearLayout(this).apply {
            // R224: corner 16 with 4 inside it, so the rows' 12 nest (were 18 and 6); the quiet rim of every floating surface
            orientation = LinearLayout.VERTICAL; val pd = (POP_IN * dp).toInt(); setPadding(pd, pd, pd, pd)
            background = android.graphics.drawable.GradientDrawable().apply { setColor(Look.PANEL); cornerRadius = Design.Corner.L * dp; setStroke((Design.Size.EDGE * dp).toInt(), Design.Veil.RIM) }
            elevation = POP_Z * dp; isClickable = true
        }
        if (header != null) box.addView(header, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = (POP_IN * dp).toInt() })
        else if (title != null) box.addView(text(title, Design.Type.CAPTION, Look.MUTED).apply {
            ellipsize = android.text.TextUtils.TruncateAt.MIDDLE; gravity = Gravity.CENTER_VERTICAL
            setPadding((Design.Space.M * dp).toInt(), 0, (Design.Space.M * dp).toInt(), 0) }, LinearLayout.LayoutParams(MATCH_PARENT, (Design.Size.TILE * dp).toInt()))
        var lined = false
        // R244: the lines sit in their own column, so a long list (a drop-down with sixty years in it) can scroll inside the menu
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        acts.forEach { a ->
            if (a.heading) { list.addView(text(a.label, Design.Type.CAPTION, Look.MUTED).apply { gravity = Gravity.CENTER_VERTICAL; setPadding((Design.Space.M * dp).toInt(), 0, (Design.Space.M * dp).toInt(), 0) },
                LinearLayout.LayoutParams(MATCH_PARENT, (Design.Size.TILE * dp).toInt())); return@forEach }
            // a choice the page has switched off: in its place in the list, in the words' column, quiet, and never chosen
            if (a.off) { list.addView(text(a.label, Design.Type.TITLE, Look.FAINT).apply { gravity = Gravity.CENTER_VERTICAL
                setPadding(((Design.Space.M + Design.Size.ICON_S + Design.Space.M) * dp).toInt(), 0, (Design.Space.L * dp).toInt(), 0) }, LinearLayout.LayoutParams(MATCH_PARENT, (Design.Size.CONTROL * dp).toInt())); return@forEach }
            if (a.danger && !lined && rows.isNotEmpty()) {
                lined = true
                list.addView(View(this).apply { setBackgroundColor(Design.Veil.LIFT) }, LinearLayout.LayoutParams(MATCH_PARENT, (Design.Size.HAIRLINE * dp).toInt().coerceAtLeast(1)).apply {
                    val m = (Design.Space.M * dp).toInt(); marginStart = m; marginEnd = m; topMargin = (Design.Space.XS * dp).toInt(); bottomMargin = (Design.Space.XS * dp).toInt() })
            }
            val r = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                background = Look.row(dp, Design.Corner.inner(Design.Corner.L, POP_IN)); isFocusable = true; isClickable = true; defaultFocusHighlightEnabled = false
                setPadding((Design.Space.M * dp).toInt(), 0, (Design.Space.L * dp).toInt(), 0)
                setOnClickListener { if (a.keep) a.act() else { popClose(back = true); a.act() } }
                addView(Glyph(this@MainActivity, a.glyph).apply { color = a.tone ?: Look.TEXT; alpha = if (a.mark) 1f else 0f; a.icon = this }, LinearLayout.LayoutParams((Design.Size.ICON_S * dp).toInt(), (Design.Size.ICON_S * dp).toInt()))
                // R272: a line with a second line under it (the welcome card's two ways to start), and a quiet note on the right
                if (a.sub != null) {
                    setPadding((Design.Space.M * dp).toInt(), (Design.Space.M * dp).toInt(), (Design.Space.L * dp).toInt(), (Design.Space.M * dp).toInt())
                    addView(LinearLayout(this@MainActivity).apply { orientation = LinearLayout.VERTICAL
                        addView(text(a.label, Design.Type.TITLE, a.tone ?: Look.TEXT, true)); addView(text(a.sub, Design.Type.BODY, Look.MUTED), lp(WRAP_CONTENT, WRAP_CONTENT, 0f, Design.Space.XS)) },
                        LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = (Design.Space.M * dp).toInt() })
                    a.meta?.let { addView(text(it, Design.Type.BODY, Look.PINE_TEXT, true), lp(WRAP_CONTENT, WRAP_CONTENT, Design.Space.M)) }
                } else if (a.meta != null) {
                    // R309: a one-line row with a quiet count on the right ("2 tabs")
                    addView(text(a.label, Design.Type.TITLE, a.tone ?: Look.TEXT), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = (Design.Space.M * dp).toInt() })
                    addView(text(a.meta, Design.Type.BODY, Look.MUTED), lp(WRAP_CONTENT, WRAP_CONTENT, Design.Space.L))
                } else addView(text(a.label, Design.Type.TITLE, a.tone ?: Look.TEXT), lp(WRAP_CONTENT, WRAP_CONTENT, Design.Space.M))
                // R244: a line with a value you turn (a day, a month): the value on the right between two arrows. LEFT and RIGHT
                // turn it; the arrows are there to be tapped, too.
                a.turn?.let { turn ->
                    setPadding((Design.Space.M * dp).toInt(), 0, 0, 0)
                    addView(View(this@MainActivity), LinearLayout.LayoutParams(0, 0, 1f))
                    fun arrow(by: Int) = FrameLayout(this@MainActivity).apply { isClickable = true; setOnClickListener { turn(by) }
                        addView(Glyph(this@MainActivity, Glyph.CHEVRON).apply { color = Look.MUTED; rotation = if (by < 0) 180f else 0f }, FrameLayout.LayoutParams((Design.Size.ICON_S * dp).toInt(), (Design.Size.ICON_S * dp).toInt(), Gravity.CENTER)) }
                    addView(arrow(-1), LinearLayout.LayoutParams((Design.Size.CONTROL * dp).toInt(), MATCH_PARENT))
                    addView(text("", Design.Type.TITLE, Look.TEXT).apply { gravity = Gravity.CENTER; a.value = this }, LinearLayout.LayoutParams((TURN_W * dp).toInt(), WRAP_CONTENT))
                    addView(arrow(1), LinearLayout.LayoutParams((Design.Size.CONTROL * dp).toInt(), MATCH_PARENT))
                }
                tag = a
            }
            rows += r
            list.addView(r, LinearLayout.LayoutParams(MATCH_PARENT, if (a.sub != null) WRAP_CONTENT else (Design.Size.CONTROL * dp).toInt()).apply { topMargin = if (rows.size == 1) 0 else (if (a.sub != null) Design.Space.S * dp else ROW_GAP * dp).toInt() })
        }
        box.addView(list, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        if (footer != null) box.addView(footer, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = (Design.Space.L * dp).toInt() })
        // as wide as its longest line needs (icon, gap, words, room), 240 to 320 dp: never cramped, never a wide empty slab
        val tp = android.graphics.Paint().apply { textSize = Design.Type.TITLE * resources.displayMetrics.scaledDensity }
        // the frame's 4s, the row's 12 and 16, the icon and its 12 gap, and 12 to spare
        val w = (acts.maxOf { tp.measureText(it.label) } + (2 * POP_IN + Design.Space.M + Design.Size.ICON_S + Design.Space.M + Design.Space.L + Design.Space.M) * dp)
            // R244: a page's own list may need more room for its words (up to 520), and no menu is ever wider than the window
            .coerceIn(max(POP_MIN_W * dp, minW.toFloat()), max((if (kind == "site") SITE_POP_MAX else POP_MAX_W) * dp, minW.toFloat()))
            .coerceAtMost((stageHost.width.takeIf { it > 0 } ?: Screen.w(this)) - 2 * Design.Space.L * dp).toInt()
        box.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED)
        val m = (Design.Space.L * dp).toInt(); val gap = (Design.Space.S * dp).toInt()
        val W = stageHost.width; val H = stageHost.height
        // taller than the screen has room for: the lines scroll inside the menu, and the menu keeps its 16 all round
        val room = H - 2 * m - hints.height
        val scrolls = box.measuredHeight > room && rows.size > 4
        if (scrolls) { box.removeView(list)
            box.addView(GlideV(this).apply { isVerticalScrollBarEnabled = false; overScrollMode = View.OVER_SCROLL_NEVER; lead = (Design.Size.CONTROL * dp).toInt()
                isVerticalFadingEdgeEnabled = true; setFadingEdgeLength((Design.Space.XL * dp).toInt()); addView(list) }, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f)) }
        val h = if (scrolls) room else box.measuredHeight
        var left: Int; var top: Int
        when (how) {
            PopAt.ABOVE -> { left = at.left; top = at.top - h - gap; if (top < m) top = at.bottom + gap }
            PopAt.RIGHT_END -> { left = at.right - w - (Design.Space.M * dp).toInt(); top = at.top }
            PopAt.POINT -> { left = at.centerX() + (Design.Space.XL * dp).toInt(); if (left + w > W - m) left = at.centerX() - w - (Design.Space.XL * dp).toInt(); top = at.centerY() - (Design.Space.XXL * dp).toInt() }
            PopAt.CENTRE -> { left = (W - w) / 2; top = (H - hints.height - h) / 2 }
        }
        // R224: a menu taller than the room between its 16s (the link menu with its check and seven lines) is centred in the
        // room instead, so its last line is never cut off by the button strip (it was in lab 331)
        val mv = if (h > H - 2 * m) ((H - h) / 2).coerceAtLeast(0) else m
        if (h > H) Log.w(TAG, "menu $kind is taller than the screen: $h > $H")
        left = left.coerceIn(m, max(m, W - w - m)); top = top.coerceAtMost(H - h - mv).coerceAtLeast(if (mv < m) mv else max(m, minTop))
        stageHost.addView(box, FrameLayout.LayoutParams(w, if (scrolls) h else WRAP_CONTENT).apply { leftMargin = left; topMargin = top })
        // R330 (measured on the Odin: both cards half see-through mid-fade, so the page showed through them): the new card is
        // there whole from the first frame, and the old one fades away on top of it. The page never shows between two cards
        if (oldBox != null) { oldBox.isEnabled = false; box.alpha = 1f; oldBox.bringToFront()
            oldBox.animate().alpha(0f).setDuration(Design.Motion.FAST).setInterpolator(Design.Motion.LEAVE).withEndAction { stageHost.removeView(oldBox) }.start() }
        else if (!calm) { box.alpha = 0f; box.translationY = Design.Space.S * dp; box.animate().alpha(1f).translationY(0f).setDuration(Design.Motion.FAST).setInterpolator(Design.Motion.ARRIVE).start() }
        pop = Pop(kind, box, rows, owner, done)
        Log.i(TAG, "menu open: $kind, ${acts.size} lines")
        popHeldA = true
        owner?.isActivated = true
        choose(rows[start.coerceIn(0, rows.size - 1)]); hints.show("pop"); tick()
    }

    /** [back]: the choice goes back to the thing the menu belonged to (B, or after picking a line). */
    /** R273: a card handing over to the next keeps its box a moment, to crossfade. */
    private var popKeep = false
    private var popKept: View? = null
    private fun popClose(back: Boolean = false) {
        val p = pop ?: return
        pop = null; popHeldA = false; popPressed?.isPressed = false; popPressed = null
        keyDir = null; keyTap = null; heldDir = null; menuADownAt = 0L; dlADownAt = 0L; histADownAt = 0L
        if (tabMoving < 0) p.owner?.isActivated = false
        if (p.box.hasFocus()) park()
        if (popKeep) popKept = p.box else stageHost.removeView(p.box)
        if (back) p.owner?.takeIf { it.isAttachedToWindow && it.isFocusable && it.isShown }?.let { choose(it) }
        p.done()
    }

    private fun popMove(d: Dir) {
        val p = pop ?: return
        if (d.dy == 0) { (p.rows.firstOrNull { it.isFocused }?.tag as? PopAct)?.turn?.let { it(d.dx); tick() }; return }
        val i = p.rows.indexOfFirst { it.isFocused }; val n = p.rows.size
        // R153: the ends loop round (a fresh press only)
        val j = if (i < 0) 0 else (i + d.dy).let { if (it in 0 until n) it else if (stepRepeat) it.coerceIn(0, n - 1) else (it + n) % n }
        p.rows.getOrNull(j)?.let { choose(it, true) }
    }

    /** Every button while a menu is open. */
    private fun popKey(code: Int, down: Boolean) {
        when (code) {
            KeyEvent.KEYCODE_DPAD_UP -> menuKey(Dir.UP, down, ::popMove)
            KeyEvent.KEYCODE_DPAD_DOWN -> menuKey(Dir.DOWN, down, ::popMove)
            KeyEvent.KEYCODE_DPAD_LEFT -> menuKey(Dir.LEFT, down, ::popMove)
            KeyEvent.KEYCODE_DPAD_RIGHT -> menuKey(Dir.RIGHT, down, ::popMove)
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER ->
                if (down) { popHeldA = false; popPressed = pop?.rows?.firstOrNull { it.isFocused }?.also { it.isPressed = true } }
                else { val v = popPressed; popPressed = null; v?.isPressed = false; if (popHeldA) popHeldA = false else v?.performClick() }
            KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_BUTTON_Y -> if (down) popClose(back = true)
            // a value you turn takes a bigger step on the shoulders (a week of days, ten years, ten minutes)
            KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1 -> if (down) (pop?.rows?.firstOrNull { it.isFocused }?.tag as? PopAct)?.turn?.let { it(if (code == KeyEvent.KEYCODE_BUTTON_L1) -2 else 2); tick() }
        }
    }

    private fun copyText(t: String, said: String) {
        getSystemService(android.content.ClipboardManager::class.java)?.setPrimaryClip(android.content.ClipData.newPlainText("link", Addr.clean(t)))
        if (shelf.visibility == View.VISIBLE) note(said) else pill.showText(said)
    }
    private fun shareText(t: String) {
        try { startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, Addr.clean(t)), "Share")) }
        catch (_: Exception) { pill.showText("Nothing to share with  ·  No app on this device takes links") }
    }
    private fun clipHasText() = try { getSystemService(android.content.ClipboardManager::class.java)?.primaryClipDescription?.let { it.hasMimeType("text/*") } == true } catch (_: Exception) { false }
    /** What's on the clipboard, if it's text worth going to (one line, not too long). */
    private fun clipText(): String? = try {
        getSystemService(android.content.ClipboardManager::class.java)?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString()?.trim()
            ?.takeIf { it.isNotEmpty() && it.length < 2000 && !it.contains('\n') }
    } catch (_: Exception) { null }

    // ---------------------------------------------------------------- R148: hold A on a download (R151: the shared menu)

    private var dlADownAt = 0L; private var dlAHeld = false
    private fun dlMenuUp() = pop?.kind == "dl"

    private fun dlMenuOpen(d: GeckoPage.Download?) {
        d ?: return
        val row = dlItems.firstOrNull { it.d === d }?.view ?: return
        val app = dlKind(d) == 1
        val acts = ArrayList<PopAct>()
        if (!dlRunning(d) && !d.failed) acts += PopAct(dlGlyph(dlKind(d)), if (app) "Install" else "Open") { dlOpen(d) }
        if (d.finished) acts += PopAct(Glyph.SHARE, "Share") { dlShare(d) }
        if (d.from.isNotEmpty()) acts += PopAct(Glyph.GLOBE, "Go to the page") { closeDownloads(); page.load(d.from) }
        if (!dlRunning(d)) acts += PopAct(Glyph.PICK, "Select several") { dlSelect(true); dlToggle(d) }
        if (!dlRunning(d)) {
            acts += PopAct(Glyph.LISTX, "Remove from list", danger = true) { dlForget(d) }
            acts += PopAct(Glyph.TRASH, "Delete file", danger = true) { dlDelete(d) }
        }
        // at the right end of the file, from its top down: the name and icon stay in sight, never over the page's title line
        val listTop = rectIn(dlScroll).top
        popOpen("dl", row, null, acts, rectIn(row), PopAt.RIGHT_END, minTop = listTop) { if (dlUp()) dlHints() }
    }

    /** R152: picking starts or ends. The bar takes the "Saved in" line's place; ticks appear in front of every file. */
    private fun dlSelect(on: Boolean) {
        if (!on) dlPicked.clear()
        dlSelecting = on
        dlBar.animate().cancel(); dlSavedNote.animate().cancel()
        if (on) { dlBar.visibility = View.VISIBLE; dlBar.animate().alpha(1f).setDuration(Design.Motion.FAST).start(); dlSavedNote.animate().alpha(0f).setDuration(Design.Motion.FAST).start() }
        else { dlSavedNote.animate().alpha(1f).setDuration(Design.Motion.FAST).start(); dlBar.animate().alpha(0f).setDuration(Design.Motion.FAST).withEndAction { if (!dlSelecting) dlBar.visibility = View.INVISIBLE }.start() }
        dlItems.forEach { it.slot?.layoutParams?.width = if (on) (SLOT_W * dp).toInt() else 0; it.slot?.requestLayout() }
        dlRefreshPicks(); hints.show(if (on) "dl-pick" else "downloads")
    }
    private fun dlToggle(d: GeckoPage.Download?) {
        d ?: return
        if (dlRunning(d)) { showLabel("Still downloading", d.name); return }
        if (d in dlPicked) { dlPicked -= d; snd(Sounds.Cue.UNPICK) } else { dlPicked += d; snd(Sounds.Cue.PICK) }
        tick()
        if (dlPicked.isEmpty()) dlSelect(false) else dlRefreshPicks()
    }
    /** What's ticked, in place, and the bar's buttons fitted to it: Share only when every ticked file can be shared. */
    private fun dlRefreshPicks() {
        dlPicked.retainAll(dlShown().toSet())
        dlItems.forEach { val on = it.d in dlPicked; it.check?.state = if (on) 1 else 0; it.view.isActivated = on }
        val n = dlPicked.size
        dlPickCount.text = if (n == 1) "1 file selected" else "$n files selected"
        val keys = ArrayList<Triple<String, String, () -> Unit>>()
        if (n > 0 && dlPicked.all { it.finished && it.uri != null }) keys += Triple("{X}", "Share") { dlSharePicked() }
        if (n > 0) keys += Triple("{hold X}", "Delete") { dlDeletePicked() }
        keys += Triple("{B}", "Done") { dlSelect(false) }
        val fresh = pickBar(dlPickCount.also { (it.parent as? android.view.ViewGroup)?.removeView(it) }, keys)
        dlBar.removeAllViews(); while (fresh.childCount > 0) { val c = fresh.getChildAt(0); fresh.removeViewAt(0); dlBar.addView(c) }
    }
    private fun dlSharePicked() {
        val files = dlPicked.filter { it.finished && it.uri != null && dlThere(it) }
        if (files.isEmpty()) { showLabel("Nothing to share", "They were moved or deleted"); return }
        if (files.size == 1) { dlShare(files[0]); return }
        val mimes = files.map { it.mime }.distinct()
        val type = if (mimes.size == 1) mimes[0] else mimes.map { it.substringBefore('/') }.distinct().singleOrNull()?.let { "$it/*" } ?: "*/*"
        try {
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND_MULTIPLE).setType(type).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(files.map { it.uri!! }))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share ${files.size} files").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) { showLabel("No app can take these files", "") }
    }
    /** Hold X while picking: every ticked file goes; one press of Select brings them all back while the note is up. */
    private fun dlDeletePicked() {
        val g = page as? GeckoPage ?: return
        val gone = dlPicked.filter { !dlRunning(it) }; if (gone.isEmpty()) return
        dlHidden += gone; dlSelect(false); fillDownloads()
        postNote(Note("dl-gone", "${SystemClock.uptimeMillis()}", if (gone.size == 1) "Deleted ${gone[0].name}" else "Deleted ${gone.size} files", "From the Download folder", question = true, yes = "Undo", no = "Delete", oneTap = true, glyph = Glyph.TRASH) { yes ->
            dlHidden -= gone.toSet()
            if (!yes) gone.forEach { g.deleteDownload(it) }
            if (dlUp()) fillDownloads(if (yes) gone[0] else null)
        })
    }
    /** Remove the ticked files from the list (they stay in the Download folder). Select puts them back. */
    private fun dlForgetPicked() {
        val g = page as? GeckoPage ?: return
        val gone = dlPicked.filter { !dlRunning(it) }.map { it to g.downloads.indexOf(it) }; if (gone.isEmpty()) return
        gone.forEach { g.forgetDownload(it.first) }; dlSelect(false); fillDownloads()
        postNote(Note("dl-off", "${SystemClock.uptimeMillis()}", if (gone.size == 1) "Removed 1 file from the list" else "Removed ${gone.size} files from the list", "The files stay", question = true, yes = "Undo", no = "Keep removed", oneTap = true, glyph = Glyph.LISTX) { yes ->
            if (yes) { gone.sortedBy { it.second }.forEach { (d, i) -> g.rememberDownload(d, i) }; if (dlUp()) fillDownloads(gone[0].first) } })
    }
    /** Hold A while picking: everything that fits the ticked files, in one menu. */
    private fun dlPickMenu() {
        val row = dlItems.firstOrNull { it.view === dlPage.findFocus() }?.view ?: return
        val n = dlPicked.size; val all = dlItems.map { it.d }.filter { !dlRunning(it) }
        val acts = ArrayList<PopAct>()
        if (n > 0 && dlPicked.all { it.finished && it.uri != null }) acts += PopAct(Glyph.SHARE, if (n == 1) "Share 1 file" else "Share $n files") { dlSharePicked() }
        if (all.any { it !in dlPicked }) acts += PopAct(Glyph.PICK, "Select all (${all.size})") { dlPicked += all; dlRefreshPicks() }
        acts += PopAct(Glyph.CHECK, "Done selecting") { dlSelect(false) }
        if (n > 0) acts += PopAct(Glyph.LISTX, if (n == 1) "Remove 1 from list" else "Remove $n from list", danger = true) { dlForgetPicked() }
        if (n > 0) acts += PopAct(Glyph.TRASH, if (n == 1) "Delete 1 file" else "Delete $n files", danger = true) { dlDeletePicked() }
        popOpen("dl", row, null, acts, rectIn(row), PopAt.RIGHT_END, minTop = rectIn(dlScroll).top) { if (dlUp()) dlHints() }
    }

    /** Remove from list: the file stays in the Download folder. Select puts it back on the list, in its place. */
    private fun dlForget(d: GeckoPage.Download) {
        val g = page as? GeckoPage ?: return
        val idx = g.downloads.indexOf(d)
        val i = dlItems.indexOfFirst { it.d === d }
        val next = dlItems.getOrNull(i + 1)?.d ?: dlItems.getOrNull(i - 1)?.d
        g.forgetDownload(d); fillDownloads(next)
        postNote(Note("dl-off", "${SystemClock.uptimeMillis()}", "Removed from the list", d.name, question = true, yes = "Undo", no = "Keep removed", oneTap = true, glyph = dlGlyph(dlKind(d))) { yes ->
            if (yes) { g.rememberDownload(d, idx); if (dlUp()) fillDownloads(d) }
        })
    }

    // ---------------------------------------------------------------- R150: hold A on a tab card (the menu), and moving tabs

    private var menuADownAt = 0L; private var menuAHeld = false
    /** The tab being carried along the row (-1: none), and where it started, for B (put it back). */
    private var tabMoving = -1; private var tabMoveFrom = -1
    private fun tabMenuUp() = pop?.kind == "tab"

    private fun tabMenuOpen(i: Int) {
        val g = page as? GeckoPage ?: return
        val card = shelf.findViewWithTag<View>("tab$i") ?: return
        val many = g.inSec(g.secOf(i)).size > 1
        val u = g.tabUrl(i)?.takeIf { !isStart(it) }
        val acts = ArrayList<PopAct>()
        // R320 (Emre: "order them based on hierarchy and group similar things … people don't need to scroll"): where the tab goes
        // (a group, its place, kept), then copies of it (its address, a second tab), then several at once; under the line, closing.
        // No Share here: the menu's top row has it, one press away. Eight lines at most, so the list fits the Odin's screen.
        // R236 (R235: your own groups): one row only; the next step lists the groups
        if (!g.tabPrivate(i)) acts += PopAct(GroupIcons.kind("folder-input"), "Put in a group") { moveMenuOpen(i) }
        if (many) acts += PopAct(Glyph.MOVE, "Move") { tabMoveStart(i) }
        // R234 (R233-D3): a kept tab never sleeps or goes to Resting
        if (!g.tabPrivate(i)) acts += PopAct(Glyph.PIN, if (g.tabKept(i)) "Stop keeping it" else "Keep this tab") { val on = !g.tabKept(i); g.setKept(i, on); fillShelf(0L); choose(shelf.findViewWithTag("tab$i") ?: homeSpot())
            postNote(Note("keeptab", "${SystemClock.uptimeMillis()}", if (on) "Kept" else "Not kept", if (on) "Never goes to Resting" else "Can go to Resting", glyph = Glyph.PIN)) }
        // R320: a tab's address is called an address everywhere (the address's own menu says "Copy address")
        if (u != null) acts += PopAct(Glyph.LINK, "Copy address") { copyText(u, "Address copied") }
        acts += PopAct(Glyph.COPY, "Duplicate") { g.duplicateTab(i); fillShelf(0L); choose(shelf.findViewWithTag("tab${i + 1}") ?: homeSpot()) }
        if (many) acts += PopAct(Glyph.CHECK, "Select several") { tabPickStart(i) }
        acts += PopAct(Glyph.CLOSE, "Close tab", danger = true) { closeTabAt(i); fillShelf(0L); choose(homeSpot()) }
        if (many) acts += PopAct(Glyph.CLOSE, "Close the other tabs", danger = true) {
            val b = g.closeOthers(i); fillShelf(0L); choose(homeSpot()); closedNote(g, b)
        }
        // above the card, from its left edge: the card and its name stay in sight
        popOpen("tab", card, null, acts, rectIn(card), PopAt.ABOVE) { if (shelf.visibility == View.VISIBLE && tabMoving < 0) hints.show("menu") }
    }

    /** R152: one press of Select puts every closed tab back, each in its place (private tabs are never kept). */
    private fun closedNote(g: GeckoPage, b: List<GeckoPage.Closed>) {
        if (b.isEmpty()) return
        postNote(Note("closed", "${SystemClock.uptimeMillis()}", if (b.size == 1) "Closed 1 tab" else "Closed ${b.size} tabs", "Also in History", question = true, yes = "Undo", no = "Keep closed", oneTap = true, glyph = Glyph.CLOSE, hosts = b.asReversed().map { hostOf(it.url) }) { yes ->
            if (yes) { g.putBack(b); if (shelf.visibility == View.VISIBLE) { fillShelf(0L); choose(homeSpot()) }; pill.showTabs(tabList(g), secAt(g)) } })
    }

    // ---------------------------------------------------------------- R154: Select several tabs (like History and Downloads)
    private var tabPicking = false
    private val tabPicked = LinkedHashSet<Int>()
    private fun tabPickStart(i: Int) {
        tabPicking = true; tabPicked.clear(); tabPicked.add(i); snd(Sounds.Cue.PICK)
        fillShelf(0L); shelf.findViewWithTag<View>("tab$i")?.let { choose(it) }; hints.show("tab-pick")
    }
    private fun tabPickEnd(rebuild: Boolean = true) {
        if (!tabPicking) return
        tabPicking = false; tabPicked.clear()
        if (rebuild && shelf.visibility == View.VISIBLE) { val f = shelf.findFocus()?.tag; fillShelf(0L); (f as? String)?.let { shelf.findViewWithTag<View>(it) }?.let { choose(it) } ?: choose(homeSpot()); hints.show("menu") }
    }
    private fun tabToggle(i: Int) {
        if (!tabPicked.remove(i)) { tabPicked.add(i); snd(Sounds.Cue.PICK) } else snd(Sounds.Cue.UNPICK)
        tick()
        shelf.findViewWithTag<View>("tab$i")?.findViewWithTag<CheckMark>("tick")?.state = if (i in tabPicked) 1 else 0
        tabPickWords()
    }
    private fun tabPickWords() {
        val n = tabPicked.size
        shelf.findViewWithTag<TextView>("pickCount")?.text = when (n) { 0 -> inline.spanned("Pick tabs with {A}"); 1 -> "1 tab selected"; else -> "$n tabs selected" }
    }
    private fun tabClosePicked() {
        val g = page as? GeckoPage ?: return
        if (tabPicked.isEmpty()) { tick(); snd(Sounds.Cue.EDGE); return }
        val pick = tabPicked.toList(); val section = g.inSec(menuSec()); snd(Sounds.Cue.CLOSE_TAB)
        val b = if (pick.containsAll(section) && menuSec() == "") g.closeSection(false, startUrl()) else g.closeMany(pick)
        tabPickEnd(rebuild = false); fillShelf(0L); choose(homeSpot()); hints.show("menu")
        pill.showTabs(tabList(g), secAt(g))
        closedNote(g, b)
    }
    private fun tabPickMenu(i: Int) {
        val g = page as? GeckoPage ?: return
        val card = shelf.findViewWithTag<View>("tab$i") ?: return
        val n = tabPicked.size; val all = g.inSec(menuSec())
        val acts = ArrayList<PopAct>()
        if (tabPicked.size < all.size) acts += PopAct(Glyph.CHECK, "Select all") { tabPicked.clear(); tabPicked.addAll(all); fillShelf(0L); shelf.findViewWithTag<View>("tab$i")?.let { choose(it) } }
        acts += PopAct(Glyph.LISTX, "Done selecting") { tabPickEnd() }
        if (n > 0) acts += PopAct(Glyph.CLOSE, if (n == 1) "Close 1 tab" else "Close $n tabs", danger = true) { tabClosePicked() }
        popOpen("tab", card, null, acts, rectIn(card), PopAt.ABOVE) { if (shelf.visibility == View.VISIBLE && tabPicking) hints.show("tab-pick") }
    }

    /**
     * R151: A held on a link or a picture on a page. The press that was going to the page is called off first (it must
     * never turn into a tap when A is let go), then the menu opens beside the spot, with the link named on its top line.
     */
    private fun linkMenuOpen(link: String?, image: String?, words: String?, expanded: Boolean = false, via: String? = null, at: Pair<Float, Float>? = null, media: Media? = null) {
        val g = page as? GeckoPage ?: return
        val l = link?.takeIf { it.startsWith("http") }; val im = (media?.takeIf { it.kind == "pic" }?.src ?: image)?.takeIf { it.startsWith("http") }
        // R247 (R246-S1 to S3): a picture or a video with no link around it has its own menu: what you'd get on top, Save first
        if (l == null && !expanded) (media ?: im?.let { Media.pic(it) })?.let { mediaMenuOpen(g, it, at); return }
        if (l == null && im == null) return
        if (shelf.visibility == View.VISIBLE || hist.visibility == View.VISIBLE || dlUp() || settings.visibility == View.VISIBLE || pop != null) return
        val x = at?.first ?: aX; val y = at?.second ?: aY
        if (aDown) { aDown = false; touch(MotionEvent.ACTION_CANCEL); overlay.held = false; overlay.invalidate() }
        // R160-F: what the link is, checked on the device before it is opened (LinkCheck); it decides how much the menu says
        val chk = l?.let { LinkCheck.check(it, words, page.url?.let { u -> Uri.parse(u).host }) }
        val lvl = chk?.level ?: LinkCheck.Level.CLEAR
        val acts = ArrayList<PopAct>()
        // R161: the site's report, not the link's: VirusTotal only has a page for links someone sent it before, so a new
        // scam link showed "does not exist"; every site name has a report (scanners, age, "newly registered")
        val vt = PopAct(Glyph.SHIELD, "Look it up on VirusTotal") { l?.let { u -> val st = LinkCheck.site(Uri.parse(u).host?.removePrefix("www.") ?: "")
            if (st.isNotEmpty() && g.newTab("https://www.virustotal.com/gui/domain/" + st)) showTabs() } }
        val more = PopAct(Glyph.INFO, "More about this link") { linkMenuOpen(link, image, words, expanded = true, via = via, at = x to y) }
        if (l != null && lvl == LinkCheck.Level.DANGER) {
            // danger: staying safe is the first, lit choice; opening it is still possible, last and in red
            acts += PopAct(Glyph.BACK, "Don’t open it") { }
            acts += vt
            acts += PopAct(Glyph.LINK, "Copy link") { copyText(l, "Link copied") }
            if (!expanded) acts += more
            acts += PopAct(Glyph.NEWTAB, "Open anyway", danger = true, tone = Look.DANGER) { if (g.newTab(l)) showTabs() }
        } else if (l != null) {
            // a short link: seeing where it really goes comes first (asks the short-link site, nothing else)
            if (chk?.shortener == true && via == null) acts += PopAct(Glyph.EYE, "See where it goes") { linkResolve(l, words, x to y) }
            if (chk?.download != null) acts += PopAct(Glyph.DOWN, if (chk.download.contains("Android")) "Download the app" else "Download it") { downloadNow(g, l) }
            acts += PopAct(Glyph.NEWTAB, "Open in a new tab") { openTab(l) }
            acts += PopAct(Glyph.BEHIND, "Open in the background") { if (g.findOpen(l) >= 0) alreadyNote(g.findOpen(l), l) else { g.openInBackground(l, words?.take(120) ?: ""); pill.showTabs(tabList(g), secAt(g)) } }
            acts += PopAct(Glyph.LINK, "Copy link") { copyText(l, "Link copied") }
            if (!expanded) { acts += PopAct(Glyph.SHARE, "Share link") { shareText(l) }; if (chk?.download == null) acts += PopAct(Glyph.DOWN, "Download link") { downloadNow(g, l) }; acts += more }
            else acts += vt
        }
        if (im != null && !expanded) {
            if (l == null) acts += PopAct(Glyph.NEWTAB, "Open picture in a new tab") { if (g.newTab(im)) showTabs() }
            acts += PopAct(Glyph.IMAGE, "Save picture") { downloadNow(g, im) }
            if (l == null) acts += PopAct(Glyph.LINK, "Copy picture link") { copyText(im, "Link copied") }
        }
        // R247: a video file inside a link (rare) can be saved from here too
        if (media?.kind == "vid" && l != null && !expanded) acts += PopAct(Glyph.FILM, "Save video") { downloadNow(g, media.src) }
        // a page you visited, on the start page: it can leave the list
        if (l != null && !expanded && lvl != LinkCheck.Level.DANGER && isStart(page.url) && recent().any { it.first == l }) acts += PopAct(Glyph.LISTX, "Remove from start page", danger = true) { forgetRecent(l) }
        val name = (l ?: im)!!.let { u -> try { android.net.Uri.parse(u).let { (it.host?.removePrefix("www.") ?: "") + (it.path?.takeIf { p -> p.length > 1 } ?: "") } } catch (_: Exception) { u } }
        // the frame's 4s, the card's 12s, the dot and its 8, and 4 to spare
        val oneLine = chk?.let { android.graphics.Paint().apply { textSize = Design.Type.TITLE * resources.displayMetrics.scaledDensity; isFakeBoldText = true }
            .measureText(LinkCheck.site(it.host) + "  ·  nothing wrong found") + (2 * POP_IN + 2 * Design.Space.M + LINK_DOT + Design.Space.S + Design.Space.XS) * dp } ?: 0f
        // R161: one width for a level (all clear stays as wide as its one line needs, open or expanded), never wider than 400dp
        val wide = if (chk != null && (lvl != LinkCheck.Level.CLEAR || via != null)) (LINK_W * dp).toInt()
            else oneLine.coerceIn(LINK_W * dp, LINK_W_MAX * dp).toInt()
        val header = chk?.let { linkCheckView(it, expanded, via, wide - (2 * POP_IN * dp).toInt()) }
        Log.i(TAG, "link check ${chk?.host}: $lvl ${chk?.findings?.joinToString { it.short }}")
        val ox = IntArray(2); val sx = IntArray(2); overlay.getLocationInWindow(ox); stageHost.getLocationInWindow(sx)
        val px0 = (x + ox[0] - sx[0]).toInt(); val py0 = (y + ox[1] - sx[1]).toInt()
        popOpen("link", null, name, acts, android.graphics.Rect(px0, py0, px0, py0), PopAt.POINT, header = header, minW = if (header != null) wide else 0) {
            if (shelf.visibility != View.VISIBLE && pop == null) { hints.show("page"); pageTakesFocus(); page.view.requestFocus(); lastUseAt = SystemClock.uptimeMillis() }
        }
    }

    /**
     * R247 (R246-S1 to S3, Emre: "i really like contextual and adaptive pop ups and menus for stuff like this"): hold A on a
     * picture or a video. The card on top says what you'd get before you press (its size and kind); Save is the first,
     * lit line. A video the site sends in small pieces can't be saved as one file: the card says so, and there is no Save
     * line that would fail, only the page's link.
     */
    private fun mediaMenuOpen(g: GeckoPage, md: Media, at: Pair<Float, Float>?) {
        if (shelf.visibility == View.VISIBLE || hist.visibility == View.VISIBLE || dlUp() || settings.visibility == View.VISIBLE || pop != null) return
        if (md.kind != "stream" && !md.src.startsWith("http")) return
        val x = at?.first ?: aX; val y = at?.second ?: aY
        if (aDown) { aDown = false; touch(MotionEvent.ACTION_CANCEL); overlay.held = false; overlay.invalidate() }
        val acts = ArrayList<PopAct>()
        val here = page.url?.takeIf { it.startsWith("http") }
        val host = try { Uri.parse(md.src.ifEmpty { here ?: "" }).host?.removePrefix("www.") ?: "" } catch (_: Exception) { "" }
        val card = MediaCard(md, host)
        when (md.kind) {
            "pic" -> {
                acts += PopAct(Glyph.DOWN, "Save picture") { downloadNow(g, md.src, card.bitmap) }
                acts += PopAct(Glyph.NEWTAB, "Open in a new tab") { if (g.newTab(md.src)) showTabs() }
                acts += PopAct(Glyph.LINK, "Copy picture link") { copyText(md.src, "Link copied") }
                acts += PopAct(Glyph.SHARE, "Share picture") { shareAfter += downloadNow(g, md.src, card.bitmap) }
            }
            "vid" -> {
                acts += PopAct(Glyph.DOWN, "Save video") { downloadNow(g, md.src, card.bitmap) }
                acts += PopAct(Glyph.NEWTAB, "Open in a new tab") { if (g.newTab(md.src)) showTabs() }
                acts += PopAct(Glyph.LINK, "Copy video link") { copyText(md.src, "Link copied") }
                acts += PopAct(Glyph.SHARE, "Share video") { shareAfter += downloadNow(g, md.src, card.bitmap) }
            }
            else -> {
                if (here == null) return
                acts += PopAct(Glyph.LINK, "Copy link to this page") { copyText(here, "Link copied") }
                acts += PopAct(Glyph.SHARE, "Share this page") { shareText(here) }
            }
        }
        // as wide as its longest line can get (the size still to come is counted in), 300 to 400
        val tp = android.graphics.Paint().apply { textSize = Design.Type.TITLE * resources.displayMetrics.scaledDensity; isFakeBoldText = true }
        val cp = android.graphics.Paint().apply { textSize = Design.Type.CAPTION * resources.displayMetrics.scaledDensity }
        val guess1 = md.kindWord + "  ·  " + when (md.kind) { "pic" -> "8888 × 8888"; "vid" -> "1080p · 88:88"; else -> md.detail }
        val guess2 = listOf(md.second(host), if (md.kind == "pic" && md.many) "The biggest this site has · JPEG" else "JPEG · 88.8 MB").maxBy { cp.measureText(it) }
        val wide = (max(tp.measureText(guess1), cp.measureText(guess2)) + (2 * POP_IN + 2 * Design.Space.M + Design.Size.CONTROL + Design.Space.M + Design.Space.S) * dp)
            .coerceIn(MEDIA_W * dp, LINK_W_MAX * dp).toInt()
        Log.i(TAG, "media menu: ${md.kind} ${md.w}x${md.h} many=${md.many} fmt=${md.fmt}")
        val ox = IntArray(2); val sx = IntArray(2); overlay.getLocationInWindow(ox); stageHost.getLocationInWindow(sx)
        val px0 = (x + ox[0] - sx[0]).toInt(); val py0 = (y + ox[1] - sx[1]).toInt()
        popOpen("media", null, null, acts, android.graphics.Rect(px0, py0, px0, py0), PopAt.POINT, header = card.view, minW = wide) {
            if (shelf.visibility != View.VISIBLE && pop == null) { hints.show("page"); pageTakesFocus(); page.view.requestFocus(); lastUseAt = SystemClock.uptimeMillis() }
        }
        // what isn't known yet comes in while the menu is open: the file's size and kind, a linked picture's pixels, its small picture
        if (md.kind != "stream") g.call("MEDIA_INFO", "${JSONObject.quote(md.src)},${JSONObject.quote(md.kind)},${JSONObject.quote(if (md.kind == "pic" && md.w == 0) "1" else "0")}", 4000L) { r -> runOnUiThread {
            val o = partJson(r); Log.i(TAG, "media info -> ${o?.let { j -> j.keys().asSequence().joinToString { k -> if (k == "e") "e=" + j.optString(k) else k } } ?: "none (${r?.length ?: -1})"}")
            if (o == null) return@runOnUiThread
            if (o.optInt("w") > 0 && o.optInt("h") > 0 && md.w == 0) { md.w = o.optInt("w"); md.h = o.optInt("h") }
            o.optLong("bytes").takeIf { it > 0 }?.let { md.bytes = it }
            o.optString("fmt").takeIf { it.isNotEmpty() }?.let { md.fmt = it }
            card.fill() } }
        // R252 (Emre: "make sure thumbnails appear in the pop ups"): the picture itself; for a video its poster, or else the frame
        // on screen. Whatever the site won't hand over is taken from the screen where the thing sits.
        val tilePx = (2 * Design.Size.CONTROL * dp).toInt()
        val fromScreen = { md.box?.let { b -> g.snapshotPart(b, tilePx) { bm -> if (bm != null) card.picture(bm) } } }
        val asked = if (md.kind == "pic") md.show.ifEmpty { md.src } else md.show
        if (asked.startsWith("http")) g.fetchPicture(asked, tilePx) { bm -> if (bm != null) card.picture(bm) else fromScreen() } else fromScreen()
    }
    /** Pictures and videos asked to be shared are saved first; once a file is in, it is handed to the app you pick. */
    private val shareAfter = HashSet<String>()
    /**
     * R247: the card at the top of the picture and video menu: a 48 tile (the picture itself, or a film), then the kind in
     * bold with what you'd get, and one quiet line under it. Same card, same 12 inside, same corner as the link check.
     */
    private inner class MediaCard(val md: Media, val host: String) {
        private val line1 = TextView(this@MainActivity).apply { textSize = Design.Type.TITLE; setTextColor(Look.TEXT); maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; includeFontPadding = false }
        private val line2 = TextView(this@MainActivity).apply { textSize = Design.Type.CAPTION; setTextColor(Look.MUTED); maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; includeFontPadding = false }
        private val tile = FrameLayout(this@MainActivity).apply {
            val r = Design.Corner.inner(Design.Corner.inner(Design.Corner.L, POP_IN), Design.Space.M) * dp
            background = android.graphics.drawable.GradientDrawable().apply { setColor(Design.Veil.EDGE); cornerRadius = r }
            clipToOutline = true
            addView(Glyph(this@MainActivity, if (md.kind == "pic") Glyph.IMAGE else Glyph.FILM).apply { color = Look.MUTED },
                FrameLayout.LayoutParams((Design.Size.ICON * dp).toInt(), (Design.Size.ICON * dp).toInt(), Gravity.CENTER))
        }
        val view = LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = android.graphics.drawable.GradientDrawable().apply { setColor(Look.SURFACE); cornerRadius = Design.Corner.inner(Design.Corner.L, POP_IN) * dp }
            val pd = (Design.Space.M * dp).toInt(); setPadding(pd, pd, pd, pd)
            addView(tile, LinearLayout.LayoutParams((Design.Size.CONTROL * dp).toInt(), (Design.Size.CONTROL * dp).toInt()))
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                addView(line1, lp(MATCH_PARENT, WRAP_CONTENT))
                addView(line2, lp(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = (Design.Space.XS * dp).toInt() })
            }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = (Design.Space.M * dp).toInt() })
        }
        init { fill() }
        fun fill() {
            line1.text = android.text.SpannableStringBuilder().apply {
                append(md.kindWord, android.text.style.StyleSpan(android.graphics.Typeface.BOLD), 0)
                md.detail.takeIf { it.isNotEmpty() }?.let { append("  ·  "); append(it, android.text.style.ForegroundColorSpan(if (md.kind == "stream") Look.MUTED else Look.TEXT), 0) }
            }
            line2.text = md.second(host)
        }
        var bitmap: android.graphics.Bitmap? = null
        fun picture(bm: android.graphics.Bitmap) {
            if (tile.childCount > 1) return
            bitmap = bm
            tile.addView(android.widget.ImageView(this@MainActivity).apply { scaleType = android.widget.ImageView.ScaleType.CENTER_CROP; setImageBitmap(bm); alpha = 0f; animate().alpha(1f).setDuration(Design.Motion.FAST).start() },
                FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        }
    }

    /**
     * R160-F: the check at the top of the link menu. All clear: one calm line (site · nothing wrong found). Worth a look:
     * amber, and one plain sentence why. Danger: red, the sentence, on a faintly red card. Expanded ("More about this
     * link"): every finding, what passed, and what Thimble did and didn't do.
     */
    private fun linkCheckView(c: LinkCheck.Result, expanded: Boolean, via: String?, availW: Int): View {
        val tone = when (c.level) { LinkCheck.Level.CLEAR -> Look.PINE_TEXT; LinkCheck.Level.NOTE -> Look.MUTED; LinkCheck.Level.LOOK -> Look.WARN; LinkCheck.Level.DANGER -> Look.DANGER }
        val box = when (c.level) { LinkCheck.Level.CLEAR, LinkCheck.Level.NOTE -> Look.SURFACE; LinkCheck.Level.LOOK -> Look.WARN_BOX; LinkCheck.Level.DANGER -> Look.DANGER_BOX }
        fun dot(col: Int) = View(this).apply { background = android.graphics.drawable.GradientDrawable().apply { shape = android.graphics.drawable.GradientDrawable.OVAL; setColor(col) } }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            // R224: the card sits 4 inside the menu's 16, so its corner is 12; 12 inside it all round
            background = android.graphics.drawable.GradientDrawable().apply { setColor(box); cornerRadius = Design.Corner.inner(Design.Corner.L, POP_IN) * dp }
            val pd = (Design.Space.M * dp).toInt(); setPadding(pd, pd, pd, pd)
            if (via != null) addView(text("$via goes to", Design.Type.CAPTION, Look.MUTED), lp(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = (Design.Space.XS * dp).toInt() })
            // line 1: dot, the site, and the verdict in its colour
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.TOP
                // the dot sits on the first line, also when the verdict wraps under the site
                // R224: an 8 dot, 8 before the words, in the middle of their first line (the line's own height: the 24 line
                // adds its extra room under the words, so the middle of 24 sat 2 too low on the Odin)
                val first = android.graphics.Paint().apply { textSize = Design.Type.TITLE * resources.displayMetrics.scaledDensity }.fontMetrics.let { it.descent - it.ascent }
                addView(dot(tone), LinearLayout.LayoutParams((LINK_DOT * dp).toInt(), (LINK_DOT * dp).toInt()).apply { marginEnd = (Design.Space.S * dp).toInt(); topMargin = ((first - LINK_DOT * dp) / 2f).toInt() })
                val verdict = c.top?.short ?: "nothing wrong found"
                val siteName = LinkCheck.site(c.host)
                addView(TextView(this@MainActivity).apply {
                    textSize = Design.Type.TITLE; setTextColor(Look.TEXT); maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END; includeFontPadding = false
                    lineHeight = (Design.Type.lineHeight(Design.Type.TITLE) * dp).toInt()
                    val room = availW - (2 * Design.Space.M + LINK_DOT + Design.Space.S) * dp
                    val pt = android.graphics.Paint().apply { textSize = Design.Type.TITLE * resources.displayMetrics.scaledDensity; isFakeBoldText = true }
                    val fits = pt.measureText("$siteName  ·  $verdict") <= room
                    text = android.text.SpannableStringBuilder().apply {
                        append(siteName, android.text.style.StyleSpan(android.graphics.Typeface.BOLD), 0)
                        append(if (fits) "  ·  " else "\n")
                        append(verdict, android.text.style.ForegroundColorSpan(tone), 0)
                    }
                }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            }, lp(MATCH_PARENT, WRAP_CONTENT))
            // R161: one short reason at most; the details are chips (a tick or a cross and a word or two), never paragraphs
            // R224: the reason starts under the site's name (the dot and its 8), 14 on a 20 line
            c.top?.let { addView(text(it.why, Design.Type.BODY, Look.TEXT).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END; lineHeight = (Design.Type.lineHeight(Design.Type.BODY) * dp).toInt() },
                lp(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = (Design.Space.XS * dp).toInt(); marginStart = ((LINK_DOT + Design.Space.S) * dp).toInt() }) }
            if (expanded) {
                // R224: the same chips as Backup's "What goes in": 24 high, a pill, a 16 mark 4 in, words 12, 8 after them, 4 apart
                addView(ChipRow(this@MainActivity, (Design.Space.XS * dp).toInt()).apply {
                    c.chips.forEach { ch ->
                        addView(LinearLayout(this@MainActivity).apply {
                            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                            background = android.graphics.drawable.GradientDrawable().apply { setColor(Design.Veil.EDGE); cornerRadius = Design.Corner.pill(SettingsPage.CHIP_H) * dp }
                            setPadding((Design.Space.XS * dp).toInt(), 0, (Design.Space.S * dp).toInt(), 0); minimumHeight = (SettingsPage.CHIP_H * dp).toInt()
                            val col = when (ch.state) { 1 -> Look.PINE_TEXT; -1 -> if (c.level == LinkCheck.Level.DANGER) Look.DANGER else Look.WARN; else -> Look.MUTED }
                            // a plain dot sits where a tick would (8 in the middle of the 16 a tick takes), so every word starts on one line
                            val inset = ((Design.Size.ICON_XS - LINK_DOT) * dp / 2f).toInt()
                            if (ch.state == 0) addView(dot(if (c.shortener && ch.label == "Hidden address") Look.WARN else Look.MUTED), LinearLayout.LayoutParams((LINK_DOT * dp).toInt(), (LINK_DOT * dp).toInt()).apply { marginStart = inset; marginEnd = inset + (Design.Space.XS * dp).toInt() })
                            else addView(Glyph(this@MainActivity, if (ch.state == 1) Glyph.CHECK else Glyph.CLOSE).apply { color = col }, LinearLayout.LayoutParams((Design.Size.ICON_XS * dp).toInt(), (Design.Size.ICON_XS * dp).toInt()).apply { marginEnd = (Design.Space.XS * dp).toInt() })
                            addView(text(ch.label, Design.Type.CAPTION, if (ch.state == -1) col else Look.TEXT))
                        })
                    }
                }, lp(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = (Design.Space.S * dp).toInt() })
                addView(text("Checked on this device", Design.Type.CAPTION, Look.MUTED), lp(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = (Design.Space.S * dp).toInt() })
            }
        }
    }

    /** R160-F: where a short link really goes. Only the short-link site is asked (nothing is opened, no cookies); up to 6 hops, 4 s. */
    private fun linkResolve(l: String, words: String?, at: Pair<Float, Float>) {
        pill.showText("Finding where it goes…")
        val via = LinkCheck.site(Uri.parse(l).host?.removePrefix("www.") ?: "")
        Thread {
            var u = l; var n = 0; var last = 0; var failed = false
            // asks each address where it points, without opening it (no page, no scripts, no cookies kept); some short-link
            // services refuse the light HEAD question, so those get a plain GET whose reply body is never read
            fun ask(url: String, method: String): Pair<Int, String?> {
                val c = (java.net.URL(url).openConnection() as java.net.HttpURLConnection).apply {
                    instanceFollowRedirects = false; requestMethod = method; connectTimeout = 4000; readTimeout = 4000
                    useCaches = false; setRequestProperty("User-Agent", "Mozilla/5.0 (Android; Mobile)") }
                try { return c.responseCode to c.getHeaderField("Location") } finally { c.disconnect() }
            }
            try {
                while (n++ < 6) {
                    var (code, loc) = ask(u, "HEAD")
                    if (code == 405 || code == 403 || code == 400) { val g = ask(u, "GET"); code = g.first; loc = g.second }
                    last = code
                    if (code !in 300..399 || loc == null) break
                    u = java.net.URL(java.net.URL(u), loc).toString()
                }
            } catch (e: Exception) { failed = true; Log.i(TAG, "link resolve failed: ${e.javaClass.simpleName}") }
            val end = u
            Log.i(TAG, "link resolve ${Uri.parse(l).host} → ${Uri.parse(end).host} hops=${n - 1} last=$last")
            runOnUiThread {
                if (end == l) {
                    pill.showText(when {
                        failed -> "Couldn’t reach the short link  ·  It wasn’t opened"
                        last == 404 || last == 410 -> "This short link doesn’t lead anywhere  ·  It wasn’t opened"
                        else -> "Couldn’t find out where it goes  ·  It wasn’t opened"
                    }); return@runOnUiThread
                }
                linkMenuOpen(end, null, words, via = via, at = at)
            }
        }.start()
    }

    /** R151: a page leaves the start page's list (it stays in History). The start page shows the change at once. */
    private fun forgetRecent(u: String) {
        val keep = recent().filter { it.first != u }
        val a = org.json.JSONArray(); keep.forEach { (k, t) -> a.put(JSONObject().put("u", k).put("t", t)) }
        getSharedPreferences("recent", MODE_PRIVATE).edit().putString("list", a.toString()).apply()
        if (isStart(page.url)) page.load(startUrl())
        pill.showText("Removed from the start page  ·  It stays in History")
    }

    /** R151: hold A on the address: copy it, share it, or go to what you copied. */
    private fun addressMenuOpen() {
        val u = fullAddress().takeIf { it.isNotEmpty() }      // R320: the tab's real address, even while it's waking
        val acts = ArrayList<PopAct>()
        // only whether there is text is checked here; the text itself is read when you pick this (Android tells you when an app reads it)
        if (clipHasText()) acts += PopAct(Glyph.PASTE, "Paste and go") { clipText()?.let { go(it) } ?: note("Nothing to paste") }
        if (u != null) acts += PopAct(Glyph.COPY, "Copy address") { copyText(u, "Address copied") }
        if (u != null) acts += PopAct(Glyph.SHARE, "Share") { shareText(u) }
        if (acts.isEmpty()) { showKeyboard(); return }
        popOpen("address", address, null, acts, rectIn(address), PopAt.ABOVE) { if (shelf.visibility == View.VISIBLE) hints.show("menu") }
    }

    /** Move: the card lifts (a Pine ring with arrows); left and right, or LB and RB, carry it; A puts it down; B puts it back. */
    private fun tabMoveStart(i: Int) {
        tabMoving = i; tabMoveFrom = i
        fillShelf(0L); shelf.findViewWithTag<View>("tab$i")?.let { choose(it); tabLift(it, true, animate = true) }
        hints.show("tab-move"); tick(); snd(Sounds.Cue.LIFT)
    }
    /**
     * R153 (pro-pass: Google TV's Move shows arrows on the tile it moves; Material and iOS lift what you carry with a little
     * size and a shadow; nobody bounces or wobbles). The carried card lifts: 4 % bigger and a soft shadow in 160 ms, the
     * picked-up Pine fill and ring, and a small Pine arrow at each side that says which ways it can still go (faint at the end
     * of the row). Each step it glides into its new place while its neighbour glides the other way. Put down, it settles.
     */
    private val cardStep get() = (CARD_W + Design.Space.S) * dp
    private fun tabLift(v: View, on: Boolean, animate: Boolean = false) {
        v.isActivated = on
        val f = v as? FrameLayout ?: return
        f.findViewWithTag<View>("cues")?.let { f.removeView(it) }
        // the title stops a little earlier while the arrows are there, so there is always clear space between them
        (0 until f.childCount).map { f.getChildAt(it) }.firstOrNull { it is LinearLayout && it.tag == null }?.let { body ->
            body.setPadding(body.paddingLeft, body.paddingTop, ((if (on) 48 else 34) * dp).toInt(), body.paddingBottom) }
        (0 until f.childCount).map { f.getChildAt(it) }.firstOrNull { it is Glyph }?.alpha = if (on) 0f else if (v.isFocused) 1f else 0.3f      // the close mark steps aside
        val s = if (on) 1.04f else 1f; val z = if (on) LIFT_Z * dp else 0f
        // the first card grows from its left edge, so it never reaches past the start of the row (it was cut off there)
        (page as? GeckoPage)?.let { g0 -> v.pivotX = if (g0.inSec(menuSec()).indexOf(tabMoving) == 0) 0f else v.width / 2f }
        if (animate && !calm) v.animate().scaleX(s).scaleY(s).translationZ(z).setDuration(if (on) Design.Motion.STANDARD else Design.Motion.FAST).setInterpolator(Design.Motion.ARRIVE).start()
        else { v.animate().cancel(); v.scaleX = s; v.scaleY = s; v.translationZ = z }
        if (!on) return
        val g = page as? GeckoPage; val same = g?.inSec(menuSec()) ?: emptyList()
        val pos = same.indexOf(tabMoving)
        // R154 (Emre: the side arrows "cut into the text and the icon"): the two arrows sit together where the close mark was,
        // top right, a spot the title already stops short of. An arrow fades when the tab can't go further that way.
        fun cue(left: Boolean, can: Boolean) = Glyph(this, Glyph.CHEVRON).apply {
            color = Look.PINE_TEXT; if (left) scaleX = -1f; alpha = if (can) 1f else 0.28f
        }
        val pair = LinearLayout(this).apply {
            tag = "cues"; orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
            val cs = (Design.Size.ICON_XS * dp).toInt()
            addView(cue(true, pos > 0), LinearLayout.LayoutParams(cs, cs))
            addView(cue(false, pos in 0 until same.size - 1), LinearLayout.LayoutParams(cs, cs))
            alpha = 0f; animate().alpha(1f).setDuration(if (calm) 0 else Design.Motion.STANDARD).start()
        }
        // R226: the pair sits where the close mark's 36 tile is, 8 from the card's end
        f.addView(pair, if (tabPicsOn()) FrameLayout.LayoutParams(WRAP_CONTENT, (Design.Size.TILE * dp).toInt(), Gravity.BOTTOM or Gravity.END).apply { marginEnd = (Design.Space.S * dp).toInt(); bottomMargin = (((tabNameH - Design.Size.TILE) / 2) * dp).toInt() }
            else FrameLayout.LayoutParams(WRAP_CONTENT, (Design.Size.TILE * dp).toInt(), Gravity.TOP or Gravity.END).apply { marginEnd = (Design.Space.S * dp).toInt() })
    }
    /** R192: how tall the name part of a tab card is right now (taller in the grid, where the words are made bigger). */
    private var tabNameH = NAME_H
    private fun tabMoveDir(d: Dir) { if (d.dx != 0) tabMoveStep(d.dx) }
    private fun tabMoveStep(step: Int) {
        val g = page as? GeckoPage ?: return
        val from = tabMoving
        val n = g.moveTab(tabMoving, step)
        if (n == tabMoving) { tick(); snd(Sounds.Cue.EDGE); return }
        snd(Sounds.Cue.SLOT)
        tabMoving = n; fillShelf(0L)
        val ease = Design.Motion.ARRIVE
        shelf.findViewWithTag<View>("tab$n")?.let { v -> choose(v); tabLift(v, true)
            if (!calm) { v.translationX = -step * cardStep; v.animate().translationX(0f).setDuration(Design.Motion.STANDARD).setInterpolator(ease).start() } }
        shelf.findViewWithTag<View>("tab$from")?.let { v -> if (!calm) { v.translationX = step * cardStep; v.animate().translationX(0f).setDuration(Design.Motion.STANDARD).setInterpolator(ease).start() } }
        tick()
    }
    private fun tabMoveEnd(keep: Boolean) {
        if (keep) snd(Sounds.Cue.DROP)          // B puts it back and is heard as Back
        val g = page as? GeckoPage
        val was = tabMoving
        if (!keep && g != null) {
            var guard = 0
            while (tabMoving != tabMoveFrom && guard++ < 200) { val n = g.moveTab(tabMoving, if (tabMoving > tabMoveFrom) -1 else +1); if (n == tabMoving) break; tabMoving = n }
        }
        val i = tabMoving; tabMoving = -1; tabMoveFrom = -1
        // how many places it went back (B), so it can glide home instead of jumping
        val back = if (g != null && was != i) g.inSec(menuSec()).let { it.indexOf(was) - it.indexOf(i) } else 0
        fillShelf(0L)
        shelf.findViewWithTag<View>("tab$i")?.let { v -> choose(v)
            if (calm) { tabLift(v, false); return@let }
            // it lands lifted and settles, so putting it down is seen as well as felt
            v.isActivated = false; v.scaleX = 1.04f; v.scaleY = 1.04f; v.translationZ = LIFT_Z * dp; v.translationX = back * cardStep
            v.pivotX = if (g?.inSec(menuSec())?.indexOf(i) == 0) 0f else v.width / 2f
            v.animate().scaleX(1f).scaleY(1f).translationZ(0f).translationX(0f).setDuration(if (back != 0) Design.Motion.STANDARD else Design.Motion.FAST).setInterpolator(Design.Motion.ARRIVE).start() }
        hints.show("menu"); tick()
    }

    // ---------------------------------------------------------------- R126: Settings

    private lateinit var settings: SettingsPage

    /** Where words go that aren't an address, from Settings → Browsing → Search with. */
    private fun searchUrl(q: String) = when (tune["search"]) {
        1 -> "https://www.startpage.com/do/search?q="
        2 -> "https://search.brave.com/search?q="
        3 -> "https://www.google.com/search?q="
        else -> "https://duckduckgo.com/?q="
    } + Uri.encode(q)

    private fun applyTracking() {
        // R329: Off also stops Firefox's fingerprinter and miner lists (R327-A), which have their own switches in the engine
        (page as? GeckoPage)?.let { GeckoPage.runtime(this).settings.contentBlocking.setAntiTracking(if (tune["track"] == 2) org.mozilla.geckoview.ContentBlocking.AntiTracking.DEFAULT else GeckoPage.ANTI_TRACKING) }
        (page as? GeckoPage)?.let { GeckoPage.runtime(this).settings.contentBlocking.setEnhancedTrackingProtectionLevel(
            when (tune["track"]) { 1 -> org.mozilla.geckoview.ContentBlocking.EtpLevel.STRICT; 2 -> org.mozilla.geckoview.ContentBlocking.EtpLevel.NONE; else -> org.mozilla.geckoview.ContentBlocking.EtpLevel.DEFAULT }) }
    }

    private fun buildSettings(): View {
        settings = SettingsPage(this, object : SettingsPage.Host {
            override fun value(key: String) = when {
                key == "pagesize" -> tune.page
                key == "rs_mode" -> rsReplace
                key.startsWith("rs_") -> if (key.removePrefix("rs_") in rsPicks) 1 else 0
                else -> tune[key]
            }
            override fun set(key: String, v: Int) {
                // R303: a switch says on or off; every other change is a small step
                settings.sections.firstNotNullOfOrNull { s -> s.items.firstOrNull { it.key == key } }?.let { it ->
                    if (it.kind == SettingsPage.TOGGLE || it.kind == SettingsPage.ADDON) snd(if (v == 1) Sounds.Cue.SWITCH_ON else Sounds.Cue.SWITCH_OFF) else snd(Sounds.Cue.STEP) }
                if (key == "pagesize") { tune.setPage(v); applyPageSize(); return }
                if (key == "rs_mode") { rsReplace = v; return }
                if (key.startsWith("rs_")) { val k = key.removePrefix("rs_"); if (v == 1) rsPicks.add(k) else rsPicks.remove(k); return }
                tune.set(key, v)
                if (key == "search") SiteIcons.want(engineHost())
                if (key == "trans" && v == 0) trPrefs.edit().clear().apply()          // its icon is ready by the time you search
                when (key) {
                    "colour", "size" -> applyLook()
                    "steer" -> { setMode(Mode.values()[tune["steer"]], keepHeld = true); settings.refreshShown() }
                    "track" -> { applyTracking(); fillShelfIfOpen() }
                    "sounds" -> settings.refreshShown()      // R311: Sound volume hides with Off, at once
                    "notes" -> notes.level = tune["notes"]
                    "hints" -> hints.mode = tune["hints"]
                    "icons" -> { Pad.choice = tune["icons"]; badgesChanged(); settings.refreshShown() }
                    // R139: Open with changes A and B only once you leave Settings, so they never swap under your thumb
                    "abswap" -> Pad.swapAB = tune["abswap"] == 1
                    // R279 (I4): every surface was made in the old colours, so the screen is built again (as for a new engine);
                    // the tabs come back, and Settings opens again on this row. The last page's launch picture is in the old look: gone
                    "black" -> { snapFile.delete(); reopenSettingsAt = "black"; showLabel(if (v == 1) "Pure black" else "Pure black off", "Restarting Thimble’s screen"); page.view.postDelayed({ restart() }, 300) }
                }
            }
            override fun addOn(which: Int): Pair<Boolean, String?> {
                val g = page as? GeckoPage ?: return false to null
                return when (which) { 0 -> g.blockerOn to g.addOnVersion(0); 1 -> g.cookiesOn to g.addOnVersion(1); else -> g.darkOn to "built in" }
            }
            override fun toggleAddOn(which: Int, done: () -> Unit) {
                val g = page as? GeckoPage ?: return
                val after: (Boolean) -> Unit = { runOnUiThread { done() } }
                when (which) { 0 -> g.toggleBlocker(after); 1 -> g.toggleCookies(after); else -> g.toggleDark(after) }
            }
            override val version get() = appVersion()
            override fun action(key: String, row: View) = when { key.startsWith("grp") -> groupsAction(key, row); key in ABOUT_KEYS -> aboutAction(key); else -> backupAction(key, row) }
            override fun hint(key: String): String? = when { key.startsWith("grp") -> groupsHint(key); key == "defbrowser" -> defaultHint(); else -> backupHint(key) }
            override fun title(key: String): String? = key.removePrefix("grp").toIntOrNull()?.let { settingsGroups().getOrNull(it)?.name }
            override fun group(i: Int): Pair<String, List<String>>? = settingsGroups().getOrNull(i)?.let { it.name to it.sites.toList() }
        }).apply { visibility = View.GONE }
        return settings
    }

    // ---------------------------------------------------------------- R222: backup and restore (R221-A, B, C)

    private fun appVersion() = try { packageManager.getPackageInfo(packageName, 0).versionName ?: "" } catch (_: Exception) { "" }
    private var rsContent: Backup.Content? = null
    private val rsPicks = HashSet<String>()
    private var rsReplace = 0
    private var bkBusy = false
    private val RQ_BACKUP = 2201
    /** R330: back from Android's "default browser" question or its default apps list. */
    private val RQ_ROLE = 2203
    private val ABOUT_KEYS = setOf("code", "issue", "licences", "inlay", "defbrowser")
    /** R330: the row B lands on when it leaves a page of rows of its own (a backup's contents, the licences). */
    private var customFrom = "bk_restore"

    /** R330: true when Android sends links from other apps to Thimble. */
    private fun isDefaultBrowser(): Boolean = try {
        getSystemService(android.app.role.RoleManager::class.java)?.let { it.isRoleAvailable(android.app.role.RoleManager.ROLE_BROWSER) && it.isRoleHeld(android.app.role.RoleManager.ROLE_BROWSER) } == true
    } catch (_: Exception) { false }
    private fun defaultHint() = if (isDefaultBrowser()) "Links from other apps open in Thimble" else "Links from other apps open in another browser"

    /** R330: Settings › About's links, the licences page and Settings › Browsing › Default browser. */
    private fun aboutAction(key: String) {
        val link = when (key) { "code" -> "https://github.com/dakingeman/thimble"; "issue" -> "https://github.com/dakingeman/thimble/issues/new"; "inlay" -> "https://github.com/dakingeman/inlay"; else -> null }
        if (link != null) { closeSettings(); if ((page as? GeckoPage)?.newTab(link) != true) page.load(link); return }
        when (key) {
            "licences" -> { customFrom = "licences"; settings.showItems("Licences", listOf(
                SettingsPage.Item("", "Thimble", "Free and open source \u00b7 GPL 3.0", SettingsPage.INFO),
                SettingsPage.Item("", "Firefox\u2019s engine", "GeckoView by Mozilla \u00b7 MPL 2.0", SettingsPage.INFO),
                SettingsPage.Item("", "Add-ons", "uBlock Origin, I still don\u2019t care about cookies \u00b7 GPL 3.0. Dark Reader \u00b7 MIT", SettingsPage.INFO),
                SettingsPage.Item("", "Also inside", "Readability by Mozilla, AndroidSVG \u00b7 Apache 2.0", SettingsPage.INFO),
                SettingsPage.Item("", "Icons", "Lucide \u00b7 ISC licence. Button badges from Inlay \u00b7 GPL 3.0", SettingsPage.INFO)))
                settings.rows.firstOrNull()?.let { choose(it) } ?: settings.tab().let { choose(it) }; settings.zoneChanged() }
            "defbrowser" -> {
                val rm = getSystemService(android.app.role.RoleManager::class.java)
                try {
                    if (rm != null && rm.isRoleAvailable(android.app.role.RoleManager.ROLE_BROWSER) && !rm.isRoleHeld(android.app.role.RoleManager.ROLE_BROWSER))
                        startActivityForResult(rm.createRequestRoleIntent(android.app.role.RoleManager.ROLE_BROWSER), RQ_ROLE)
                    else startActivityForResult(Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS), RQ_ROLE)
                } catch (_: Exception) {
                    try { startActivityForResult(Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS), RQ_ROLE) }
                    catch (_: Exception) { showLabel("Android didn\u2019t open its list", "Settings \u203a Apps \u203a Default apps \u203a Browser app") }
                }
            }
        }
    }
    private val RQ_FILES = 2202

    private fun backupHint(key: String): String? = when {
        // R222: one line on the Odin (the size is in the note you get when you save)
        key == "bk_save" -> Backup.lastSaved(this).let { at -> when {
            at == 0L -> "One file in Download › Thimble. Not saved yet"
            // R222: the press shows its result: "Saved just now" with its size for a minute
            System.currentTimeMillis() - at < 60_000L -> "Saved just now  ·  ${Backup.sizeSaid(Backup.lastSize(this))}  ·  Download › Thimble"
            else -> "One file in Download › Thimble. Last saved " + Backup.whenSaid(at).let { w -> if (w.startsWith("Today") || w.startsWith("Yesterday")) w.replaceFirstChar { c -> c.lowercase() } else w }
        } }
        key.startsWith("rs_") && key != "rs_mode" && key != "rs_go" -> rsContent?.let { c -> val n = c.count(key.removePrefix("rs_")) ?: 0
            when (key.removePrefix("rs_")) {
                "tabs" -> if (n == 1) "1 tab" else "$n tabs"
                "history" -> if (n == 1) "1 page" else "$n pages"
                "start" -> if (n == 1) "1 page on it" else "$n pages on it"
                "downloads" -> (if (n == 1) "1 file" else "$n files") + ", the list only"
                "marks" -> if (n == 1) "1 mark" else "$n marks"
                "fixes" -> if (n == 1) "1 site" else "$n sites"
                else -> "As they were" + c.json.optString("app").let { if (it.isEmpty()) "" else " in $it" }
            } }
        else -> null
    }

    /** R289, test only: groups shown in Settings without touching yours (https://thimble.test/groupspretend/1, /0). */
    private var groupsPretend: List<Groups.Group>? = null
    private fun settingsGroups(): List<Groups.Group> = groupsPretend ?: ((page as? GeckoPage)?.groups ?: emptyList<Groups.Group>()).take(8)
    private fun groupsHint(key: String): String? {
        val gs = settingsGroups()
        if (key == "grp_add") return if (gs.size >= 8) "Eight is the most. Delete one in the menu first" else "Then add its sites from your tabs"
        val gr = key.removePrefix("grp").toIntOrNull()?.let { gs.getOrNull(it) } ?: return null
        return if (gr.sites.isEmpty()) "No sites yet" else gr.sites.joinToString("  ·  ") { Groups.said(it) }
    }
    /** Settings comes back on [key]'s row, built again (a group or a site added or taken away). */
    private fun groupsBackAt(key: String) {
        if (settings.visibility != View.VISIBLE || settings.custom) return
        settings.show(settings.section); settings.zoneChanged(); settings.rowOf(key)?.let { settingsLand(it) } ?: settingsRow(key)
    }
    /** R309: [site] (a site, or a part like github.com/owner/repo) always opens in [gid]; with the test groups only the list changes. */
    private fun groupsAdd(site: String, gid: String, back: () -> Unit) {
        groupsPretend?.let { gs -> gs.firstOrNull { it.id == gid }?.let { Groups.always(site, it, gs) }; back(); return }
        alwaysOpen(site, gid, back)
    }
    private fun groupsRemove(site: String, gr: Groups.Group, key: String) {
        val g = page as? GeckoPage
        if (groupsPretend != null) gr.sites.remove(site) else g?.stopOpening(site, gr.id)
        groupsBackAt(key)
        if (groupsPretend != null || g == null) return
        postNote(Note("always", "${SystemClock.uptimeMillis()}", "${Groups.said(site)} opens anywhere", "No longer always in ${gr.name}", question = true, yes = "Undo", no = "Keep it", oneTap = true, glyph = GroupIcons.kind(gr.icon)) { yes ->
            if (yes) { g.alwaysOpen(site, gr.id); groupsBackAt(key) } })
    }
    /** R309-A: the sites of your open tabs, most tabs first, with how many; a site already in [gr] isn't offered again. */
    private fun openSites(gr: Groups.Group): List<Pair<String, List<Pair<String, String>>>> {
        val tabs = (page as? GeckoPage)?.openTabs() ?: emptyList()
        return tabs.groupBy { Groups.clean(it.first) ?: "" }.filterKeys { it.isNotEmpty() && it !in gr.sites }.toList().sortedByDescending { it.second.size }.take(6)
    }
    /** R312: in a list a page is named by its tab's title ("this page" when it has none). */
    private fun partSaid(label: String, title: String): String =
        if (title.isNotBlank()) "\u201c${title.take(60)}\u201d" else label
    /**
     * R309 (Emre: "select the tab and either move it to a group or also have an option to select the domain"): A on a group
     * offers your open tabs' sites first, typing one last, then taking one away. A site with a repo, subreddit or channel open
     * asks how much: all of it, or only that part.
     */
    private fun groupsAction(key: String, row: View) {
        val gs = settingsGroups()
        val back: () -> Unit = { if (settings.visibility == View.VISIBLE && !settings.custom) settingsRow(key) }
        if (key == "grp_add") {
            if (gs.size >= 8) { showLabel("Eight groups is the most", "Delete one in the menu first"); return }
            val acts = ArrayList<PopAct>()
            Groups.READY.filter { (n, _) -> gs.none { it.name.equals(n, true) } }.take(5).forEach { (n, ic) -> acts += PopAct(GroupIcons.kind(ic), n) { groupsMake(n, ic) } }
            acts += PopAct(GroupIcons.kind("keyboard"), "Your own name\u2026") { groupsName() }
            popOpen("grp", row, "New group", acts, rectIn(row), PopAt.RIGHT_END, done = back)
            return
        }
        val i = key.removePrefix("grp").toIntOrNull() ?: return; val gr = gs.getOrNull(i) ?: return
        val acts = ArrayList<PopAct>()
        openSites(gr).forEach { (site, urls) -> acts += PopAct(GroupIcons.kind("globe"), site, meta = if (urls.size == 1) "1 tab" else "${urls.size} tabs") { groupsHowMuch(site, urls, gr, key) } }
        acts += PopAct(GroupIcons.kind("keyboard"), "Type a site\u2026") { typeSite(gr.id, key) }
        // the group's name heads the menu, so each row needs only the site (R289: "Stop opening … here" was cut off)
        gr.sites.toList().forEach { site -> acts += PopAct(Glyph.TRASH, "Remove ${Groups.said(site)}", danger = true) { groupsRemove(site, gr, key) } }
        popOpen("grp", row, "Add to ${gr.name}", acts, rectIn(row), PopAt.RIGHT_END, done = back)
    }
    /** R309-A3: all of github.com, or only the repo you have open (each part your tabs are in, at most four). */
    private fun groupsHowMuch(site: String, tabs: List<Pair<String, String>>, gr: Groups.Group, key: String) {
        val parts = tabs.mapNotNull { (u, t) -> Groups.part(u)?.let { (rule, label) -> rule to partSaid(label, t) } }.filter { it.first !in gr.sites }.distinctBy { it.first }.take(4)
        if (parts.isEmpty()) { groupsAdd(site, gr.id) { groupsBackAt(key) }; return }
        val row = settings.rowOf(key) ?: return
        val acts = ArrayList<PopAct>()
        acts += PopAct(GroupIcons.kind("globe"), "All of $site") { groupsAdd(site, gr.id) { groupsBackAt(key) } }
        parts.forEach { (rule, label) -> acts += PopAct(GroupIcons.kind("corner-down-right"), "Only $label") { groupsAdd(rule, gr.id) { groupsBackAt(key) } } }
        popOpen("grp", row, "$site in ${gr.name}", acts, rectIn(row), PopAt.RIGHT_END) { if (settings.visibility == View.VISIBLE && !settings.custom) settingsRow(key) }
    }
    /** R309: a group made from Settings stays in Settings, on its new row, ready for A to add its sites. */
    private fun groupsMake(name: String, icon: String) {
        val pretend = groupsPretend
        val n: Int
        if (pretend != null) { groupsPretend = pretend + Groups.Group(Groups.freshId(pretend, SystemClock.uptimeMillis()), name, icon); n = pretend.size }
        else { val g = page as? GeckoPage ?: return; g.newGroup(name, icon); n = settingsGroups().size - 1; Log.i(TAG, "group: made $name ($icon) in Settings") }
        groupsBackAt("grp$n")
    }
    /** "Your own name…": the typing box opens over Settings (R309: it closed Settings, so Back showed your last tab). */
    private fun groupsName() {
        quickNameHint = "Name the group"
        quickName = { w -> groupsMake(w, Groups.iconFor(w)) }
        quickNameCancel = { groupsBackAt("grp_add") }
        openQuick()
    }
    /** R289: the typing box takes a site ("github.com", or "github.com/owner/repo" for one part); every page of it then opens in
     *  group [gid]. R309: it opens over Settings and Back returns to the row, never to a tab. */
    private fun typeSite(gid: String, key: String) {
        val name = settingsGroups().firstOrNull { it.id == gid }?.name ?: return
        quickNameHint = "A site for $name, like github.com"
        quickName = { w ->
            val t = w.trim(); val c = if (' ' in t) null else Groups.rule(t)?.takeIf { '.' in it.substringBefore('/') }
            if (c == null) { showLabel("That isn\u2019t a site", "Type it like github.com"); groupsBackAt(key) } else groupsAdd(c, gid) { groupsBackAt(key) }
        }
        quickNameCancel = { groupsBackAt(key) }
        openQuick()
    }

    private fun backupAction(key: String, row: View) {
        if (key == "tour") { closeSettings(); showWelcome(); return }
        when (key) {
            "bk_save" -> {
                if (bkBusy) return; bkBusy = true
                (page as? GeckoPage)?.keepTabs()
                Thread {
                    val f = try { Backup.save(this, history, appVersion()) } catch (_: Exception) { null }
                    runOnUiThread {
                        bkBusy = false
                        if (f == null) showLabel("Couldn’t save the backup", "Free some space and try again")
                        else postNote(Note("bk-saved", "${SystemClock.uptimeMillis()}", "Backup saved", "Download › Thimble › Backups  ·  ${Backup.sizeSaid(f.size)}", glyph = Glyph.BACKUP))
                        if (settings.visibility == View.VISIBLE && !settings.custom) { settings.show(settings.section); settingsRow("bk_save") }
                    }
                }.start()
            }
            "bk_restore" -> {
                val found = Backup.list(this).take(6)
                val acts = found.map { f -> PopAct(Glyph.BACKUP, "${Backup.whenSaid(f.at)}  ·  ${f.why}") { restoreOpen(f.uri) } } +
                    PopAct(Glyph.FILE, if (found.isEmpty()) "Find a backup file…" else "Another file…") { pickBackupFile() }
                popOpen("backup", row, null, acts, rectIn(row), PopAt.RIGHT_END) { if (settings.visibility == View.VISIBLE && !settings.custom) settingsRow("bk_restore") }
            }
            "rs_go" -> restoreGo()
        }
    }

    /** Lights the row of [key] on the Settings page on show. */
    private fun settingsRow(key: String) { settings.rows.firstOrNull { (it.tag as? SettingsPage.Item)?.key == key }?.let { choose(it); settings.zoneChanged(); settingsHints() } }
    private fun backupSectionBack() { val at = customFrom; customFrom = "bk_restore"; settings.show(settings.section); settingsRow(at) }

    /** Android's file picker: the way to a backup this install didn't make (after a reinstall, or from another device). */
    private fun pickBackupFile() {
        try {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                .putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/zip", "application/octet-stream", "application/x-zip-compressed")), RQ_BACKUP)
        } catch (_: Exception) { showLabel("No file picker here", "Android’s Files app is needed to pick a backup") }
    }
    @Deprecated("Activity result API", ReplaceWith(""))
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == RQ_BACKUP && resultCode == RESULT_OK) data?.data?.let { restoreOpen(it) }
        // R330: the Default browser row says the new state the moment you're back, and a note says it once
        if (requestCode == RQ_ROLE) { if (settings.visibility == View.VISIBLE && !settings.custom) { settings.show(settings.section); settingsRow("defbrowser") }
            if (isDefaultBrowser()) showLabel("Thimble is your default browser", "Links from other apps open here") }
        if (requestCode == RQ_FILES) { val done = filesDone; filesDone = null
            val uris = ArrayList<android.net.Uri>()
            if (resultCode == RESULT_OK) { data?.clipData?.let { c -> for (k in 0 until c.itemCount) c.getItemAt(k).uri?.let { uris.add(it) } }; if (uris.isEmpty()) data?.data?.let { uris.add(it) } }
            done?.invoke(uris.takeIf { it.isNotEmpty() }) }
    }

    /** Reads a backup, then shows what it holds as rows: a switch for each kind, Add or Replace, and Restore now. */
    private fun restoreOpen(uri: android.net.Uri) {
        Thread {
            val c = Backup.read(this, uri)
            runOnUiThread {
                if (c == null) { showLabel("That isn’t a Thimble backup", "Pick a file that starts with \"Thimble backup\""); return@runOnUiThread }
                // a fresh install (one tab at most) takes the backup as it is; otherwise Add is the safe start
                val fresh = (try { org.json.JSONArray(getSharedPreferences("tabs", MODE_PRIVATE).getString("list", "[]")).length() } catch (_: Exception) { 0 }) <= 1
                rsContent = c; rsReplace = if (fresh) 1 else 0; rsPicks.clear()
                val kinds = Backup.KINDS.filter { (c.count(it) ?: 0) > 0 }          // only what the backup has something of
                rsPicks.addAll(kinds)
                if (settings.visibility != View.VISIBLE) openSettings()
                settings.show(settings.sections.indexOfFirst { it.name == "Backup" })
                val items = kinds.map { k -> SettingsPage.Item("rs_$k", Backup.NAMES[k]!!, "", SettingsPage.TOGGLE, count = 2) } +
                    SettingsPage.Item("rs_mode", "Add or replace", "Add keeps what’s here and adds the backup’s. Settings always come back as they were", SettingsPage.CHOICE, listOf("Add to what’s here", "Replace what’s here")) +
                    SettingsPage.Item("rs_go", "Restore now", "Thimble starts again with what you picked", SettingsPage.ACTION, value = "Restore")
                settings.showItems("Backup from " + Backup.whenSaid(c.made).let { w -> if (w.startsWith("Today") || w.startsWith("Yesterday")) w.replaceFirstChar { ch -> ch.lowercase() } else w }, items, "Thimble saves what’s here first, so you can go back.")
                settings.rows.firstOrNull()?.let { choose(it); settings.zoneChanged(); settingsHints() }
            }
        }.start()
    }

    private fun restoreGo() {
        val c = rsContent ?: return
        if (rsPicks.isEmpty()) { showLabel("Nothing picked", "Switch on what should come back"); return }
        if (bkBusy) return; bkBusy = true
        (page as? GeckoPage)?.keepTabs()
        val picks = rsPicks.toSet(); val replace = rsReplace == 1
        postNote(Note("bk-restoring", "${SystemClock.uptimeMillis()}", "Restoring…", "Thimble starts again in a moment", glyph = Glyph.BACKUP))
        Thread {
            try { Backup.save(this, history, appVersion(), "before restore") } catch (_: Exception) { }
            try { Backup.restore(this, history, c, picks, replace) } catch (e: Exception) { Log.w(TAG, "restore failed", e) }
            runOnUiThread { Backup.restart(this) }
        }.start()
    }

    // ---------------------------------------------------------------- R272: the first run (R264-1 welcome, quick start, full tour)
    /**
     * R263-A + R264 (Emre: "A works well for new users, we can maybe also offer them an option where they can choose if they
     * want a longer proper tour or just a simple one"): after "Used Thimble before?" a new user is asked how to start.
     * Quick start: three short cards. Full tour: nine steps on a practice page, each ticks off the moment you do it.
     * Both are in Settings › About › Tour again. It is a hold-A menu underneath, so it moves the way every menu does.
     */
    private fun showWelcome() {
        closeShelf(); popClose()
        val head = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL
            val pd = (Design.Space.M * dp).toInt(); setPadding(pd, pd, pd, 0)
            addView(LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                addView(LaunchLogo(this@MainActivity).apply { lines = 3; startedAt = 0L }, LinearLayout.LayoutParams((Design.Size.ROW * dp).toInt(), (Design.Size.ROW * dp).toInt()))
                addView(text("Welcome to Thimble", Design.Type.HEADING, Look.TEXT, true), lp(WRAP_CONTENT, WRAP_CONTENT, Design.Space.M)) })
            addView(text("How would you like to start?", Design.Type.BODY, Look.MUTED), lp(WRAP_CONTENT, WRAP_CONTENT, 0f, Design.Space.M)) }
        popOpen("welcome", null, null, listOf(
            PopAct(Glyph.ZAP, "Quick start", sub = "Your buttons, what’s blocked, dark pages", meta = "3 cards", keep = true) { quickCard(0) },
            PopAct(Glyph.GRAD, "Full tour", sub = "Try each thing yourself, one step at a time", meta = "about 3 min") { tourStart() }),
            android.graphics.Rect(), PopAt.CENTRE, header = head, minW = (WELCOME_W * dp).toInt(), footer = cardFoot("Skip", "Start"))
    }
    /** The card's two buttons for a finger: B's on the left, A's on the right (the controller's own A and B work as in any menu). */
    private fun cardFoot(no: String, yes: String) = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        fun pill(t: String, main: Boolean, go: () -> Unit) = text("", Design.Type.BODY, if (main) Look.INK else Look.TEXT, true).apply {
            text = inline.spanned(t); gravity = Gravity.CENTER; minHeight = (NOTE_TILE * dp).toInt()
            setPadding((Design.Space.S * dp).toInt(), 0, (Design.Space.L * dp).toInt(), 0)
            background = android.graphics.drawable.GradientDrawable().apply { setColor(if (main) Look.PINE else Look.RAISED); cornerRadius = Design.Corner.pill(NOTE_TILE) * dp }
            isClickable = true; focusable = View.NOT_FOCUSABLE; setOnClickListener { tick(); go() } }
        val pd = (Design.Space.M * dp).toInt(); setPadding(pd, 0, pd, pd)
        addView(pill("{B} $no", false) { popClose(back = true) })
        addView(View(this@MainActivity), LinearLayout.LayoutParams(0, 0, 1f))
        addView(pill("{A} $yes", true) { pop?.rows?.firstOrNull { it.isFocused }?.performClick() })
    }

    /** R272 (Emre: "easy to follow… text formatting tricks"): every card line is a row: the button on the left, what it does in
     *  bold, a short muted detail after it. An empty button slot shows a Pine tick (something Thimble does by itself). */
    private class Line(val keys: String, val main: String, val detail: String = "")
    private class Card(val glyph: Int, val title: String, val lines: List<Line>)
    private val quickCards = listOf(
        Card(Glyph.GAMEPAD, "Your buttons", listOf(
            Line("{LS}", "Move", "the pointer"), Line("{A}", "Open", "what it points at"), Line("{RS}", "Scroll", "the page"),
            Line("{Y}", "Menu", "tabs, tools and settings"), Line("{LB} {RB}", "Switch", "tabs"), Line("{START}", "All buttons", "any time"))),
        Card(Glyph.SHIELD, "Blocked for you", listOf(
            Line("", "Ads and trackers", "on every site"), Line("", "Cookie pop-ups", "closed by themselves"),
            Line("{SELECT}", "Answer a note", "when one asks you something"))),
        Card(Glyph.MOON, "Dark pages", listOf(
            Line("", "Bright sites turn dark", "easy on the eyes"), Line("", "Sites with a dark mode", "use their own"),
            Line("{Y}", "Normal colours for a site", "Page tools › This site"))))
    /** Words with the controller's buttons drawn in, and **these parts** in bold, in full white. */
    private fun rich(s: String): CharSequence {
        val sp = android.text.SpannableStringBuilder(inline.spanned(s))
        while (true) {
            val a = sp.indexOf("**"); if (a < 0) break
            val b = sp.indexOf("**", a + 2); if (b < 0) break
            sp.delete(b, b + 2); sp.delete(a, a + 2)
            sp.setSpan(android.text.style.StyleSpan(android.graphics.Typeface.BOLD), a, b - 2, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            sp.setSpan(android.text.style.ForegroundColorSpan(Look.TEXT), a, b - 2, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return sp
    }
    /** Quick start: one card at a time, A goes on, B leaves. */
    private fun quickCard(i: Int) {
        val c = quickCards.getOrNull(i) ?: return
        val head = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL
            val pd = (Design.Space.M * dp).toInt(); setPadding(pd, pd, pd, pd)
            addView(LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                addView(Glyph(this@MainActivity, c.glyph).apply { color = Look.PINE_TEXT }, LinearLayout.LayoutParams((Design.Size.ICON * dp).toInt(), (Design.Size.ICON * dp).toInt()))
                addView(text(c.title, Design.Type.HEADING, Look.TEXT, true), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = (Design.Space.M * dp).toInt() })
                addView(text("${i + 1} of ${quickCards.size}", Design.Type.BODY, Look.MUTED).apply { fontFeatureSettings = "tnum" }) })
            c.lines.forEachIndexed { n, l ->
                addView(LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                    val cell = FrameLayout(this@MainActivity)
                    if (l.keys.isEmpty()) cell.addView(Glyph(this@MainActivity, Glyph.CHECK).apply { color = Look.PINE_TEXT }, FrameLayout.LayoutParams((Design.Size.ICON * dp).toInt(), (Design.Size.ICON * dp).toInt(), Gravity.CENTER_VERTICAL or Gravity.END))
                    else cell.addView(text("", Design.Type.TITLE, Look.TEXT).apply { text = inline.spanned(l.keys) }, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.CENTER_VERTICAL or Gravity.END))
                    addView(cell, LinearLayout.LayoutParams((QUICK_KEYS * dp).toInt(), WRAP_CONTENT))
                    addView(text("", Design.Type.TITLE, Look.MUTED).apply { text = rich("**${l.main}**" + if (l.detail.isNotEmpty()) "  ${l.detail}" else "") },
                        LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = (Design.Space.L * dp).toInt() }) },
                    lp(MATCH_PARENT, WRAP_CONTENT, 0f, if (n == 0) Design.Space.L else Design.Space.M)) } }
        val last = i == quickCards.lastIndex
        popOpen("quick-$i", null, null, // R330 (Emre: "a bad flicker in between the steps", back after R273): Next keeps the card open, so the next one is handed
        // over in place. Before, the press closed the card first and the hand-over never happened: one empty frame between cards
        listOf(PopAct(if (last) Glyph.CHECK else Glyph.CHEVRON, if (last) "Done" else "Next", keep = !last) { if (!last) quickCard(i + 1) else pill.showText("Settings › About › Tour shows this again") }),
            android.graphics.Rect(), PopAt.CENTRE, header = head, minW = (WELCOME_W * dp).toInt())
    }

    /** A tour step: [id] (what ticks it off), what to do (title), a short help line (sub), and for a step you only read, Select goes on. */
    private class Step(val id: String, val title: String, val sub: String, val info: Boolean = false)
    /** R330 (Emre: the tour should teach closing tabs, the bumpers, moving tabs, marks and the jump, "nicely paced… super simple"):
     *  eleven steps in three runs: the page, your tabs, the menu. One action each, the title is the action, the line under it
     *  says what it's for in a few words. Measured on the Odin: every line stays on one line. */
    private val tourSteps = listOf(
        Step("move", "Move the pointer with {LS}", "Links light up as you pass over them"),
        Step("jump", "Scroll with {RS} and click it", "A click jumps to the top or the end"),
        Step("mark", "Hold {RS} to mark this spot", "The page opens here next time"),
        Step("hold", "Hold {A} on a link", "More choices, like a new tab.  {B} closes them"),
        Step("search", "Click {LS} to search", "Search the web or type an address.  {B} closes it"),
        Step("switch", "Press {RB}, then {LB} to come back", "That’s how you switch tabs"),
        Step("carry", "Hold {SELECT} and press {LB} or {RB}", "Moves this tab along the row"),
        Step("close", "Press {Y}, then hold {X} on a tab", "Try it on Practice 2"),
        Step("reader", "Press {Y} and choose **Reader**", "Just the article, without the clutter"),
        Step("private", "Press {Y}, then {LT} for private tabs", "Nothing is kept once you close them"),
        Step("blocked", "Ads, trackers and cookie pop-ups are blocked", "Bright sites turn dark too. Nothing to set up", info = true))
    /** R330: something the tour waits for has just happened ("jump", "mark", "switch", "carry", "close"). */
    private fun tourHit(id: String) {
        if (tourStep < 0 || tourSteps.getOrNull(tourStep)?.id != id) return
        // the switch step ends back on the practice page, so the steps after it still have it to work on
        if (id == "switch") { tourSwitched = true; return }
        tourDid(tourStep)
    }
    private var tourSwitched = false
    /** R330 (Emre: "highlight it for them"): when the menu opens on a step that needs one of its buttons, that button is
     *  already chosen, so A does it. Once per step. */
    private var tourAimed = -1
    /** The step on show (-1: no tour), and whether it has just ticked off. */
    private var tourStep = -1
    private var tourTicked = false
    private var tourPush = 0f
    private var tourAte = 0
    /** R272: the reader step has two parts: open Reader, then read with the buttons it shows, and come back with B. */
    private var tourReading = false
    /** R272: a step done while the bar was out of sight (the menu was open); it ticks off once the bar is back, so you see it. */
    private var tourOwed = -1
    private var tourHidden = false
    private var tourShownAt = 0L
    /** How far the bar sits below its place (it rises in at the start and sinks away at the end). */
    private var tourRise = 0f
    private var tourRiseAnim: android.animation.ValueAnimator? = null
    private lateinit var tourBar: LinearLayout
    private lateinit var tourText: LinearLayout
    private lateinit var tourEdge: android.graphics.drawable.GradientDrawable
    private lateinit var tourCount: TextView
    private lateinit var tourTitle: TextView
    private lateinit var tourSub: TextView
    private lateinit var tourNext: TextView
    private lateinit var tourSkip: TextView
    private lateinit var tourDone: Glyph
    private lateinit var tourLine: View
    private fun tourUrl() = LocalServer.start.replace("start.html", "tour.html")
    private fun onTourPage() = page.url?.let { it.startsWith("http://127.0.0.1:") && it.contains("/tour.html") } == true

    private fun buildTourBar(): View {
        fun pill(main: Boolean) = text("", Design.Type.BODY, if (main) Look.INK else Look.TEXT, true).apply {
            gravity = Gravity.CENTER; minHeight = (NOTE_TILE * dp).toInt(); setPadding((Design.Space.S * dp).toInt(), 0, (Design.Space.L * dp).toInt(), 0)
            background = android.graphics.drawable.GradientDrawable().apply { setColor(if (main) Look.PINE else Look.RAISED); cornerRadius = Design.Corner.pill(NOTE_TILE) * dp }
            isClickable = true; focusable = View.NOT_FOCUSABLE }
        tourCount = text("", Design.Type.BODY, Look.MUTED).apply { fontFeatureSettings = "tnum" }
        tourDone = Glyph(this, Glyph.CHECK).apply { color = Look.PINE_TEXT; visibility = View.GONE }
        tourTitle = text("", Design.Type.TITLE, Look.TEXT, true).apply { isSingleLine = true }
        tourSub = text("", Design.Type.BODY, Look.MUTED).apply { isSingleLine = true; ellipsize = android.text.TextUtils.TruncateAt.END }
        tourNext = pill(true).apply { setOnClickListener { tick(); if (tourReading) page.goBack() else tourDid(tourStep) } }
        val skip = pill(false).apply { text = inline.spanned("{B} Skip tour"); setOnClickListener { tick(); tourEnd() } }.also { tourSkip = it }
        tourText = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; addView(tourTitle); addView(tourSub, lp(WRAP_CONTENT, WRAP_CONTENT, 0f, Design.Space.XS)) }
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            addView(FrameLayout(this@MainActivity).apply {
                addView(tourCount, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.CENTER))
                addView(tourDone, FrameLayout.LayoutParams((Design.Size.ICON * dp).toInt(), (Design.Size.ICON * dp).toInt(), Gravity.CENTER)) },
                LinearLayout.LayoutParams((Design.Size.ROW * dp).toInt(), WRAP_CONTENT))
            addView(tourText, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = (Design.Space.M * dp).toInt() })
            addView(tourNext, lp(WRAP_CONTENT, WRAP_CONTENT, Design.Space.L))
            addView(skip, lp(WRAP_CONTENT, WRAP_CONTENT, Design.Space.S)) }
        // the line under the card: how far through the tour you are
        tourLine = View(this).apply { pivotX = 0f; background = android.graphics.drawable.GradientDrawable().apply { setColor(Look.PINE); cornerRadius = Design.Space.XS * dp } }
        val track = FrameLayout(this).apply { background = android.graphics.drawable.GradientDrawable().apply { setColor(Design.Veil.LIFT); cornerRadius = Design.Space.XS * dp }
            addView(tourLine, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)) }
        tourEdge = android.graphics.drawable.GradientDrawable().apply { setColor(Look.PANEL); cornerRadius = Design.Corner.XL * dp; setStroke((Design.Size.EDGE * dp).toInt(), Design.Veil.RIM) }
        tourBar = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL
            val pd = (Design.Space.L * dp).toInt(); setPadding(pd, pd, pd, pd)
            background = tourEdge
            addView(row, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(track, LinearLayout.LayoutParams(MATCH_PARENT, (Design.Space.XS * dp).toInt()).apply { topMargin = (Design.Space.M * dp).toInt() })
            visibility = View.GONE; isClickable = true; focusable = View.NOT_FOCUSABLE; translationZ = NOTE_Z * dp }
        return tourBar
    }

    private fun tourStart() {
        popClose()
        tourStep = 0; tourTicked = false; tourPush = 0f; tourReading = false; tourOwed = -1; tourHidden = false; tourAimed = -1; tourSwitched = false
        // R330 (Emre: "i didnt see a second tour tab"): two practice tabs, the tour's and a second one beside it, so switching,
        // moving and closing tabs never touch your own
        if (!onTourPage()) { page.newTab(tourUrl().replace("tour.html", "tour.html?tab=2")); (page as? GeckoPage)?.let { g -> g.newTab(tourUrl()); g.moveTab(g.tabIndex, -1) } }
        tourShow(true)
        Log.i(TAG, "tour: start")
    }
    /** The bar rises in, or sinks away. */
    private fun tourRiseTo(to: Float, alpha: Float, ms: Long, then: (() -> Unit)? = null) {
        tourRiseAnim?.cancel()
        tourRiseAnim = android.animation.ValueAnimator.ofFloat(tourRise, to).apply { duration = ms; interpolator = if (to > 0f) Design.Motion.LEAVE else Design.Motion.ARRIVE
            addUpdateListener { tourRise = it.animatedValue as Float }
            if (then != null) addListener(object : android.animation.AnimatorListenerAdapter() { override fun onAnimationEnd(a: android.animation.Animator) { then() } }); start() }
        tourBar.animate().cancel(); tourBar.animate().alpha(alpha).setDuration(ms).setInterpolator(if (to > 0f) Design.Motion.LEAVE else Design.Motion.ARRIVE).start()
    }
    /** R272 (Emre: "a flicker when i was moving between the steps… new steps just appeared"): the card stays put; only the words
     *  change. The old step slides up and fades, the new one rises in from below, and the card's edge glows Pine for a moment,
     *  so a new step always reads as new. */
    private fun tourWords(count: String?, title: CharSequence, sub: CharSequence, action: CharSequence?, skip: Boolean, first: Boolean = false) {
        val fill = {
            if (count != null) { tourCount.text = count; tourCount.visibility = View.VISIBLE; tourDone.visibility = View.GONE }
            else { tourCount.visibility = View.INVISIBLE; tourDone.visibility = View.VISIBLE }
            tourTitle.setTextColor(Look.TEXT); tourTitle.text = title; tourSub.text = sub
            tourNext.visibility = if (action != null) View.VISIBLE else View.GONE; if (action != null) tourNext.text = action
            tourSkip.visibility = if (skip) View.VISIBLE else View.GONE
        }
        val slide = Design.Space.M * dp
        tourText.animate().cancel()
        if (first) { fill(); tourText.alpha = 1f; tourText.translationY = 0f; return }
        tourText.animate().alpha(0f).translationY(-slide).setDuration(Design.Motion.FAST).setInterpolator(Design.Motion.LEAVE).withEndAction {
            fill(); tourText.translationY = slide
            tourText.animate().alpha(1f).translationY(0f).setDuration(Design.Motion.SLOW).setInterpolator(Design.Motion.ARRIVE).start()
            tourGlow() }.start()
    }
    /** The card's edge glows Pine, then settles back to its quiet rim. */
    private fun tourGlow() {
        android.animation.ValueAnimator.ofObject(android.animation.ArgbEvaluator(), Look.PINE, Design.Veil.RIM).apply { duration = TOUR_GLOW; interpolator = Design.Motion.MOVE
            addUpdateListener { tourEdge.setStroke((Design.Size.EDGE * 2 * dp).toInt(), it.animatedValue as Int) }
            addListener(object : android.animation.AnimatorListenerAdapter() { override fun onAnimationEnd(a: android.animation.Animator) { tourEdge.setStroke((Design.Size.EDGE * dp).toInt(), Design.Veil.RIM) } })
            start() }
    }
    private fun tourShow(first: Boolean = false) {
        val st = tourSteps.getOrNull(tourStep) ?: return
        tourWords("${tourStep + 1} of ${tourSteps.size}", rich(st.title), rich(st.sub), if (st.info) inline.spanned("{SELECT} Next") else null, true, first)
        tourLine.animate().scaleX(tourStep.toFloat() / tourSteps.size).setDuration(Design.Motion.STANDARD).setInterpolator(Design.Motion.ARRIVE).start()
        if (first) { tourLine.scaleX = 0f; tourBar.visibility = View.VISIBLE; tourBar.alpha = 0f; tourRise = Design.Space.XL * dp; tourRiseTo(0f, 1f, Design.Motion.SLOW); tourShownAt = SystemClock.uptimeMillis() }
    }
    /** Reader's own buttons, for the tour bar (they follow one or two columns). */
    private fun tourReaderLine() = rich((if (readerCols == 2) "{LT} {RT} turn the page" else "{RS} scroll") + "   {LB} {RB} text size   {X} " + (if (readerCols == 2) "one column" else "two columns"))
    /** The reader step, second part: you're in Reader; the bar shows its buttons, and B takes you back. */
    private fun tourReader() {
        tourWords("${tourStep + 1} of ${tourSteps.size}", rich("You’re in **Reader** now"), tourReaderLine(), inline.spanned("{B} Back to the page"), false)
    }
    /** Step [n] has been done: it ticks off, and the next one comes. */
    private fun tourDid(n: Int) {
        if (tourStep != n || tourTicked) return
        if (tourHidden) { tourOwed = n; return }
        tourTicked = true; tick(); Log.i(TAG, "tour: step ${n + 1} done")
        tourCount.visibility = View.INVISIBLE; tourDone.visibility = View.VISIBLE; tourNext.visibility = View.GONE
        tourTitle.setTextColor(Look.PINE_TEXT)
        tourDone.scaleX = 0.6f; tourDone.scaleY = 0.6f; tourDone.animate().scaleX(1f).scaleY(1f).setDuration(Design.Motion.STANDARD).setInterpolator(Design.Motion.ARRIVE).start()
        tourLine.animate().scaleX((n + 1f) / tourSteps.size).setDuration(Design.Motion.STANDARD).setInterpolator(Design.Motion.ARRIVE).start()
        tourBar.postDelayed({ if (tourStep == n) tourNext() }, TOUR_TICK)
    }
    private fun tourNext() {
        if (tourStep < 0) return
        if (tourStep >= tourSteps.lastIndex) { tourFinish(); return }
        tourStep++; tourTicked = false; tourPush = 0f; tourReading = false; tourShow()
    }
    private fun tourFinish() {
        tourStep = tourSteps.size; tourTicked = true
        tourWords(null, "You’re all set", rich("Settings  ›  About  ›  **Tour** shows it again"), null, false)
        tourLine.animate().scaleX(1f).setDuration(Design.Motion.STANDARD).start()
        tourBar.postDelayed({ tourEnd() }, TOUR_END)
    }
    /** The tour ends (done or skipped): the bar goes, and the practice page closes if you're still on it. */
    private fun tourEnd() {
        if (tourStep < 0) return
        tourStep = -1; tourReading = false; tourOwed = -1; Log.i(TAG, "tour: end")
        tourRiseTo(Design.Space.XL * dp, 0f, Design.Motion.STANDARD) { if (tourStep < 0) tourBar.visibility = View.GONE }
        val g = page as? GeckoPage ?: return
        // both practice tabs go (the second may already have been closed in the tour)
        for (i in g.tabCount - 1 downTo 0) if (g.tabUrl(i)?.contains("/tour.html") == true && i != g.tabIndex) g.closeTabAt(i, remember = false)
        if (onTourPage()) { g.closeTabAt(g.tabIndex, remember = false); showTabs() }
    }
    /** Every frame: the bar steps aside for the menu and the other panels, sits above a note, and watches for the step's action. */
    private var tourFrameAt = 0L
    private fun tourFrame(panelUp: Boolean, now: Long) {
        val dt = if (tourFrameAt == 0L) 0f else ((now - tourFrameAt) / 1000f).coerceIn(0f, 0.05f); tourFrameAt = now
        if (tourStep < 0 || !::tourBar.isInitialized) return
        val hide = panelUp || pop != null || quick.visibility == View.VISIBLE
        if (tourBar.visibility != View.GONE) {
            if (hide && !tourHidden) { tourHidden = true; tourBar.visibility = View.INVISIBLE }
            else if (!hide && tourHidden) { tourHidden = false; tourBar.visibility = View.VISIBLE; tourShownAt = now
                tourBar.animate().cancel(); tourBar.alpha = 0f; tourBar.animate().alpha(1f).setDuration(Design.Motion.STANDARD).setInterpolator(Design.Motion.ARRIVE).start() }
        }
        val above = (if (::noteBar.isInitialized && noteBar.visibility == View.VISIBLE && noteHost.alpha > 0.05f) noteBar.height + Design.Space.M * dp else 0f) + hints.height
        tourBar.translationY = tourRise - above
        // a step done while the bar was hidden ticks off a moment after it's back
        if (!hide && tourOwed >= 0 && now - tourShownAt > TOUR_OWED) { val n = tourOwed; tourOwed = -1; tourDid(n) }
        val n = tourStep
        when (tourSteps.getOrNull(n)?.id) {
            "move" -> if (!hide && hypot(lx, ly) > 0.5f) { tourPush += dt; if (tourPush > 0.35f) tourDid(n) }
            "hold" -> if (pop?.kind == "link" || pop?.kind == "media") tourDid(n)
            "search" -> if (quick.visibility == View.VISIBLE) tourDid(n)
            "switch" -> if (tourSwitched && onTourPage() && page.url?.contains("tab=2") != true) tourDid(n)
            "reader" -> if (!tourTicked) { if (!tourReading && inReader() && !hide) { tourReading = true; tourReader() } else if (tourReading && !inReader()) { tourReading = false; tourDid(n) } }
            "private" -> if ((shelf.visibility == View.VISIBLE && menuPrivate) || (page as? GeckoPage)?.isPrivate == true) tourDid(n)
        }
        // the menu just opened on the Reader step: Reader is already chosen
        if (shelf.visibility == View.VISIBLE && tourAimed != n && tourSteps.getOrNull(n)?.id == "reader" && ::rdChip.isInitialized && rdChip.visibility == View.VISIBLE) { tourAimed = n; choose(rdChip) }
    }
    /** During the tour: Select goes on from a step you only read, and B on the practice page ends the tour. */
    private fun tourKey(code: Int, down: Boolean): Boolean {
        if (!down) { if (tourAte == code) { tourAte = 0; return true }; return false }
        if (code == KeyEvent.KEYCODE_BUTTON_SELECT && tourSteps.getOrNull(tourStep)?.info == true && !tourTicked && notes.shown?.question != true) { tourAte = code; tourDid(tourStep); return true }
        if ((code == KeyEvent.KEYCODE_BUTTON_B || code == KeyEvent.KEYCODE_BACK) && onTourPage() && !tourReading && pop == null && quick.visibility != View.VISIBLE && shelf.visibility != View.VISIBLE) { tourAte = code; tick(); tourEnd(); return true }
        return false
    }

    /** R221-C: once, on the first start after a new install: "Used Thimble before?" Restore opens the file picker. */
    private fun firstStart(force: Boolean = false) {
        val bk = getSharedPreferences("backup", MODE_PRIVATE)
        if (!force && bk.getBoolean("welcomed", false)) return
        val found = try { Backup.list(this).isNotEmpty() } catch (_: Exception) { false }
        Log.i(TAG, "first start: backup on this device=$found")
        if (found) { welcomeBack(force); return }
        bk.edit().putBoolean("welcomed", true).apply()
        if (shelf.visibility != View.VISIBLE && pop == null) showWelcome()
    }
    private fun welcomeBack(force: Boolean = false) {
        val bk = getSharedPreferences("backup", MODE_PRIVATE)
        if (!force && bk.getBoolean("welcomed", false)) return
        bk.edit().putBoolean("welcomed", true).apply()
        postNote(Note("bk-welcome", "thimble", "Used Thimble before?", "Bring back your tabs and settings", question = true, yes = "Restore", no = "Not now", glyph = Glyph.BACKUP, ms = 12_000L) { yes ->
            if (yes) { val mine = Backup.list(this).firstOrNull(); if (mine != null) restoreOpen(mine.uri) else pickBackupFile() }
            else cover.postDelayed({ if (shelf.visibility != View.VISIBLE && pop == null) showWelcome() }, Design.Motion.SLOW) })
    }

    /** R151: B leaves Settings the way you came in: to the menu if it opened from there, to the page if it opened with a held Y. */
    private var settingsFromMenu = false
    private fun openSettings(fromMenu: Boolean = false) {
        settingsFromMenu = fromMenu
        letGo(); keyDir = null; keyTap = null; heldDir = null
        settings.show(settings.section)
        page.view.isFocusable = false
        overlay.visibility = View.INVISIBLE
        settings.visibility = View.VISIBLE
        settingsList()
    }

    /** R127: the list of sections on the left has the focus; up and down pick a section and show it at once. */
    private fun settingsList() { choose(settings.tab()); settings.zoneChanged(); hints.show("settings-list") }

    /** Into the section's settings, on its first row. */
    private fun settingsEnter() { settings.rows.firstOrNull()?.let { choose(it); settings.zoneChanged(); settingsHints() } }
    /** R223: on a button row the strip names what A does there ("Save", "Choose"), not "Switch". */
    private fun settingsHints() { val f = settings.findFocus()
        hints.show(when { settings.isTab(f) -> "settings-list"; (f?.tag as? SettingsPage.Item)?.kind == SettingsPage.ACTION -> Prompts.act((f.tag as SettingsPage.Item).value, settings.groupStarts.isNotEmpty()); else -> if (settings.groupStarts.isEmpty()) "settings" else "settings-groups" }) }

    /** [toMenu] (B): back to the menu, on the Settings button. Y closes everything. */
    private fun closeSettings(toMenu: Boolean = false) {
        settings.visibility = View.GONE
        if (Pad.apply()) badgesChanged()
        if (toMenu) { backToMenu("settings"); return }
        overlay.visibility = View.VISIBLE
        hints.show("page")
        pageTakesFocus(); page.view.requestFocus()      // R154: nothing lit until you reach for it
    }
    /**
     * R136: B steps back out of History or Settings to the menu, on the button you came from: the menu is where you left it.
     * Y always closes everything. Both open in the same frame, so the page never shows in between.
     */
    private fun backToMenu(tag: String) {
        openShelf()
        (shelf.findViewWithTag<View>(tag))?.let { choose(it) }
    }

    /** R279: back in Settings on the row [key] once the screen is built again and the launch cover has gone (Pure black). */
    private fun settingsAgainAt(key: String, tries: Int = 0) {
        if (cover.visibility == View.VISIBLE && tries < 60) { stageHost.postDelayed({ settingsAgainAt(key, tries + 1) }, 100L); return }
        val sec = settings.sectionOf(key); if (sec < 0) return
        openSettings(); settings.show(sec); settings.zoneChanged()
        settings.rowOf(key)?.let { settingsLand(it) }
    }

    private fun settingsSection(step: Int) {
        // R223 (Emre: "loops up and down like the rest of the app"): a fresh press comes round from the last section to the
        // first and back; a held D-pad stops at the end, so holding never spins round
        val all = settings.sections.size
        val n = (settings.section + step).let { if (it in 0 until all) it else if (stepRepeat) it.coerceIn(0, all - 1) else (it + all) % all }
        if (n == settings.section) return
        val inList = settings.isTab(settings.findFocus())
        settings.show(n); if (inList) choose(settings.tab()) else settings.rows.firstOrNull()?.let { choose(it) }; settings.zoneChanged(); settingsHints(); tick()
    }

    private fun settingsMove(d: Dir) {
        val f = settings.findFocus() ?: run { settingsList(); return }
        if (settings.isTab(f)) {
            // in the list: up and down change section (shown at once), right goes into it
            if (d.dx > 0) { if (!stepRepeat) { settingsEnter(); holdCrossed = true } } else if (d.dy != 0) settingsSection(d.dy)
            return
        }
        // R139 (Emre): inside a section left and right change the chosen row at once; B goes back to the sections
        if (d.dx != 0) { if (settings.step(f, d.dx)) tick(); return }
        // R223: the rows come round too, like every list in Thimble (a fresh press; holding stops at the end)
        val i = settings.rows.indexOf(f); val n = settings.rows.size
        val j = (i + d.dy).let { if (it in 0 until n) it else if (stepRepeat) -1 else (it + n) % n }
        settings.rows.getOrNull(j)?.let { settingsLand(it) }
    }

    /** R223: lands on a Settings row and brings it into sight with a little room round it; a group's first row brings its heading too. */
    private fun settingsLand(row: View) {
        choose(row, true)
        val head = settings.headingOver(row)?.let { it.height + (Design.Space.S * dp).toInt() } ?: 0
        row.requestRectangleOnScreen(android.graphics.Rect(0, -(Design.Space.XL * dp).toInt() - head, row.width, row.height + (Design.Space.XL * dp).toInt()))
        settingsHints()
    }

    /** R223 (Emre: "allow triggers to jump inside the categories to the next sub category", R223 "Next group of rows"). */
    private fun settingsJump(step: Int) {
        val f = settings.findFocus() ?: return
        if (settings.isTab(f)) return                      // in the section list LB and RB change section; the triggers wait
        settings.jump(f, step)?.let { settingsLand(it); tick(); snd(Sounds.Cue.SECTION) }
    }

    private fun dayName(at: Long): String {
        val cal = java.util.Calendar.getInstance(); val today = cal.apply { timeInMillis = System.currentTimeMillis(); set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0) }.timeInMillis
        return when {
            at >= today -> "Today"
            at >= today - 86_400_000L -> "Yesterday"
            at >= today - 6 * 86_400_000L -> java.text.SimpleDateFormat("EEEE", java.util.Locale.UK).format(java.util.Date(at))
            else -> java.text.SimpleDateFormat("EEEE d MMMM", java.util.Locale.UK).format(java.util.Date(at))
        }
    }

    private val histOpenGroups = HashSet<String>()
    /** R110: picking several, the way every list does it. Hold A (or a long press) starts it and ticks that row; from then on
     *  every row shows a tick box and A alone ticks or unticks. The top bar says how many and what you can do with them. */
    private var histSelecting = false
    private val histPicked = LinkedHashSet<Long>()        // the ids of the ticked pages, in the order they were ticked
    private class HistItem(val view: View, val ids: List<Long>, val check: CheckMark, val slot: View)
    private val histItems = ArrayList<HistItem>()
    private val histClosedRows = ArrayList<View>()
    private var histSlotT = 0f                            // how far the tick boxes have slid in, 0..1
    private var histSlotSeen: List<HistItem> = emptyList()   // the rows on screen, which slide; the others are set at once
    private val histSlotW get() = (SLOT_W * dp).toInt()
    private val histTmp = android.graphics.Rect()

    private fun sheet() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; val p = (SHEET_IN * dp).toInt(); setPadding(p, p, p, p)
        background = android.graphics.drawable.GradientDrawable().apply { setColor(Look.SURFACE); cornerRadius = Design.Corner.L * dp }
    }
    private fun pathOf(u: String): String = try { android.net.Uri.parse(u).let { (it.path ?: "") + (it.query?.let { q -> "?$q" } ?: "") }.ifBlank { "/" } } catch (_: Exception) { u }

    /**
     * One history row (R110). Everything has a fixed place, left to right, so the eye never has to hunt:
     * tick box (only while picking) · icon · the title over one quiet line · the time, in its own column · a slot only a folder fills, with its arrow.
     */
    private fun histEntry(tag: String, host: String, title: String, sub: String, time: String, ids: List<Long>, folder: Boolean, open: Boolean, child: Boolean, act: () -> Unit): LinearLayout {
        val check = CheckMark(this)
        val slot = FrameLayout(this).apply { addView(check, FrameLayout.LayoutParams((Design.Size.ICON_S * dp).toInt(), (Design.Size.ICON_S * dp).toInt(), Gravity.CENTER_VERTICAL or Gravity.START)); check.alpha = if (histSelecting) 1f else 0f }
        val row = LinearLayout(this)
        row.apply {
            this.tag = tag; isFocusable = true; isClickable = true; defaultFocusHighlightEnabled = false
            // R220: corner 12 inside the sheet's 16; 12 in at the sides (the end was 10); at least a row high (56; were 58 and 54)
            background = Look.row(dp, ROW_CORNER)
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            (if (child) 0 else (Design.Space.S * dp).toInt()).let { v -> setPadding((Design.Space.M * dp).toInt(), v, (Design.Space.M * dp).toInt(), v) }; minimumHeight = (Design.Size.ROW * dp).toInt()
            setOnClickListener { if (histSelecting) histToggle(row) else act() }
            setOnLongClickListener { choose(row); if (histSelecting) histToggle(row) else histMenuOpen(row); true }
            addView(slot, LinearLayout.LayoutParams(if (histSelecting) histSlotW else 0, (Design.Size.ICON_S * dp).toInt()))
            // a page inside a folder sits in from the edge, on a thin line that runs down the folder's pages
            // R220: the line runs under the middle of the folder's icon box, and the page's own icon starts one box in
            if (child) addView(View(this@MainActivity).apply { setBackgroundColor(Design.Veil.RIM) }, LinearLayout.LayoutParams((Design.Size.RING_S * dp).toInt(), MATCH_PARENT).apply {
                marginStart = ((ICON_BOX - Design.Size.RING_S) * dp / 2f).toInt(); marginEnd = ((ICON_BOX - Design.Size.RING_S) * dp / 2f).toInt() })
            addView(FrameLayout(this@MainActivity).apply {
                if (folder) addView(StackBack(this@MainActivity), FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
                addView(SiteIconView(this@MainActivity, host), FrameLayout.LayoutParams((Design.Size.ICON * dp).toInt(), (Design.Size.ICON * dp).toInt(), (if (folder) Gravity.BOTTOM else Gravity.CENTER_VERTICAL) or Gravity.START))
            }, LinearLayout.LayoutParams((ICON_BOX * dp).toInt(), (ICON_BOX * dp).toInt()))
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                addView(text(title, if (child) Design.Type.BODY else Design.Type.TITLE, Look.TEXT, true)); addView(text(sub, Design.Type.BODY, Look.MUTED), lp(MATCH_PARENT, WRAP_CONTENT, 0f, Design.Space.XS))
            }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = (Design.Space.M * dp).toInt() })
            // the time: one column, the same width on every row (and the same as Downloads'), digits that line up under each other
            addView(text(time, Design.Type.BODY, Look.MUTED).apply { gravity = Gravity.END; fontFeatureSettings = "tnum" }, LinearLayout.LayoutParams((TIME_W * dp).toInt(), WRAP_CONTENT).apply { marginStart = (Design.Space.L * dp).toInt() })
            // the last slot is the folder's arrow, in its own round button; on a plain page it stays empty, so the times still line up
            addView(FrameLayout(this@MainActivity).apply {
                if (folder) {
                    background = android.graphics.drawable.GradientDrawable().apply { shape = android.graphics.drawable.GradientDrawable.OVAL; setColor(Look.RAISED) }
                    addView(Glyph(this@MainActivity, Glyph.CHEVRON).apply { color = Look.TEXT; rotation = if (open) 90f else 0f }, FrameLayout.LayoutParams((Design.Size.ICON_XS * dp).toInt(), (Design.Size.ICON_XS * dp).toInt(), Gravity.CENTER))
                }
            }, LinearLayout.LayoutParams((FOLD_BTN * dp).toInt(), (FOLD_BTN * dp).toInt()).apply { marginStart = (Design.Space.M * dp).toInt() })
        }
        histItems.add(HistItem(row, ids, check, slot)); histRows.add(row)
        return row
    }

    private fun closedRow(tag: String, host: String, title: String, sub: String, act: () -> Unit) = LinearLayout(this).apply {
        this.tag = tag; isFocusable = !histSelecting; isClickable = !histSelecting; defaultFocusHighlightEnabled = false
        // R220: built like a History row (56 high, 16 and 14 words), so the two columns read as one list
        background = Look.row(dp, ROW_CORNER); setOnClickListener { act() }
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        setPadding((Design.Space.M * dp).toInt(), (Design.Space.S * dp).toInt(), (Design.Space.M * dp).toInt(), (Design.Space.S * dp).toInt()); minimumHeight = (Design.Size.ROW * dp).toInt()
        addView(FrameLayout(this@MainActivity).apply { addView(SiteIconView(this@MainActivity, host), FrameLayout.LayoutParams((Design.Size.ICON * dp).toInt(), (Design.Size.ICON * dp).toInt(), Gravity.CENTER_VERTICAL or Gravity.START)) },
            LinearLayout.LayoutParams((ICON_BOX * dp).toInt(), (ICON_BOX * dp).toInt()))
        addView(LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.VERTICAL
            addView(text(title, Design.Type.TITLE, Look.TEXT, true)); addView(text(sub, Design.Type.BODY, Look.MUTED), lp(MATCH_PARENT, WRAP_CONTENT, 0f, Design.Space.XS))
        }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = (Design.Space.M * dp).toInt() })
    }

    /** A day's heading: its name, and the date next to it in a quieter voice. */
    private fun dayHead(day: String, at: Long) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        addView(text(day, Design.Type.BODY, Look.TEXT, true))
        val date = java.text.SimpleDateFormat("d MMMM", java.util.Locale.UK).format(java.util.Date(at))
        if (!day.contains(date)) addView(text(date, Design.Type.BODY, Look.MUTED), lp(WRAP_CONTENT, WRAP_CONTENT, Design.Space.S))
    }

    private fun fillHistory(keepTag: String? = null) {
        val g = page as? GeckoPage
        // what was chosen before the list is rebuilt: afterwards something in the list is always chosen again (R110 hard rule)
        val had = hist.findFocus(); val hadTag = had?.tag as? String; val hadIndex = histRows.indexOf(had); val onSearch = had === histSearch
        if (hist.hasFocus()) park()
        histSlotT = if (histSelecting) 1f else 0f; histSlotSeen = emptyList()
        histClosed.removeAllViews(); histClosedRows.clear()
        histClosed.addView(text("Recently closed", Design.Type.BODY, Look.TEXT, true), lp(MATCH_PARENT, WRAP_CONTENT, LIST_IN, 0f))
        // R264: a closed blank tab (no address, no name) showed as an empty row with only Thimble's mark: nothing to go back to, so it's left out
        val closed = g?.closed?.reversed()?.filter { isStart(it.url) || hostOf(it.url).isNotEmpty() || it.title.isNotBlank() }?.take(10) ?: emptyList()
        if (closed.isEmpty()) histClosed.addView(text("Tabs you close wait here.", Design.Type.BODY, Look.MUTED), lp(MATCH_PARENT, WRAP_CONTENT, LIST_IN, Design.Space.M))
        else {
            val box = sheet(); histClosed.addView(box, lp(MATCH_PARENT, WRAP_CONTENT, 0f, Design.Space.S))
            closed.forEachIndexed { i, c ->
                val host = if (isStart(c.url)) "" else hostOf(c.url)
                val row = closedRow("closed$i", host, if (isStart(c.url)) "Start page" else c.title.ifBlank { host }, host.ifEmpty { "Thimble" }) { closeHistory(); g?.let { reopenTab(it, c) } }
                box.addView(row, lp(MATCH_PARENT, WRAP_CONTENT, 0f, if (i == 0) 0f else ROW_GAP)); histClosedRows.add(row)
            }
        }
        histList.removeAllViews(); histRows.clear(); histDayStart.clear(); histItems.clear()
        val searching = histSearch.text.isNotBlank()
        val visits = history.list(histSearch.text.toString(), 600)
        if (visits.isEmpty()) histList.addView(text(if (!searching) "Pages you open show up here." else "Nothing matches.", Design.Type.BODY, Look.MUTED), lp(MATCH_PARENT, WRAP_CONTENT, LIST_IN, Design.Space.S))
        val clock = java.text.SimpleDateFormat("HH:mm", java.util.Locale.UK)
        fun at(v: History.Visit) = clock.format(java.util.Date(v.at))
        var firstDay = true
        visits.groupBy { dayName(it.at) }.forEach { (day, list) ->
            histDayStart.add(histRows.size)
            histList.addView(dayHead(day, list[0].at), lp(MATCH_PARENT, WRAP_CONTENT, LIST_IN, if (firstDay) 0f else Design.Space.XL)); firstDay = false
            // one sheet per day: the rows inside it are flat, so only the words, the chosen row and the ticked rows stand out
            val box = sheet(); histList.addView(box, lp(MATCH_PARENT, WRAP_CONTENT, 0f, Design.Space.S))
            fun put(v: View) = box.addView(v, lp(MATCH_PARENT, WRAP_CONTENT, 0f, if (box.childCount == 0) 0f else ROW_GAP))
            // R109: only pages opened one after another on one site fold together, so the list stays in true time order
            var k = 0
            while (k < list.size) {
                var e = k; while (e + 1 < list.size && list[e + 1].host == list[k].host) e++
                val run = list.subList(k, e + 1); val v = run[0]
                if (run.size < 3 || searching) run.forEach { p -> put(histEntry("h${p.id}", p.host, p.title.ifBlank { p.url }, p.host, at(p), listOf(p.id), false, false, false) { closeHistory(); page.load(p.url) }) }
                else {
                    val key = "g$day|${v.host}|${v.id}"; val open = key in histOpenGroups
                    put(histEntry(key, v.host, v.host, "${run.size} pages  ·  from ${at(run.last())}", at(v), run.map { it.id }, true, open, false) {
                        if (key in histOpenGroups) histOpenGroups.remove(key) else histOpenGroups.add(key); fillHistory(key) })
                    if (open) run.forEach { p -> put(histEntry("h${p.id}", p.host, p.title.ifBlank { p.url }, pathOf(p.url), at(p), listOf(p.id), false, false, true) { closeHistory(); page.load(p.url) }) }
                }
                k = e + 1
            }
        }
        histPicked.retainAll(histItems.flatMap { it.ids }.toSet())
        if (histSelecting && histPicked.isEmpty()) histSelect(false) else histRefreshPicks()
        // something in the list is chosen again, always: the row asked for, else the one that was chosen, else its neighbour
        if (hist.visibility == View.VISIBLE && !onSearch) {
            val all = histRows + histClosedRows
            val next = all.firstOrNull { it.tag == (keepTag ?: hadTag) && it.isFocusable } ?: all.firstOrNull { it.tag == hadTag && it.isFocusable }
                ?: histRows.getOrNull(hadIndex.coerceIn(0, max(0, histRows.size - 1))) ?: histClosedRows.firstOrNull { it.isFocusable } ?: histSearch
            if (!(next.requestFocusFromTouch() || next.requestFocus())) histSearch.requestFocus()
        }
    }

    private fun openHistory() {
        letGo(); keyDir = null; keyTap = null; heldDir = null
        histSearch.setText(""); histResetSelect()
        fillHistory()
        page.view.isFocusable = false
        overlay.visibility = View.INVISIBLE
        hist.visibility = View.VISIBLE
        hints.show("history")
        (histRows.firstOrNull() ?: histSearch).let { choose(it) }
        histScroll.scrollTo(0, 0)
    }

    private fun closeHistory(toMenu: Boolean = false) {
        popClose()
        getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(histSearch.windowToken, 0)
        hist.visibility = View.GONE
        endNotesOf("hist-")
        histResetSelect()
        if (toMenu) { backToMenu("history"); return }
        overlay.visibility = View.VISIBLE
        hints.show("page")
        pageTakesFocus(); page.view.requestFocus()      // R154: nothing lit until you reach for it
    }

    /** Picking is off and everything about it is back to rest, with no animation: used when History opens or closes. */
    private fun histResetSelect() {
        histSlotT = 0f; histSlotSeen = emptyList(); histSelecting = false; histPicked.clear(); histXAt = 0L; histADownAt = 0L
        histBar.animate().cancel(); histSearch.animate().cancel(); histLeft.animate().cancel()
        histBar.visibility = View.INVISIBLE; histBar.alpha = 0f; histSearch.visibility = View.VISIBLE; histSearch.alpha = 1f; histLeft.alpha = 1f
        histSearch.isFocusable = true; histSearch.isFocusableInTouchMode = true
    }

    /** Starts or ends picking. The top bar swaps in the same box, the tick boxes slide in from the left (130 ms), nothing else moves. */
    private fun histSelect(on: Boolean) {
        if (!on) histPicked.clear()
        if (histSelecting == on) { histRefreshPicks(); return }
        histSelecting = on
        histBar.animate().cancel(); histSearch.animate().cancel()
        if (on) {
            histBar.visibility = View.VISIBLE; histBar.animate().alpha(1f).setDuration(Design.Motion.FAST).start()
            histSearch.animate().alpha(0f).setDuration(Design.Motion.FAST).withEndAction { if (histSelecting) histSearch.visibility = View.INVISIBLE }.start()
        } else {
            histSearch.visibility = View.VISIBLE; histSearch.animate().alpha(1f).setDuration(Design.Motion.FAST).start()
            histBar.animate().alpha(0f).setDuration(Design.Motion.FAST).withEndAction { if (!histSelecting) histBar.visibility = View.INVISIBLE }.start()
        }
        histSearch.isFocusable = !on; histSearch.isFocusableInTouchMode = !on
        // the closed tabs can't be picked: they step back while picking
        histLeft.animate().alpha(if (on) 0.35f else 1f).setDuration(Design.Motion.FAST).start()
        histClosedRows.forEach { it.isFocusable = !on; it.isClickable = !on }
        // the rows on screen slide (histSlotStep, every frame); the rest are simply set, so a long list costs nothing
        val seen = histItems.filter { it.view.getGlobalVisibleRect(histTmp) }
        val end = if (on) 1f else 0f
        histItems.forEach { if (it !in seen) { it.slot.layoutParams.width = (histSlotW * end).roundToInt(); it.slot.requestLayout(); it.check.alpha = end } }
        histSlotSeen = seen
        hints.show(if (on) "pick" else "history")
        histRefreshPicks()
    }

    /** Every frame while History is open: the tick boxes slide in or out over 130 ms, quick at first and settling. */
    private fun histSlotStep(dt: Float) {
        val goal = if (histSelecting) 1f else 0f
        if (histSlotT == goal) return
        histSlotT = if (calm) goal else if (goal > histSlotT) min(1f, histSlotT + dt / 0.13f) else max(0f, histSlotT - dt / 0.13f)
        val f = if (histSelecting) 1f - (1f - histSlotT) * (1f - histSlotT) else histSlotT * histSlotT
        histSlotSeen.forEach { it.slot.layoutParams.width = (histSlotW * f).roundToInt(); it.slot.requestLayout(); it.check.alpha = f }
        if (histSlotT == goal) histSlotSeen = emptyList()
    }

    /** Ticks or unticks the row; on a folder, all of its pages. Unticking the last one ends picking, the way every list does it. */
    private fun histToggle(v: View?) {
        val it = histItems.firstOrNull { it.view === v } ?: return
        if (it.ids.all { id -> id in histPicked }) { histPicked.removeAll(it.ids.toSet()); snd(Sounds.Cue.UNPICK) } else { histPicked.addAll(it.ids); snd(Sounds.Cue.PICK) }
        tick()
        if (histPicked.isEmpty()) histSelect(false) else histRefreshPicks()
    }

    /** Shows what is ticked, in place: no row is rebuilt, so nothing flickers or jumps. */
    private fun histRefreshPicks() {
        for (it in histItems) {
            val n = it.ids.count { id -> id in histPicked }
            it.check.state = if (n == 0) 0 else if (n == it.ids.size) 1 else 2
            it.view.isActivated = n > 0 && n == it.ids.size
        }
        histCount.text = if (histPicked.size == 1) "1 page selected" else "${histPicked.size} pages selected"
    }

    /** Up and down move along a column; left and right go between the closed tabs and the history, to the nearest row. */
    private fun histMove(d: Dir) {
        val f = hist.findFocus()
        val left = histClosedRows.filter { it.isFocusable }
        val col = when { f === histSearch -> null; left.contains(f) -> left; else -> histRows }
        if (f == null || (f !== histSearch && f !in left && f !in histRows)) { (histRows.firstOrNull() ?: histSearch).let { choose(it) }; return }
        if (col == null) { if (d == Dir.DOWN) (histRows.firstOrNull() ?: left.firstOrNull())?.let { choose(it) }; return }
        val i = col.indexOf(f)
        when (d) {
            Dir.UP -> if (i > 0) choose(col[i - 1], true) else if (!histSelecting) choose(histSearch, true)
            Dir.DOWN -> col.getOrNull(i + 1)?.let { choose(it, true) }
            Dir.LEFT, Dir.RIGHT -> {
                val other = if (col === histRows) left else histRows
                if ((d == Dir.LEFT) != (col === histRows) || stepRepeat) return
                val loc = IntArray(2); f.getLocationOnScreen(loc); val y = loc[1]
                other.minByOrNull { v -> v.getLocationOnScreen(loc); abs(loc[1] - y) }?.let { choose(it, true) }
            }
        }
    }

    private fun histJumpDay(step: Int) {
        val f = hist.findFocus(); val i = histRows.indexOf(f)
        if (histDayStart.isEmpty()) return
        val cur = histDayStart.indexOfLast { it <= max(0, i) }
        histDayStart.getOrNull((cur + step).coerceIn(0, histDayStart.size - 1))?.let { histRows.getOrNull(it)?.let { v -> choose(v) } }
    }

    /** R151: hold A on a history row: the same menu as everywhere else. A site's folder gets what makes sense for all its pages. */
    private fun histMenuOpen(f: View?) {
        val item = histItems.firstOrNull { it.view === f } ?: return
        val folder = (item.view.tag as? String)?.startsWith("g") == true
        val v = if (folder) null else history.list("", 5000).firstOrNull { it.id == item.ids.firstOrNull() }
        val acts = ArrayList<PopAct>()
        if (v != null) {
            acts += PopAct(Glyph.NEWTAB, "Open in a new tab") { closeHistory(); openTab(v.url) }
            acts += PopAct(Glyph.LINK, "Copy link") { copyText(v.url, "Link copied") }
            acts += PopAct(Glyph.SHARE, "Share") { shareText(v.url) }
        }
        acts += PopAct(Glyph.PICK, "Select several") { histSelect(true); histToggle(item.view) }
        acts += PopAct(Glyph.TRASH, if (folder) "Remove these pages" else "Remove from History", danger = true) { histRemove() }
        popOpen("hist", item.view, null, acts, rectIn(item.view), PopAt.RIGHT_END, minTop = rectIn(histScroll).top) { if (hist.visibility == View.VISIBLE && !histSelecting) hints.show("history") }
    }

    private fun histOpen(newTab: Boolean) {
        val f = hist.findFocus() ?: return
        val id = (f.tag as? String)?.removePrefix("h")?.toLongOrNull() ?: run { f.performClick(); return }
        val v = history.list(histSearch.text.toString(), 2000).firstOrNull { it.id == id } ?: return
        closeHistory()
        if (newTab) { if (page.newTab(v.url)) showTabs() else page.load(v.url) } else page.load(v.url)
    }

    /** Hold X on a history row: it leaves your history; on a site's folder all of its pages go (R108, H2). Either way, Select undoes it. */
    private fun histRemove() {
        val it = histItems.firstOrNull { it.view === hist.findFocus() } ?: return
        histRemoveIds(it.ids.toSet(), (it.view.tag as? String)?.takeIf { t -> t.startsWith("g") }?.split("|")?.getOrNull(1), it.view.tag as? String)
    }

    /** Hold X while picking: every ticked page leaves your history. Select undoes it. */
    private fun histRemovePicked() { if (histPicked.isNotEmpty()) { val ids = histPicked.toSet(); histSelect(false); histRemoveIds(ids, null, null) } }

    private fun histRemoveIds(ids: Set<Long>, site: String?, backTo: String?) {
        val gone = history.list("", 5000).filter { it.id in ids }
        if (gone.isEmpty()) return
        gone.forEach { history.remove(it.id) }
        // R366: a page you take out of History leaves the start page's cards too; Undo brings both back
        val goneUrls = gone.map { it.url }.toSet(); val recentBefore = getSharedPreferences("recent", MODE_PRIVATE).getString("list", "[]")
        recent().filter { it.first !in goneUrls }.let { keep -> if (keep.size != recent().size) { val a = org.json.JSONArray(); keep.forEach { (k, t) -> a.put(JSONObject().put("u", k).put("t", t)) }
            getSharedPreferences("recent", MODE_PRIVATE).edit().putString("list", a.toString()).apply() } }
        val title = if (gone.size == 1) "Removed 1 page" else "Removed ${gone.size} pages"
        postNote(Note("hist-gone", "${SystemClock.uptimeMillis()}", title, site ?: gone.maxByOrNull { it.at }!!.let { it.host.ifBlank { it.title } }, question = true, yes = "Undo", no = "Keep removed", oneTap = true, glyph = Glyph.HISTORY) { yes ->
            if (yes) { history.restore(gone); getSharedPreferences("recent", MODE_PRIVATE).edit().putString("list", recentBefore).apply(); if (hist.visibility == View.VISIBLE) fillHistory(backTo ?: "h${gone.maxByOrNull { it.at }?.id}") } })      // undo: back where you were, on what came back
        fillHistory()
    }

    /** X while picking: the ticked pages open in tabs behind this one, in the order you ticked them. */
    private fun histOpenPicked() {
        val g = page as? GeckoPage ?: return
        val all = history.list("", 5000).associateBy { it.id }
        val names = all.values.associate { it.url to it.title }
        val urls = histPicked.mapNotNull { all[it]?.url }.distinct()
        if (urls.isEmpty()) return
        val some = urls.take(12)          // a dozen at once is plenty: more would only slow the handheld down
        closeHistory()
        some.forEach { g.openInBackground(it, names[it] ?: "") }
        pill.showTabs(tabList(g), secAt(g))
        postNote(Note("info", "${SystemClock.uptimeMillis()}", if (some.size == 1) "Opened 1 tab" else "Opened ${some.size} tabs", if (some.size < urls.size) "The first ${some.size} of ${urls.size}  ·  {LB RB} to go through them" else "{LB RB} to go through them"))
    }

    private lateinit var quickScrim: View
    private lateinit var quickBlur: android.widget.ImageView
    private var quickBlurSeq = 0
    /** R323: the blur behind quick search. One picture of the page is taken as it opens and kept at a quarter of its size
     *  (about half a megabyte, the full picture is let go at once); the GPU softens it once and it is shown over the page under the
     *  dark veil. Nothing runs while it is open, and closing lets the picture go. The engine draws on its own surface, which
     *  a view effect can't reach, hence the one picture. */
    private fun quickBlurIn() {
        val g = page as? GeckoPage ?: return
        if (Build.VERSION.SDK_INT < 31 || (::settings.isInitialized && settings.visibility == View.VISIBLE)) return
        val seq = ++quickBlurSeq; val t0 = SystemClock.uptimeMillis()
        g.snapshot { full ->
            if (full == null || seq != quickBlurSeq || quick.visibility != View.VISIBLE) { full?.recycle(); return@snapshot }
            val small = android.graphics.Bitmap.createScaledBitmap(full, (full.width / 4).coerceAtLeast(1), (full.height / 4).coerceAtLeast(1), true)
            if (small !== full) full.recycle()
            quickBlur.setImageBitmap(small)
            if (Lab.on) Log.i(TAG, "quick blur ready in ${SystemClock.uptimeMillis() - t0} ms (${small.width}x${small.height})")
            quickBlur.setRenderEffect(android.graphics.RenderEffect.createBlurEffect(QUICK_BLUR * dp, QUICK_BLUR * dp, android.graphics.Shader.TileMode.CLAMP))
            quickBlur.animate().cancel(); quickBlur.alpha = 0f; quickBlur.visibility = View.VISIBLE
            quickBlur.animate().alpha(1f).setDuration(if (calm) 0 else 140).start()
        }
    }
    private fun quickBlurOut() {
        quickBlurSeq++
        if (!::quickBlur.isInitialized || quickBlur.visibility != View.VISIBLE) return
        quickBlur.animate().cancel(); quickBlur.visibility = View.GONE; quickBlur.alpha = 0f
        quickBlur.setRenderEffect(null); quickBlur.setImageDrawable(null)
    }
    private lateinit var quickChip: TextView
    private lateinit var quickFindMark: View
    /** R156: quick search opened from the menu's Find button: it only looks on the page. */
    private var quickFind = false
    /** R236: quick search's box takes a name instead (a new group, or renaming one): Enter hands the words here. */
    private var quickName: ((String) -> Unit)? = null
    // R244: a page's own question (prompt, a sign-in) uses the same box: B answers "cancel", an empty answer counts, and the
    // question itself shows in a pill above the box
    private var quickNameCancel: (() -> Unit)? = null
    private var quickNameEmpty = false
    private var quickAskText = ""
    private lateinit var quickAsk: LinearLayout
    private lateinit var quickAskLabel: TextView
    private var filesDone: ((List<android.net.Uri>?) -> Unit)? = null
    private var quickNameHint = ""
    private var quickHits = 0
    private val quickFindRun = Runnable {
        val g = page as? GeckoPage; val t = quickBox.text.toString().trim()
        if (g == null || t.length < 2 || isStart(page.url)) { quickHits = 0; g?.findClear(); quickChipShow(); return@Runnable }
        g.findMode(true)
        g.find(t) { _, total -> if (quickBox.text.toString().trim() == t && quick.visibility == View.VISIBLE) { quickHits = total; quickChipShow()
            if (total > 0) page.call("FIND_UNSELECT", "", null) } }     // R159: the page keeps the highlights but no selection, so no handles
    }
    // R157 (Emre: searching the page from quick search "needs to be made much more obvious"): two labelled choices sit right above
    // the bar the whole time it's open: the search engine with Enter, and this page with B, and how often your words are on it.
    private lateinit var quickOpts: LinearLayout
    private lateinit var optWeb: LinearLayout
    private lateinit var optWebName: TextView
    private lateinit var optPage: LinearLayout
    private lateinit var optPageName: TextView
    private lateinit var optPageKey: TextView
    // R225: quick search on the rulebook. A key cap is 24 high (12 bold words, 8 in, corner 4) on the page colour with a
    // 20 % rim; the two choices above the box are floating pills a control high (16 words, a 20 icon 16 in, 12 after it)
    private fun keycap(t: String) = text(t, Design.Type.CAPTION, Look.TEXT, true).apply {
        gravity = Gravity.CENTER; setPadding((Design.Space.S * dp).toInt(), 0, (Design.Space.S * dp).toInt(), 0); minWidth = (Design.Size.ICON * dp).toInt()
        background = android.graphics.drawable.GradientDrawable().apply { setColor(Look.BASE); cornerRadius = Design.Corner.ICON * dp; setStroke((Design.Size.EDGE * dp).toInt(), Design.Veil.PRESS) } }
    private fun optPill() = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding((Design.Space.L * dp).toInt(), 0, (Design.Space.M * dp).toInt(), 0)
        background = android.graphics.drawable.GradientDrawable().apply { setColor(Look.PANEL); cornerRadius = Design.Corner.pill(Design.Size.CONTROL) * dp; setStroke((Design.Size.EDGE * dp).toInt(), Design.Veil.RIM) }; elevation = FLOAT_Z * dp }
    private fun buildQuickOpts(): View {
        optWebName = text("", Design.Type.TITLE, Look.TEXT)
        optWeb = optPill().apply {
            addView(Glyph(this@MainActivity, Glyph.GLOBE).apply { color = Look.MUTED }, LinearLayout.LayoutParams((Design.Size.ICON_S * dp).toInt(), (Design.Size.ICON_S * dp).toInt()))
            addView(optWebName, lp(WRAP_CONTENT, WRAP_CONTENT, Design.Space.M))
            addView(keycap("Enter"), LinearLayout.LayoutParams(WRAP_CONTENT, (Design.Size.ICON * dp).toInt()).apply { marginStart = (Design.Space.M * dp).toInt() })
        }
        optPageName = text("", Design.Type.TITLE, Look.TEXT)
        optPageKey = text("", Design.Type.TITLE, Look.TEXT).apply { text = inline.spanned("{B}") }
        optPage = optPill().apply {
            addView(Glyph(this@MainActivity, Glyph.SEARCH).apply { color = Look.PINE_TEXT }, LinearLayout.LayoutParams((Design.Size.ICON_S * dp).toInt(), (Design.Size.ICON_S * dp).toInt()))
            addView(optPageName, lp(WRAP_CONTENT, WRAP_CONTENT, Design.Space.M))
            addView(optPageKey, lp(WRAP_CONTENT, WRAP_CONTENT, Design.Space.M))
        }
        quickOpts = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL or Gravity.START; visibility = View.GONE
            addView(optWeb, LinearLayout.LayoutParams(WRAP_CONTENT, (Design.Size.CONTROL * dp).toInt()))
            addView(optPage, LinearLayout.LayoutParams(WRAP_CONTENT, (Design.Size.CONTROL * dp).toInt()).apply { marginStart = (Design.Space.S * dp).toInt() })
            quickAskLabel = text("", Design.Type.TITLE, Look.TEXT)
            quickAsk = optPill().apply { visibility = View.GONE; setPadding((Design.Space.L * dp).toInt(), 0, (Design.Space.L * dp).toInt(), 0); addView(quickAskLabel) }
            addView(quickAsk, LinearLayout.LayoutParams(WRAP_CONTENT, (Design.Size.CONTROL * dp).toInt()))
        }
        return quickOpts
    }
    private fun quickChipShow() {
        val t = quickBox.text.toString().trim()
        val engine = listOf("DuckDuckGo", "Startpage", "Brave", "Google")[tune["search"].coerceIn(0, 3)]
        if (quickAskText.isNotEmpty()) return
        optWeb.visibility = if (quickFind) View.GONE else View.VISIBLE
        optWebName.text = when { t.isEmpty() -> "Search $engine"; !t.contains(' ') && t.contains('.') -> "Go to $t"; else -> "Search $engine" }
        val pageOk = page is GeckoPage && !isStart(page.url)
        optPage.visibility = if (pageOk) View.VISIBLE else View.GONE
        optPageName.text = when { t.length < 2 -> "Find on this page"; quickHits == 1 -> "1 match on this page"; quickHits > 1 -> "$quickHits matches on this page"; else -> "Not on this page" }
        val live = quickHits > 0
        optPageName.setTextColor(if (live || t.length < 2) Look.TEXT else Look.MUTED)
        optPageKey.visibility = if (live) View.VISIBLE else View.GONE
        (optPage.background as? android.graphics.drawable.GradientDrawable)?.setStroke(((if (live) Look.RING else Design.Size.EDGE) * dp).toInt(), if (live) Look.PINE else Design.Veil.RIM)
        quickChip.visibility = View.GONE
    }
    /** B in quick search: with your words on the page, it takes you to them (the keyboard goes); otherwise it closes. */
    private fun quickBack() {
        val t = quickBox.text.toString().trim()
        if (quickHits > 0 && t.length >= 2 && quick.visibility == View.VISIBLE) { closeQuick(keepFind = true); openFindBar(t) } else closeQuick()
    }
    private fun buildQuick(): View {
        quickBox = object : EditText(this) {
            // B and Back reach this box before the keyboard does: quick search closes at once, keyboard and bar together
            override fun onKeyPreIme(keyCode: Int, event: KeyEvent): Boolean {
                // R231: the suggestions get their buttons first (pressing the right stick goes in, then the D-pad, A and B are theirs)
                if (sugHost == SugHost.QUICK && sugKey(keyCode, event)) return true
                if (keyCode == KeyEvent.KEYCODE_BUTTON_B || keyCode == KeyEvent.KEYCODE_BACK) { if (event.action == KeyEvent.ACTION_UP) quickBack(); return true }
                return super.onKeyPreIme(keyCode, event)
            }
        }.apply {
            hint = "Search in a new tab"; setSingleLine(); textSize = Design.Type.HEADING
            setTextColor(Look.TEXT); setHintTextColor(Look.MUTED); background = null
            imeOptions = EditorInfo.IME_ACTION_GO or EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_FLAG_NO_FULLSCREEN
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
            setOnEditorActionListener { _, action, e -> if (action == EditorInfo.IME_ACTION_GO || e?.keyCode == KeyEvent.KEYCODE_ENTER) {
                val named = quickName; val w = text.toString().trim()
                if (named != null) { if (w.isNotEmpty() || quickNameEmpty) { val all = if (quickNameEmpty) text.toString() else w; quickNameCancel = null; closeQuick(); named(all) } } else if (quickFind) quickBack() else quickGo(text.toString()); true } else false }
            // R156: as you type, your words are looked for on the page behind; the bar says how often they're there
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(a: CharSequence?, b: Int, c: Int, d: Int) {}
                override fun onTextChanged(a: CharSequence?, b: Int, c: Int, d: Int) {}
                override fun afterTextChanged(e: android.text.Editable?) {
                    if (sugFilling) return      // R230: a picked suggestion was put in the box; not something you typed
                    quickBox.removeCallbacks(quickFindRun); if (quick.visibility == View.VISIBLE && quickName == null) quickBox.postDelayed(quickFindRun, 140L)
                    if (quick.visibility == View.VISIBLE && quickName == null) sugTypedIn(SugHost.QUICK, e?.toString() ?: "") }
            })
            setPadding((Design.Space.M * dp).toInt(), 0, (Design.Space.S * dp).toInt(), 0)
        }
        quick = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            // a raised field with the Pine ring of "this is where you are", on a dimmed page: it can't be mistaken for the page's own box
            // R225: a pill of its own height (64) with the ring every chosen thing has (3, was 2); the mark 24 in, 16 at the end
            background = android.graphics.drawable.GradientDrawable().apply { setColor(Look.RAISED); cornerRadius = Design.Corner.pill(QUICK_H) * dp; setStroke((Look.RING * dp).toInt(), Look.PINE) }
            elevation = QUICK_Z * dp
            setPadding((Design.Space.XL * dp).toInt(), 0, (Design.Space.L * dp).toInt(), 0)
            // R127: the search engine's own icon, so you can see where your words go; the thimble until it has arrived
            addView(FrameLayout(this@MainActivity).apply {
                quickMark = Glyph(this@MainActivity, Glyph.THIMBLE).apply { color = Look.PINE }
                quickFindMark = Glyph(this@MainActivity, Glyph.SEARCH).apply { color = Look.PINE_TEXT; visibility = View.GONE }
                val ic = (Design.Size.ICON * dp).toInt()
                addView(quickFindMark, FrameLayout.LayoutParams(ic, ic, Gravity.CENTER))
                addView(quickMark, FrameLayout.LayoutParams(ic, ic, Gravity.CENTER))
                quickIcon = android.widget.ImageView(this@MainActivity).apply {
                    scaleType = android.widget.ImageView.ScaleType.FIT_CENTER; clipToOutline = true
                    outlineProvider = object : android.view.ViewOutlineProvider() { override fun getOutline(v: View, o: android.graphics.Outline) { o.setRoundRect(0, 0, v.width, v.height, Design.Corner.ICON * dp) } }
                    visibility = View.GONE
                }
                addView(quickIcon, FrameLayout.LayoutParams(ic, ic, Gravity.CENTER))
            }, LinearLayout.LayoutParams((Design.Size.ICON * dp).toInt(), (Design.Size.ICON * dp).toInt()))
            addView(quickBox, LinearLayout.LayoutParams(0, (QUICK_H * dp).toInt(), 1f))
            // R156: how often your words are on this page, and that B takes you to them
            quickChip = text("", Design.Type.BODY, Look.TEXT).apply { visibility = View.GONE; setPadding((Design.Space.M * dp).toInt(), 0, (Design.Space.M * dp).toInt(), 0); gravity = Gravity.CENTER_VERTICAL
                background = android.graphics.drawable.GradientDrawable().apply { setColor(Look.SURFACE); cornerRadius = Design.Corner.pill(Design.Size.TILE) * dp } }
            addView(quickChip, LinearLayout.LayoutParams(WRAP_CONTENT, (Design.Size.TILE * dp).toInt()).apply { marginStart = (Design.Space.S * dp).toInt() })
            // R230: with suggestions up, the two choices above make room; Enter's job shows here instead
            quickEnter = keycap("Enter").apply { visibility = View.GONE }
            addView(quickEnter, LinearLayout.LayoutParams(WRAP_CONTENT, (Design.Size.ICON * dp).toInt()).apply { marginStart = (Design.Space.S * dp).toInt() })
            quickEnterWhat = text("", Design.Type.BODY, Look.MUTED).apply { visibility = View.GONE }
            addView(quickEnterWhat, lp(WRAP_CONTENT, WRAP_CONTENT, Design.Space.S))
            visibility = View.GONE; isClickable = true; focusable = View.NOT_FOCUSABLE
        }
        return quick
    }

    private fun openQuick(find: Boolean = false) {
        if (shelf.visibility == View.VISIBLE || overlay.tuneOpen) return
        letGo(); keyDir = null; keyTap = null
        if (findText != null) closeFind()
        quickFind = find; quickHits = 0
        quickBox.setText(""); quickImeSeen = false; quickImeGoneAt = 0L; showEngine()
        quickChip.visibility = View.GONE
        if (find) { quickBox.hint = "Find on this page"; quickIcon.visibility = View.GONE; quickMark.visibility = View.GONE }
        quickFindMark.visibility = if (find) View.VISIBLE else View.GONE
        page.view.isFocusable = false
        overlay.visibility = View.INVISIBLE
        quickDock()
        quick.translationY = -keyboardPx.toFloat()
        // it shows once the keyboard starts to rise, so the two arrive together (it was at the bottom for a few frames first);
        // with no on-screen keyboard it shows after a moment where it is
        quick.animate().cancel(); quick.alpha = if (keyboardPx > 0) 1f else 0f
        quick.postDelayed({ if (quick.visibility == View.VISIBLE && quick.alpha < 1f) { quick.animate().alpha(1f).setDuration(if (calm) 0 else 90).start(); quickOpts.animate().alpha(1f).setDuration(if (calm) 0 else 90).start() } }, 350L)
        quickScrim.animate().cancel(); quickScrim.visibility = View.VISIBLE; quickScrim.alpha = 0f
        quickScrim.animate().alpha(1f).setDuration(if (calm) 0 else 90).start()
        quickBlurIn()
        quickOpts.translationY = quick.translationY; quickOpts.alpha = quick.alpha; quickOpts.visibility = View.VISIBLE
        sugClear(); sug.translationY = quick.translationY; sug.alpha = quick.alpha
        quickChipShow()
        if (quickName != null) { quickBox.hint = quickNameHint; quickIcon.visibility = View.GONE; quickMark.visibility = View.GONE; quickOpts.visibility = View.GONE; quickChip.visibility = View.GONE }
        quickAsk.visibility = View.GONE
        if (quickName != null && quickAskText.isNotEmpty()) { optWeb.visibility = View.GONE; optPage.visibility = View.GONE; quickAskLabel.text = quickAskText; quickAsk.visibility = View.VISIBLE; quickOpts.visibility = View.VISIBLE }
        quick.visibility = View.VISIBLE
        hints.show(if (quickName != null) "quick-name" else "quick")
        quickBox.requestFocus()
        quickBox.post { getSystemService(InputMethodManager::class.java)?.showSoftInput(quickBox, InputMethodManager.SHOW_IMPLICIT) }
    }

    /** R99: switching the page's focus off also switches off "focus by touch", and switching it back on doesn't restore
     *  that. Every A on a page is a touch, so the page could never get focus again and text boxes lit up without a
     *  keyboard until a restart. Both are always switched back on together. */
    private fun focusGuard(f: View?) {
        f ?: return
        f.defaultFocusHighlightEnabled = false
        // R151: while a hold-A menu is open the choice stays inside it; anything that pulls it away is undone at once
        pop?.let { p -> if (f !== sink && f !in p.rows) p.box.post { if (pop === p && p.rows.none { it.isFocused }) choose(p.rows[0]) }; return }
        if (::hist.isInitialized && hist.visibility == View.VISIBLE && f !== histSearch && f !in histRows && f !in histClosedRows)
            hist.post { if (hist.visibility == View.VISIBLE && hist.findFocus().let { it == null || (it !== histSearch && it !in histRows && it !in histClosedRows) }) (histRows.firstOrNull() ?: histSearch).let { it.requestFocusFromTouch() || it.requestFocus() } }
    }
    private fun pageTakesFocus() { page.view.isFocusable = true; page.view.isFocusableInTouchMode = true }

    private fun closeQuick(keepFind: Boolean = false) {
        if (quick.visibility != View.VISIBLE) return
        quickBox.removeCallbacks(quickFindRun)
        if (!keepFind) (page as? GeckoPage)?.findClear()
        val asked = quickNameCancel; quickNameCancel = null
        if (quickNameEmpty || quickAskText.isNotEmpty()) { quickNameEmpty = false; quickAskText = ""; quickAsk.visibility = View.GONE
            quickBox.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI }
        sugClear(showOpts = false); quickHits = 0; quickFind = false; quickName = null; quickChip.visibility = View.GONE; quickOpts.visibility = View.GONE
        asked?.let { quick.post { it() } }
        if (!keepFind) (page as? GeckoPage)?.let { it.findMode(false); page.call("FIND_UNSELECT", "", null) }
        quickImeSeen = false
        heldDir = null; stickDir = null; keyDir = null; keyTap = null
        getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(quickBox.windowToken, 0)
        quick.visibility = View.GONE
        quickScrim.animate().cancel(); quickScrim.visibility = View.GONE; quickScrim.alpha = 0f
        quickBlurOut()
        // R309: opened from Settings, it closes back into Settings (it showed the tab you were on before Settings)
        if (::settings.isInitialized && settings.visibility == View.VISIBLE) { settingsHints(); return }
        overlay.visibility = View.VISIBLE
        hints.show("page")
        pageTakesFocus(); page.view.requestFocus()      // R154: nothing lit until you reach for it
    }

    // ---------------------------------------------------------------- R231: reader view (R230-C1/C2)
    private lateinit var rdChip: LinearLayout
    private lateinit var rdIcon: Glyph
    private lateinit var rdWord: TextView
    private var readerCols = 2
    private var readerSaying = false
    private var readerSeq = 0
    private var tts: android.speech.tts.TextToSpeech? = null
    private var ttsReady = false
    private fun inReader() = LocalServer.isReader(page.url)
    /** The book in the address: there when the page is an article (Mozilla's own test), Pine while you're reading it. */
    private fun updateRdChip() {
        if (!::rdChip.isInitialized) return
        // R273 (Emre): Look → Button names → Icons only takes the word off the reader chip too
        val bare = tune["secicons"] == 1
        rdWord.visibility = if (bare) View.GONE else View.VISIBLE
        rdChip.setPadding((Design.Space.M * dp).toInt(), 0, ((if (bare) Design.Space.M else Design.Space.L) * dp).toInt(), 0)
        val u = page.url
        if (inReader()) { rdChip.visibility = View.VISIBLE; rdIcon.color = Look.PINE_TEXT; rdWord.setTextColor(Look.PINE_TEXT); rdIcon.invalidate(); addrPad(); return }
        rdIcon.color = Look.TEXT; rdWord.setTextColor(Look.MUTED); rdIcon.invalidate()
        if (u == null || isStart(u) || !(u.startsWith("https://") || u.startsWith("http://")) || page !is GeckoPage) { rdChip.visibility = View.GONE; addrPad(); return }
        page.call("READER_CAN", "") { r -> runOnUiThread { if (page.url == u) { rdChip.visibility = if (r == "1") View.VISIBLE else View.GONE; addrPad() } } }
    }
    private fun readerSwitch() { if (inReader()) { closeShelf(); page.goBack() } else readerOpen() }
    /** The article, as Readability finds it, goes to Thimble's own reader page in the same tab; B comes back to the page. */
    private fun readerOpen() {
        val g = page as? GeckoPage ?: return
        val u = g.url ?: return
        closeShelf()
        page.call("READER_GET", "") { r -> runOnUiThread {
            val o = try { r?.let { org.json.JSONObject(it) } } catch (_: Exception) { null }
            if (o == null || o.optInt("ok") != 1 || page.url != u) { showLabel("Reader view", "This page has no article to show"); return@runOnUiThread }
            val id = (++readerSeq).toString()
            o.put("u", u)
            synchronized(LocalServer.articles) { LocalServer.articles[id] = o.toString() }
            Log.i(TAG, "reader: ${o.optInt("words")} words from ${hostOf(u)}")
            page.load("http://127.0.0.1:${LocalServer.port}/reader.html?id=$id&u=${Uri.encode(u)}")
        } }
    }
    private fun hintSwap() { hints.swap = { p -> if (p == "page" && inReader()) "reader-$readerCols" + (if (readerSaying) "-say" else "") else if (p == "menu" && menuResting) "menu-rest" else p } }
    private fun readerHints() { hintSwap()
        if (shelf.visibility != View.VISIBLE && quick.visibility != View.VISIBLE) hints.show("page") }
    /** The reader's buttons: LT/RT turn the page, LB/RB text size, X one or two columns, Y reads aloud. B goes back as always. */
    private fun readerKey(code: Int, down: Boolean, repeat: Int): Boolean {
        val k = when (code) { KeyEvent.KEYCODE_BUTTON_L2 -> "prev"; KeyEvent.KEYCODE_BUTTON_R2 -> "next"; KeyEvent.KEYCODE_BUTTON_L1 -> "smaller"; KeyEvent.KEYCODE_BUTTON_R1 -> "bigger"
            KeyEvent.KEYCODE_BUTTON_X -> "cols"; else -> return false }      // R273: read aloud waits for a later release; Y opens the menu as everywhere
        if (!down) return true
        if (k == "say") { if (repeat == 0) { if (readerSaying) readerQuiet() else readerSay() }; return true }
        if (repeat > 0 && k == "cols") return true
        page.call("READER_KEY", "\"$k\"") { r -> runOnUiThread { try { r?.let { org.json.JSONObject(it) }?.let { st -> readerCols = st.optInt("cols", readerCols) } } catch (_: Exception) {}; readerHints(); if (tourReading) tourSub.text = tourReaderLine() } }
        tick()
        return true
    }
    /** Read aloud with Android's own voice (on the device), sentence by sentence from the first one on screen; the reader lights each one. */
    private fun readerSay() {
        page.call("READER_TEXT", "") { r -> runOnUiThread {
            val o = try { r?.let { org.json.JSONObject(it) } } catch (_: Exception) { null }
            Log.i(TAG, "reader: text ${if (o == null) "missing (${r?.take(60)})" else "${o.optJSONArray("s")?.length()} sentences"}")
            if (o == null) return@runOnUiThread
            val s = o.optJSONArray("s") ?: return@runOnUiThread; if (s.length() == 0) return@runOnUiThread
            val from = o.optInt("from", 0).coerceIn(0, s.length() - 1); val lang = o.optString("lang")
            fun go() {
                val t = tts ?: return
                if (lang.isNotEmpty()) try { val loc = java.util.Locale.forLanguageTag(lang); if (t.isLanguageAvailable(loc) >= android.speech.tts.TextToSpeech.LANG_AVAILABLE) t.language = loc } catch (_: Exception) {}
                t.stop()
                for (i in from until s.length()) t.speak(s.optString(i), android.speech.tts.TextToSpeech.QUEUE_ADD, null, "$i")
                readerSaying = true; readerHints(); Log.i(TAG, "reader: reading aloud from sentence $from of ${s.length()}")
            }
            if (tts != null && ttsReady) go()
            else { tts?.shutdown(); ttsReady = false
                tts = android.speech.tts.TextToSpeech(this) { st -> runOnUiThread { ttsReady = st == android.speech.tts.TextToSpeech.SUCCESS; Log.i(TAG, "reader: voice ${if (ttsReady) "ready" else "failed ($st)"}"); if (ttsReady) go() else noVoice() } }.apply {
                    Log.i(TAG, "reader: voices on this device: ${try { engines.joinToString { it.name } } catch (_: Exception) { "?" }}")
                    setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
                        override fun onStart(id: String) { runOnUiThread { if (readerSaying && inReader()) page.call("READER_SAY", id, null) } }
                        override fun onDone(id: String) { runOnUiThread { if (readerSaying && tts?.isSpeaking != true) page.view.postDelayed({ if (tts?.isSpeaking != true) readerQuiet() }, 400) } }
                        @Deprecated("Deprecated in Java") override fun onError(id: String) {}
                    }) }
            }
        } }
    }
    /** No voice app on the device (the Odin ships without one): a note that opens Android's voice settings. */
    private fun noVoice() = postNote(Note("voice", "voice", "No voice to read aloud", "Android needs a voice app", question = true, yes = "Open settings", no = "Later", oneTap = true, glyph = Glyph.BOOK) { yes ->
        if (yes) try { startActivity(Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) { showLabel("Read aloud", "Install a voice app, then try again") } })
    private fun readerQuiet() {
        if (!readerSaying && tts?.isSpeaking != true) return
        readerSaying = false; tts?.stop()
        if (inReader()) page.call("READER_SAY", "-1", null)
        readerHints()
    }

    // ---------------------------------------------------------------- R230: search suggestions (R229-H-A)
    private lateinit var sug: LinearLayout
    private lateinit var quickEnter: TextView
    private lateinit var quickEnterWhat: TextView
    /** R232: where you're typing: quick search, the start page's box, or the menu's address. One list serves all three. */
    private enum class SugHost { QUICK, START, ADDR }
    private var sugHost = SugHost.QUICK
    private var startBox: org.json.JSONObject? = null
    private var sugItems: List<Suggest.Item> = emptyList()
    private var sugW = 0         // R232: the list's width now (the start page box is narrower than quick search)
    private var sugAt = -1                 // the row the right stick is on; -1 = your own words
    private var sugTyped = ""
    private var sugFilling = false
    private var sugGen = 0
    private val sugExec by lazy { java.util.concurrent.Executors.newSingleThreadExecutor() }
    private val sugRun = Runnable { sugFetch() }
    private fun buildSug(): View {
        // the hold-A menus' sheet: corner 16, 4 inside, rows a control high at corner 12, 2 apart, with the quiet rim
        sug = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; visibility = View.GONE
            val pad = (POP_IN * dp).toInt(); setPadding(pad, pad, pad, pad)
            background = android.graphics.drawable.GradientDrawable().apply { setColor(Look.PANEL); cornerRadius = Design.Corner.L * dp; setStroke((Design.Size.EDGE * dp).toInt(), Design.Veil.RIM) }
            elevation = FLOAT_Z * dp
        }
        return sug
    }
    private fun sugClear(showOpts: Boolean = true) {
        sugGen++; sugItems = emptyList(); sugAt = -1
        if (::sug.isInitialized) sug.removeCallbacks(sugRun)
        if (::sug.isInitialized) { sug.removeAllViews(); sug.visibility = View.GONE }
        if (::quickEnter.isInitialized) { quickEnter.visibility = View.GONE; quickEnterWhat.visibility = View.GONE }
        if (showOpts && ::quickOpts.isInitialized && quick.visibility == View.VISIBLE && quickName == null) quickOpts.visibility = View.VISIBLE
    }
    /** Your open tabs and history now (on the device), then the engine's words when they arrive; never from a private tab. */
    private fun sugTypedIn(host: SugHost, text: String) {
        if (host != sugHost) { sugClear(showOpts = false); sugHost = host }
        sugTyped = text; sugAt = -1; sug.removeCallbacks(sugRun); sug.postDelayed(sugRun, SUG_WAIT)
    }
    /** R232: typing in the start page's own box: the list goes right under the box (the box tells where it is). */
    private fun startTyping(text: String?) {
        if (text != null && text.length <= 2) Log.i(TAG, "start box typing: ${text.length} letters, start=${isStart(page.url)} host=$sugHost")
        if (text == null) { if (sugHost == SugHost.START) sugClear(); return }
        if (!isStart(page.url)) return
        if (sugHost != SugHost.START || startBox == null) page.call("START_RECT", "") { r -> runOnUiThread { startBox = try { r?.let { org.json.JSONObject(it) } } catch (_: Exception) { null }; if (sugHost == SugHost.START && sugItems.isNotEmpty()) sugShow(sugItems) } }
        if (sugFilling) return
        sugTypedIn(SugHost.START, text)
    }
    private fun sugActive() = when (sugHost) {
        SugHost.QUICK -> ::quick.isInitialized && quick.visibility == View.VISIBLE && !quickFind && quickName == null
        SugHost.ADDR -> shelf.visibility == View.VISIBLE && address.hasFocus()
        SugHost.START -> isStart(page.url) && shelf.visibility != View.VISIBLE && quick.visibility != View.VISIBLE
    }
    private fun sugFetch() {
        val q = sugTyped.trim(); val gen = ++sugGen
        if (q.isEmpty() || !sugActive() || tune["suggest"] == 1) { if (q.isNotEmpty()) Log.i(TAG, "suggest: none (${if (tune["suggest"] == 1) "setting off" else "not active: host=$sugHost find=$quickFind named=${quickName != null}"})"); sugShow(emptyList()); return }
        val g = page as? GeckoPage
        val priv = g?.isPrivate == true
        val tabs = (g?.let { gp -> (if (priv) gp.inSec("P") else (0 until gp.tabCount).filter { !gp.tabPrivate(it) }).filter { it != gp.tabIndex }.map { i -> Suggest.OpenTab(i, gp.tabUrl(i) ?: "", gp.tabTitle(i)) } } ?: emptyList()) +
            // R234 (R5: search finds resting tabs): their place is a negative number, -2 for the first
            (if (g == null || priv) emptyList() else g.resting.mapIndexed { k, r -> Suggest.OpenTab(-2 - k, r.url, r.title) })
        val engine = tune["search"]
        sugExec.execute {
            val pages = try { history.list(q.split(' ').maxBy { it.length }, 300).map { Suggest.Page(it.url, it.title, it.at) } } catch (_: Exception) { emptyList() }
            val mine = restSaid(Suggest.rank(q, tabs, pages, emptyList()))
            runOnUiThread { if (gen == sugGen) sugShow(mine) }
            if (priv) return@execute
            val words = try { Suggest.endpoint(engine, q)?.let { u ->
                val c = java.net.URL(u).openConnection() as java.net.HttpURLConnection
                c.connectTimeout = SUG_TIMEOUT; c.readTimeout = SUG_TIMEOUT; c.setRequestProperty("Accept", "application/json")
                try { Suggest.parse(c.inputStream.bufferedReader().readText()) } finally { c.disconnect() } } ?: emptyList()
            } catch (e: Exception) { Log.i(TAG, "suggest: ${e.javaClass.simpleName}"); emptyList() }
            val all = restSaid(Suggest.rank(q, tabs, pages, words))
            Log.i(TAG, "suggest '${q.take(20)}': ${pages.size} pages, ${words.size} from the engine -> ${all.joinToString { it.kind.name.take(1) }}")
            runOnUiThread { if (gen == sugGen && sugAt < 0) sugShow(all) }
        }
    }
    private fun restSaid(l: List<Suggest.Item>) = l.map { if (it.kind == Suggest.Kind.TAB && it.tab <= -2) it.copy(sub = "In Resting") else it }
    private fun sugShow(items: List<Suggest.Item>) {
        if (!sugActive()) { sug.visibility = View.GONE; return }
        // where it goes: above quick search or the menu (rising with the keyboard), or under the start page's box
        val lp = sug.layoutParams as FrameLayout.LayoutParams
        val full = window.decorView.height
        val room = when (sugHost) {
            SugHost.QUICK -> if (kbFloat) { lp.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; lp.width = (QUICK_W * dp).toInt().coerceAtMost((Screen.w(this@MainActivity) * 0.9f).toInt())
                // R279: docked at the top, the list hangs under the box, and only into the top half (the keys can be anywhere below)
                lp.leftMargin = 0; lp.bottomMargin = 0; lp.topMargin = quickTop() + ((QUICK_H + Design.Space.S) * dp).toInt(); sug.translationY = 0f
                full / 2 - lp.topMargin
            } else { lp.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL; lp.width = (QUICK_W * dp).toInt().coerceAtMost((Screen.w(this@MainActivity) * 0.9f).toInt())
                lp.leftMargin = 0; lp.topMargin = 0; lp.bottomMargin = ((QUICK_H + Design.Space.L + Design.Space.S) * dp).toInt(); sug.translationY = quick.translationY
                full - keyboardPx - ((QUICK_H + Design.Space.L + Design.Space.S + Design.Space.S) * dp).toInt() }
            // under the menu's address, over the tab cards (the menu fills the screen above the keyboard)
            SugHost.ADDR -> { val at = IntArray(2); addrBox.getLocationInWindow(at)
                lp.gravity = Gravity.TOP or Gravity.START; lp.bottomMargin = 0; sug.translationY = 0f
                lp.leftMargin = at[0]; lp.width = addrBox.width; lp.topMargin = at[1] + addrBox.height + (Design.Space.S * dp).toInt()
                full - keyboardPx - lp.topMargin - (Design.Space.S * dp).toInt() }
            SugHost.START -> { val b = startBox; val w = page.view.width.toFloat(); val h = page.view.height.toFloat()
                lp.gravity = Gravity.TOP or Gravity.START; lp.bottomMargin = 0; sug.translationY = 0f
                lp.leftMargin = ((b?.optDouble("l", 0.1) ?: 0.1) * w).toInt(); lp.width = ((b?.optDouble("w", 0.8) ?: 0.8) * w).toInt()
                lp.topMargin = ((b?.optDouble("b", 0.2) ?: 0.2) * h).toInt() + (Design.Space.S * dp).toInt()
                full - keyboardPx - lp.topMargin - (Design.Space.S * dp).toInt() }
        } - (2 * POP_IN * dp).toInt()
        sug.layoutParams = lp
        sugW = lp.width
        val fit = (room / ((Design.Size.CONTROL + ROW_GAP) * dp)).toInt().coerceIn(1, Suggest.MAX)
        sugItems = Suggest.choose(items, fit, sugTyped)
        sug.removeAllViews()
        sugItems.forEachIndexed { i, it -> sug.addView(sugRow(it, i), LinearLayout.LayoutParams(MATCH_PARENT, (Design.Size.CONTROL * dp).toInt()).apply { if (i > 0) topMargin = (ROW_GAP * dp).toInt() }) }
        val on = sugItems.isNotEmpty()
        sug.visibility = if (on) View.VISIBLE else View.GONE
        if (sugHost == SugHost.QUICK) { quickOpts.visibility = if (on) View.GONE else View.VISIBLE; sugEnterSays() }
    }
    private fun sugEnterSays() {
        if (sugHost != SugHost.QUICK) return
        val on = sugItems.isNotEmpty()
        quickEnter.visibility = if (on) View.VISIBLE else View.GONE; quickEnterWhat.visibility = quickEnter.visibility
        val t = quickBox.text.toString().trim(); val engine = listOf("DuckDuckGo", "Startpage", "Brave", "Google")[tune["search"].coerceIn(0, 3)]
        quickEnterWhat.text = when { sugItems.getOrNull(sugAt)?.kind == Suggest.Kind.TAB -> "Go to tab"; t.startsWith("http") || Suggest.looksAddress(t) -> "Open"; else -> "Search $engine" }
    }
    private fun sugRow(it: Suggest.Item, i: Int): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        setPadding((Design.Space.M * dp).toInt(), 0, (Design.Space.M * dp).toInt(), 0)
        val lit = i == sugAt
        background = android.graphics.drawable.GradientDrawable().apply { setColor(if (lit) Look.LIT else android.graphics.Color.TRANSPARENT); cornerRadius = ROW_CORNER * dp; if (lit) setStroke((Look.RING * dp).toInt(), Look.PINE) }
        val ic = (Design.Size.ICON_S * dp).toInt()
        val icon = if (it.kind == Suggest.Kind.SEARCH) null else try { SiteIcons.get(it.host) } catch (_: Exception) { null }
        if (icon != null) addView(android.widget.ImageView(this@MainActivity).apply { setImageBitmap(icon); scaleType = android.widget.ImageView.ScaleType.FIT_CENTER; clipToOutline = true
            outlineProvider = object : android.view.ViewOutlineProvider() { override fun getOutline(v: View, o: android.graphics.Outline) { o.setRoundRect(0, 0, v.width, v.height, Design.Corner.ICON * dp) } } }, LinearLayout.LayoutParams(ic, ic))
        else { if (it.kind != Suggest.Kind.SEARCH) SiteIcons.want(it.host)
            addView(Glyph(this@MainActivity, when (it.kind) { Suggest.Kind.SEARCH -> Glyph.SEARCH; Suggest.Kind.TAB -> Glyph.GLOBE; else -> Glyph.HISTORY }).apply { color = Look.MUTED }, LinearLayout.LayoutParams(ic, ic)) }
                // R232: the words share the row with the hint at its end, whatever the list's width: the title takes half, the site a fifth
        val w = if (sugW > 0) sugW else (QUICK_W * dp).toInt()
        addView(text(it.title, Design.Type.TITLE, Look.TEXT, it.kind != Suggest.Kind.SEARCH).apply { maxWidth = (w * SUG_TITLE_SHARE).toInt() }, lp(WRAP_CONTENT, WRAP_CONTENT, Design.Space.M))
        if (it.sub.isNotEmpty()) addView(text(it.sub, Design.Type.BODY, if (it.kind == Suggest.Kind.TAB) Look.PINE_TEXT else Look.MUTED).apply { maxWidth = (w * SUG_SUB_SHARE).toInt() }, lp(WRAP_CONTENT, WRAP_CONTENT, Design.Space.S))
        addView(View(this@MainActivity), LinearLayout.LayoutParams(0, 1, 1f))
        when {
            // R273 (Emre: "no proper way to pick one… except the first one"): the row you're on says how to move on and how to get back
            lit -> addView(text("", Design.Type.BODY, Look.TEXT).apply { text = inline.spanned("{LB} {RB} Move   {A} Open   {B} Back to typing") }, lp(WRAP_CONTENT, WRAP_CONTENT, Design.Space.S))
            i == 0 && sugAt < 0 -> addView(text("", Design.Type.BODY, Look.MUTED).apply { text = inline.spanned("{RS} Choose one") }, lp(WRAP_CONTENT, WRAP_CONTENT, Design.Space.S))
        }
        // a touch picks it and goes, like Enter
        isClickable = true; setOnClickListener { _ -> sugAt = i; sugFill(); sugGo() }
    }
    /**
     * R231 (Emre: Inlay picks its own word suggestions with the right stick): pressing the right stick goes into the
     * suggestions, on the best one. In there the D-pad moves, A opens, B (or the right stick again) goes back to typing.
     * Every other button stays the keyboard's. Thimble sees these before the keyboard does, only while suggestions show.
     */
    private fun sugKey(code: Int, e: KeyEvent): Boolean {
        if (sugItems.isEmpty()) return false
        val up = e.action == KeyEvent.ACTION_UP
        // R275 (Emre: "i cant navigate the search results, i still just move in my keyboard"): on the Odin the D-pad comes as a
        // hat, which the keyboard reads before Thimble can. So the list moves with buttons every keyboard leaves alone while it's
        // up: RS again goes to the next one (and back to typing after the last), LB and RB go up and down
        if (code == KeyEvent.KEYCODE_BUTTON_THUMBR) { if (up) { if (sugAt < 0) sugMove(1) else if (sugAt >= sugItems.size - 1) sugBack() else sugMove(1) }; return true }
        if (sugAt < 0) return false
        when (code) {
            KeyEvent.KEYCODE_BUTTON_L1 -> { if (!up && e.repeatCount == 0) { if (sugAt == 0) sugBack() else sugMove(-1) }; return true }
            KeyEvent.KEYCODE_BUTTON_R1 -> { if (!up && e.repeatCount == 0) sugMove(1); return true }
            KeyEvent.KEYCODE_DPAD_DOWN -> { if (!up) sugMove(1); return true }
            KeyEvent.KEYCODE_DPAD_UP -> { if (!up) sugMove(-1); return true }
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> return true
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> { if (up) sugGo(); return true }
            KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BACK -> { if (up) sugBack(); return true }
        }
        return false
    }
    /** Out of the suggestions, back to your own words and the keyboard. */
    private fun sugBack() { sugAt = -1; sugFill(); sugRedraw(); sugEnterSays() }
    private fun sugRedraw() { sug.removeAllViews(); sugItems.forEachIndexed { i, it -> sug.addView(sugRow(it, i), LinearLayout.LayoutParams(MATCH_PARENT, (Design.Size.CONTROL * dp).toInt()).apply { if (i > 0) topMargin = (ROW_GAP * dp).toInt() }) } }
    private fun sugMove(d: Int) {
        if (sugItems.isEmpty()) return
        sugAt = if (sugAt < 0) 0 else (sugAt + d).coerceIn(0, sugItems.size - 1)
        sugFill()
        sugRedraw()
        sugEnterSays()
    }
    /** The picked suggestion goes into the box (an address, or the words); none picked: what you typed comes back. */
    private fun sugFill() {
        val t = sugItems.getOrNull(sugAt)?.fill ?: sugTyped
        sugFilling = true
        when (sugHost) {
            SugHost.QUICK -> { quickBox.setText(t); quickBox.setSelection(quickBox.text.length) }
            SugHost.ADDR -> { address.setText(t); address.setSelection(address.text.length) }
            SugHost.START -> page.call("START_SET", org.json.JSONObject.quote(t), null)
        }
        sugFilling = false
    }
    /** Opens what's picked (or typed): an open tab is gone to; anything else as each place would (quick search: a new tab). */
    private fun sugGo() {
        val it = sugItems.getOrNull(sugAt); val t = it?.fill ?: sugTyped
        if (it?.kind == Suggest.Kind.TAB && it.tab <= -2) (page as? GeckoPage)?.let { g -> g.resting.getOrNull(-2 - it.tab)?.takeIf { r -> r.url == it.fill }?.let { r ->
            if (sugHost == SugHost.QUICK) closeQuick() else if (sugHost == SugHost.ADDR) closeShelf() else sugClear()
            g.wakeResting(r); showTabs(); return } }
        if (it?.kind == Suggest.Kind.TAB) (page as? GeckoPage)?.let { g -> if (it.tab in 0 until g.tabCount) {
            if (sugHost == SugHost.QUICK) closeQuick() else if (sugHost == SugHost.ADDR) closeShelf() else sugClear()
            g.showTab(it.tab); showTabs(); return } }
        when (sugHost) {
            SugHost.QUICK -> quickGo(t)
            SugHost.ADDR -> go(t)
            SugHost.START -> { sugClear(); val u = t.trim().let { w -> when { w.startsWith("http://") || w.startsWith("https://") -> w; !w.contains(' ') && w.contains('.') -> "https://$w"; else -> searchUrl(w) } }
                getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(page.view.windowToken, 0)
                if (!openInApp(u) { page.load(u) }) page.load(u) }
        }
    }

    private fun quickGo(text: String) {
        val t = text.trim(); if (t.isEmpty()) return
        // R230: an open tab picked from the suggestions: straight there, no "Already open" note (you chose it)
        sugItems.getOrNull(sugAt)?.takeIf { it.kind == Suggest.Kind.TAB && it.fill == t }?.let { sugGo(); return }
        val u = when {
            t.startsWith("http://") || t.startsWith("https://") -> t
            !t.contains(' ') && t.contains('.') -> "https://$t"
            else -> searchUrl(t)
        }
        closeQuick()
        openTab(u)
    }

    // ---------------------------------------------------------------- R156: find on page
    private lateinit var findBar: LinearLayout
    private lateinit var findWords: TextView
    private lateinit var findCount: TextView
    private var findText: String? = null
    private fun buildFindBar(): View {
        // R225: a pill a row high (56) with the chosen ring (3, was 2); the icon 24, 16 in; words 16, the buttons 14 like the strip
        findWords = text("", Design.Type.TITLE, Look.TEXT, true).apply { maxWidth = (FIND_WORDS_W * dp).toInt() }
        findCount = text("", Design.Type.TITLE, Look.MUTED)
        findBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = android.graphics.drawable.GradientDrawable().apply { setColor(Look.RAISED); cornerRadius = Design.Corner.pill(Design.Size.ROW) * dp; setStroke((Look.RING * dp).toInt(), Look.PINE) }
            elevation = FLOAT_Z * dp; setPadding((Design.Space.L * dp).toInt(), 0, (Design.Space.XL * dp).toInt(), 0)
            addView(Glyph(this@MainActivity, Glyph.SEARCH).apply { color = Look.PINE_TEXT }, LinearLayout.LayoutParams((Design.Size.ICON * dp).toInt(), (Design.Size.ICON * dp).toInt()))
            addView(findWords, lp(WRAP_CONTENT, WRAP_CONTENT, Design.Space.M))
            addView(findCount, lp(WRAP_CONTENT, WRAP_CONTENT, Design.Space.M))
            addView(View(this@MainActivity).apply { setBackgroundColor(Design.Veil.PRESS) }, lp((Design.Size.EDGE * dp).toInt().coerceAtLeast(1), (Design.Size.ICON * dp).toInt(), Design.Space.L))
            addView(text("", Design.Type.BODY, Look.TEXT).apply { text = inline.spanned("{LB} {RB}  Previous · Next") }, lp(WRAP_CONTENT, WRAP_CONTENT, Design.Space.L))
            addView(text("", Design.Type.BODY, Look.TEXT).apply { text = inline.spanned("{B}  Done") }, lp(WRAP_CONTENT, WRAP_CONTENT, Design.Space.XL))
            visibility = View.GONE; isClickable = true
        }
        return findBar
    }
    private fun openFindBar(t: String) {
        val g = page as? GeckoPage ?: return
        findText = t; findWords.text = "\u201C$t\u201D"; findCount.text = ""
        (findBar.layoutParams as? FrameLayout.LayoutParams)?.let { it.bottomMargin = hints.height + (Design.Space.L * dp).toInt(); findBar.layoutParams = it }
        findBar.visibility = View.VISIBLE; hints.show("find")
        g.findMode(true)
        g.findClear()       // R157b: the same words again would be "find next" and skip the first match
        g.find(t) { cur, total -> if (findText == t) { if (total == 0) closeFind() else { findCur = cur; findCount.text = "$cur of $total"; findCentre() } } }
    }
    private fun findStep(back: Boolean) {
        val g = page as? GeckoPage ?: return
        tick()
        // R159: the page's selection is folded to the edge of the match each time (see FIND_CENTER), so turning round can
        // land on the same match once; then it simply looks one further
        fun go(again: Boolean) { g.find(null, back) { cur, total -> if (findText != null) {
            if (total == 0) closeFind()
            else if (cur == findCur && total > 1 && !again) go(true)
            else { findCur = cur; findCount.text = "$cur of $total"; findCentre(back) } } } }
        go(false)
    }
    private var findCur = 0
    /** R157 (Emre: the word was sometimes "just out of sight"): the match goes to the middle of what's visible above the find bar. */
    private fun findCentre(back: Boolean = false) {
        if (scale <= 0f) return
        val pad = (findBar.height.takeIf { it > 0 } ?: (Design.Size.ROW * dp).toInt()) + hints.height + (Design.Space.L * dp).toInt()
        findBar.postDelayed({ if (findText != null) page.call("FIND_CENTER", "${pad / scale}|${if (back) 1 else 0}") { r -> Log.i(TAG, "find centre -> $r"); runOnUiThread { findBarUp(r?.contains("low") == true) } } }, 30L)
    }
    /** R160: a match the page can't lift above the find bar (the last lines of a page) gets the bar out of its way: it slides to the top. */
    private fun findBarUp(up: Boolean) {
        val to = if (!up) 0f else -((findBar.parent as? View)?.height ?: 0).toFloat() + findBar.height + 2 * ((findBar.layoutParams as? FrameLayout.LayoutParams)?.bottomMargin ?: 0) - hints.height
        if (findBar.translationY != to) findBar.animate().translationY(to).setDuration(Design.Motion.STANDARD).setInterpolator(Design.Motion.ARRIVE).start()
    }
    private fun closeFind() {
        findBar.animate().cancel(); findBar.translationY = 0f
        if (findText == null) return
        findText = null; findBar.visibility = View.GONE
        (page as? GeckoPage)?.let { it.findClear(); it.findMode(false); page.call("FIND_UNSELECT", "", null) }
        if (shelf.visibility != View.VISIBLE && quick.visibility != View.VISIBLE) hints.show("page")
    }

    // ---------------------------------------------------------------- R176: fix the colours of one part of a page
    // Page tools → Fix a part. The D-pad moves a Pine ring from part to part (its neighbours show faintly), LB and RB pick a
    // bigger or smaller part, A opens the choice bar: left and right flip the part live between Dark, Its own colour and As
    // the site made it; A keeps it (remembered for this site), B puts it back. The bar is built like the note card.
    private lateinit var partBar: LinearLayout
    private lateinit var partTitle: TextView
    private lateinit var partSub: TextView
    private lateinit var partWords: LinearLayout
    private lateinit var partSegs: LinearLayout
    private lateinit var partMain: TextView
    private lateinit var partOther: TextView
    private lateinit var partZoom: TextView        // R178: LB/RB shown on the bar itself (Emre: make it obvious you can go in and out)
    private lateinit var partScope: TextView       // R178: Just this · All N like it, up and down; R180: in Snip, the snips switch (X)
    private lateinit var partUndo: TextView        // R180: Snip's undo, a button on the bar (Emre: Select to undo "isn’t really obvious")
    private var snipN = 0; private var snipOffNow = false
    // R185 (Emre: "is there a way to kind of clear all the SNPs"): hold X in Snip removes every snip on the site. A tap still switches
    // them off and on, so the tap acts on letting go; the pill fills while you hold; Select puts them back until something new is snipped
    private var snipXAt = 0L; private var snipXHeld = false; private var snipHolding = false; private var snipGone = 0
    private var snipFill: android.graphics.drawable.ClipDrawable? = null
    // R189 (Emre picked R188-B): "Your snips" steps through this site's snips on the page itself. Stop -1 is all of them.
    private var partTile: View? = null
    private var snipTour = false; private var tourI = -1; private var tourHere = 0; private var tourOne = false; private var partFixed = 0
    private var partAlike = 1; private var partAll = false; private var partBig = false; private var partSmall = false
    // R179: Snip shares the picker: partKind "snip" hides the ringed part for good (A), Select undoes, X brings all back, hold Y peeks
    private var partKind = "fix"; private var snipCan = true; private var snipBelow = false; private var snipJust = false
    private lateinit var partGlyphFix: View; private lateinit var partGlyphSnip: View; private lateinit var partGlyphText: View
    private var partMode = 0              // 0 off, 1 picking a part, 2 choosing its look
    private var partPage: Page? = null
    private var partBusy = false
    private var partLook = "dark"; private var partWas = "dark"; private var partName = ""
    private val partSw = HashMap<String, String>()
    private val partLooks = listOf("dark", "own", "site")
    private val PART_KEYS = setOf(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER,
        KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_Y, KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.KEYCODE_BUTTON_R2, KeyEvent.KEYCODE_BUTTON_SELECT)
    private fun partLabel(l: String) = when (l) { "own" -> "Its own colour"; "site" -> "As the site made it"; else -> "Dark" }

    private fun buildPartBar(): View {
        // R225: the part bar is the note card's twin (R224): corner 24, 16 inside, a 40 tile at corner 8, the same button pills
        fun pill(main: Boolean) = text("", Design.Type.BODY, if (main) Look.INK else Look.TEXT, true).apply {
            gravity = Gravity.CENTER; setPadding((Design.Space.S * dp).toInt(), 0, (Design.Space.L * dp).toInt(), 0); minHeight = (NOTE_TILE * dp).toInt()
            background = android.graphics.drawable.GradientDrawable().apply { setColor(if (main) Look.PINE else Look.RAISED); cornerRadius = Design.Corner.pill(NOTE_TILE) * dp }
        }
        partTitle = text("Pick a part", Design.Type.TITLE, Look.TEXT, true).apply { isSingleLine = true; ellipsize = null }
        // R181: the part's name gives way first when the bar is full (it ends in "…"); the buttons never do
        partSub = text("", Design.Type.BODY, Look.MUTED).apply { isSingleLine = true; ellipsize = android.text.TextUtils.TruncateAt.END; maxWidth = (PART_SUB_W * dp).toInt() }
        partWords = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; addView(partTitle, lp(WRAP_CONTENT, WRAP_CONTENT)); addView(partSub, lp(WRAP_CONTENT, WRAP_CONTENT, 0f, Design.Space.XS)) }
        partSegs = LinearLayout(this).apply {
            // the looks: 36 pills 4 inside a 44 pill
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; visibility = View.GONE
            background = android.graphics.drawable.GradientDrawable().apply { setColor(Look.SURFACE); cornerRadius = Design.Corner.pill(PART_ROW) * dp }
            val pd = (Design.Space.XS * dp).toInt(); setPadding(pd, pd, pd, pd)
        }
        partMain = pill(true); partOther = pill(false)
        partZoom = text("", Design.Type.BODY, Look.MUTED).apply { isSingleLine = true; ellipsize = null }
        partScope = text("", Design.Type.BODY, Look.TEXT).apply { isSingleLine = true; ellipsize = null; gravity = Gravity.CENTER_VERTICAL
            setPadding((Design.Space.M * dp).toInt(), 0, (Design.Space.L * dp).toInt(), 0); minHeight = (PART_ROW * dp).toInt(); visibility = View.GONE }
        partUndo = pill(false).apply { visibility = View.GONE }
        val tile = FrameLayout(this).apply { partTile = this
            background = android.graphics.drawable.GradientDrawable().apply { setColor(Look.RAISED); cornerRadius = Design.Corner.inner(NOTE_CORNER, Design.Space.L) * dp }
            partGlyphFix = Glyph(this@MainActivity, Glyph.PIPETTE).apply { color = Look.PINE_TEXT }
            partGlyphSnip = Glyph(this@MainActivity, Glyph.SCISSORS).apply { color = Look.PINE_TEXT; visibility = View.GONE }
            partGlyphText = Glyph(this@MainActivity, Glyph.COPY).apply { color = Look.PINE_TEXT; visibility = View.GONE }
            val gs = (Design.Size.ICON * dp).toInt()
            addView(partGlyphFix, FrameLayout.LayoutParams(gs, gs, Gravity.CENTER))
            addView(partGlyphSnip, FrameLayout.LayoutParams(gs, gs, Gravity.CENTER))
            addView(partGlyphText, FrameLayout.LayoutParams(gs, gs, Gravity.CENTER))
        }
        partBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            val pd = (Design.Space.L * dp).toInt(); setPadding(pd, pd, pd, pd); minimumHeight = ((NOTE_TILE + 2 * Design.Space.L) * dp).toInt()
            background = android.graphics.drawable.GradientDrawable().apply { setColor(Look.PANEL); cornerRadius = NOTE_CORNER * dp; setStroke((Design.Size.EDGE * dp).toInt().coerceAtLeast(1), Design.Veil.RIM) }
            elevation = FLOAT_Z * dp
            addView(tile, LinearLayout.LayoutParams((NOTE_TILE * dp).toInt(), (NOTE_TILE * dp).toInt()))
            addView(partWords, lp(WRAP_CONTENT, WRAP_CONTENT, Design.Space.M))
            addView(partZoom, lp(WRAP_CONTENT, WRAP_CONTENT, Design.Space.XL))
            addView(partSegs, lp(WRAP_CONTENT, WRAP_CONTENT, Design.Space.M))
            addView(partScope, lp(WRAP_CONTENT, WRAP_CONTENT, Design.Space.S))
            addView(partUndo, lp(WRAP_CONTENT, WRAP_CONTENT, Design.Space.S))
            addView(partMain, lp(WRAP_CONTENT, WRAP_CONTENT, Design.Space.XL))
            addView(partOther, lp(WRAP_CONTENT, WRAP_CONTENT, Design.Space.S))
            visibility = View.GONE; isClickable = true
        }
        return partBar
    }

    /** One look in the choice bar: a small sample of the colour it gives the part, and its name. The chosen one sits in a Pine ring. */
    private fun partSeg(look: String, chosen: Boolean, can: Boolean) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        // R225: a 36 pill, 12 in at both ends; the chosen one in the ring every chosen thing has (3, was 2); a 16 sample at corner 4
        setPadding((Design.Space.M * dp).toInt(), 0, (Design.Space.M * dp).toInt(), 0); minimumHeight = (Design.Size.TILE * dp).toInt()
        if (chosen) background = android.graphics.drawable.GradientDrawable().apply { setColor(Look.LIT); cornerRadius = Design.Corner.pill(Design.Size.TILE) * dp; setStroke((Look.RING * dp).toInt(), Look.PINE) }
        val c = try { android.graphics.Color.parseColor(partSw[look] ?: "") } catch (_: Exception) { Look.RAISED }
        addView(View(this@MainActivity).apply { background = android.graphics.drawable.GradientDrawable().apply { setColor(c); cornerRadius = Design.Corner.ICON * dp; setStroke((Design.Size.HAIRLINE * dp).toInt().coerceAtLeast(1), Design.Veil.RIM) } },
            LinearLayout.LayoutParams((Design.Size.ICON_XS * dp).toInt(), (Design.Size.ICON_XS * dp).toInt()))
        addView(text(if (can) partLabel(look) else "No own colour", Design.Type.BODY, if (chosen) Look.TEXT else Look.MUTED), lp(WRAP_CONTENT, WRAP_CONTENT, Design.Space.S))
        if (!can) alpha = Design.Dim.OFF
    }
    private fun partCan(l: String) = l != "own" || !partSw["own"].isNullOrEmpty()

    /** The pill a hold on X fills: it says what the hold removes, in the danger colour, and fills from the left. */
    private fun holdPill(words: String) {
        partScope.text = inline.spanned("{X}  $words"); partScope.setTextColor(Look.TEXT)
        val pr = Design.Corner.pill(PART_ROW) * dp; val rs = (Look.RING * dp).toInt()
        val base = android.graphics.drawable.GradientDrawable().apply { cornerRadius = pr; setColor(Look.SURFACE); setStroke(rs, Look.DANGER) }
        // Danger at a third over the surface: white words stay 6.8 : 1 on it
        val fill = android.graphics.drawable.ClipDrawable(android.graphics.drawable.GradientDrawable().apply { cornerRadius = pr; setColor(Look.DANGER_FILL); setStroke(rs, Look.DANGER) },
            Gravity.START, android.graphics.drawable.ClipDrawable.HORIZONTAL)
        partScope.background = android.graphics.drawable.LayerDrawable(arrayOf(base, fill)); snipFill = fill
    }
    /** The X pill at rest, as wide as its hold wording so the bar never shifts when X is held. */
    private fun restPill(words: String, holdWords: String, lit: Boolean, quiet: Boolean = false) {
        partScope.visibility = View.VISIBLE; partScope.text = inline.spanned("{X}  $words"); partScope.setTextColor(if (quiet) Look.MUTED else Look.TEXT)
        partScope.background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = Design.Corner.pill(PART_ROW) * dp
            if (lit) { setColor(Look.LIT); setStroke((Look.RING * dp).toInt(), Look.PINE) } else setColor(Look.SURFACE) }
        partScope.gravity = Gravity.CENTER; partScope.minWidth = 0; partScope.measure(0, 0)
        partScope.minWidth = partScope.measuredWidth + (partScope.paint.measureText(holdWords) - partScope.paint.measureText(words)).coerceAtLeast(0f).toInt() + 1
        if (snipHolding) holdPill(holdWords)
    }
    private fun partPickBar() {
        if (partKind == "text") { tpBar(); return }
        val snip = partKind == "snip"
        partWords.visibility = View.VISIBLE; partSegs.visibility = View.GONE; partScope.visibility = View.GONE; partUndo.visibility = View.GONE
        partOther.visibility = View.VISIBLE; partZoom.alpha = 1f; partMain.alpha = 1f; snipFill = null
        if (snip && snipTour) {         // R189: Your snips, on the page itself
            val all = tourI < 0; val hidden = if (all) !snipOffNow else (!snipOffNow && !tourOne)
            partTitle.text = "Your snips"
            partSub.text = when { snipN == 0 -> "None left on this site"
                all -> "All $snipN on this site" + (if (tourHere < snipN) "  ·  $tourHere on this page" else "") + (if (snipOffNow) "  ·  showing" else "")
                else -> "${tourI + 1} of $tourHere  ·  $partName  ·  ${if (hidden) "hidden" else "showing"}" }
            partSub.maxWidth = (PART_SUB_W_WIDE * dp).toInt()
            partZoom.text = inline.spanned("{DPAD} Next"); partZoom.visibility = if (tourHere > 0) View.VISIBLE else View.GONE
            partMain.text = inline.spanned("{A} " + (if (hidden) "Show " else "Hide ") + (if (all) "them" else "it")); partMain.visibility = if (snipN == 0) View.GONE else View.VISIBLE
            if (snipN > 0) restPill(if (all) "Remove all" else "Remove", if (all) "Remove all $snipN" else "Remove it", lit = false)
            if (snipGone > 0) { partUndo.visibility = View.VISIBLE; partUndo.text = inline.spanned("{SELECT} Put back") }
            partOther.text = inline.spanned("{B} Back")
            hints.show(if (snipHolding) "snip-hold" else "snip-tour"); partFit(); return
        }
        partMain.visibility = View.VISIBLE
        partTitle.text = if (snip) "Snip a part" else "Pick a part"
        partSub.text = if (snip) inline.spanned(when {
                snipJust -> "Snipped  ·  {SELECT} undo"
                !snipCan && partName != "Finding the parts…" -> "$partName  ·  can’t be snipped"
                snipBelow -> "$partName  ·  continues below"
                else -> partName })
            else if (partLook == "dark" || partName.isEmpty()) partName else "$partName  ·  ${partLabel(partLook)}"
        partSub.maxWidth = ((if (snip && snipN > 0) 200 else 300) * dp).toInt()      // room for the whole line unless the bar is full
        // R189: one button for everything about the snips you have: X opens Your snips (it replaces the switch, Undo and hold-X-all on this bar)
        if (snip && snipN > 0) { snipHolding = false; restPill(if (snipOffNow) "Your snips · off" else "Your snips · $snipN", "", lit = !snipOffNow, quiet = snipOffNow) }
        if (snip && snipGone > 0) { partUndo.visibility = View.VISIBLE; partUndo.text = inline.spanned("{SELECT} Put back $snipGone") }
        // R189: Fix a part: resetting every fix is a hold on X (it was a tap), with the same filling pill
        if (!snip && partFixed > 0) restPill("Reset", "Reset all $partFixed", lit = false)
        // R186 (Emre: the bar "is now way too wide and it cuts off some of the text… use icons somehow"): a small box by LB and a
        // big box by RB say "less of the page" and "more of the page" without words; the side that can't go further is faded
        partZoom.text = android.text.SpannableStringBuilder(inline.spanned("{LB} s  b {RB}")).also { t ->
            val dim = android.graphics.Color.argb((Design.Dim.OFF * 255).toInt(), android.graphics.Color.red(Look.MUTED), android.graphics.Color.green(Look.MUTED), android.graphics.Color.blue(Look.MUTED))
            val si = t.indexOf("s"); val bi = t.indexOf("b")
            if (si >= 0) t.setSpan(BoxSpan(0.52f, if (partSmall) Look.TEXT else dim, dp), si, si + 1, 0)
            if (bi >= 0) t.setSpan(BoxSpan(1f, if (partBig) Look.TEXT else dim, dp), bi, bi + 1, 0) }
        partZoom.visibility = if (partBig || partSmall) View.VISIBLE else View.GONE
        partMain.text = inline.spanned(if (snip) "{A} Snip" else "{A} Choose"); partMain.alpha = if (snip && !snipCan) 0.42f else 1f
        partOther.text = inline.spanned("{B} Done")
        hints.show(if (!snip && snipHolding) "snip-hold" else if (snip && snipN > 0) "snip-some" else if (snip) "snip-pick" else "part-pick")
        partFit()
    }
    /** What a hold on X would remove right now: a snip (or all) in Your snips, every fix in Fix a part; null when nothing. */
    private fun holdWhat(): String? = when { partMode != 1 -> null; partKind == "snip" -> if (snipTour && snipN > 0) "snip" else null; partFixed > 0 -> "fix"; else -> null }
    private fun tourShow(o: JSONObject) {
        snipTour = true; tourI = o.optInt("i", -1); tourHere = o.optInt("here"); tourOne = o.optInt("one") == 1; partName = o.optString("name")
        snipN = o.optInt("snips"); snipOffNow = o.optInt("off") == 1; snipGone = o.optInt("gone")
        snipHost().takeIf { it.isNotEmpty() }?.let { snipKnown[it] = snipN to snipOffNow }
        if (partMode == 1) partPickBar()
    }
    private fun tourCall(fn: String, arg: String = "", then: ((JSONObject) -> Unit)? = null) {
        page.call(fn, arg) { r -> runOnUiThread { Log.i(TAG, "$fn -> $r"); val o = partJson(r)
            if (o == null || o.optInt("ok") != 1 || partMode != 1) return@runOnUiThread
            if (o.optInt("tour") == 1) tourShow(o) else { snipTour = false; partShow(o) }
            then?.invoke(o) } }
    }
    private fun snipTourOpen() { tick(); tourCall("SNIPS_OPEN") { showLabel("Your snips", "{A} hides or shows  ·  hold {X} removes") } }
    private fun tourRemove() = tourCall("SNIPS_REMOVE") { o -> val n = o.optInt("removed")
        showLabel(if (n == 1) "Snip removed" else "$n snips removed", "{SELECT} puts ${if (n == 1) "it" else "them"} back") }
    /** R186: the bar can never be wider than the screen. Measured every time it changes: the part's name gives way first, then the
     *  words on the left go altogether (the tile's icon still says where you are). The buttons are never cut off. */
    private fun partFit() {
        val room = (overlay.width.takeIf { it > 0 } ?: Screen.w(this@MainActivity)) - (2 * Design.Space.L * dp).toInt()
        partTitle.visibility = View.VISIBLE; partSub.visibility = View.VISIBLE; partTile?.visibility = View.VISIBLE
        fun wide(): Int { partBar.measure(0, 0); return partBar.measuredWidth }
        var over = wide() - room; if (over <= 0) return
        if (partWords.visibility == View.VISIBLE) {
            val now = minOf(partSub.maxWidth, partSub.measuredWidth); partSub.maxWidth = (now - over).coerceAtLeast((Design.Space.HUGE * dp).toInt())
            over = wide() - room; if (over <= 0) return
            partSub.visibility = View.GONE; over = wide() - room; if (over <= 0) return
            partTitle.visibility = View.GONE; over = wide() - room }
        // the colour choices with "All N" beside them can still be too wide: the tile on the left goes last
        if (over > 0) { partTile?.visibility = View.GONE; over = wide() - room }
        if (over > 0) Log.i(TAG, "part bar still too wide by $over px")
    }
    private fun partLookBar() {
        partSegs.removeAllViews()
        val chev = { left: Boolean -> Glyph(this, Glyph.CHEVRON).apply { color = Look.MUTED; if (left) rotation = 180f } }
        val chevs = partAlike <= 1          // with the Just this · All choice beside it, the bar gives up its side arrows for room
        val cs = (Design.Size.ICON_XS * dp).toInt(); val c4 = (Design.Space.XS * dp).toInt()
        if (chevs) partSegs.addView(chev(true), LinearLayout.LayoutParams(cs, cs).apply { marginStart = c4; marginEnd = c4 })
        partLooks.forEach { l -> partSegs.addView(partSeg(l, l == partLook, partCan(l)), lp(WRAP_CONTENT, WRAP_CONTENT, if (l == "dark") 0f else ROW_GAP)) }
        if (chevs) partSegs.addView(chev(false), LinearLayout.LayoutParams(cs, cs).apply { marginStart = c4; marginEnd = c4 })
        partWords.visibility = View.GONE; partZoom.visibility = View.GONE; partSegs.visibility = View.VISIBLE
        partScopeShow(); partFit()
        partMain.text = inline.spanned("{A} Keep"); partOther.visibility = View.GONE
        hints.show("part-look")
    }
    private fun partJson(r: String?) = try { JSONObject(r ?: "") } catch (_: Exception) { null }

    private fun partOpen(kind: String = "fix") {
        if (page !is GeckoPage) return
        partKind = kind; snipJust = false; snipCan = true; snipBelow = false; snipXAt = 0L; snipXHeld = false; snipHolding = false; snipGone = 0; snipTour = false; partFixed = 0
        partGlyphFix.visibility = if (kind == "snip") View.GONE else View.VISIBLE; partGlyphSnip.visibility = if (kind == "snip") View.VISIBLE else View.GONE; partGlyphText.visibility = View.GONE
        closeFind()
        keyDir = null; heldDir = null; stickDir = null; keyTap = null
        partMode = 1; partPage = page; partBusy = true; partLook = "dark"; partName = "Finding the parts…"
        partPickBar()
        (partBar.layoutParams as? FrameLayout.LayoutParams)?.let { it.bottomMargin = hints.height + (Design.Space.L * dp).toInt(); partBar.layoutParams = it }
        partBar.visibility = View.VISIBLE
        partBarTell()
        page.call("PART_START", kind) { r -> runOnUiThread {
            partBusy = false; val o = partJson(r); Log.i(TAG, "part start -> $r")
            if (partMode == 0) return@runOnUiThread
            if (o == null || o.optInt("ok") != 1) {
                partClose(quiet = true)
                showLabel(if (o?.optString("why") == "dark") "This page keeps its own colours" else "Nothing to pick on this page", if (o?.optString("why") == "dark") "Fix a part works on pages Thimble darkens" else "")
            } else { partShow(o)
                // the switch and the clear-all are taught the moment you come in, once this site has snips
                if (kind == "snip" && snipN > 0) showLabel("$snipN ${if (snipN == 1) "snip" else "snips"} on this site", "{X} shows ${if (snipN == 1) "it" else "them"}") }
        } }
    }
    private fun partShow(o: JSONObject) { partName = o.optString("name"); partLook = o.optString("look", "dark"); partBig = o.optBoolean("bigger"); partSmall = o.optBoolean("smaller")
        snipCan = o.optInt("can", 1) == 1; snipBelow = o.optInt("below") == 1; snipJust = o.optInt("snipped") == 1; if (o.has("fixed")) partFixed = o.optInt("fixed")
        if (o.has("snips")) { snipN = o.optInt("snips"); snipOffNow = o.optInt("off") == 1; snipGone = o.optInt("gone"); snipHost().takeIf { it.isNotEmpty() }?.let { snipKnown[it] = snipN to snipOffNow } }
        if (partMode == 1) partPickBar() }
    private fun snipDo() {
        if (partBusy) return
        if (!snipCan) { showLabel("This part can’t be snipped", "The page itself and boxes you type in stay"); return }
        partBusy = true; tick()
        page.call("SNIP_DO", "") { r -> runOnUiThread { partBusy = false; Log.i(TAG, "snip -> $r"); partJson(r)?.takeIf { it.optInt("ok") == 1 }?.let { partShow(it)
            if (it.optInt("backOn") == 1) showLabel("Snips on again", "Snipping switches this site’s snips back on") } } }
    }
    private fun snipUndo() {
        page.call("SNIP_UNDO", "") { r -> runOnUiThread { Log.i(TAG, "snip undo -> $r"); val o = partJson(r) ?: return@runOnUiThread
            if (o.optInt("ok") == 1) { if (o.has("name")) partShow(o); val n = o.optInt("snips"); showLabel("Back again", if (n == 0) "Nothing snipped on this site now" else "$n still snipped on this site") }
            else showLabel("Nothing to undo", "Nothing is snipped on this site") } }
    }
    private fun snipClearAll() {
        page.call("SNIP_CLEAR", "") { r -> runOnUiThread { Log.i(TAG, "snip clear -> $r"); val o = partJson(r)
            if (o == null || o.optInt("ok") != 1) { if (partMode == 1) partPickBar(); return@runOnUiThread }
            val n = o.optInt("cleared"); if (o.has("name") && partMode == 1) partShow(o) else { snipN = 0; snipOffNow = false; snipGone = n; if (partMode == 1) partPickBar() }
            snipHost().takeIf { it.isNotEmpty() }?.let { snipKnown[it] = 0 to false }; snipChipShow(0, false)
            showLabel("$n ${if (n == 1) "snip" else "snips"} removed from this site", "{SELECT} puts ${if (n == 1) "it" else "them"} back") } }
    }
    private fun snipRestore() {
        page.call("SNIP_RESTORE", "") { r -> runOnUiThread { Log.i(TAG, "snip restore -> $r"); val o = partJson(r) ?: return@runOnUiThread
            if (o.optInt("ok") != 1) { showLabel("Nothing to put back", ""); return@runOnUiThread }
            if (o.has("name") && partMode == 1) partShow(o)
            val n = o.optInt("snips"); snipHost().takeIf { it.isNotEmpty() }?.let { snipKnown[it] = n to false }; snipChipShow(n, false)
            showLabel("Snips put back", "$n ${if (n == 1) "part" else "parts"} hidden on this site again") } }
    }
    private fun snipReset() {
        page.call("SNIP_RESET", "") { r -> runOnUiThread { partJson(r)?.let { if (it.has("name")) partShow(it) }; showLabel("Every snipped part is back", "") } }
    }
    /** R178: when the part has twins (the same kind, the same colours, like every red link), up and down choose this one or all of them. */
    private fun partScopeShow() {
        if (partAlike <= 1) { partScope.visibility = View.GONE; return }
        partScope.visibility = View.VISIBLE; partScope.minWidth = 0; partScope.gravity = Gravity.CENTER_VERTICAL
        partScope.text = inline.spanned(if (partAll) "{DPAD}  All $partAlike" else "{DPAD}  Just this")
        partScope.setTextColor(if (partAll) Look.TEXT else Look.MUTED)
        partScope.background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = Design.Corner.pill(PART_ROW) * dp
            if (partAll) { setColor(Look.LIT); setStroke((Look.RING * dp).toInt(), Look.PINE) } else setColor(Look.SURFACE) }
    }
    private fun partScopeSet(all: Boolean) {
        if (partAlike <= 1 || all == partAll) return
        partAll = all; partScopeShow(); tick()
        page.call("PART_SCOPE", if (all) "1" else "0") { r -> Log.i(TAG, "part scope $all -> $r") }
    }
    private var partNext: String? = null
    private var partScrolledAt = 0L
    /** R181 (Emre: "sometimes things are also hidden behind the little bar"): the page learns where the bar starts, so a lit part is brought out from under it. */
    private fun partBarTell() { partBar.post {
        val pv = page.view; val loc = IntArray(2); val bl = IntArray(2); pv.getLocationOnScreen(loc); partBar.getLocationOnScreen(bl)
        if (pv.height > 0) page.call("PART_BAR", "%.3f".format(java.util.Locale.ROOT, ((bl[1] - loc[1]).toFloat() / pv.height).coerceIn(0.3f, 1f)), null) } }
    private fun partMove(d: String) {
        if (partBusy) { partNext = d; return }       // a press while the page is still answering the last one is kept, not lost
        partBusy = true
        page.call("PART_MOVE", d) { r -> runOnUiThread { partBusy = false; partNext?.let { n -> partNext = null; if (partMode == 1) page.view.post { partMove(n) } }
            val o = partJson(r) ?: return@runOnUiThread
            Log.i(TAG, "part move $d -> $r"); if (o.optInt("ok") == 1) { if (o.optInt("edge") != 1) tick(); partShow(o) } } }
    }
    private fun partChoose() {
        if (partBusy) return
        partBusy = true; tick()
        page.call("PART_CHOOSE", "") { r -> runOnUiThread { partBusy = false; val o = partJson(r); Log.i(TAG, "part choose -> $r")
            if (o == null || o.optInt("ok") != 1 || partMode != 1) return@runOnUiThread
            partSw.clear(); partSw["dark"] = o.optString("dark"); partSw["own"] = o.optString("own"); partSw["site"] = o.optString("site")
            partWas = o.optString("look", "dark"); partLook = partWas; partName = o.optString("name", partName); partAlike = o.optInt("alike", 1); partAll = false
            partMode = 2; partLookBar() } }
    }
    /** Left and right: the next look, straight onto the page (a look the part can't have is stepped over). */
    private fun partStep(by: Int) {
        val can = partLooks.filter { partCan(it) }
        val next = can.getOrNull(can.indexOf(partLook) + by) ?: return
        partLook = next; partLookBar(); tick()
        page.call("PART_LOOK", next) { r -> Log.i(TAG, "part look $next -> $r") }
    }
    private fun partKeep() {
        val l = partLook; val all = partAll; val count = partAlike
        page.call("PART_KEEP", l) { r -> runOnUiThread { val n = partJson(r)?.optInt("fixed") ?: 0; partFixed = n; Log.i(TAG, "part keep $l -> $r")
            val what = (if (l == "dark") "Dark again" else partLabel(l)) + (if (all) "  ·  all $count of them" else "")
            showLabel(what, if (n == 0) "No fixes on this site" else "$n ${if (n == 1) "fix" else "fixes"} on this site") } }
        partMode = 1; partPickBar(); tick()
    }
    private fun partBack() {
        if (partAll) page.call("PART_SCOPE", "0", null)
        if (partLook != partWas) page.call("PART_LOOK", partWas, null)
        partAll = false; partLook = partWas; partMode = 1; partPickBar(); tick()
    }
    private fun partReset() {
        page.call("PART_RESET", "") { _ -> runOnUiThread { partLook = "dark"; partFixed = 0; if (partMode == 1) partPickBar(); showLabel("Every part here is dark again", "") } }
    }
    // ---------------------------------------------------------------- R243 (R242-B): picking text with the controller
    // Hold A on text: the piece you most likely meant lights up. It reuses Fix a part's bar (the same card at the bottom), so
    // picking looks and works like picking a part: LB and RB smaller or bigger, the D-pad fine-tunes, A copies, X more, B cancels.
    private var tpAsked = false
    private var tpText = ""; private var tpWords = 0; private var tpLvl = ""; private var tpChoice = 0; private var tpNext: Pair<String, String>? = null
    private val tpChoices get() = listOf(Triple(Glyph.COPY, "Copy", "Copy"), Triple(Glyph.SEARCH, "Search for it", "Search"), Triple(Glyph.TRANSLATE, "Translate", "Translate"), Triple(Glyph.SHARE, "Share", "Share"))
    private fun tpTry(x: Float, y: Float) {
        val g = page as? GeckoPage ?: return; if (scale <= 0f) return
        val bar = ((overlay.height - (hints.height + (Design.Space.L + 96f) * dp)) / overlay.height.coerceAtLeast(1)).coerceIn(0.4f, 0.9f)
        g.call("HOLD_AT", "${x / scale},${y / scale},${"%.3f".format(java.util.Locale.ROOT, bar)}") { r -> runOnUiThread {
            // R249 (audit): the log says what kind of thing was found, never the words themselves
            val o = partJson(r); Log.i(TAG, "hold at -> ok=${o?.optInt("ok")} ${o?.optJSONObject("media")?.optString("kind") ?: o?.optString("why") ?: ""}")
            // R247 (R246-S1 to S3): a picture or a video under A: its own menu, opened while A is still held
            o?.optJSONObject("media")?.let { m -> if (aDown && page === g && partMode == 0 && pop == null) {
                aDown = false; touch(MotionEvent.ACTION_CANCEL); overlay.held = false; overlay.holdFrom = 0L; overlay.invalidate()
                holdOpening = true; val md = Media.from(m); linkMenuOpen(md.link.ifEmpty { null }, if (md.kind == "pic") md.src else null, md.alt.ifEmpty { null }, media = md, at = x to y) }
                return@runOnUiThread }
            if (o == null || o.optInt("ok") != 1 || page !== g || partMode != 0 || pop != null) { if (o?.optInt("ok") == 1) g.call("TPICK_END", "", null); return@runOnUiThread }
            // the press that was going to the page is called off: letting go of A must not tap
            if (aDown) { aDown = false; touch(MotionEvent.ACTION_CANCEL); overlay.held = false; overlay.holdFrom = 0L; overlay.invalidate() }
            closeFind(); keyDir = null; heldDir = null; stickDir = null; keyTap = null
            partKind = "text"; partMode = 1; partPage = g; partBusy = false; g.picking = true; tpChoice = 0
            partGlyphFix.visibility = View.GONE; partGlyphSnip.visibility = View.GONE; partGlyphText.visibility = View.VISIBLE
            (partBar.layoutParams as? FrameLayout.LayoutParams)?.let { it.bottomMargin = hints.height + (Design.Space.L * dp).toInt(); partBar.layoutParams = it }
            tpTake(o); partBar.visibility = View.VISIBLE; tick() } }
    }
    private fun tpTake(o: JSONObject) { tpText = o.optString("t"); tpWords = o.optInt("w"); tpLvl = o.optString("lvl"); partSmall = o.optInt("small") == 1; partBig = o.optInt("big") == 1; partPickBar() }
    private fun tpCall(fn: String, arg: String) {
        if (partBusy) { tpNext = fn to arg; return }
        partBusy = true
        page.call(fn, arg) { r -> runOnUiThread { partBusy = false
            val o = partJson(r); if (partMode != 0 && partKind == "text" && o != null && o.optInt("ok") == 1) { if (o.optInt("edge") != 1) tick(); tpTake(o) }
            tpNext?.let { (f, a) -> tpNext = null; if (partMode == 1 && partKind == "text") tpCall(f, a) } } }
    }
    private fun tpDir(d: Dir) {
        if (partMode == 2) { if (d == Dir.LEFT || d == Dir.RIGHT) { val n = (tpChoice + if (d == Dir.LEFT) -1 else 1).coerceIn(0, tpChoices.size - 1); if (n != tpChoice) { tpChoice = n; tick(); tpBar() } }; return }
        tpCall("TPICK_NUDGE", when (d) { Dir.UP -> "u"; Dir.DOWN -> "d"; Dir.LEFT -> "l"; else -> "r" })
    }
    private fun tpKey(code: Int, down: Boolean): Boolean {
        when (code) {
            KeyEvent.KEYCODE_DPAD_UP -> { menuKey(Dir.UP, down, ::partDir); return true }
            KeyEvent.KEYCODE_DPAD_DOWN -> { menuKey(Dir.DOWN, down, ::partDir); return true }
            KeyEvent.KEYCODE_DPAD_LEFT -> { menuKey(Dir.LEFT, down, ::partDir); return true }
            KeyEvent.KEYCODE_DPAD_RIGHT -> { menuKey(Dir.RIGHT, down, ::partDir); return true }
        }
        if (!down) return true
        if (partMode == 1) when (code) {
            KeyEvent.KEYCODE_BUTTON_L1 -> tpCall("TPICK_SIZE", "-1")
            KeyEvent.KEYCODE_BUTTON_R1 -> tpCall("TPICK_SIZE", "1")
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> tpDo(0)
            KeyEvent.KEYCODE_BUTTON_X -> { partMode = 2; tpChoice = 0; tick(); tpBar() }
            KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BACK -> partClose()
            else -> { partClose(); return false }
        } else when (code) {
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> tpDo(tpChoice)
            KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_BUTTON_X -> { partMode = 1; tick(); tpBar() }
            else -> { partClose(); return false }
        }
        return true
    }
    private fun tpShort(t: String, n: Int) = if (t.length <= n) t else t.take(n).trimEnd() + "…"
    /** The bar while picking text: what is picked (in quotes, cut short with "…") and how much, then the buttons. */
    private fun tpBar() {
        partWords.visibility = View.VISIBLE; partUndo.visibility = View.GONE; snipFill = null
        partTitle.text = "“${tpShort(tpText, 26)}”"
        partSub.text = when (tpLvl) { "sentence" -> "Sentence  ·  $tpWords words"; "paragraph" -> "Paragraph  ·  $tpWords words"; else -> if (tpWords == 1) "1 word" else "$tpWords words" }
        partSub.maxWidth = (PART_SUB_W_WIDE * dp).toInt()
        if (partMode == 2) {
            partZoom.visibility = View.GONE; partScope.visibility = View.GONE; partSegs.visibility = View.VISIBLE; partSegs.removeAllViews()
            tpChoices.forEachIndexed { k, (ic, label, _) -> partSegs.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding((Design.Space.M * dp).toInt(), 0, (Design.Space.M * dp).toInt(), 0); minimumHeight = (Design.Size.TILE * dp).toInt()
                if (k == tpChoice) background = android.graphics.drawable.GradientDrawable().apply { setColor(Look.LIT); cornerRadius = Design.Corner.pill(Design.Size.TILE) * dp; setStroke((Look.RING * dp).toInt(), Look.PINE) }
                addView(Glyph(this@MainActivity, ic).apply { color = if (k == tpChoice) Look.TEXT else Look.MUTED }, LinearLayout.LayoutParams((Design.Size.ICON_XS * dp).toInt(), (Design.Size.ICON_XS * dp).toInt()))
                addView(text(label, Design.Type.BODY, if (k == tpChoice) Look.TEXT else Look.MUTED), lp(WRAP_CONTENT, WRAP_CONTENT, Design.Space.S))
            }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { if (k > 0) marginStart = (Design.Space.XS * dp).toInt() }) }
            partMain.text = inline.spanned("{A} " + tpChoices[tpChoice].third); partOther.text = inline.spanned("{B} Back")
            hints.show("text-more")
        } else {
            partSegs.visibility = View.GONE
            // the same small and big boxes as Fix a part: LB a smaller piece, RB a bigger one; the side that can't go further fades
            partZoom.text = android.text.SpannableStringBuilder(inline.spanned("{LB} s  b {RB}")).also { t ->
                val dim = android.graphics.Color.argb((Design.Dim.OFF * 255).toInt(), android.graphics.Color.red(Look.MUTED), android.graphics.Color.green(Look.MUTED), android.graphics.Color.blue(Look.MUTED))
                val si = t.indexOf("s"); val bi = t.indexOf("b")
                if (si >= 0) t.setSpan(BoxSpan(0.52f, if (partSmall) Look.TEXT else dim, dp), si, si + 1, 0)
                if (bi >= 0) t.setSpan(BoxSpan(1f, if (partBig) Look.TEXT else dim, dp), bi, bi + 1, 0) }
            partZoom.visibility = if (partBig || partSmall) View.VISIBLE else View.GONE
            restPill("More", "More", lit = false)
            partMain.text = inline.spanned("{A} Copy"); partOther.text = inline.spanned("{B} Cancel")
            hints.show("text-pick")
        }
        partMain.alpha = 1f; partMain.visibility = View.VISIBLE; partOther.visibility = View.VISIBLE
        partFit()
    }
    private fun tpDo(i: Int) {
        val t = tpText; val g = page as? GeckoPage; partClose(quiet = true)
        if (t.isBlank()) return
        tick()
        when (i) {
            0 -> { getSystemService(android.content.ClipboardManager::class.java)?.setPrimaryClip(android.content.ClipData.newPlainText("text", t)); showLabel("Copied", "“${tpShort(t, 36)}”") }
            1 -> if (g?.newTab(searchUrl(t.take(300))) == true) showTabs()
            2 -> if (g?.newTab("https://www.deepl.com/translator#auto/${java.util.Locale.getDefault().language.ifEmpty { "en" }}/" + Uri.encode(t.take(1500))) == true) showTabs()
            else -> shareText(t)
        }
    }

    private fun partClose(quiet: Boolean = false) {
        if (partMode == 0) return
        if (partKind == "text") { val p = partPage; partMode = 0; partPage = null; partBusy = false; tpNext = null; partBar.visibility = View.GONE
            (p as? GeckoPage)?.picking = false; p?.call("TPICK_END", "", null); partKind = "fix"
            if (shelf.visibility != View.VISIBLE && quick.visibility != View.VISIBLE) hints.show("page"); return }
        val p = partPage; partMode = 0; partPage = null; partBusy = false; val snip = partKind == "snip"
        partBar.visibility = View.GONE
        if (snip && snipTour) p?.call("SNIPS_CLOSE", "", null); snipTour = false
        p?.call("PART_END", "") { r -> runOnUiThread { val n = partJson(r)?.optInt("fixed") ?: 0
            if (!quiet && !snip && n > 0) showLabel("$n ${if (n == 1) "fix" else "fixes"} on this site", "Page tools › Fix a part to change them") } }
        if (snip && !quiet) p?.call("SNIP_COUNT", "") { r -> runOnUiThread { val n = partJson(r)?.optInt("snips") ?: 0
            val off = partJson(r)?.optInt("off") == 1; snipHost().takeIf { it.isNotEmpty() }?.let { snipKnown[it] = n to off }; updateSnipChip()
            if (n > 0) showLabel("$n ${if (n == 1) "part" else "parts"} snipped on this site", "The scissors in the address bar switch them off and on") } }
        if (shelf.visibility != View.VISIBLE && quick.visibility != View.VISIBLE) hints.show("page")
    }
    /** One direction while fixing a part, from a key, the D-pad's stick-like signal or the left stick. A held direction repeats
     *  through the parts but never wraps in the choice bar. */
    private fun partDir(d: Dir) {
        if (partKind == "text") { tpDir(d); return }
        if (partMode == 1 && snipTour) tourCall("SNIPS_STEP", if (d == Dir.LEFT || d == Dir.UP) "-1" else "1")
        else if (partMode == 1) partMove(when (d) { Dir.UP -> "u"; Dir.DOWN -> "d"; Dir.LEFT -> "l"; else -> "r" })
        else if (partMode == 2 && (d == Dir.LEFT || d == Dir.RIGHT)) partStep(if (d == Dir.LEFT) -1 else 1)
        else if (partMode == 2) partScopeSet(d == Dir.DOWN)
    }
    /** The buttons while fixing a part. The D-pad and the left stick pick (the page's own steering rests meanwhile). */
    private fun partKey(code: Int, down: Boolean): Boolean {
        if (partKind == "text") return tpKey(code, down)
        // the D-pad goes through menuKey (down and up), so its key and its stick-like signal count as one press
        when (code) {
            KeyEvent.KEYCODE_DPAD_UP -> { menuKey(Dir.UP, down, ::partDir); return true }
            KeyEvent.KEYCODE_DPAD_DOWN -> { menuKey(Dir.DOWN, down, ::partDir); return true }
            KeyEvent.KEYCODE_DPAD_LEFT -> { menuKey(Dir.LEFT, down, ::partDir); return true }
            KeyEvent.KEYCODE_DPAD_RIGHT -> { menuKey(Dir.RIGHT, down, ::partDir); return true }
        }
        // R189: X. In Snip a tap opens Your snips. Where holding X removes (a snip in Your snips, every fix in Fix a part) the
        // frame loop counts the hold and fills the pill; a tap there only says so.
        if (partMode == 1 && code == KeyEvent.KEYCODE_BUTTON_X) {
            if (partKind == "snip" && !snipTour) { if (down && snipN > 0 && !partBusy) snipTourOpen(); return true }
            if (down) { if (snipXAt == 0L && holdWhat() != null && !partBusy) { snipXAt = SystemClock.uptimeMillis(); snipXHeld = false } }
            else { val at = snipXAt; val shown = snipHolding; snipXAt = 0L; snipHolding = false
                if (at != 0L && !snipXHeld) { if (SystemClock.uptimeMillis() - at < HOLD) showLabel("Hold {X} to remove", "Let go early and nothing happens"); if (shown) partPickBar() }
                snipXHeld = false }
            return true
        }
        if (!down) return true
        if (partKind == "snip" && partMode == 1 && snipTour) when (code) {
            KeyEvent.KEYCODE_BUTTON_L1 -> tourCall("SNIPS_STEP", "-1"); KeyEvent.KEYCODE_BUTTON_R1 -> tourCall("SNIPS_STEP", "1")
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> if (snipN > 0) { tick(); tourCall("SNIPS_TOGGLE") }
            KeyEvent.KEYCODE_BUTTON_SELECT -> if (snipGone > 0) tourCall("SNIPS_BACK") { showLabel("Put back", "") } else showLabel("Nothing to put back", "")
            KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BACK -> tourCall("SNIPS_CLOSE")
        } else if (partKind == "snip" && partMode == 1) when (code) {
            KeyEvent.KEYCODE_BUTTON_L1 -> partMove("small"); KeyEvent.KEYCODE_BUTTON_R1 -> partMove("big")
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> snipDo()
            KeyEvent.KEYCODE_BUTTON_SELECT -> if (snipN == 0 && snipGone > 0) snipRestore() else snipUndo()
            KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BACK -> partClose()
        } else if (partMode == 1) when (code) {
            KeyEvent.KEYCODE_BUTTON_L1 -> partMove("small"); KeyEvent.KEYCODE_BUTTON_R1 -> partMove("big")
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> partChoose()
            KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BACK -> partClose()
        } else when (code) {
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> partKeep()
            KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BACK -> partBack()
        }
        return true
    }

    // ---------------------------------------------------------------- R156: a screenshot of the page
    private lateinit var shotFlash: View
    /** R157: the camera in the menu: this screen or the whole page (Settings → Browsing → Screenshot button); holding A on it
     *  takes the other one. Saved full size as PNG to Pictures/Thimble, and listed in Downloads with your other files. */
    private fun takeScreenshot(whole: Boolean = tune["shot"] == 1) {
        val g = page as? GeckoPage ?: return
        snd(Sounds.Cue.SHOT); quietly()
        closeShelf()
        val host = hostOf(page.url).ifEmpty { "start page" }
        if (whole && page.maxScrollY() > 8) { shootWhole(g, host); return }
        g.snapshot { b ->
            if (b == null) { showLabel("Couldn’t take a screenshot", "Try again in a moment"); return@snapshot }
            shotFeedback(); saveShot(g, b, host, "")
        }
    }
    private fun shotFeedback() {
        tick()
        if (!calm) { shotFlash.animate().cancel(); shotFlash.visibility = View.VISIBLE; shotFlash.alpha = 0.5f
            shotFlash.animate().alpha(0f).setDuration(Design.Motion.SLOW).setInterpolator(Design.Motion.ARRIVE).withEndAction { shotFlash.visibility = View.GONE }.start() }
    }
    private fun saveShot(g: GeckoPage, b: android.graphics.Bitmap, host: String, extra: String) {
        Thread {
            val name = "Thimble ${host.replace(Regex("[^A-Za-z0-9.-]"), " ").trim()}$extra ${java.text.SimpleDateFormat("yyyy-MM-dd HH.mm.ss", java.util.Locale.UK).format(java.util.Date())}.png"
            var size = 0L
            val uri = try {
                val cv = android.content.ContentValues().apply {
                    put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, name); put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Thimble"); put(android.provider.MediaStore.Images.Media.IS_PENDING, 1) }
                val u = contentResolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv) ?: throw IllegalStateException("no place")
                contentResolver.openOutputStream(u)?.use { o -> val c = object : java.io.FilterOutputStream(java.io.BufferedOutputStream(o, 1 shl 16)) { override fun write(x: Int) { size++; out.write(x) }; override fun write(a: ByteArray, off: Int, len: Int) { size += len; out.write(a, off, len) } }
                    b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, c); c.flush() }
                cv.clear(); cv.put(android.provider.MediaStore.Images.Media.IS_PENDING, 0); contentResolver.update(u, cv, null, null); u
            } catch (e: Throwable) { Log.w(TAG, "screenshot: $e"); null }
            val wh = "${b.width}×${b.height}"
            b.recycle()
            runOnUiThread {
                if (uri == null) { showLabel("Couldn’t save the screenshot", "Free some space and try again"); return@runOnUiThread }
                Log.i(TAG, "screenshot saved: $name $wh ${size / 1024} KB")
                // R157: it shows in Downloads with your other files (Pictures)
                g.rememberDownload(GeckoPage.Download(name, uri, "image/png", size, site = host, from = g.url ?: "").apply { done = size; finished = true; shot = true }, 0)
                postNote(Note("shot", "${SystemClock.uptimeMillis()}", if (extra.isEmpty()) "Screenshot saved" else "Whole page saved", "In Pictures › Thimble", question = true, yes = "Share", no = "Done", oneTap = true, glyph = Glyph.CAMERA) { yes ->
                    if (yes) try { startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share screenshot")) } catch (_: Exception) { } })
            }
        }.start()
    }
    /** R157: the whole page, top to bottom: the page moves one screen at a time and each screen is laid under the last, at full
     *  size. Bars fixed to the screen (headers, cookie and chat buttons) show once, at the top, not on every screen. Very long
     *  pages stop at 16 screens. B stops it; the page goes back to where you were. */
    private var shooting = false
    private fun shootWhole(g: GeckoPage, host: String) {
        val h = page.view.height; val w = page.view.width
        val max = page.maxScrollY(); val startY = page.scrollY
        if (h <= 0 || w <= 0) return
        val screens = ((max + h + h - 1) / h)
        var cap = min(screens, 16)
        var out: android.graphics.Bitmap? = null
        while (out == null && cap >= 2) { out = try { android.graphics.Bitmap.createBitmap(w, min(max + h, cap * h), android.graphics.Bitmap.Config.ARGB_8888) } catch (_: OutOfMemoryError) { cap -= 4; null } }
        val bmp = out ?: run { takeScreenshot(false); return }
        val canvas = android.graphics.Canvas(bmp)
        val last = min(max, bmp.height - h)
        shooting = true; letGo()
        pill.showText("Whole page · 1 of $cap")
        page.call("SHOT_PREP", "1", null)
        var y = 0; var n = 0
        fun finish(ok: Boolean) {
            shooting = false; g.exact = false
            page.call("SHOT_DONE", "", null)
            page.scrollTo(0, startY)
            if (!ok) { bmp.recycle(); pill.showText("Screenshot stopped"); return }
            shotFeedback()
            saveShot(g, bmp, host, if (screens > cap) " (top $cap screens)" else " (whole page)")
        }
        fun step() {
            g.exact = true; page.scrollTo(0, y)
            page.view.postDelayed({
                if (!shooting) { finish(false); return@postDelayed }
                g.snapshot { b ->
                    if (b == null || !shooting) { b?.recycle(); finish(false); return@snapshot }
                    canvas.drawBitmap(b, 0f, y.toFloat(), null); b.recycle(); n++
                    if (n == 1) page.call("SHOT_PREP", "2", null)
                    if (y >= last) finish(true)
                    else { y = min(y + h, last); pill.showText("Whole page · ${n + 1} of $cap"); step() }
                }
            }, if (n == 0) 120L else 240L)
        }
        page.scrollTo(0, 0); page.view.postDelayed({ step() }, 160L)
    }

    private fun showKeyboard() {
        address.requestFocus()
        getSystemService(InputMethodManager::class.java)?.showSoftInput(address, InputMethodManager.SHOW_IMPLICIT)
    }

    private fun openShelf() {
        val t0 = SystemClock.uptimeMillis()
        if (shelf.visibility != View.VISIBLE) snd(Sounds.Cue.MENU_OPEN)
        shelf.post { Log.i(TAG, "menu shown in ${SystemClock.uptimeMillis() - t0} ms") }      // test only (R156)
        letGo(); keyDir = null; keyTap = null
        shelfOpenState()
        val tf = SystemClock.uptimeMillis()
        // R269 (Emre: "2. A"): the cards were built ahead while the menu was closed; they're used only if nothing they show has
        // changed since, otherwise the menu is built now, as before
        val ahead = shelfAheadSig != null && shelfAheadSig == shelfSig() && tabStrip.childCount > 0
        shelfAheadSig = null; stageHost.removeCallbacks(shelfAheadRun)
        if (!ahead) fillShelf(0L)
        if (Lab.on) Log.i(TAG, "menu ${if (ahead) "built ahead" else "built now"}")
        if (Lab.on) { val fillMs = SystemClock.uptimeMillis() - tf      // R269, test only: where the menu's first frame goes
            val vto = shelf.viewTreeObserver; var done = false
            val l = object : android.view.ViewTreeObserver.OnPreDrawListener { override fun onPreDraw(): Boolean {
                if (!done) { done = true; Log.i(TAG, "menu timing fill=${fillMs} ms to-draw=${SystemClock.uptimeMillis() - t0} ms"); shelf.post { try { shelf.viewTreeObserver.removeOnPreDrawListener(this) } catch (_: Exception) { } } }
                return true } }
            vto.addOnPreDrawListener(l) }
        // R234: once, the next time the menu opens; after the menu has its height, so the note sits above it, not behind it
        if (restBatch.isNotEmpty()) shelf.postDelayed({ if (shelf.visibility == View.VISIBLE && shelf.height > 0) restNote() }, Design.Motion.SLOW)
        page.view.isFocusable = false
        overlay.visibility = View.INVISIBLE                  // the page's frame and pointer never show through the menu
        // R158 (Emre: "a little animation… nice and snappy"): it rises 16 dp into place over 130 ms, already half there in the
        // first frame. Closing stays instant, so a press after it always reaches the page.
        shelf.animate().cancel()
        if (shelf.visibility != View.VISIBLE) { shelf.alpha = 0.45f; shelf.translationY = Design.Space.L * dp }
        shelf.visibility = View.VISIBLE
        shelf.animate().alpha(1f).translationY(0f).setDuration(Design.Motion.FAST).setInterpolator(Design.Motion.ARRIVE).start()
        if (tabPicsOn()) shelf.postDelayed({ if (shelf.visibility == View.VISIBLE) keepSnapshot() }, Design.Motion.FAST + 40)   // R155: the tab you're on gets a fresh picture as the menu opens (R269: once it has risen, so the rise stays smooth)
        hints.show("menu")
        tabScroll.snap = true                              // R135: the menu opens with your tab already in view, nothing slides in
        homeSpot().let { choose(it) }
        if (notes.shown != null) shelf.post { showNote() }
    }

    /** R303: the menu closes as part of something with its own sound (a screenshot, a new tab): only that one is heard. */
    private var shelfQuiet = false
    private fun quietly() { shelfQuiet = true; stageHost.postDelayed({ shelfQuiet = false }, 400L) }
    private fun closeShelf() {
        if (shelf.visibility == View.VISIBLE && !shelfQuiet && SystemClock.uptimeMillis() - lastChooseAt > 700L) snd(Sounds.Cue.MENU_CLOSE)
        if (::sug.isInitialized && sugHost == SugHost.ADDR) sugClear(showOpts = false)
        popClose(); if (tabMoving >= 0) tabMoveEnd(true)
        tabPickEnd(rebuild = false)
        heldDir = null; stickDir = null; keyDir = null; keyTap = null
        getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(address.windowToken, 0)
        shelf.animate().cancel(); shelf.alpha = 1f; shelf.translationY = 0f
        shelf.visibility = View.INVISIBLE      // R269: laid out but unseen, so the next open only has to draw (every check asks for VISIBLE)
        shelfAheadSoon()
        if (notes.shown != null) showNote()
        overlay.visibility = View.VISIBLE
        hints.show("page")
        syncStartProt()
        pageTakesFocus()
        page.view.requestFocus()
        // R154: back on the page, nothing is lit until you use the stick or the D-pad (it used to light whatever sat mid-screen)
    }

    private fun menuPrivateTab(g: GeckoPage) { snd(Sounds.Cue.NEW_TAB); quietly(); closeShelf(); openPrivate(g) }
    private fun openPrivate(g: GeckoPage) {
        veil.animate().cancel(); veil.alpha = 0.6f
        if (g.newPrivateTab(privateStartUrl())) { veilFrom = SystemClock.uptimeMillis(); pill.showTabs(tabList(g), secAt(g), opened = secAt(g)) } else veil.alpha = 0f
    }

    /** X in the menu, or the New tab card: a new tab, and the address ready to type into. */
    private fun menuNewTab() {
        if (page !is GeckoPage) { note("Tabs need Firefox’s engine. Switch it in Settings."); return }
        val g = page as GeckoPage
        snd(Sounds.Cue.NEW_TAB); quietly()
        startCover { if (if (menuGroup != g.tabGroup(g.tabIndex) || g.isPrivate) g.newTabIn(startUrl(), menuGroup) else page.newTab(startUrl())) { address.setText(""); fillShelf(0L); tabArrives(g.tabIndex) } }
    }

    /**
     * R151: a new tab card arrives next to the one you were on: the cards after it slide over to make room and the new card
     * grows in, 180 ms, and the choice steps onto it like a D-pad step (no jump up to the address). Up from there to type.
     */
    private fun tabArrives(i: Int) {
        val g = page as? GeckoPage ?: return
        val card = shelf.findViewWithTag<View>("tab$i") ?: return
        choose(card, true)
        if (calm) return
        val step = (CARD_W + Design.Space.S) * dp
        val after = g.inSec(menuSec()).filter { it > i }.mapNotNull { shelf.findViewWithTag<View>("tab$it") } + listOfNotNull(shelf.findViewWithTag<View>("newtab"))
        val ease = Design.Motion.ARRIVE
        after.forEach { v -> v.translationX = -step; v.animate().translationX(0f).setDuration(Design.Motion.STANDARD).setInterpolator(ease).start() }
        card.alpha = 0f; card.scaleX = 0.92f; card.scaleY = 0.92f
        card.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(Design.Motion.STANDARD).setInterpolator(ease).start()
    }

    private fun go(text: String) {
        val t = text.trim()
        if (t.isEmpty()) return
        val u = when {
            t.startsWith("http://") || t.startsWith("https://") -> t
            !t.contains(' ') && t.contains('.') -> "https://$t"
            else -> searchUrl(t)
        }
        // R228: a typed address that's open in another tab goes there; one with its own app opens it
        closeShelf()
        if (openInApp(u) { page.load(u) }) return
        val g = page as? GeckoPage; val at = g?.findOpen(u) ?: -1
        if (g != null && at >= 0 && at != g.tabIndex) { g.showTab(at); alreadyNote(at, u); return }
        page.load(u)
    }

    /** Fills the menu: the thimble's count, the tabs, the quick row and, when asked for, the downloads. */
    /** The state the menu always opens in (its first section, nothing folded, the address on show). */
    private fun shelfOpenState() {
        address.setText(shownAddress())
        showDownloads = (page as? GeckoPage)?.downloads?.any { !it.finished && !it.failed } == true
        menuNote.visibility = View.GONE; noteUntil = 0L; menuSay = ""; menuFold = null
        menuPrivate = (page as? GeckoPage)?.isPrivate == true; menuResting = false; secRing = null; rowMemory.clear()
        menuGroup = (page as? GeckoPage)?.let { it.tabGroup(it.tabIndex) }; foldTab = -1
        menuAHeld = false; menuADownAt = 0L; menuXAt = 0L; menuXHeld = false
    }
    // R269 (Emre: "2. A", audit pass 3): the menu's first frame came 35-121 ms after Y, because every card was made first.
    // Now the cards are made ahead, 0.7 s after things settle while the menu is closed and the sticks are still. Everything a
    // card or row shows goes into [shelfSig]; pictures and site icons fill themselves in when they arrive, so they aren't in it.
    private var shelfAheadSig: String? = null
    private val shelfAheadRun = Runnable { shelfAhead() }
    private fun shelfAheadSoon() { if (page !is GeckoPage || shelf.visibility == View.VISIBLE) return; stageHost.removeCallbacks(shelfAheadRun); stageHost.postDelayed(shelfAheadRun, 700L) }
    private fun shelfSig(): String {
        val g = page as? GeckoPage ?: return ""
        val b = StringBuilder()
        b.append(g.tabIndex).append('|').append(g.tabCount).append('|').append(g.isPrivate).append('|').append(menuSec()).append('|').append(g.curSec)
        for (k in 0 until g.tabCount) b.append('|').append(g.tabUrl(k)).append('~').append(g.tabTitle(k))
        g.groups.forEach { b.append("|g").append(it.id).append(it.name).append(it.icon).append(g.inSec(it.id).size) }
        b.append("|r").append(g.resting.size).append(g.resting.joinToString(",") { it.url + it.title })
        b.append("|p").append(g.inSec("P").size)
        b.append("|d").append(showDownloads).append(g.downloads.size).append(g.downloads.joinToString(",") { "${it.finished}${it.failed}" })
        b.append("|a").append(address.text).append(g.blocked).append(g.darkOn).append(g.darkByOwn).append(g.dark).append(adsOn(g)).append(trackersOn())
        b.append("|t").append(getSharedPreferences("tune", MODE_PRIVATE).all.hashCode()).append(narrowMenu).append(overlay.width).append(tabPicsOn())
        b.append("|s").append(tabPicking).append(canGoBackNow()).append(page.canGoForward())
        return b.toString()
    }
    private fun canGoBackNow() = try { page.canGoBack() } catch (_: Exception) { false }
    private fun shelfAhead() {
        if (shelf.visibility == View.VISIBLE || page !is GeckoPage || tabPicking) return
        if (stickActive || hist.visibility == View.VISIBLE || settings.visibility == View.VISIBLE || dlUp() || quick.visibility == View.VISIBLE) { shelfAheadSoon(); return }
        shelfOpenState()
        val sig = shelfSig(); if (sig == shelfAheadSig) return
        val t = SystemClock.uptimeMillis()
        fillShelf(0L); shelfAheadSig = sig
        if (shelf.visibility == View.GONE) shelf.visibility = View.INVISIBLE      // laid out ahead too
        if (Lab.on) Log.i(TAG, "menu built ahead in ${SystemClock.uptimeMillis() - t} ms")
    }

    private fun fillShelf(now: Long = SystemClock.uptimeMillis()) {
        syncStartProt()
        val g = page as? GeckoPage
        if (now != 0L && tabStrip.childCount > 0) {
            // while it is open only the download lines change: their words are updated in place four times a second,
            // so the thing you are on keeps its place
            val dl = g?.downloads ?: return
            if (dl.size == shownDownloads) {
                if (!shelfDownloads || now - shelfFilledAt < 250L) return
                shelfFilledAt = now
                var running = false
                dl.take(4).forEachIndexed { i, d -> (shelfList.findViewWithTag<View>("dl$i") as? Button)?.text = dlLine(d); if (!d.finished && !d.failed) running = true }
                shelfDownloads = running
                return
            }
        }
        shelfFilledAt = now
        val keep = shelf.findFocus()?.tag
        if (shelf.hasFocus()) park()
        groups.clear()
        keptCount.text = g?.blocked?.toString() ?: "–"
        navState()
        addrRow.findViewWithTag<View>("find")?.visibility = if (tune["findbtn"] == 1 && page is GeckoPage) View.VISIBLE else View.GONE
        addrRow.findViewWithTag<View>("snap")?.visibility = if (page is GeckoPage) View.VISIBLE else View.GONE
        updateTrChip(); updateSnipChip(); updateRdChip()
        if (narrowMenu) groups.add(addrTopViews())
        groups.add(addrRowViews())

        // R134: the protection sign on the Page tools button. It moves only when what protects you changes.
        g?.let { toolsMark.ghost = it.isPrivate; toolsMark.show(trackersOn(), adsOn(it)) }
        navState()

        // R134 (R129–R131): the tab sections. Private first, then your tabs, your own groups (R236) and Resting. LT and RT switch them.
        secRow.removeAllViews(); secLine.removeAllViews(); secRing = null
        (secScroll.parent as? android.view.ViewGroup)?.removeView(secScroll)
        secRow.addView(secScroll, LinearLayout.LayoutParams(if (tabPicking) WRAP_CONTENT else 0, (SettingsPage.CTL_H * dp).toInt(), if (tabPicking) 0f else 1f))
        val secs = ArrayList<View>()
        // R236: your own groups sit between Tabs and Resting, each with its icon; + after them makes a new one
        if (g != null && menuGroup != null && g.groupById(menuGroup) == null) menuGroup = null
        if (g != null && g.resting.isEmpty()) menuResting = false
        fun sec(key: String, name: String, n: Int, icon: Int) {
            val private = key == "P"; val on = menuSec() == key
            val chip = pressable(LinearLayout(this), secTag(key), Design.Corner.pill(SettingsPage.CTL_H)) {
                if (!on) { menuPrivate = private; menuResting = key == "R"; menuGroup = key.takeIf { it.startsWith("g") }; fillShelf(0L); choose(homeSpot()); hints.show("menu") } }.apply {
                background = if (private) Look.duskBox(dp, Design.Corner.pill(SettingsPage.CTL_H), if (on) Look.DUSK_TILE else 0, edge = false) else Look.box(dp, Design.Corner.pill(SettingsPage.CTL_H), if (on) Look.RAISED else 0)
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                // R218: the icon sits in the pill's round end (12 all round). R236: every section has one now (Tabs: layers), so they
                // can show as icons alone (R234-I1). The count's badge sits 8 from the chip's end: a pill inside the pill (12 = 20 - 8)
                setPadding((Design.Space.M * dp).toInt(), 0, (Design.Space.S * dp).toInt(), 0)
                val iconLp = LinearLayout.LayoutParams((Design.Size.ICON_XS * dp).toInt(), (Design.Size.ICON_XS * dp).toInt())
                if (private) addView(ProtectionMark(this@MainActivity).apply { ghost = true; show(true, true, false) }, iconLp)
                else addView(Glyph(this@MainActivity, icon).apply { color = if (on) Look.TEXT else Look.MUTED }, iconLp)
                addView(text(name, Design.Type.BODY, if (private) Look.DUSK_TEXT else (if (on) Look.TEXT else Look.MUTED), on).apply { tag = "secName"; maxLines = 1 },
                    lp(WRAP_CONTENT, WRAP_CONTENT, Design.Space.S))
                // the count, or while X is held on it, the X badge with its ring
                // the same width either way (R134): the ring never pushes the chip or its neighbour along
                addView(FrameLayout(this@MainActivity).apply {
                    tag = "count"; minimumWidth = (COUNT_W * dp).toInt()
                    addView(text(n.toString(), Design.Type.CAPTION, Look.TEXT, true).apply {
                        gravity = Gravity.CENTER; minWidth = (COUNT_W * dp).toInt(); setPadding((Design.Space.S * dp).toInt(), 0, (Design.Space.S * dp).toInt(), 0)
                        background = android.graphics.drawable.GradientDrawable().apply { setColor(if (on) Look.BASE else Look.SURFACE); cornerRadius = Design.Corner.pill(COUNT_H) * dp }
                    }, FrameLayout.LayoutParams(WRAP_CONTENT, (COUNT_H * dp).toInt(), Gravity.CENTER))
                }, LinearLayout.LayoutParams(WRAP_CONTENT, (COUNT_W * dp).toInt()).apply { marginStart = (Design.Space.S * dp).toInt() })
            }
            // R139: the section that holds the tab you're on carries a small dot at its corner, so you can see where you are from anywhere
            if (g != null && g.curSec == key) {
                val dot = android.graphics.drawable.GradientDrawable().apply { shape = android.graphics.drawable.GradientDrawable.OVAL
                    setColor(if (private) Look.DUSK_TEXT else Look.PINE_TEXT); setStroke((Design.Size.RING_S * dp).toInt(), Look.PANEL) }
                chip.overlay.add(dot)
                chip.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ -> val d = (Design.Space.M * dp).toInt(); val r = v.width; dot.setBounds(r - d, 0, r, d) }      // R226: a 12 dot (was 11) at the corner
            }
            secLine.addView(chip, lp(WRAP_CONTENT, (SettingsPage.CTL_H * dp).toInt(), if (secs.isEmpty()) 0f else Design.Space.S)); secs.add(chip)
        }
        sec("P", "Private", g?.inSec("P")?.size ?: 0, Glyph.PRIVATE)
        sec("", "Tabs", g?.inSec("")?.size ?: 1, Glyph.BEHIND)
        g?.groups?.forEach { gr -> sec(gr.id, gr.name, g.inSec(gr.id).size, GroupIcons.kind(gr.icon)) }
        if (g != null && g.resting.isNotEmpty()) sec("R", "Resting", g.resting.size, Glyph.MOON)
        // R236-G1: + after the sections makes a group
        if (g != null && !tabPicking) {
            val plus = pressable(FrameLayout(this), "secNew", Design.Corner.pill(SettingsPage.CTL_H)) { groupFoldOpen(null) }.apply {
                background = Look.box(dp, Design.Corner.pill(SettingsPage.CTL_H), 0); contentDescription = "New group"
                // a folder with a plus (not a bare +), so it never reads as the new tab card's +
                addView(Glyph(this@MainActivity, GroupIcons.kind("folder-plus")).apply { color = Look.MUTED }, FrameLayout.LayoutParams((Design.Size.ICON_XS * dp).toInt(), (Design.Size.ICON_XS * dp).toInt(), Gravity.CENTER))
            }
            secLine.addView(plus, lp(SettingsPage.CTL_H.let { (it * dp).toInt() }, (SettingsPage.CTL_H * dp).toInt(), Design.Space.S)); secs.add(plus)
        }
        // R154: while picking tabs, the bar with the count and what X and B do sits beside the section names
        if (tabPicking && g != null) {
            val count = text("", Design.Type.TITLE, Look.TEXT, true).apply { tag = "pickCount" }
            val bar = pickBar(count, listOf(Triple("{X}", "Close") { tabClosePicked() }, Triple("{B}", "Done") { tabPickEnd() }), 40f).apply { visibility = View.VISIBLE; alpha = 1f }
            secRow.addView(bar, LinearLayout.LayoutParams(0, (SettingsPage.CTL_H * dp).toInt(), 1f).apply { marginStart = (Design.Space.L * dp).toInt() })
            tabPickWords()
        }
        val inToolsNow = menuFold != null && g != null
        secRow.visibility = if (inToolsNow) View.GONE else View.VISIBLE
        tabsLabel.visibility = if (inToolsNow) View.VISIBLE else View.GONE
        if (!inToolsNow) groups.add(secs)

        // tabs of the section on show: one card each (title, then the site), then a + for a new one in the same section
        tabStrip.removeAllViews()
        val cards = ArrayList<View>()
        val at = g?.tabIndex ?: 0
        val shown = if (menuResting) emptyList() else g?.inSec(menuSec()) ?: listOf(0)
        val rests = if (menuResting && g != null) g.resting.toList() else emptyList()
        menuLabel = if (menuResting) "Resting" else "Tabs"; menuLabelShow()
        // R155 (R155-B, Emre's pick): a picture of each page above its name. The name part gets a little shorter to save room
        val pics = tabPicsOn()
        // R192: whether the cards will be a grid is known before they are made, and so is how much smaller they get drawn (gs),
        // so words, icons and the ring can be made to come out at a fixed size on the screen whatever the card's scale
        // (Emre: text "always clear… adapt in a smart way based on the screen size"). In the grid: names 13 sp, sites 12 sp.
        val gridOn = pics && menuFold == null && (if (menuResting) rests.size else shown.size + 1) > 9
        val gridW0 = (overlay.width.takeIf { it > 0 } ?: Screen.w(this@MainActivity)) - (2 * (MENU_INSET - LIFT_ROOM) * dp).toInt()   // R218: the strip's width, lift room included
        val gs = if (gridOn) minOf(1f, (gridW0 - 2 * LIFT_ROOM * dp) / ((5 * (CARD_W + Design.Space.S) - Design.Space.S) * dp)) else 1f
        val nameSp = if (gridOn) 13f / gs else 14f; val siteSp = if (gridOn) 12f / gs else 12f
        val iconDp = if (gridOn) Design.Size.ICON_XS / gs else Design.Size.ICON_XS; val nameH = if (gridOn) 64 else NAME_H     // R218: icons 16 on the screen in both views (were 15 and 18)
        val cardH = ((if (pics) PIC_H + nameH else 64) * dp).toInt(); tabNameH = nameH
        fun ringOver(v: View) { v.foreground = Look.ringOver(dp, Design.Corner.L, Look.RING / gs, if (menuPrivate) Look.DUSK else Look.PINE) }
        for (i in shown) {
            val title = g?.tabTitle(i)?.takeIf { it.isNotBlank() && !isStart(it) && it != "Start page" } ?: "Start page"
            val site = if (g == null) hostOf(page.url) else if (isStart(g.tabUrl(i)) || hostOf(g.tabUrl(i)) == "127.0.0.1") "Thimble" else hostOf(g.tabUrl(i)).ifEmpty { "Thimble" }
            val card = pressable(FrameLayout(this), "tab$i", Design.Corner.L) {
                if (tabPicking) tabToggle(i)
                else if (g != null && i != g.tabIndex) { g.showTab(i); closeShelf(); showTabs() } else closeShelf()
            }.apply {
                // R191 (Emre: the cards' "edges kind of blend into the background"): a quiet light edge at rest
                background = if (menuPrivate) Look.duskBox(dp, Design.Corner.L) else Look.box(dp, Design.Corner.L, Look.SURFACE, Look.CARD_EDGE)
                ringOver(this)
                // R139-A (Emre's pick): the icon and the title on one line, the short site name under it. The tab you're on has a small
                // accent dot under its icon, the same dot the section chip uses; no extra words, no bars
                val host = if (g == null) hostOf(page.url) else if (isStart(g.tabUrl(i))) "" else hostOf(g.tabUrl(i))
                val body = LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL
                    setPadding((Design.Space.L * dp).toInt(), 0, (((Design.Size.TILE - Design.Size.ICON_XS) / 2f + Design.Size.ICON_XS + Design.Space.S) * dp).toInt(), 0)
                    addView(LinearLayout(this@MainActivity).apply {
                        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                        if (menuPrivate && host.isEmpty()) addView(ProtectionMark(this@MainActivity).apply { ghost = true; show(true, true, false) }, LinearLayout.LayoutParams((iconDp * dp).toInt(), (iconDp * dp).toInt()))
                        else addView(SiteIconView(this@MainActivity, host), LinearLayout.LayoutParams((iconDp * dp).toInt(), (iconDp * dp).toInt()))
                        addView(text(cardTitle(title, host), nameSp, Look.TEXT, false).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }, lp(MATCH_PARENT, WRAP_CONTENT, 8f))
                    }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
                    addView(LinearLayout(this@MainActivity).apply {
                        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                        addView(FrameLayout(this@MainActivity).apply {
                            if (i == at) addView(View(this@MainActivity).apply {
                                background = android.graphics.drawable.GradientDrawable().apply { shape = android.graphics.drawable.GradientDrawable.OVAL; setColor(if (menuPrivate) Look.DUSK_TEXT else Look.PINE_TEXT) }
                            }, FrameLayout.LayoutParams((7 / gs * dp).toInt(), (7 / gs * dp).toInt(), Gravity.CENTER))
                        }, LinearLayout.LayoutParams((iconDp * dp).toInt(), (Design.Size.ICON_XS * dp).toInt()))
                        addView(text(shortSite(site), siteSp, Look.MUTED).apply { tag = "cardsite"; maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }, lp(WRAP_CONTENT, WRAP_CONTENT, 8f))
                        // R234 (R233-D3): a kept tab says so on its card with a small pin, like a translated one
                        if (g != null && g.tabKept(i)) addView(Glyph(this@MainActivity, Glyph.PIN).apply { color = Look.MUTED; contentDescription = "Kept" },
                            LinearLayout.LayoutParams((Design.Type.CAPTION * dp).toInt(), (Design.Type.CAPTION * dp).toInt()).apply { marginStart = (Design.Space.S * dp).toInt() })
                        // R172 (Emre): a translated tab says so on its card, quietly, in Pine
                        if (g != null && g.tabTranslated(i)) addView(Glyph(this@MainActivity, Glyph.TRANSLATE).apply { color = Look.PINE_TEXT; contentDescription = "Translated" },
                            LinearLayout.LayoutParams((Design.Type.CAPTION * dp).toInt(), (Design.Type.CAPTION * dp).toInt()).apply { marginStart = (Design.Space.S * dp).toInt() })
                    }, lp(MATCH_PARENT, WRAP_CONTENT, 0f, Design.Space.XS))
                }
                if (pics) {
                    val k = if (g == null || g.tabPrivate(i)) null else g.tabUrl(i)?.let { picKey(it) }
                    val icon: View = if (menuPrivate && host.isEmpty()) ProtectionMark(this@MainActivity).apply { ghost = true; show(true, true, false) } else SiteIconView(this@MainActivity, host)
                    val inset = (Look.RING * dp).toInt()          // the picture sits inside the card's ring
                    addView(TabPic(this@MainActivity, k, if (menuPrivate) Look.DUSK_GROUND else Look.PIC_GROUND, icon),
                        FrameLayout.LayoutParams(MATCH_PARENT, ((PIC_H - Look.RING) * dp).toInt(), Gravity.TOP).apply { leftMargin = inset; rightMargin = inset; topMargin = inset })
                    addView(body, FrameLayout.LayoutParams(MATCH_PARENT, (nameH * dp).toInt(), Gravity.BOTTOM))
                } else addView(body, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
                // a close mark for touch (the controller uses hold X): quiet until the card is chosen
                val x = Glyph(this@MainActivity, Glyph.CLOSE).apply {
                    tag = "cardx"; color = Look.MUTED; isClickable = true; isFocusable = false; contentDescription = "Close tab"; alpha = 0.5f
                    val pad = ((Design.Size.TILE - Design.Size.ICON_XS) * dp / 2f).toInt(); setPadding(pad, pad, pad, pad)
                    setOnClickListener { closeTabAt(i); fillShelf(0L) }
                }
                addView(x, if (pics) FrameLayout.LayoutParams((Design.Size.TILE * dp).toInt(), (Design.Size.TILE * dp).toInt(), Gravity.BOTTOM or Gravity.END).apply { bottomMargin = (((nameH - Design.Size.TILE) / 2) * dp).toInt() }
                    else FrameLayout.LayoutParams((Design.Size.TILE * dp).toInt(), (Design.Size.TILE * dp).toInt(), Gravity.TOP or Gravity.END))
                setOnFocusChangeListener { _, has -> if (tabMoving < 0) x.alpha = if (has) 1f else 0.5f }
                // R154: while picking, a tick box sits where the close mark was (the title already stops short of that spot)
                if (tabPicking) { x.visibility = View.GONE
                    addView(CheckMark(this@MainActivity).apply { tag = "tick"; state = if (i in tabPicked) 1 else 0 },
                        if (pics) FrameLayout.LayoutParams((Design.Size.ICON_S * dp).toInt(), (Design.Size.ICON_S * dp).toInt(), Gravity.BOTTOM or Gravity.END).apply { bottomMargin = (((nameH - Design.Size.ICON_S) / 2) * dp).toInt(); marginEnd = (Design.Space.S * dp).toInt() }
                        else FrameLayout.LayoutParams((Design.Size.ICON_S * dp).toInt(), (Design.Size.ICON_S * dp).toInt(), Gravity.TOP or Gravity.END).apply { topMargin = (Design.Space.S * dp).toInt(); marginEnd = (Design.Space.S * dp).toInt() }) }
            }
            tabStrip.addView(card, lp((CARD_W * dp).toInt(), cardH, if (cards.isEmpty()) 0f else Design.Space.S)); cards.add(card)
        }
        // R234 (R233-D2): Resting's cards look like your tabs, with the day each one moved where the site was
        rests.forEachIndexed { k, r ->
            val host = hostOf(r.url)
            val card = pressable(FrameLayout(this), "rest$k", Design.Corner.L) { restOpen(k) }.apply {
                background = Look.box(dp, Design.Corner.L, Look.SURFACE, Look.CARD_EDGE)
                ringOver(this)
                val body = LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL
                    setPadding((Design.Space.L * dp).toInt(), 0, (Design.Space.L * dp).toInt(), 0)
                    addView(LinearLayout(this@MainActivity).apply {
                        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                        addView(SiteIconView(this@MainActivity, host), LinearLayout.LayoutParams((iconDp * dp).toInt(), (iconDp * dp).toInt()))
                        addView(text(cardTitle(r.title.ifBlank { shortSite(host) }, host), nameSp, Look.TEXT, false).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }, lp(MATCH_PARENT, WRAP_CONTENT, 8f))
                    }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
                    val day = java.util.Calendar.getInstance().apply { timeInMillis = r.restedAt }
                    addView(text(Rest.since(day.get(java.util.Calendar.DAY_OF_MONTH), day.get(java.util.Calendar.MONTH) + 1), siteSp, Look.MUTED).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END },
                        lp(MATCH_PARENT, WRAP_CONTENT, 0f, Design.Space.XS).apply { marginStart = ((iconDp + Design.Space.S) * dp).toInt() })
                }
                if (pics) {
                    val inset = (Look.RING * dp).toInt()
                    addView(TabPic(this@MainActivity, picKey(r.url), Look.PIC_GROUND, SiteIconView(this@MainActivity, host)),
                        FrameLayout.LayoutParams(MATCH_PARENT, ((PIC_H - Look.RING) * dp).toInt(), Gravity.TOP).apply { leftMargin = inset; rightMargin = inset; topMargin = inset })
                    addView(body, FrameLayout.LayoutParams(MATCH_PARENT, (nameH * dp).toInt(), Gravity.BOTTOM))
                } else addView(body, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            }
            tabStrip.addView(card, lp((CARD_W * dp).toInt(), cardH, if (cards.isEmpty()) 0f else Design.Space.S)); cards.add(card)
        }
        if (!menuResting) {
        val plus = pressable(FrameLayout(this), "newtab", Design.Corner.L) { if (menuPrivate && g != null) menuPrivateTab(g) else menuNewTab() }.apply {
            background = if (menuPrivate) Look.duskBox(dp, Design.Corner.L) else Look.box(dp, Design.Corner.L, Look.SURFACE, Look.CARD_EDGE)
            contentDescription = if (menuPrivate) "New private tab" else "New tab"
            ringOver(this)
            val ink = if (menuPrivate) Look.DUSK_TEXT else Look.TEXT
            // R192 (Emre: in the grid the + "looks way too slender… takes up the full width of a card"): there it is a card like the
            // others, a plus where the picture would be and its name where a tab's name is. In the short row it stays slim.
            if (gridOn) {
                addView(Glyph(this@MainActivity, Glyph.PLUS).apply { color = ink }, FrameLayout.LayoutParams((PLUS_BIG / gs * dp).toInt(), (PLUS_BIG / gs * dp).toInt(), Gravity.CENTER_HORIZONTAL or Gravity.TOP).apply { topMargin = ((PIC_H * dp - PLUS_BIG / gs * dp) / 2f).toInt() + (Look.RING * dp).toInt() })
                addView(text(if (menuPrivate) "New private tab" else "New tab", nameSp, ink).apply { gravity = Gravity.CENTER }, FrameLayout.LayoutParams(MATCH_PARENT, (nameH * dp).toInt(), Gravity.BOTTOM))
            } else addView(Glyph(this@MainActivity, Glyph.PLUS).apply { color = ink }, FrameLayout.LayoutParams((Design.Size.ICON * dp).toInt(), (Design.Size.ICON * dp).toInt(), Gravity.CENTER))
        }
        tabStrip.addView(plus, lp(((if (gridOn) CARD_W else 64f) * dp).toInt(), cardH, if (cards.isEmpty()) 0f else Design.Space.S)); cards.add(plus)
        }
        if (menuFold == null) groups.add(cards)      // in Page tools the tabs are out of sight, so no step can land on them
        // R190 (Emre picked R188-C): from nine tabs on, the cards wrap into a grid of five across and the menu grows upward, so
        // two and a half rows are in sight instead of three and a bit of one row. Same cards, same order, drawn smaller as a whole.
        tabStrip.gridW = gridW0
        tabStrip.maxH = (overlay.height.takeIf { it > 0 } ?: Screen.h(this@MainActivity)) - (MENU_FIXED * dp).toInt() - (if (narrowMenu) ((Design.Size.CONTROL + Design.Space.S) * dp).toInt() else 0)
        tabStrip.cols = if (gridOn) 5 else 0
        tabScroll.still = tabStrip.cols > 0; if (tabScroll.still && tabScroll.scrollX != 0) tabScroll.scrollTo(0, 0)
        tabScroll.isHorizontalFadingEdgeEnabled = !tabScroll.still

        // R112: the row under the tabs holds four places to go and one button, Page tools, that bundles everything Thimble does to
        // pages (dark pages, the ad blocker, cookie banners). Two looks to pick from on the Odin (Tune: Menu layout): a row, or tiles.
        val tiles = tune["menu2"] == 1
        val optH = if (tiles) 64 else 48
        // R155: with pictures, History, Downloads and Settings move up beside Private and Tabs, into the room that row had
        // to spare. The menu loses a whole row, so the pictures cost far less height. (Hidden while picking tabs: the bar needs the room.)
        (quickGrid.parent as? android.view.ViewGroup)?.removeView(quickGrid)
        if (pics && menuFold == null) {
            if (!tabPicking) secRow.addView(quickGrid, LinearLayout.LayoutParams(WRAP_CONTENT, (SettingsPage.CTL_H * dp).toInt()).apply { marginStart = (Design.Space.L * dp).toInt() })
        } else shelf.addView(quickGrid, shelf.indexOfChild(quickScroll) + 1, lp(MATCH_PARENT, WRAP_CONTENT, 0f, Design.Space.M))
        quickGrid.removeAllViews(); toolsGrid.removeAllViews()
        val inTools = menuFold != null && g != null
        tabScroll.visibility = if (inTools) View.GONE else View.VISIBLE
        quickGrid.visibility = if (inTools) View.GONE else View.VISIBLE
        toolsGrid.visibility = if (inTools) View.VISIBLE else View.GONE
        val host = hostOf(page.url)
        if (!inTools) {
            val quick = ArrayList<View>()
            // R134 (R129-M1): small pills, each as wide as its words, from the left
            fun add(kind: Int, tag: String, label: String, state: String, @Suppress("UNUSED_PARAMETER") more: Boolean, act: () -> Unit) {
                val v = chip(kind, tag, label, state, act)
                quickGrid.addView(v, LinearLayout.LayoutParams(WRAP_CONTENT, (SettingsPage.CTL_H * dp).toInt()).apply { marginStart = if (quick.isEmpty()) 0 else (Design.Space.S * dp).toInt() }); quick.add(v)      // R226: 40 in both layouts (was 44 without pictures)
            }
            add(Glyph.HISTORY, "history", "History", "", false) { closeShelf(); openHistory() }
            // R147: Downloads is its own page now (R126: "Downloads stays its own page")
            if (g != null) add(Glyph.DOWN, "downloads", "Downloads", g.downloads.count { !it.finished && !it.failed }.let { if (it > 0) "$it" else "" }, false) { closeShelf(); openDownloads() }
            add(Glyph.GEAR, "settings", "Settings", "", false) { closeShelf(); openSettings(fromMenu = true) }
            // R155: with pictures the row sits above the tabs, so it comes before them going down
            if (pics) { if (!tabPicking) groups.add(groups.indexOf(cards).coerceAtLeast(0), quick) } else groups.add(quick)
            fitSections()
        } else if (g != null && menuFold != "tools" && menuFold != "site") {
            foldFill(g)
        } else if (g != null) {
            // Page tools: the same space the tabs and the row take, so the menu keeps its size. Cards like the tab cards: a name, and under it what it is set to.
            val n = g.blocked
            menuLabel = "Page tools" + (if (host.isNotEmpty() && !isStart(page.url)) "  ·  $host" else "") + (if (n > 0) "  ·  $n ${if (n == 1) "tracker" else "trackers"} kept out here" else ""); menuLabelShow()
            val cardH = if (pics) 86 else (64 + 16 + optH - 8) / 2      // R155: the same height as the tab row with its pictures
            fun row() = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }.also { toolsGrid.addView(it, lp(MATCH_PARENT, (cardH * dp).toInt(), 0f, if (toolsGrid.childCount == 0) 0f else 8f)) }
            // R135: every row always has all its cards, so Page tools never has holes and nothing moves when a setting changes.
            // A card that can't be used here stays in its place, dimmed, saying why; the D-pad steps over it.
            fun fill(r: LinearLayout, cells: List<View>) {
                cells.forEachIndexed { k, v -> r.addView(v, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f).apply { marginStart = if (k == 0) 0 else (Design.Space.S * dp).toInt() }) }
                groups.add(cells.filter { it.isFocusable })
            }
            // Audit pass 2: the card stays solid so its words stay readable (4.5 : 1); only the icon, which has no words, takes the Off dim,
            // and the title steps down to Muted like the reason under it.
            fun idle(v: View) = v.apply { isFocusable = false; isClickable = false; isFocusableInTouchMode = false
                (this as? android.view.ViewGroup)?.let { g -> g.getChildAt(0)?.alpha = Design.Dim.OFF; ((g.getChildAt(1) as? android.view.ViewGroup)?.getChildAt(0) as? TextView)?.setTextColor(Look.MUTED) } }
            val own = host in darkOff
            val start = isStart(page.url)
            if (menuFold == "site") {
                // R241 (R240-B): this site's own row. Colours (with dark pages on), its size (LT and RT, live), desktop site, reset
                val k = siteKey(); val priv = g.isPrivate; val desk = g.desktopHere
                menuLabel = "This site  ·  $host"; menuLabelShow()
                // R250 (R250-1 A): two rows of three, so "Forget this site" and Back fit beside Reset
                fill(row(), listOf(
                    if (g.darkOn) toolCard(Glyph.MOON, "sitecolours", "Colours", if (own) "Its own colours" else "Dark", !own) {
                        if (own) darkOff.remove(host) else darkOff.add(host)
                        getSharedPreferences("dark", MODE_PRIVATE).edit().putStringSet("off", darkOff.toSet()).apply()
                        holdPage("sitecolours") { g.lockDark(!own); g.setDark(g.darkOn); fillShelf(0L); page.view.postDelayed({ holdSettle() }, 120) } }
                    else idle(toolCard(Glyph.MOON, "sitecolours", "Colours", "Turn on dark pages first", false) {}),
                    if (!desk) toolCard(GroupIcons.kind("a-arrow-up"), "sitesize", "Page size", Sites.SIZE_NAMES[siteSize()], siteSize() != Sites.fromTune(tune.page)) {
                        Sites.setSize(this, k, priv, null, -1); applyPageSize(); fillShelf(0L); pill.showText("Page size ${Sites.SIZE_NAMES[siteSize()]}  ·  $k") }
                    else idle(toolCard(GroupIcons.kind("a-arrow-up"), "sitesize", "Page size", "Set by the desktop site", false) {}),
                    toolCard(GroupIcons.kind("monitor"), "sitedesk", "Desktop site", if (desk) "On" else "Off", desk) {
                        Sites.setDesktop(this, k, priv, !desk)
                        holdPage("sitedesk") { g.showDesktop(!desk); fillShelf(0L) } }))
                fill(row(), listOf(
                    if (siteChanged(g, own)) toolCard(GroupIcons.kind("rotate-ccw"), "sitereset", "Reset this site", "Like every other site", false) {
                        val wasDesk = desk; Sites.reset(this, k, priv); if (!priv) Perms.reset(this, host)
                        if (own) { darkOff.remove(host); getSharedPreferences("dark", MODE_PRIVATE).edit().putStringSet("off", darkOff.toSet()).apply() }
                        holdPage("sitereset") { if (own) { g.lockDark(false); g.setDark(g.darkOn) }; if (wasDesk) g.showDesktop(false) else applyPageSize(); fillShelf(0L); choose(homeSpot()); page.view.postDelayed({ holdSettle() }, 120) } }
                    else idle(toolCard(GroupIcons.kind("rotate-ccw"), "sitereset", "Reset this site", "Nothing changed here", false) {}),
                    // R250 (R250-1 A): sign out of this one site and clear what it saved on the device. It can't be undone, so it asks once.
                    if (!priv) toolCard(Glyph.TRASH, "siteforget", "Forget this site", "Signs you out here", false) { forgetSiteAsk(g, host) }
                    else idle(toolCard(Glyph.TRASH, "siteforget", "Forget this site", "Private tabs forget by themselves", false) {}),
                    toolCard(Glyph.BACK, "siteback", "Back", "To Page tools", false) { menuFoldBack() }))
            } else {
            fill(row(), listOf(
                toolCard(Glyph.MOON, "dark", "Dark pages", if (g.darkOn && g.darkByOwn && !start) "Site’s own look" else if (g.darkOn) "On, for every site" else if (g.dark == "installing") "Getting ready" else "Off", g.darkOn) {
                    holdPage("dark") { g.toggleDark { fillShelf(0L); holdSettle() } } },
                // R241 (R240-B, Emre: "a new icon for this site so it doesnt just look like its just dark mode stuff"): everything
                // this one site keeps, together: its colours, its size, desktop site. The card says what is set; A opens the site's row.
                if (host.isNotEmpty() && !start) toolCard(GroupIcons.kind("globe"), "darksite", "This site", siteSays(g, own), siteChanged(g, own)) {
                    menuFold = "site"; fillShelf(0L); choose(homeSpot()); hints.show("site"); askWaiting(LinkKey.site(page.url)) }
                else idle(toolCard(GroupIcons.kind("globe"), "darksite", "This site", "Open a site first", false) {}),
                // R176: one part of the page in other colours (it takes the place of the Fine-tune card, which never arrived)
                if (g.darkOn && host.isNotEmpty() && !start && !own) toolCard(Glyph.PIPETTE, "parts", "Fix a part", "Colours for one part", false) { closeShelf(); partOpen() }
                else idle(toolCard(Glyph.PIPETTE, "parts", "Fix a part", if (!g.darkOn) "Turn on dark pages first" else if (own) "This site keeps its own" else "Open a site first", false) {}),
                // R179: Snip, hide a part of a site for good
                if (host.isNotEmpty() && !start) toolCard(Glyph.SCISSORS, "snip", "Snip", "Hide a part of the page", false) { closeShelf(); partOpen("snip") }
                else idle(toolCard(Glyph.SCISSORS, "snip", "Snip", "Open a site first", false) {})))
            fill(row(), listOf(
                toolCard(Glyph.SHIELD, "blocker", "Ad blocker", if (!g.blockerReady) "Getting ready" else if (g.blockerOn) "On, for every site" else "Off", g.blockerOn) {
                    holdPage("blocker") { g.toggleBlocker { fillShelf(0L); holdSettle() } } },
                toolCard(Glyph.COOKIE, "cookies", "Cookie banners", if (!g.cookiesReady) "Getting ready" else if (g.cookiesOn) "Hidden" else "Shown", g.cookiesOn) {
                    holdPage("cookies") { g.toggleCookies { fillShelf(0L); holdSettle() } } },
                if (pinCss >= 0f && !g.isPrivate) toolCard(Glyph.MARK, "unmark", "Page mark", "Press to remove", true) { removeMark(false); fillShelf(0L) }
                else idle(toolCard(Glyph.MARK, "unmark", "Page mark", if (g.isPrivate) "Not in private tabs" else if (start) "Open a site first" else "Hold the right stick to mark", false) {}),
                toolCard(Glyph.BACK, "toolsback", "Back", "To your tabs", false) { menuFoldBack() }))
            }
        }

        // downloads, one row each, only when asked for (or while one is running)
        shelfList.removeAllViews()
        shelfDownloads = false
        shownDownloads = g?.downloads?.size ?: 0
        if (g != null && showDownloads) g.downloads.take(4).forEachIndexed { i, d ->
            if (!d.finished && !d.failed) shelfDownloads = true
            val b = pressable(Button(this), "dl$i") { openDownload(d) }.apply {
                text = dlLine(d); isAllCaps = false; textSize = Design.Type.BODY; setTextColor(Look.TEXT); stateListAnimator = null
                gravity = Gravity.CENTER_VERTICAL or Gravity.START
                setPadding((Design.Space.L * dp).toInt(), 0, (Design.Space.L * dp).toInt(), 0); minHeight = 0; minimumHeight = (Design.Size.CONTROL * dp).toInt()
            }
            shelfList.addView(b, lp(MATCH_PARENT, WRAP_CONTENT, 0f, if (i == 0) Design.Space.M else Design.Space.S)); groups.add(listOf(b))
        }
        // R218: when the cards are the last thing in the menu, their lift room underneath is taken back too, so the inset under
        // them is the menu's own 16 (it was 6 + 16 = 22); with something under them the room stays, as part of the gap
        run {
            val i = shelf.indexOfChild(tabScroll)
            val after = (i + 1 until shelf.childCount).map { shelf.getChildAt(it) }.any { it.visibility == View.VISIBLE && (it !is android.view.ViewGroup || it.childCount > 0) && it !== quickScroll }
            (tabScroll.layoutParams as? LinearLayout.LayoutParams)?.let { lp -> val m = if (after) 0 else -(LIFT_ROOM * dp).toInt(); if (lp.bottomMargin != m) { lp.bottomMargin = m; tabScroll.layoutParams = lp } }
        }
        // put the choice back where it was; never leave the menu open with nothing chosen (A would then reach the page)
        if (shelf.visibility == View.VISIBLE) {
            val back = keep?.let { k -> groups.flatten().firstOrNull { it.tag == k } }
            if (back != null) choose(back) else if (shelf.findFocus() == null) choose(homeSpot())
        }
    }

    private fun dlLine(d: GeckoPage.Download) = when {
        d.failed -> "${d.name}  ·  didn’t finish"
        d.finished -> "${d.name}  ·  ${GeckoPage.mb(d.done)}  ·  A opens it"
        else -> {
            val pc = if (d.total > 0) "  ·  ${(d.done * 100 / d.total)} %" else ""
            "${d.name}$pc  ·  ${GeckoPage.mb(d.done)}" + (GeckoPage.timeLeft(d)?.let { "  ·  $it" } ?: "  ·  starting")
        }
    }

    private fun openDownload(d: GeckoPage.Download) {
        val u = d.uri
        if (!d.finished || u == null) { showLabel("Not finished yet", d.name); return }
        try {
            startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(u, d.mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) { showLabel("No app opens this kind of file", d.name) }
    }

    private fun restart() { recreate() }

    /** How much memory the whole app uses right now, engine included, in MB. */
    /** R264, test only: memory per process (the app, each page process, the drawing process, add-ons), in MB. */
    private fun memoryBy(): String = try {
        val am = getSystemService(ActivityManager::class.java)
        val ps = am.runningAppProcesses.filter { it.processName.startsWith(packageName) }
        val mi = am.getProcessMemoryInfo(ps.map { it.pid }.toIntArray())
        ps.indices.joinToString(" ") { k -> ps[k].processName.removePrefix(packageName).ifEmpty { "app" } + "=" + mi[k].totalPss / 1024 }
    } catch (_: Exception) { "" }
    // R265, test only: what the app's own process holds (MB): Java objects, native, code, graphics, the rest
    private fun memoryApp(): String = try {
        val m = android.os.Debug.MemoryInfo(); android.os.Debug.getMemoryInfo(m)
        val rt = Runtime.getRuntime()
        listOf("java-heap", "native-heap", "code", "stack", "graphics", "private-other", "system").joinToString(" ") { k -> k + "=" + ((m.getMemoryStat("summary.$k")?.toIntOrNull() ?: 0) / 1024) } +
            " | jvm used=" + ((rt.totalMemory() - rt.freeMemory()) / 1048576) + " of " + (rt.maxMemory() / 1048576) + " | nativeAlloc=" + (android.os.Debug.getNativeHeapAllocatedSize() / 1048576)
    } catch (e: Exception) { "err $e" }
    private fun memoryMb(): Int = try {
        val am = getSystemService(ActivityManager::class.java)
        val pids = am.runningAppProcesses.filter { it.processName.startsWith(packageName) }.map { it.pid }.toIntArray()
        am.getProcessMemoryInfo(pids).sumOf { it.totalPss } / 1024
    } catch (_: Exception) { -1 }

    // ---------------------------------------------------------------- the pointer: there when used, away when not

    private fun pointerOn(w: Float, h: Float) = px >= 0f && px <= w && py >= 0f && py <= h
    private fun awake(now: Long) = aDown || (!sleeping && (tune.hideAfter == 0L || now - lastUseAt < tune.hideAfter))

    /** The pointer (in Hop: the frame) is on screen and ready to be used. */
    private fun ready(now: Long, w: Float, h: Float) = awake(now) && (mode == Mode.HOP || pointerOn(w, h))

    private fun use(now: Long) { lastUseAt = now; sleeping = false }

    /** The pointer was just put somewhere by the player: if it is riding along with the page, it rides on from this new spot. */
    private fun placed() { if (anchored) { anchorX = px + page.drawX; anchorY = py + page.drawY } }

    /** Brings the pointer and the frame back. If the pointer travelled off the screen with the page, it returns to where it was last steered. */
    /** R154: a tab just arrived (Thimble opened, a new tab, a tab switch) and nothing has been reached for on it yet. */
    private var freshPage = true
    private var seenShown = -1
    /** R154: the pointer and the frame step away (a tab arrives): nothing is lit until the stick or the D-pad is used. */
    private fun sleepPointer() { lastUseAt = 0L; fade = 0f; focus = -1; freshPage = true; anchored = false }

    private fun wake(now: Long, w: Float, h: Float, dpad: Boolean = false) {
        use(now); aimed = true; fade = 1f
        dirty = true
        // R154: the D-pad's first press on a tab that just arrived lights the first thing in reading order (top left first,
        // so on the start page the search box), the way TV and console browsers start; the stick brings the pointer up mid-screen
        if (dpad && freshPage && mode != Mode.FREE) {
            val big = w * h * 0.45f
            val first = boxes.indices.filter { onScreen(boxes[it], w, h) && targets[it].kind != MEDIA && boxes[it].w * boxes[it].h < big && boxes[it].t >= 0f && catchable.getOrNull(it) !== FAR }
                .minWithOrNull(compareBy<Int>({ (boxes[it].t / (24f * dp)).toInt() }, { boxes[it].l }))
            if (first != null) { px = boxes[first].cx.coerceIn(0f, w); py = boxes[first].cy.coerceIn(0f, h); homeX = px; homeY = py; placed(); if (mode == Mode.HOP) focus = first }
        }
        freshPage = false
        if (!pointerOn(w, h)) { px = homeX.coerceIn(0f, w); py = homeY.coerceIn(0f, h); placed() }
        if (mode == Mode.HOP && !(focus in boxes.indices && onScreen(boxes[focus], w, h) && targets[focus].kind != MEDIA)) {
            val on = boxes.indices.filter { onScreen(boxes[it], w, h) && targets[it].kind != MEDIA }
            focus = on.minByOrNull { boxes[it].distanceTo(px, py) } ?: -1
        }
    }

    private fun openTune() {
        // what "a full push" really reports on this device: useful to know when tuning
        overlay.tuneNote = "$hzNote  ·  sticks reach ${(maxL * 100).roundToInt()} and ${(maxR * 100).roundToInt()} %"
        letGo(); overlay.tuneOpen = true; overlay.tuneRow = overlay.tuneRow.coerceIn(0, tune.rows.size - 1); overlay.invalidate() }
    private fun closeTune() { overlay.tuneOpen = false; heldDir = null; overlay.invalidate() }

    private fun tuneStep(d: Dir) {
        if (d.dy != 0) { overlay.tuneRow = (overlay.tuneRow + d.dy).coerceIn(0, tune.rows.size - 1); tick(); return }
        val row = overlay.tuneRow
        if (!tune.change(row, d.dx)) return
        tick()
        when (tune.rows[row].key) {
            "colour", "size" -> applyLook()
            "steer" -> { closeTune(); setMode(Mode.values()[tune["steer"]]) }
            "scrollway" -> (page as? GeckoPage)?.let { it.useFinger = tune["scrollway"] == 0; it.useGlide = tune["scrollway"] == 2 }
            "engine" -> { showLabel("Starting ${if (tune["engine"] == 0) "Firefox’s" else "Android’s"} engine", ""); page.view.postDelayed({ restart() }, 300) }
        }
    }

    private fun pressA() {
        if (aDown) return
        val w = overlay.width.toFloat(); val h = overlay.height.toFloat()
        val now = SystemClock.uptimeMillis()
        if (Lab.on) Log.i(TAG, "A down: ready=${ready(now, w, h)} typing=$typing fade=${overlay.restFade} frame=${overlay.shape?.frame} mode=$mode focus=$focus at ${px.toInt()},${py.toInt()} pageFocus=${page.view.hasFocus()}")
        // R364: in Free the pointer is hidden over the start page's thimble on purpose, so a press there is a real press (hold to play)
        val onQuiet = mode == Mode.FREE && overlay.quiet
        if (!onQuiet && !ready(now, w, h) && !typing) { wake(now, w, h); return }      // hidden: the first press only brings it back, nothing is opened blind
        // R279: the free ring faded early (Pointer hides: Instantly or 1 s) and no link is lit: this press only brings it back
        if (!onQuiet && !typing && overlay.restFade < 0.5f && (overlay.shape?.frame ?: 0f) < 0.5f) { use(now); restFade = 1f; overlay.restFade = 1f; return }
        use(now)
        if (!page.view.hasFocus()) { pageTakesFocus(); if (!page.view.requestFocus()) Log.i(TAG, "page refused focus") }      // the engine must have Android's focus, or a text box can't open the keyboard (R95 bug)
        // A on a slider takes hold of it (a tap there would jump it to the middle); A again lets go
        if (mode != Mode.FREE && focus in targets.indices && targets[focus].kind == SLIDER) {
            if (isGrabbed(focus)) letGoSlider(true)
            else { grabBox = targets[focus].box; grabPart = targets[focus].part; if (onBar(focus) && now - barShownAt > 2200L) showBar(focus); if (onBar(focus)) barShownAt = now; tick() }
            return
        }
        // a button on a video's bar that has hidden: show the bar, then press, so the press lands on the button and not on the video
        if (mode != Mode.FREE && onBar(focus) && now - barShownAt > 2200L) {
            val b = boxes[focus]; showBar(focus)
            page.view.postDelayed({ tapAt(b.cx, b.cy) }, 260L); tick(); return
        }
        if (onBar(focus)) barShownAt = now
        // R244: on Thimble's own "didn't open" page, hopping has nothing to hop to: A is its main button (Try again)
        if (mode == Mode.HOP && (page as? GeckoPage)?.errorShown() == true) { tick(); (page as GeckoPage).errorAct(); return }
        if (mode == Mode.HOP) {
            if (focus !in boxes.indices || !onScreen(boxes[focus], w, h)) return
            val b = boxes[focus]; aX = b.cx.coerceIn(1f, w - 1f); aY = b.cy.coerceIn(1f, h - 1f)
        } else { aX = px.coerceIn(1f, w - 1f); aY = py.coerceIn(1f, h - 1f) }
        aDown = true; aTime = SystemClock.uptimeMillis(); snapT = -1f; tpAsked = false
        touch(MotionEvent.ACTION_DOWN)
        overlay.held = true
        overlay.holdFrom = aTime; overlay.holdX = aX; overlay.holdY = aY; holdPX = px; holdPY = py
        overlay.holdMs = android.view.ViewConfiguration.getLongPressTimeout().toLong()
        overlay.invalidate()
    }

    private fun releaseA() {
        if (!aDown) return
        aDown = false
        if (mode != Mode.FREE && focus in targets.indices && targets[focus].kind == 1) { typing = true; typingAt = SystemClock.uptimeMillis() }   // a text box: let the frame go
        lastUseAt = SystemClock.uptimeMillis()
        touch(MotionEvent.ACTION_UP)
        overlay.held = false; overlay.holdFrom = 0L; overlay.invalidate()
        dirty = true
    }

    /** A is handed to the page as a finger at that spot: a press is a tap, and moving while it is held is a drag. */
    private fun touch(action: Int) {
        val ev = MotionEvent.obtain(aTime, SystemClock.uptimeMillis(), action, aX, aY, 0)
        if (Lab.on) Log.i(TAG, "A touch ${if (action == MotionEvent.ACTION_DOWN) "down" else if (action == MotionEvent.ACTION_UP) "up" else "$action"} at ${aX.toInt()},${aY.toInt()} after ${SystemClock.uptimeMillis() - aTime} ms")
        ev.source = InputDevice.SOURCE_TOUCHSCREEN
        page.touch(ev)
        ev.recycle()
    }

    // R269 (test only): every frame of Thimble's own window, as Android timed it. Late = it missed the screen's moment for it.
    private val fmLock = Any(); private var fmN = 0; private var fmLate = 0; private var fmWorst = 0.0; private var fmSum = 0.0
    private var fmListener: android.view.Window.OnFrameMetricsAvailableListener? = null
    private var fmThread: android.os.HandlerThread? = null
    private fun framesWatch(start: Boolean) {
        if (start) {
            synchronized(fmLock) { fmN = 0; fmLate = 0; fmWorst = 0.0; fmSum = 0.0 }
            if (fmListener == null) {
                val t = android.os.HandlerThread("lab-frames").also { it.start(); fmThread = it }
                val l = android.view.Window.OnFrameMetricsAvailableListener { _, m, _ ->
                    val total = m.getMetric(android.view.FrameMetrics.TOTAL_DURATION) / 1e6
                    val deadline = if (android.os.Build.VERSION.SDK_INT >= 31) m.getMetric(android.view.FrameMetrics.DEADLINE) / 1e6 else 1000.0 / 120
                    synchronized(fmLock) { fmN++; fmSum += total; if (total > deadline) fmLate++; if (total > fmWorst) fmWorst = total } }
                fmListener = l; window.addOnFrameMetricsAvailableListener(l, android.os.Handler(t.looper))
            }
            Log.i(TAG, "ui frames: watching")
        } else {
            synchronized(fmLock) { Log.i(TAG, "ui frames n=$fmN late=$fmLate worst_ms=${"%.1f".format(fmWorst)} avg_ms=${"%.1f".format(if (fmN > 0) fmSum / fmN else 0.0)}") }
            fmListener?.let { try { window.removeOnFrameMetricsAvailableListener(it) } catch (_: Exception) { } }; fmListener = null
            fmThread?.quitSafely(); fmThread = null
        }
    }

    /** A short click you can feel. At full strength, and long enough for the motor to get going: shorter than that is only heard. */
    private var lastTickAt = 0L
    private fun tick() {
        val ms = tune.buzzMs
        if (ms == 0L) return
        // R313 (Emre: "I also get a double vibration"): one press is one buzz, like one sound; a second inside 250 ms is the same moment
        val now = SystemClock.uptimeMillis()
        if (now - lastTickAt < TICK_ONE_MS) { if (Lab.on) Log.i(TAG, "buzz left out (${now - lastTickAt} ms after the last)"); return }
        lastTickAt = now
        if (Lab.on) Log.i(TAG, "buzz $ms ms")
        val v = vibrator ?: return
        try { v.vibrate(VibrationEffect.createOneShot(ms, 255)) } catch (_: Exception) { }
    }

    /** R111: every short message at the top is the same pill now (the older two-line box is gone), so one thing always looks like one thing. */
    private fun showLabel(title: String, sub: String) {
        overlay.labelAlpha = 0f
        pill.showText(if (sub.isEmpty()) title else "$title  ·  $sub")
    }

    // ---------------------------------------------------------------- one step per screen refresh

    /** R279: the strip folds away for a playing video or a full-screen page, and peeks over the page after a press. */
    private fun hintsFoldRule(panelUp: Boolean, now: Long) {
        val g = page as? GeckoPage
        val want = hints.mode != 3 && g != null && (g.fullScreen || g.playingNow || playPretend) && !inReader()
        if (want != hintsFolded) {
            hintsFolded = want
            Log.i(TAG, "hints: ${if (want) "fold away (${if (g.fullScreen) "full screen" else "video playing"})" else "back"}")
            for (ms in longArrayOf(40, 90, 140, 200)) hints.postDelayed({ Log.i(TAG, "hints: +$ms ms alpha ${"%.2f".format(hints.alpha)} y ${hints.translationY.toInt()}") }, ms)      // test only (R279): the fold, measured
            val lp = hints.layoutParams
            if (want) {
                // slide and fade down first, then give the page the room in one step, so the page moves only once
                hints.animate().cancel()
                // measured on the Odin: FAST with LEAVE showed as one frame (a pop); STANDARD with MOVE folds over about 20 frames
                hints.animate().alpha(0f).translationY(PromptBar.HEIGHT * dp).setDuration(Design.Motion.STANDARD).setInterpolator(Design.Motion.MOVE).withEndAction {
                    if (hintsFolded) { lp.height = 0; hints.layoutParams = lp } }.start()
            } else {
                hints.animate().cancel(); lp.height = (PromptBar.HEIGHT * dp).toInt(); hints.layoutParams = lp
                hints.translationY = PromptBar.HEIGHT * dp
                hints.animate().alpha(1f).translationY(0f).setDuration(Design.Motion.STANDARD).setInterpolator(Design.Motion.ARRIVE).start()
                hintsPeekUntil = 0L
            }
        }
        // while folded: the floating copy shows the same buttons for a moment after a press, and for as long as a panel is open
        val peek = hintsFolded && (now < hintsPeekUntil || panelUp || pop != null || quick.visibility == View.VISIBLE)
        if (hintsFolded) { hintsFloat.mode = hints.mode; hintsFloat.show(hints.place) }
        val to = if (peek) 1f else 0f
        if (peek && hintsFloat.visibility != View.VISIBLE) { hintsFloat.visibility = View.VISIBLE }
        if ((to == 1f && hintsFloat.alpha < 1f && hintsFloat.tag != "in") || (to == 0f && hintsFloat.alpha > 0f && hintsFloat.tag != "out")) {
            hintsFloat.tag = if (to == 1f) "in" else "out"
            hintsFloat.animate().cancel()
            hintsFloat.animate().alpha(to).setDuration(if (to == 1f) Design.Motion.FAST else Design.Motion.STANDARD).setInterpolator(if (to == 1f) Design.Motion.ARRIVE else Design.Motion.LEAVE)
                .withEndAction { hintsFloat.tag = null; if (hintsFloat.alpha < 0.01f) hintsFloat.visibility = View.INVISIBLE }.start()
        }
    }

    /** R107: runs first in every frame, whatever is open, so no early return can skip it. */
    private var holdPX = 0f; private var holdPY = 0f
    private fun floatRules(now: Long) {
        // R158: moving while A is held is a drag, not a long press: the ring goes
        if (overlay.holdFrom != 0L && (!aDown || Math.hypot((px - holdPX).toDouble(), (py - holdPY).toDouble()) > DRAG_SLOP * dp)) { overlay.holdFrom = 0L; overlay.invalidate() }
        // R243 (R242-B): A held still on text picks it, a little before the engine's own long press (which would start its own
        // selection with handles and a Copy bubble). Links, pictures and boxes you type in say no, so they keep their own hold.
        if (aDown && overlay.holdFrom != 0L && !tpAsked && partMode == 0 && pop == null && page is GeckoPage &&
            now - aTime > android.view.ViewConfiguration.getLongPressTimeout() * 7 / 10) { tpAsked = true; tpTry(aX, aY) }
        notes.level = tune["notes"]
        (hintsTestMode ?: tune["hints"]).let { if (hints.mode != it) hints.mode = it }
        (if (hints.mode == 3) View.GONE else View.VISIBLE).let { if (hints.visibility != it) hints.visibility = it }      // R137: Hidden: the strip goes, the page gets its room
        // R194: a note about a page shows only on that page's tab; it waits there while you are elsewhere
        (page as? GeckoPage).let { gp -> if (notes.at(gp?.tabKey(), now) { k -> gp?.hasTab(k) == true }) { noteEngaged = false; showNote() } }
        notes.hold(noteEngaged && notes.shown?.question == true, now)      // R191: a question waits while you're on it
        if (notes.tick(now)) { noteEngaged = false; showNote() }
        // R176: a note never covers the part bar: while one shows beside it, the bar rides above the note (and settles back after)
        if (partMode != 0 && ::partBar.isInitialized && partBar.visibility == View.VISIBLE) {
            val nb = if (::noteBar.isInitialized && noteBar.visibility == View.VISIBLE && noteHost.alpha > 0.05f && noteBar.width > 0 &&
                (noteBar.left + noteHost.left + noteBar.width) > partBar.left) noteBar.height + Design.Space.M * dp else 0f
            val to = -nb; val y = partBar.translationY
            if (y != to) partBar.translationY = if (Math.abs(to - y) < 1f) to else y + (to - y) * 0.3f
        }
        // R149: the time line on a note you can act on (questions while not being answered show none: you're choosing)
        notes.shown?.let { n -> if (::noteBar.isInitialized) {
            val l = n.live
            if (l != null) {
                l.pull?.invoke()
                if (noteSub.text.toString() != l.sub) { noteSub.text = l.sub; noteSub.visibility = View.VISIBLE }
                // the rail glides to what's done (never back), and sweeps while it can't tell yet
                if (l.part >= 0f) { liveShown = if (liveShown < 0f) l.part else (liveShown + (l.part - liveShown) * 0.22f).coerceAtLeast(liveShown); noteBg.sweep = -1f; noteBg.part = liveShown }
                else { liveShown = -1f; noteBg.part = 0f; noteBg.sweep = ((now - liveFrom) % 1300L) / 1300f }
            } else { noteBg.sweep = -1f; noteBg.part = if (n.question && !noteEngaged) notes.left(now) else -1f }
        } }
        // R110: the dip over the page lifts here, so it lifts whatever is open (it used to wait behind the menu and History)...
        if (veilFrom != 0L && (((page as? GeckoPage)?.drawn != false) || now - veilFrom > 400L)) {
            veilFrom = 0L; veil.animate().alpha(0f).setDuration(Design.Motion.STANDARD).setInterpolator(Design.Motion.ARRIVE).start()
        }
        // R111: while the tab pill shows, a name or icon that arrives shows at once (checked four times a second)
        if (now - pillFreshAt > 250L && pill.isShowing()) { pillFreshAt = now; (page as? GeckoPage)?.let { g -> pill.refresh(tabList(g), secAt(g)) } }
        // ...and it can never stay: 0.9 s after it came down it is gone, whatever happened in between
        if (markVeilAt != 0L && now - markVeilAt > 3000L) liftMarkVeil()       // never hide a page for long
        if (markVeilAt != 0L && (page as? GeckoPage)?.loadingSince == 0L && now - markVeilAt > 2000L) liftMarkVeil()
        if (veil.alpha > 0.01f && markVeilAt == 0L) { if (veilDownAt == 0L) veilDownAt = now else if (now - veilDownAt > 900L) { veilFrom = 0L; veil.animate().cancel(); veil.alpha = 0f } } else veilDownAt = 0L
        // R107 hard rule: Thimble's floating things never overlap or fight. Each has its place and one owner at a time.
        //  · Top centre: quick search, else the tab pill, else a short label, else "still loading". Never two at once.
        //  · Bottom left: notes. Hidden while the keyboard, the menu, History or the tune panel is open (they come back after).
        //  · The slider chip beside the frame keeps clear of the note card.
        //  · A full panel (menu, History, tune) hides everything that floats over the page.
        val panelUp = shelf.visibility == View.VISIBLE || hist.visibility == View.VISIBLE || dlUp() || settings.visibility == View.VISIBLE || overlay.tuneOpen
        pill.alpha = if (panelUp || quick.visibility == View.VISIBLE) 0f else 1f
        tourFrame(panelUp, now)
        hintsFoldRule(panelUp, now)
        // R275: the find bar steps aside while the menu or another panel is up (it sat over the menu's tab cards)
        if (::findBar.isInitialized && findText != null && findBar.visibility != View.GONE) { val v = if (panelUp || pop != null) View.INVISIBLE else View.VISIBLE; if (findBar.visibility != v) findBar.visibility = v }
        overlay.topBusy = quick.visibility == View.VISIBLE || (pill.alpha > 0f && pill.isShowing())
        val histOwn = hist.visibility == View.VISIBLE && notes.shown?.key?.startsWith("hist") == true
        // R110: while History shows its own note, the closed-tabs column ends above it, so no row ever sits under the card
        if (::histLeft.isInitialized) {
            val inset = if (histOwn && noteBar.visibility == View.VISIBLE) noteBar.height + ((Design.Space.L + Design.Space.M) * dp).toInt() else 0
            if (histLeft.paddingBottom != inset) histLeft.setPadding(0, 0, 0, inset)
        }    // History's own notes (undo, opened) show inside it
        // R152: a tab closed from the menu shows its Undo above the menu (the menu is where you did it)
        val menuOwn = shelf.visibility == View.VISIBLE && hist.visibility != View.VISIBLE && !dlUp() && settings.visibility != View.VISIBLE && notes.shown?.key in MENU_NOTES
        noteHost.alpha = if (pop?.kind?.let { it == "welcome" || it.startsWith("quick-") } == true || (panelUp && !histOwn && !menuOwn && !(dlUp() && notes.shown?.key?.startsWith("dl") == true)) || quick.visibility == View.VISIBLE || imeShowing()) 0f else 1f
        overlay.avoid = if (noteHost.alpha > 0f && noteBar.visibility == View.VISIBLE) android.graphics.RectF(noteHost.left + noteBar.left.toFloat(), noteHost.top + noteBar.top.toFloat(), noteHost.left + noteBar.right.toFloat(), noteHost.top + noteBar.bottom.toFloat()) else null
    }

    /** The loading line along the top (and "Still loading"). R308: also run on Thimble's own screens (the game, the "didn't
     *  open" page), which skip the rest of the frame: the line had frozen there as a short stub at the left. */
    private fun loadingLine(now: Long, dt: Float) {
        (page as? GeckoPage)?.let { g ->
            val since = g.loadingSince
            // R323: Thimble's own game, opened from the start page's thimble, arrives with no loading line (it's instant, and seamless)
            val own = isStart(g.loadingUrl) || g.loadingUrl?.let { it.startsWith("http://127.0.0.1:") && it.contains("/game.html") } == true
            if (since > 0L && !own) {
                if (overlay.loadAlpha < 0.05f) overlay.loadLine = 0.04f        // a new load starts from the left
                val goal = max(0.06f, g.progress / 100f)
                if (goal > overlay.loadLine) overlay.loadLine += (goal - overlay.loadLine) * (1f - exp(-dt * 5f))
                overlay.loadAlpha = min(1f, overlay.loadAlpha + dt / 0.15f); overlay.loadMs = now - since; overlay.loadDone = false
            } else if (overlay.loadAlpha > 0f) {
                overlay.loadLine += (1f - overlay.loadLine) * (1f - exp(-dt * 14f)); overlay.loadDone = true
                if (overlay.loadLine > 0.995f || own) overlay.loadAlpha = max(0f, overlay.loadAlpha - dt / 0.3f)
            }
            overlay.stillLoading = if (since > 0L && !own && now - since > 3000L) hostOf(g.loadingUrl ?: g.url).ifEmpty { "this page" } else ""
        }
    }

    override fun doFrame(frameNanos: Long) {
        if (!running) return
        (page as? GeckoPage)?.let { it.frameAt = frameNanos / 1_000_000L; it.frameNs = frameNanos }
        loadLineFrame()
        duskLine?.let { d -> if (d.visibility == View.VISIBLE) {
            val busy = max(overlay.loadAlpha, if (::loadLine.isInitialized && loadLine.visibility == View.VISIBLE) loadLine.alpha else 0f)
            val a = 1f - 0.75f * busy.coerceIn(0f, 1f); if (kotlin.math.abs(d.alpha - a) > 0.004f) d.alpha = a } }
        floatRules(SystemClock.uptimeMillis())
        carryFrame(SystemClock.uptimeMillis()); flickFrame(SystemClock.uptimeMillis())
        val rawDt = if (lastFrame == 0L) 0f else (frameNanos - lastFrame) / 1e9f
        val dt = if (lastFrame == 0L) 0.016f else rawDt.coerceIn(0.001f, 0.05f)
        lastFrame = frameNanos
        val now = SystemClock.uptimeMillis()
        if (simUntil != 0L) {             // a test from the PC is holding the sticks
            if (now < simUntil) { lx = simLx; ly = simLy; rx = simRx; ry = simRy }
            else { simUntil = 0L; lx = 0f; ly = 0f; rx = 0f; ry = 0f }
        }
        holds(now)
        if (cover.visibility == View.VISIBLE && !coverLifting && resumeCover) {
            if ((page as? GeckoPage)?.drawn != false) { resumeCover = false; liftCover(0L); Log.i(TAG, "launch: page you were on drawn, cover lifts at +${now - launchAt} ms"); launchAt = 0L
                cover.postDelayed({ skeleton.visibility = View.VISIBLE; launchLogo.visibility = View.VISIBLE; snapView?.visibility = View.GONE; snapView?.setImageDrawable(null) }, 400L) }      // back for the next start page, once the cover has gone
        } else if (cover.visibility == View.VISIBLE && !coverLifting && launchLogo.done) {
            val g = page as? GeckoPage
            val ready = if (coverSince == 0L) g == null || (isStart(g.url) && g.painted)
                else g == null || (coverSawStart && isStart(g.url) && g.drawn) || now - coverSince > 1500L
            if (ready) { if (launchAt != 0L) { Log.i(TAG, "launch: start page ready, cover lifts at +${now - launchAt} ms"); launchAt = 0L }; liftCover(0L) }
        }
        // quick search closes with the keyboard: Inlay's B hides the keyboard itself, and that press never reaches the app.
        // But voice typing also hides the keyboard for a moment (another keyboard or a voice window takes over), so it only
        // closes when the keyboard has been gone for 0.8 s, nothing else has the screen, and no words are waiting in the box (R94).
        if (::quick.isInitialized && quick.visibility == View.VISIBLE && Build.VERSION.SDK_INT >= 30) {
            val imeOn = window.decorView.rootWindowInsets?.isVisible(WindowInsets.Type.ime()) == true
            if (imeOn) { quickImeSeen = true; quickImeGoneAt = 0L }
            else if (quickImeSeen) {
                if (quickImeGoneAt == 0L || !hasWindowFocus()) quickImeGoneAt = now
                else if (now - quickImeGoneAt > 600L && quickBox.text.isEmpty()) closeQuick()      // a keyboard's own close; B is caught before it
            }
        }
        // R230: while quick search is open nothing behind it moves (R231: the suggestions are picked with buttons, see sugKey)
        if (::quick.isInitialized && quick.visibility == View.VISIBLE) { Choreographer.getInstance().postFrameCallback(this); return }
        if (shelf.visibility == View.VISIBLE && shelfDownloads) fillShelf(now)
        val w = overlay.width.toFloat(); val h = overlay.height.toFloat()
        if (w <= 0f || h <= 0f) { Choreographer.getInstance().postFrameCallback(this); return }
        if (!pointerPlaced) { px = w / 2f; py = h / 2f; homeX = px; homeY = py; pointerPlaced = true }
        snapWhenStill(now)
        (page as? GeckoPage)?.let { g -> if (g.shownCount != seenShown) { val first = seenShown < 0; seenShown = g.shownCount; if (!first || lastUseAt == 0L) sleepPointer() }
            if (g.woke) { g.woke = false; if (!first0()) restPicture(g) }
            if (restHold && hypot(rx, ry) > 0.3f) liftRest("scroll")
            // R272: the picture stays until the page has loaded, drawn and scrolled back to where it was (it came back at the top for a frame first)
            if (restHold && holdAt != 0L && (now - holdAt > REST_HOLD_MAX || (restDoneAt != 0L && g.drawn && ((!g.darkVeiled && g.backAtWakeY && now - restDoneAt >= REST_SETTLE) || now - restDoneAt > REST_SETTLE_MAX)))) {
                Log.i(TAG, "rest picture: lifted ${now - holdAt} ms after it showed, back at y=${g.backAtWakeY} dark veil=${g.darkVeiled}"); restHold = false; restDoneAt = 0L; g.wakeY = -1; releaseHold(0L) } }

        if (simUntil == 0L) learnSticks()
        bounceL = snapL.ignore(lx, ly, dt)                            // the stick springing back is not a push the other way

        // R151: a hold-A menu owns every direction, the D-pad's stick-like signal and the left stick too, so nothing behind it moves
        if (pop != null) {
            if (dlUp()) dlRefresh(now)
            shelfDirections(now, ::popMove)
            Choreographer.getInstance().postFrameCallback(this)
            return
        }
        // R177 (Emre: "the D-pad doesn't translate to that setting"): fixing a part owns every direction too. The Odin's D-pad
        // sends a stick-like signal with its key; read only as a key, that signal moved the page's highlight instead.
        if (partMode != 0) {
            shelfDirections(now, ::partDir)
            // R185/R189: holding X where it removes: from a quarter second the pill says what goes and fills; full after a second
            if (snipXAt != 0L && !snipXHeld && holdWhat() != null) {
                val held = now - snipXAt
                if (!snipHolding && held > SNIP_HOLD_FROM) { snipHolding = true; partPickBar() }
                snipFill?.level = ((held - SNIP_HOLD_FROM).coerceAtLeast(0L) * 10000L / (SECTION_HOLD - SNIP_HOLD_FROM)).toInt().coerceIn(0, 10000)
                if (held >= SECTION_HOLD) { val what = holdWhat(); snipXHeld = true; snipHolding = false; tick(); if (what == "fix") partReset() else tourRemove() }
            }
            // R181 (Emre: "I instinctually try to use the right stick to scroll"): the right stick scrolls the page while picking;
            // when it rests, the ring stays if its part is in sight, else it moves to the part in the middle
            val rmR = Steering.rounded(rx, ry, maxR); val rcR = Steering.stickCurve(rmR, DEAD); val rRaw = hypot(rx, ry)
            if (rcR > 0f && rRaw > 0f) { pageScroll(0f, ry / rRaw * rcR * tune.scrollSpeed * dp * dt); partScrolledAt = now }
            else if (partScrolledAt != 0L && now - partScrolledAt > 160L) { partScrolledAt = 0L
                if (partMode == 1 && !partBusy && !snipTour && partKind != "text") page.call("PART_NEAR", "") { r -> runOnUiThread { partJson(r)?.takeIf { it.optInt("ok") == 1 && partMode == 1 }?.let { partShow(it) } } } }
            // R183 (Emre: "the scroll bar doesn't seem to move" while picking): the frame ends early here, so the bar
            // was never told the page had moved. It follows the page while picking too, for the stick and the D-pad alike
            run {
                val maxY = page.maxScrollY().toFloat(); val y = page.drawY; val vh = overlay.height.toFloat()
                if (railLastY < 0f || abs(y - railLastY) > 0.5f) { if (railLastY >= 0f) railMovedAt = now; railLastY = y }
                val want = maxY > vh * 0.1f && now - railMovedAt < 900L
                overlay.railStyle = tune["rail"]
                overlay.railAlpha = if (want) min(1f, overlay.railAlpha + dt / 0.12f) else max(0f, overlay.railAlpha - dt / 0.25f)
                if (maxY > 0f) {
                    overlay.railPos = (y / maxY).coerceIn(0f, 1f)
                    val screens = (maxY + vh) / vh
                    val goal = if (screens <= 3f) 1f / screens else (1f / 3f) * Math.pow((3f / screens).toDouble(), 0.45).toFloat()
                    overlay.railLen = if (overlay.railAlpha < 0.02f) goal else overlay.railLen + (goal - overlay.railLen) * (1f - exp(-dt * 10f))
                }
                overlay.invalidate()
            }
            Choreographer.getInstance().postFrameCallback(this)
            return
        }
        // R134 (R131–R133): hold X on a section: the count turns into the X badge and its ring fills; at the end the whole section closes
        val secF = if (shelf.visibility == View.VISIBLE && menuXAt != 0L && !menuXHeld) shelf.findFocus()?.takeIf { it.tag == "secP" || it.tag == "secT" || (it.tag as? String)?.startsWith("secG") == true } else null
        if (secF != null) {
            val k = (now - menuXAt).toFloat() / SECTION_HOLD
            if (secRing == null && now - menuXAt > 120L) {
                (secF.findViewWithTag<FrameLayout>("count"))?.let { f -> f.removeAllViews(); secRing = XRing(this).also { f.addView(it, FrameLayout.LayoutParams((COUNT_W * dp).toInt(), (COUNT_W * dp).toInt(), Gravity.CENTER)) } }
                hints.show("menu-hold")
            }
            secRing?.progress = k
            if (k >= 1f) { menuXHeld = true; tick(); snd(Sounds.Cue.CLOSE_TAB); (secF.tag as String).let { t -> if (t.startsWith("secG")) closeGroupTabs(t.removePrefix("secG")) else closeSection(t == "secP") } }
        } else
        if (shelf.visibility == View.VISIBLE && pop == null && tabMoving < 0 && menuADownAt != 0L && !menuAHeld && now - menuADownAt >= HOLD) {
            menuAHeld = true; menuADownAt = 0L
            val f = shelf.findFocus()
            holdOpening = f?.tag != "snap"
            if (f?.tag == "snap") { tick(); takeScreenshot(whole = tune["shot"] != 1) }
            else if (f === address) addressMenuOpen()
            else if ((f?.tag as? String)?.startsWith("secG") == true) groupMenuOpen((f.tag as String).removePrefix("secG"))
            else (f?.tag as? String)?.removePrefix("tab")?.toIntOrNull()?.let { if (tabPicking) tabPickMenu(it) else tabMenuOpen(it) }
        }
        // R364 (Emre: holding X on a tab "should have a visual feedback that they are deleting the tab", not on a quick press): after a
        // moment the card's close mark turns into the X ring and fills, the same ring a section shows (R134), and the card dims with it.
        // Let go early and both go back; when it's full the tab closes.
        val tabF = if (shelf.visibility == View.VISIBLE && menuXAt != 0L && !menuXHeld && !menuResting && !tabPicking) shelf.findFocus()?.takeIf { (it.tag as? String)?.let { t -> t.startsWith("tab") && t.removePrefix("tab").toIntOrNull() != null } == true } else null
        if (tabF != null && now - menuXAt >= TAB_RING_FROM) {
            val k = ((now - menuXAt - TAB_RING_FROM).toFloat() / (TAB_HOLD - TAB_RING_FROM)).coerceIn(0f, 1f)
            val card = tabF as? FrameLayout
            if (card != null && (tabRing == null || tabRingCard !== card)) { tabRingOff()
                val inset = (Look.RING * dp).toInt()
                card.clipToOutline = true          // the line follows the card's rounded corners
                tabRing = CloseBar(this).also { b -> card.addView(b, FrameLayout.LayoutParams(MATCH_PARENT, inset, Gravity.BOTTOM).apply { bottomMargin = inset; leftMargin = inset; rightMargin = inset }) }
                tabRingCard = card
                card.findViewWithTag<TextView>("cardsite")?.let { t -> tabRingSite = t.text; t.text = "Closing…" }
                card.findViewWithTag<View>("cardx")?.alpha = 1f }
            tabRing?.progress = k
            if (card != null) for (c in 0 until card.childCount) card.getChildAt(c).let { v -> if (v !== tabRing && v.tag != "cardx") v.alpha = 1f - 0.35f * k }
        } else if (tabRing != null && (menuXAt == 0L || tabF == null)) tabRingOff()
        if (shelf.visibility == View.VISIBLE && menuXAt != 0L && !menuXHeld && now - menuXAt >= (if (tabF != null) TAB_HOLD else HOLD)) {   // hold X in the menu: close the tab card you are on
            tabRingOff()
            menuXHeld = true; tick()
            val f = shelf.findFocus()
            if (menuResting) { (f?.tag as? String)?.takeIf { it.startsWith("rest") }?.removePrefix("rest")?.toIntOrNull()?.let { restClose(it) } }
            else if ((f?.tag as? String)?.startsWith("sec") == true) Unit          // R236: a section chip or + never closes the tab you're on
            else { val i = (f?.tag as? String)?.removePrefix("tab")?.toIntOrNull() ?: page.tabIndex
            closeTabAt(i); tourHit("close"); fillShelf(0L); choose(homeSpot()) }
        }
        if (settings.visibility == View.VISIBLE) {      // R126: Settings owns the controller while it is open
            shelfDirections(now, ::settingsMove)
            Choreographer.getInstance().postFrameCallback(this)
            return
        }
        if (dlUp()) {      // R147: Downloads owns the controller while it is open
            if (dlXAt != 0L && !dlXHeld && now - dlXAt >= HOLD) { dlXHeld = true; tick(); if (dlSelecting) dlDeletePicked() else dlDelete(dlFocused()) }
            if (dlADownAt != 0L && !dlAHeld && now - dlADownAt >= HOLD) { dlAHeld = true; if (dlSelecting) { dlFocused()?.let { if (it !in dlPicked) dlToggle(it) }; dlPickMenu() } else dlMenuOpen(dlFocused()) }
            dlRefresh(now)
            shelfDirections(now, ::dlMove)
            Choreographer.getInstance().postFrameCallback(this)
            return
        }
        if (hist.visibility == View.VISIBLE) {      // R107: History owns the controller while it is open
            histSlotStep(dt)
            if (histXAt != 0L && !histXHeld && now - histXAt >= HOLD) { histXHeld = true; tick(); if (histSelecting) histRemovePicked() else histRemove() }
            if (!histSelecting && histADownAt != 0L && !histAHeld && now - histADownAt >= HOLD) {       // R151: hold A: the row's menu (Select several is in it)
                histAHeld = true
                histMenuOpen(hist.findFocus())
            }
            if (quickHistSearchTyping()) { } else shelfDirections(now, ::histMove)
            Choreographer.getInstance().postFrameCallback(this)
            return
        }
        if (shelf.visibility == View.VISIBLE) {     // while the shelf is open, the controller belongs to the shelf
            // R152: carrying a tab, every direction (key, the D-pad's second signal, the stick) carries it; nothing else moves
            shelfDirections(now, if (tabMoving >= 0) ::tabMoveDir else ::shelfMove)
            Choreographer.getInstance().postFrameCallback(this)
            return
        }

        // R272: on Thimble's own "didn't open" and "kept out" pages the D-pad and left stick go from button to button
        if (ownScreen()) {
            if (!onOwnScreen) { onOwnScreen = true; sleepPointer(); heldDir = null; overlay.invalidate(); if (Lab.on) Log.i(TAG, "own screen: on") }
            if (overlay.loadAlpha > 0f || (page as? GeckoPage)?.loadingSince?.let { it > 0L } == true) { loadingLine(now, dt); overlay.invalidate() }
            shelfDirections(now, ::screenStep)
            Choreographer.getInstance().postFrameCallback(this)
            return
        }
        if (onOwnScreen) { onOwnScreen = false; heldDir = null; stickDir = null; if (Lab.on) Log.i(TAG, "own screen: off") }

        if (overlay.tuneOpen) {            // while tuning, the controller belongs to the panel
            directions(now, w, h)
            overlay.labelAlpha = 0f
            overlay.invalidate()
            Choreographer.getInstance().postFrameCallback(this)
            return
        }

        var pointerBusy = false

        // ---- the right stick scrolls, in every way of steering
        val bounceR = snapR.ignore(rx, ry, dt)                        // the stick springing back is not a push the other way
        val rmRaw = if (bounceR) 0f else hypot(rx, ry)
        val rm = if (bounceR) 0f else Steering.rounded(rx, ry, maxR)
        val rc = if (jumpT >= 0f || (rsDownAt != 0L && rsArmed)) 0f else Steering.stickCurve(rm, DEAD)      // a pressed stick never scrolls: the hold stays put
        var wantX = 0f; var wantY = 0f
        if (rc > 0f) {
            pushHeld = if (rm > 0.9f) pushHeld + dt else 0f
            val top = tune.scrollSpeed * dp * Steering.boost(pushHeld)                                     // a long full push picks up pace
            wantX = rx / rmRaw * rc * top; wantY = ry / rmRaw * rc * top                                   // pixels per second
            // what this push scrolls is decided when it starts, and again only if the stick turns from up-down to sideways or back
            val sideways = Steering.leadsSideways(rx, ry, if (latch == null) null else latchSideways)
            if (latch == null || sideways != latchSideways) pick(now, w, h, sideways)
            restSince = 0L
            // a full push that moves nothing, away from the ends, is written to the log with what was going on
            if (rc > 0.5f && latch == ScrollOn.PAGE && abs(ry) > abs(rx) && (if (ry > 0) page.scrollY < page.maxScrollY() - 2 else page.scrollY > 2)) {
                if (deadPush == 0f) stuckFromY = page.scrollY
                deadPush += dt
                if (page.scrollY != stuckFromY) { deadPush = 0f; stuckLogged = false }
                else if (deadPush > 0.6f && !stuckLogged) { stuckLogged = true; Log.w(TAG, "scroll stuck: push=${"%.2f".format(rc)} y=${page.scrollY} max=${page.maxScrollY()} jump=$jumpT inner=$innerScroll ${page.debugLine()}") }
            } else deadPush = 0f
        } else { pushHeld = 0f; deadPush = 0f; stuckLogged = false }
        glide.step(wantX, wantY, dt, tune.glideRise, tune.glideFall, 12f * dp)
        if (latch != null && rc == 0f && !glide.moving && jumpT < 0f) {
            if (restSince == 0L) restSince = now else if (now - restSince > 250L) latch = null
        }

        // while we scroll the page, the pointer and the lit link travel with it
        // R154 (Emre: the pointer looked dragged along by the right stick): the pointer stays where it is on the screen, like a
        // mouse pointer; only a D-pad hop's own scrolling carries the lit link along. R8's jumping frame is handled below:
        // while the stick scrolls, the frame steps away, and it lights what is under the pointer once the page rests.
        val ours = hopScroll != 0f
        val stickScrolling = (latch == ScrollOn.PAGE && glide.moving) || jumpT >= 0f
        if (stickScrolling) scrollRestAt = now
        if (ours && rideOk()) {
            if (!anchored) { anchored = true; anchorX = px + page.drawX; anchorY = py + page.drawY }
        } else anchored = false

        // the jump to the top or bottom
        (page as? GeckoPage)?.exact = jumpT >= 0f || shooting
        if (jumpT >= 0f) {
            if (jumpT == 0f) {
                syncPos()
                val far = jumpTo - posY
                if (abs(far) > h * 1.5f) pageScroll(0f, far - (if (far > 0f) h else -h) * 0.5f)      // far away: skip ahead, then glide the last bit
                jumpFrom = posY
            }
            jumpT = min(1f, jumpT + dt / 0.32f)
            pageScroll(0f, jumpFrom + (jumpTo - jumpFrom) * Steering.easeOut(jumpT) - posY)
            if (jumpT >= 1f) { jumpT = -1f; overlay.edge = jumpEdge; edgeAt = now; railMarkAt = now
                railChipText = when (jumpEdge) { -1 -> "Top of the page"; 1 -> "End of the page"; else -> "" }; railChipAt = now; tick() }
        }

        // the stick's own scrolling
        if (glide.moving && latch != ScrollOn.SIDE) {
            if (jumpT < 0f && latch == ScrollOn.PAGE) { railMarkY = -1f; railChipText = "" }     // scrolling on your own: the way back steps aside
            if (latch == ScrollOn.INNER) {
                if (scale > 0f) page.call("INNER_VEL", "${glide.vx / scale},${glide.vy / scale}", null)
                innerMoving = true; stale = true; staleAt = now
            } else {
                syncPos()
                val ox = posX; val oy = posY
                if (pageScroll(glide.vx * dt, glide.vy * dt)) { aimed = false; pushStuck = false; stuckFor = 0f }
                else if (rc > 0f) {
                    stuckFor += dt
                    if (pushStuck && stuckFor > 0.3f && now - lastStuckHintAt > 6000L) {
                        lastStuckHintAt = now; showLabel("This pop-up can’t scroll", "{LT} makes the page smaller, so more of it fits")
                    }
                }
                // at an end of the page there is nothing left to coast into
                if (posX == ox) glide.stopX()
                if (posY == oy) glide.stopY()
            }
        } else if (innerMoving) {
            innerMoving = false; staleAt = now; dirty = true
            page.call("INNER_VEL", "0,0", null)
        }

        // a hop that had to scroll first
        if (hopScroll != 0f) {
            val step = if (abs(hopScroll) < 1.5f) hopScroll else hopScroll * min(1f, dt * 12f)
            scrollUnder(0f, step); hopScroll -= step
            if (hopScroll == 0f) { dirty = true; pendingSince = now }
        }

        (page as? GeckoPage)?.let { g ->
            // the finger that scrolls goes down where nothing would take it as a press: not on a link, a video's time bar or a list
            val clear = { x: Float, y: Float -> val m = 12f * dp; boxes.none { x > it.l - m && x < it.r + m && y > it.t - m && y < it.b + m } }
            var fxh = -1f; var fyh = -1f
            if (!innerScroll && pointerOn(w, h) && clear(px, py)) { fxh = px; fyh = py }
            else loop@ for (fy in floatArrayOf(0.5f, 0.35f, 0.65f, 0.2f, 0.8f)) for (fx in floatArrayOf(0.5f, 0.3f, 0.7f, 0.12f, 0.88f, 0.04f, 0.96f)) {
                if (clear(w * fx, h * fy)) { fxh = w * fx; fyh = h * fy; break@loop }
            }
            g.fingerHomeX = fxh; g.fingerHomeY = fyh
        }
        page.frame()
        if (anchored) { px = anchorX - page.drawX; py = anchorY - page.drawY }

        // ---- the left stick moves the pointer
        if (mode != Mode.HOP) {
            val lmRaw = if (bounceL) 0f else hypot(lx, ly)
            val lm = if (bounceL) 0f else Steering.rounded(lx, ly, maxL)
            val lc = Steering.reach(lm, DEAD)
            if (lc > 0f) {
                if (!ready(now, w, h)) wake(now, w, h)       // hidden or carried off the screen: back at once, and moving
                use(now); aimed = true
                stickActive = true; snapT = -1f
                headX = lx / lmRaw; headY = ly / lmRaw
                holdTime = if (lc >= 0.97f) holdTime + dt else 0f
                pushTime += dt
                pushBins[(lc * 10f).toInt().coerceIn(0, 9)]++
                var speed = tune.pointerSpeed * dp * Steering.pointerGain(lc, pushTime, holdTime)
                if (mode == Mode.MAGNET && !aDown && tune.magnetNear > 0f && lc < 0.9f) {      // travelling at a full push: links don't slow it
                    val n = Steering.nearest(catchable, px, py)
                    if (n >= 0 && n != focus && n < boxes.size && boxes[n].distanceTo(px, py) <= tune.magnetNear * dp) speed *= tune.magnetSlow      // links feel sticky as you arrive; leaving the lit one is never slowed (R101: "push far")
                }
                var nx = px + lx / lmRaw * speed * dt
                var ny = py + ly / lmRaw * speed * dt
                var ex = 0f; var ey = 0f
                if (nx < 0f) { ex = nx; nx = 0f } else if (nx > w) { ex = nx - w; nx = w }
                if (ny < 0f) { ey = ny; ny = 0f } else if (ny > h) { ey = ny - h; ny = h }
                px = nx; py = ny; homeX = px; homeY = py; pointerBusy = true
                scrollUnder(ex, ey)                          // pushing against an edge scrolls
                placed()
            } else if (stickActive) {
                stickActive = false; holdTime = 0f; pushTime = 0f
                if (mode == Mode.MAGNET && !aDown && pointerOn(w, h)) startSnap(w, h)
            }
            if (snapT >= 0f) {
                snapT += dt / 0.11f
                val k = min(snapT, 1f); val e = 1f - (1f - k) * (1f - k)
                px = snapFromX + (snapToX - snapFromX) * e; py = snapFromY + (snapToY - snapFromY) * e
                if (snapT >= 1f) snapT = -1f
                homeX = px; homeY = py; pointerBusy = true; placed()
            }
            // holding A and moving is a drag: sliders, maps, anything a finger could pull
            if (aDown && (abs(px - aX) > 0.5f || abs(py - aY) > 0.5f)) {
                aX = px.coerceIn(1f, w - 1f); aY = py.coerceIn(1f, h - 1f); touch(MotionEvent.ACTION_MOVE)
            }
        }

        // where every link is on screen right now
        val sx = page.drawX; val sy = page.drawY
        boxes = targets.map { if (it.fixed) it.box else it.box.offset(-sx, -sy) }
        if (focus >= boxes.size) focus = -1
        // videos, sound players and anything filling much of the screen don't catch the pointer or get a frame:
        // the pointer stays a pointer over them, so their own buttons (play, the time bar) can be aimed at and pressed
        val screenArea = w * h
        // R153: a picture that is a link may be big (a woodcut filling the side of an article) and still catches the pointer
        catchable = boxes.mapIndexed { i, b -> if (targets[i].kind == MEDIA || (b.r - b.l) * (b.b - b.t) > screenArea * (if (targets[i].kind == PICTURE) 0.6f else 0.12f)) FAR else b }
        // over a video, a resting mouse keeps its own buttons showing, so what the frame lights is always visible
        if (now - lastHoverAt > 400L && !stale) {
            val litPart = focus in targets.indices && targets[focus].part != 0
            val hx = if (litPart && mode == Mode.HOP) boxes[focus].cx else px; val hy = if (litPart && mode == Mode.HOP) boxes[focus].cy else py
            if (pointerOn(w, h) || litPart) {
                val over = targets.indices.any { targets[it].kind == MEDIA && boxes[it].let { b -> hx >= b.l && hx <= b.r && hy >= b.t && hy <= b.b } }
                // the mouse nudges one pixel each time: Firefox only keeps a video's buttons up while the mouse moves
                if (over) { hoverNudge = -hoverNudge; page.hover((hx + hoverNudge).coerceIn(1f, w - 1f), hy.coerceIn(1f, h - 1f)); lastHoverAt = now; if (litPart && onBar(focus)) barShownAt = now }
            }
        }

        if (mode == Mode.MAGNET) {
            // the pointer rides with the page, so the lit link stays the lit link while scrolling
            var f = if (stale || !pointerOn(w, h) || now - scrollRestAt < 90L) -1 else Steering.steadyFocusAhead(catchable, px, py, headX, headY, stickActive, focus, 4f * dp, 16f * dp)
            // R177 (Emre: parts you can click that Thimble couldn't light): a big link (a whole promo card or banner) doesn't pull the
            // pointer from afar, but with nothing smaller in reach, the pointer resting on it lights it (the smallest one it's on)
            if (f < 0 && !stale && pointerOn(w, h) && now - scrollRestAt >= 90L) {
                var best = -1; var ba = Float.MAX_VALUE
                for (i in boxes.indices) { if (catchable.getOrNull(i) !== FAR || targets[i].kind == MEDIA) continue
                    val b = boxes[i]; if (px < b.l || px > b.r || py < b.t || py > b.b) continue
                    val a = (b.r - b.l) * (b.b - b.t); if (a < ba) { ba = a; best = i } }
                f = best
            }
            // lighting up again after a scroll is quiet: no buzz for something you didn't steer onto
            if (f != focus) { focus = f; if (f >= 0 && !aDown && snapT < 0f && ready(now, w, h) && now - scrollRestAt > 400L) tick() }
        } else if (mode == Mode.FREE || stale) focus = -1

        // a video's own buttons hide after a moment: lighting one brings them back first, so nothing invisible is ever lit
        if (focus != barFocus) { barFocus = focus; if (onBar(focus)) showBar(focus) }      // a mouse move, so it never hides a bar that shows

        directions(now, w, h)
        if (hopScroll != 0f || heldDir != null) pointerBusy = true

        // read the page again when something changed; while the page is only scrolling, nothing new is needed
        val scrollingNow = (latch == ScrollOn.PAGE && glide.moving) || jumpT >= 0f
        if (scrollingNow && rawDt > 0f) {           // how even the frames are while scrolling, for the log
            statFrames++; statTime += rawDt; statWorst = max(statWorst, rawDt); if (rawDt > 1.5f / refresh) statLate++
        }
        if (wasScrolling && !scrollingNow) {
            dirty = true
            if (statFrames > 5) Log.i(TAG, "scroll frames=$statFrames seconds=${"%.2f".format(statTime)} worst_ms=${"%.1f".format(statWorst * 1000f)} late=$statLate hz=${refresh.roundToInt()} ${page.debugLine()}")
            statFrames = 0; statTime = 0f; statWorst = 0f; statLate = 0
        }
        wasScrolling = scrollingNow
        // the page moved for any reason (a finger, the page itself): read it again once it has settled
        if (page.scrollX != seenSX || page.scrollY != seenSY) { seenSX = page.scrollX; seenSY = page.scrollY; scrollMovedAt = now; needRead = true }
        else if (needRead && now - scrollMovedAt > 90L) { needRead = false; dirty = true }
        if (!queryPending) {
            val quiet = now - lastQueryAt
            val go = if ((scrollingNow || innerMoving) && !pointerBusy) false
            else if (dirty) quiet > 60L
            else if (pointerBusy) quiet > 220L
            else quiet > 900L
            if (go) queryTargets(w, h)
        }

        // draw
        val on = pointerOn(w, h)
        // while typing (the keyboard is up for a box on the page), the frame and pointer fade away: the box's own cursor is what matters
        val imeUp = Build.VERSION.SDK_INT >= 30 && window.decorView.rootWindowInsets?.isVisible(WindowInsets.Type.ime()) == true
        // R101: the keyboard put away while typing (B): the box lets go, so its own focus ring never doubles up with the frame
        // R143: but voice typing also hides the keyboard for a moment (Inlay hands over to a voice keyboard, or a voice window
        // takes the screen). Letting go of the box then closed the voice keyboard straight away. So the box only lets go once
        // the keyboard has been gone for 0.7 s while Thimble has the screen; a keyboard that comes back in time keeps the box.
        if (imeWasUp && !imeUp && (typing || typingShape != null)) leaveArmedAt = now
        if (imeUp || shelf.visibility == View.VISIBLE || quick.visibility == View.VISIBLE) leaveArmedAt = 0L
        else if (leaveArmedAt != 0L && !hasWindowFocus()) leaveArmedAt = now
        else if (leaveArmedAt != 0L && now - leaveArmedAt > 700L) { page.call("LEAVE_FIELD", "0", null); typing = false; leaveArmedAt = 0L }
        // R231 (Emre: after typing in the start page box "the cursor on the start page starts slowly drifting as if the stick
        // was being touched"): while a keyboard is up it gets the sticks, including the moment they spring back to the middle,
        // so Thimble kept the last push it saw. Whenever a keyboard comes or goes, the sticks start again from rest.
        if (imeUp != imeWasUp) { lx = 0f; ly = 0f; rx = 0f; ry = 0f }
        if (imeUp != imeWasUp) Log.i(TAG, "ime keyboard ${if (imeUp) "up" else "down"} typing=$typing focus=${page.view.hasFocus()} cur=${currentFocus?.javaClass?.simpleName} ime=${runCatching { android.provider.Settings.Secure.getString(contentResolver, android.provider.Settings.Secure.DEFAULT_INPUT_METHOD)?.substringBefore('/') }.getOrNull()} win=${hasWindowFocus()}")
        imeWasUp = imeUp
        // test only (R148): note the moment any keyboard app goes into Android's full-screen typing box
        val fs = runCatching { getSystemService(InputMethodManager::class.java)?.isFullscreenMode == true }.getOrDefault(false)
        if (fs != imeFullWas) { imeFullWas = fs; Log.i(TAG, "ime full-screen box ${if (fs) "ON" else "off"}") }
        if (typing && !imeUp && leaveArmedAt == 0L && now - typingAt > 1200L) typing = false
        // R101: while the menu is open the page's frame steps back (it can't be used from there); it comes back with a short fade
        val menuUp = shelf.visibility == View.VISIBLE || quick.visibility == View.VISIBLE
        fade = if (ready(now, w, h) && !typing && !imeUp && !menuUp) (if (fade < 1f && wasHidden) min(1f, fade + dt / 0.09f) else 1f)
               else max(0f, fade - dt / (if (typing) 0.12f else if (menuUp) 0.08f else 0.18f))
        if (menuUp && fade < 0.01f) wasHidden = true else if (fade >= 1f) wasHidden = false
        var lit = -1
        if (!stale) {
            if (mode == Mode.FREE) {
                // Free only lights sliders, to show what left and right will do
                val u = if (on) Steering.under(boxes, px, py) else -1
                if (u >= 0 && targets[u].kind == SLIDER) lit = u
            } else if (focus in boxes.indices && onScreen(boxes[focus], w, h)) lit = focus
            // R109 guardrail: never frame something that fills most of the screen (a page wrapper, or a stale match after a
            // tab change): it reads as the whole screen lit up. Such a thing is never what you meant.
            if (lit >= 0 && boxes[lit].let { b -> (min(b.r, w) - max(b.l, 0f)) * (min(b.b, h) - max(b.t, 0f)) } > w * h * 0.45f) lit = -1
            if (leavingAt != 0L && now - leavingAt < 1500L) lit = -1
            if (!pageShows()) lit = -1          // nothing is lit that can't be seen: launch cover up, or the next page not drawn yet
            // a playing video hides its bar after a moment: the frame goes with it, and the next press brings both back
            if (lit >= 0 && onBar(lit) && now - barShownAt > 2600L) lit = -1
        }
        overlay.pointerX = px; overlay.pointerY = py
        // resting on a lit link, the frame alone marks the spot; the dot would only hide a letter of it
        val resting = mode == Mode.MAGNET && lit >= 0 && !aDown && !stickActive && snapT < 0f
        overlay.showPointer = mode != Mode.HOP && on && lit >= 0 && !resting && !aDown && dotWanted(lit) && targets.getOrNull(lit)?.kind != QUIET
        overlay.dotAlpha += ((if (overlay.showPointer) 1f else 0f) - overlay.dotAlpha) * min(1f, dt / 0.09f)
        overlay.fade = if (now < quietUntil) 0f else fade
        // R279: the free ring's own early fade (Instantly 0.25 s, 1 s); any use brings it back at once
        val ringIn = tune.ringAfter.let { it == 0L || now - lastUseAt < it }
        restFade = if (ringIn) 1f else max(0f, restFade - dt / 0.18f)
        overlay.restFade = restFade
        // R364 (Emre: still the square highlight and no wiggle in his Thimble, which steers in Free): in Free nothing is ever lit, so the
        // thimble was only told about in Magnetic. Under the pointer in Free it now gets no hover outline and does its own wiggle and glow.
        // R364-2B (Emre: hide the pointer there too, "seamless and never glitchy"): the ring melts away over it the way it leaves a
        // lit link in Magnetic (the same morph), and comes back the moment the pointer moves off.
        val quietU = if (mode == Mode.FREE && !stale && on && lit < 0 && pageShows()) Steering.under(boxes, px, py).takeIf { it >= 0 && targets[it].kind == QUIET } ?: -1 else -1
        // one outline: the frame around the lit link, else the pointer ring. Morph makes it flow from one to the other.
        val want: Shape?; val wantId: Long
        if (lit >= 0) {
            val b = boxes[lit]; val g = SteerOverlay.OUT_GAP * dp
            want = Shape(b.l - g, b.t - g, b.r + g, b.b + g, SteerOverlay.FRAME_R * dp, 1f); wantId = targets[lit].box.l.roundToInt() * 100003L + targets[lit].box.t.roundToInt()
        } else if (mode != Mode.HOP && on && pageShows() && quietU < 0) {
            val r = tune.pointerRadius * dp * (if (aDown) 0.75f else 1f)
            want = Shape(px - r, py - r, px + r, py + r, r, 0f); wantId = Long.MIN_VALUE + 1
        } else { want = null; wantId = Long.MIN_VALUE + 2 }
        // typing (R96): the frame doesn't follow the page while the keyboard opens and the page shifts. It tightens a
        // touch onto the box it was on and fades out there (0.12 s); when typing ends it comes back the usual way.
        if (now < frameCalmUntil) { morph.step(null, Long.MIN_VALUE + 3, dt); spring.step(null, Long.MIN_VALUE + 3, dt); overlay.shape = null }      // R123
        else if (wasHidden && fade < 0.01f) { morph.step(null, Long.MIN_VALUE + 3, dt); spring.step(null, Long.MIN_VALUE + 3, dt) }
        else if (typing || (imeUp && typingShape != null)) {
            val s0 = typingShape ?: overlay.shape
            if (typingShape == null) typingShape = s0
            overlay.shape = s0?.let { s -> val k = (1f - fade) * SteerOverlay.SINK * dp; Shape(s.l + k, s.t + k, s.r - k, s.b - k, s.rad, s.frame) }
            morph.step(null, Long.MIN_VALUE + 3, dt); spring.step(null, Long.MIN_VALUE + 3, dt)
        } else {
            typingShape = null
            val how = tune["motion"]
            if (calm) { overlay.shape = want; morph.step(null, Long.MIN_VALUE + 3, dt); spring.step(null, Long.MIN_VALUE + 3, dt) }
            else if (how == 0) { overlay.shape = morph.step(want, wantId, dt); spring.step(null, Long.MIN_VALUE + 3, dt) }
            else { spring.style = how; overlay.shape = spring.step(want, wantId, dt); morph.step(null, Long.MIN_VALUE + 3, dt) }
        }
        overlay.ghost = spring.ghost; overlay.ghostAlpha = spring.ghostAlpha
        overlay.highlight = if (lit >= 0) boxes[lit] else null
        // R280-B: in Free, the link under the pointer gets a faint outline, like a mouse's hover on a PC (no pull, no frame).
        // Not on videos or big wrappers (they don't catch the pointer), not while the pointer has faded away or a slider is lit.
        val hoverU = if (mode == Mode.FREE && !stale && on && lit < 0 && restFade > 0.5f && pageShows() && !aDown) Steering.under(boxes, px, py).takeIf { it >= 0 && catchable.getOrNull(it) !== FAR && targets[it].kind != MEDIA && targets[it].kind != QUIET } ?: -1 else -1
        if (hoverU >= 0) { if (overlay.hover != boxes[hoverU] && overlay.hoverAlpha < 0.05f) overlay.hoverAlpha = 0f; overlay.hover = boxes[hoverU]; overlay.hoverAlpha = min(1f, overlay.hoverAlpha + dt / 0.09f) }
        else overlay.hoverAlpha = max(0f, overlay.hoverAlpha - dt / 0.12f)
        // a slider you are only passing shows how to take hold of it; one you hold shows what left and right do
        // let go only when the ring has moved to something that isn't a slider; a page re-read in between (lit -1 for a frame) keeps the hold
        if (lit >= 0 && grabBox != null && targets[lit].kind != SLIDER && mode != Mode.FREE) grabBox = null
        val holding = lit >= 0 && (mode == Mode.FREE || isGrabbed(lit))
        overlay.chipHeld = holding && mode != Mode.FREE
        if (lit != litWas) { litWas = lit; litSince = now }
        // R115: resting on a link for a while, once A has stepped out of the strip: a quiet reminder beside it
        val remind = lit >= 0 && targets[lit].kind != SLIDER && targets[lit].kind != QUIET && !stickActive && !aDown && now - litSince > 2500L && hints.mode == 0 && hints.isLearned("page", "A")
        // R323 (Emre: no square highlight; the thumb should wiggle and shine a little): Thimble draws nothing there and tells the page
        // (lab 514: while A was held the page re-read its parts, nothing was lit for a moment and Thimble's own frame showed; it stays quiet then)
        val quietNow = if (lit >= 0 && lit in targets.indices) targets[lit].kind == QUIET else quietU >= 0 || (overlay.quiet && (aDown || stale))
        if (quietNow != overlay.quiet) page.call("QUIET_LIT", if (quietNow) "1" else "0", null)
        overlay.quiet = quietNow
        overlay.chipAlpha = if (remind) ((now - litSince - 2500L) / 300f).coerceIn(0f, 1f) else 1f
        // R164: the buttons as badges, a word or two each (the card shows "held" by its Pine edge)
        overlay.chip = if (remind) "{A} Open" else if (lit < 0 || targets[lit].kind != SLIDER) "" else if (!holding) when (targets[lit].part) {
            2 -> "{A} Skip through"
            4 -> "{A} Change volume"
            else -> "{A} Change"
        } else when (targets[lit].part) {
            2 -> "{DPAD} Skip    {A} Done"
            4 -> "{DPAD} Volume    {A} Done"
            else -> if (mode == Mode.FREE) "{DPAD} Change" else "{DPAD} Change    {A} Done"
        }
        overlay.labelAlpha = ((labelUntil - now) / 300f).coerceIn(0f, 1f)
        // loading is always visible: a Pine line along the top, and after 3 s a "Still loading" sign with the site's name
        // The line glides to what the engine reports (it never jumps, and never runs ahead of the real progress);
        // a soft light keeps moving along it while the page works; at the end it fills, then fades. Not on the start page.
        loadingLine(now, dt)
        // R119: the scroll bar, drawn by Thimble (the page's own is hidden)
        run {
            val style = tune["rail"]; overlay.railStyle = style
            val maxY = page.maxScrollY().toFloat(); val y = page.drawY; val vh = overlay.height.toFloat()
            if (railLastY < 0f || abs(y - railLastY) > 0.5f) { if (railLastY >= 0f) railMovedAt = now; railLastY = y }
            if (railMarkY >= 0f && now - railMarkAt > 8000L && jumpT < 0f) { railMarkY = -1f; railGoalY = -1f }
            val covered = markVeilAt != 0L || shelf.visibility == View.VISIBLE || hist.visibility == View.VISIBLE || dlUp() || settings.visibility == View.VISIBLE || quick.visibility == View.VISIBLE || overlay.tuneOpen
            if (railNote.isNotEmpty() && now - railNoteAt > 2600L) railNote = ""
            val railNoteOn = railNote.isNotEmpty() && now - railNoteAt < 2200L
            // R139: after a jump the bar and its "Back to where you were" stay 2.2 s (long enough to read), then fade like any other time;
            // clicking R again still takes you back for the full 8 s (it used to keep the bar up all that time)
            val want = !covered && maxY > vh * 0.1f && (      // a page that barely scrolls (the start page) gets no bar
railNoteOn || now - railMovedAt < 900L || jumpT >= 0f || (style == 2 && railMarkY >= 0f && now - railMarkAt < 2200L) || (style == 1 && now - railChipAt < 1400L))
            overlay.railAlpha = if (want) min(1f, overlay.railAlpha + dt / 0.12f) else max(0f, overlay.railAlpha - dt / 0.25f)
            if (maxY > 0f) {
                overlay.railPos = (y / maxY).coerceIn(0f, 1f)
                // R120: true to the page up to three screens; longer pages shrink the bar more gently, so it never turns into a dot
                val screens = (maxY + vh) / vh
                val goal = if (screens <= 3f) 1f / screens else (1f / 3f) * Math.pow((3f / screens).toDouble(), 0.45).toFloat()
                overlay.railLen = if (overlay.railAlpha < 0.02f) goal else overlay.railLen + (goal - overlay.railLen) * (1f - exp(-dt * 10f))
            }
            // R120: the page's mark
            val gp = page as? GeckoPage
            val key = markKey(page.url)
            if (key != pinKey) { pinKey = key; pinCss = -1f; if (gp?.isPrivate != true && key.isNotEmpty() && marks.contains(key)) findMark(false) }
            overlay.railPin = if (pinCss >= 0f && maxY > 0f && scale > 0f) (pinCss * scale / maxY).coerceIn(0f, 1f) else -1f
            val onPin = overlay.pinUnderBar()
            if (onPin && !wasOnPin && overlay.railAlpha > 0.5f && pinHintKey != key && railNote.isEmpty()) { pinHintKey = key; railSay("Hold to remove the mark", atPin = true, badge = true) }
            wasOnPin = onPin
            overlay.railOnPin = if (onPin) min(1f, overlay.railOnPin + dt / 0.15f) else max(0f, overlay.railOnPin - dt / 0.15f)
            overlay.railHot = if (jumpT >= 0f) min(1f, overlay.railHot + dt / 0.08f) else max(0f, overlay.railHot - dt / 0.35f)
            val chipOn = railNoteOn || (style == 1 && railChipText.isNotEmpty() && now - railChipAt < 1400L)   // S3 says it with the way-back chip instead: never two chips at once
            if (railNoteOn || railNote.isEmpty()) {       // while a note fades out it keeps its words and its place
                overlay.railChip = if (railNoteOn) railNote else railChipText
                overlay.railChipY = if (!railNoteOn) -1f else if (railNotePin && overlay.railPin >= 0f) overlay.pinY() else railNoteY
                overlay.railChipIcon = if (railNoteOn) railNoteIcon else 0; overlay.railChipBadge = railNoteOn && railNoteBadge
            }
            overlay.railChipAlpha = if (chipOn) min(1f, overlay.railChipAlpha + dt / 0.15f) else max(0f, overlay.railChipAlpha - dt / 0.25f)
            val markOn = style == 2 && railMarkY >= 0f && jumpT < 0f && maxY > 0f && !railNoteOn
            if (markOn) overlay.railMark = (railMarkY / maxY).coerceIn(0f, 1f)
            overlay.railMarkAlpha = if (markOn) min(1f, overlay.railMarkAlpha + dt / 0.2f) else max(0f, overlay.railMarkAlpha - dt / 0.2f)
            overlay.railTrail = if (style == 2 && jumpT >= 0f && maxY > 0f) (jumpFrom / maxY).coerceIn(0f, 1f) else if (jumpT >= 0f) -1f else overlay.railTrail
        }
        // the edge just reached glows, then fades: you see where the jump went
        overlay.edgeAlpha = if (overlay.edge == 0) 0f else if (jumpT >= 0f) 0f else (1f - (now - edgeAt) / 260f).coerceIn(0f, 1f)
        if (overlay.edgeAlpha <= 0f && jumpT < 0f) overlay.edge = 0
        overlay.invalidate()
        // ask the page to watch the lit link, so the frame follows it even when the page shifts under it
        if (lit != trackSent || gen != trackGen) { trackSent = lit; trackGen = gen; if (gen > 0) page.call("TRACK", "$lit,$gen", null) }
        Choreographer.getInstance().postFrameCallback(this)
    }

    /**
     * Decides what this push of the right stick scrolls: the page, the list or pop-up under the pointer, or, for a
     * sideways push that nothing else can use, the nearest row on screen that scrolls sideways.
     */
    private fun pick(now: Long, w: Float, h: Float, sideways: Boolean) {
        if (innerMoving) { innerMoving = false; staleAt = now; dirty = true; page.call("INNER_VEL", "0,0", null) }
        latchSideways = sideways
        val bit = Steering.pushBit(rx, ry, sideways)
        val there = ready(now, w, h)
        val onPurpose = aimed && there
        syncPos()
        val pageCan = (if (posY > 0.5f) 1 else 0) or (if (posY < page.maxScrollY() - 0.5f) 2 else 0) or
            (if (posX > 0.5f) 4 else 0) or (if (posX < page.maxScrollX() - 0.5f) 8 else 0)
        var choice = Steering.pickScroll(onPurpose, pageCan, if (there && innerScroll) innerCan else 0, bit)
        if (choice == ScrollOn.SIDE && scale <= 0f) choice = ScrollOn.PAGE
        latch = choice
        val id = ++pickId
        if (choice == ScrollOn.INNER) page.call("LATCH", "", null)
        else if (choice == ScrollOn.SIDE) {
            val atX = (if (there) px.coerceIn(0f, w) else w / 2f) / scale; val atY = (if (there) py.coerceIn(0f, h) else h / 2f) / scale
            page.call("FIND_SIDE", "$atX,$atY,${if (bit == 8) 1 else 0}") { r ->
                if (id == pickId && latch == ScrollOn.SIDE) latch = if (r == "1") ScrollOn.INNER else ScrollOn.PAGE
            }
        }
        pushStuck = onPurpose && fixedLayer && !innerScroll; stuckFor = 0f
    }

    /** Remembers the longest reading each stick has given, so a square stick's diagonals aren't taken for a harder push. */
    private fun learnSticks() {
        val l = hypot(lx, ly); val r = hypot(rx, ry)
        if (l > maxL + 0.02f || r > maxR + 0.02f) {
            maxL = max(maxL, l).coerceAtMost(1.42f); maxR = max(maxR, r).coerceAtMost(1.42f)
            getSharedPreferences("sticks", MODE_PRIVATE).edit().putFloat("maxL", maxL).putFloat("maxR", maxR).apply()
        }
    }

    /** The pointer may travel with the page, unless it sits on something that is stuck to the screen. */
    private fun rideOk() = !fixedLayer && !(focus in targets.indices && targets[focus].fixed)

    private fun syncPos() {
        if (abs(posX - page.scrollX) > 1.5f) posX = page.scrollX.toFloat()      // the page moved by itself: follow it
        if (abs(posY - page.scrollY) > 1.5f) posY = page.scrollY.toFloat()
    }

    /** Moves the page itself by a distance, never past its ends. True when it moved. */
    private fun pageScroll(dx: Float, dy: Float): Boolean {
        if (dx == 0f && dy == 0f) return false
        syncPos()
        val ox = posX; val oy = posY
        posX = Steering.clampScroll(posX, dx, page.maxScrollX().toFloat())
        posY = Steering.clampScroll(posY, dy, page.maxScrollY().toFloat())
        // R303: pushing on at the end: the page may have grown since it last said how long it is
        if ((dy > 0f && posY >= page.maxScrollY() - 0.5f) || (dx > 0f && posX >= page.maxScrollX() - 0.5f) || (dy < 0f && posY <= 0.5f) || (dx < 0f && posX <= 0.5f)) page.askSize()
        if (posX != ox || posY != oy) page.scrollToF(posX, posY)      // R263: the exact step, not rounded to whole pixels
        return posX != ox || posY != oy
    }

    /**
     * Scrolls what is under the pointer by a distance: a list or pop-up if the pointer is over one, else the page.
     * Used by hops and by pushing the pointer against an edge. (The right stick has its own, steadier rule.)
     */
    private fun scrollUnder(dx: Float, dy: Float) {
        if (dx == 0f && dy == 0f) return
        if (innerScroll && scale > 0f) {
            page.call("INNER_SCROLL", "${dx / scale},${dy / scale}", null)
            dirty = true
            return
        }
        pageScroll(dx, dy)
    }

    /** When the stick is let go next to a link, the pointer slides onto it. */
    private fun startSnap(w: Float, h: Float) {
        val reach = tune.magnetReach * dp
        if (reach <= 0f) return
        val n = Steering.catch(catchable, px, py, headX, headY, reach)      // the link ahead wins over one already passed
        if (n < 0 || n >= boxes.size || !onScreen(boxes[n], w, h)) return
        if (boxes[n].distanceTo(px, py) <= 0f) return
        val (tx, ty) = boxes[n].nearestInside(px, py, 8f * dp)
        snapFromX = px; snapFromY = py; snapToX = tx.coerceIn(0f, w); snapToY = ty.coerceIn(0f, h); snapT = 0f
    }

    private fun onScreen(b: Box, w: Float, h: Float) = b.r > 0f && b.l < w && b.b > 0f && b.t < h

    // ---------------------------------------------------------------- D-pad, and the stick in Hop

    private fun directions(now: Long, w: Float, h: Float) {
        val hat = pad.hat(when { hatX < -0.5f -> Dir.LEFT; hatX > 0.5f -> Dir.RIGHT; hatY < -0.5f -> Dir.UP; hatY > 0.5f -> Dir.DOWN; else -> null }, now)
        if (mode == Mode.HOP || overlay.tuneOpen) {
            val m = if (bounceL) 0f else hypot(lx, ly)
            if (m < 0.3f) stickDir = null
            else if (m > 0.5f || stickDir != null) {
                val ax = abs(lx); val ay = abs(ly)
                if (ax > ay * 1.2f) stickDir = if (lx < 0) Dir.LEFT else Dir.RIGHT
                else if (ay > ax * 1.2f) stickDir = if (ly < 0) Dir.UP else Dir.DOWN
            }
        } else stickDir = null
        val current = keyDir ?: hat ?: stickDir
        val tap = keyTap; keyTap = null
        if (tap != null && current == null && heldDir == null) fire(tap, w, h)      // pressed and let go within one frame: it still counts
        if (current != heldDir) {
            heldDir = current
            if (current != null) { fire(current, w, h); nextRepeatAt = now + 380; repeatGap = 150 }
        } else if (current != null && now >= nextRepeatAt) {
            fire(current, w, h)
            repeatGap = max(70L, (repeatGap * 0.92f).toLong()); nextRepeatAt = now + repeatGap
        }
        if (overlay.tuneOpen) return
        // finish a hop that scrolled first, once the new part of the page has been read
        val p = pendingDir
        if (p != null && hopScroll == 0f && lastQueryStart > pendingSince && !queryPending) { pendingDir = null; step(p, w, h, false) }
        if (p != null && now - pendingSince > 1500 && hopScroll == 0f) pendingDir = null
    }

    private fun fire(d: Dir, w: Float, h: Float) {
        if (overlay.tuneOpen) { tuneStep(d); return }
        val now = SystemClock.uptimeMillis()
        if (!ready(now, w, h)) { wake(now, w, h, dpad = true); return }      // hidden: the first press only brings it back
        use(now); aimed = true
        if (!pointerOn(w, h)) { px = homeX.coerceIn(0f, w); py = homeY.coerceIn(0f, h); placed() }
        step(d, w, h, true)
    }

    private fun step(d: Dir, w: Float, h: Float, mayScroll: Boolean) {
        // on a slider you have taken hold of (A), left and right change it; up and down let go and move on.
        // In Free the D-pad only nudges the pointer, so there a slider under the pointer takes left and right as before.
        val on = if (mode == Mode.FREE) Steering.under(boxes, px, py) else focus
        val held = mode == Mode.FREE || isGrabbed(on)
        if (d.dx != 0 && held && on in boxes.indices && targets[on].kind == SLIDER && onScreen(boxes[on], w, h)) { slide(on, d); return }
        if (d.dy != 0 && isGrabbed(on)) letGoSlider(false)

        if (mode == Mode.FREE) {          // in Free, the D-pad nudges the pointer for fine aiming
            px = (px + d.dx * 6f * dp).coerceIn(0f, w); py = (py + d.dy * 6f * dp).coerceIn(0f, h)
            homeX = px; homeY = py; placed()
            return
        }
        val visible = boxes.indices.filter { onScreen(boxes[it], w, h) && targets[it].kind != MEDIA }
        val list = visible.map { boxes[it] }
        val pieces = IntArray(visible.size) { targets[visible[it]].block }
        val cur = visible.indexOf(focus)
        val from = if (cur >= 0) list[cur] else Box(px - 1f, py - 1f, px + 1f, py + 1f)
        val hit = Steering.hop(list, from, d, cur, pieces, if (cur >= 0) pieces[cur] else -1, 140f * dp, 96f * dp)
        if (hit >= 0) {
            focus = visible[hit]
            val b = boxes[focus]
            px = b.cx.coerceIn(0f, w); py = b.cy.coerceIn(0f, h); snapT = -1f
            homeX = px; homeY = py; placed()
            tick()
            // keep the lit link away from the top and bottom edges
            if (b.t < h * 0.10f) hopScroll += b.t - h * 0.25f
            else if (b.b > h * 0.90f) hopScroll += b.b - h * 0.75f
        } else if (mayScroll && d.dy != 0) {
            hopScroll += d.dy * h * 0.45f
            pendingDir = d; pendingSince = Long.MAX_VALUE / 2
        }
    }

    private var sliderInFrame = false
    /** Moves a slider one step. The page's own arrow-key handling does the work, so it suits every kind of slider. */
    private fun slide(index: Int, d: Dir) {
        if (targets[index].part != 0) { if (SystemClock.uptimeMillis() - barShownAt > 2200L) showBar(index); videoDo(index, if (d == Dir.LEFT) -1 else 1); return }
        val raw = targets[index].box
        val code = if (d == Dir.LEFT) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT
        val send = {
            page.view.requestFocus()
            page.key(KeyEvent(KeyEvent.ACTION_DOWN, code)); page.key(KeyEvent(KeyEvent.ACTION_UP, code))
            dirty = true
        }
        if (scale <= 0f) return
        val b = boxes[index]
        // R163: a slider inside an embedded player (YouTube's time bar) is moved by the player itself, one step per press
        val inFrame = { page.call("FRAME_STEP", "${b.cx / scale},${b.cy / scale},${if (d == Dir.LEFT) -1 else 1}", null); dirty = true }
        val known = sliderBox
        if (known != null && Steering.rematch(listOf(raw), known, 2f * dp, 0f) == 0) { if (sliderInFrame) inFrame() else send(); return }
        page.call("FOCUS_SLIDER", "${b.cx / scale},${b.cy / scale}") { r -> if (r == "1") { sliderBox = raw; sliderInFrame = false; send() } else if (r == "2") { sliderBox = raw; sliderInFrame = true; inFrame() } }
    }

    /** The held slider is found again after every page re-read by where it is (within a quarter of its size), not by exact
     *  numbers: re-reads move boxes by a fraction of a pixel, and an exact match made the held hint flicker (R93). */
    private fun isGrabbed(i: Int): Boolean {
        val g = grabBox ?: return false
        if (i !in targets.indices || targets[i].kind != SLIDER || targets[i].part != grabPart) return false
        val b = targets[i].box; val tol = max(4f, min(g.w, g.h) * 0.25f)
        val same = abs(b.cx - g.cx) <= tol && abs(b.cy - g.cy) <= tol
        if (same) grabBox = b
        return same
    }
    private fun letGoSlider(say: Boolean) { grabBox = null; if (say) tick() }

    /** Lit on the bar along a video's bottom edge (its play button there, the time bar, sound, volume, full screen). */
    private fun onBar(i: Int) = i in targets.indices && i in boxes.indices && targets[i].part.let { p -> p >= 2 || (p == 1 && boxes[i].h < 120f * dp && video(i)?.let { v -> boxes[i].b > v.b - 60f * dp } == true) }

    private fun video(i: Int): Box? { val b = boxes[i]; return targets.indices.firstOrNull { targets[it].kind == MEDIA && boxes[it].let { v -> b.cx >= v.l && b.cx <= v.r && b.cy >= v.t && b.cy <= v.b } }?.let { boxes[it] } }

    /** Moving the mouse over the video brings its own buttons back. (A tap used to do this, but a tap switches them
     *  off again when they are already showing, so the bar blinked away on the first press.) */
    private fun showBar(i: Int) {
        if (i !in boxes.indices || video(i) == null) return
        barShownAt = SystemClock.uptimeMillis()
        val b = boxes[i]; hoverNudge = -hoverNudge
        page.hover(b.cx + hoverNudge, b.cy); page.hover(b.cx - hoverNudge, b.cy); lastHoverAt = barShownAt
    }

    private fun tapAt(x: Float, y: Float) {
        val t = SystemClock.uptimeMillis()
        for (a in intArrayOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val ev = MotionEvent.obtain(t, SystemClock.uptimeMillis(), a, x, y, 0); ev.source = InputDevice.SOURCE_TOUCHSCREEN; page.touch(ev); ev.recycle()
        }
    }

    /** Works a video's time bar or volume through the page, and says what happened. */
    private fun videoDo(index: Int, d: Int) {
        val part = targets[index].part
        page.call("VIDEO_DO", "$index,$part,$d") { r ->
            val a = r?.trim('"') ?: ""
            when {
                // R105: the video's own buttons show play, pause and sound; no extra label over them
                else -> {}
            }
            dirty = true
        }
        barShownAt = SystemClock.uptimeMillis()
    }

    // ---------------------------------------------------------------- reading the page

    private fun queryTargets(w: Float, h: Float) {
        queryPending = true; dirty = false
        val startedAt = SystemClock.uptimeMillis()
        val s = if (scale > 0f) scale else dp
        // which spot counts as "under the pointer" for scrolling: the pointer, or the lit link in Hop
        val f = if (mode == Mode.HOP && focus in boxes.indices) boxes[focus] else null
        val atX = ((f?.cx ?: px).coerceIn(1f, w - 1f)) / s; val atY = ((f?.cy ?: py).coerceIn(1f, h - 1f)) / s
        page.call("FIND", "$atX,$atY") { res ->
            queryPending = false; lastQueryAt = SystemClock.uptimeMillis(); lastQueryStart = startedAt
            apkLook()
            try {
                val o = JSONObject(res ?: "{}")
                val vw = o.optDouble("w", 0.0).toFloat()
                if (vw > 0f && page.view.width > 0 && (page as? GeckoPage)?.errorShown() != true) {
                    val k = page.view.width / vw                        // screen pixels per page unit
                    scale = k
                    page.learnSize(k, o)
                    innerScroll = o.optInt("inn", 0) == 1
                    innerCan = o.optInt("can", 0)
                    gen = o.optInt("g", 0)
                    if (startedAt >= staleAt && !innerMoving) stale = false
                    fixedLayer = o.optInt("lay", 0) == 1
                    val arr = o.getJSONArray("t")
                    val keep = if (focus in targets.indices) targets[focus].box else null
                    val keepKind = if (focus in targets.indices) targets[focus].kind else -1
                    val list = ArrayList<Target>(arr.length())
                    for (i in 0 until arr.length()) {
                        val a = arr.getJSONArray(i)
                        val b = Box(a.getDouble(0).toFloat() * k, a.getDouble(1).toFloat() * k, a.getDouble(2).toFloat() * k, a.getDouble(3).toFloat() * k)
                        list.add(Target(b, a.getInt(4) == 1, a.getInt(5), a.optInt(6, 0), a.optInt(7, 0)))
                    }
                    targets = list
                    val sx = page.drawX; val sy = page.drawY
                    boxes = targets.map { if (it.fixed) it.box else it.box.offset(-sx, -sy) }
                    catchable = emptyList()          // R127: the two lists change together; the next frame fills this one again
                    // stay on the same link when the page is read again
                    // (a video and its centre play button share a middle: a lit button never turns into the whole video)
                    focus = if (keep == null) -1 else Steering.rematch(targets.map { if (it.kind == MEDIA && keepKind != MEDIA) FAR else it.box }, keep, 2f * dp, 16f * dp)
                }
            } catch (_: Exception) { }
        }
    }

    companion object {
        /** R279: a setting to show again once the screen has been built again (Pure black). */
        private var reopenSettingsAt: String? = null
        /** R279, test only: https://thimble.test/black/1 or /0 shows Pure black (or not) without touching the saved setting. */
        private var blackPretend: Boolean? = null
        private const val TAG = "BrowserLab"
        private const val NOTE_FLICK = 0.6f      // R261: how fast a finger flick sends a note away, in dp per millisecond
        private const val PERM_NOTE_MS = 10_000L      // R261: a site's question waits a little longer than other notes
        private const val REQ_PERMS = 7260      // R260: Android's own permissions for what a site was allowed
        private const val ASSET_HOME = "file:///android_asset/home.html"
        private const val SECTION_HOLD = 1000L        // ms: hold X on a tab section in the menu to close all of it
        private const val CHAIN = 1000L               // ms: X still held, the next tab closes this long after the last
        private const val SNIP_HOLD_FROM = 250L       // ms: holding X in Snip starts to show as a hold from here
        private const val HOLD = 450L                 // ms: a press this long is a hold
        private const val TAB_RING_FROM = 140L        // R364: a quick press of X shows nothing; held past this, the close ring appears
        private const val TAB_HOLD = 640L             // R364: ms to close a tab card with hold X in the menu (the ring needs time to be seen filling)
        private const val POP_AFTER_CHOOSE_MS = 700L  // R313: a menu opening this soon after Choose is that press's answer
        private const val TICK_ONE_MS = 250L          // R313: buzzes closer than this are one moment, so only the first is felt
        private const val RESTAWAY_MS = 180_000L       // R304: away this long, the other tabs rest
        /** Test only (R305): a spread of everyday sites for the performance pass (news, shops, video, code, reference). */
        private val PERF_SITES = listOf("https://en.wikipedia.org/wiki/Vienna", "https://www.bbc.com/news", "https://www.theguardian.com/international",
            "https://www.youtube.com/", "https://www.reddit.com/r/SBCGaming/", "https://stackoverflow.com/questions", "https://www.amazon.de/", "https://www.apple.com/",
            "https://www.derstandard.at/", "https://www.nytimes.com/", "https://www.imdb.com/", "https://www.ign.com/", "https://www.theverge.com/",
            "https://www.ikea.com/at/de/", "https://en.wikipedia.org/wiki/Android_(operating_system)", "https://www.twitch.tv/", "https://www.spiegel.de/",
            "https://www.retrohandhelds.gg/", "https://www.speedtest.net/", "https://news.ycombinator.com/", "https://www.booking.com/", "https://www.zalando.at/",
            "https://www.orf.at/", "https://www.notebookcheck.net/", "https://en.wikipedia.org/wiki/Nintendo", "https://www.gsmarena.com/", "https://www.github.com/explore",
            "https://www.openstreetmap.org/", "https://www.instructables.com/", "https://www.allrecipes.com/")
        private val BG get() = Look.BASE          // Thimble's base, the start page's own colour: no jump when it appears
        private const val DEAD = 0.12f               // stick dead zone (R95: was 0.15, a light push now counts)
        private const val SLIDER = 2                 // the kind number the page reader gives to sliders
        private const val QUICK_BLUR = 6f           // R323: how soft the page is behind quick search, in dp
        private const val QUIET = 8                  // R323: a hidden thing of Thimble's own (the start page's thimble): a whisper of a frame
        private const val MEDIA = 5                  // a video or sound player
        /** R155: a tab card with its picture: the picture, then the name part (dp). 208 wide, so the picture shows the page's top. */
        private const val PIC_H = 100
        /** R218, the Y menu's frame (dp): one inset all round; the panel hangs SHELF_SINK below the screen so its bottom edge never shows. */
        private const val MENU_INSET = Design.Space.L
        /** R244: under this width the menu's address gets its own line. */
        private const val NARROW_MENU = 520f
        /** R244: a page's own question or list: wider than a hold-A menu, so a sentence reads in a few lines. */
        private const val SITE_POP_W = 360f; private const val SITE_POP_MAX = 520f
        /** R244: room for the longest value a turned line shows ("September"). */
        private const val TURN_W = 120f
        private const val SHELF_SINK = 6f
        /** Room all round the tab row for a carried card's lift and shadow, taken back with margins (R153). */
        private const val LIFT_ROOM = 6f
        private const val CARD_W = 208f
        /** The section chip's count: a 24 pill, at least 28 wide (the X ring's size when X is held on it). */
        private const val COUNT_H = 24f
        private const val COUNT_W = 28f
        /** How much of the page stays in sight above the menu when the tab grid is as tall as it gets (it was 31, from `165`). */
        private const val PAGE_PEEK = Design.Space.XXL
        /** R220, History and Downloads (and the picking bar everywhere). The pages' header row, as Settings'. */
        private const val PAGE_HEAD = SettingsPage.HEAD_H
        /** The picking bar's buttons sit this far inside it, so their pill ends run alongside the bar's. */
        private const val PICK_IN = Design.Space.XS
        /** A list sheet: 4 padding, corner 16; its rows corner 12 (16 − 4), 2 apart (a hairline of the sheet between two lit rows). */
        private const val SHEET_IN = Design.Space.XS
        private const val ROW_CORNER = Design.Corner.M
        private const val ROW_GAP = Design.Size.RING_S
        /** Words above a list (day names, counts, "Recently closed") start where the rows' contents start: the sheet's 4 + the row's 12. */
        private const val LIST_IN = SHEET_IN + Design.Space.M
        /** The tick box's slot while picking (a 20 box and 12 after it), a site icon's box (24 + 4 each side, so a folder's stack fits),
         *  a folder's round arrow button, the time column, the Downloads tile, History's left column. */
        private const val SLOT_W = Design.Size.ICON_S + Design.Space.M
        private const val ICON_BOX = Design.Size.ICON + 2 * Design.Space.XS
        private const val FOLD_BTN = 28f
        private const val TIME_W = Design.Size.ROW
        private const val DL_TILE = Design.Size.CONTROL
        private const val HIST_LEFT_W = 280f
        /** R224: notes. The tile (a button pill's height too), the card's corner, an app's own picture in the tile, the most room
         *  the words get (less in History, where the card keeps to the left column), how high the card floats, measuring slack. */
        private const val NOTE_TILE = 40f
        /** R289: the "+2" badge on a note's corner, and how long A is held on a careful note. */
        private const val NOTE_MORE_H = Design.Size.TILE - Design.Space.S
        private const val CAREFUL_MS = 600L
        private const val NOTE_MORE_HALF = NOTE_MORE_H / 2f
        /** the badge's rim in the page's ground, so it reads as sitting on the card's corner */
        private const val NOTE_MORE_EDGE = 2 * Design.Size.HAIRLINE
        private const val NOTE_CORNER = Design.Corner.XL
        private const val NOTE_PIC = Design.Space.XXL
        private const val NOTE_ROOM = 260f
        private const val NOTE_ROOM_HIST = 128f
        private const val NOTE_Z = 30f
        private const val TEXT_SLACK = 2f
        /** R224: the hold-A menus and the link menu. The frame's inset, how high it floats, its narrowest and widest, the link
         *  check's width (its widest for an all-clear line) and its dot. */
        private const val POP_IN = Design.Space.XS
        private const val POP_Z = 40f
        private const val POP_MIN_W = 240f
        /** R272: the welcome card and the quick start cards; the tour's bar along the bottom */
        private const val WELCOME_W = 560f
        private const val TOUR_W = 680f
        private const val TOUR_TICK = 900L
        private const val TOUR_END = 2600L
        private const val TOUR_GLOW = 700L           // R272: how long a new step's Pine edge takes to settle
        private const val TOUR_OWED = 260L           // R272: a step done out of sight ticks this long after the bar is back
        private const val QUICK_KEYS = 84f            // R272: the button column on the quick-start cards
        private const val HINT_PEEK = 2600L           // R279: how long the strip peeks over a playing video after a press
        private const val REST_HOLD_MAX = 6000L
        private const val REST_SETTLE = 120L          // R272: a short beat after the page is back at its spot, so it has painted there
        private const val REST_SETTLE_MAX = 1800L
        private const val POP_MAX_W = 320f
        private const val LINK_W = 340f
        private const val LINK_W_MAX = 400f
        private const val MEDIA_W = 300f
        private const val LINK_DOT = Design.Space.S
        /** R225: quick search (its width at most, and its height: a pill), the find bar's words at most, the part bar's second
         *  line at most (wider while picking), its rows of pills (36 pills 4 inside), how high the floating bars sit. */
        private const val QUICK_W = 720f
        private const val KB_ROOM_MIN = 96f      // R279: a keyboard that says it covers less than this takes no room (Split, floating)
        // R230: suggestions wait this long after the last letter and give up on the engine after this
        private const val SUG_WAIT = 120L
        private const val SUG_TIMEOUT = 1500
        private const val SUG_TITLE_SHARE = 0.5f
        private const val SUG_SUB_SHARE = 0.2f
        private const val QUICK_H = 64f
        private const val QUICK_Z = 16f
        private const val FIND_WORDS_W = 300f
        private const val PART_SUB_W = 140f
        private const val PART_SUB_W_WIDE = 360f
        private const val PART_ROW = Design.Size.TILE + 2 * Design.Space.XS
        private const val FLOAT_Z = 12f
        /** R226: how high the button sheet floats, a picked-up tab card, the menu's tab row's glide lead, the big + in the grid,
         *  and how far A may drift before a long press becomes a drag (behaviour, not a size you see). */
        private const val SHEET_Z = 48f
        private const val LIFT_Z = 6f
        private const val STRIP_LEAD = 40f
        private const val PLUS_BIG = 28f
        private const val DRAG_SLOP = 10f
        /** R218: what the menu takes on screen besides the tab grid (whose height includes its lift room): the page kept in sight,
         *  the inset, the address row, the gap, the chips row, the gap down to the cards (8, less the lift room above them),
         *  the lift room under them taken back, the inset. 32 + 16 + 48 + 12 + 40 + 2 - 6 + 16 = 160 (was 165). */
        private const val MENU_FIXED = PAGE_PEEK + MENU_INSET + Design.Size.CONTROL + Design.Space.M + 40f + (Design.Space.S - LIFT_ROOM) - LIFT_ROOM + MENU_INSET
        private const val NAME_H = 56
        private const val PICTURE = 6                // a link that is a picture (R153)
        private val FAR = Box(-1e7f, -1e7f, -1e7f + 1f, -1e7f + 1f)
        private const val TILE_NUDGE = 2f           // dp: set from pixel measurements on the Odin so a tile's icon and name sit visually centred

        private val OURS = setOf(
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_Y,
            KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.KEYCODE_BUTTON_R2,
            KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_BUTTON_THUMBL, KeyEvent.KEYCODE_BUTTON_THUMBR,
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_BACK
        )

    }
}

/** R186: a small outlined box in a line of text (the Snip and Fix bars: less of the page, more of the page). */
class BoxSpan(private val frac: Float, private val color: Int, private val dp: Float) : android.text.style.ReplacementSpan() {
    override fun getSize(p: android.graphics.Paint, text: CharSequence?, start: Int, end: Int, fm: android.graphics.Paint.FontMetricsInt?) = (Design.Size.ICON_S * dp).toInt()
    override fun draw(c: android.graphics.Canvas, text: CharSequence?, start: Int, end: Int, x: Float, top: Int, y: Int, bottom: Int, p: android.graphics.Paint) {
        // R226: a 16 box at most (was 18), a 2 line, corner 4, shrunk as one piece for the smaller box
        val side = Design.Size.ICON_XS * dp * frac; val cx = x + Design.Size.ICON_S * dp / 2f; val cy = (top + bottom) / 2f
        val st = p.style; val col = p.color; val sw = p.strokeWidth
        p.style = android.graphics.Paint.Style.STROKE; p.strokeWidth = Design.Size.RING_S * dp; p.color = color
        c.drawRoundRect(cx - side / 2, cy - side / 2, cx + side / 2, cy + side / 2, Design.Corner.ICON * dp * frac, Design.Corner.ICON * dp * frac, p)
        p.style = st; p.color = col; p.strokeWidth = sw
    }
}
