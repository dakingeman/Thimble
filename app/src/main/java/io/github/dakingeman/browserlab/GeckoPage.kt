package io.github.dakingeman.browserlab

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import android.view.KeyEvent
import android.view.MotionEvent
import org.json.JSONArray
import org.json.JSONObject
import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoPreferenceController
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.PanZoomController
import org.mozilla.geckoview.ScreenLength
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebExtensionController
import org.mozilla.geckoview.WebResponse
import kotlin.concurrent.thread
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/** Firefox's engine (GeckoView), with tabs, uBlock Origin and downloads. The engine proof. */
class GeckoPage(private val context: Context, private val events: Page.Events, bg: Int) : Page() {

    /** One tab: its own engine session, the add-on's line into it, and what we know about its page. */
    private inner class Tab(val session: GeckoSession, val private: Boolean = false) {
        var port: WebExtension.Port? = null
        var url: String? = null
        var canBack = false; var canForward = false
        var sx = 0; var sy = 0                         // where the engine last said the page is
        var darkVeil = false                           // R272: the page is behind its own dark-mode veil while it darkens
        var cx = 0f; var cy = 0f; var cz = 1f          // where the screen shows it (the compositor)
        var compSeen = false
        var dw = 0f; var dh = 0f; var vw = 0f; var vh = 0f
        var loadStart = 0L
        var title = ""
        var stale = false                              // R112: an add-on was switched: this tab's page is loaded again the next time it shows
        var want: String? = null                       // R111: the address it was opened for; stands in until the engine reports a real one (it says about:blank first)
        var hint = ""                                  // R111: the name it is expected to have (from History), shown until the page says its own
        var painted = false                            // the page has drawn its first content
        var titleSeen = true
        var titleUrl: String? = null                    // R269: the address the page was on when it gave its name
        @Volatile var darkBy = ""                      // R267: who made this page dark: "own" (the site itself), "thimble", "kept", "off"
        var startRetried = false                       // R126: a failed start page has loaded itself again once
        var dead = false                               // R124: its process was lost; it comes back the moment it is shown
        var full = false                               // a video in this tab fills the screen
        var loadingUrl: String? = null                // the address being loaded (the tab's address changes only once it answers)
        var progress = 0                               // how far the page has loaded, 0 to 100, as the engine says
        var blocked = 0                                // trackers Firefox kept out of this page so far
        var state: GeckoSession.SessionState? = null   // R106: its pages and place, so a closed tab comes back as it was
        var trState: org.mozilla.geckoview.TranslationsController.SessionTranslation.TranslationState? = null   // R170
        var opener: Tab? = null                        // R163: the tab it was opened from; closing it (or B on its first page) goes back there
        // R234 (tidy tabs): when you last had it on screen (wall clock), whether you keep it, and what holds it here for now
        var usedAt = System.currentTimeMillis()
        var kept = false
        var playing = false                            // sound or video is playing in it
        var typed = false                              // you typed into its page (cleared when the page changes)
        // R236 (your own groups): the group it lives in (null = Tabs; private tabs never have one), and an address that may load
        // here once without being sent to its group ("Open here instead")
        var group: String? = null
        var skipOnce: String? = null
        var asks = ArrayList<Long>(); var mute = false   // R306: its recent messages, and whether you stopped them
        var lostAt = 0L                                // R306: when its page last crashed or was taken away
        var quietUntil = 0L                            // until then its loads don't count as leaving a page (the note about it stays)
    }

    /** R234: a tab that went to Resting: no engine session, just what brings it back as it was. Newest first. */
    class Resting(val url: String, val title: String, val state: GeckoSession.SessionState?, val usedAt: Long, val restedAt: Long, val at: Int, val group: String? = null)
    val resting = ArrayList<Resting>()

    /** R106: a tab that was closed, ready to come back with its back and forward pages. Newest last; at most 25. */
    class Closed(val url: String?, val title: String, val state: GeckoSession.SessionState?, val at: Int, val group: String? = null)
    val closed = ArrayList<Closed>()

    /** A file being saved, for the shelf and the Downloads page. R147: [site] it came from and [at] (wall clock) are kept,
     *  and finished downloads are remembered across starts. */
    class Download(var name: String, var uri: Uri?, val mime: String, val total: Long, val site: String = "", val at: Long = System.currentTimeMillis(), val from: String = "") {
        @Volatile var done = 0L
        @Volatile var finished = false
        @Volatile var failed = false
        var tag = ""                // R168: who asked for it (the APK helper's note), so its live note can follow it
        var copy: java.io.File? = null   // R168: an app file is also written to Thimble's cache as it arrives, so the check needs no copy afterwards
        var shot = false            // R158: a screenshot Thimble took, not a file from a site
        val started = SystemClock.uptimeMillis()
        /** Bytes a second, once there is enough to go on. */
        fun speed(): Long? { val secs = (SystemClock.uptimeMillis() - started) / 1000f; return if (secs < 0.8f || done <= 0) null else (done / secs).toLong() }
    }

