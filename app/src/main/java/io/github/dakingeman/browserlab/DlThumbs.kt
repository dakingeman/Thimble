package io.github.dakingeman.browserlab

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout

/**
 * R158 (Emre: "can we add thumbnails/icons to the downloaded items"): a small picture of each finished download, made on the
 * device from the file itself: a picture's top (a whole-page screenshot shows its top, not a thin strip), a frame from a video,
 * an app's own icon from inside its APK, a song's cover. Kept in memory only; anything that can't be read keeps its glyph.
 */
object DlThumbs {
    private val mem = android.util.LruCache<String, Bitmap>(60)
    private val none = HashSet<String>()
    private val loading = HashSet<String>()
    private val main = Handler(Looper.getMainLooper())
    private val io = java.util.concurrent.Executors.newSingleThreadExecutor()
    const val PX = 160

    /** kind as in MainActivity.dlKind: 1 app, 2 video, 3 picture, 4 music, 7 screenshot. [icon] = true: an app icon, shown whole. */
    class Thumb(val b: Bitmap, val icon: Boolean)
    private val icons = HashSet<String>()

    fun get(c: Context, uri: Uri?, kind: Int, got: () -> Unit): Thumb? {
        uri ?: return null
        if (kind !in setOf(1, 2, 3, 4, 7)) return null
        val k = uri.toString()
        mem.get(k)?.let { return Thumb(it, k in icons) }
        if (k in none || k in loading) return null
        loading.add(k)
        val app = c.applicationContext
        io.execute {
            val r: Pair<Bitmap, Boolean>? = try {
                when (kind) {
                    3, 7 -> picture(app, uri)?.let { it to false }
                    2 -> video(app, uri)?.let { it to false }
                    4 -> song(app, uri)?.let { it to false }
                    1 -> apkIcon(app, uri)?.let { it to true }
                    else -> null
                }
            } catch (_: Throwable) { null }
            main.post {
                loading.remove(k)
                if (r == null) none.add(k) else { mem.put(k, r.first); if (r.second) icons.add(k); got() }
            }
        }
        return null
    }
    fun forget(uri: Uri?) { uri?.toString()?.let { mem.remove(it); none.remove(it); icons.remove(it) } }

    /** The top square of a picture, read at a small size (a 1920 × 17280 page shot is never loaded whole). */
    private fun picture(c: Context, uri: Uri): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        c.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
        val w = o.outWidth; val h = o.outHeight
        if (w <= 0 || h <= 0) return try { c.contentResolver.loadThumbnail(uri, android.util.Size(PX, PX), null) } catch (_: Exception) { null }
        val side = minOf(w, h)
        var sample = 1; while (side / (sample * 2) >= PX) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val region = Rect((w - side) / 2, 0, (w - side) / 2 + side, side)       // from the top: pages and screenshots start there
        val b = try {
            c.contentResolver.openInputStream(uri)?.use { s ->
                @Suppress("DEPRECATION") (if (android.os.Build.VERSION.SDK_INT >= 31) BitmapRegionDecoder.newInstance(s) else BitmapRegionDecoder.newInstance(s, false))
                    ?.let { d -> try { d.decodeRegion(region, opts) } finally { d.recycle() } }
            }
        } catch (_: Exception) { null }            // GIFs and others the region reader can't do
            ?: c.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        return b?.let { scaleTo(it) }
    }
    private fun video(c: Context, uri: Uri): Bitmap? {
        val m = android.media.MediaMetadataRetriever()
        return try { m.setDataSource(c, uri); m.getScaledFrameAtTime(1_000_000L, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC, PX * 2, PX * 2)?.let { scaleTo(it) } }
        finally { try { m.release() } catch (_: Exception) { } }
    }
    private fun song(c: Context, uri: Uri): Bitmap? {
        val m = android.media.MediaMetadataRetriever()
        return try { m.setDataSource(c, uri); m.embeddedPicture?.let { a -> BitmapFactory.decodeByteArray(a, 0, a.size, BitmapFactory.Options().apply { inSampleSize = 2 }) }?.let { scaleTo(it) } }
        finally { try { m.release() } catch (_: Exception) { } }
    }
    /** An APK's own icon: Android reads it from a file, so the APK is copied to Thimble's cache for a moment if need be. */
    private fun apkIcon(c: Context, uri: Uri): Bitmap? {
        var tmp: java.io.File? = null
        val path = (try {
            c.contentResolver.query(uri, arrayOf(android.provider.MediaStore.MediaColumns.DATA), null, null, null)?.use { q -> if (q.moveToFirst()) q.getString(0) else null }
        } catch (_: Exception) { null })?.takeIf { java.io.File(it).canRead() } ?: run {
            val f = java.io.File(c.cacheDir, "dlthumb.apk"); tmp = f
            c.contentResolver.openInputStream(uri)?.use { i -> java.io.FileOutputStream(f).use { o -> i.copyTo(o, 1 shl 16) } } ?: return null
            f.path
        }
        try {
            val pm = c.packageManager
            val info = pm.getPackageArchiveInfo(path, 0) ?: return null
            val ai = info.applicationInfo ?: return null
            ai.sourceDir = path; ai.publicSourceDir = path
            val d = ai.loadIcon(pm) ?: return null
            val b = Bitmap.createBitmap(PX, PX, Bitmap.Config.ARGB_8888)
            d.setBounds(0, 0, PX, PX); d.draw(Canvas(b))
            return b
        } finally { tmp?.delete() }
    }
    /** A centred square from the top, at most [PX] wide. The bitmaps in between are let go. */
    private fun scaleTo(b: Bitmap): Bitmap {
        val side = minOf(b.width, b.height); if (side <= 0) return b
        val sq = if (b.width != b.height) Bitmap.createBitmap(b, (b.width - side) / 2, 0, side, side) else b
        val out = if (side > PX) Bitmap.createScaledBitmap(sq, PX, PX, true) else sq
        if (sq !== b && sq !== out) sq.recycle()
        if (b !== out) b.recycle()
        return out
    }
}

