package io.github.dakingeman.browserlab

/**
 * R252 (Emre: "it jumps over magnetic super quick so I cant select it with the dpad… this cannot happen"). The Odin's
 * D-pad sends every press twice: as a key, and as a stick-like signal (the "hat") that can come a few frames before or
 * after it, even after the key has been let go. Both used to count, so one press could move two steps (Free → Hop,
 * skipping Magnetic). Now each press counts once: the first of the two signals moves, and the other signal's start for
 * the same direction within [WINDOW] ms is its echo and is ignored. Quick double presses still count twice (each key has
 * its own echo), and a controller that only sends keys, or only the hat, works as before.
 */
class PadMerge {
    private val keyOn = BooleanArray(4)
    private val keyWaiting = Array(4) { ArrayDeque<Long>() }       // key presses still waiting for their hat echo
    private val hatWaiting = Array(4) { ArrayDeque<Long>() }       // hat presses still waiting for their key echo
    private var hatWas: Dir? = null
    /** The hat direction that counts right now (null: off, or the echo of a key). */
    var hatOwn: Dir? = null
        private set

    private fun take(q: ArrayDeque<Long>, now: Long): Boolean {
        while (q.isNotEmpty() && now - q.first() > WINDOW) q.removeFirst()
        if (q.isEmpty()) return false
        q.removeFirst(); return true
    }
    private fun wait(q: ArrayDeque<Long>, now: Long) { q.addLast(now); while (q.size > 4) q.removeFirst() }

    /** A key went down. True when it should move (it isn't the echo of a hat press that already moved). */
    fun keyDown(d: Dir, now: Long): Boolean {
        val i = d.ordinal
        if (keyOn[i]) return false                     // Android's own key repeat: the frame loop does repeats
        keyOn[i] = true
        if (take(hatWaiting[i], now)) return false     // the hat came first and has moved already
        wait(keyWaiting[i], now); return true
    }

    fun keyUp(d: Dir) { keyOn[d.ordinal] = false }

    /** Feed the hat's raw direction each frame (or on every change); returns the direction that counts, or null. */
    fun hat(raw: Dir?, now: Long): Dir? {
        if (raw != hatWas) {
            hatWas = raw
            hatOwn = if (raw == null) null
                else if (take(keyWaiting[raw.ordinal], now) || keyOn[raw.ordinal]) null       // the echo of a key press
                else { wait(hatWaiting[raw.ordinal], now); raw }
        }
        return hatOwn
    }

    fun reset() { keyOn.fill(false); keyWaiting.forEach { it.clear() }; hatWaiting.forEach { it.clear() }; hatWas = null; hatOwn = null }

    companion object { const val WINDOW = 300L }
}