    private val gv = QuietGeckoView(context).apply {
        // R98b: GeckoView tells Firefox how tall the keyboard is, and Firefox then shrinks the page's view and redraws it:
        // one squashed frame each time the keyboard opens or closes (found frame by frame in build 35's recording).
        // Thimble keeps the page still under the keyboard instead and scrolls the field into view itself (KEEP_FIELD).
        // GeckoView adds its keyboard listener every time it is attached, so it is taken off right after, every time.
        addOnAttachStateChangeListener(object : android.view.View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: android.view.View) { try { removeWindowInsetsListener("KEYBOARD_WINDOW_INSETS_LISTENER") } catch (_: Exception) { } }
            override fun onViewDetachedFromWindow(v: android.view.View) { }
        })
    }
    private var steering: WebExtension? = null
    override val engineName = "Firefox"
    private val tabs = ArrayList<Tab>()
    private var cur = 0
    private val main = Handler(Looper.getMainLooper())
    private var nextId = 1
    private val waiting = HashMap<Int, (String?) -> Unit>()
    private var ownX = 0; private var ownY = 0; private var ownUntil = 0L
    private var scale = 0f
    private var mainUpdates = 0; private var compUpdates = 0; private var calls = 0
    private var lastMain = ""; private var lastComp = ""
    // R158 test: frame-to-frame evenness of the drawn page while scrolling (Emre saw a slight stutter at medium speed)
    private val compSteps = ArrayList<Float>(); var regrabs = 0
    override fun debugLine(): String {
        val moving = compSteps.filter { it > 0.05f }.sorted()
        val med = if (moving.isEmpty()) 0f else moving[moving.size / 2]
        val stalls = compSteps.count { med > 0f && it < med * 0.4f }; val jumps = compSteps.count { med > 0f && it > med * 1.7f }
        // R263: uneven = a drawn frame that moved much more or less than the frames either side of it (a hitch you can see).
        // Speeding up and slowing down change the steps gradually, so they don't count; the stick's first and last frames are left out.
        var uneven = 0; var worstRatio = 1f; var offBy = 0f
        for (i in 2 until compSteps.size - 2) {
            val around = (compSteps[i - 1] + compSteps[i + 1]) / 2f
            if (around < 1.5f) continue                       // barely moving (under 1.5 px a frame): rounding, not a hitch
            val r = compSteps[i] / around
            // a single screen pixel either way is the engine keeping text sharp (it snaps the page to whole pixels): not a hitch
            if ((r < 0.6f || r > 1.4f) && abs(compSteps[i] - around) > 1.01f) uneven++
            if (abs(compSteps[i] - around) > 1.01f) offBy = maxOf(offBy, abs(compSteps[i] - around))
            worstRatio = maxOf(worstRatio, if (r > 0f) maxOf(r, 1f / r) else 9f)
        }
        val l = "calls=$calls main=$mainUpdates comp=$compUpdates lastMain=$lastMain lastComp=$lastComp step_med=${"%.1f".format(med)} stalls=$stalls jumps=$jumps uneven=$uneven worst=${"%.2f".format(worstRatio)} off_px=${"%.1f".format(offBy)} regrabs=$regrabs seq=${compSteps.drop(20).take(90).joinToString(" ") { "%.1f".format(it) }}"
        calls = 0; mainUpdates = 0; compUpdates = 0; compSteps.clear(); regrabs = 0; return l }
    /** R159: the full start page (with your cards), for "Go back" on the kept-out page when there is nothing to go back to. */
    var startUrlFor: (() -> String)? = null
    /** R159: addresses Safe Browsing kept out this session; they never show as "Pick up where you left off" cards. */
    val keptOut = HashMap<String, String>()
    /** R244: addresses that didn't open (Thimble's own "didn't open" page shows instead): never kept as visits. */
    val failed = HashMap<String, String>()
    // R247 (R246-E2, E3): what the device knew about its connection when a page failed, and how often a site that
    // wasn't answering has been tried again by itself (up to 4 times, 15 s apart: "keeps trying for a minute")
    private val failedNet = HashMap<String, String>()
    private val failedTries = HashMap<String, Int>()
    /** R272 (Emre: "it kinda flickered a bit and the screen loaded a little before the website appeared"): a page that didn't open,
     *  opened again on screen, comes in behind a still picture of the "didn't open" page, which fades once the page has drawn */
    private fun reopenIn(t: Tab, u: String) { if (t === tab) events.reopen { reloadedAt = SystemClock.uptimeMillis(); t.session.loadUri(u) } else t.session.loadUri(u) }
    /** R272: the page Try again was last pressed for, and when: if it still doesn't open, its page says so (a fresh visit doesn't) */
    private var retryUrl: String? = null; private var retryAt = 0L
    /** This device's connection right now: ok, air (aeroplane mode), wifioff, nowifi, portal (wants a sign-in), noint, or ? */
    fun netNow(): String = try {
        val cm = context.getSystemService(android.net.ConnectivityManager::class.java)
        val caps = cm?.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val air = android.provider.Settings.Global.getInt(context.contentResolver, android.provider.Settings.Global.AIRPLANE_MODE_ON, 0) == 1
        val wifiOn = context.applicationContext.getSystemService(android.net.wifi.WifiManager::class.java)?.isWifiEnabled == true
        when {
            caps == null && air && !wifiOn -> "air"
            caps == null && !wifiOn -> "wifioff"
            caps == null -> "nowifi"
            caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL) -> "portal"
            !caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED) -> "noint"
            else -> "ok"
        }
    } catch (_: Exception) { "?" }
    /** R247: back online: every tab that failed for want of a connection opens its page again, by itself. */
    private val netWatch = object : android.net.ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: android.net.Network, caps: android.net.NetworkCapabilities) {
            if (!caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED) || caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)) return
            main.post {
                tabs.forEach { t -> val u = t.url ?: return@forEach
                    val n = failedNet[u] ?: return@forEach
                    if (n != "ok" && n != "?" && failed.containsKey(u)) { Log.i(TAG, "back online: opening the page again"); failed.remove(u); failedNet.remove(u); reopenIn(t, u) } }
            }
        }
    }
    // R158: screenshots saved before Thimble marked them (lab 202–204) are known by their name
    private val shotName = Regex("""Thimble .+ \d{4}-\d{2}-\d{2} \d{2}\.\d{2}\.\d{2}\.png""")
    val downloads = ArrayList<Download>().also { list ->
        // R147: what was saved before (newest first), so the Downloads page still lists it after a restart
        try {
            val a = JSONArray(context.getSharedPreferences("downloads", Context.MODE_PRIVATE).getString("list", "[]"))
            for (k in 0 until a.length()) { val o = a.getJSONObject(k)
                list += Download(o.getString("n"), o.optString("u").takeIf { it.isNotEmpty() }?.let { Uri.parse(it) }, o.getString("m"), o.getLong("t"), o.optString("s"), o.getLong("a"), o.optString("p")).apply {
                    done = o.getLong("d"); finished = o.optBoolean("f"); failed = !finished; shot = o.optBoolean("k") || shotName.matches(name) } }
        } catch (_: Exception) { }
    }
    /** R147: writes the finished and failed downloads down (the running ones are written when they end). At most 200. */
    fun keepDownloads() {
        val a = JSONArray()
        downloads.filter { it.finished || it.failed }.take(200).forEach { d -> a.put(JSONObject().put("n", d.name).put("u", d.uri?.toString() ?: "").put("m", d.mime)
            .put("t", d.total).put("d", d.done).put("f", d.finished).put("s", d.site).put("a", d.at).put("p", d.from).put("k", d.shot)) }
        context.getSharedPreferences("downloads", Context.MODE_PRIVATE).edit().putString("list", a.toString()).apply()
    }
    /** R148: off the list only; the file stays in the Download folder. [at] puts it back where it was (undo). */
    fun forgetDownload(d: Download) { downloads.remove(d); keepDownloads() }
    fun rememberDownload(d: Download, at: Int) { if (d !in downloads) downloads.add(at.coerceIn(0, downloads.size), d); keepDownloads() }
    /** R147: the file leaves the Download folder and the list. */
    fun deleteDownload(d: Download) {
        thread(name = "lab-delete") { try { d.uri?.let { context.contentResolver.delete(it, null, null) } } catch (e: Exception) { Log.w(TAG, "delete failed: $e") } }
        downloads.remove(d); keepDownloads()
    }
    var uBlock = "not checked"
        private set

    // R141: declared before init, which reads them
    var dark = "not checked"; private set
    private val darkPrefs by lazy { context.getSharedPreferences("dark", Context.MODE_PRIVATE) }
    val darkOn get() = darkPrefs.getBoolean("engine", true)
    init {
        try { context.getSystemService(android.net.ConnectivityManager::class.java)?.registerDefaultNetworkCallback(netWatch) } catch (e: Exception) { Log.w(TAG, "network watch: $e") }
        gv.setBackgroundColor(bg)
        gv.coverUntilFirstPaint(bg)
        gv.isFocusable = true; gv.isFocusableInTouchMode = true
        gv.defaultFocusHighlightEnabled = false
        val rt = runtime(context)
        mark("engine started")
        rt.webExtensionController.setPromptDelegate(object : WebExtensionController.PromptDelegate {
            // Only ever asked for uBlock Origin, which this test app installs itself.
            override fun onInstallPromptRequest(ext: WebExtension, permissions: Array<String>, origins: Array<String>, data: Array<String>): GeckoResult<WebExtension.PermissionPromptResponse> =
                GeckoResult.fromValue(WebExtension.PermissionPromptResponse(true, false, false))
        })
        rt.webExtensionController.ensureBuiltIn("resource://android/assets/labext/", "steering@browserlab.dakingeman.github.io").accept({ ext ->
            mark("steering add-on ready")
            if (ext != null) { steering = ext; tabs.forEach { attach(it) }; if (!ext.metaData.allowedInPrivateBrowsing) rt.webExtensionController.setAllowedInPrivateBrowsing(ext, true).accept({ e -> if (e != null) { steering = e; Log.i(TAG, "steering allowed in private tabs") } }, { e -> Log.w(TAG, "steering private: $e") }) }
        }, { e -> Log.w(TAG, "steering add-on failed: $e") })
        checkUBlock(rt)
        // cookie banners: Firefox's own rule list says "reject" where it knows the site, the add-on handles the rest
        try {
            GeckoPreferenceController.setGeckoPref("cookiebanners.service.mode", 1, GeckoPreferenceController.PREF_BRANCH_USER)
            GeckoPreferenceController.setGeckoPref("cookiebanners.service.mode.privateBrowsing", 1, GeckoPreferenceController.PREF_BRANCH_USER)
            // a finger the app puts down starts moving the page at once, instead of after a little dead distance
            GeckoPreferenceController.setGeckoPref("apz.touch_start_tolerance", "0.0", GeckoPreferenceController.PREF_BRANCH_USER)
            // R304: the memory limits again, for the engine parts that read them while running
            memoryPrefs(context).forEach { (k, v) -> GeckoPreferenceController.setGeckoPref(k, v, GeckoPreferenceController.PREF_BRANCH_USER) }
            boolPrefs.forEach { (k, v) -> GeckoPreferenceController.setGeckoPref(k, v, GeckoPreferenceController.PREF_BRANCH_USER) }
            if (Lab.on) { Log.i(TAG, DeviceFit.line()); GeckoPreferenceController.getGeckoPrefs(memoryPrefs(context).keys.toList() + boolPrefs.keys).accept({ l -> Log.i(TAG, "memory prefs: " + l?.joinToString { "${it.pref}=${it.value} (default ${it.defaultValue})" }) }, { }) }
            // R156: find on page in Thimble's colours: every match soft amber, the one you're on Pine, dark words on both
            GeckoPreferenceController.setGeckoPref("ui.textHighlightBackground", "#E8B85A", GeckoPreferenceController.PREF_BRANCH_USER)
            GeckoPreferenceController.setGeckoPref("ui.textHighlightForeground", "#111216", GeckoPreferenceController.PREF_BRANCH_USER)
            GeckoPreferenceController.setGeckoPref("ui.textSelectAttentionBackground", "#3DB89F", GeckoPreferenceController.PREF_BRANCH_USER)
            GeckoPreferenceController.setGeckoPref("ui.textSelectAttentionForeground", "#111216", GeckoPreferenceController.PREF_BRANCH_USER)
        } catch (e: Exception) { Log.w(TAG, "prefs: $e") }
        ensureAddOn(rt, COOKIES_ID, COOKIES_URL) { cookies = it }
        // R141: the store's Dark Reader is no longer installed; where it already is, it's switched off so pages are never darkened twice
        DarkFixes.load(context); dark = if (darkOn) "on" else "off"
        rt.webExtensionController.list().accept({ list -> list?.firstOrNull { it.id == DARK_ID }?.let { ext -> addOns[DARK_ID] = ext
            if (ext.metaData.enabled) rt.webExtensionController.disable(ext, WebExtensionController.EnableSource.USER).accept({ e -> if (e != null) addOns[DARK_ID] = e }, { _ -> }) } }, { _ -> })
        tabs.add(addTab(null))
        show(0)
    }

    // ---------------------------------------------------------------- tabs

    /** [open] false: a tab for a window the page opens; GeckoView opens that session itself and refuses one already open (R103: it crashed the app). */
    private fun addTab(u: String?, open: Boolean = true, private: Boolean = false, group: String? = null): Tab {
        // R108: a private tab keeps no history, and its cookies and site data go when it closes
        val s: GeckoSession = if (private) HeldSession(org.mozilla.geckoview.GeckoSessionSettings.Builder().usePrivateMode(true).build()) else HeldSession(null)
        val t = Tab(s, private)
        // R236: its group is known before it loads anything (the engine asks about the first page at once)
        if (!private) t.group = group
        s.textInput.setDelegate(CalmTextInput(s.textInput.getDelegate(), gv) { android.os.Build.VERSION.SDK_INT >= 30 && gv.rootWindowInsets?.isVisible(android.view.WindowInsets.Type.ime()) == true })
        // R234: a tab playing sound never rests
        s.mediaSessionDelegate = object : org.mozilla.geckoview.MediaSession.Delegate {
            override fun onPlay(session: GeckoSession, ms: org.mozilla.geckoview.MediaSession) { t.playing = true }
            override fun onPause(session: GeckoSession, ms: org.mozilla.geckoview.MediaSession) { t.playing = false }
            override fun onStop(session: GeckoSession, ms: org.mozilla.geckoview.MediaSession) { t.playing = false }
            override fun onDeactivated(session: GeckoSession, ms: org.mozilla.geckoview.MediaSession) { t.playing = false }
        }
        s.setNavigationDelegate(object : GeckoSession.NavigationDelegate {
            override fun onLocationChange(session: GeckoSession, url: String?, perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>, user: Boolean) { if (url != t.url) t.typed = false; t.url = url
                // R316: a YouTube page that arrived without a load request (a tab brought back after a restart) asks again as Chrome, once
                if (url != null && url.startsWith("http") && YT.containsMatchIn(url.substringAfter("://").substringBefore('/').substringBefore(':')) && ytUa(t, url)) { Log.i(TAG, "youtube: asked again as Chrome ($url)"); main.post { if (tabs.contains(t)) t.session.reload() } } }
            override fun onCanGoBack(session: GeckoSession, can: Boolean) { t.canBack = can }
            override fun onCanGoForward(session: GeckoSession, can: Boolean) { t.canForward = can }
            // a link was pressed and the page is about to change: the lit link goes at once, it doesn't linger while the next page loads
            override fun onLoadRequest(session: GeckoSession, request: GeckoSession.NavigationDelegate.LoadRequest): GeckoResult<AllowOrDeny>? {
                if (Lab.on) Log.i(TAG, "load request ${request.uri.take(80)} gesture=${request.hasUserGesture} redirect=${request.isRedirect} target=${request.target}")
                if (!request.uri.startsWith("data:") && !request.uri.startsWith("https://thimble.local/")) errPreview = false
                // R159: the two buttons on Thimble's "kept you away" page talk to Thimble through these addresses; they never load
                if (request.uri.startsWith("https://thimble.local/")) {
                    val u = android.net.Uri.parse(request.uri)
                    if (Lab.on) Log.i(TAG, "own page asks: ${u.path} canBack=${t.canBack}")
                    main.post {
                        when (u.path) {
                            "/back" -> if (t.canBack) session.goBack() else session.loadUri(startUrlFor?.invoke() ?: LocalServer.start)
                            "/retry" -> u.getQueryParameter("u")?.takeIf { it.startsWith("http://") || it.startsWith("https://") }?.let { to -> retryUrl = to; retryAt = SystemClock.uptimeMillis(); failed.remove(to); failedTries.remove(to); reopenIn(t, to) }
                            // R247: the "didn't open" page's Wi-Fi or network settings button
                            "/settings" -> events.netSettings(u.getQueryParameter("w") ?: "wifi")
                            // R325-D: the "not connected" page's Thread the needle button; B in the game goes back to the page you wanted
                            "/game" -> u.getQueryParameter("u")?.takeIf { it.startsWith("http://") || it.startsWith("https://") }?.let { to ->
                                session.loadUri(LocalServer.start.replace("start.html", "game.html") + "?from=offline&u=" + android.net.Uri.encode(to)) }
                            "/proceed" -> u.getQueryParameter("u")?.let { to -> Log.i(TAG, "safe browsing: opened anyway ${to.take(60)}")
                                session.load(GeckoSession.Loader().uri(to).flags(GeckoSession.LOAD_FLAGS_BYPASS_CLASSIFIER)) }
                        }
                    }
                    return GeckoResult.fromValue(AllowOrDeny.DENY)
                }
                // R244 (launch audit): a link that isn't a web page (mail, phone, a shop or app link) goes to the app for it. Until now
                // pressing one did nothing. Only for links you pressed yourself, never for a page acting alone.
                run {
                    val sch = request.uri.substringBefore(':', "").lowercase()
                    if (sch.isNotEmpty() && sch !in setOf("http", "https", "about", "data", "blob", "javascript", "file", "resource", "moz-extension", "view-source", "chrome", "jar", "ws", "wss")) {
                        if (request.hasUserGesture && !request.isRedirect || sch in setOf("mailto", "tel", "sms", "geo", "market", "intent")) { val u = request.uri; val pressed = request.hasUserGesture; main.post { events.openOutside(u, pressed) } }
                        return GeckoResult.fromValue(AllowOrDeny.DENY)
                    }
                }
                // R228 (R227-G): a link you pressed to another site that has its own app on the device (the one Android was told to
                // use for it) opens there; the page here stays. Not for links inside the same site, redirects or private tabs.
                val to = request.uri
                if (!request.isRedirect && request.hasUserGesture && !t.private && (to.startsWith("https://") || to.startsWith("http://"))) {
                    val here = site(t.url); val there = site(to)
                    if (there.isNotEmpty() && there != here) {
                        if (events.openInApp(to) { main.post { if (tabs.contains(t)) t.session.loadUri(to) } }) return GeckoResult.fromValue(AllowOrDeny.DENY)
                        // R228 (R227-B): from the start page, a page that's already open is gone to instead of opened twice
                        if (isStartUrl(t.url) && request.target == GeckoSession.NavigationDelegate.TARGET_WINDOW_CURRENT) {
                            val at = findOpen(to, t.private, except = t)
                            if (at >= 0) { main.post { show(at); events.pageStarted(); events.alreadyOpen(at, to) }; return GeckoResult.fromValue(AllowOrDeny.DENY) }
                        }
                    }
                }
                // R236 (R235, Emre: "always open certain domains in certain groups so things get auto routed and cleaned up"): a page
                // whose site always opens in a group goes there, from any tab (R235-1 A). A tab with nothing in it yet (a new tab, a
                // start page) simply moves into the group itself. Not for redirects, private tabs, or moving around inside one site.
                // R289 guard rails (Emre: "are there any guard rails we need to set in place"): a sign-in page never moves (a "Sign in
                // with GitHub" must come back to the site that asked), and only your own press moves a page out of its tab: a page
                // that sends itself somewhere, or a window it opens by itself, stays with its page.
                if (!request.isRedirect && !t.private && groups.isNotEmpty() && (to.startsWith("https://") || to.startsWith("http://")) && !Groups.signIn(to)) {
                    if (t.skipOnce == to) t.skipOnce = null
                    else Groups.route(to, groups)?.takeIf { g -> g.id != t.group && site(to) != site(t.url) }?.let { g ->
                        val fresh = t.url == null || t.url == "about:blank" || isStartUrl(t.url)
                        if (!fresh && !request.hasUserGesture) return@let null
                        if (fresh && request.target == GeckoSession.NavigationDelegate.TARGET_WINDOW_CURRENT) {
                            val was = t.group; t.group = g.id
                            main.post { if (t === tab) events.leaving(); keepTabsSoon(); events.tabsChanged(); events.routed(g.name, to) { if (tabs.contains(t)) { t.group = was; keepTabsSoon(); events.tabsChanged() } } }
                            return null
                        } else { main.post { if (tabs.contains(t)) routeTo(t, to, g) }; return GeckoResult.fromValue(AllowOrDeny.DENY) }
                    }
                }
                // R241 (R240-B): a site set to Desktop site is asked for as a computer would ask; every other site as a phone. The
                // engine only changes how it asks between loads, so when it must change, this load waits and starts again at once.
                if (!request.isRedirect && (to.startsWith("https://") || to.startsWith("http://"))) {
                    val mode = if (desktopFor?.invoke(Sites.key(to), t.private) == true || (perfDesktop && t in perf)) org.mozilla.geckoview.GeckoSessionSettings.USER_AGENT_MODE_DESKTOP else org.mozilla.geckoview.GeckoSessionSettings.USER_AGENT_MODE_MOBILE
                    if (session.settings.userAgentMode != mode) {
                        session.settings.userAgentMode = mode
                        session.settings.viewportMode = if (mode == org.mozilla.geckoview.GeckoSessionSettings.USER_AGENT_MODE_DESKTOP) org.mozilla.geckoview.GeckoSessionSettings.VIEWPORT_MODE_DESKTOP else org.mozilla.geckoview.GeckoSessionSettings.VIEWPORT_MODE_MOBILE
                        main.post { if (tabs.contains(t)) t.session.loadUri(to) }
                        return GeckoResult.fromValue(AllowOrDeny.DENY)
                    }
                    // R315 (Emre: "the youtube video still takes like 10 seconds before it plays"): YouTube holds a video back for
                    // ~15 s in browsers it doesn't name (measured on the Odin: asked for 15 s after play, answered in 80 ms). Told
                    // it's Chrome it starts in under half a second. Only YouTube is told this; every other site sees Thimble as it is.
                    if (ytUa(t, to)) {
                        main.post { if (tabs.contains(t)) t.session.loadUri(to) }
                        return GeckoResult.fromValue(AllowOrDeny.DENY)
                    }
                }
                // a tab just opened by a group keeps its note while its first page arrives (the engine asks more than once)
                if (t === tab && !request.isRedirect && android.os.SystemClock.uptimeMillis().let { n -> n >= t.quietUntil && n >= quietAll }) main.post { events.leaving() }
                return null
            }
            // R159 (Emre: "ensure… the user is protected while things still feeling super fast"): Firefox's Safe Browsing already
            // stops pages on its list of scam and harmful sites, privately on the device; until now Thimble showed nothing and the
            // tab quietly went back. Now a calm page says what happened, with Go back as the big choice.
            override fun onLoadError(session: GeckoSession, uri: String?, error: org.mozilla.geckoview.WebRequestError): GeckoResult<String>? {
                if (uri == null) return null
                if (error.category != org.mozilla.geckoview.WebRequestError.ERROR_CATEGORY_SAFEBROWSING) {
                    // R244 (launch audit): a page that can't be reached said nothing at all. Now a calm page says why, with Try again.
                    val E = org.mozilla.geckoview.WebRequestError::class.java
                    if (uri.startsWith("http://127.0.0.1") || !(uri.startsWith("http://") || uri.startsWith("https://"))) return null
                    val net = netNow()
                    val kind = when {
                        error.category == org.mozilla.geckoview.WebRequestError.ERROR_CATEGORY_SECURITY -> "cert"
                        error.code == org.mozilla.geckoview.WebRequestError.ERROR_OFFLINE || (net != "ok" && net != "?") -> "offline"
                        error.code == org.mozilla.geckoview.WebRequestError.ERROR_UNKNOWN_HOST -> "nosite"
                        error.code == org.mozilla.geckoview.WebRequestError.ERROR_NET_TIMEOUT -> "slow"
                        error.code == org.mozilla.geckoview.WebRequestError.ERROR_CONNECTION_REFUSED || error.code == org.mozilla.geckoview.WebRequestError.ERROR_NET_RESET ||
                            error.code == org.mozilla.geckoview.WebRequestError.ERROR_NET_INTERRUPT -> "refused"
                        else -> "other" }
                    val tries = failedTries[uri] ?: 0
                    Log.i(TAG, "load error $kind net=$net tries=$tries (${error.category}/${error.code})")
                    failed[uri] = kind; failedNet[uri] = net; main.post { if (t === tab) events.pageFailed() }
                    // R247 (R246-E3): your internet works but the site isn't answering: tried again by itself for a minute
                    if (net == "ok" && (kind == "refused" || kind == "slow") && tries < 4) main.postDelayed({
                        if (t.url == uri && failed[uri] == kind && tabs.contains(t)) { failedTries[uri] = tries + 1; failed.remove(uri); reopenIn(t, uri) } }, 15_000L)
                    val page = try { context.assets.open("error.html").bufferedReader().readText() } catch (_: Exception) { return null }
                        .replace("__K__", kind).replace("__N__", net).replace("__R__", tries.toString()).replace("__M__", if (uri == retryUrl && SystemClock.uptimeMillis() - retryAt < 15_000L) "1" else "0").also { retryUrl = null }.replace("__U__", org.json.JSONObject.quote(uri))
                    return GeckoResult.fromValue("data:text/html;charset=utf-8;base64," + android.util.Base64.encodeToString(page.toByteArray(), android.util.Base64.NO_WRAP))
                }
                val kind = when (error.code) {
                    org.mozilla.geckoview.WebRequestError.ERROR_SAFEBROWSING_PHISHING_URI -> "phishing"
                    org.mozilla.geckoview.WebRequestError.ERROR_SAFEBROWSING_MALWARE_URI -> "malware"
                    org.mozilla.geckoview.WebRequestError.ERROR_SAFEBROWSING_UNWANTED_URI -> "unwanted"
                    else -> "harmful" }
                Log.i(TAG, "safe browsing: kept out $kind ${uri.take(60)}")
                main.post { keptOut[uri] = kind; if (t === tab) events.pageFailed() }
                // an error page must come as a data address (the engine won't open Thimble's local server from here)
                val html = try { context.assets.open("blocked.html").bufferedReader().readText() } catch (_: Exception) { return null }
                    .replace("__K__", kind).replace("__U__", org.json.JSONObject.quote(uri))
                return GeckoResult.fromValue("data:text/html;charset=utf-8;base64," + android.util.Base64.encodeToString(html.toByteArray(), android.util.Base64.NO_WRAP))
            }
            override fun onNewSession(session: GeckoSession, uri: String): GeckoResult<GeckoSession>? {
                // a link that wants a new window opens in a new tab right after this one
                val n = addTab(null, tabs.indexOf(t) + 1, open = false)
                n.want = uri                          // R111: its site icon shows from the first frame
                main.post { show(tabs.indexOf(n)); events.tabOpened() }
                return GeckoResult.fromValue(n.session)
            }
        })
        s.setProgressDelegate(object : GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) { if (t === tab) mark("page started ${url.take(60)}"); t.titleSeen = false; t.darkBy = ""; if ((url.startsWith("https://") || url.startsWith("http://")) && !url.startsWith("http://127.0.0.1") && url != t.want && url != t.url) t.hint = "" /* R266: an old page's name never rides along to a new address */; t.painted = false; t.blocked = 0; t.progress = 0; t.loadingUrl = url; t.loadStart = SystemClock.uptimeMillis(); t.mute = false; t.asks.clear(); t.compSeen = false; t.dw = 0f; t.dh = 0f; t.sx = 0; t.sy = 0; if (t === tab) ownUntil = 0L; if (t === tab) events.pageStarted() }
            override fun onProgressChange(session: GeckoSession, progress: Int) { t.progress = progress }
            override fun onSessionStateChange(session: GeckoSession, state: GeckoSession.SessionState) { t.state = state; if (!t.private) keepTabsSoon() }
            override fun onPageStop(session: GeckoSession, success: Boolean) {
                if (t === tab) mark("page finished loading")
                if (t.loadStart > 0L) { val ms = SystemClock.uptimeMillis() - t.loadStart; Log.i(TAG, "load engine=Firefox ms=$ms ok=$success url=${t.url?.take(120)}"); if (Lab.on) synchronized(loadTimes) { loadTimes += "${Uri.parse(t.url ?: "").host}=$ms${if (success) "" else "!"}"; while (loadTimes.size > 30) loadTimes.removeAt(0) } }
                if (success) t.url?.let { failed.remove(it) }      // it opened this time: it counts as a visit again
                // R244: a page with no title of its own kept the title of the page before it (a blank sign-in page called "Example Domain")
                // R269 (IMDb lost its name): a page that loads again under the same name gets no new name from Firefox, so the name is
                // only cleared when it belonged to another site (the R244 case: a blank sign-in page after Example Domain)
                if (success && !t.titleSeen && t.title.isNotEmpty() && hostOfUrl(t.titleUrl) != hostOfUrl(t.url)) { t.title = ""; events.tabsChanged() }
                t.loadStart = 0L; if (t === tab) events.pageFinished()
                // R126: a start page that failed to load (another load cut across it) would stay blank for good. If nothing
                // else has started and nothing was drawn, it loads itself again, once.
                val u = t.url
                if (!success && !t.painted && u != null && u.startsWith("http://127.0.0.1") && u.contains("start.html") && !t.startRetried) {
                    t.startRetried = true
                    main.postDelayed({ if (t.loadStart == 0L && !t.painted && t.url == u) { Log.i(TAG, "start page retry"); session.loadUri(u) } }, 250L)
                } else if (success) t.startRetried = false
            }
        })
        s.setScrollDelegate(object : GeckoSession.ScrollDelegate {
            override fun onScrollChanged(session: GeckoSession, x: Int, y: Int) { t.sx = x; t.sy = y; if (t === tab) { mainUpdates++; lastMain = "$x,$y" } }
        })
        s.setCompositorScrollDelegate(object : GeckoSession.CompositorScrollDelegate {
            override fun onScrollChanged(session: GeckoSession, u: GeckoSession.ScrollPositionUpdate) {
                if (t === tab) { compUpdates++; lastComp = "${u.scrollX},${u.scrollY},${u.zoom}"
                    if (t.compSeen) compSteps.add(abs(u.scrollY * u.zoom - t.cy * t.cz))      // R158 test: how far each drawn frame moved
                    t.cx = u.scrollX; t.cy = u.scrollY; t.cz = u.zoom; t.compSeen = true }
            }
        })
        // R170 (probe): Firefox's own on-device translation. What the engine says about the page's language and the translation
        s.translationsSessionDelegate = object : org.mozilla.geckoview.TranslationsController.SessionTranslation.Delegate {
            override fun onOfferTranslate(session: GeckoSession) { Log.i(TAG, "translate: offer"); if (t === tab) events.translateOffer() }
            override fun onExpectedTranslate(session: GeckoSession) { Log.i(TAG, "translate: expected") }
            override fun onTranslationStateChange(session: GeckoSession, st: org.mozilla.geckoview.TranslationsController.SessionTranslation.TranslationState?) {
                t.trState = st; events.translateChanged()
                Log.i(TAG, "translate: state page=${st?.detectedLanguages?.docLangTag} you=${st?.detectedLanguages?.userLangTag} ok=${st?.detectedLanguages?.isDocLangTagSupported} pair=${st?.requestedTranslationPair?.fromLanguage}>${st?.requestedTranslationPair?.toLanguage} ready=${st?.isEngineReady} changed=${st?.hasVisibleChange} error=${st?.error}")
            }
        }
        s.setContentDelegate(object : GeckoSession.ContentDelegate {
            // R169: a tab that was opened only to fetch a file (a "download" link that opens a new tab) never shows a page:
            // like other browsers, you go straight back to the tab you were on, and the empty tab goes once the file is saved
            override fun onExternalResponse(session: GeckoSession, response: WebResponse) {
                val only = (t.url == null || t.url == "about:blank") && !t.canBack && tabs.size > 1
                save(response, from = if (only) t else null)
                if (only && t === tab) { val i = tabs.indexOf(t); val back = t.opener?.let { tabs.indexOf(it) }?.takeIf { it >= 0 } ?: (if (i > 0) i - 1 else 1)
                    show(back); events.pageStarted(); events.tabsChanged() }
            }
            override fun onTitleChange(session: GeckoSession, title: String?) { t.title = title ?: ""; t.titleSeen = true; t.titleUrl = t.url; events.tabsChanged() }
            override fun onFirstContentfulPaint(session: GeckoSession) { t.painted = true; if (t === tab) mark("page painted") }
            override fun onFirstComposite(session: GeckoSession) { if (t === tab) mark("first picture from the engine") }
            override fun onFullScreen(session: GeckoSession, fullScreen: Boolean) { t.full = fullScreen }
            // R151: a held press on a link or a picture: Thimble's own menu, never Android's
            override fun onContextMenu(session: GeckoSession, screenX: Int, screenY: Int, element: GeckoSession.ContentDelegate.ContextElement) {
                if (t !== tab) return
                val img = element.type == GeckoSession.ContentDelegate.ContextElement.TYPE_IMAGE
                val vid = element.type == GeckoSession.ContentDelegate.ContextElement.TYPE_VIDEO
                main.post { events.held(element.linkUri, if (img) element.srcUri else null, element.title ?: element.altText, if (vid) (element.srcUri ?: "") else null) }
            }
            // R124: Android may take a page's process away (memory), or it may crash. The tab stays where it is and loads again.
            override fun onCrash(session: GeckoSession) { lost(t, "crashed") }
            override fun onKill(session: GeckoSession) { lost(t, "killed") }
        })
        // R157b: no Copy / Select all bubble for a find's match (only for a selection you make yourself)
        (context as? android.app.Activity)?.let { act ->
            s.selectionActionDelegate = object : org.mozilla.geckoview.BasicSelectionActionDelegate(act) {
                override fun onShowActionRequest(session: GeckoSession, selection: GeckoSession.SelectionActionDelegate.Selection) {
                    if (picking) { onHideAction(session, GeckoSession.SelectionActionDelegate.HIDE_REASON_NO_SELECTION); return }
                    if (finding) return
                    super.onShowActionRequest(session, selection)
                }
            }
        }
        // R103: a pop-up the site opens by itself is kept out and asked about, never just opened
        s.promptDelegate = object : GeckoSession.PromptDelegate {
            override fun onPopupPrompt(session: GeckoSession, prompt: GeckoSession.PromptDelegate.PopupPrompt): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
                val r = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                var done = false
                main.post { events.ask("popup", prompt.targetUri ?: "") { yes -> if (!done) { done = true; r.complete(prompt.confirm(if (yes) AllowOrDeny.ALLOW else AllowOrDeny.DENY)) } } }
                return r
            }
            // R244 (launch audit): everything else a page can ask. Until now each of these did nothing at all: drop-downs didn't
            // open, "Are you sure?" answered itself with no, a file couldn't be picked, a sign-in box never came.
            private fun <P : GeckoSession.PromptDelegate.BasePrompt> asked(prompt: P, show: (finish: (GeckoSession.PromptDelegate.PromptResponse) -> Unit) -> Unit): GeckoResult<GeckoSession.PromptDelegate.PromptResponse>? {
                // a tab in the background doesn't interrupt: its question is turned away
                if (t !== tab) return GeckoResult.fromValue(prompt.dismiss())
                val r = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>(); var over = false
                prompt.setDelegate(object : GeckoSession.PromptDelegate.PromptInstanceDelegate {
                    override fun onPromptDismiss(p: GeckoSession.PromptDelegate.BasePrompt) { main.post { if (!over) { over = true; held?.release(); events.siteDone() } } } })
                main.post { held?.hold = true; show { resp -> if (!over) { over = true; held?.release(); try { r.complete(resp) } catch (_: Exception) { } } } }
                return r
            }
            private val held get() = t.session as? HeldSession
            private fun hostNow() = site(t.url).ifEmpty { "This page" }
            /** R306 (every-situation check): a page throwing message after message (a scam trick) gets a way out from the third
             *  one in 10 s: "Stop this page's messages". Then its messages are answered No without showing, until it loads anew. */
            private fun spam(): Boolean { val now = SystemClock.uptimeMillis(); t.asks.removeAll { now - it > 10_000L }; t.asks += now; return t.asks.size >= 3 }
            private val STOP = "Stop this page’s messages"
            override fun onAlertPrompt(session: GeckoSession, prompt: GeckoSession.PromptDelegate.AlertPrompt): GeckoResult<GeckoSession.PromptDelegate.PromptResponse>? {
                if (t.mute) return GeckoResult.fromValue(prompt.dismiss())
                val more = spam()
                return asked(prompt) { fin -> events.siteSays(hostNow(), prompt.message ?: prompt.title ?: "", if (more) listOf("Close", STOP) else listOf("Close")) { i -> if (i == 1) t.mute = true; fin(prompt.dismiss()) } } }
            override fun onButtonPrompt(session: GeckoSession, prompt: GeckoSession.PromptDelegate.ButtonPrompt): GeckoResult<GeckoSession.PromptDelegate.PromptResponse>? {
                if (t.mute) return GeckoResult.fromValue(prompt.confirm(GeckoSession.PromptDelegate.ButtonPrompt.Type.NEGATIVE))
                val more = spam()
                return asked(prompt) { fin -> events.siteSays(hostNow(), prompt.message ?: prompt.title ?: "", if (more) listOf("Yes", "No", STOP) else listOf("Yes", "No")) { i ->
                    if (i == 2) t.mute = true
                    fin(when (i) { 0 -> prompt.confirm(GeckoSession.PromptDelegate.ButtonPrompt.Type.POSITIVE); 1, 2 -> prompt.confirm(GeckoSession.PromptDelegate.ButtonPrompt.Type.NEGATIVE); else -> prompt.dismiss() }) } } }
            override fun onTextPrompt(session: GeckoSession, prompt: GeckoSession.PromptDelegate.TextPrompt) =
                if (t.mute) GeckoResult.fromValue(prompt.dismiss()) else asked(prompt) { fin -> events.siteAsks(hostNow(), prompt.message ?: prompt.title ?: "", prompt.defaultValue ?: "", false) { w -> fin(if (w == null) prompt.dismiss() else prompt.confirm(w)) } }
            override fun onBeforeUnloadPrompt(session: GeckoSession, prompt: GeckoSession.PromptDelegate.BeforeUnloadPrompt) =
                asked(prompt) { fin -> events.siteSays(hostNow(), "Leave this page? What you typed here may not be saved.", listOf("Leave", "Stay")) { i -> fin(prompt.confirm(if (i == 0) AllowOrDeny.ALLOW else AllowOrDeny.DENY)) } }
            override fun onRepostConfirmPrompt(session: GeckoSession, prompt: GeckoSession.PromptDelegate.RepostConfirmPrompt) =
                asked(prompt) { fin -> events.siteSays(hostNow(), "Send what you filled in again? Something you ordered or posted could go through twice.", listOf("Send again", "Cancel")) { i -> fin(prompt.confirm(if (i == 0) AllowOrDeny.ALLOW else AllowOrDeny.DENY)) } }
            override fun onAuthPrompt(session: GeckoSession, prompt: GeckoSession.PromptDelegate.AuthPrompt) = asked(prompt) { fin ->
                val o = prompt.authOptions; val where = try { Uri.parse(o.uri ?: t.url).host ?: hostNow() } catch (_: Exception) { hostNow() }
                val again = if (o.flags and GeckoSession.PromptDelegate.AuthPrompt.AuthOptions.Flags.PREVIOUS_FAILED != 0) "That didn’t work. " else ""
                fun pass(name: String?) = events.siteAsks(where, "${again}Password for $where", "", true) { pw -> fin(if (pw == null) prompt.dismiss() else if (name == null) prompt.confirm(pw) else prompt.confirm(name, pw)) }
                if (o.flags and GeckoSession.PromptDelegate.AuthPrompt.AuthOptions.Flags.ONLY_PASSWORD != 0) pass(null)
                else events.siteAsks(where, "${again}Your name for $where", o.username ?: "", false) { name -> if (name == null) fin(prompt.dismiss()) else pass(name) } }
            override fun onChoicePrompt(session: GeckoSession, prompt: GeckoSession.PromptDelegate.ChoicePrompt) = asked(prompt) { fin ->
                val flat = ArrayList<Triple<String, Boolean, Int>>(); val ids = ArrayList<String?>()
                fun walk(cs: Array<GeckoSession.PromptDelegate.ChoicePrompt.Choice>) { for (c in cs) { if (c.separator) continue
                    val kids = c.items
                    if (kids != null) { flat.add(Triple(c.label, false, 1)); ids.add(null); walk(kids) }
                    else { flat.add(Triple(c.label, c.selected, if (c.disabled) 2 else 0)); ids.add(if (c.disabled) null else c.id) } } }
                walk(prompt.choices)
                val many = prompt.type == GeckoSession.PromptDelegate.ChoicePrompt.Type.MULTIPLE
                events.siteList(prompt.title ?: prompt.message ?: "", flat, many) { picked ->
                    fin(if (picked == null) prompt.dismiss() else if (many) prompt.confirm(picked.mapNotNull { ids.getOrNull(it) }.toTypedArray())
                        else picked.firstOrNull()?.let { ids.getOrNull(it) }?.let { prompt.confirm(it) } ?: prompt.dismiss()) } }
            override fun onFilePrompt(session: GeckoSession, prompt: GeckoSession.PromptDelegate.FilePrompt) = asked(prompt) { fin ->
                val many = prompt.type == GeckoSession.PromptDelegate.FilePrompt.Type.MULTIPLE
                events.siteFiles(prompt.mimeTypes?.filter { it.isNotBlank() }?.toTypedArray() ?: emptyArray(), many) { uris ->
                    fin(try { if (uris.isNullOrEmpty()) prompt.dismiss() else if (many) prompt.confirm(context, uris.toTypedArray()) else prompt.confirm(context, uris[0]) } catch (e: Exception) { Log.i(TAG, "file prompt: $e"); prompt.dismiss() }) } }
            override fun onDateTimePrompt(session: GeckoSession, prompt: GeckoSession.PromptDelegate.DateTimePrompt) = asked(prompt) { fin ->
                val kind = when (prompt.type) { GeckoSession.PromptDelegate.DateTimePrompt.Type.MONTH -> "month"; GeckoSession.PromptDelegate.DateTimePrompt.Type.WEEK -> "week"
                    GeckoSession.PromptDelegate.DateTimePrompt.Type.TIME -> "time"; GeckoSession.PromptDelegate.DateTimePrompt.Type.DATETIME_LOCAL -> "datetime"; else -> "date" }
                events.siteDate(kind, prompt.defaultValue ?: "") { v -> fin(if (v == null) prompt.dismiss() else prompt.confirm(v)) } }
        }
        // R244: films and music that come locked (Netflix, Spotify and the like) may be unlocked, and a site may keep its own data.
        // R260 (R260-1 D): your location, the camera and the microphone are asked in the middle, right after a press on the page;
        // notifications, and anything asked without a press, wait quietly in This site. Everything else is still turned away.
        s.permissionDelegate = object : GeckoSession.PermissionDelegate {
            override fun onContentPermissionRequest(session: GeckoSession, perm: GeckoSession.PermissionDelegate.ContentPermission): GeckoResult<Int>? = when (perm.permission) {
                GeckoSession.PermissionDelegate.PERMISSION_MEDIA_KEY_SYSTEM_ACCESS, GeckoSession.PermissionDelegate.PERMISSION_PERSISTENT_STORAGE,
                GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_INAUDIBLE -> GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW)
                GeckoSession.PermissionDelegate.PERMISSION_GEOLOCATION -> wanted(perm, Perms.LOCATION)
                GeckoSession.PermissionDelegate.PERMISSION_DESKTOP_NOTIFICATION -> wanted(perm, Perms.NOTIFY)
                else -> GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY) }
            private fun wanted(perm: GeckoSession.PermissionDelegate.ContentPermission, kind: String): GeckoResult<Int> {
                val r = GeckoResult<Int>()
                decide(site(perm.uri), kind, perm.privateMode || t.private) { ok, always ->
                    try { r.complete(if (ok) GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW else GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY) } catch (_: Exception) { }
                    // Thimble keeps the answers itself (Perms): what the engine stored is put back to "ask", so "this time" stays this time
                    if (!always) main.postDelayed({ try { runtime(context).storageController.setPermission(perm, GeckoSession.PermissionDelegate.ContentPermission.VALUE_PROMPT) } catch (_: Exception) { } }, 500L) }
                return r
            }
            override fun onMediaPermissionRequest(session: GeckoSession, uri: String, video: Array<out GeckoSession.PermissionDelegate.MediaSource>?, audio: Array<out GeckoSession.PermissionDelegate.MediaSource>?, callback: GeckoSession.PermissionDelegate.MediaCallback) {
                val cam = video?.firstOrNull { it.source == GeckoSession.PermissionDelegate.MediaSource.SOURCE_CAMERA }
                val mic = audio?.firstOrNull { it.source == GeckoSession.PermissionDelegate.MediaSource.SOURCE_MICROPHONE }
                if (cam == null && mic == null) { callback.reject(); return }      // sharing the screen, or no camera or microphone on this device
                val kind = if (cam != null && mic != null) Perms.BOTH else if (cam != null) Perms.CAMERA else Perms.MIC
                main.post { decide(site(uri), kind, t.private) { ok, _ -> try { if (ok) callback.grant(cam, mic) else callback.reject() } catch (_: Exception) { } } }
            }
            override fun onAndroidPermissionsRequest(session: GeckoSession, permissions: Array<out String>?, callback: GeckoSession.PermissionDelegate.Callback) {
                val p = permissions?.map { it }?.toTypedArray()
                if (p.isNullOrEmpty()) { callback.grant(); return }
                main.post { events.androidPerms(p) { ok -> try { if (ok) callback.grant() else callback.reject() } catch (_: Exception) { } } }
            }
            /** [done] gets whether the site may use it now, and whether that is for good (then the engine may keep it too). */
            private fun decide(host: String, kind: String, private: Boolean, done: (Boolean, Boolean) -> Unit) {
                val kept = if (private) "ask" else Perms.state(context, host, kind)
                if (kept == "always") { done(true, true); return }
                if (kept == "never") { done(false, false); return }
                val answer: (Int) -> Unit = { a -> done(Perms.answer(context, host, kind, a, private), a == Perms.ALWAYS && !private) }
                // only the tab on show may interrupt, and only right after a press; everything else waits in This site
                if (kind != Perms.NOTIFY && t === tab && events.pressedLately()) events.siteWants(host, kind, private, answer)
                else events.siteWantsLater(host, kind, private, answer)
            }
        }
        s.contentBlockingDelegate = object : ContentBlocking.Delegate {
            override fun onContentBlocked(session: GeckoSession, event: ContentBlocking.BlockEvent) { t.blocked++; kept(trackers = 1) }
        }
        if (open) s.open(runtime(context))
        attach(t)
        return t.also { if (u != null) s.loadUri(u) }
    }

    private fun addTab(u: String?, at: Int, open: Boolean = true, private: Boolean = false, group: String? = null): Tab { val t = addTab(u, open, private, group); tabs.add(at.coerceIn(0, tabs.size), t); return t }

    /** The tab on show. After [destroy] there is none: late reports from the engine then meet [gone], which nothing shows. */
    private val tab get() = tabs.getOrNull(cur) ?: gone
    private val gone by lazy { Tab(GeckoSession()) }

    private fun lost(t: Tab, how: String) {
        Log.i(TAG, "tab $how: ${t.url}")
        t.port = null; t.dead = true
        // R306 (every-situation check): a page that crashes or runs out of memory each time it loads would load again and
        // again for ever. A second loss within a minute stops there: the tab shows a calm page with Try again and Go back.
        val now = SystemClock.uptimeMillis(); val again = now - t.lostAt < 60_000L; t.lostAt = now
        // R307: a page that crashes before it ever shows its address still reads about:blank; the address it was going to counts
        // (seen on the Odin: the loop ran every 0.65 s with a black screen, because only http addresses were caught)
        val u = (t.url?.takeUnless { it == "about:blank" && t.want != null } ?: t.want) ?: "about:blank"
        if (again) {
            Log.i(TAG, "tab $how twice in a minute: stopped, error page instead ($u)")
            t.dead = false; failed[u] = "crash"; failedNet[u] = "ok"
            try { if (!t.session.isOpen) t.session.open(runtime(gv.context)) } catch (_: Exception) { }
            val page = try { context.assets.open("error.html").bufferedReader().readText() } catch (_: Exception) { null }
                ?.replace("__K__", "crash")?.replace("__N__", "ok")?.replace("__R__", "0")?.replace("__M__", "0")?.replace("__U__", org.json.JSONObject.quote(u))
            if (page != null) try { t.session.loadUri("data:text/html;charset=utf-8;base64," + android.util.Base64.encodeToString(page.toByteArray(), android.util.Base64.NO_WRAP)) } catch (_: Exception) { }
            if (tabs.indexOf(t) == cur) { try { gv.releaseSession(); gv.setSession(t.session) } catch (_: Exception) { }; main.post { events.pageFailed() } }
            return
        }
        if (tabs.indexOf(t) == cur) { wake(t); try { gv.releaseSession(); gv.setSession(t.session) } catch (_: Exception) { } }
    }
    /** R272: the tab just put on screen had let go of its memory and is loading again (the app shows its picture meanwhile) */
    var woke = false
    /** R272: where the tab that woke up was scrolled (CSS px), so its picture stays until the page is back at that spot; -1 = none */
    var wakeY = -1
    val backAtWakeY get() = wakeY < 0 || kotlin.math.abs(tab.sy - wakeY) <= 2
    val darkVeiled get() = tab.darkVeil
    private fun wake(t: Tab) {
        if (!t.dead) return
        t.dead = false; t.painted = false; t.darkVeil = false; if (t === tab) { woke = true; wakeY = t.sy }
        try {
            if (!t.session.isOpen) t.session.open(runtime(gv.context))
            val st = t.state
            // R228: the engine says about:blank before a sleeping tab ever loads; that's not where the tab was (a start page came
            // back blank when the tabs after it were closed after a restart)
            (t.want ?: t.url)?.let { ytUa(t, it) }
            if (st != null) t.session.restoreState(st) else (t.url?.takeUnless { it == "about:blank" && t.want != null } ?: t.want)?.let { t.session.loadUri(it) }
        } catch (e: Exception) { Log.i(TAG, "wake failed: $e") }
    }

    /** R264: background tabs rest (test switch thimble.test/restbg/0 turns it off, to measure the difference). */
    var restBg = true
    /**
     * R264: when Android says memory is running low, the tabs you haven't looked at for longest let go of their memory, the way
     * Firefox for Android does it. Each keeps its place, its back and forward pages and its picture, and loads again the moment
     * it is shown. Never the tab on screen, the [keep] most recent ones, a private tab, a tab playing sound or one you typed into.
     * Returns how many let go.
     */
    fun trim(keep: Int): Int {
        val order = tabs.indices.filter { it != cur }.sortedByDescending { tabs[it].usedAt }
        var n = 0
        order.drop(keep).forEach { k -> val t = tabs[k]
            if (t.dead || t.private || t.playing || t.typed || t.state == null) return@forEach
            try { if (t.session.isOpen) t.session.close() } catch (_: Exception) { return@forEach }
            t.port = null; t.dead = true; n++ }
        Log.i(TAG, "memory: $n tabs let go (kept the one on screen and ${keep} more)")
        if (n > 0) main.postDelayed({ engineLetGo() }, 1500L)
        return n
    }

    /** Test only (R305): Claude's own test tabs for the performance pass, and the tab to go back to. */
    private val perf = ArrayList<Tab>(); private var perfHome: Tab? = null
    fun perfOpen(u: String) { if (perfHome == null) perfHome = tab; newTab(u); perf += tab }
    fun perfCount() = perf.count { it in tabs }
    /** R309: a test tab is on screen (its visits are the only ones a test takes out of History again). */
    /** R315/R316: YouTube holds a video back ~15 s for browsers it doesn't name as Chrome, so YouTube alone is told Thimble is
     *  Chrome (as a phone, or as a computer for Desktop site). True when the tab's setting had to change (it needs a new load). */
    private fun ytUa(t: Tab, url: String): Boolean {
        val host = url.substringAfter("://").substringBefore('/').substringBefore(':')
        val desk = t.session.settings.userAgentMode == org.mozilla.geckoview.GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
        val ua = if (url.startsWith("http") && YT.containsMatchIn(host)) (if (desk) CHROME_DESKTOP_UA else CHROME_UA) else null
        if (t.session.settings.userAgentOverride == ua) return false
        t.session.settings.userAgentOverride = ua; return true
    }
    fun onPerfTab() = tab in perf
    /** R315, test only: Claude's own test tabs ask as a computer would (never one of yours). */
    var perfDesktop = false
    fun perfCloseAll(): Int { var n = 0; perfDesktop = false
        perfHome?.let { h -> tabs.indexOf(h).takeIf { it >= 0 }?.let { show(it) } }
        for (t in perf.toList()) { val i = tabs.indexOf(t); if (i >= 0 && t !== tab && closeTabAt(i, remember = false)) n++ }
        perf.clear(); perfHome = null; keepTabsSoon(); events.tabsChanged(); main.postDelayed({ engineLetGo() }, 1500L); return n }
    fun loadedCount() = tabs.count { !it.dead }

    /** R305: only [DeviceFit.liveTabs] tabs stay fully loaded; the ones you looked at longest ago rest (see [DeviceFit]). */
    var liveCap = -1          // test only: thimble.test/livecap/<n>
    private fun keepLive() {
        val cap = if (liveCap > 0) liveCap else DeviceFit.liveTabs
        val live = tabs.indices.filter { it != cur && !tabs[it].dead }
        var over = live.size + 1 - cap; if (over <= 0) return
        var n = 0
        for (k in live.sortedBy { tabs[it].usedAt }) { if (over <= 0) break; val t = tabs[k]
            if (t.private || t.playing || t.typed || t.kept || t.state == null) continue
            try { if (t.session.isOpen) t.session.close() } catch (_: Exception) { continue }
            t.port = null; t.dead = true; n++; over-- }
        if (n > 0) Log.i(TAG, "memory: $n tab(s) rest, ${tabs.count { !it.dead }} of ${tabs.size} loaded (up to $cap)")
    }

    /** R154: counts every time a tab is put on screen, so the app can greet each arrival the same calm way. */
    var shownCount = 0; private set
    private fun show(i: Int) {
        if (i !in tabs.indices) return
        if (Lab.on) Log.i(TAG, "show tab $i (was $cur) via ${Throwable().stackTrace.drop(1).take(3).joinToString(" < ") { it.methodName + ":" + it.lineNumber }}")
        shownCount++
        lift()
        bgFrom = null
        cur = i
        tab.usedAt = System.currentTimeMillis()
        keepTabsSoon()
        wake(tab)
        // R264: only the tab on screen runs at full speed. The others are set to the background the way Firefox and Chrome do it:
        // their scripts' timers slow down and nothing is drawn for them, so they use less memory and battery, and they're
        // exactly where you left them when they come back (nothing reloads). A tab playing sound keeps going.
        if (restBg) tabs.forEachIndexed { k, o -> if (k != i && !o.dead && !o.playing) try { if (o.session.isOpen) o.session.setActive(false) } catch (_: Exception) { } }
        try { tab.session.setActive(true) } catch (_: Exception) { }
        keepLive()
        gv.releaseSession()
        gv.setSession(tab.session)
        ownUntil = 0L
        freshen(tab)
    }

    override val tabCount get() = tabs.size
    /** A video fills the screen: B leaves that first, rather than leaving the page. */
    val fullScreen get() = tab.full
    /** R279: sound or a video is playing in the tab on screen. */
    val playingNow get() = tab.playing
    /** R282: asks Android's autofill for the box that has focus, by hand (the way a "Fill" button would). */
    fun autofillAsk(): String = try {
        val am = context.getSystemService(android.view.autofill.AutofillManager::class.java)
        val a = tab.session.autofillSession; val f = a.focused; val d = a.focusedData
        if (am == null || f == null || d == null) "nothing focused" else {
            val r = android.graphics.Rect(f.screenRect); am.requestAutofill(gv, d.id, r); "asked for box ${d.id} at $r"
        }
    } catch (e: Exception) { "failed: $e" }
    /** R281 (T1, Dashlane showed nothing on Reddit): what the engine and Android's autofill know right now, for the log. */
    fun autofillReport(): String = try {
        val am = context.getSystemService(android.view.autofill.AutofillManager::class.java)
        val a = tab.session.autofillSession
        var n = 0; var boxes = 0
        fun walk(x: org.mozilla.geckoview.Autofill.Node) { n++; if (x.tag == "input") boxes++; x.children.forEach { walk(it) } }
        walk(a.root)
        val f = a.focused
        "android on=${am?.isEnabled} service=${am?.autofillServiceComponentName?.packageName} supported=${am?.isAutofillSupported} view=${gv.autofillEnabled} " +
            "engine nodes=$n boxes=$boxes focused=${f?.let { "${it.tag} hint=${it.hint} type=0x${Integer.toHexString(it.inputType)} domain=${it.domain}" }}"
    } catch (e: Exception) { "failed: $e" }
    fun exitFullScreen() { tab.session.exitFullScreen(); tab.full = false }
    /** Since when this tab's page has been loading (0 when it isn't), and how far it got. */
    val loadingSince get() = tab.loadStart
    val progress get() = tab.progress
    val loadingUrl get() = tab.loadingUrl
    val painted get() = tab.painted || tab.loadStart == 0L
    /** The current tab has drawn its page at least once (a new tab hasn't yet). */
    val drawn get() = tab.painted
    /** The keyboard covers the bottom [px] of the page: Firefox keeps its bottom bars above it, without the page resizing. */
    fun keyboardCovers(px: Int) { try { gv.setVerticalClipping(-px) } catch (_: Exception) { } }
    fun tabUrl(i: Int) = tabs.getOrNull(i)?.let { t -> t.url?.takeUnless { it == "about:blank" && t.want != null } ?: t.want }
    /** How many trackers Firefox kept out of the page in this tab (its own tracking protection; uBlock Origin keeps its own count). */
    val blocked get() = tab.blocked
    /** R121: the only tab, closed: it becomes a fresh start page at once, so the pill and menu never show the closed page. */
    fun freshStart(u: String) { renameFresh(u); tab.session.loadUri(u) }
    /** The tab says "Start page" from this moment on, before the start page has even loaded. */
    fun renameFresh(u: String) { val t = tab; t.title = ""; t.hint = ""; t.want = u; t.url = u; events.tabsChanged() }
    private fun hostOfUrl(u: String?): String = try { android.net.Uri.parse(u ?: "").host?.removePrefix("www.") ?: "" } catch (_: Exception) { "" }
    /** R267: "own" when the page on screen wears the site's own dark look (Thimble stays out of the way). */
    val darkByOwn get() = tab.darkBy == "own"
    /** R266: only the name the page on screen has given itself (empty until it does). */
    fun realTitle(): String = tab.takeIf { it.titleSeen }?.title ?: ""
    fun tabTitle(i: Int) = tabs.getOrNull(i)?.let { it.title.ifEmpty { it.hint.ifEmpty { tabUrl(i) ?: "New tab" } } } ?: ""
    fun showTab(i: Int) { if (i in tabs.indices && i != cur) { show(i); events.pageStarted() } }
    override val tabIndex get() = cur
    fun site(u: String?) = LinkKey.site(u)
    /** R241: whether a site (its [Sites.key]) is set to Desktop site; private tabs ask with true. */
    var desktopFor: ((String, Boolean) -> Boolean)? = null
    /** R241: this tab's site as a computer sees it, or as a phone again. A phone address (m.…) goes to the site's main address. */
    fun showDesktop(on: Boolean) {
        val t = tab; val u = t.url ?: return
        val mode = if (on) org.mozilla.geckoview.GeckoSessionSettings.USER_AGENT_MODE_DESKTOP else org.mozilla.geckoview.GeckoSessionSettings.USER_AGENT_MODE_MOBILE
        t.session.settings.userAgentMode = mode
        t.session.settings.viewportMode = if (on) org.mozilla.geckoview.GeckoSessionSettings.VIEWPORT_MODE_DESKTOP else org.mozilla.geckoview.GeckoSessionSettings.VIEWPORT_MODE_MOBILE
        val to = if (on) u.replaceFirst("://m.", "://www.").replace(Regex("^(https?://[^/]*?)\\.m\\."), "$1.") else u
        reloadedAt = SystemClock.uptimeMillis()
        if (to != u) t.session.loadUri(to) else t.session.reload()
    }
    val desktopHere get() = tab.session.settings.userAgentMode == org.mozilla.geckoview.GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
    /** R228 (R227-B): the tab (of the same kind, private or not) that already shows [u], or -1. Start pages never count. */
    fun findOpen(u: String, private: Boolean = tab.private, except: Any? = null): Int {
        val k = LinkKey.same(u); if (k.isEmpty()) return -1
        return tabs.indices.firstOrNull { i -> val t = tabs[i]; t !== except && t.private == private && LinkKey.same(tabUrl(i)) == k } ?: -1
    }
    override fun newTab(u: String): Boolean { val from = tab; val t = addTab(u, cur + 1, group = if (from.private) null else from.group); t.want = u; t.opener = from; show(tabs.indexOf(t)); events.pageStarted(); return true }
    /** R236: a new tab in a section of the menu (null = Tabs). */
    fun newTabIn(u: String, group: String?): Boolean {
        val same = inSec(group ?: ""); val t = addTab(u, (same.lastOrNull() ?: (tabs.size - 1)) + 1, group = group); t.want = u
        show(tabs.indexOf(t)); events.pageStarted(); return true }
    /** R163: the tab this one was opened from, while it's still open (its name for "Back to …"), or null. */
    fun openerName(): String? = tab.opener?.takeIf { it in tabs }?.let { o -> Uri.parse(o.url ?: "").host?.removePrefix("www.")?.takeIf { h -> h.isNotEmpty() && h != "127.0.0.1" } ?: "Start page" }
    /** R108: a tab that keeps no history. */
    fun newPrivateTab(u: String): Boolean { val t = addTab(u, cur + 1, private = true); t.want = u; show(tabs.indexOf(t)); events.pageStarted(); return true }
    /** R108: opens a page in a new tab behind this one, without leaving where you are. */
    /** R111: the tab has its address (so its icon) and its expected name at once: it never looks like an empty tab while it loads. */
    /** R151: right after the tab you're on, and after the ones already opened from it in a row, so they keep their order
     *  (the way Firefox and Chrome do it). Switching tabs starts a new row. */
    fun openInBackground(u: String, title: String = "") {
        if (bgFrom !== tab) { bgFrom = tab; bgRun = 0 }
        val t = addTab(u, cur + 1 + bgRun, private = tab.private, group = tab.group); bgRun++
        t.want = u; t.hint = title; keepTabsSoon(); events.tabsChanged()
    }
    private var bgFrom: Tab? = null; private var bgRun = 0
    /** The address of the tab on screen, as the tab list saves it. */
    fun shownUrl(): String? = tabUrl(cur)
    /** R151: saves what a link points to, as a download (the same note and Downloads page as any other). */
    fun download(u: String, tag: String = "") {
        try {
            val req = org.mozilla.geckoview.WebRequest.Builder(u).referrer(url).build()
            org.mozilla.geckoview.GeckoWebExecutor(runtime(gv.context)).fetch(req, if (tab.private) org.mozilla.geckoview.GeckoWebExecutor.FETCH_FLAGS_PRIVATE else org.mozilla.geckoview.GeckoWebExecutor.FETCH_FLAGS_NONE)
                .accept({ r -> main.post { if (r != null) save(r, tag) else events.downloadFailed(tag, "Couldn’t download that", "The site didn’t answer") } },
                        { e -> main.post { events.downloadFailed(tag, "Couldn’t download that", if (e?.message.isNullOrBlank()) "The site didn’t answer" else "No connection, or the site didn’t answer") } })
        } catch (e: Exception) { events.downloadFailed(tag, "Couldn’t download that", "The site didn’t answer") }
    }
    val isPrivate get() = tab.private
    /** R250: a site's sign-ins (cookies), stored data and cached files, gone. [site] is its name people read (bbc.co.uk). */
    fun forgetSite(site: String, done: (Boolean) -> Unit) {
        val f = org.mozilla.geckoview.StorageController.ClearFlags.COOKIES or org.mozilla.geckoview.StorageController.ClearFlags.DOM_STORAGES or
            org.mozilla.geckoview.StorageController.ClearFlags.AUTH_SESSIONS or org.mozilla.geckoview.StorageController.ClearFlags.ALL_CACHES
        try { runtime(gv.context).storageController.clearDataFromBaseDomain(site, f).accept({ main.post { done(true) } }, { main.post { done(false) } }) }
        catch (_: Exception) { done(false) }
    }
    /** R247: a small copy of a picture for a menu's card (the tile is [px] square); fetched like the page would, never kept. */
    fun fetchPicture(u: String, px: Int, done: (android.graphics.Bitmap?) -> Unit) {
        try {
            val req = org.mozilla.geckoview.WebRequest.Builder(u).referrer(url).build()
            org.mozilla.geckoview.GeckoWebExecutor(runtime(gv.context)).fetch(req, if (tab.private) org.mozilla.geckoview.GeckoWebExecutor.FETCH_FLAGS_PRIVATE else org.mozilla.geckoview.GeckoWebExecutor.FETCH_FLAGS_NONE)
                .accept({ r -> val body = r?.body
                    if (body == null || (r.statusCode >= 400)) { try { body?.close() } catch (_: Exception) { }; main.post { done(null) }; return@accept }
                    kotlin.concurrent.thread(name = "lab-card-pic") {
                        val bm = try {
                            val out = java.io.ByteArrayOutputStream(); val buf = ByteArray(16384); var n = 0
                            body.use { s -> while (out.size() < (12 shl 20)) { val k = s.read(buf); if (k < 0) break; out.write(buf, 0, k); n += k } }
                            val b = out.toByteArray()
                            val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }; android.graphics.BitmapFactory.decodeByteArray(b, 0, b.size, o)
                            var s = 1; while (o.outWidth / (s * 2) >= px * 2 && o.outHeight / (s * 2) >= px * 2) s *= 2
                            android.graphics.BitmapFactory.decodeByteArray(b, 0, b.size, android.graphics.BitmapFactory.Options().apply { inSampleSize = s })
                        } catch (_: Throwable) { null }
                        main.post { done(bm) } } },
                    { main.post { done(null) } })
        } catch (_: Exception) { done(null) }
    }
    /** R170 (probe): translate the page on screen; [from] null = what the engine detected. */
    fun translate(from: String?, to: String) {
        val t0 = SystemClock.uptimeMillis(); val src = from ?: tab.trState?.detectedLanguages?.docLangTag ?: "de"
        org.mozilla.geckoview.TranslationsController.RuntimeTranslation.checkPairDownloadSize(src, to).accept({ n -> Log.i(TAG, "translate: pack $src>$to needs ${n ?: -1} bytes") }, { e -> Log.i(TAG, "translate: size failed $e") })
        tab.session.sessionTranslation?.translate(src, to, org.mozilla.geckoview.TranslationsController.SessionTranslation.TranslationOptions.Builder().downloadModel(true).build())
            ?.accept({ Log.i(TAG, "translate: done $src>$to in ${SystemClock.uptimeMillis() - t0} ms") }, { e -> Log.i(TAG, "translate: failed $src>$to after ${SystemClock.uptimeMillis() - t0} ms: $e") })
    }
    /** R172: the language state of tab [i] (the one on screen by default), and whether it is translated now. */
    fun trInfo(i: Int = cur) = tabs.getOrNull(i)?.trState
    /** R172: a handle on the tab on screen that survives tabs moving, and where that tab is now (-1: closed). */
    fun tabKey(): Any = tab
    /** R194: whether a tab (by its [tabKey]) is still open. */
    fun hasTab(key: Any) = tabs.any { it === key }
    fun indexOfKey(k: Any?): Int = tabs.indexOf(k)
    fun tabTranslated(i: Int) = tabs.getOrNull(i)?.trState?.requestedTranslationPair != null
    fun showOriginal() { tab.session.sessionTranslation?.restoreOriginalPage()?.accept({ Log.i(TAG, "translate: original back") }, { e -> Log.i(TAG, "translate: original failed $e") }) }
    fun translateInfo() {
        org.mozilla.geckoview.TranslationsController.RuntimeTranslation.isTranslationsEngineSupported().accept({ Log.i(TAG, "translate: engine supported=$it") }, { e -> Log.i(TAG, "translate: engine check failed $e") })
        org.mozilla.geckoview.TranslationsController.RuntimeTranslation.preferredLanguages().accept({ Log.i(TAG, "translate: your languages=$it") }, { _ -> })
        org.mozilla.geckoview.TranslationsController.RuntimeTranslation.listSupportedLanguages().accept({ l -> Log.i(TAG, "translate: from ${l?.fromLanguages?.size} languages, to ${l?.toLanguages?.size}") }, { e -> Log.i(TAG, "translate: list failed $e") })
        org.mozilla.geckoview.TranslationsController.RuntimeTranslation.listModelDownloadStates().accept({ l -> Log.i(TAG, "translate: packs ${l?.filter { it.isDownloaded == true }?.map { it.language?.code }} of ${l?.size}") }, { _ -> })
    }
    /** R150: moves tab [i] one place along its own section ([step] -1 or +1). Returns where it is now. */
    fun moveTab(i: Int, step: Int): Int {
        if (i !in tabs.indices) return i
        val same = inSec(secOf(i)); val pos = same.indexOf(i)
        val j = same.getOrNull(pos + step) ?: return i
        val t = tabs[i]; tabs[i] = tabs[j]; tabs[j] = t
        if (cur == i) cur = j else if (cur == j) cur = i
        keepTabsSoon(); events.tabsChanged(); return j
    }
    /** R150: a copy of tab [i] right after it, loaded in the background. */
    fun duplicateTab(i: Int) { val t0 = tabs.getOrNull(i) ?: return; val u = tabUrl(i) ?: return
        val t = addTab(u, i + 1, private = t0.private, group = t0.group); t.want = u; t.hint = t0.title; keepTabsSoon(); events.tabsChanged() }
    /** R150: closes the other tabs in tab [i]'s section (they can be reopened from History's recently closed). */
    /** R152: returns what was kept for reopening (private tabs never are), in the order they were closed. */
    fun closeOthers(i: Int): List<Closed> { val keep = tabs.getOrNull(i) ?: return emptyList()
        val out = ArrayList<Closed>()
        tabs.filter { it !== keep && it.private == keep.private && it.group == keep.group }.forEach { t -> val n = closed.size; closeTabAt(tabs.indexOf(t)); if (closed.size > n || (closed.size == 25 && !t.private)) closed.lastOrNull()?.let { out += it } }
        keepTabsSoon(); events.tabsChanged(); return out }
    /** R154: closes the tabs at [which] (Select several in the menu). Returns what was closed, for Undo; private tabs are never kept. */
    fun closeMany(which: Collection<Int>): List<Closed> {
        val gone = which.mapNotNull { tabs.getOrNull(it) }; val out = ArrayList<Closed>()
        gone.forEach { t -> if (tabs.size <= 1) return@forEach; val n = closed.size; closeTabAt(tabs.indexOf(t)); if (closed.size > n || (closed.size == 25 && !t.private)) closed.lastOrNull()?.let { out += it } }
        keepTabsSoon(); events.tabsChanged(); if (gone.size >= 3) main.postDelayed({ engineLetGo() }, 1500L); return out
    }
    /** R152: closed tabs back in their places, last closed first, without leaving the tab you're on. They load when you go to them. */
    fun putBack(batch: List<Closed>) {
        val keep = tab
        for (c in batch.reversed()) {
            if (c !in closed) continue
            closed.remove(c)
            val t = addTab(null, c.at.coerceIn(0, tabs.size), open = false)
            t.title = c.title; t.hint = c.title; t.url = c.url; t.titleUrl = c.url; t.want = c.url; t.state = c.state; t.dead = true; t.group = c.group?.takeIf { g -> groupById(g) != null }
        }
        cur = tabs.indexOf(keep).coerceAtLeast(0); keepTabsSoon(); events.tabsChanged()
    }
    fun tabPrivate(i: Int) = tabs.getOrNull(i)?.private == true
    /** R134: tabs live in sections: private tabs, your tabs, and (R236) your own groups. LB and RB move within the one you're in.
     *  A section is named by a key: "P" private, "" Tabs, or a group's id. */
    fun inSection(private: Boolean) = inSec(if (private) "P" else "")
    fun secOf(i: Int): String = tabs.getOrNull(i)?.let { if (it.private) "P" else it.group ?: "" } ?: ""
    val curSec get() = secOf(cur)
    fun inSec(key: String) = tabs.indices.filter { secOf(it) == key }
    fun tabGroup(i: Int) = tabs.getOrNull(i)?.takeIf { !it.private }?.group
    /** R236: a handle on tab [i] that stays right when other tabs open or close (for Undo). */
    fun tabRef(i: Int): Any? = tabs.getOrNull(i)
    fun indexOfRef(r: Any?): Int = tabs.indexOf(r)

    // ---------------------------------------------------------------- R236: your own groups (R235: Emre's idea from Zen)

    private val QUIET_MS = 2500L
    /** Set just before a group opens a tab: the engine asks about its first page while it's still being made. */
    private var quietAll = 0L

    val groups = ArrayList<Groups.Group>()
    fun groupById(id: String?) = if (id == null) null else groups.firstOrNull { it.id == id }
    private fun urlOf(t: Tab) = LocalServer.realUrl(t.url?.takeUnless { it == "about:blank" && t.want != null } ?: t.want)

    fun newGroup(name: String, icon: String): Groups.Group {
        val g = Groups.Group(Groups.freshId(groups, System.currentTimeMillis()), name.trim().take(24).ifEmpty { "Group" }, icon)
        groups.add(g); keepTabsSoon(); events.tabsChanged(); return g
    }
    /** Moves tab [i] into group [gid] (null = Tabs). Returns where it was, for Undo. */
    fun moveToGroup(i: Int, gid: String?): String? {
        val t = tabs.getOrNull(i)?.takeIf { !it.private } ?: return null
        val was = t.group; t.group = gid; keepTabsSoon(); events.tabsChanged(); return was
    }
    /** "Always open [site] in" group [gid]: the rule, and every open tab of that site moves there. Returns how to undo it. */
    fun alwaysOpen(site: String, gid: String): (() -> Unit)? {
        val g = groupById(gid) ?: return null; val s = Groups.rule(site) ?: return null
        val before = groups.firstOrNull { s in it.sites }
        Groups.always(s, g, groups)
        val moved = tabs.filter { !it.private && it.group != gid && Groups.route(urlOf(it), listOf(g)) != null }.map { it to it.group }
        moved.forEach { it.first.group = gid }
        keepTabsSoon(); events.tabsChanged()
        return { g.sites.remove(s); if (before != null && before in groups && s !in before.sites) before.sites.add(s)
            moved.forEach { (t, was) -> if (t in tabs) t.group = was }; keepTabsSoon(); events.tabsChanged() }
    }
    /** The site of tab [i] always opens in its group already. */
    /** R309: the addresses of your open tabs (not private), for picking a site to add to a group. */
    /** R311: the same with each tab's title, so a video or a page can be named by what it is. */
    fun openTabs(): List<Pair<String, String>> = tabs.filter { !it.private }.mapNotNull { t -> urlOf(t)?.let { it to t.title } }.filter { it.first.startsWith("http") && !it.first.startsWith("http://127.0.0.1") }
    fun openUrls(): List<String> = tabs.filter { !it.private }.mapNotNull { urlOf(it) }.filter { it.startsWith("http") && !it.startsWith("http://127.0.0.1") }
    fun routedHere(i: Int): Boolean = tabs.getOrNull(i)?.let { t -> t.group != null && Groups.route(urlOf(t), groups)?.id == t.group } == true
    fun stopOpening(site: String, gid: String) { groupById(gid)?.sites?.remove(site); keepTabsSoon(); events.tabsChanged() }
    fun renameGroup(gid: String, name: String) { groupById(gid)?.let { it.name = name.trim().take(24).ifEmpty { it.name }; keepTabsSoon(); events.tabsChanged() } }
    fun setGroupIcon(gid: String, icon: String) { groupById(gid)?.let { it.icon = icon; keepTabsSoon(); events.tabsChanged() } }
    /** Deletes group [gid]: its tabs (and resting tabs) go back to Tabs, its sites open anywhere again. Returns how to undo it. */
    fun deleteGroup(gid: String): (() -> Unit)? {
        val g = groupById(gid) ?: return null; val at = groups.indexOf(g)
        val its = tabs.filter { it.group == gid }; its.forEach { it.group = null }
        groups.remove(g); keepTabsSoon(); events.tabsChanged()
        return { groups.add(at.coerceIn(0, groups.size), g); its.forEach { if (it in tabs) it.group = gid }; keepTabsSoon(); events.tabsChanged() }
    }
    /** R236 (R235-1 A): a page whose site always opens in a group goes there, in a tab of that group (one that already shows
     *  it, or a new one at the end of the group). The tab it came from stays as it was. */
    private fun routeTo(from: Tab, to: String, g: Groups.Group) {
        val k = LinkKey.same(to)
        quietAll = android.os.SystemClock.uptimeMillis() + QUIET_MS
        val have = tabs.firstOrNull { it.group == g.id && !it.private && LinkKey.same(urlOf(it)) == k }
        // made empty first and loaded after: the engine asks about the page at once, and by then the tab must already be in its group
        val t = have ?: addTab(to, (inSec(g.id).lastOrNull() ?: (tabs.size - 1)) + 1, group = g.id).also { it.want = to; it.opener = from
            it.quietUntil = android.os.SystemClock.uptimeMillis() + QUIET_MS }
        show(tabs.indexOf(t)); events.leaving(); events.pageStarted(); events.tabsChanged(); keepTabsSoon()
        Log.i(TAG, "group: ${site(to)} went to ${g.name}${if (have != null) " (already open)" else ""}")
        events.routed(g.name, to) {
            if (have == null && t in tabs && tabs.size > 1) closeTabAt(tabs.indexOf(t), remember = false)
            if (from in tabs) { from.skipOnce = to; show(tabs.indexOf(from)); from.session.loadUri(to); events.pageStarted() }
        }
    }
    fun switchWithin(step: Int): Boolean {
        val same = inSec(curSec); if (same.size <= 1) return false
        val pos = same.indexOf(cur); show(same[(pos + step + same.size) % same.size]); events.pageStarted(); return true
    }
    /**
     * Closes a whole section and returns what was closed (your tabs can come back; private ones are forgotten).
     * R135: your tabs always leave a fresh start page behind, so you stay in your tabs and never land in a private one
     * by surprise. Private tabs leave nothing behind unless they were the only tabs.
     */
    fun closeSection(private: Boolean, fallback: String): List<Closed> {
        val gone = inSection(private); if (gone.isEmpty()) return emptyList()
        val stay = if (!private || gone.size == tabs.size) addTab(fallback, tabs.size).also { it.want = fallback }
                   else tabs[tabs.indices.first { !tabs[it].private }]
        show(tabs.indexOf(stay)); events.pageStarted()
        val out = ArrayList<Closed>()
        for (i in gone.sortedDescending()) { val before = closed.lastOrNull(); closeTabAt(i, remember = !private); closed.lastOrNull()?.takeIf { it !== before }?.let { out.add(it) } }
        return out.reversed()          // in their old order, left to right
    }
    /** R135: brings back a whole closed section in its old order; the start page that stood in for them goes. */
    fun reopenAll(batch: List<Closed>) {
        val stand = tab.takeIf { (it.url ?: it.want ?: "start.html").let { u -> u.contains("start.html") || u == "about:blank" } }
        for (c in batch) if (c in closed) reopen(c)
        if (stand != null && tabs.size > 1) { val i = tabs.indexOf(stand); if (i >= 0) closeTabAt(i, remember = false) }
        batch.firstOrNull()?.let { f -> tabs.indexOfFirst { it.url == f.url }.takeIf { it >= 0 }?.let { show(it); events.pageStarted() } }
    }
    override fun closeTab(): Boolean = closeTabAt(cur)
    /** Closes any tab, not only the one on screen. The last tab can't close: the app turns it into a fresh start page instead. */
    /** R125: the only tab is about to become a start page: what it showed is kept, so it can come back like any closed tab. */
    fun keepCurrent() { val t = tab; closed.add(Closed(t.url, t.title, t.state, cur)); if (closed.size > 25) closed.removeAt(0) }

    fun closeTabAt(i: Int, remember: Boolean = true): Boolean {
        if (tabs.size <= 1 || i !in tabs.indices) return false
        lift()
        // a private tab is never kept for reopening: that's the point of it (R131)
        // R232: a tab closed in reader view is kept as its article (the reader page's address doesn't outlive a restart)
        if (remember && !tabs[i].private) tabs[i].let { t -> val rd = LocalServer.isReader(t.url)
            closed.add(Closed(LocalServer.realUrl(t.url), t.title, if (rd) null else t.state, i, t.group)); if (closed.size > 25) closed.removeAt(0) }
        if (i == cur) {
            val t = tabs.removeAt(i)
            gv.releaseSession(); t.session.close()
            // R163: a tab opened from another (a link, a VirusTotal check) goes back to that tab when it closes, not to its neighbour
            val back = t.opener?.let { tabs.indexOf(it) }?.takeIf { it >= 0 }
            tabs.forEach { if (it.opener === t) it.opener = null }
            show(back ?: cur.coerceAtMost(tabs.size - 1)); events.pageStarted()
        } else {
            val t = tabs.removeAt(i); t.session.close()
            tabs.forEach { if (it.opener === t) it.opener = null }
            if (i < cur) cur--
        }
        events.tabsChanged(); keepTabsSoon()
        return true
    }
    /** R106: brings back the last closed tab (or [which]) where it was, with its back and forward pages, and shows it. */
    fun reopen(which: Closed? = closed.lastOrNull()): Boolean {
        val c = which ?: return false
        closed.remove(c)
        val t = addTab(null, c.at)
        c.url?.let { ytUa(t, it) }
        if (c.state != null) t.session.restoreState(c.state) else c.url?.let { t.session.loadUri(it) }
        t.title = c.title; t.url = c.url; t.titleUrl = c.url; t.want = c.url; t.group = c.group?.takeIf { g -> groupById(g) != null }
        show(tabs.indexOf(t)); events.pageStarted(); events.tabsChanged()
        return true
    }
    // ---------------------------------------------------------------- R234: tabs that tidy themselves

    /** Test only (R234): tab [i] looks untouched since a year ago. */
    fun ageTab(i: Int) { tabs.getOrNull(i)?.let { it.usedAt = System.currentTimeMillis() - 365L * 24 * 60 * 60 * 1000 } }
    fun tabKept(i: Int) = tabs.getOrNull(i)?.kept == true
    fun setKept(i: Int, on: Boolean) { tabs.getOrNull(i)?.let { it.kept = on; keepTabsSoon() } }

    /** Moves every tab you haven't opened for [paceMs] to Resting (see [Rest.due]) and returns them, newest-used first. */
    fun tidy(paceMs: Long, now: Long = System.currentTimeMillis()): List<Resting> {
        if (!restored) return emptyList()
        val out = ArrayList<Resting>()
        for (i in tabs.indices.reversed()) {
            val t = tabs[i]; val u = LocalServer.realUrl(t.url?.takeUnless { it == "about:blank" && t.want != null } ?: t.want)
            val start = u == null || isStartUrl(u) || u == "about:blank"
            if (!Rest.due(Rest.Seen(t.usedAt, t.private, i == cur, t.kept, t.playing, t.typed, start), now, paceMs)) continue
            if (tabs.count { !it.private } <= 1) break
            val r = Resting(u!!, t.title.ifEmpty { t.hint }, if (LocalServer.isReader(t.url)) null else t.state, t.usedAt, now, i, t.group)
            if (closeTabAt(i, remember = false)) out.add(r)
        }
        out.sortByDescending { it.usedAt }
        resting.addAll(0, out); if (out.isNotEmpty()) { keepTabsSoon(); events.tabsChanged() }
        return out
    }

    /** Brings a resting tab back into Tabs as it was. [show]: and puts it on screen. */
    fun wakeResting(r: Resting, show: Boolean = true, at: Int = -1): Int {
        if (!resting.remove(r)) return -1
        val t = addTab(null, if (at >= 0) at else tabs.size, open = false)
        t.title = r.title; t.hint = r.title; t.titleUrl = r.url; t.want = r.url; t.url = r.url; t.state = r.state; t.dead = true
        t.group = r.group?.takeIf { groupById(it) != null }
        val i = tabs.indexOf(t)
        if (show) { show(i); events.pageStarted() }
        events.tabsChanged(); keepTabsSoon()
        return i
    }

    /** Undo: the tabs that just moved go back where they were, without leaving the tab you're on. */
    fun undoRest(batch: List<Resting>) { val on = tab; batch.sortedBy { it.at }.forEach { wakeResting(it, show = false, at = it.at) }; cur = tabs.indexOf(on).coerceAtLeast(0) }

    /** Closes a resting tab: it goes to Recently closed (and stays in History), like any tab you close. */
    fun closeResting(r: Resting): Closed? {
        if (!resting.remove(r)) return null
        val c = Closed(r.url, r.title, r.state, tabs.size); closed.add(c); if (closed.size > 25) closed.removeAt(0)
        events.tabsChanged(); keepTabsSoon(); return c
    }
    fun unclose(c: Closed, r: Resting, at: Int) { if (closed.remove(c)) { resting.add(at.coerceIn(0, resting.size), r); events.tabsChanged(); keepTabsSoon() } }

    override fun switchTab(step: Int): Boolean {
        if (tabs.size <= 1) return false
        show((cur + step + tabs.size) % tabs.size); events.pageStarted(); return true
    }

    // ---------------------------------------------------------------- the add-on's line into each page

    private fun attach(t: Tab) {
        val ext = steering ?: return
        t.session.webExtensionController.setMessageDelegate(ext, object : WebExtension.MessageDelegate {
            override fun onConnect(port: WebExtension.Port) {
                t.port = port
                tellDark(t, port, live = false)
                port.setDelegate(object : WebExtension.PortDelegate {
                    override fun onPortMessage(message: Any, port: WebExtension.Port) { onMessage(t, message as? JSONObject ?: return) }
                    override fun onDisconnect(port: WebExtension.Port) { if (t.port === port) t.port = null }
                })
            }
        }, "browserlab")
    }

    private fun onMessage(t: Tab, o: JSONObject) {
        if (o.has("id")) { val cb = waiting.remove(o.getInt("id")); cb?.invoke(if (o.isNull("r")) null else o.optString("r")); return }
        o.optString("dkl").takeIf { it.isNotEmpty() }?.let { Log.i(TAG, "dark $it"); return }
        o.optString("ytl").takeIf { it.isNotEmpty() }?.let { Log.i(TAG, "youtube: $it"); return }      // R313
        if (o.has("dkv")) { t.darkVeil = o.optInt("dkv") == 1; return }
        o.optString("dks").takeIf { it.isNotEmpty() }?.let { t.darkBy = it; Log.i(TAG, "dark by $it"); return }
        if (o.has("quiet")) { if (t === tab) main.post { events.quietFrame() }; return }      // R321
        if (o.has("typed")) { t.typed = true; return }
        if (o.has("sq")) { if (t === tab) main.post { events.startTyping(if (o.isNull("sq")) null else o.optString("sq")) }; return }
        o.optJSONObject("size")?.let { sizeFrom(t, it) }
        if (o.optInt("cmp") == 1) { kept(popups = 1); Log.i(TAG, "cookie pop-up kept out of sight on ${t.url?.take(60)}") }
        // R223: a site's snips and colour fixes: a copy for backups, and the copy back into a site that has none
        o.optJSONObject("keep")?.let { k -> if (!t.private) SiteKeep.changed(context, k.optString("o"), k.optString("k"), if (k.isNull("v")) null else k.optString("v")); return }
        o.optJSONObject("keepAsk")?.let { k -> if (t.private) return
            SiteKeep.answer(context, k.optString("o"), k.optJSONObject("now") ?: JSONObject())?.let { give -> try { t.port?.postMessage(JSONObject().put("keepSet", give).put("o", k.optString("o"))) } catch (_: Exception) { } }
            return }
        o.optJSONArray("m")?.let { m -> if (t === tab) events.linkMoved(m.getInt(0), m.getInt(1), m.getDouble(2), m.getDouble(3), m.getDouble(4), m.getDouble(5)) }
    }

    private fun sizeFrom(t: Tab, s: JSONObject) {
        t.dw = s.optDouble("dw", 0.0).toFloat(); t.dh = s.optDouble("dh", 0.0).toFloat()
        // R304 (Emre's "hung up" scrolling, found on the Odin): a page loaded again in a tab that had been scrolled kept the old
        // place, because the engine only says where a page is when it moves. Thimble then thought it was already at the end and
        // the stick did nothing. The page's own word on where it is now counts, unless Thimble is moving it this very moment.
        if (s.has("pt") && !(t === tab && SystemClock.uptimeMillis() < ownUntil)) { t.sx = s.optDouble("pl", 0.0).roundToInt(); t.sy = s.optDouble("pt", 0.0).roundToInt() }
        t.vw = s.optDouble("vw", 0.0).toFloat(); t.vh = s.optDouble("vh", 0.0).toFloat()
    }

    override fun call(name: String, args: String, answer: ((String?) -> Unit)?) = call(name, args, 1500L, answer)
    /** R251: [wait] how long an answer may take before it counts as none (a file's size over the network takes longer). */
    fun call(name: String, args: String, wait: Long, answer: ((String?) -> Unit)?) {
        val port = tab.port
        if (port == null) { if (name.startsWith("MARK") || name == "MEDIA_INFO") Log.i(TAG, "call $name: no port"); answer?.invoke(null); return }
        val o = JSONObject().put("f", name).put("a", JSONArray("[$args]"))
        if (answer != null) {
            val id = nextId++; o.put("id", id); waiting[id] = answer
            main.postDelayed({ waiting.remove(id)?.invoke(null) }, wait)      // a page that never answers mustn't block the next reading
        }
        try { port.postMessage(o) } catch (e: Exception) { if (name.startsWith("MARK") || name == "MEDIA_INFO") Log.i(TAG, "call $name failed: $e"); if (answer != null) waiting.remove(o.optInt("id"))?.invoke(null) }
    }

    override fun learnSize(scale: Float, o: JSONObject) { this.scale = scale; o.optJSONObject("size")?.let { sizeFrom(tab, it) } }

    // ---------------------------------------------------------------- scrolling

    // The engine reports scrolling a little later than it happens. While we are the ones scrolling, our own number is the true one.
    // The engine counts in page units (CSS pixels); the steering counts in screen pixels. One page unit is `css` screen pixels.
    private val density = context.resources.displayMetrics.density
    private val css get() = if (scale > 0f) scale else density
    override val scrollX get() = if (SystemClock.uptimeMillis() < ownUntil) ownX else (tab.sx * css).roundToInt()
    override val scrollY get() = if (SystemClock.uptimeMillis() < ownUntil) ownY else (tab.sy * css).roundToInt()
    // what the screen shows right now: the compositor's position, so the frame is drawn where the page really is
    // While we scroll, the engine shows each step a few frames after it was asked for. The frame is drawn at the step the
    // screen is showing now (the one asked for `lag` frames ago), so it stays on its link instead of running ahead.
    var lag = 0
    private val histX = IntArray(8); private val histY = IntArray(8); private var histN = 0
    override val drawX get() = if (SystemClock.uptimeMillis() < ownUntil && histN > 0) histX[(histN - 1 - lag.coerceAtMost(histN - 1)).mod(8)].toFloat()
        else if (tab.cz > 0f && tab.compSeen) tab.cx * tab.cz else scrollX.toFloat()
    override val drawY get() = if (SystemClock.uptimeMillis() < ownUntil && histN > 0) histY[(histN - 1 - lag.coerceAtMost(histN - 1)).mod(8)].toFloat()
        else if (tab.cz > 0f && tab.compSeen) tab.cy * tab.cz else scrollY.toFloat()
    /** Called once a frame by the screen, so the history has one entry per frame even when the page stood still. */
    override fun frame() {
        // a resting finger holds the page still; it is taken away (without a flick) once the stick has rested a few frames
        idleFrames = if (movedThisFrame) 0 else idleFrames + 1
        if (fingerDown && idleFrames >= 3) lift()
        movedThisFrame = false
        if (SystemClock.uptimeMillis() < ownUntil) { histX[histN % 8] = scrollX; histY[histN % 8] = scrollY; histN++ } else histN = 0 }
    override fun maxScrollX() = if (scale <= 0f || tab.vw <= 0f) 0 else max(0, ((tab.dw - tab.vw) * scale).roundToInt())
    override fun maxScrollY() = if (scale <= 0f || tab.vh <= 0f) 0 else max(0, ((tab.dh - tab.vh) * scale).roundToInt())
    /** R303 (Emre: on a wallpaper site "sometimes the scrolling doesn't really work. It kind of like gets hung up"): the page only
     *  said how long it was when it scrolled, resized or loaded, so a page that grew at the bottom (pictures arriving, more
     *  results added) kept its old end and the stick stopped there. A push at the end asks again, at most five times a second. */
    private var sizeAskedAt = 0L
    override fun askSize() { val n = SystemClock.uptimeMillis(); if (n - sizeAskedAt < 200L) return; sizeAskedAt = n; call("SIZE", "", null) }
    // Steady scrolling moves the page the way a finger would: the engine's scrolling then runs beside the page's own work,
    // every frame, even on heavy pages. Asking the page itself to scroll (as build 11 did) waits for the page and stutters.
    // Big jumps (top, bottom) still go straight there.
    private var fingerSession: GeckoSession? = null
    private var fingerDown = false; private var fx = 0f; private var fy = 0f; private var fingerAt = 0L
    private var movedThisFrame = false; private var idleFrames = 0
    var useFinger = true
    /** R137 test: Firefox's own smooth scrolling is given each step and animates it on its own, frame by frame. */
    var useGlide = false
    /** R120: jumps (top, end, a mark) go to the exact place: a finger put down for them loses its first few pixels to touch slop. */
    var exact = false
    var fingerHomeX = -1f; var fingerHomeY = -1f      // where on screen the finger goes down: over the page, not over a list in it
    override fun scrollTo(x: Int, y: Int) = scrollToF(x.toFloat(), y.toFloat())
    /** R263: where our own last step put the page, to the fraction of a pixel. */
    private var ownXf = 0f; private var ownYf = 0f
    /** R263: steps as exact as the stick asks for. Rounding each one to whole pixels moved a slow scroll 2, 2, 3, 2 px a frame
     *  (a faint shimmer, measured: 99 uneven frames in 3 s on the Guardian at a gentle push); a finger can move by part of a pixel. */
    override fun scrollToF(x: Float, y: Float) {
        val recent = SystemClock.uptimeMillis() < ownUntil
        val dx = x - (if (recent) ownXf else scrollX.toFloat()); val dy = y - (if (recent) ownYf else scrollY.toFloat())
        ownXf = x; ownYf = y; ownX = x.roundToInt(); ownY = y.roundToInt(); ownUntil = SystemClock.uptimeMillis() + 250; calls++
        if (useGlide && !exact && abs(dx) <= 300f && abs(dy) <= 300f) {
            lift()
            tab.session.panZoomController.scrollBy(ScreenLength.fromPixels(dx / css.toDouble()), ScreenLength.fromPixels(dy / css.toDouble()), PanZoomController.SCROLL_BEHAVIOR_SMOOTH)
            return
        }
        if (!useFinger || exact || abs(dx) > 300f || abs(dy) > 300f) {
            lift()
            tab.session.panZoomController.scrollTo(ScreenLength.fromPixels(x / css.toDouble()), ScreenLength.fromPixels(y / css.toDouble()), PanZoomController.SCROLL_BEHAVIOR_AUTO)
            return
        }
        val w = gv.width.toFloat(); val h = gv.height.toFloat()
        if (w <= 0f || h <= 0f) return
        // R158 (Emre: "a tiny amount of stutter when i scroll medium speed"): the finger used to be lifted and put back in the
        // middle before it reached the screen's edge, a few times a second at medium speed, and every new grab cost the engine a
        // frame or two (measured on the Guardian: 6 grabs, 10 uneven frames in 4 s). It now slides on past the edge (the
        // engine only follows its movement), so a steady scroll is one unbroken drag; it is lifted when the stick rests.
        val far = 40f * maxOf(w, h)
        if (fingerDown && (fx - dx < -far || fx - dx > w + far || fy - dy < -far || fy - dy > h + far)) lift()
        if (!fingerDown) {
            if (movedThisFrame || idleFrames < 3) regrabs++
            fx = if (fingerHomeX in 20f..(w - 20f)) fingerHomeX else w / 2f
            fy = if (fingerHomeY in 20f..(h - 20f)) fingerHomeY else h / 2f
            fingerDown = true; fingerSession = tab.session
            finger(MotionEvent.ACTION_DOWN)
        }
        fx -= dx; fy -= dy; movedThisFrame = true
        finger(MotionEvent.ACTION_MOVE)
    }
    /** R137: the time of the display frame this move belongs to (set by the screen each frame). */
    var frameAt = 0L
    /** The same, to the nanosecond: Android's touch times only hold whole milliseconds. */
    var frameNs = 0L
    private var lastFingerT = 0L
    private var lastNs = 0L; private var lastFx = 0f; private var lastFy = 0f
    private fun finger(action: Int) {
        // R137: each move carries the time of its own display frame, not the moment it happened to be sent. The engine then
        // sees evenly spaced moves and places the page evenly on every frame at 120 Hz, instead of now and then missing one
        // and jumping two (measured: about 8 skips a second before).
        val now = SystemClock.uptimeMillis()
        var t = if (frameAt > 0L && now - frameAt in 0L..40L) frameAt else now
        if (t < lastFingerT) t = lastFingerT
        if (action == MotionEvent.ACTION_DOWN) { fingerAt = t }
        // R137: the move is stamped to the whole millisecond, but belongs to the frame's exact moment. Its position is moved
        // back along the finger's path by that sliver, so time and place agree and the engine spaces the frames evenly.
        var ex = fx; var ey = fy
        if (action == MotionEvent.ACTION_MOVE && t == frameAt && frameNs > 0L && lastNs > 0L && frameNs > lastNs) {
            val frac = (frameNs - frameAt * 1_000_000L).toFloat(); val span = (frameNs - lastNs).toFloat()
            if (frac in 0f..1_000_000f && span < 50_000_000f) { ex = fx - (fx - lastFx) * frac / span; ey = fy - (fy - lastFy) * frac / span }
        }
        if (action == MotionEvent.ACTION_MOVE || action == MotionEvent.ACTION_DOWN) { lastNs = if (t == frameAt) frameNs else 0L; lastFx = fx; lastFy = fy }
        lastFingerT = t
        val ev = MotionEvent.obtain(fingerAt, t, action, ex, ey, 0)
        ev.source = android.view.InputDevice.SOURCE_TOUCHSCREEN
        (fingerSession ?: tab.session).panZoomController.onTouchEvent(ev)
        ev.recycle()
    }
    /** Takes the finger away without a flick, so the page stops exactly where it is. */
    private fun lift() { if (fingerDown) { finger(MotionEvent.ACTION_CANCEL); fingerDown = false; fingerSession = null } }
    override fun release() = lift()
    /** A mouse resting over a video wakes its buttons, the way moving a mouse over it does on a computer. */
    override fun hover(x: Float, y: Float) {
        val pp = MotionEvent.PointerProperties().apply { id = 0; toolType = MotionEvent.TOOL_TYPE_MOUSE }
        val pc = MotionEvent.PointerCoords().apply { this.x = x; this.y = y }
        val t = SystemClock.uptimeMillis()
        val ev = MotionEvent.obtain(t, t, MotionEvent.ACTION_HOVER_MOVE, 1, arrayOf(pp), arrayOf(pc), 0, 0, 1f, 1f, 0, 0, android.view.InputDevice.SOURCE_MOUSE, 0)
        try { tab.session.panZoomController.onMouseEvent(ev) } catch (_: Exception) { }
        ev.recycle()
    }
    /** The engine's own scroll number, for checking our sums against it. */
    val reported get() = "${tab.sx},${tab.sy}"

    // ---------------------------------------------------------------- the rest

    override val view get() = gv
    override val url: String? get() = tab.url
    override fun load(u: String) { tab.session.loadUri(u) }
    override fun canGoBack() = tab.canBack
    override fun canGoForward() = tab.canForward
    override fun goBack() = tab.session.goBack()
    /** R244: one of Thimble's own "didn't open" or "kept out" pages is on show (the steering add-on can't run on those). */
    fun errorShown(): Boolean = url?.let { it in failed || keptOut[it] != null || (errPreview && it.startsWith("data:text/html")) } == true
    private var errPreview = false      // test only (R325): the preview page counts as the real one
    /** R308: Thread the needle, Thimble's own little game page (it takes A and B itself, like the "didn't open" page). */
    fun gameShown(): Boolean = url?.let { it.startsWith("http://127.0.0.1:") && it.contains("/game.html") } == true
    /** The main button of that page, for a press that can't reach it: try again, or leave a page that was kept out. */
    fun errorAct() { val u = url ?: return; if (keptOut[u] != null || failed[u] == "cert") { if (canGoBack()) goBack() } else { failed.remove(u); failedTries.remove(u); reopenIn(tab, u) } }
    /** R247, test only: the "didn't open" page for [kind] and [net], in the tab on screen, for the Guardian's address. */
    fun errorPreview(kind: String, net: String, tries: Int) {
        val page = try { context.assets.open("error.html").bufferedReader().readText() } catch (_: Exception) { return }
            .replace("__K__", kind).replace("__N__", net).replace("__R__", tries.toString()).replace("__M__", "0").replace("__U__", org.json.JSONObject.quote("https://www.theguardian.com/international"))
        val d = "data:text/html;charset=utf-8;base64," + android.util.Base64.encodeToString(page.toByteArray(), android.util.Base64.NO_WRAP)
        errPreview = true      // R325: so the buttons take the D-pad and A, as on the real page
        tab.session.loadUri(d)
    }
    /** R247: whether the page shown failed for want of a connection (then X opens the Wi-Fi settings). */
    fun errorNet(): String? = url?.let { u -> failedNet[u]?.takeIf { failed.containsKey(u) && it != "ok" && it != "?" } }
    override fun goForward(): Boolean { if (!tab.canForward) return false; tab.session.goForward(); return true }
    override fun reload() { reloadedAt = SystemClock.uptimeMillis(); tab.session.reload() }
    override fun touch(ev: MotionEvent) { gv.dispatchTouchEvent(ev) }
    override fun key(ev: KeyEvent) { gv.dispatchKeyEvent(ev) }
    override fun resume() { tab.session.setActive(true) }
    override fun pause() { lift(); tab.session.setActive(false); keepTabs() }
    /**
     * R244 (launch audit): Android may take the screen down and build it again (a system setting changed, memory ran short).
     * A page still loading would then report to a browser that no longer had any tabs, and Thimble stopped with an error.
     * Each tab is told to stop reporting before it is closed.
     */
    override fun destroy() {
        try { context.getSystemService(android.net.ConnectivityManager::class.java)?.unregisterNetworkCallback(netWatch) } catch (_: Exception) { }
        gv.releaseSession()
        tabs.forEach { t -> val s = t.session
            try { s.setNavigationDelegate(null); s.setProgressDelegate(null); s.setScrollDelegate(null); s.setCompositorScrollDelegate(null); s.setContentDelegate(null)
                s.promptDelegate = null; s.permissionDelegate = null; s.contentBlockingDelegate = null; s.mediaSessionDelegate = null; s.selectionActionDelegate = null
                s.translationsSessionDelegate = null } catch (_: Exception) { }
            try { s.close() } catch (_: Exception) { } }
        tabs.clear()
    }

    fun start(u: String) { show(0); tab.session.loadUri(u) }

    // ---------------------------------------------------------------- R149: your tabs come back after a restart

    /** R150: when the last download started. Pressing a download link makes the engine say the page "finished" again,
     *  which must not count as opening the page (it sent a marked page to its mark). */
    @Volatile var downloadStartedAt = 0L
    private val tabPrefs by lazy { context.getSharedPreferences("tabs", Context.MODE_PRIVATE) }
    /** R366: "Forget history each time Thimble starts" also forgets the tabs you closed (they were history by another name). */
    fun forgetClosed() { closed.clear(); try { tabPrefs.edit().putString("closed", "[]").apply() } catch (_: Exception) { } }
    /** R150: whether this launch will open on a web page (not a start page), so the launch cover can be plain graphite. */
    /** R153: the address of the tab Thimble will open on (Where I left off), or null. */
    fun resumeUrl(): String? = try {
        val a = JSONArray(tabPrefs.getString("list", "[]")); if (a.length() == 0) null
        else a.getJSONObject(tabPrefs.getInt("cur", 0).coerceIn(0, a.length() - 1)).optString("u").takeIf { it.isNotEmpty() && it != "start" }
    } catch (_: Exception) { null }
    fun resumesOnPage(): Boolean = try {
        val a = JSONArray(tabPrefs.getString("list", "[]")); if (a.length() == 0) false
        else a.getJSONObject(tabPrefs.getInt("cur", 0).coerceIn(0, a.length() - 1)).optString("u").let { it.isNotEmpty() && it != "start" }
    } catch (_: Exception) { false }
    private val keepTabsRun = Runnable { keepTabs() }
    private var restored = false
    /** R234: the saved tabs have been read back (tidying waits for this). */
    val ready get() = restored
    private fun keepTabsSoon() { if (!restored) return; main.removeCallbacks(keepTabsRun); main.postDelayed(keepTabsRun, 1500L) }
    private fun isStartUrl(u: String?) = u != null && u.startsWith("http://127.0.0.1") && u.contains("start.html")
    /** R364: Thimble's own pages (the game, the tour) are served on a port that changes each start, so a tab left on one comes back
     *  as the start page instead of an empty page (lab 533: a tab closed on the game came back blank). */
    private fun isOwnPage(u: String?) = u != null && u.startsWith("http://127.0.0.1:") && Regex("^http://127\\.0\\.0\\.1:\\d+/[a-z0-9_.-]+\\.html").containsMatchIn(u)

    /** Writes your tabs down (never private ones): the address, the name, and the engine's own record of its pages and place.
     *  A start page is kept as "start" (its address changes every launch). */
    fun keepTabs() {
        if (!restored || Backup.frozen) return          // R222: never over a restore that's about to restart Thimble
        main.removeCallbacks(keepTabsRun)
        val own = tabs.filter { !it.private }.take(100)
        val a = JSONArray()
        own.forEach { t ->
            val u = LocalServer.realUrl(t.url?.takeUnless { it == "about:blank" && t.want != null } ?: t.want)
            val reader = LocalServer.isReader(t.url)       // R231: a tab in reader view comes back as its article
            val o = JSONObject().put("u", if (isStartUrl(u) || isOwnPage(u)) "start" else (u ?: "start")).put("t", t.title.ifEmpty { t.hint }).put("a", t.usedAt)
            if (t.kept) o.put("k", 1)
            t.group?.let { o.put("gr", it) }
            if (!isStartUrl(u) && !isOwnPage(u) && !reader) t.state?.let { st -> try { o.put("s", st.toString()) } catch (_: Exception) { } }
            a.put(o)
        }
        val curOwn = own.indexOf(tab).let { if (it >= 0) it else own.size - 1 }
        // R152: Recently closed survives a restart too (an update restarts Thimble; it used to forget them)
        val c = JSONArray(); closed.takeLast(25).forEach { k -> val o = JSONObject().put("u", k.url ?: "").put("t", k.title).put("a", k.at); k.group?.let { o.put("gr", it) }
            k.state?.let { st -> try { o.put("s", st.toString()) } catch (_: Exception) { } }; c.put(o) }
        // R234: Resting is kept in full (nothing in it is ever dropped); only the newest 100 keep their back and forward pages
        val r = JSONArray(); resting.forEachIndexed { n, k -> val o = JSONObject().put("u", k.url).put("t", k.title).put("a", k.usedAt).put("r", k.restedAt).put("i", k.at); k.group?.let { o.put("gr", it) }
            if (n < 100) k.state?.let { st -> try { o.put("s", st.toString()) } catch (_: Exception) { } }; r.put(o) }
        tabPrefs.edit().putString("list", a.toString()).putInt("cur", curOwn).putString("closed", c.toString()).putString("resting", r.toString()).putString("groups", Groups.save(groups)).apply()
    }

    /**
     * Opens Thimble's tabs as you left them. [resume]: the tab you were on opens (Where I left off); otherwise a new start page
     * opens and your tabs wait behind it. Only the tab on show loads; the others load when you go to them, so a start with
     * 25 tabs is as quick as with one. [start] is this launch's start page address.
     */
    fun startWithTabs(start: String, resume: Boolean) {
        val saved = try { JSONArray(tabPrefs.getString("list", "[]")) } catch (_: Exception) { JSONArray() }
        try { val c = JSONArray(tabPrefs.getString("closed", "[]")); closed.clear()
            for (k in 0 until c.length()) { val o = c.getJSONObject(k); val u = o.optString("u").takeIf { it.isNotEmpty() } ?: continue
                closed.add(Closed(u, o.optString("t"), o.optString("s").takeIf { it.isNotEmpty() }?.let { try { GeckoSession.SessionState.fromString(it) } catch (_: Exception) { null } }, o.optInt("a"), o.optString("gr").takeIf { it.isNotEmpty() })) } } catch (_: Exception) { }
        groups.clear(); groups.addAll(Groups.load(tabPrefs.getString("groups", "")))
        try { val r = JSONArray(tabPrefs.getString("resting", "[]")); resting.clear()
            for (k in 0 until r.length()) { val o = r.getJSONObject(k); val u = o.optString("u").takeIf { it.isNotEmpty() } ?: continue
                resting.add(Resting(u, o.optString("t"), o.optString("s").takeIf { it.isNotEmpty() }?.let { try { GeckoSession.SessionState.fromString(it) } catch (_: Exception) { null } },
                    o.optLong("a"), o.optLong("r"), o.optInt("i"), o.optString("gr").takeIf { it.isNotEmpty() })) } } catch (_: Exception) { }
        restored = true
        if (saved.length() == 0) { start(start); keepTabs(); return }
        val at = tabPrefs.getInt("cur", 0).coerceIn(0, saved.length() - 1)
        val idle = (0 until saved.length()).filter { k -> saved.getJSONObject(k).optString("u").let { it == "start" || it.isEmpty() } }.minByOrNull { kotlin.math.abs(it - at) }
        // R153: only the tab that opens loads now. The first tab used to load too even when you were on another one, and the
        // two loads slowed each other down (measured: GitHub and Wikipedia loading side by side at every start)
        val showing = if (resume) at else idle ?: -1
        for (k in 0 until saved.length()) {
            val o = saved.getJSONObject(k)
            val u = o.optString("u").let { if (it == "start" || it.isEmpty()) start else it }
            val t = if (k == 0) tabs[0] else addTab(null, tabs.size, open = false)
            t.title = o.optString("t"); t.hint = t.title; t.want = u; t.url = u; t.titleUrl = u
            // R234: tabs saved before lab 340 have no time: they count from now, so nothing rests the moment you update
            t.usedAt = o.optLong("a", System.currentTimeMillis()).takeIf { it > 0 } ?: System.currentTimeMillis(); t.kept = o.optInt("k") == 1
            t.group = o.optString("gr").takeIf { it.isNotEmpty() && groupById(it) != null }
            t.state = if (u == start) null else o.optString("s").takeIf { it.isNotEmpty() }?.let { try { GeckoSession.SessionState.fromString(it) } catch (_: Exception) { null } }
            if (k == 0 && showing == 0) {
                // the first tab already has its engine session: it is filled in now, the rest wake when shown (R124's dead tabs)
                val st = t.state
                mark(if (st != null) "first tab restored from its saved state" else "first tab loading")
                ytUa(t, u)
                if (st != null) t.session.restoreState(st) else t.session.loadUri(u)
            } else t.dead = true
        }
        // R151: Start page: a start page you already have open is used again (they never pile up, one more each time Thimble
        // opens); otherwise a new one sits right after the tab you were on, like any new tab, so LB takes you back to it
        mark("tabs read back")
        if (resume) show(at) else if (idle != null) show(idle) else { val t = addTab(start, at + 1); t.want = start; show(tabs.indexOf(t)) }
        events.tabsChanged(); events.pageStarted()
        Log.i(TAG, "tabs back: ${saved.length()} (on ${if (resume) "tab ${at + 1}" else "a new start page"})")
        keepTabsSoon()
    }

    // ---------------------------------------------------------------- the other add-ons: cookie banners away, dark pages

    var cookies = "not checked"; private set
    /** The add-ons Thimble installs for itself, by id, as the engine last reported them (R112: all three can be switched in Page tools). */
    private val addOns = HashMap<String, WebExtension>()
    private fun isOn(id: String) = addOns[id]?.metaData?.enabled == true
    /** R141: dark pages are Thimble's own now (Dark Reader's engine inside Thimble's add-on); the store add-on stays switched off. */
    /** Sites set to "its own colours" (Page tools → This site). */
    var ownColours: (String) -> Boolean = { false }
    private fun tellDark(t: Tab, port: WebExtension.Port, live: Boolean) {
        val url = t.loadingUrl ?: t.url
        val host = try { Uri.parse(url ?: "").host?.removePrefix("www.") ?: "" } catch (_: Exception) { "" }
        val o = JSONObject().put("on", darkOn).put("own", host.isNotEmpty() && ownColours(host)).put("live", live).put("ck", cookiesHidden)
        if (darkOn) DarkFixes.forUrl(url)?.let { o.put("fix", it) }
        try { port.postMessage(JSONObject().put("dk", o)) } catch (_: Exception) { }
    }
    val blockerOn get() = isOn(UBLOCK_ID)
    val cookiesOn get() = isOn(COOKIES_ID)
    val blockerReady get() = UBLOCK_ID in addOns
    fun addOnVersion(which: Int): String? = addOns[when (which) { 0 -> UBLOCK_ID; 1 -> COOKIES_ID; else -> DARK_ID }]?.metaData?.version
    val cookiesReady get() = COOKIES_ID in addOns

    /** R128: Firefox keeps add-ons out of private tabs unless the app lets them in. Thimble's add-ons protect you
     *  (ads, trackers, cookie pop-ups) or only change how a page looks, so they run in private tabs too. */
    private fun letIntoPrivate(rt: GeckoRuntime, ext: WebExtension, id: String) {
        if (ext.metaData.allowedInPrivateBrowsing) return
        rt.webExtensionController.setAllowedInPrivateBrowsing(ext, true).accept({ e -> if (e != null) addOns[id] = e; Log.i(TAG, "$id allowed in private tabs") },
            { e -> Log.w(TAG, "$id private tabs: $e") })
    }

    private fun ensureAddOn(rt: GeckoRuntime, id: String, url: String, said: (String) -> Unit) {
        rt.webExtensionController.list().accept({ list ->
            val have = list?.firstOrNull { it.id == id }
            if (have != null) { addOns[id] = have; letIntoPrivate(rt, have, id); said(if (have.metaData.enabled) "on" else "off"); updateLater(rt, have, id); return@accept }
            said("installing")
            rt.webExtensionController.install(url).accept({ ext ->
                if (ext != null) { addOns[id] = ext; letIntoPrivate(rt, ext, id) }
                said("on"); main.post { events.tabsChanged() }
            }, { e -> said("failed"); Log.w(TAG, "$id install failed: $e") })
        }, { e -> said("unknown"); Log.w(TAG, "add-on list failed: $e") })
    }

    /**
     * R269 (plugin check): an add-on installed from Mozilla's add-on site stayed at the version it came with for good. Once a
     * week, a minute after Thimble starts (never while it is opening), it asks Mozilla for a newer one, as Firefox does.
     * An update that wants more permissions than before is turned down by the engine (no one is asked), so nothing grows quietly.
     */
    private fun updateLater(rt: GeckoRuntime, ext: org.mozilla.geckoview.WebExtension, id: String) {
        val p = context.getSharedPreferences("addons", Context.MODE_PRIVATE)
        if (System.currentTimeMillis() - p.getLong("checked:$id", 0L) < 7 * 86_400_000L) return
        main.postDelayed({
            rt.webExtensionController.update(ext).accept({ fresh ->
                p.edit().putLong("checked:$id", System.currentTimeMillis()).apply()
                if (fresh != null) { addOns[id] = fresh; letIntoPrivate(rt, fresh, id); if (id == UBLOCK_ID) uBlock = "on (${fresh.metaData.version})" }
                Log.i(TAG, "add-on update $id: ${fresh?.metaData?.version ?: "already newest"}")
            }, { e -> Log.w(TAG, "add-on update $id failed: $e") })
        }, 60_000L)
    }

    /** One site in its own colours: the page is marked so the dark pages add-on leaves it alone (it honours "darkreader-lock"). */
    fun lockDark(on: Boolean) { val port = tab.port ?: return; try { port.postMessage(JSONObject().put("lock", if (on) 1 else 0)) } catch (_: Exception) { } }
    /** The add-on's own settings page in a new tab: brightness, contrast, sepia, and how pages are darkened. */
    fun openDarkSettings(): Boolean = false

    /** Dark pages on or off for every site, at once. Turning it on darkens open pages by itself; turning it off needs each page loaded again (R112). */
    /** R141: switches at once in every open tab, no reload: each page's engine turns on or off where it is. */
    fun toggleDark(done: (Boolean) -> Unit) { setDark(!darkOn); done(darkOn) }
    fun setDark(on: Boolean) {
        darkPrefs.edit().putBoolean("engine", on).apply(); dark = if (on) "on" else "off"
        for (t in tabs) t.port?.let { tellDark(t, it, live = true) }
    }
    /** The ad blocker on or off for every site; pages are loaded again so the change shows at once. */
    fun toggleBlocker(done: (Boolean) -> Unit) = toggle(UBLOCK_ID) { on -> uBlock = if (on) "on (${addOns[UBLOCK_ID]?.metaData?.version ?: "?"})" else "off"; reloadAll(); done(on) }
    /** Cookie banners hidden or shown, for every site; pages are loaded again so the change shows at once. */
    fun toggleCookies(done: (Boolean) -> Unit) = toggle(COOKIES_ID) { on -> cookies = if (on) "on" else "off"; reloadAll(); done(on) }

    private fun toggle(id: String, done: (Boolean) -> Unit) {
        val ext = addOns[id] ?: run { done(false); return }
        val c = runtime(context).webExtensionController
        val r = if (ext.metaData.enabled) c.disable(ext, WebExtensionController.EnableSource.USER) else c.enable(ext, WebExtensionController.EnableSource.USER)
        r.accept({ e -> if (e != null) addOns[id] = e; done(isOn(id)) }, { _ -> done(isOn(id)) })
    }

    /** The page on screen is loaded again now; the other tabs when you next go to them (so nothing loads behind your back). Thimble's own pages are left alone. */
    fun reloadAllTabs() = reloadAll()
    private fun reloadAll() { tabs.forEach { it.stale = true }; freshen(tab) }
    private fun freshen(t: Tab) { if (t.stale) { t.stale = false; if (t.url?.startsWith("http://127.0.0.1") != true && t.url != null && t.url != "about:blank") { if (t === tab) reloadedAt = SystemClock.uptimeMillis(); t.session.reload() } } }
    /** R136: when the page on screen was last loaded again by a Page tools change (0 = never). */
    var reloadedAt = 0L; private set
    /** R136: a picture of the page as it is on screen now, to hold over it while it loads again. Null if it can't be taken. */
    /** R156: find on page, with Firefox's own finder: every match lit, the page dimmed a little round them. [text] null = next/previous. */
    fun find(text: String?, back: Boolean = false, got: (current: Int, total: Int) -> Unit) {
        val f = tab.session.finder
        f.displayFlags = GeckoSession.FINDER_DISPLAY_HIGHLIGHT_ALL or GeckoSession.FINDER_DISPLAY_DIM_PAGE or GeckoSession.FINDER_DISPLAY_DRAW_LINK_OUTLINE
        try { f.find(text, if (back) GeckoSession.FINDER_FIND_BACKWARDS else 0).accept({ r -> main.post { got(if (r?.found == true) r.current else 0, r?.total ?: 0) } }, { _ -> main.post { got(0, 0) } }) }
        catch (_: Exception) { got(0, 0) }
    }
    fun findClear() { try { tab.session.finder.clear() } catch (_: Exception) { } }
    /** R157: while finding, the selection handles (the drops you get from a long press) stay away: the match is only highlighted. */
    // R157b: the handles stay awake on a page once you've long-pressed there, and follow every new selection, the find's too.
    // While finding they are told not to follow (a find's selection then hides them), and the Copy bubble isn't offered.
    var finding = false; private set
    /** R243: while text is picked with the controller, the engine's own Copy bubble stays away (Thimble's bar is the one). */
    var picking = false
    fun findMode(on: Boolean) {
        finding = on
        // R158: the real name in this engine (lab 203/204 used an old name that no longer exists). 1 = handles follow a
        // selection made by the page when they're already showing (GeckoView's normal), 0 = such a selection hides them.
        try { GeckoPreferenceController.setGeckoPref("layout.accessiblecaret.script_change_update_mode", if (on) 0 else 1, GeckoPreferenceController.PREF_BRANCH_USER) } catch (_: Exception) { }
    }
    /** R252: a picture of one part of the page as it is on screen ([box]: parts of the window), [px] on its short side. */
    fun snapshotPart(box: FloatArray, px: Int, got: (android.graphics.Bitmap?) -> Unit) = snapshot { full ->
        val b = full ?: run { got(null); return@snapshot }
        val l = (box[0] * b.width).toInt().coerceIn(0, b.width - 1); val t = (box[1] * b.height).toInt().coerceIn(0, b.height - 1)
        val r = ((box[0] + box[2]) * b.width).toInt().coerceIn(l + 1, b.width); val bt = ((box[1] + box[3]) * b.height).toInt().coerceIn(t + 1, b.height)
        if (r - l < 8 || bt - t < 8) { got(null); return@snapshot }
        val crop = android.graphics.Bitmap.createBitmap(b, l, t, r - l, bt - t)
        val k = px.toFloat() / minOf(crop.width, crop.height)
        got(if (k < 1f) android.graphics.Bitmap.createScaledBitmap(crop, (crop.width * k).toInt().coerceAtLeast(1), (crop.height * k).toInt().coerceAtLeast(1), true) else crop)
    }
    fun snapshot(got: (android.graphics.Bitmap?) -> Unit) {
        try { gv.capturePixels().accept({ b -> main.post { got(b) } }, { _ -> main.post { got(null) } }) } catch (_: Exception) { got(null) }
    }

    // ---------------------------------------------------------------- R154: what Thimble has kept out, all told
    private val keptPrefs by lazy { context.getSharedPreferences("kept", Context.MODE_PRIVATE) }
    var keptTrackers = -1L; private set
    var keptPopups = -1L; private set
    private val keepCountsRun = Runnable { keptPrefs.edit().putLong("trackers", keptTrackers).putLong("popups", keptPopups).apply() }
    private fun kept(trackers: Int = 0, popups: Int = 0) {
        if (keptTrackers < 0) { keptTrackers = keptPrefs.getLong("trackers", 0L); keptPopups = keptPrefs.getLong("popups", 0L) }
        keptTrackers += trackers; keptPopups += popups
        main.removeCallbacks(keepCountsRun); main.postDelayed(keepCountsRun, 2000L)
    }
    fun keptCounts(): Pair<Long, Long> { kept(); return keptTrackers to keptPopups }
    /** R154: the cookie pop-up switch reaches the page script too, so its see-through rule follows it. */
    val cookiesHidden get() = !(COOKIES_ID in addOns) || cookiesOn

    // ---------------------------------------------------------------- uBlock Origin

    private fun checkUBlock(rt: GeckoRuntime) {
        rt.webExtensionController.list().accept({ list ->
            val have = list?.firstOrNull { it.id == UBLOCK_ID }
            mark("add-ons listed")
            if (have != null) { addOns[UBLOCK_ID] = have; letIntoPrivate(rt, have, UBLOCK_ID); uBlock = if (have.metaData.enabled) "on (${have.metaData.version})" else "off"; updateLater(rt, have, UBLOCK_ID); return@accept }
            uBlock = "installing"
            rt.webExtensionController.install(UBLOCK_URL).accept({ ext ->
                if (ext != null) { addOns[UBLOCK_ID] = ext; letIntoPrivate(rt, ext, UBLOCK_ID) }
                uBlock = "on (${ext?.metaData?.version ?: "?"})"; Log.i(TAG, "uBlock Origin installed ${ext?.metaData?.version}")
                Log.i(TAG, "uBlock Origin installed")
            }, { e -> uBlock = "failed"; Log.w(TAG, "uBlock Origin install failed: $e"); main.post { events.note("uBlock Origin didn’t install", "No internet, or the add-on site refused") } })
        }, { e -> uBlock = "unknown"; Log.w(TAG, "add-on list failed: $e") })
    }

    // ---------------------------------------------------------------- downloads

    private fun save(r: WebResponse, tag: String = "", from: Tab? = null) {
        val tidy = { if (from != null) main.post { val i = tabs.indexOf(from); if (i >= 0 && from !== tab) { closeTabAt(i, remember = false); keepTabsSoon(); events.tabsChanged() } } }
        // R169: a link that has gone (404) or a server error isn't a file: say so, and save nothing (it used to be saved as "app.apk")
        if (r.statusCode >= 400) {
            try { r.body?.close() } catch (_: Exception) { }
            events.downloadFailed(tag, "Couldn’t download that", if (r.statusCode == 404 || r.statusCode == 410) "The file isn’t there any more" else "The site answered with an error (${r.statusCode})"); tidy(); return
        }
        val body = r.body ?: run { events.downloadFailed(tag, "Couldn’t download that", "The site sent nothing"); tidy(); return }
        val disp = r.headers.entries.firstOrNull { it.key.equals("content-disposition", true) }?.value ?: ""
        val type = r.headers.entries.firstOrNull { it.key.equals("content-type", true) }?.value?.substringBefore(';')?.trim() ?: "application/octet-stream"
        val len = r.headers.entries.firstOrNull { it.key.equals("content-length", true) }?.value?.trim()?.toLongOrNull() ?: -1L
        val fromHeader = Regex("filename\\*?=(?:UTF-8'')?\"?([^\";]+)\"?", RegexOption.IGNORE_CASE).find(disp)?.groupValues?.get(1)
        val raw = fromHeader ?: Uri.parse(r.uri).lastPathSegment ?: "download"
        val name = Uri.decode(raw).replace(Regex("[\\\\/:*?\"<>|]"), "_").take(120).let { n ->
            // R247: a picture's or a video's address often has no ending (/photo?w=2400): it gets one from its kind
            if (n.contains('.') || !(type.startsWith("image/") || type.startsWith("video/"))) n
            else android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(type)?.let { "$n.$it" } ?: n }
        val mime = if (name.endsWith(".apk", true)) "application/vnd.android.package-archive" else type
        // R148: the site is the page you were on (GitHub keeps its files on githubusercontent.com), and that page is kept for "Go to the page"
        val pageUrl = url?.takeIf { it.startsWith("http") && Uri.parse(it).host.let { h -> h != null && h != "127.0.0.1" && h != "localhost" } } ?: ""      // never Thimble's own start page
        val siteHost = (if (pageUrl.isNotEmpty()) Uri.parse(pageUrl).host else Uri.parse(r.uri).host)?.removePrefix("www.")?.let { if (it.endsWith("githubusercontent.com")) "github.com" else it } ?: ""
        val d = Download(name, null, mime, len, siteHost, from = pageUrl)
        d.tag = tag
        downloads.add(0, d)
        downloadStartedAt = SystemClock.uptimeMillis()
        // R168 (Emre: "there needs to be like a loading state"): every download shows as a live note from its first byte,
        // with how far it is; the 1.5 s wait before a "Downloading" note is gone
        events.downloadStarted(d)
        thread(name = "lab-download") {
            try {
                r.setReadTimeoutMillis(60_000)
                val cv = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, name); put(MediaStore.Downloads.MIME_TYPE, mime); put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val res = context.contentResolver
                val uri = res.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv) ?: throw IllegalStateException("no place to save")
                d.uri = uri
                val cp = if (mime == "application/vnd.android.package-archive") java.io.File(context.cacheDir, "dl-${d.at}.apk") else null
                val side = try { cp?.let { java.io.FileOutputStream(it) } } catch (_: Exception) { null }
                try {
                    res.openOutputStream(uri)!!.use { out ->
                        val buf = ByteArray(64 * 1024)
                        while (true) { val n = body.read(buf); if (n < 0) break; out.write(buf, 0, n); side?.write(buf, 0, n); d.done += n }
                    }
                } finally { try { side?.close() } catch (_: Exception) { } }
                if (side != null) d.copy = cp
                res.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
                // R148: Android names a second copy "name (1).apk" when the file is published; the list shows the name it really has
                try { res.query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0)?.let { d.name = it } } } catch (_: Exception) { }
                d.finished = true
                Log.i(TAG, "download done name=$name bytes=${d.done} seconds=${"%.1f".format((SystemClock.uptimeMillis() - d.started) / 1000f)}")
                main.post {
                    keepDownloads()
                    val app = mime == "application/vnd.android.package-archive"
                    events.downloaded("Saved ${d.name}", "${d.site.ifEmpty { "Downloads" }}  ·  ${mb(d.done)}", if (app) "Install" else "Open", d) { events.openFile(d) }
                }
            } catch (e: Exception) {
                d.failed = true; Log.w(TAG, "download failed: $e")
                try { java.io.File(context.cacheDir, "dl-${d.at}.apk").delete() } catch (_: Exception) { }
                main.post { keepDownloads(); events.downloadFailed(tag.ifEmpty { "dl@${d.at}" }, "Download stopped", if (d.done > 0) "${name}  ·  the connection dropped" else name) }
            } finally { try { body.close() } catch (_: Exception) { }; tidy() }
        }
    }

    companion object {
        const val CHROME_UA = "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/142.0.0.0 Mobile Safari/537.36"
        const val CHROME_DESKTOP_UA = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/142.0.0.0 Safari/537.36"
        private val YT = Regex("(^|\\.)(youtube\\.com|youtu\\.be|youtube-nocookie\\.com)$")
        private const val TAG = "BrowserLab"
        private const val UBLOCK_ID = "uBlock0@raymondhill.net"
        private const val UBLOCK_URL = "https://addons.mozilla.org/firefox/downloads/latest/ublock-origin/latest.xpi"
        private const val COOKIES_ID = "idcac-pub@guus.ninja"
        private const val COOKIES_URL = "https://addons.mozilla.org/firefox/downloads/latest/istilldontcareaboutcookies/latest.xpi"
        private const val DARK_ID = "addon@darkreader.org"
        private const val DARK_URL = "https://addons.mozilla.org/firefox/downloads/latest/darkreader/latest.xpi"
        private var rt: GeckoRuntime? = null
        /**
         * R137: Firefox's own engine settings, read once at start. Touch resampling places the page at exactly the right spot
         * for each display frame (Thimble's stick scrolling works like a finger), so scrolling stays even at 120 Hz instead of
         * now and then holding a frame and then jumping two.
         */
        private fun engineSettings(c: Context): String {
            val f = java.io.File(c.filesDir, "thimble-engine.yaml")
            // R304 (Emre: "doesn't use up a lot of memory"): read once at start, so they must be here
            val want = "prefs:\n  android.touch_resampling.enabled: true\n" + memoryPrefs(c).entries.joinToString("") { "  ${it.key}: ${it.value}\n" } + boolPrefs.entries.joinToString("") { "  ${it.key}: ${it.value}\n" }
            try { if (!f.exists() || f.readText() != want) f.writeText(want) } catch (_: Exception) { }
            return f.absolutePath
        }
        /**
         * R304 (Emre: Thimble used 2.6 GB after a minute on Unsplash, one page 1.5 GB): the engine's own limits, sized to the device.
         * Pictures: the engine keeps decoded pictures ready to redraw, by default up to a quarter of the device's memory (2 GB
         * at most), so a page of large photos grows and grows. A thirty-second of memory, between 192 and 384 MB, still holds several
         * screens of photos; pictures further away are decoded again when you scroll back (fast on handheld chips).
         * Back: up to 3 recent pages stay ready for an instant Back (the engine picks up to 8 by itself).
         */
        fun memoryPrefs(c: Context): Map<String, Int> {
            DeviceFit.read(c)
            return mapOf("image.mem.surfacecache.max_size_kb" to DeviceFit.imageMb * 1024, "browser.sessionhistory.max_total_viewers" to DeviceFit.backPages,
                "browser.cache.disk.capacity" to DeviceFit.diskMb * 1024, "dom.quotaManager.temporaryStorage.fixedLimit" to DeviceFit.siteDataMb * 1024)
        }
        /** R305: the disk cache has a fixed size (Firefox's own grows with free space, up to 1 GB). */
        val boolPrefs = mapOf("browser.cache.disk.smart_size.enabled" to false)
        /** R327-A: Firefox Standard tracker blocking plus its lists of known fingerprinters and crypto miners. */
        const val ANTI_TRACKING = ContentBlocking.AntiTracking.DEFAULT or ContentBlocking.AntiTracking.FINGERPRINTING or ContentBlocking.AntiTracking.CRYPTOMINING
        /** Test only (R328): the last page loads, "host=ms" ("!" when it failed), read by thimble.test/loads. */
        val loadTimes = mutableListOf<String>()
        /** Test only (R154): the launch timeline. Set by the activity when it starts; each step logs how long after it came. */
        var launchT0 = 0L
        fun mark(what: String) { val t0 = launchT0; if (t0 != 0L && SystemClock.uptimeMillis() - t0 < 15000L) Log.i("BrowserLab", "launch: +${SystemClock.uptimeMillis() - t0} ms $what") }
        fun runtime(c: Context): GeckoRuntime = rt ?: GeckoRuntime.create(c.applicationContext, GeckoRuntimeSettings.Builder()
            .configFilePath(engineSettings(c.applicationContext))
            .preferredColorScheme(GeckoRuntimeSettings.COLOR_SCHEME_DARK)
            .consoleOutput(false)
            .debugLogging(false)      // R269 (privacy review): the engine's own debug logging stays off. Checked on the Odin: GeckoView still writes a few "GeckoSession: handleMessage" lines with addresses (as in Firefox itself); only a PC with USB debugging can read them
            .loginAutofillEnabled(true)
            .globalPrivacyControlEnabled(true)      // R327-A: tells every site "do not sell or share my data"
            // R327-A: Firefox's own lists for known fingerprinters and crypto miners, behind uBlock Origin; bounce trackers cleared
            .contentBlocking(ContentBlocking.Settings.Builder().antiTracking(ANTI_TRACKING)
                .bounceTrackingProtectionMode(ContentBlocking.BounceTrackingProtectionMode.BOUNCE_TRACKING_PROTECTION_MODE_ENABLED)
                // R327-A: take click-tracking tags (fbclid, gclid…) off addresses as pages open, in normal and private tabs
                .queryParameterStrippingEnabled(true).queryParameterStrippingPrivateBrowsingEnabled(true)
                .queryParameterStrippingStripList(*Addr.TRACKING.toTypedArray()).build())
            .build()).also { rt = it; it.webNotificationDelegate = Notify(c.applicationContext) }      // R260: notifications from sites you allowed

        /** "1:23 left" from how much is done, how fast. Null until there is enough to go on. */
        fun timeLeft(d: Download): String? {
            if (d.total <= 0 || d.done <= 0) return null
            val secs = (SystemClock.uptimeMillis() - d.started) / 1000f
            if (secs < 0.8f) return null
            val left = ((d.total - d.done) / (d.done / secs)).roundToInt()
            return if (left >= 60) "${left / 60}:${"%02d".format(left % 60)} left" else "$left s left"
        }
        /** R168: like GitHub and Windows count (1 MB = 1024 × 1024 bytes); whole MB from 10 MB up ("33 MB"), so it matches what the page said. */
        fun mb(b: Long): String { val m = 1_048_576.0
            return when { b >= 10 * 1_048_576L -> "${Math.round(b / m)} MB"; b >= 1_048_576L -> "%.1f MB".format(b / m); else -> "${(b / 1024).coerceAtLeast(1)} KB" } }
    }
}

