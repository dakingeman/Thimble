package io.github.dakingeman.browserlab

/**
 * R244 (launch audit): what only a test build may do. A release build keeps no test switches and writes nothing to the
 * device's log: the log can be read by a PC that is plugged in, and Thimble's lines name the pages you open.
 */
object Lab {
    /** True in a test build (one that can be debugged). Set once, when Thimble starts. */
    @Volatile var on = true
    fun start(c: android.content.Context) { on = (c.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0 }

    /**
     * Test builds only: pretend to be another handheld. Thimble draws itself in a window of [w] x [h] pixels at [dpi], in the
     * middle of this screen, so a 4:3 pocket handheld or a phone can be checked on the Odin. 0 = this device as it is.
     */
    var w = 0; var h = 0; var dpi = 0
    /** R264, test builds only: pretend Android's text size is turned up (1.3 = the largest on Android 13). 0 = as set. */
    var font = 0f
    fun load(c: android.content.Context) { if (!on) return; c.getSharedPreferences("lab", android.content.Context.MODE_PRIVATE).let { p -> w = p.getInt("w", 0); h = p.getInt("h", 0); dpi = p.getInt("dpi", 0); font = p.getFloat("font", 0f) } }
    fun pretendFont(c: android.content.Context, f: Float) { font = f; c.getSharedPreferences("lab", android.content.Context.MODE_PRIVATE).edit().putFloat("font", f).commit() }
    fun pretend(c: android.content.Context, w: Int, h: Int, dpi: Int) { this.w = w; this.h = h; this.dpi = dpi
        c.getSharedPreferences("lab", android.content.Context.MODE_PRIVATE).edit().putInt("w", w).putInt("h", h).putInt("dpi", dpi).commit() }
    /** The context Thimble is built on: this device's, or the pretended one's. */
    fun wrap(base: android.content.Context): android.content.Context {
        start(base); load(base)
        if (!on || (dpi <= 0 && font <= 0f)) return base
        val cfg = android.content.res.Configuration(base.resources.configuration)
        if (font > 0f) cfg.fontScale = font
        if (dpi <= 0) return base.createConfigurationContext(cfg)
        cfg.densityDpi = dpi; cfg.screenWidthDp = w * 160 / dpi; cfg.screenHeightDp = h * 160 / dpi; cfg.smallestScreenWidthDp = minOf(cfg.screenWidthDp, cfg.screenHeightDp)
        cfg.orientation = if (w >= h) android.content.res.Configuration.ORIENTATION_LANDSCAPE else android.content.res.Configuration.ORIENTATION_PORTRAIT
        return base.createConfigurationContext(cfg)
    }
}

/** Stands in for Android's log everywhere in Thimble: silent in a release build. */
object Log {
    fun i(tag: String, msg: String): Int = if (Lab.on) android.util.Log.i(tag, msg) else 0
    fun w(tag: String, msg: String): Int = if (Lab.on) android.util.Log.w(tag, msg) else 0
    fun e(tag: String, msg: String): Int = if (Lab.on) android.util.Log.e(tag, msg) else 0
    fun e(tag: String, msg: String, t: Throwable): Int = if (Lab.on) android.util.Log.e(tag, msg, t) else 0
    fun d(tag: String, msg: String): Int = if (Lab.on) android.util.Log.d(tag, msg) else 0
    fun w(tag: String, msg: String, t: Throwable): Int = if (Lab.on) android.util.Log.w(tag, msg, t) else 0
    fun getStackTraceString(t: Throwable): String = android.util.Log.getStackTraceString(t)
}

/**
 * R244 (launch audit): how big Thimble's own window is. Not the screen: on a phone or tablet Thimble can share the screen
 * with another app (split screen), and then it has only its half. Every layout that sizes itself asks here.
 */
object Screen {
    private fun rect(c: android.content.Context): android.graphics.Rect? {
        if (Lab.on && Lab.dpi > 0) return android.graphics.Rect(0, 0, Lab.w, Lab.h)
        var a: android.content.Context? = c
        while (a is android.content.ContextWrapper && a !is android.app.Activity) a = a.baseContext
        if (a is android.app.Activity && android.os.Build.VERSION.SDK_INT >= 30) return try { a.windowManager.currentWindowMetrics.bounds } catch (_: Exception) { null }
        return null
    }
    fun w(c: android.content.Context): Int = rect(c)?.width()?.takeIf { it > 0 } ?: c.resources.displayMetrics.widthPixels
    fun h(c: android.content.Context): Int = rect(c)?.height()?.takeIf { it > 0 } ?: c.resources.displayMetrics.heightPixels
}
