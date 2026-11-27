package io.github.dakingeman.browserlab

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** A rectangle on the page or the screen. Plain numbers, no Android types, so it can be tested on its own. */
data class Box(val l: Float, val t: Float, val r: Float, val b: Float) {
    val cx get() = (l + r) / 2f
    val cy get() = (t + b) / 2f
    val w get() = r - l
    val h get() = b - t

    fun contains(x: Float, y: Float) = x >= l && x <= r && y >= t && y <= b
    fun offset(dx: Float, dy: Float) = Box(l + dx, t + dy, r + dx, b + dy)

    /** Distance from a point to this box; 0 when the point is inside. */
    fun distanceTo(x: Float, y: Float): Float {
        val dx = max(max(l - x, 0f), x - r)
        val dy = max(max(t - y, 0f), y - b)
        return hypot(dx, dy)
    }

    /** The spot inside the box closest to (x, y), kept [inset] away from the edges when the box is big enough. */
    fun nearestInside(x: Float, y: Float, inset: Float): Pair<Float, Float> {
        val ix = min(inset, w / 2f)
        val iy = min(inset, h / 2f)
        return Pair(x.coerceIn(l + ix, r - ix), y.coerceIn(t + iy, b - iy))
    }
}

enum class Dir(val dx: Int, val dy: Int) { LEFT(-1, 0), RIGHT(1, 0), UP(0, -1), DOWN(0, 1) }

/** An outline on screen: the round pointer ([frame] 0) or the frame around a link ([frame] 1), or something in between. */
class Shape(val l: Float, val t: Float, val r: Float, val b: Float, val rad: Float, val frame: Float)

/**
 * One outline that is either the pointer or the frame around a link, and flows from one into the other instead of
 * one vanishing and the other appearing. Whenever what it should be changes (pointer to link, link to link, link back
 * to pointer), it starts from exactly what was drawn last and settles on the new thing in [seconds]. Once settled it
 * is the target itself every frame, so it never trails a moving page.
 */
class Morph(private var seconds: Float = 0.14f) {
    /** Screen pixels per dp, so the timing below means the same on every screen. */
    var unit = 1f
    private var id = Long.MIN_VALUE
    private var last: Shape? = null
    private var dl = 0f; private var dt = 0f; private var dr = 0f; private var db = 0f; private var drad = 0f; private var dframe = 0f
    private var u = 1f
    val settled get() = u >= 1f

    fun step(target: Shape?, targetId: Long, seconds_passed: Float): Shape? {
        if (target == null) { last = null; id = Long.MIN_VALUE; u = 1f; return null }
        val prev = last
        if (targetId != id) {
            id = targetId
            if (prev != null) {
                // the time to get there fits the move (R94): a hop to a neighbour is quick (about 80 ms), a jump across the
                // screen or to something much bigger or smaller takes a little longer (up to 170 ms), and a move that starts
                // while the last one is still under way never takes longer than 100 ms, so held directions never lag behind
                val dist = kotlin.math.hypot((prev.l + prev.r - target.l - target.r) / 2f, (prev.t + prev.b - target.t - target.b) / 2f) / unit
                val a0 = max(1f, (prev.r - prev.l) * (prev.b - prev.t)); val a1 = max(1f, (target.r - target.l) * (target.b - target.t))
                val size = kotlin.math.abs(kotlin.math.ln(a1 / a0))
                seconds = (0.075f + dist * 0.00022f + size * 0.018f).coerceIn(0.075f, 0.17f)
                if (u < 1f) seconds = min(seconds, 0.10f)
                dl = prev.l - target.l; dt = prev.t - target.t; dr = prev.r - target.r; db = prev.b - target.b
                drad = prev.rad - target.rad; dframe = prev.frame - target.frame; u = 0f
            } else u = 1f                               // nothing was on screen: it simply appears
        }
        if (u < 1f) u = min(1f, u + seconds_passed / seconds)
        val k = if (u >= 1f) 0f else 1f - Steering.easeOut(u)
        val s = Shape(target.l + dl * k, target.t + dt * k, target.r + dr * k, target.b + db * k, target.rad + drad * k, (target.frame + dframe * k).coerceIn(0f, 1f))
        last = s
        return s
    }
}

