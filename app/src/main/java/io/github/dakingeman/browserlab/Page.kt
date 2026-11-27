package io.github.dakingeman.browserlab

import kotlin.math.roundToInt
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View

/**
 * What the steering needs from a web engine, so the same steering runs on Android's own engine (the Chrome one)
 * and on Firefox's. Positions are screen pixels of the page area.
 */
abstract class Page {
    /** Things the engine tells the screen about. */
    interface Events {
        fun pageStarted()
        fun pageFinished()
        fun linkMoved(g: Int, i: Int, x0: Double, y0: Double, x1: Double, y1: Double)
        fun note(title: String, sub: String)
        fun tabsChanged()
        /** The page is about to be replaced (a link was followed). */
        fun leaving() {}
        /** The page opened a new tab (a link that wants a new window). */
        fun tabOpened() { tabsChanged() }
        /** The site wants something only you can allow (a pop-up). [done] gets true to allow it, false to keep it out. */
        fun ask(kind: String, target: String, done: (Boolean) -> Unit) { done(false) }
        /** R244: the page says something and waits (alert, confirm, leave this page?). [done] gets the button's place, or -1 for none. */
        fun siteSays(host: String, message: String, buttons: List<String>, done: (Int) -> Unit) { done(-1) }
        /** R244: the page asks for words (prompt, a sign-in name or password). [done] gets them, or null for cancel. */
        fun siteAsks(host: String, message: String, start: String, secret: Boolean, done: (String?) -> Unit) { done(null) }
        /** R244: a list on the page (a drop-down). [items]: label, chosen, heading-or-off. [done] gets the chosen places, or null. */
        /** [items]: the words, whether it is chosen, and what it is: 0 a choice, 1 a heading, 2 a choice that can't be picked. */
        fun siteList(title: String, items: List<Triple<String, Boolean, Int>>, many: Boolean, done: (List<Int>?) -> Unit) { done(null) }
        /** R244: the page wants a file from the device. */
        fun siteFiles(mime: Array<String>, many: Boolean, done: (List<android.net.Uri>?) -> Unit) { done(null) }
        /** R244: the page wants a date or a time. [kind]: "date", "month", "week", "time", "datetime". [done] gets the value as the page wants it. */
        fun siteDate(kind: String, start: String, done: (String?) -> Unit) { done(null) }
        /** R244: whatever the page was asking is over (it closed, or the tab went). */
        /** The page on show didn't open: a page of Thimble's own says so in its place. */
        fun pageFailed() {}
        /** R272: a page that didn't open is opened again (Try again, back online): [go] loads it, after the screen is held still */
        fun reopen(go: () -> Unit) { go() }
        /** R247: the "didn't open" page asks for the device's Wi-Fi ("wifi") or network ("air") settings. */
        fun netSettings(which: String) {}
        /** R321: a page of Thimble's own takes over the screen (the way into the game): no frame, no press wash. */
        fun quietFrame() {}
        fun siteDone() {}
        /** R260: a site wants your location, camera or microphone ([Perms] kinds) just after you pressed something: a question in
         *  the middle. [done] gets [Perms.ONCE], [Perms.ALWAYS] or [Perms.NOT_NOW], or -1 when it was closed without an answer. */
        fun siteWants(host: String, kind: String, private: Boolean, done: (Int) -> Unit) { done(-1) }
        /** R260: the same question, but it waits quietly in This site (notifications, or anything asked without a press). */
        fun siteWantsLater(host: String, kind: String, private: Boolean, done: (Int) -> Unit) { done(-1) }
        /** R260: whether you pressed something in the last few seconds (a site may only interrupt right after a press). */
        fun pressedLately(): Boolean = false
        /** R260: Android's own permissions the engine needs for what you allowed. [done] gets true when all were given. */
        fun androidPerms(perms: Array<String>, done: (Boolean) -> Unit) { done(false) }
        /** R244: a link meant for another app (mail, phone, a shop page). True when an app took it. */
        fun openOutside(uri: String, pressed: Boolean): Boolean = false
        /** R148: a download finished. [verb] is what Select does with it ("Install" for an app, "Open" otherwise). */
        fun downloaded(title: String, sub: String, verb: String, file: Any, open: () -> Unit) { note(title, sub) }
        /** R172: what the engine knows about the page's language changed (detected, translating, translated, back). */
        fun translateChanged() {}
        /** R172: the page on screen isn't in your language and could be translated. */
        fun translateOffer() {}
        /** R168: a download began (it shows as a live note from now on). [d] is the engine's download. */
        fun downloadStarted(d: Any) {}
        /** R168: a download asked for with [tag] never started, or stopped part way. */
        fun downloadFailed(tag: String, title: String, why: String) { note(title, why) }
        /** R148: open a saved file (an app goes to Android's installer). */
        fun openFile(d: Any) {}
        /** R151: A was held on a link ([link]) or a picture ([image]); [words] is its text or title. */
        fun held(link: String?, image: String?, words: String?, video: String? = null) {}
        /** R228 (R227-G, Emre: "if the user has an app selected… it actually opens the app"): a link you pressed goes to another
         *  site; true when an app on the device took it (the page then stays as it was). [here] loads it in Thimble after all. */
        fun openInApp(u: String, here: () -> Unit): Boolean = false
        /** R228 (R227-B): a link from the start page leads to a page that's already open in tab [i]; Thimble went there. */
        fun alreadyOpen(i: Int, u: String) {}
        /** R236: a page went to the group its site always opens in; [undo] opens it where it was asked for instead. */
        fun routed(group: String, u: String, undo: () -> Unit) {}
        /** R232: what's in the start page's search box as you type (null: you left it). */
        fun startTyping(text: String?) {}
    }

