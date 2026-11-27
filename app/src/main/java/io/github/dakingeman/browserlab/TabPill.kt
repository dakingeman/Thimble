package io.github.dakingeman.browserlab

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.TextPaint
import android.text.TextUtils
import android.util.Base64
import android.view.View
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread
import kotlin.math.max
import kotlin.math.min

/**
 * Site icons for tabs (R105). The page's own best icon (a big touch icon when the site has one), else the site's
 * apple-touch-icon or favicon. Fetched once per site per run, off the main thread; a site without one gets a letter tile.
 */
object SiteIcons {
    private val mem = HashMap<String, Bitmap?>()
    private val pending = HashSet<String>()
    /** R212: sites whose kept icon only reads with help; once per run Thimble looks for a version that reads as it is. */
    private val needsCare = HashSet<String>()
    private val retried = HashSet<String>()
    private val main = Handler(Looper.getMainLooper())
    var changed: (() -> Unit)? = null
    /** Icons are kept on the device (R105b), so a site you have seen before shows its icon at once, even after a restart. */
    var dir: java.io.File? = null

    private fun file(host: String) = dir?.let { java.io.File(it, host.replace(Regex("[^a-z0-9.-]"), "_") + ".png") }

    fun get(host: String): Bitmap? {
        if (mem.containsKey(host)) return mem[host]
        val f = file(host)
        // R211: kept on the device as the site sent it; shown through IconCare, so it always reads on a dark card
        val b = if (f != null && f.exists()) BitmapFactory.decodeFile(f.path)?.let { raw -> IconCare.readable(raw).also { if (it !== raw) needsCare.add(host) } } else null
        if (b != null) mem[host] = b
        return b
    }

    /** R211: a site's icon as a small PNG for Thimble's own pages (the start page's cards). Reads the kept file, so any thread may call it. */
    fun png(host: String, size: Int = 64): ByteArray? = try {
        val f = file(host)
        val raw = if (f != null && f.exists()) BitmapFactory.decodeFile(f.path) else null
        raw?.let { IconCare.readable(it) }?.let { if (it.width > size) Bitmap.createScaledBitmap(it, size, size, true) else it }
            ?.let { b -> java.io.ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray() }
    } catch (_: Exception) { null }

    /** Fetch the site's icon if we don't have a good one. Called as soon as a page starts, so it is usually there before you switch. */
    /** Checks that draw the pill on their own (no network): every site gets its letter tile. */
    var quiet = false
    fun want(host: String, hint: String? = null) {
        if (quiet || host.isEmpty() || host == "127.0.0.1" || pending.contains(host)) return
        val have = get(host)
        val again = host in needsCare && retried.add(host)
        if (!again && have != null && (have.width >= 96 || hint == null)) return      // sharp enough already
        if (!again && mem.containsKey(host) && have == null && hint == null) return     // tried, none found
        pending.add(host)
        thread(name = "icon-$host") {
            val tries = listOfNotNull(hint, "https://$host/apple-touch-icon.png", "https://$host/favicon.ico")
            var best: Bitmap? = null
            // R212: of the versions a site offers, keep one that reads on a dark card as it is, then the sharper one (IconCare.score)
            fun good(b: Bitmap?) = b != null && IconCare.score(b) >= 1096
            for (u in tries) { val b = load(u) ?: continue; if (best == null || IconCare.score(b) > IconCare.score(best)) best = b; if (good(best)) break }
            // R127: no icon in the usual places: read the site's front page for its own icon links (Brave Search keeps them elsewhere)
            // then the main site's icon for a subdomain (search.brave.com → brave.com): the same brand
            val parent = host.split('.').let { if (it.size > 2) it.drop(1).joinToString(".") else null }
            if (best == null && parent != null) for (u in listOf("https://$parent/apple-touch-icon.png", "https://$parent/favicon.ico")) { val b = load(u) ?: continue; if (best == null || IconCare.score(b) > IconCare.score(best)) best = b }
            if (!good(best)) for (u in linked(host)) { val b = load(u) ?: continue; if (best == null || IconCare.score(b) > IconCare.score(best)) best = b; if (good(best)) break }
            val f = file(host)
            // never swap a kept icon for a worse one
            val kept = try { if (f != null && f.exists()) BitmapFactory.decodeFile(f.path) else null } catch (_: Exception) { null }
            if (best != null && kept != null && IconCare.score(best) <= IconCare.score(kept)) best = null
            if (best != null && f != null) try { f.parentFile?.mkdirs(); f.outputStream().use { best.compress(Bitmap.CompressFormat.PNG, 100, it) } } catch (_: Exception) { }
            main.post {
                pending.remove(host)
                if (best != null) { val shown = IconCare.readable(best); mem[host] = shown; if (shown === best) needsCare.remove(host) else needsCare.add(host) }
                else if (!mem.containsKey(host)) mem[host] = null
                changed?.invoke()
            }
        }
    }

    /** The icon addresses a site's front page names (no SVG: it can't be drawn as a picture here), plus the ones in its app manifest. */
    private fun linked(host: String): List<String> = try {
        val base = "https://$host/"; val html = text(base, 300_000)
        val out = ArrayList(iconLinks(html, base))
        // R212: the site's app manifest lists its home-screen icons, often the best drawn version
        manifestLink(html, base)?.let { m -> out += manifestIcons(text(m, 100_000), m) }
        out
    } catch (_: Exception) { emptyList() }