/**
 * R100: the highlight as something with weight. Every edge of the outline rides a critically damped spring (it never
 * overshoots or wobbles), so a new target mid-move carries on from the speed it already has instead of starting over.
 * [style] 1 (Spring) moves all four edges together. [style] 2 (Stretch) lets the edge on the side it is heading for
 * lead and the far edge follow, so it reads like a drop of liquid flowing to the next link; a jump far across the
 * screen doesn't sweep over the page: the old frame lets go where it was ([ghost]) while the new one grows in place.
 * While the target only moves with the page (same link, page scrolling), the outline moves with it rigidly: no lag.
 */
class SpringMorph(var style: Int = 2) {
    var unit = 1f
    /** A frame letting go after a far jump: drawn at [ghostAlpha], shrinking a touch as it fades. */
    var ghost: Shape? = null; private set
    var ghostAlpha = 0f; private set
    private var id = Long.MIN_VALUE
    private val x = FloatArray(6); private val v = FloatArray(6); private val goal = FloatArray(6); private val w = FloatArray(6)
    private var have = false
    private var maxW = 0f; private var maxH = 0f      // the widest and tallest it may get on the way (R100b)
    val settled get() = !have || (0 until 6).all { abs(x[it] - goal[it]) < 0.3f && abs(v[it]) < 5f }

    fun step(target: Shape?, targetId: Long, dt: Float): Shape? {
        stepGhost(dt)
        if (target == null) { have = false; id = Long.MIN_VALUE; return null }
        val t = floatArrayOf(target.l, target.t, target.r, target.b, target.rad, target.frame)
        val base = 46f * (if (style == 2) 1.05f else 1f)          // rad/s: a hop to a neighbour is 90 % there in 100 ms, even its far edge
        if (!have) {
            // nothing was on screen: it grows in from 88 % around its centre (quick, about 80 ms), never pops
            val cx = (target.l + target.r) / 2f; val cy = (target.t + target.b) / 2f; val k = 0.88f
            x[0] = cx + (target.l - cx) * k; x[1] = cy + (target.t - cy) * k; x[2] = cx + (target.r - cx) * k; x[3] = cy + (target.b - cy) * k
            x[4] = target.rad; x[5] = target.frame
            for (i in 0 until 6) { v[i] = 0f; goal[i] = t[i]; w[i] = 46f }
            have = true; id = targetId; maxW = 0f; maxH = 0f
        } else if (targetId != id) {
            id = targetId
            val dx = ((t[0] + t[2]) - (goal[0] + goal[2])) / 2f; val dy = ((t[1] + t[3]) - (goal[1] + goal[3])) / 2f
            val dist = hypot((t[0] + t[2]) / 2f - (x[0] + x[2]) / 2f, (t[1] + t[3]) / 2f - (x[1] + x[3]) / 2f) / unit
            if (style == 2 && dist > 420f && x[5] > 0.5f && t[5] > 0.5f) {
                // a far jump between two links: let the old frame go where it is, grow the new one in place
                ghost = Shape(x[0], x[1], x[2], x[3], x[4], x[5]); ghostAlpha = 1f
                val cx = (t[0] + t[2]) / 2f; val cy = (t[1] + t[3]) / 2f; val k = 0.9f
                x[0] = cx + (t[0] - cx) * k; x[1] = cy + (t[1] - cy) * k; x[2] = cx + (t[2] - cx) * k; x[3] = cy + (t[3] - cy) * k
                x[4] = t[4]; x[5] = t[5]; for (i in 0 until 6) v[i] = 0f
                for (i in 0 until 6) w[i] = 44f
            } else {
                // a bigger move takes a little longer (up to about 160 ms), so a long slide never looks like a jump cut
                val slow = (1f / (1f + max(0f, dist - 200f) / 900f)).coerceIn(0.6f, 1f)
                for (i in 0 until 6) w[i] = base * slow
                // R100b ("not overly animated"): only a hop between things of about the same size stretches, and only a
                // little; going from small to big (or back) all edges move together, so it never balloons over the page
                val a0 = max(1f, (x[2] - x[0]) * (x[3] - x[1])); val a1 = max(1f, (t[2] - t[0]) * (t[3] - t[1]))
                val similar = max(a0 / a1, a1 / a0) < 1.6f
                if (style == 2 && similar) {
                    // the side it is heading for leads, the far side follows
                    val lead = 1.3f; val trail = 0.92f
                    if (abs(dx) > 0.5f) { w[2] *= if (dx > 0) lead else trail; w[0] *= if (dx > 0) trail else lead }
                    if (abs(dy) > 0.5f) { w[3] *= if (dy > 0) lead else trail; w[1] *= if (dy > 0) trail else lead }
                }
                w[4] = base; w[5] = base * 1.2f
            }
            for (i in 0 until 6) goal[i] = t[i]
            // on the way it is never wider or taller than the bigger of where it was and where it goes, plus a hair
            maxW = max(x[2] - x[0], t[2] - t[0]) + 10f * unit; maxH = max(x[3] - x[1], t[3] - t[1]) + 10f * unit
        } else {
            // same link: if it moved (the page scrolled), the whole outline moves with it at once
            val ox = ((t[0] + t[2]) - (goal[0] + goal[2])) / 2f; val oy = ((t[1] + t[3]) - (goal[1] + goal[3])) / 2f
            if (ox != 0f || oy != 0f) { x[0] += ox; x[2] += ox; x[1] += oy; x[3] += oy; ghost?.let { ghost = Shape(it.l + ox, it.t + oy, it.r + ox, it.b + oy, it.rad, it.frame) } }
            for (i in 0 until 6) goal[i] = t[i]
        }
        for (i in 0 until 6) spring(i, dt)
        // never bigger than allowed: the edge still furthest from home is pulled in
        if (maxW > 0f && x[2] - x[0] > maxW) { val over = x[2] - x[0] - maxW; if (abs(x[0] - goal[0]) > abs(x[2] - goal[2])) { x[0] += over; v[0] = v[2] } else { x[2] -= over; v[2] = v[0] } }
        if (maxH > 0f && x[3] - x[1] > maxH) { val over = x[3] - x[1] - maxH; if (abs(x[1] - goal[1]) > abs(x[3] - goal[3])) { x[1] += over; v[1] = v[3] } else { x[3] -= over; v[3] = v[1] } }
        // never inside out, however the edges lead and follow
        if (x[2] < x[0]) { val m = (x[0] + x[2]) / 2f; x[0] = m; x[2] = m }
        if (x[3] < x[1]) { val m = (x[1] + x[3]) / 2f; x[1] = m; x[3] = m }
        return Shape(x[0], x[1], x[2], x[3], max(0f, x[4]), x[5].coerceIn(0f, 1f))
    }