/** R144: the page's own text boxes are typed into in place. A keyboard (or the voice keyboard Inlay hands over to) may
 *  otherwise open Android's full-screen typing box in landscape: the white box that flashed when voice typing started and
 *  stopped. Thimble's own fields already say no to it; this says the same for every box on a page. */
class QuietGeckoView(c: Context) : GeckoView(c) {
    /** R148: the keyboard app the last typing connection was made for, and a hook run just after each new connection. */
    var lastBy: String? = null
    var onConnect: (() -> Unit)? = null
    /** R232: buttons the app wants before the keyboard sees them (picking a suggestion while typing in the start page box). */
    var preIme: ((KeyEvent) -> Boolean)? = null
    override fun dispatchKeyEventPreIme(event: KeyEvent): Boolean = preIme?.invoke(event) == true || super.dispatchKeyEventPreIme(event)
    fun currentIme(): String? = runCatching { android.provider.Settings.Secure.getString(context.contentResolver, android.provider.Settings.Secure.DEFAULT_INPUT_METHOD)?.substringBefore('/') }.getOrNull()
    override fun onCreateInputConnection(outAttrs: android.view.inputmethod.EditorInfo): android.view.inputmethod.InputConnection? {
        val ic = super.onCreateInputConnection(outAttrs)
        outAttrs.imeOptions = outAttrs.imeOptions or android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI or android.view.inputmethod.EditorInfo.IME_FLAG_NO_FULLSCREEN
        val by = currentIme(); lastBy = by
        // test only (R145): which keyboard asked, and whether the page had a box ready for it
        Log.i("BrowserLab", "ime connect by=$by ${if (ic == null) "NONE" else "ok"} type=0x${Integer.toHexString(outAttrs.inputType)} opts=0x${Integer.toHexString(outAttrs.imeOptions)} focus=${hasFocus()}")
        onConnect?.let { post(it) }
        return ic?.let { LoggedInput(it) }
    }
    override fun onFocusChanged(gain: Boolean, dir: Int, prev: android.graphics.Rect?) { super.onFocusChanged(gain, dir, prev); Log.i("BrowserLab", "ime page focus $gain") }
    override fun onWindowFocusChanged(has: Boolean) { super.onWindowFocusChanged(has); Log.i("BrowserLab", "ime window focus $has") }
}