    private fun text(u: String, most: Int): String = (URL(u).openConnection() as HttpURLConnection).run {
        connectTimeout = 2500; readTimeout = 2500; instanceFollowRedirects = true
        setRequestProperty("User-Agent", "Mozilla/5.0 (Android) Thimble")
        if (responseCode != 200) "" else inputStream.bufferedReader().use { r -> val buf = CharArray(most); var n = 0; while (n < buf.size) { val k = r.read(buf, n, buf.size - n); if (k < 0) break; n += k }; String(buf, 0, n) }
    }

    /** R212: a site's icon links, best first: the one it marks for dark mode, then its home-screen icon, then the rest. */
    fun iconLinks(html: String, base: String): List<String> =
        Regex("<link[^>]+>", RegexOption.IGNORE_CASE).findAll(html).map { it.value }
            .filter { Regex("rel=[\"'][^\"']*icon", RegexOption.IGNORE_CASE).containsMatchIn(it) && !it.contains(".svg", true) }
            .sortedBy { if (Regex("prefers-color-scheme:\\s*dark", RegexOption.IGNORE_CASE).containsMatchIn(it)) 0 else if (it.contains("apple-touch", true)) 1 else 2 }
            .mapNotNull { Regex("href=[\"']([^\"']+)", RegexOption.IGNORE_CASE).find(it)?.groupValues?.get(1) }
            .mapNotNull { try { URL(URL(base), it.replace("&amp;", "&")).toString() } catch (_: Exception) { null } }.take(5).toList()

    fun manifestLink(html: String, base: String): String? =
        Regex("<link[^>]+rel=[\"']manifest[\"'][^>]*>", RegexOption.IGNORE_CASE).find(html)?.value
            ?.let { Regex("href=[\"']([^\"']+)", RegexOption.IGNORE_CASE).find(it)?.groupValues?.get(1) }
            ?.let { try { URL(URL(base), it.replace("&amp;", "&")).toString() } catch (_: Exception) { null } }

    /** The two biggest PNG icons a manifest names. */
    fun manifestIcons(json: String, manifestUrl: String): List<String> = try {
        val a = org.json.JSONObject(json).optJSONArray("icons") ?: org.json.JSONArray()
        (0 until a.length()).mapNotNull { a.optJSONObject(it) }
            .filter { !it.optString("src").contains(".svg", true) }
            .sortedByDescending { it.optString("sizes").substringBefore('x').toIntOrNull() ?: 0 }
            .mapNotNull { try { URL(URL(manifestUrl), it.optString("src")).toString() } catch (_: Exception) { null } }.take(2)
    } catch (_: Exception) { emptyList() }

    private fun load(u: String): Bitmap? = try {
        val bytes = if (u.startsWith("data:")) Base64.decode(u.substringAfter("base64,", ""), Base64.DEFAULT)
        else (URL(u).openConnection() as HttpURLConnection).run {
            connectTimeout = 2500; readTimeout = 2500; instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Mozilla/5.0 (Android) Thimble")
            if (responseCode != 200) null else inputStream.use { it.readBytes().takeIf { b -> b.size < 600_000 } }
        }
        bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }?.takeIf { it.width >= 16 && it.height >= 16 }
    } catch (_: Exception) { null }
}

/**
 * The tab pill (R20 design, built R105): one site icon per tab, the current one bigger with a Pine ring, then its
 * title and "2 of 4". Comes in quickly, stays long enough to read, then goes. Also carries short one-line messages.
 *
 * R192 (Emre: with many tabs "when I go to the left or to the right and it starts scrolling it's a little bit disorientating";
 * the count "is not enough"): with more tabs than fit, one rule instead of two. The tab you are on is always in the middle,
 * its neighbours are to its left and right (what LB and RB go to), and the row slides under it, so the direction is seen.
 * The icons at the sides get smaller and fade, so it is plain the row goes on. Under the row sits one dot per tab, the one
 * you are on in Pine: where you are in the whole row, at a glance.
 */
class TabPill(context: Context) : View(context) {
    companion object {
        /** R226: the pill is drawn 2 inside its view (room for the lifted tab's glow); everything inside is measured from there. */
        const val ROOM = Design.Size.RING_S
        /** 16 to the first icon, 24 to the words of a message, the longest title it makes room for, its two heights. */
        const val IN = Design.Space.L + ROOM; const val TEXT_IN = Design.Space.XL + ROOM
        const val TITLE_MAX = 320f; const val H = 52f; const val H_LONG = 64f
    }
    class Tab(val host: String, val title: String)

    private val dp = resources.displayMetrics.density
    private val sp = resources.displayMetrics.scaledDensity
    private var tabs = listOf<Tab>()
    private var cur = 0
    private var text = ""
    private val inline by lazy { Badges(dp) }                     // a one-line message instead of tabs
    private var emph = FloatArray(0)          // how "current" each icon looks, 0..1, eased
    private var shownAt = 0L
    private var holdMs = 1400L
    private var alpha0 = 0f