    /** Critically damped spring, solved exactly for the time step, so it is the same at 60 Hz, 120 Hz or a late frame. */
    private fun spring(i: Int, dt: Float) {
        val om = w[i]; val x0 = x[i] - goal[i]; val v0 = v[i]
        val e = exp(-om * dt); val c = v0 + om * x0
        x[i] = goal[i] + (x0 + c * dt) * e
        v[i] = (v0 - om * c * dt) * e
        if (abs(x[i] - goal[i]) < 0.05f && abs(v[i]) < 1f) { x[i] = goal[i]; v[i] = 0f }
    }

    private fun stepGhost(dt: Float) {
        val g = ghost ?: return
        ghostAlpha -= dt / 0.11f
        if (ghostAlpha <= 0f) { ghost = null; ghostAlpha = 0f; return }
        val k = 1.5f * unit * dt / 0.11f
        ghost = Shape(g.l + k, g.t + k, g.r - k, g.b - k, g.rad, g.frame)
    }
}

/**
 * Thumbsticks spring back when let go, and often overshoot the middle for a moment. That reads as a tiny push the
 * other way: the page bounces, the pointer twitches. For a short moment after a firm push, weak readings that point
 * the opposite way are ignored.
 */
class Snapback(private val window: Float = 0.12f, private val firm: Float = 0.6f) {
    private var dx = 0f; private var dy = 0f; private var since = 1f
    fun ignore(x: Float, y: Float, seconds_passed: Float): Boolean {
        val m = hypot(x, y)
        if (m >= firm) { dx = x / m; dy = y / m; since = 0f; return false }
        since += seconds_passed
        return since < window && m > 0f && x * dx + y * dy < 0f
    }
}

