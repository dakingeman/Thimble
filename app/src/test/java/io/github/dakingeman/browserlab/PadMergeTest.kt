package io.github.dakingeman.browserlab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * R252 (Emre: "it jumps over magnetic super quick so I cant select it with the dpad… this cannot happen"): one D-pad press
 * is one step, whichever order the Odin's two signals (key and hat) arrive in. Each case counts the steps a press makes.
 */
class PadMergeTest {
    private val R = Dir.RIGHT

    /** Plays a press as the screen does (menuKey for keys, shelfDirections once per 16 ms frame). Returns the steps made. */
    private class Sim { val m = PadMerge(); var steps = 0; var hatRaw: Dir? = null; var held: Dir? = null; var keyDir: Dir? = null; var t = 0L
        fun key(down: Boolean, d: Dir = Dir.RIGHT) {
            if (down) { val moves = m.keyDown(d, t); keyDir = d; if (held != d) { held = d; if (moves) steps++ } }
            else { m.keyUp(d); if (keyDir == d) { keyDir = null; if (held == d && m.hatOwn != d) held = null } } }
        fun frame() { val h = m.hat(hatRaw, t); val cur = keyDir ?: h; if (cur != held) { held = cur; if (cur != null) steps++ }; t += 16 }
        fun pass(ms: Long) { val end = t + ms; while (t < end) frame() } }

    @Test fun keyThenLateHatIsOneStep() {
        // the bug: key down and up, then the hat 40 ms later
        val s = Sim(); s.key(true); s.pass(48); s.key(false); s.pass(40); s.hatRaw = R; s.pass(64); s.hatRaw = null; s.pass(64)
        assertEquals(1, s.steps)
    }

    @Test fun hatFirstThenKeyIsOneStep() {
        val s = Sim(); s.hatRaw = R; s.pass(32); s.key(true); s.pass(80); s.key(false); s.pass(16); s.hatRaw = null; s.pass(64)
        assertEquals(1, s.steps)
    }

    @Test fun bothTogetherIsOneStep() {
        val s = Sim(); s.key(true); s.hatRaw = R; s.pass(96); s.hatRaw = null; s.key(false); s.pass(64)
        assertEquals(1, s.steps)
    }

    @Test fun twoQuickPressesAreTwoSteps() {
        val s = Sim()
        repeat(2) { s.key(true); s.pass(32); s.key(false); s.hatRaw = R; s.pass(32); s.hatRaw = null; s.pass(40) }
        assertEquals(2, s.steps)
    }

    @Test fun keysOnlyAndHatOnlyStillWork() {
        val k = Sim(); repeat(3) { k.key(true); k.pass(48); k.key(false); k.pass(400) }
        assertEquals(3, k.steps)
        val h = Sim(); repeat(3) { h.hatRaw = R; h.pass(48); h.hatRaw = null; h.pass(400) }
        assertEquals(3, h.steps)
    }

    @Test fun aHatLongAfterIsANewPress() {
        val m = PadMerge()
        assertTrue(m.keyDown(R, 0)); m.keyUp(R)
        assertNull("echo", m.hat(R, 100)); assertNull(m.hat(null, 150))
        assertEquals("a real hat press a second later", R, m.hat(R, 1200))
        assertFalse("and its key echo joins it", m.keyDown(R, 1210))
    }

    @Test fun everyScreenUsesIt() {
        val main = File("src/main/java/io/github/dakingeman/browserlab/MainActivity.kt").readText()
        assertFalse("the old one-frame skip is gone", main.contains("hatSkip"))
        assertEquals("both direction loops read the hat through PadMerge", 2, Regex("pad\\.hat\\(").findAll(main).count())
        assertTrue(main.contains("pad.keyDown(d, now)"))
    }
}