    private val panel = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val tile = Paint(Paint.ANTI_ALIAS_FLAG)
    private val img = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val titleP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL) }
    private val countP = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val letterP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER }
    private val r = RectF()

    init { visibility = INVISIBLE }

    // R105c: a closed tab's icon shrinks away and the others close the gap; a new tab's icon grows in. 150 ms each.
    private var gone: Tab? = null; private var goneAt = 0; private var openedAt = -1; private var changeStart = 0L
    private val CHANGE_MS = 150f
    var calm = false                          // Android's "Remove animations": icons and sizes change at once
    /** R134: the tabs on show are private ones: the ring and the count in Dusk, "Private" before the count, the ghost for the start page. */
    var dusk = false
    /** R137: which part of your tabs the one on screen belongs to, always said before the count ("Tabs · 2 of 5").
     *  A tab group will put its own name here later, with its colour as a small dot. */
    var section = "Tabs"
    private val pre get() = if (dusk) "Private  ·  " else "$section  ·  "
    private fun change(now: Long) = if (calm) 1f else ((now - changeStart) / CHANGE_MS).coerceIn(0f, 1f)

    fun showTabs(list: List<Tab>, current: Int, closed: Tab? = null, closedAt: Int = -1, opened: Int = -1, hint: Boolean = false, flick: Boolean = false) {
        val now = SystemClock.uptimeMillis()
        this.hint = hint && !flick; this.flick = flick; roomHint = roomHint && isShowing(); if (current != cur) dropAt = 0L
        gone = closed; goneAt = closedAt; openedAt = opened
        if (closed != null || opened >= 0) changeStart = now
        if (closed != null || opened >= 0) { emph = FloatArray(list.size) { if (it == current) 1f else 0f } }
        val moved = list.size == tabs.size && text.isEmpty() && current != cur && isShowing()
        tabs = list; cur = current.coerceIn(0, max(0, list.size - 1)); text = ""
        slideTo(moved && closed == null && opened < 0, now)
        if (!moved || emph.size != list.size) emph = FloatArray(list.size) { if (it == cur) 1f else 0f }
        list.forEach { SiteIcons.want(it.host) }
        holdMs = 1400L; start()
    }

    /** R111: names and icons that arrive while the pill is up show at once, in place: its size and its timing don't change. */
    fun refresh(list: List<Tab>, current: Int) {
        if (!isShowing() || text.isNotEmpty() || list.size != tabs.size) return
        if (list.indices.all { list[it].host == tabs[it].host && list[it].title == tabs[it].title }) return
        tabs = list; cur = current.coerceIn(0, max(0, list.size - 1)); list.forEach { SiteIcons.want(it.host) }; invalidate()
    }

    /**
     * R151: Select held, a tab being carried with LB/RB. The pill stays up while Select is held; the carried tab's icon
     * sits on a Pine tile (the same "picked up" Pine as a carried card in the menu) and slides into its new place while
     * its neighbour slides the other way; the right-hand words say "{SELECT} Moving · 2 of 6".
     */
    var carrying = false; private set
    private var swapA = -1; private var swapB = -1; private var swapStart = 0L
    private var liftAt = 0L                    // when the tab was picked up: its Pine tile grows out from the icon in 120 ms
    private var roomHint = false               // the pill keeps room for "Hold Select to move" after a pick-up, so it never changes size
    fun carry(list: List<Tab>, current: Int, from: Int) {
        tabs = list; cur = current.coerceIn(0, max(0, list.size - 1)); text = ""; gone = null; openedAt = -1; hint = false
        emph = FloatArray(list.size) { if (it == cur) 1f else 0f }
        swapA = cur; swapB = from; swapStart = SystemClock.uptimeMillis(); stopAt = 0L
        if (!carrying) liftAt = swapStart
        slideTo(isShowing() && text.isEmpty(), swapStart); carrying = true; flick = false
        list.forEach { SiteIcons.want(it.host) }
        holdMs = 900L; start()
    }
    /**
     * R195 (Emre: "It kinda feels weird to hold select and not knowing whats going to happen until I press the bumpers…
     * feels like there is nothing happening at first"): the moment Select goes down the pill is there with the tab you're
     * on picked up (the same Pine tile as while it moves) and the words name the buttons that move it: "{LB} {RB} Move tab".
     * The same picture and the same words from picking up to putting down; nothing changes when the first bumper is pressed.
     */
    fun lift(list: List<Tab>, current: Int) {
        val now = SystemClock.uptimeMillis()
        val same = isShowing() && text.isEmpty() && list.size == tabs.size
        tabs = list; cur = current.coerceIn(0, max(0, list.size - 1)); text = ""; gone = null; openedAt = -1; hint = false; flick = false; roomHint = true
        emph = FloatArray(list.size) { if (it == cur) 1f else 0f }
        swapB = -1; slideTo(same, now); stopAt = 0L
        if (!carrying) liftAt = now
        carrying = true
        list.forEach { SiteIcons.want(it.host) }
        holdMs = 900L; start()
    }
    /**
     * Select let go. Moved: the pill says where the tab ended up for a moment more, then goes. Not moved: the tab is put
     * down where it was and the pill goes at once; after a short tap it stays a moment and says "Hold Select to move",
     * so a tap on Select is answered too.
     */
    fun carryEnd(moved: Boolean = true, tap: Boolean = false) {
        if (!carrying) return; carrying = false; dropAt = SystemClock.uptimeMillis()
        shownAt = dropAt - 120L
        if (moved) holdMs = 900L else if (tap && text.isEmpty()) { hint = true; holdMs = 1400L } else holdMs = 0L
        invalidate()
    }
    /** R193: while switching tabs, say how a tab is moved (set by the app until it has been done once). */
    var hint = false; private set
    private fun hintWords(n: Int) = "Hold {SELECT} to move  ·  $n of ${tabs.size}"
    /** R194: a bumper is held and the pill runs along the row by itself; the page waits until the bumper is let go. */
    private var flick = false
    private fun flickWords(n: Int) = "Let go to open  ·  $n of ${tabs.size}"
    private fun liftWords(n: Int) = "{LB} {RB}  Move tab  ·  $n of ${tabs.size}"
    /** R195: the picked-up tab is at the end of the row and can't go further: said in the pill's own words for a moment
     *  ("Already last · 16 of 16") while the tab gives a small 4 dp bump against that end. The row stays in view. */
    private var stopFirst = false; private var stopAt = 0L
    fun carryStop(first: Boolean) { if (!carrying) return; stopFirst = first; stopAt = SystemClock.uptimeMillis(); invalidate() }
    private fun stopWords(first: Boolean, n: Int) = (if (first) "Already first" else "Already last") + "  ·  $n of ${tabs.size}"
    private fun stopped(now: Long) = carrying && stopAt != 0L && now - stopAt < 1300L
    private fun bump(now: Long) = if (calm || !carrying || stopAt == 0L || now - stopAt >= 160L) 0f else (if (stopFirst) -4f else 4f) * dp * kotlin.math.sin(Math.PI * (now - stopAt) / 160.0).toFloat()
    private fun countWords() = if (carrying && stopped(SystemClock.uptimeMillis())) stopWords(stopFirst, cur + 1) else if (carrying) liftWords(cur + 1) else if (flick) flickWords(cur + 1) else if (hint) hintWords(cur + 1) else "$pre${cur + 1} of ${tabs.size}"
    /** R152: the right-hand words always get the room of the widest they can be (switching, moving, holding X), so the pill
     *  is the same size whichever you do: no jump when Select is let go and LB/RB just switch tabs again. */
    private fun countRoom() = maxOf(countP.measureText("$pre${tabs.size} of ${tabs.size}"), inline.richWidth(liftWords(tabs.size), countP), countP.measureText(stopWords(true, tabs.size)), if (hint || roomHint) inline.richWidth(hintWords(tabs.size), countP) else 0f, countP.measureText(flickWords(tabs.size)), countP.measureText(chainWords))

    /** A longer message stays longer: enough to read it twice, never more than 3.4 s. */
    // R124: while X stays held, the ring around the tab you are on fills up; when it is full, that tab closes too
    private var chainFrom = 0L; private var chainTo = 0L
    private val chainPath = android.graphics.Path(); private val chainSeg = android.graphics.Path(); private val chainPm = android.graphics.PathMeasure()
    fun chain(from: Long, to: Long) { chainFrom = from; chainTo = to; if (to > 0L && text.isEmpty() && tabs.isNotEmpty()) start() else invalidate() }
    private val chainWords = "Hold to close"
    private val subP = TextPaint(Paint.ANTI_ALIAS_FLAG)

    private var textAt = 0L
    fun showText(t: String) { text = t; textAt = SystemClock.uptimeMillis(); holdMs = (1300L + max(0, t.length - 22) * 45L).coerceAtMost(3400L); start() }

    fun isShowing() = visibility == VISIBLE && alpha0 > 0.01f
    fun hideNow() { visibility = INVISIBLE; alpha0 = 0f }
    /** R323-P1 (Emre: it "covers the search box and i have to sort of wait for it to go away"): the moment you reach for anything
     *  else (a button that isn't a bumper, a stick), the pill fades out in 140 ms from wherever it is. Holding X or Select keeps it. */
    private var leaveAt = 0L; private var leaveFrom = 1f
    fun leave() {
        val now = SystemClock.uptimeMillis()
        if (!isShowing() || leaveAt != 0L || carrying || chainTo > now) return
        leaveAt = now; leaveFrom = alpha0; invalidate()
    }

    /** Already on screen: it stays fully there and only its contents change (R105b: "that element doesn't fade away and fade back in"). */
    private fun start() {
        val now = SystemClock.uptimeMillis()
        shownAt = if (isShowing() && leaveAt == 0L) now - 120L else now
        leaveAt = 0L
        visibility = VISIBLE; requestLayout(); invalidate()
    }

    // R192: the long row. [scr] is which tab sits in the middle slot; it slides in 160 ms (the same time and curve as the
    // carried icon trading places, so a carried tab stays put while the row moves under it).
    // R194 (Emre: "too much dead space at the very start and end"): the row never slides past its own ends, so the pill is
    // always full: near an end the ring walks to the edge instead. [pos] is where you are in the whole row, for the dots.
    private var scrFrom = 0f; private var scrTo = 0f; private var posFrom = 0f; private var posTo = 0f; private var scrStart = 0L
    private val SLIDE_MS = 160f
    private fun mid(c: Int) = if (tabs.size > window) c.coerceIn(window / 2, tabs.size - 1 - window / 2).toFloat() else c.toFloat()
    private fun slideTo(glide: Boolean, now: Long) {
        val s = mid(cur); val p = cur.toFloat()
        if (glide && !calm) { scrFrom = scrNow(now); posFrom = posNow(now); scrTo = s; posTo = p; scrStart = now } else { scrFrom = s; scrTo = s; posFrom = p; posTo = p; scrStart = 0L }
    }
    private fun slideT(now: Long) = if (scrStart == 0L) 1f else ease(((now - scrStart) / SLIDE_MS).coerceIn(0f, 1f))
    private fun scrNow(now: Long) = scrFrom + (scrTo - scrFrom) * slideT(now)
    private fun posNow(now: Long) = posFrom + (posTo - posFrom) * slideT(now)
    private val long get() = tabs.size > window && text.isEmpty()

    // geometry
    // R194 (Emre: "use the UI/UX rules… to calculate the optimal padding and placement"): everything on the 4 and 8 dp grid.
    // Down the long pill: 8 edge · 36 the ring's box · 8 · 4 dots · 8 edge = 64. Across: 16 edge · 7 slots of 36 · 16 · the name ·
    // 24 at least · the count · 24 edge. An icon is 24 (28 when it is the one you're on, its ring 4 outside it: the 36 box);
    // dots are 4 with 4 between them, the one you're on a 12 by 4 dash.
    // R195 (Emre: "the first and last tab in the pill seem to get cut off a bit with their highlights"): the ring's 2 dp line
    // used to sit ON the edge of the 36 box, so 1 dp of it lay outside the slot, and the row is cut at the slots' edge. Now
    // the whole line is INSIDE the box (its middle 3 dp out from the icon, corner 10), the picked-up tile is the box itself,
    // and the cut is 4 dp wider than the row on both sides. TabPillRenderTest measures the ring on every tab.
    // R215, on the rulebook: the icon's corner is 8, so the ring (3 out) is 11 and the picked-up tile (4 out) is 12: each the one inside it plus the gap
    private val iconRad get() = Design.Corner.S * dp
    private val ringOut get() = Look.RING * dp
    private val ringRad get() = iconRad + ringOut
    private val tileRad get() = Design.Corner.M * dp
    // R195: picked up, the tab you're on stands 4 dp above the row on its Pine tile (up in 120 ms, down again in 120 ms when
    // it is put down): it looks lifted out of the row before any button says so. 4 dp still leaves 4 dp to the pill's edge.
    private var dropAt = 0L
    private fun liftT(now: Long) = if (carrying) (if (calm) 1f else ease(((now - liftAt) / 120f).coerceIn(0f, 1f)))
        else if (calm || dropAt == 0L) 0f else 1f - ease(((now - dropAt) / 120f).coerceIn(0f, 1f))
    private val h get() = (if (long) H_LONG else H) * dp
    private val slot get() = Design.Size.TILE * dp
    private val window get() = 7

    private fun ease(t: Float) = 1f - (1f - t) * (1f - t)

    private fun firstShown(): Int { val n = tabs.size; if (n <= window) return 0; return (cur - window / 2).coerceIn(0, n - window) }

    private fun contentWidth(): Float {
        titleP.textSize = Design.Type.TITLE * sp; countP.textSize = Design.Type.BODY * sp
        if (text.isNotEmpty()) { subP.textSize = Design.Type.TITLE * sp; val parts = text.split(" · ", limit = 2)
            return TEXT_IN * dp + inline.richWidth(parts[0], titleP) + (if (parts.size > 1) Design.Space.M * dp + inline.richWidth(parts[1], subP) else 0f) + TEXT_IN * dp }      // 24 inside the pill (it is drawn 2 dp inside its view)
        // the same width for every tab while switching, so the pill never jumps: room for the longest title (up to 320 dp)
        val p = ease(change(SystemClock.uptimeMillis()))
        val n = if (tabs.size > window) window.toFloat() else min(tabs.size, window) + (if (gone != null) 1f - p else 0f) - (if (openedAt >= 0) 1f - p else 0f)
        val tw = min((tabs + listOfNotNull(gone)).maxOfOrNull { titleP.measureText(it.title) } ?: 0f, TITLE_MAX * dp)
        return IN * dp + n * slot + Design.Space.L * dp + tw + Design.Space.XL * dp + countRoom() + TEXT_IN * dp
    }

    override fun onMeasure(w: Int, hs: Int) {
        val avail = MeasureSpec.getSize(w).toFloat()
        // R195: never edge to edge: at its widest the pill keeps 16 dp to each side of the screen (it is drawn 2 dp inside its view)
        setMeasuredDimension(min(contentWidth() + 2 * ROOM * dp, avail - 2 * (Design.Space.L - ROOM) * dp).toInt(), (h + 2 * ROOM * dp).toInt())
    }

    override fun onDraw(c: Canvas) {
        val now = SystemClock.uptimeMillis()
        // R195: a short message while a tab is picked up ("This tab is already last") gives the row back once it has been read
        // (changed after this frame, with the pill's new size: drawing the row in the message's small pill showed as one broken frame)
        if (carrying && text.isNotEmpty() && now - textAt > 1300L) { textAt = now; post { if (carrying && text.isNotEmpty()) { text = ""; requestLayout(); invalidate() } } }
        val chaining = chainTo > now && text.isEmpty()
        if ((chaining || carrying) && now - shownAt > 120L) shownAt = now - 121L          // it stays up for as long as X (or Select, carrying) is held
        val t = now - shownAt
        // in 120 ms, hold, out in 220 ms
        alpha0 = when { t < 120 -> t / 120f; t < 120 + holdMs -> 1f; t < 340 + holdMs -> 1f - (t - 120 - holdMs) / 220f; else -> 0f }.coerceIn(0f, 1f)
        if (leaveAt != 0L) { val k = ((now - leaveAt) / 140f).coerceIn(0f, 1f); alpha0 = min(alpha0, leaveFrom * (1f - k * k * (3f - 2f * k))); if (k >= 1f) { alpha0 = 0f; leaveAt = 0L } }
        if (alpha0 <= 0f) { visibility = INVISIBLE; return }
        val a = (alpha0 * 255).toInt()
        val wv = width.toFloat(); val top = ROOM * dp
        r.set(ROOM * dp, top, wv - ROOM * dp, top + h)
        panel.color = Look.PANEL; panel.alpha = a; c.drawRoundRect(r, h / 2f, h / 2f, panel)
        edge.color = Design.Veil.RIM; edge.strokeWidth = Design.Size.EDGE * dp; edge.alpha = (0x38 * alpha0).toInt(); c.drawRoundRect(r, h / 2f, h / 2f, edge)
        val cy = top + h / 2f
        titleP.textSize = Design.Type.TITLE * sp; countP.textSize = Design.Type.BODY * sp
        if (text.isNotEmpty()) {
            // R124: the first part says what happened, the part after " · " (quieter) says what to do
            val parts = text.split(" · ", limit = 2)
            titleP.color = Look.TEXT; titleP.alpha = a
            val base = cy - (titleP.ascent() + titleP.descent()) / 2f
            val end = inline.drawRich(c, parts[0], TEXT_IN * dp, base, titleP)      // R138: buttons named in a note show as their badges
            if (parts.size > 1) { subP.textSize = Design.Type.TITLE * sp; subP.color = Look.MUTED; subP.alpha = a; inline.drawRich(c, parts[1], end + Design.Space.M * dp, base, subP) }
        } else {
            var moving = false
            for (i in emph.indices) { val goal = if (i == cur) 1f else 0f; val e = if (calm) goal else emph[i] + (goal - emph[i]) * 0.5f; if (kotlin.math.abs(e - goal) > 0.01f) moving = true; emph[i] = if (kotlin.math.abs(e - goal) < 0.01f) goal else e }
            val p = ease(change(now)); val changing = p < 1f && (gone != null || openedAt >= 0) && !long
            if (changing) requestLayout()
            val f0 = firstShown(); val n = if (long) -1 else min(tabs.size, window)
            var x = IN * dp      // 16 inside the pill (it is drawn 2 dp inside its view)
            if (long) {
                // the icons and the dots under them are one group, centred in the pill like the words beside it
                val x0 = x; val stripW = window * slot; val icy = top + H * dp / 2f; val mx = x0 + stripW / 2f
                val scr = scrNow(now); val pos = posNow(now); if (slideT(now) < 1f) moving = true
                val sw = if (calm) 1f else ease(((now - swapStart) / SLIDE_MS).coerceIn(0f, 1f)); if (sw < 1f) moving = true
                // how much of the row is out of sight on each side (0 none, 1 a tab or more): only then do that side's icons fade
                val moreL = (scr - window / 2).coerceIn(0f, 1f); val moreR = (tabs.size - 1 - window / 2 - scr).coerceIn(0f, 1f)
                c.save(); c.clipRect(x0 - Design.Space.XS * dp, top, x0 + stripW + Design.Space.XS * dp, top + h)
                // the carried tab is drawn last, so the one it passes always goes under it, whichever way it is carried
                for (pass in 0..1) for (i in tabs.indices) {
                    if ((carrying && i == cur) != (pass == 1)) continue
                    val dx = if (sw < 1f && swapB >= 0) when (i) { swapA -> (swapB - swapA) * slot * (1f - sw); swapB -> (swapA - swapB) * slot * (1f - sw); else -> 0f } else 0f
                    val icx = x0 + (i - scr + window / 2 + 0.5f) * slot + dx + (if (i == cur) bump(now) else 0f)
                    if (icx < x0 - slot || icx > x0 + stripW + slot) continue
                    // whole up to the second neighbour of the middle; the outermost shrinks and fades where the row goes on
                    val d = kotlin.math.abs(icx - mx) / slot
                    val near = 1f - (if (icx < mx) moreL else moreR) * (1f - ((3.7f - d) / 1.4f).coerceIn(0f, 1f))
                    if (near <= 0f) continue
                    val e = emph.getOrElse(i) { 0f }
                    val size = (24f + 4f * e) * dp * (0.75f + 0.25f * near)
                    val lf = if (i == cur) liftT(now) else 0f; val up = Design.Space.XS * dp * lf
                    r.set(icx - size / 2f, icy - up - size / 2f, icx + size / 2f, icy - up + size / 2f)
                    if (lf > 0f) { tile.color = Look.PINE; tile.alpha = (a * 0.45f * lf).toInt(); val t2 = RectF(r); t2.inset(-Design.Space.XS * dp * lf, -Design.Space.XS * dp * lf); c.drawRoundRect(t2, tileRad, tileRad, tile) }
                    icon(c, tabs[i], r, (a * (0.55f + 0.45f * e) * near).toInt())
                    if (i == cur) { ring.color = if (dusk) Look.DUSK else Look.PINE; ring.strokeWidth = Design.Size.RING_S * dp; ring.alpha = a; r.inset(-ringOut, -ringOut); c.drawRoundRect(r, ringRad, ringRad, ring)
                        if (chaining && i == cur && now >= chainFrom) chainRing(c, r, now, a) }
                }
                c.restore()
                // where you are in the whole row: a dot for every tab (4 dp, 4 dp apart), the one you're on a dash three dots long.
                // More tabs than fit as dots (28): one quiet line with the same dash travelling along it.
                val dy = top + (H + Design.Size.RING_S) * dp; val u = Design.Space.XS * dp; val n2 = tabs.size
                val accent = if (dusk) Look.DUSK else Look.PINE
                if (n2 <= 28) {
                    val left = mx - ((n2 - 1) * 2f * u + u + 2f * u) / 2f
                    tile.color = Look.TEXT; tile.alpha = (a * 0.42f).toInt()
                    val dl = left + pos * 2f * u
                    // a dot the dash is passing (closer than 2 dp) is left out for that moment: never a dot cut in half
                    for (i in 0 until n2) { val cx = left + u / 2f + i * 2f * u + 2f * u * (i - pos).coerceIn(0f, 1f)
                        if (cx + u > dl && cx - u < dl + 3f * u) continue
                        c.drawCircle(cx, dy, u / 2f, tile) }
                    tile.color = accent; tile.alpha = a; r.set(dl, dy - u / 2f, dl + 3f * u, dy + u / 2f); c.drawRoundRect(r, u / 2f, u / 2f, tile)
                } else {
                    val w = stripW - Design.Space.L * dp; val left = mx - w / 2f
                    tile.color = Look.TEXT; tile.alpha = (a * 0.26f).toInt(); r.set(left, dy - u / 2f, left + w, dy + u / 2f); c.drawRoundRect(r, u / 2f, u / 2f, tile)
                    val dl = left + (w - 3f * u) * pos / (n2 - 1)
                    tile.color = accent; tile.alpha = a; r.set(dl, dy - u / 2f, dl + 3f * u, dy + u / 2f); c.drawRoundRect(r, u / 2f, u / 2f, tile)
                }
                x = x0 + stripW
            }
            for (k in 0..n) {
                // the closed tab, shrinking away where it was
                if (gone != null && p < 1f && f0 + k == goneAt) {
                    val g = gone!!; val w = slot * (1f - p); val size = Design.Size.ICON * dp * (1f - p)
                    if (size > 1f) { r.set(x + w / 2f - size / 2f, cy - size / 2f, x + w / 2f + size / 2f, cy + size / 2f); icon(c, g, r, (a * 0.55f * (1f - p)).toInt()) }
                    x += w
                }
                if (k == n) break
                val i = f0 + k; val e = emph.getOrElse(i) { 0f }
                val grow = if (i == openedAt && p < 1f) p else 1f
                val sl = slot * grow
                val size = (24f + 4f * e) * dp * grow; val icx = x + sl / 2f
                if (grow < 1f) { if (size > 1f) { r.set(icx - size / 2f, cy - size / 2f, icx + size / 2f, cy + size / 2f); icon(c, tabs[i], r, (a * grow).toInt()) }; x += sl; continue }
                // R151: the carried icon and the one it passed trade places in 160 ms
                val sw = if (calm) 1f else ease(((now - swapStart) / 160f).coerceIn(0f, 1f))
                val dx = if (sw < 1f && swapB >= 0) when (i) { swapA -> (swapB - swapA) * slot * (1f - sw); swapB -> (swapA - swapB) * slot * (1f - sw); else -> 0f } else 0f
                if (sw < 1f) moving = true
                val lf = if (i == cur) liftT(now) else 0f; val up = Design.Space.XS * dp * lf
                val bx = if (i == cur) bump(now) else 0f
                r.set(icx + dx + bx - size / 2f, cy - up - size / 2f, icx + dx + bx + size / 2f, cy - up + size / 2f)
                if (lf > 0f) { tile.color = Look.PINE; tile.alpha = (a * 0.45f * lf).toInt(); val t2 = RectF(r); t2.inset(-Design.Space.XS * dp * lf, -Design.Space.XS * dp * lf); c.drawRoundRect(t2, tileRad, tileRad, tile) }
                val op = 0.55f + 0.45f * e
                icon(c, tabs[i], r, (a * op).toInt())
                if (i == cur) { ring.color = if (dusk) Look.DUSK else Look.PINE; ring.strokeWidth = Design.Size.RING_S * dp; ring.alpha = a; r.inset(-ringOut, -ringOut); c.drawRoundRect(r, ringRad, ringRad, ring)
                    if (chaining && i == cur && now >= chainFrom) chainRing(c, r, now, a) }
                x += slot
            }
            x += Design.Space.L * dp
            val count = if (chaining) chainWords else countWords()
            val room = wv - x - Design.Space.XL * dp - countRoom() - TEXT_IN * dp
            val title = TextUtils.ellipsize(tabs.getOrNull(cur)?.title ?: "", titleP, max(0f, room), TextUtils.TruncateAt.END).toString()
            titleP.color = Look.TEXT; titleP.alpha = a
            val base = cy - (titleP.ascent() + titleP.descent()) / 2f
            c.drawText(title, x, base, titleP)
            countP.color = if (carrying || flick) Look.TEXT else if (dusk && !chaining) Look.DUSK_TEXT else Look.MUTED; countP.alpha = a
            if ((carrying || hint) && !chaining) { countP.textAlign = Paint.Align.LEFT; inline.drawRich(c, count, wv - TEXT_IN * dp - inline.richWidth(count, countP), base, countP) }
            else { countP.textAlign = Paint.Align.RIGHT; c.drawText(count, wv - TEXT_IN * dp, base, countP) }
            countP.textAlign = Paint.Align.LEFT
            if (moving) { /* keep easing */ }
        }
        postInvalidateOnAnimation()
    }

    /** R124: the ring around the tab you are on fills up while X stays held. [r] is the ring's box. */
    private fun chainRing(c: Canvas, r: RectF, now: Long, a: Int) {
        val pr = ((now - chainFrom).toFloat() / max(1L, chainTo - chainFrom)).coerceIn(0f, 1f)
        chainPath.rewind(); chainPath.moveTo(r.centerX(), r.top); chainPath.lineTo(r.right - ringRad, r.top); chainPath.quadTo(r.right, r.top, r.right, r.top + ringRad)
        chainPath.lineTo(r.right, r.bottom - ringRad); chainPath.quadTo(r.right, r.bottom, r.right - ringRad, r.bottom); chainPath.lineTo(r.left + ringRad, r.bottom); chainPath.quadTo(r.left, r.bottom, r.left, r.bottom - ringRad)
        chainPath.lineTo(r.left, r.top + ringRad); chainPath.quadTo(r.left, r.top, r.left + ringRad, r.top); chainPath.close()
        chainPm.setPath(chainPath, false); chainSeg.rewind(); chainPm.getSegment(0f, chainPm.length * pr, chainSeg, true)
        ring.color = Look.TEXT; ring.strokeWidth = Look.RING * dp; ring.strokeCap = Paint.Cap.ROUND; ring.alpha = a; c.drawPath(chainSeg, ring); ring.strokeCap = Paint.Cap.BUTT
    }

    /** The site's icon in a soft rounded square, or the first letter on a tile when it has none. */
    private fun icon(c: Canvas, t: Tab, box: RectF, a: Int) {
        val b = SiteIcons.get(t.host)
        val rad = iconRad
        if ((t.host.isEmpty() || t.host == "127.0.0.1") && dusk) {      // a private start page: the ghost
            tile.color = Look.DUSK_TILE; tile.alpha = a; c.drawRoundRect(box, rad, rad, tile)
            // R138: centred on the ghost's own outline at 62 % of the tile, like the other icons' margins (R208: the version 2 ghost)
            val s = box.height() * 0.62f / Logo.GHOST_H
            c.save(); c.translate(box.centerX(), box.centerY()); c.scale(s, s); c.translate(-Logo.CX, -Logo.GHOST_MID_Y)
            tile.color = Look.DUSK; tile.alpha = a; c.drawPath(Logo.ghost, tile)
            tile.color = Look.TEXT; tile.alpha = a
            c.drawOval(Logo.CX - Logo.EYE_DX - Logo.EYE_RX, Logo.EYE_Y - Logo.EYE_RY, Logo.CX - Logo.EYE_DX + Logo.EYE_RX, Logo.EYE_Y + Logo.EYE_RY, tile)
            c.drawOval(Logo.CX + Logo.EYE_DX - Logo.EYE_RX, Logo.EYE_Y - Logo.EYE_RY, Logo.CX + Logo.EYE_DX + Logo.EYE_RX, Logo.EYE_Y + Logo.EYE_RY, tile)
            c.restore()
        } else if (t.host.isEmpty() || t.host == "127.0.0.1") {      // Thimble's own page: the thimble
            tile.color = Look.RAISED; tile.alpha = a; c.drawRoundRect(box, rad, rad, tile)
            val s = box.width() * 0.72f
            c.save(); c.translate(box.centerX() - s / 2f, box.centerY() - s / 2f); c.scale(s / 384f, s / 384f); c.translate(-64f, -64f)
            tile.color = Look.PINE; tile.alpha = a; c.drawPath(Glyph.thimble, tile); c.restore()
        } else if (b != null) {
            tile.color = Design.Veil.EDGE; tile.alpha = (a * 0.08f).toInt(); c.drawRoundRect(box, rad, rad, tile)
            c.save(); val path = android.graphics.Path().apply { addRoundRect(box, rad, rad, android.graphics.Path.Direction.CW) }; c.clipPath(path)
            img.alpha = a; c.drawBitmap(b, null, box, img); c.restore()
        } else {
            tile.color = Look.RAISED; tile.alpha = a; c.drawRoundRect(box, rad, rad, tile)
            val letter = if (t.host.isEmpty()) "T" else t.host.first().uppercase()
            letterP.color = Look.TEXT; letterP.alpha = a; letterP.textSize = box.height() * 0.5f
            c.drawText(letter, box.centerX(), box.centerY() - (letterP.ascent() + letterP.descent()) / 2f, letterP)
        }
    }
}