/** What the right stick is scrolling during one push: the page, a list or pop-up that scrolls on its own, or (SIDE) a sideways row the page is still being asked for. */
enum class ScrollOn { PAGE, INNER, SIDE }

/**
 * Scroll speed that picks up and settles smoothly instead of jumping. Each frame the speed moves part of the way
 * towards what the stick asks for; [rise] and [fall] are how long that takes (seconds) when speeding up and when
 * slowing down. 0 means no smoothing at all.
 */
class Glide {
    var vx = 0f; private set
    var vy = 0f; private set
    val moving get() = vx != 0f || vy != 0f

    fun step(wantX: Float, wantY: Float, dt: Float, rise: Float, fall: Float, rest: Float) {
        val speedingUp = hypot(wantX, wantY) >= hypot(vx, vy)
        val tau = if (speedingUp) rise else fall
        val k = if (tau <= 0f) 1f else 1f - exp(-dt / tau)
        vx += (wantX - vx) * k; vy += (wantY - vy) * k
        if (wantX == 0f && wantY == 0f && hypot(vx, vy) < rest) { vx = 0f; vy = 0f }      // slow enough: stop for good
    }

    /** The page hit an end on this axis: drop the speed there, so nothing is stored up against the end. */
    fun stopX() { vx = 0f }
    fun stopY() { vy = 0f }
    fun stop() { vx = 0f; vy = 0f }
}

object Steering {

    /** The target closest to a point, or -1 when there is none. */
    fun nearest(targets: List<Box>, x: Float, y: Float): Int {
        var best = -1
        var bestD = Float.MAX_VALUE
        for (i in targets.indices) {
            val d = targets[i].distanceTo(x, y)
            if (d < bestD) { bestD = d; best = i }
        }
        return best
    }

    /** The target under a point. When links sit inside each other, the smallest one wins. */
    fun under(targets: List<Box>, x: Float, y: Float): Int {
        var best = -1
        var bestArea = Float.MAX_VALUE
        for (i in targets.indices) {
            val b = targets[i]
            if (b.contains(x, y)) {
                val area = b.w * b.h
                if (area < bestArea) { bestArea = area; best = i }
            }
        }
        return best
    }

    /**
     * Where one press in a direction should land, starting from [from]. -1 when nothing lies that way.
     *
     * [blocks] says which piece of the page each target sits in (a paragraph, a row of buttons, a grid); targets in the
     * same piece share a number, and [fromBlock] is the piece we start in. Inside one piece the links are read like text:
     *  - left and right move along the line, and at its end carry on at the start of the next line (or the end of the one before);
     *  - up and down go to the very next line and take what is closest sideways there, never skipping a line.
     * Between pieces, up and down prefer what is straight ahead; something far off to the side ([sideLimit] and more)
     * only wins when nothing else lies that way.
     */
    fun hop(targets: List<Box>, from: Box, dir: Dir, skip: Int = -1, blocks: IntArray? = null, fromBlock: Int = -1,
            sideLimit: Float = 320f, wrapReach: Float = 220f): Int =
        if (dir.dx != 0) hopAlong(targets, from, dir, skip, blocks, fromBlock, wrapReach)
        else hopAcross(targets, from, dir, skip, blocks, fromBlock, sideLimit)

    /** Two boxes sit on the same line when they share at least 40 % of the lower one's height. */
    private fun sameLine(a: Box, b: Box): Boolean {
        val shared = min(a.b, b.b) - max(a.t, b.t)
        return shared >= 0.4f * min(a.h, b.h)
    }

    private fun together(blocks: IntArray?, i: Int, fromBlock: Int) = blocks == null || fromBlock < 0 || blocks[i] == fromBlock