/**
 * R158: the square at the start of a download row. A picture fills it (corners follow the tile); an app icon sits whole on the
 * calm tile; with nothing yet, the kind's glyph. A screenshot wears a small camera in its corner, so it never reads as a
 * picture you downloaded.
 */
class DlTile(context: Context, glyph: View, private val shot: Boolean) : FrameLayout(context) {
    private val dp = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val ground = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Look.RAISED }
    private val clip = Path(); private val box = RectF(); private val dst = RectF(); private val src = Rect()
    var thumb: DlThumbs.Thumb? = null; set(v) { field = v; glyphView.visibility = if (v == null) View.VISIBLE else View.GONE; invalidate() }
    private val glyphView = glyph
    init {
        setWillNotDraw(false)
        addView(glyph, LayoutParams((Design.Size.ICON * dp).toInt(), (Design.Size.ICON * dp).toInt(), Gravity.CENTER))
        if (shot) {
            val ring = object : View(context) {
                private val bg = Paint(Paint.ANTI_ALIAS_FLAG)
                override fun onDraw(c: Canvas) {
                    val r = width / 2f
                    bg.color = Look.PANEL; c.drawCircle(r, r, r, bg)
                    bg.color = Look.PINE; c.drawCircle(r, r, r - Design.Size.EDGE * dp, bg)      // R226: the panel shows as a 1.5 rim
                }
            }
            // R226: the screenshot badge: a 20 Pine dot with a 12 camera, 4 in, in the tile's corner (were 18 and 10)
            val bs = (Design.Size.ICON_S * dp).toInt(); val gs = (Design.Space.M * dp).toInt()
            addView(ring, LayoutParams(bs, bs, Gravity.BOTTOM or Gravity.END))
            addView(Glyph(context, Glyph.CAMERA).apply { color = Look.TEXT }, LayoutParams(gs, gs, Gravity.BOTTOM or Gravity.END).apply { val m = (bs - gs) / 2; rightMargin = m; bottomMargin = m })
        }
    }
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        box.set(0f, 0f, w.toFloat(), h.toFloat()); clip.reset(); clip.addRoundRect(box, Design.Corner.S * dp, Design.Corner.S * dp, Path.Direction.CW)        // R220: corner 8 (was 10)
    }
    override fun onDraw(c: Canvas) {
        c.save(); c.clipPath(clip); c.drawRect(box, ground)
        thumb?.let { t ->
            src.set(0, 0, t.b.width, t.b.height)
            if (t.icon) { val inset = width * 0.14f; dst.set(inset, inset, width - inset, height - inset) } else dst.set(box)
            c.drawBitmap(t.b, src, dst, paint)
        }
        c.restore()
    }
}