/** Test only (R148): writes down what the keyboard app does with the page's box, so a flash can be matched to its cause. */
class LoggedInput(ic: android.view.inputmethod.InputConnection) : android.view.inputmethod.InputConnectionWrapper(ic, false) {
    private fun n(s: String) = Log.i("BrowserLab", "ime ic $s")
    override fun reportFullscreenMode(enabled: Boolean): Boolean { n("fullscreen $enabled"); return super.reportFullscreenMode(enabled) }
    override fun getExtractedText(request: android.view.inputmethod.ExtractedTextRequest?, flags: Int): android.view.inputmethod.ExtractedText? { n("extract flags=$flags"); return super.getExtractedText(request, flags) }
    override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean { n("commit ${text?.length}"); return super.commitText(text, newCursorPosition) }
    override fun setComposingText(text: CharSequence?, newCursorPosition: Int): Boolean { n("compose ${text?.length}"); return super.setComposingText(text, newCursorPosition) }
    override fun finishComposingText(): Boolean { n("finish compose"); return super.finishComposingText() }
    override fun requestCursorUpdates(mode: Int): Boolean { n("cursor updates $mode"); return super.requestCursorUpdates(mode) }
    override fun performPrivateCommand(action: String?, data: android.os.Bundle?): Boolean { n("private $action"); return super.performPrivateCommand(action, data) }
    override fun closeConnection() { n("close"); super.closeConnection() }
}