    private fun hopAlong(targets: List<Box>, from: Box, dir: Dir, skip: Int, blocks: IntArray?, fromBlock: Int, wrapReach: Float): Int {
        val right = dir == Dir.RIGHT
        var best = -1; var bestGap = Float.MAX_VALUE; var bestOff = Float.MAX_VALUE
        for (i in targets.indices) {
            if (i == skip) continue
            val c = targets[i]
            if (!sameLine(c, from)) continue
            val beyond = if (right) c.cx > from.cx + 1f && c.r > from.r + 1f else c.cx < from.cx - 1f && c.l < from.l - 1f
            if (!beyond) continue
            val gap = if (right) max(0f, c.l - from.r) else max(0f, from.l - c.r)
            val off = abs(c.cy - from.cy)
            if (gap < bestGap - 0.5f || (abs(gap - bestGap) <= 0.5f && off < bestOff)) { best = i; bestGap = gap; bestOff = off }
        }
        if (best >= 0) return best

        // the line has ended: carry on in reading order, inside the same piece of the page
        val reach = max(3f * from.h, wrapReach)
        var lead = -1
        for (i in targets.indices) {
            if (i == skip || !together(blocks, i, fromBlock)) continue
            val c = targets[i]
            if (sameLine(c, from)) continue
            val away = if (right) c.t - from.b else from.t - c.b                    // how far below (or above) that line starts
            if (away < -0.6f * min(c.h, from.h) || away > reach) continue
            if (if (right) c.cy <= from.cy else c.cy >= from.cy) continue
            if (lead < 0) { lead = i; continue }
            val l = targets[lead]
            if (sameLine(c, l)) { if (if (right) c.l < l.l else c.r > l.r) lead = i }   // first on that line (or last, going left)
            else if (if (right) c.t < l.t else c.b > l.b) lead = i                   // a nearer line
        }
        return lead
    }

    private fun hopAcross(targets: List<Box>, from: Box, dir: Dir, skip: Int, blocks: IntArray?, fromBlock: Int, sideLimit: Float): Int {
        val down = dir == Dir.DOWN
        fun beyond(c: Box) = if (down) c.cy > from.cy + 1f && c.b > from.b + 1f else c.cy < from.cy - 1f && c.t < from.t - 1f
        fun ahead(c: Box) = if (down) max(0f, c.t - from.b) else max(0f, from.t - c.b)

        // inside the same piece of the page: the very next line, and on it whatever is closest sideways
        if (blocks != null && fromBlock >= 0) {
            var first = -1
            for (i in targets.indices) {
                if (i == skip || blocks[i] != fromBlock) continue
                val c = targets[i]
                if (!beyond(c) || sameLine(c, from)) continue
                if (first < 0 || ahead(c) < ahead(targets[first])) first = i
            }
            if (first >= 0) {
                var best = first; var bestSide = gap(targets[first].l, targets[first].r, from.l, from.r); var bestOff = abs(targets[first].cx - from.cx)
                for (i in targets.indices) {
                    if (i == skip || i == first || blocks[i] != fromBlock) continue
                    val c = targets[i]
                    if (!beyond(c) || sameLine(c, from) || !sameLine(c, targets[first])) continue
                    val side = gap(c.l, c.r, from.l, from.r); val off = abs(c.cx - from.cx)
                    if (side < bestSide - 0.5f || (abs(side - bestSide) <= 0.5f && off < bestOff)) { best = i; bestSide = side; bestOff = off }
                }
                return best
            }
        }

        // between pieces: what is straight ahead comes first
        var best = -1; var bestCost = Float.MAX_VALUE
        for (i in targets.indices) {
            if (i == skip) continue
            val c = targets[i]
            if (!beyond(c)) continue
            val side = gap(c.l, c.r, from.l, from.r)
            if (side > 0f && sameLine(c, from)) continue                             // a neighbour on this line, not something above or below
            val cost = ahead(c) + side * 0.5f + (if (side > 0f) 12f else 0f) + max(0f, side - sideLimit) * 3f + abs(c.cx - from.cx) * 0.02f
            if (cost < bestCost) { bestCost = cost; best = i }
        }
        return best
    }

