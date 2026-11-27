package io.github.dakingeman.browserlab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** R100: the highlight's spring motion. No overshoot, no jumps, no lag behind a scrolling page. */
class HighlightMotionTest {
    private fun frame(l: Float, t: Float, r: Float, b: Float) = Shape(l, t, r, b, 6f, 1f)
    private val dt = 1f / 120f

    private fun run(m: SpringMorph, s: Shape, id: Long, frames: Int): List<Shape> = (0 until frames).map { m.step(s, id, dt)!! }

    @Test fun neverOvershootsANeighbour() {
        for (style in 1..2) {
            val m = SpringMorph(style); m.unit = 2.3f
            run(m, frame(0f, 0f, 100f, 40f), 1, 60)
            val path = run(m, frame(120f, 0f, 220f, 40f), 2, 60)
            assertTrue("style $style never passes the target", path.all { it.r <= 220.01f && it.l <= 120.01f })
            assertTrue("style $style arrives", abs(path.last().l - 120f) < 0.5f)
        }
    }

    @Test fun firstFrameAlreadyMoves() {   // a press shows its result in the very first frame
        val m = SpringMorph(2); m.unit = 2.3f
        run(m, frame(0f, 0f, 100f, 40f), 1, 60)
        val first = m.step(frame(120f, 0f, 220f, 40f), 2, dt)!!
        assertTrue(first.r > 100.5f)
    }

    @Test fun aNeighbourHopIsDoneInAboutATenthOfASecond() {
        val m = SpringMorph(2); m.unit = 2.3f
        run(m, frame(0f, 0f, 100f, 40f), 1, 60)
        val path = run(m, frame(120f, 0f, 220f, 40f), 2, 30)
        val at100ms = path[11]
        assertTrue("within 10 % of the way after 100 ms", abs(at100ms.l - 120f) < 12f)
    }

    @Test fun changingTargetMidMoveNeverJumps() {
        val m = SpringMorph(1); m.unit = 2.3f
        run(m, frame(0f, 0f, 100f, 40f), 1, 60)
        val a = run(m, frame(120f, 0f, 220f, 40f), 2, 4)
        val b = run(m, frame(240f, 0f, 340f, 40f), 3, 4)
        val all = a + b
        for (i in 1 until all.size) assertTrue("frame $i step", abs(all[i].l - all[i - 1].l) < 40f)
        assertTrue("keeps going the same way", b.zipWithNext().all { (p, q) -> q.l >= p.l })
    }

    @Test fun followsAScrollingPageWithoutLag() {
        val m = SpringMorph(2); m.unit = 2.3f
        run(m, frame(0f, 100f, 100f, 140f), 1, 60)
        for (k in 1..20) {
            val s = m.step(frame(0f, 100f - k * 15f, 100f, 140f - k * 15f), 1, dt)!!
            assertEquals(100f - k * 15f, s.t, 0.01f)
        }
    }

    @Test fun aFarJumpGrowsInPlaceAndLetsTheOldOneGo() {
        val m = SpringMorph(2); m.unit = 2.3f
        run(m, frame(0f, 0f, 100f, 40f), 1, 60)
        val first = m.step(frame(1600f, 900f, 1700f, 940f), 2, dt)!!
        assertTrue("the new frame starts at its own place", first.l > 1590f)
        assertTrue("the old one fades where it was", m.ghost != null && m.ghost!!.l < 10f)
        run(m, frame(1600f, 900f, 1700f, 940f), 2, 30)
        assertTrue("and is gone soon after", m.ghost == null)
    }

    @Test fun smallToBigNeverCoversMoreThanTheBigOne() {   // R100b: "dont scale in an unpleasant way or cover a lot of the screen"
        for (style in 1..2) for ((from, to) in listOf(frame(0f, 0f, 40f, 20f) to frame(200f, 100f, 800f, 500f), frame(200f, 100f, 800f, 500f) to frame(900f, 600f, 940f, 620f), frame(100f, 50f, 300f, 90f) to frame(100f, 0f, 1500f, 120f))) {
            val m = SpringMorph(style); m.unit = 2.3f
            run(m, from, 1, 60)
            val big = maxOf(to.r - to.l, from.r - from.l) + 10f * 2.3f + 0.5f; val tall = maxOf(to.b - to.t, from.b - from.t) + 10f * 2.3f + 0.5f
            run(m, to, 2, 40).forEachIndexed { i, s -> assertTrue("style $style frame $i width ${s.r - s.l}", s.r - s.l <= big); assertTrue("style $style frame $i height ${s.b - s.t}", s.b - s.t <= tall) }
        }
    }

    @Test fun aNeighbourHopStretchesOnlyALittle() {
        val m = SpringMorph(2); m.unit = 2.3f
        run(m, frame(0f, 0f, 100f, 40f), 1, 60)
        run(m, frame(120f, 0f, 220f, 40f), 2, 30).forEach { assertTrue(it.r - it.l <= 100f + 10f * 2.3f + 0.5f) }
    }
}
