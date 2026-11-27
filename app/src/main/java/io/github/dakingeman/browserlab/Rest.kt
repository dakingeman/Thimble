package io.github.dakingeman.browserlab

/**
 * R234 (R5 pick A, R233 picks): tabs that tidy themselves. A tab you haven't opened for [paceMs] moves to Resting, next to
 * Tabs in the menu. Plain rules, no Android, so they are tested on their own. Nothing here ever deletes a tab.
 */
object Rest {
    private const val DAY = 24L * 60 * 60 * 1000
    /** Settings → Browsing → Tidy tabs. The same order as the setting's choices; the last one means never. */
    val PACES = longArrayOf(3 * DAY, 7 * DAY, 14 * DAY, 30 * DAY, 90 * DAY, Long.MAX_VALUE)
    val PACE_NAMES = listOf("3 days", "1 week", "2 weeks", "1 month", "3 months", "Never")
    /** The note's second line: "Untouched for 2 weeks". */
    fun noteSub(choice: Int) = "Untouched for ${PACE_NAMES.getOrElse(choice) { PACE_NAMES[DEFAULT] }}"
    const val DEFAULT = 2
    /** Tidying runs at most this often (on start and when Thimble comes back to the front). */
    const val EVERY_MS = 60L * 60 * 1000

    fun pace(choice: Int): Long = PACES.getOrElse(choice) { PACES[DEFAULT] }

    /** What we know about one tab when deciding. */
    class Seen(val usedAt: Long, val private: Boolean, val current: Boolean, val kept: Boolean, val playing: Boolean, val typed: Boolean, val start: Boolean)

    /** Whether this tab goes to Resting now. Private tabs, the tab on screen, kept tabs, tabs playing sound or holding
     *  something you typed, and start pages never do. */
    fun due(t: Seen, now: Long, paceMs: Long): Boolean {
        if (paceMs == Long.MAX_VALUE || t.private || t.current || t.kept || t.playing || t.typed || t.start) return false
        return now - t.usedAt >= paceMs
    }

    /** "6 tabs went to Resting", "1 tab went to Resting". */
    fun noteTitle(n: Int) = if (n == 1) "1 tab went to Resting" else "$n tabs went to Resting"

    /** "Resting since 2 Nov": the day it moved. */
    fun since(day: Int, month: Int) = "Resting since $day ${MONTHS[(month - 1).coerceIn(0, 11)]}"
    private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
}