    /**
     * Which link catches the pointer when the stick is let go: the nearest one within [reach], but one that lies the way
     * the pointer was heading wins over one it has already passed. -1 when none is close enough.
     */
    fun catch(boxes: List<Box>, x: Float, y: Float, headX: Float, headY: Float, reach: Float): Int {
        var best = -1; var bestScore = Float.MAX_VALUE
        val hm = hypot(headX, headY)
        for (i in boxes.indices) {
            val d = boxes[i].distanceTo(x, y)
            if (d > reach) continue
            var score = d
            if (hm > 0f && d > 0f) {
                val (nx, ny) = boxes[i].nearestInside(x, y, 0f)
                val along = ((nx - x) * headX + (ny - y) * headY) / (hm * d)        // 1 straight ahead, -1 straight behind
                score = d * (1.25f - 0.5f * along)
            }
            if (score < bestScore) { bestScore = score; best = i }
        }
        return best
    }

    /**
     * Keeps the lit link steady while the pointer moves. It stays on the current link as long as the pointer is
     * still on it (with a little [slack] around it), and only moves on to a clearly smaller link sitting inside it.
     */
    fun steadyFocus(boxes: List<Box>, x: Float, y: Float, current: Int, slack: Float): Int {
        val cand = under(boxes, x, y)
        if (current !in boxes.indices) return cand
        val c = boxes[current]
        val stillOn = x >= c.l - slack && x <= c.r + slack && y >= c.t - slack && y <= c.b + slack
        if (!stillOn) return cand
        if (cand < 0 || cand == current) return current
        val k = boxes[cand]
        val inside = k.l >= c.l - 1f && k.r <= c.r + 1f && k.t >= c.t - 1f && k.b <= c.b + 1f
        return if (inside && k.w * k.h < c.w * c.h * 0.8f) cand else current
    }

    /**
     * Magnetic steering, R96: like [steadyFocus], but the gaps between things don't go dark. When the pointer is over
     * nothing, the thing just ahead of it (where it will be in a moment, in the direction it is moving) within [reach]
     * is lit already. So moving from card to card the frame goes straight across, with no ring flashing in the gap and no
     * need to push all the way into the next card.
     */
    fun steadyFocusAhead(boxes: List<Box>, x: Float, y: Float, hx: Float, hy: Float, moving: Boolean, current: Int, slack: Float, reach: Float): Int {
        val held = steadyFocus(boxes, x, y, current, slack)
        if (held >= 0 || !moving) return held
        val ax = x + hx * reach * 0.7f; val ay = y + hy * reach * 0.7f
        var best = -1; var bestD = reach
        for (i in boxes.indices) {
            val d = boxes[i].distanceTo(ax, ay)
            if (d < bestD && boxes[i].distanceTo(x, y) <= reach * 1.4f) { bestD = d; best = i }
        }
        return best
    }

    /**
     * Finds the same link again after the page has been read anew: first by an (almost) identical box,
     * then by the nearest centre within [near]. -1 when it is gone.
     */
    fun rematch(boxes: List<Box>, old: Box, tol: Float, near: Float): Int {
        for (i in boxes.indices) {
            val b = boxes[i]
            if (abs(b.l - old.l) <= tol && abs(b.t - old.t) <= tol && abs(b.r - old.r) <= tol && abs(b.b - old.b) <= tol) return i
        }
        var best = -1
        var bestD = near
        for (i in boxes.indices) {
            val d = hypot(boxes[i].cx - old.cx, boxes[i].cy - old.cy)
            if (d < bestD) { bestD = d; best = i }
        }
        return best
    }

    /** A scroll step that never leaves the page: returns the new position, held between 0 and [max]. */
    fun clampScroll(pos: Float, delta: Float, max: Float): Float = (pos + delta).coerceIn(0f, if (max > 0f) max else 0f)

    /** Which way a push points, as one bit: 1 up, 2 down, 4 left, 8 right. [sideways] says which axis leads. */
    fun pushBit(sx: Float, sy: Float, sideways: Boolean): Int = if (sideways) (if (sx < 0f) 4 else 8) else (if (sy < 0f) 1 else 2)

    /** Does the push lead sideways? A little stickiness ([was]) stops it flipping when the stick is held at a slant. */
    fun leadsSideways(sx: Float, sy: Float, was: Boolean?): Boolean = when {
        abs(sx) > abs(sy) * 1.4f -> true
        abs(sy) > abs(sx) * 1.4f -> false
        else -> was ?: (abs(sx) > abs(sy))
    }

