package io.github.dakingeman.browserlab

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout

/**
 * R155: a small picture of each tab's page, for the tab cards in the menu (Emre picked R155-B, "Picture cards").
 * Taken from the page itself (never invented), kept small (480 px wide) and on the device, so tabs that come back after a
 * restart have theirs at once. Private tabs never get one.
 */
object TabPics {
    var dir: java.io.File? = null
    var changed: (() -> Unit)? = null
    private val mem = android.util.LruCache<String, Bitmap>(24)
    private val loading = HashSet<String>()
    private val missing = HashSet<String>()
    private val main = Handler(Looper.getMainLooper())
    private val io = java.util.concurrent.Executors.newSingleThreadExecutor()
    const val WIDE = 480

    fun key(u: String): String = java.security.MessageDigest.getInstance("MD5").digest(u.toByteArray()).joinToString("") { "%02x".format(it) }.take(20)
    private fun file(k: String) = dir?.let { java.io.File(it, "$k.jpg") }
    /** R272: a full-size copy too, for the moment a tab Android let go comes back (the small one looks soft at full screen). The newest 12 stay. */
    private fun fullFile(k: String) = dir?.let { java.io.File(java.io.File(it, "full"), "$k.jpg") }
    private val reader = java.util.concurrent.Executors.newSingleThreadExecutor()
    /** The full-size picture, read in the background (about 20 ms); [then] gets it on the main thread, or null. */
    fun getFull(k: String, then: (Bitmap?) -> Unit) {
        val f = fullFile(k) ?: return then(null)
        reader.execute {
            val b = try { if (f.exists()) BitmapFactory.decodeFile(f.path) else null } catch (_: Throwable) { null }
            main.post { then(b) }
        }
    }

    /** The picture, if there is one. One that is only on the device is read in the background; [changed] says when it's there. */
    fun get(k: String): Bitmap? {
        mem.get(k)?.let { return it }
        val f = file(k) ?: return null
        if (k in missing || k in loading) return null
        loading.add(k)
        io.execute {
            val b = try { if (f.exists()) BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 }) else null } catch (_: Throwable) { null }
            main.post { loading.remove(k); if (b != null) { mem.put(k, b); changed?.invoke() } else missing.add(k) }
        }
        return null
    }

    /** R272: the picture now, read from the device on the spot if it isn't in memory yet (a small file, a few ms). For the moment a
     *  tab comes back on screen, when waiting for the background read would be too late. */
    fun getNow(k: String): Bitmap? {
        mem.get(k)?.let { return it }
        val f = file(k) ?: return null
        val b = try { if (f.exists()) BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 }) else null } catch (_: Throwable) { null }
        if (b != null) mem.put(k, b)
        return b
    }

    /** A new picture of a page, from the full-size capture. Kept small; written to the device in the background. */
    fun put(k: String, full: Bitmap) {
        if (full.width <= 0 || full.height <= 0) return
        val h = (full.height.toLong() * WIDE / full.width).toInt().coerceAtLeast(1)
        // R269 (frame check): shrinking the picture took a frame's time on the main thread while the menu was rising; now it's done here
        io.execute {
            val small = try { Bitmap.createScaledBitmap(full, WIDE, h, true).let { s -> s.copy(Bitmap.Config.RGB_565, false).also { if (it !== s) s.recycle() } } } catch (_: Throwable) { return@execute }
            main.post { mem.put(k, small); missing.remove(k); changed?.invoke() }
            val f = file(k) ?: return@execute
            try {
                f.parentFile?.mkdirs()
                val tmp = java.io.File(f.path + ".tmp")
                java.io.FileOutputStream(tmp).use { small.compress(Bitmap.CompressFormat.JPEG, 82, it) }
                tmp.renameTo(f)
                // the newest 60 stay; older ones go (closed tabs, pages long gone)
                f.parentFile?.listFiles { x -> x.name.endsWith(".jpg") }?.sortedByDescending { it.lastModified() }?.drop(60)?.forEach { it.delete() }
            } catch (_: Exception) { }
            val ff = fullFile(k) ?: return@execute
            try {
                ff.parentFile?.mkdirs()
                val tmp = java.io.File(ff.path + ".tmp")
                java.io.FileOutputStream(tmp).use { full.compress(Bitmap.CompressFormat.JPEG, 86, it) }
                tmp.renameTo(ff)
                ff.parentFile?.listFiles { x -> x.name.endsWith(".jpg") }?.sortedByDescending { it.lastModified() }?.drop(12)?.forEach { it.delete() }
            } catch (_: Exception) { }
        }
    }
}

/**
 * R155: the picture at the top of a tab card. It sits 3 dp inside the card, so the card's ring shows all round it, and its top
 * corners follow the card's (card 14 dp − 3 dp = 11 dp). The page is shown from its top, as wide as the card. With no picture
 * yet (a tab not opened since Thimble started, or a private tab), a calm tile with the site's icon takes its place.
 */
class TabPic(context: Context, private val key: String?, tile: Int, icon: View) : FrameLayout(context) {
    private val dp = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val ground = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tile }
    private val clip = Path(); private val box = RectF(); private val src = Rect(); private val dst = RectF()
    private var showing: Bitmap? = null
    init {
        setWillNotDraw(false)
        addView(icon, LayoutParams((Design.Size.TILE * dp).toInt(), (Design.Size.TILE * dp).toInt(), Gravity.CENTER))      // R226: 36 (was 34)
    }
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        // R216: the picture sits 3 dp inside its card, so its corner is the card's (16) minus 3: both curves share one centre
        val r = Design.Corner.inner(Design.Corner.L, 3f) * dp; box.set(0f, 0f, w.toFloat(), h.toFloat())
        clip.reset(); clip.addRoundRect(box, floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f), Path.Direction.CW)
    }
    override fun onDraw(c: Canvas) {
        val b = key?.let { TabPics.get(it) }
        showing = b
        c.save(); c.clipPath(clip)
        c.drawRect(box, ground)
        if (b != null) {
            val scale = width.toFloat() / b.width
            val rows = (height / scale).toInt().coerceAtMost(b.height)
            src.set(0, 0, b.width, rows); dst.set(0f, 0f, width.toFloat(), rows * scale)
            c.drawBitmap(b, src, dst, paint)
        }
        c.restore()
    }
    override fun dispatchDraw(c: Canvas) { if (showing == null) super.dispatchDraw(c) }     // the icon only shows on the tile
}
