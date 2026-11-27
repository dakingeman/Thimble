package io.github.dakingeman.browserlab

import android.graphics.Path
import android.graphics.RectF
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** R102: turns SVG path text (M L H V C Q A Z, absolute and relative) into an Android Path, for the Lucide icons. */
object SvgPath {
    /** Several SVG elements, each starting fresh (a relative move in one is relative to 0,0), joined with "|". */
    fun parse(all: String): Path { val out = Path(); all.split('|').forEach { out.addPath(one(it)) }; return out }

    private fun one(d: String): Path {
        val p = Path()
        val tok = Regex("[MmLlHhVvCcQqAaZz]|-?(?:\\d+\\.?\\d*|\\.\\d+)(?:e-?\\d+)?").findAll(d).map { it.value }.toList()
        var i = 0; var cmd = 'M'; var x = 0f; var y = 0f; var sx = 0f; var sy = 0f
        fun num(): Float = tok[i++].toFloat()
        fun isNum() = i < tok.size && !tok[i][0].isLetter()
        while (i < tok.size) {
            if (!isNum()) cmd = tok[i++][0]
            val rel = cmd.isLowerCase()
            when (cmd.uppercaseChar()) {
                'M' -> { val nx = num() + (if (rel) x else 0f); val ny = num() + (if (rel) y else 0f); x = nx; y = ny; sx = x; sy = y; p.moveTo(x, y); cmd = if (rel) 'l' else 'L' }
                'L' -> { val nx = num() + (if (rel) x else 0f); val ny = num() + (if (rel) y else 0f); x = nx; y = ny; p.lineTo(x, y) }
                'H' -> { x = num() + (if (rel) x else 0f); p.lineTo(x, y) }
                'V' -> { y = num() + (if (rel) y else 0f); p.lineTo(x, y) }
                'C' -> { val ox = if (rel) x else 0f; val oy = if (rel) y else 0f
                    val x1 = num() + ox; val y1 = num() + oy; val x2 = num() + ox; val y2 = num() + oy; val nx = num() + ox; val ny = num() + oy
                    p.cubicTo(x1, y1, x2, y2, nx, ny); x = nx; y = ny }
                'A' -> { val rx0 = num(); val ry0 = num(); val rot = num(); val large = num() != 0f; val sweep = num() != 0f
                    val nx = num() + (if (rel) x else 0f); val ny = num() + (if (rel) y else 0f)
                    arc(p, x, y, rx0, ry0, rot, large, sweep, nx, ny); x = nx; y = ny }
                'Q' -> { val ox = if (rel) x else 0f; val oy = if (rel) y else 0f
                    val x1 = num() + ox; val y1 = num() + oy; val nx = num() + ox; val ny = num() + oy
                    p.quadTo(x1, y1, nx, ny); x = nx; y = ny }
                'Z' -> { p.close(); x = sx; y = sy }
                else -> i++
            }
        }
        return p
    }

    /** SVG's arc (end points) as Android's arc (an oval and angles). Lucide's arcs are circular and not rotated. */
    private fun arc(p: Path, x0: Float, y0: Float, rx0: Float, ry0: Float, rotDeg: Float, large: Boolean, sweep: Boolean, x1: Float, y1: Float) {
        if (rx0 == 0f || ry0 == 0f || (x0 == x1 && y0 == y1)) { p.lineTo(x1, y1); return }
        var r = abs(rx0)
        val dx = (x0 - x1) / 2f; val dy = (y0 - y1) / 2f
        val d2 = dx * dx + dy * dy
        if (d2 > r * r) r = sqrt(d2)
        val k = sqrt(((r * r - d2) / d2).coerceAtLeast(0f)) * (if (large == sweep) -1f else 1f)
        val cx = (x0 + x1) / 2f + k * dy; val cy = (y0 + y1) / 2f - k * dx
        fun ang(x: Float, y: Float) = Math.toDegrees(kotlin.math.atan2((y - cy).toDouble(), (x - cx).toDouble())).toFloat()
        val a0 = ang(x0, y0); var sw = ang(x1, y1) - a0
        if (sweep && sw < 0f) sw += 360f
        if (!sweep && sw > 0f) sw -= 360f
        p.arcTo(RectF(cx - r, cy - r, cx + r, cy + r), a0, sw, false)
    }
}
