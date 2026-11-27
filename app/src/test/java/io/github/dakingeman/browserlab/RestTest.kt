package io.github.dakingeman.browserlab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RestTest {
    private val day = 24L * 60 * 60 * 1000
    private val now = 100 * day
    private fun seen(daysAgo: Long, private: Boolean = false, current: Boolean = false, kept: Boolean = false, playing: Boolean = false, typed: Boolean = false, start: Boolean = false) =
        Rest.Seen(now - daysAgo * day, private, current, kept, playing, typed, start)

    @Test fun twoWeeksByDefault() {
        val p = Rest.pace(Rest.DEFAULT)
        assertTrue(Rest.due(seen(14), now, p))
        assertFalse(Rest.due(seen(13), now, p))
    }

    @Test fun neverMeansNever() { assertFalse(Rest.due(seen(10_000), now, Rest.pace(Rest.PACES.size - 1))) }

    @Test fun theseNeverRest() {
        val p = Rest.pace(0)
        listOf(seen(60, private = true), seen(60, current = true), seen(60, kept = true), seen(60, playing = true), seen(60, typed = true), seen(60, start = true))
            .forEach { assertFalse(Rest.due(it, now, p)) }
    }

    @Test fun choicesLineUp() {
        assertEquals(Rest.PACES.size, Rest.PACE_NAMES.size); assertEquals("Untouched for 2 weeks", Rest.noteSub(Rest.DEFAULT))
        assertEquals("1 tab went to Resting", Rest.noteTitle(1)); assertEquals("6 tabs went to Resting", Rest.noteTitle(6))
        assertEquals("Resting since 2 Nov", Rest.since(2, 11))
    }
}
