package io.github.dakingeman.browserlab

import android.app.ActivityManager
import android.content.Context

/**
 * R305 (Emre: "plenty of Android handhelds that have all sorts of different specs ... it can kind of adapt to those"):
 * Thimble sizes itself to the device once, at start, from its memory, the way Chrome and Firefox do on phones.
 *
 * What changes with the size of the device (nothing you can see changes, only what is kept ready):
 *  - [liveTabs]: how many tabs stay fully loaded. The rest rest: they keep their place, picture and Back pages and load
 *    again as you open them (Chrome calls it tab discarding, Firefox tab unloading). Tabs playing sound, with words
 *    typed in, kept (pinned) or private never rest.
 *  - [imageMb]: decoded pictures the engine keeps ready to redraw.
 *  - [diskMb]: the engine's disk cache (Firefox's own default grows to 1 GB).
 *  - [backPages]: recent pages kept whole for an instant Back.
 *  - [siteDataMb]: what sites may store on the device all together (Firefox allows a share of the whole disk).
 */
object DeviceFit {
    /** 0 = 4 GB or less (or Android says low-memory device), 1 = up to 6 GB, 2 = up to 8 GB, 3 = more. */
    var tier = 2; private set
    var gb = 8.0; private set
    val liveTabs get() = intArrayOf(3, 4, 6, 8)[tier]
    val imageMb get() = intArrayOf(96, 160, 256, 384)[tier]
    val diskMb get() = intArrayOf(128, 192, 256, 256)[tier]
    val backPages get() = intArrayOf(1, 2, 3, 3)[tier]
    /** R306: what all sites together may keep on the device (offline data, site caches); the least used goes first. */
    val siteDataMb get() = intArrayOf(256, 384, 512, 512)[tier]
    private var read = false
    var forced = false; private set

    fun read(c: Context) {
        if (read) return; read = true
        val am = c.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo(); am.getMemoryInfo(mi)
        gb = mi.totalMem / 1_000_000_000.0
        tier = when { am.isLowRamDevice || gb <= 4.5 -> 0; gb <= 6.5 -> 1; gb <= 8.5 -> 2; else -> 3 }
        // test only: thimble.test/tier/<0-3> plays a smaller device (read at the next start); /tier/-1 goes back
        if (Lab.on) c.getSharedPreferences("lab", Context.MODE_PRIVATE).getInt("tier", -1).takeIf { it in 0..3 }?.let { tier = it; forced = true }
    }
    fun line() = (if (forced) "FORCED " else "") + "device %.1f GB, tier %d: %d live tabs, pictures %d MB, disk cache %d MB, back pages %d".format(java.util.Locale.ROOT, gb, tier, liveTabs, imageMb, diskMb, backPages)
}

/** Test only (R305): memory the whole device still has free, from /proc/meminfo (not rate-limited like Android's per-app numbers). */
fun freeMb(): Long = try { java.io.File("/proc/meminfo").readLines().firstOrNull { it.startsWith("MemAvailable") }?.filter { it.isDigit() }?.toLong()?.div(1024) ?: -1 } catch (_: Exception) { -1 }

/**
 * R306: asks the engine to hand back what it can (caches, unused memory), the way Android's own "memory is short" does.
 * Used when you have been away a while and after several tabs close at once. The engine's own class; if a newer engine
 * changes it, this simply does nothing.
 */
fun engineLetGo() { try { org.mozilla.gecko.process.MemoryController().onTrimMemory(android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) } catch (_: Throwable) { } }
