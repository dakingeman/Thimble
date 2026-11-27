package io.github.dakingeman.browserlab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class SteeringTest {
    // A 3 x 3 grid of buttons, 100 wide, 40 tall, 20 apart: index = row * 3 + column
    private val grid = (0 until 9).map { i -> val c = i % 3; val r = i / 3; Box(c * 120f, r * 60f, c * 120f + 100f, r * 60f + 40f) }

    @Test fun hopMovesToTheNeighbourInAGrid() {
        assertEquals(5, Steering.hop(grid, grid[4], Dir.RIGHT, 4))
        assertEquals(3, Steering.hop(grid, grid[4], Dir.LEFT, 4))
        assertEquals(1, Steering.hop(grid, grid[4], Dir.UP, 4))
        assertEquals(7, Steering.hop(grid, grid[4], Dir.DOWN, 4))
    }

    @Test fun hopStopsAtTheEdge() {
        assertEquals(3, Steering.hop(grid, grid[2], Dir.RIGHT, 2))       // end of a row: on to the start of the next, in reading order
        assertEquals(-1, Steering.hop(grid, grid[8], Dir.RIGHT, 8))      // the very last one: nowhere to go
        assertEquals(-1, Steering.hop(grid, grid[0], Dir.LEFT, 0))
        assertEquals(-1, Steering.hop(grid, grid[0], Dir.UP, 0))
        assertEquals(-1, Steering.hop(grid, grid[6], Dir.DOWN, 6))
    }

    @Test fun betweenPiecesOfThePageStraightAheadComesFirst() {
        // a card in the left column: the next card sits right below, a link in the right column starts a little higher
        val card = Box(0f, 0f, 400f, 200f)
        val nextCard = Box(0f, 230f, 400f, 430f)
        val otherColumn = Box(440f, 205f, 700f, 230f)
        assertEquals(0, Steering.hop(listOf(nextCard, otherColumn), card, Dir.DOWN))
        // with nothing straight ahead, the thing off to the side is still reachable
        assertEquals(0, Steering.hop(listOf(otherColumn), card, Dir.DOWN))
    }

    // a paragraph, three lines of links, the way an article looks
    private val para = listOf(
        Box(300f, 0f, 380f, 22f), Box(420f, 0f, 560f, 22f), Box(900f, 0f, 1000f, 22f),          // line 1: 0 1 2
        Box(60f, 28f, 200f, 50f), Box(640f, 28f, 760f, 50f),                                     // line 2: 3 4
        Box(380f, 56f, 470f, 78f), Box(1100f, 56f, 1200f, 78f)                                   // line 3: 5 6
    )

    @Test fun leftAndRightReadThroughAParagraphInOrder() {
        var at = 0; val seen = mutableListOf(0)
        while (true) { val n = Steering.hop(para, para[at], Dir.RIGHT, at); if (n < 0) break; at = n; seen.add(n) }
        assertEquals(listOf(0, 1, 2, 3, 4, 5, 6), seen)                       // end of a line carries on at the start of the next
        seen.clear(); seen.add(6); at = 6
        while (true) { val n = Steering.hop(para, para[at], Dir.LEFT, at); if (n < 0) break; at = n; seen.add(n) }
        assertEquals(listOf(6, 5, 4, 3, 2, 1, 0), seen)
    }

    @Test fun upAndDownInAParagraphNeverSkipALine() {
        val one = IntArray(para.size) { 7 }                                   // all seven links sit in the same paragraph
        fun go(i: Int, d: Dir) = Steering.hop(para, para[i], d, i, one, 7)
        assertEquals(4, go(1, Dir.DOWN))             // under 420..560: line 2's 640..760, not line 3's link straight below
        assertEquals(3, go(0, Dir.DOWN))             // under 300..380: 60..200 is the nearer one on line 2
        assertEquals(5, go(3, Dir.DOWN))
        assertEquals(1, go(4, Dir.UP))
        assertEquals(4, go(6, Dir.UP))
        assertEquals(-1, go(5, Dir.DOWN))            // last line: nothing below in this paragraph
        // a link in another paragraph below is still reached from the last line
        val two = para + Box(60f, 140f, 300f, 162f); val blocks = IntArray(8) { if (it == 7) 9 else 7 }
        assertEquals(7, Steering.hop(two, two[5], Dir.DOWN, 5, blocks, 7))
    }

    @Test fun readingOrderStaysInsideOnePieceOfThePage() {
        // two menu entries side by side, each its own piece, and a paragraph below: right at the end of the menu stops
        val menu = listOf(Box(0f, 0f, 80f, 22f), Box(100f, 0f, 180f, 22f), Box(0f, 40f, 90f, 62f))
        assertEquals(-1, Steering.hop(menu, menu[1], Dir.RIGHT, 1, intArrayOf(1, 2, 3), 2))
        assertEquals(2, Steering.hop(menu, menu[1], Dir.DOWN, 1, intArrayOf(1, 2, 3), 2))
    }

    @Test fun rightDoesNotLeapToAFarAwayLine() {
        val from = Box(0f, 0f, 100f, 20f)
        assertEquals(-1, Steering.hop(listOf(Box(0f, 900f, 100f, 920f)), from, Dir.RIGHT))
    }

    @Test fun aLinkAheadCatchesThePointerBeforeOneAlreadyPassed() {
        val behind = Box(0f, 0f, 40f, 20f); val ahead = Box(70f, 0f, 120f, 20f)
        // pointer at x=52, moving right: 12 from the one behind, 18 from the one ahead; ahead wins
        assertEquals(1, Steering.catch(listOf(behind, ahead), 52f, 10f, 1f, 0f, 40f))
        // moving left, or standing still: the nearer one
        assertEquals(0, Steering.catch(listOf(behind, ahead), 52f, 10f, -1f, 0f, 40f))
        assertEquals(0, Steering.catch(listOf(behind, ahead), 52f, 10f, 0f, 0f, 40f))
        assertEquals(-1, Steering.catch(listOf(behind, ahead), 52f, 200f, 1f, 0f, 40f))      // nothing in reach
    }

    @Test fun nearestAndUnder() {
        assertEquals(4, Steering.nearest(grid, 170f, 80f))
        assertEquals(4, Steering.under(grid, 170f, 80f))
        assertEquals(-1, Steering.under(grid, 110f, 50f))       // in the gap between buttons
        val outer = Box(0f, 0f, 200f, 100f); val inner = Box(20f, 20f, 60f, 40f)
        assertEquals(1, Steering.under(listOf(outer, inner), 30f, 30f))   // the smaller one wins
        assertEquals(-1, Steering.nearest(emptyList(), 0f, 0f))
    }

    @Test fun snapPointStaysInsideTheBox() {
        val b = Box(100f, 100f, 300f, 140f)
        val (x, y) = b.nearestInside(50f, 400f, 10f)
        assertEquals(110f, x, 0.01f); assertEquals(130f, y, 0.01f)
        val tiny = Box(0f, 0f, 8f, 8f)
        val (tx, ty) = tiny.nearestInside(100f, 100f, 10f)
        assertTrue(tiny.contains(tx, ty)); assertEquals(4f, tx, 0.01f); assertEquals(4f, ty, 0.01f)
    }

    @Test fun stickCurveHasADeadZoneAndEndsAtFullSpeed() {
        assertEquals(0f, Steering.stickCurve(0.1f, 0.15f), 0.0001f)
        assertEquals(1f, Steering.stickCurve(1f, 0.15f), 0.0001f)
        assertTrue(Steering.stickCurve(0.5f, 0.15f) < 0.5f)       // gentle in the middle
        assertTrue(Steering.stickCurve(0.9f, 0.15f) > Steering.stickCurve(0.6f, 0.15f))
    }

    @Test fun aStickThatNeverQuiteReachesTheEdgeStillGivesFullSpeed() {
        assertEquals(1f, Steering.reach(0.94f, 0.15f), 0.0001f)            // many sticks stop a little short of 1
        assertEquals(1f, Steering.reach(0.99f, 0.15f), 0.0001f)
        assertEquals(0f, Steering.reach(0.15f, 0.15f), 0.0001f)
        assertEquals(0.5f, Steering.reach(0.545f, 0.15f), 0.001f)          // even in between, no jump at either end
        assertEquals(Steering.reach(0.6f, 0.15f), Steering.reach(-0.6f, 0.15f), 0.0001f)
    }

    @Test fun thePointerRisesSmoothlyWithThePush() {
        var last = 0f
        for (i in 0..100) {
            val g = Steering.pointerGain(i / 100f, 0.5f, 0f)
            assertTrue(g >= last - 0.0001f); assertTrue("no jump at ${i / 100f}", g - last < 0.03f); last = g
        }
        assertEquals(0f, Steering.pointerGain(0f, 0.5f, 0f), 0.0001f)
        assertEquals(1f, Steering.pointerGain(1f, 0.5f, 0f), 0.0001f)
    }

    @Test fun aQuickTapMovesAboutHalfAsFarAsBefore() {
        // distance covered by a full push of 0.1 s, at 120 frames a second, against the old flat speed
        var d = 0f; val dt = 1f / 120f
        for (i in 0 until 12) d += Steering.pointerGain(1f, i * dt, i * dt) * dt
        assertTrue("a 0.1 s tap covers ${d / 0.1f} of the old distance", d / 0.1f in 0.5f..0.66f)
        // after a third of a second it is at full speed, and a long push picks up to 1.6 times
        assertEquals(1f, Steering.pointerGain(1f, 0.3f, 0f), 0.0001f)
        assertEquals(1.6f, Steering.pointerGain(1f, 2f, 2f), 0.0001f)
        // speed never drops while a push goes on
        var last = 0f
        for (i in 0..240) { val g = Steering.pointerGain(1f, i * dt, i * dt); assertTrue(g >= last - 0.0001f); last = g }
    }

    @Test fun aSquareSticksDiagonalIsNotAHarderPush() {
        // a stick that reports (1, 1) on a full diagonal push: length 1.41
        assertEquals(1f, Steering.rounded(1f, 1f, 1.41f), 0.01f)
        assertEquals(1f, Steering.rounded(1f, 0f, 1.41f), 0.0001f)                 // straight pushes are untouched
        assertEquals(0.7f, Steering.rounded(0.7f, 0.7f, 1.41f), 0.01f)             // 70 % on both axes is a 70 % push, not a full one
        assertEquals(0.99f, Steering.rounded(0.7f, 0.7f, 1f), 0.01f)               // a round stick is left as it is
        assertEquals(0f, Steering.rounded(0f, 0f, 1.41f), 0f)
        assertEquals(Steering.rounded(-0.5f, 0.8f, 1.2f), Steering.rounded(0.5f, -0.8f, 1.2f), 0.0001f)
    }

    @Test fun theStickSpringingBackIsNotAPushTheOtherWay() {
        val s = Snapback(); val dt = 1f / 120f
        assertTrue(!s.ignore(0f, 1f, dt))                       // a firm push down
        assertTrue(!s.ignore(0f, 0f, dt))                       // let go: nothing to ignore
        assertTrue(s.ignore(0f, -0.25f, dt))                    // it overshoots upwards for a moment: ignored
        assertTrue(s.ignore(0.05f, -0.2f, dt))
        repeat(20) { s.ignore(0f, 0f, dt) }                     // a sixth of a second later
        assertTrue(!s.ignore(0f, -0.25f, dt))                   // a gentle push up now is meant
        // a firm push straight the other way is always meant
        assertTrue(!s.ignore(0f, 1f, dt)); assertTrue(!s.ignore(0f, -0.9f, dt))
        // a weak reading the same way as the push is the stick coming back, not a bounce
        assertTrue(!s.ignore(0f, -0.3f, dt))
    }

    @Test fun theOutlineFlowsFromPointerToFrameAndIsNeverBehindOnceThere() {
        val m = Morph(0.14f); val dt = 1f / 120f
        val ring = Shape(90f, 90f, 110f, 110f, 10f, 0f); val frame = Shape(200f, 80f, 400f, 120f, 6f, 1f)
        assertEquals(90f, m.step(ring, 1L, dt)!!.l, 0.0001f)                    // nothing before it: it is simply there
        var s = m.step(frame, 2L, dt)!!                                          // the pointer touches a link
        assertTrue("it starts from the ring and has already moved in the first frame", s.l > 90f && s.l < 130f)
        var last = s.l
        repeat(30) { s = m.step(frame, 2L, dt)!!; assertTrue(s.l >= last - 0.001f); last = s.l }
        assertEquals(200f, s.l, 0.0001f); assertEquals(6f, s.rad, 0.0001f); assertEquals(1f, s.frame, 0.0001f); assertTrue(m.settled)
        // the page scrolls: the frame's place changes every frame, and the outline is exactly on it, with no lag
        for (i in 1..20) { val t = Shape(200f, 80f - i * 22f, 400f, 120f - i * 22f, 6f, 1f); val d = m.step(t, 2L, dt)!!; assertEquals(t.t, d.t, 0.0001f) }
        // a new target while still on the way: it carries on from where it is, without a jump
        val a = m.step(ring, 1L, dt)!!; val b = m.step(frame, 2L, dt)!!
        assertTrue(abs(b.l - a.l) < 20f)
        // nothing to show: gone, and the next thing appears in place
        assertEquals(null, m.step(null, 0L, dt)); assertEquals(200f, m.step(frame, 2L, dt)!!.l, 0.0001f)
    }

    @Test fun theLitLinkStaysPutWhileThePointerIsStillOnIt() {
        val a = Box(0f, 0f, 100f, 20f); val b = Box(102f, 0f, 200f, 20f)     // two links almost touching
        val both = listOf(a, b)
        assertEquals(0, Steering.steadyFocus(both, 50f, 10f, -1, 4f))       // nothing lit yet: take what is under the pointer
        assertEquals(0, Steering.steadyFocus(both, 103f, 10f, 0, 4f))       // just over the border: still the first, no flicker
        assertEquals(1, Steering.steadyFocus(both, 110f, 10f, 0, 4f))       // clearly on the second: move on
        assertEquals(-1, Steering.steadyFocus(both, 50f, 60f, 0, 4f))       // off both: nothing lit
    }

    @Test fun aSmallLinkInsideABigOneCanStillBePicked() {
        val card = Box(0f, 0f, 300f, 200f); val button = Box(20f, 150f, 120f, 190f)
        assertEquals(1, Steering.steadyFocus(listOf(card, button), 60f, 170f, 0, 4f))
        assertEquals(0, Steering.steadyFocus(listOf(card, button), 200f, 50f, 0, 4f))
    }

    @Test fun theSameLinkIsFoundAgainAfterThePageIsReadAnew() {
        val old = Box(100f, 500f, 220f, 524f)
        val list = listOf(Box(0f, 0f, 50f, 20f), Box(100.5f, 500.4f, 220.2f, 524f), Box(100f, 530f, 220f, 554f))
        assertEquals(1, Steering.rematch(list, old, 2f, 16f))
        assertEquals(-1, Steering.rematch(listOf(Box(0f, 0f, 50f, 20f)), old, 2f, 16f))     // gone
        assertEquals(0, Steering.rematch(listOf(Box(104f, 505f, 226f, 530f)), old, 2f, 16f))  // moved a little: nearest centre
    }

    @Test fun scrollingStopsAtTheEndsOfThePage() {
        assertEquals(0f, Steering.clampScroll(10f, -50f, 1000f), 0.0001f)        // top
        assertEquals(1000f, Steering.clampScroll(990f, 50f, 1000f), 0.0001f)     // bottom
        assertEquals(1000f, Steering.clampScroll(1000f, 500f, 1000f), 0.0001f)   // already there: stays there
        assertEquals(0f, Steering.clampScroll(0f, 300f, 0f), 0.0001f)            // a page that does not scroll at all
        assertEquals(540f, Steering.clampScroll(500f, 40f, 1000f), 0.0001f)
    }

    @Test fun distanceIsZeroInside() {
        val b = Box(0f, 0f, 10f, 10f)
        assertEquals(0f, b.distanceTo(5f, 5f), 0.0001f)
        assertEquals(5f, b.distanceTo(15f, 5f), 0.0001f)
    }

    @Test fun thePushGoesToWhateverCanUseIt() {
        val up = 1; val down = 2; val left = 4; val right = 8
        // page and list can both go down: the page keeps the stick, unless the pointer was put on the list
        assertEquals(ScrollOn.PAGE, Steering.pickScroll(false, up or down, up or down, down))
        assertEquals(ScrollOn.INNER, Steering.pickScroll(true, up or down, up or down, down))
        // a sideways row under the pointer takes left and right even when the pointer was only carried there,
        // because the page has no use for a sideways push
        assertEquals(ScrollOn.INNER, Steering.pickScroll(false, up or down, right, right))
        assertEquals(ScrollOn.PAGE, Steering.pickScroll(false, up or down, right, down))
        // a row at its left end: nothing under the pointer can go left, so the page is asked for another row
        assertEquals(ScrollOn.SIDE, Steering.pickScroll(false, up or down, right, left))
        // a pop-up over a locked page: the page can't move, the pop-up can
        assertEquals(ScrollOn.INNER, Steering.pickScroll(false, 0, down, down))
        // a list at its end hands the next push to the page
        assertEquals(ScrollOn.PAGE, Steering.pickScroll(true, up or down, up, down))
        // nothing can go up: the page is named and nothing moves; no hunting for lists far from the pointer
        assertEquals(ScrollOn.PAGE, Steering.pickScroll(false, down, 0, up))
        // a page that itself scrolls sideways keeps sideways pushes
        assertEquals(ScrollOn.PAGE, Steering.pickScroll(false, up or down or right, 0, right))
    }

    @Test fun whichWayAPushLeads() {
        assertTrue(Steering.leadsSideways(1f, 0.2f, null)); assertTrue(!Steering.leadsSideways(0.2f, 1f, null))
        // held at a slant it keeps what it had, so the choice doesn't flicker
        assertTrue(Steering.leadsSideways(0.7f, 0.7f, true)); assertTrue(!Steering.leadsSideways(0.7f, 0.7f, false))
        assertEquals(8, Steering.pushBit(1f, 0f, true)); assertEquals(4, Steering.pushBit(-1f, 0f, true))
        assertEquals(1, Steering.pushBit(0f, -1f, false)); assertEquals(2, Steering.pushBit(0f, 1f, false))
    }

    @Test fun aLongPushPicksUpPace() {
        assertEquals(1f, Steering.boost(0f), 0.0001f); assertEquals(1f, Steering.boost(0.8f), 0.0001f)
        assertEquals(1.75f, Steering.boost(1.6f), 0.0001f); assertEquals(2.5f, Steering.boost(2.4f), 0.0001f); assertEquals(2.5f, Steering.boost(30f), 0.0001f)
    }

    @Test fun scrollSpeedPicksUpAndSettlesSmoothly() {
        val g = Glide(); val dt = 1f / 120f
        var last = 0f; var biggestStep = 0f
        repeat(60) { g.step(0f, 1000f, dt, 0.045f, 0.07f, 10f); biggestStep = maxOf(biggestStep, g.vy - last); assertTrue(g.vy >= last); last = g.vy }
        assertTrue("no jump to full speed in one frame", biggestStep < 250f)
        assertEquals(1000f, g.vy, 1f)                                             // full speed after half a second
        // let go: it slows, never reverses, and is fully still within half a second
        var frames = 0
        while (g.moving && frames < 200) { val before = g.vy; g.step(0f, 0f, dt, 0.045f, 0.07f, 10f); assertTrue(g.vy <= before && g.vy >= 0f); frames++ }
        assertTrue("stops within half a second, took $frames frames", frames in 2..60)
        assertEquals(0f, g.vy, 0f)
    }

    @Test fun lettingGoStopsThePageInTheSameFrame() {
        val g = Glide(); val dt = 1f / 120f
        repeat(60) { g.step(0f, 1000f, dt, 0.045f, 0f, 10f) }
        g.step(0f, 0f, dt, 0.045f, 0f, 10f); assertTrue("no coasting after letting go", !g.moving)
        // easing the stick back goes straight to the new speed, with nothing trailing behind
        repeat(60) { g.step(0f, 1000f, dt, 0.045f, 0f, 10f) }
        g.step(0f, 400f, dt, 0.045f, 0f, 10f); assertEquals(400f, g.vy, 0f)
    }

    @Test fun glideOffIsDirectAndTheSameAtAnyFrameRate() {
        val g = Glide()
        g.step(300f, -500f, 0.016f, 0f, 0f, 10f); assertEquals(300f, g.vx, 0f); assertEquals(-500f, g.vy, 0f)
        g.step(0f, 0f, 0.016f, 0f, 0f, 10f); assertTrue(!g.moving)
        // 60 and 120 frames a second reach the same speed after the same time
        val a = Glide(); val b = Glide()
        repeat(6) { a.step(0f, 1000f, 1f / 60f, 0.045f, 0.07f, 10f) }
        repeat(12) { b.step(0f, 1000f, 1f / 120f, 0.045f, 0.07f, 10f) }
        assertEquals(a.vy, b.vy, 1f)
    }

    @Test fun hittingAnEndDropsTheSpeedOnThatSideOnly() {
        val g = Glide()
        g.step(400f, 900f, 0.016f, 0f, 0f, 10f); g.stopY()
        assertEquals(0f, g.vy, 0f); assertEquals(400f, g.vx, 0f)
    }

    @Test fun theJumpEasesOut() {
        assertEquals(0f, Steering.easeOut(0f), 0.0001f); assertEquals(1f, Steering.easeOut(1f), 0.0001f)
        assertTrue(Steering.easeOut(0.5f) > 0.8f)                                 // most of the way in the first half
        var last = 0f; for (i in 1..20) { val v = Steering.easeOut(i / 20f); assertTrue(v >= last); last = v }
    }
}