/** R146: when a keyboard hands over to another (Inlay to its voice keyboard), Firefox restarts the typing connection and asks
 *  for the keyboard several times within a few milliseconds (four of each in the Odin's log). A keyboard that is still starting
 *  up can show Android's white full-screen typing box during that burst. Here the burst becomes one: the first request goes
 *  through at once, repeats within 250 ms are folded into a single one at the end. Nothing is lost; it only arrives once.
 *  R148: while one keyboard app is handing over to another, Firefox's "show the keyboard" arrived before the new keyboard
 *  had its connection (the log: show, then connect). A keyboard asked to show before it knows the box can't see the box's
 *  "no full-screen box" note, and in landscape Android then opens its white full-screen typing box for a moment. So during
 *  a handover the request waits until the new keyboard is connected, and goes through one frame after that. */
class CalmTextInput(private val base: GeckoSession.TextInputDelegate, private val gv: QuietGeckoView, private val keyboardUp: () -> Boolean) : GeckoSession.TextInputDelegate {
    private val main = Handler(Looper.getMainLooper())
    private var restartAt = 0L; private var restartPending: Runnable? = null
    private var showAt = 0L; private var showPending: Runnable? = null
    private var held: GeckoSession? = null
    // R149: a handover lasts from the moment a new keyboard app takes over until its connections have settled. Inside it,
    // Firefox's repeated "show the keyboard" each made a fresh typing connection (four per handover, Android Settings makes
    // one), and the Odin redraws its keyboard window for each. The first request still goes through once the new keyboard
    // is connected; any more inside the handover are dropped, with one sent later only if the keyboard didn't come up.
    private var handoverUntil = 0L
    private var lateShow: GeckoSession? = null
    private val lateCheck = Runnable {
        val s = lateShow ?: return@Runnable; lateShow = null
        if (!keyboardUp()) { Log.i("BrowserLab", "ime show sent late (keyboard didn't come up)"); base.showSoftInput(s) }
        else Log.i("BrowserLab", "ime show not needed (keyboard is up)")
    }
    private val heldTimeout = Runnable { held?.let { s -> held = null; Log.i("BrowserLab", "ime show released (time)"); base.showSoftInput(s) } }
    init {
        gv.onConnect = {
            val now = SystemClock.uptimeMillis()
            if (now < handoverUntil) handoverUntil = max(handoverUntil, now + 250L)
            held?.let { s ->
                main.removeCallbacks(heldTimeout); held = null
                main.postDelayed({ Log.i("BrowserLab", "ime show released (connected)"); base.showSoftInput(s) }, 16L)
            }
        }
    }
    override fun restartInput(session: GeckoSession, reason: Int) {
        val now = SystemClock.uptimeMillis(); val burst = now - restartAt < 250L; restartAt = now
        Log.i("BrowserLab", "ime restart reason=$reason ${if (burst) "folded" else "now"}")
        restartPending?.let { main.removeCallbacks(it) }; restartPending = null
        if (!burst) { base.restartInput(session, reason); return }
        val r = Runnable { restartPending = null; base.restartInput(session, reason) }; restartPending = r; main.postDelayed(r, 120L)
    }
    override fun showSoftInput(session: GeckoSession) {
        // (R147 tried skipping this while a keyboard is up: worse on the Odin, so every show still goes through, folded)
        val cur = gv.currentIme()
        if (gv.lastBy != null && cur != null && cur != gv.lastBy) {
            Log.i("BrowserLab", "ime show held ($cur taking over from ${gv.lastBy})")
            showPending?.let { main.removeCallbacks(it) }; showPending = null
            held = session; main.removeCallbacks(heldTimeout); main.postDelayed(heldTimeout, 600L)
            handoverUntil = SystemClock.uptimeMillis() + 600L; return
        }
        if (held != null) { held = session; Log.i("BrowserLab", "ime show folded into held"); return }
        if (SystemClock.uptimeMillis() < handoverUntil) {
            Log.i("BrowserLab", "ime show dropped (handover)")
            showPending?.let { main.removeCallbacks(it) }; showPending = null
            lateShow = session; main.removeCallbacks(lateCheck); main.postDelayed(lateCheck, 500L); return
        }
        val now = SystemClock.uptimeMillis(); val burst = now - showAt < 250L; showAt = now
        Log.i("BrowserLab", "ime show ${if (burst) "folded" else "now"}")
        showPending?.let { main.removeCallbacks(it) }; showPending = null
        if (!burst) { base.showSoftInput(session); return }
        val r = Runnable { showPending = null; base.showSoftInput(session) }; showPending = r; main.postDelayed(r, 120L)
    }
    override fun hideSoftInput(session: GeckoSession) {
        showPending?.let { main.removeCallbacks(it) }; showPending = null
        held = null; main.removeCallbacks(heldTimeout); lateShow = null; main.removeCallbacks(lateCheck)
        Log.i("BrowserLab", "ime hide"); base.hideSoftInput(session)
    }
    override fun updateSelection(session: GeckoSession, selStart: Int, selEnd: Int, compStart: Int, compEnd: Int) = base.updateSelection(session, selStart, selEnd, compStart, compEnd)
    override fun updateExtractedText(session: GeckoSession, request: android.view.inputmethod.ExtractedTextRequest, text: android.view.inputmethod.ExtractedText) {
        Log.i("BrowserLab", "ime extracted text sent"); base.updateExtractedText(session, request, text)
    }
    override fun updateCursorAnchorInfo(session: GeckoSession, info: android.view.inputmethod.CursorAnchorInfo) = base.updateCursorAnchorInfo(session, info)
}

/**
 * R244: while a page's own question is open (a drop-down's list, a date), the engine must not hear that Thimble's menu took
 * the focus. It closes a drop-down the moment its box "loses focus", so the list vanished as soon as it was drawn.
 */
private class HeldSession(settings: org.mozilla.geckoview.GeckoSessionSettings?) : GeckoSession(settings) {
    var hold = false
    private var wanted = true
    override fun setFocused(focused: Boolean) { wanted = focused; if (!focused && hold) return; super.setFocused(focused) }
    fun release() { if (!hold) return; hold = false; if (!wanted) super.setFocused(false) }
}