/** A site's icon at any size (tab cards in the menu): the real icon, the thimble for Thimble's own page, or a letter tile. */
class SiteIconView(context: Context, private val host: String) : View(context) {
    private val dp = resources.displayMetrics.density
    private val tile = Paint(Paint.ANTI_ALIAS_FLAG)
    private val img = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val letterP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER }
    private val box = RectF()
    init { SiteIcons.want(host) }
    override fun onDraw(c: Canvas) {
        val s = minOf(width, height).toFloat(); box.set((width - s) / 2f, (height - s) / 2f, (width + s) / 2f, (height + s) / 2f)
        val rad = s * 0.24f
        val b = SiteIcons.get(host)
        if (host.isEmpty() || host == "127.0.0.1") {
            val k = s * 0.8f
            c.save(); c.translate(box.centerX() - k / 2f, box.centerY() - k / 2f); c.scale(k / 384f, k / 384f); c.translate(-64f, -64f)
            tile.color = Look.PINE; c.drawPath(Glyph.thimble, tile); c.restore()
        } else if (b != null) {
            c.save(); c.clipPath(android.graphics.Path().apply { addRoundRect(box, rad, rad, android.graphics.Path.Direction.CW) })
            c.drawBitmap(b, null, box, img); c.restore()
        } else {
            tile.color = Look.RAISED; c.drawRoundRect(box, rad, rad, tile)
            letterP.color = Look.TEXT; letterP.textSize = s * 0.55f
            c.drawText(host.first().uppercase(), box.centerX(), box.centerY() - (letterP.ascent() + letterP.descent()) / 2f, letterP)
        }
    }
}