    /**
     * Decides what a push on the right stick scrolls. The push goes to whatever can use it:
     *  - the list or pop-up under the pointer, if it can move that way and either the page can't, or the pointer was
     *    put there on purpose ([aimed]);
     *  - else the page, if it can move that way;
     *  - else, for a sideways push, the nearest row on screen that scrolls sideways ([ScrollOn.SIDE]: the page is asked);
     *  - else the page (nothing moves).
     * [pageCan], [innerCan] and [bit] use 1 up, 2 down, 4 left, 8 right.
     */
    fun pickScroll(aimed: Boolean, pageCan: Int, innerCan: Int, bit: Int): ScrollOn = when {
        innerCan and bit != 0 && (aimed || pageCan and bit == 0) -> ScrollOn.INNER
        pageCan and bit != 0 -> ScrollOn.PAGE
        bit >= 4 -> ScrollOn.SIDE
        else -> ScrollOn.PAGE
    }

    /** A long, full push picks up pace: normal speed for the first 0.8 s, then up to 2.5 times as fast after 2.4 s. */
    fun boost(heldSeconds: Float): Float = 1f + ((heldSeconds - 0.8f) / 1.6f).coerceIn(0f, 1f) * 1.5f

    /** Fast at first, gentle at the end: 0..1 in, 0..1 out. Used for the jump to the top or bottom. */
    fun easeOut(t: Float): Float { val k = 1f - t.coerceIn(0f, 1f); return 1f - k * k * k }

    /** Gap between two ranges on one axis; 0 when they overlap. */
    private fun gap(a0: Float, a1: Float, b0: Float, b1: Float): Float = max(0f, max(a0 - b1, b0 - a1))

    /**
     * How far the stick is pushed, 0..1, after cutting off both ends of its travel: nothing inside the dead zone in the
     * middle (a resting stick is never exactly at zero), and full from [outer] on (most sticks never quite reach 1, so
     * without this the top speed would be out of reach). In between it rises evenly, with no jump at either end.
     */
    fun reach(raw: Float, dead: Float, outer: Float = OUTER): Float = ((abs(raw) - dead) / (outer - dead)).coerceIn(0f, 1f)

    /** Scrolling's answer to the stick: gentle at first and quick at the end, so small moves are precise. */
    fun stickCurve(raw: Float, dead: Float): Float { val n = reach(raw, dead); return n * n }

    /**
     * How far a stick is really pushed when its readings form a square and not a circle. Many handhelds report both
     * axes at full on a diagonal (a length of 1.41 where 1 is "full"), so a diagonal push would count as full long
     * before the stick reaches its edge. [diag] is the longest reading this stick has ever given (1 for a round stick,
     * up to 1.41 for a square one); the result is 1 at the edge in every direction.
     */
    fun rounded(x: Float, y: Float, diag: Float): Float {
        val m = hypot(x, y)
        if (m < 0.0001f) return 0f
        val s = 2f * x * y / (m * m)                 // 0 along an axis, 1 or -1 on a diagonal
        return m / (1f + (diag.coerceIn(1f, 1.42f) - 1f) * s * s)
    }

    /**
     * The pointer's answer to the stick, as a share of the chosen pointer speed. Built for how the stick is really
     * used (measured on the Odin: about 70 % of the time it is pushed all the way): control comes from how long you
     * push, not how far.
     *  - A push starts at half speed and reaches full speed after 0.3 s, so a quick tap moves about half as far.
     *  - Held at a full push it then picks up to 1.6 times over the next second, for long trips.
     *  - A partial push is gentler still (the push squared).
     * [x] is [reach]; [held] is how long the stick has been pushed at all, [heldFull] how long at a full push (seconds).
     */
    fun pointerGain(x: Float, held: Float, heldFull: Float): Float {
        // R95: a partial push answers more: the curve is x^1.6 (was x^2), so half a push moves about 30 % faster.
        // The short tap stays as it was (starts at half speed, full after 0.3 s): fine aiming keeps working.
        val k = (held / 0.3f).coerceIn(0f, 1f)
        val start = 0.5f + 0.5f * k * k * (3f - 2f * k)
        return x.toDouble().pow(1.6).toFloat() * start * (1f + min(heldFull, 1f) * 0.6f)
    }

    const val OUTER = 0.94f
}