    abstract val view: View
    abstract val engineName: String
    abstract val scrollX: Int
    abstract val scrollY: Int
    /** Where the page is on screen right now, for drawing. Can differ from scrollX/Y for a frame while the engine catches up. */
    open val drawX: Float get() = scrollX.toFloat()
    open val drawY: Float get() = scrollY.toFloat()
    abstract fun maxScrollX(): Int
    abstract fun maxScrollY(): Int
    /** R303: asks the page how long it is now (it may have grown since it last said). */
    open fun askSize() {}
    abstract fun scrollTo(x: Int, y: Int)
    /** R263: the same, to a fraction of a pixel, where the engine can take it. */
    open fun scrollToF(x: Float, y: Float) = scrollTo(x.roundToInt(), y.roundToInt())
    abstract val url: String?
    abstract fun load(u: String)
    abstract fun canGoBack(): Boolean
    /** R137: whether there is a page to go forward to. */
    abstract fun canGoForward(): Boolean
    abstract fun goBack()
    abstract fun goForward(): Boolean
    abstract fun reload()

    /** Runs one of the page scripts with number arguments; the answer comes back as JSON text (null if the page couldn't answer). */
    abstract fun call(name: String, args: String, answer: ((String?) -> Unit)?)

    /** A page reading gives the page's own size, for engines that can't say how far the page scrolls. */
    open fun learnSize(scale: Float, o: org.json.JSONObject) {}

    open fun touch(ev: MotionEvent) { view.dispatchTouchEvent(ev) }
    open fun key(ev: KeyEvent) { view.dispatchKeyEvent(ev) }
    /** A mouse resting at this spot, so a video player shows its own buttons the way it does when a mouse moves over it. */
    open fun hover(x: Float, y: Float) {}
    /** Lets go of anything the engine is holding for us (the scrolling finger), e.g. when a panel opens. */
    open fun release() {}

    // tabs: only Firefox's engine has them in this test app
    open val tabCount get() = 1
    open val tabIndex get() = 0
    open fun newTab(u: String): Boolean = false
    open fun closeTab(): Boolean = false
    open fun switchTab(step: Int): Boolean = false

    open fun debugLine(): String = ""
    open fun frame() {}
    open fun resume() {}
    open fun pause() {}
    open fun destroy() {}
}
