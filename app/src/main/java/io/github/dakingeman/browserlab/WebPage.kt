package io.github.dakingeman.browserlab

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.SystemClock
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient

/** Android's own engine (the same one Chrome and Brave use), as it ran in builds 1 to 10. */
@SuppressLint("SetJavaScriptEnabled")
@Suppress("DEPRECATION")
class WebPage(context: Context, private val events: Page.Events, bg: Int) : Page() {
    private val web = LabWebView(context)
    override val view get() = web
    override val engineName = "Android"
    private var loadStart = 0L

    init {
        with(web.settings) {
            javaScriptEnabled = true
            domStorageEnabled = true
            useWideViewPort = true
            loadWithOverviewMode = true
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            if (Build.VERSION.SDK_INT >= 33) isAlgorithmicDarkeningAllowed = true      // dark pages, no white flash
            else forceDark = WebSettings.FORCE_DARK_ON
        }
        web.setBackgroundColor(bg)
        // Android may hand the page "focus" by itself after a D-pad key: it greys the page and rings the first link. Both off.
        web.settings.setNeedInitialFocus(false)
        web.defaultFocusHighlightEnabled = false
        web.isFocusable = true
        web.isFocusableInTouchMode = true
        web.webChromeClient = WebChromeClient()
        web.addJavascriptInterface(Bridge(), "LabBridge")
        web.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) { loadStart = SystemClock.uptimeMillis(); events.pageStarted() }
            override fun onPageFinished(view: WebView?, url: String?) {
                if (loadStart > 0L) Log.i("BrowserLab", "load engine=Android ms=${SystemClock.uptimeMillis() - loadStart} url=$url")
                loadStart = 0L; events.pageFinished()
            }
        }
    }

    /** The page tells us when the lit link moved (a picture loaded above it, a list scrolled). Lab only: open to every page. */
    private inner class Bridge {
        @JavascriptInterface fun moved(g: Int, i: Int, x0: Double, y0: Double, x1: Double, y1: Double) { web.post { events.linkMoved(g, i, x0, y0, x1, y1) } }
    }

    override val scrollX get() = web.scrollX
    override val scrollY get() = web.scrollY
    override fun maxScrollX() = web.maxScrollX()
    override fun maxScrollY() = web.maxScrollY()
    override fun scrollTo(x: Int, y: Int) = web.scrollTo(x, y)
    override val url: String? get() = web.url
    override fun load(u: String) = web.loadUrl(u)
    override fun canGoBack() = web.canGoBack()
    override fun canGoForward() = web.canGoForward()
    override fun goBack() = web.goBack()
    override fun goForward(): Boolean { if (!web.canGoForward()) return false; web.goForward(); return true }
    override fun reload() = web.reload()
    override fun call(name: String, args: String, answer: ((String?) -> Unit)?) {
        val js = Scripts.text(name)
        if (answer == null) web.evaluateJavascript("$js($args)", null) else web.evaluateJavascript("$js($args)") { answer(it) }
    }
    override fun resume() = web.onResume()
    override fun pause() = web.onPause()
    override fun destroy() = web.destroy()
}
