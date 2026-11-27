package io.github.dakingeman.browserlab

import android.graphics.Paint
import android.graphics.Path

/**
 * The Thimble logo, version 2 (R207): generated from the brand kit (tools/appgen.js). Do not edit by hand; change the kit's
 * geo.js and run appgen.js. One centre, two measures: the line is 5 parts thick, every gap 4 parts (1 part = 5 units).
 */
object Logo {
    const val CX = 256f; const val CY = 266f; const val LW = 25f; const val GAP = 20f; const val RND = 6.25f
    const val R_THUMB = 60f; const val THUMB_END = 396f; const val LINE_END = 363.5f
    /** The square the logo sits in on the start page and at launch, in logo units. */
    const val BOX = 323.077f; const val BOX_X = 94.462f; const val BOX_Y = 94.938f
    /** The square for the mark in menus and cards. */
    const val MBOX = 328.664f; const val MBOX_X = 91.668f; const val MBOX_Y = 92.145f
    /** Where the logo's middle belongs, and how it is found: the thumb's top, how much each line adds above it, the base. */
    const val MID = 256.477f; const val TOP = 206f; const val STEP = 45f; const val FOOT = 396f
    /** A line along its middle: radius, where its curve ends (px, py from the centre), where its foot is (b, end), the lengths of its quarter-curve and its leg, and the length it has as a signal arc. */
    class Arch(val r: Float, val px: Float, val py: Float, val b: Float, val end: Float, val lq: Float, val ll: Float, val sig: Float) { val full get() = lq + ll }
    val OUTER = Arch(137.5f, 137.165f, 9.592f, 143.78f, 351f, 206.385f, 94.822f, 115.192f)
    val INNER = Arch(92.5f, 92.275f, 6.452f, 98.67f, 351f, 138.841f, 91.676f, 77.493f)
    /** The radius each line starts at when it leaves the thumb's tip as a signal. */
    const val INNER_FROM = 68.5f; const val OUTER_FROM = 92.5f
    val thumb: Path by lazy { SvgPath.parse("M196.146 261.815 A60 60 0 0 1 256 206 A60 60 0 0 1 315.854 261.815 L324.769 389.314 A6.25 6.25 0 0 1 318.535 396 L193.465 396 A6.25 6.25 0 0 1 187.231 389.314 Z") }
    val nail: Path by lazy { SvgPath.parse("M216.097 263.21 A40 40 0 0 1 256 226 A40 40 0 0 1 295.903 263.21 L297.029 279.314 A6.25 6.25 0 0 1 293.743 285.261 A80 80 0 0 1 256 294.723 A80 80 0 0 1 218.257 285.261 A6.25 6.25 0 0 1 214.971 279.314 Z") }
    /** Each line as two halves, from the top middle down to a foot. */
    val innerHalves: List<Path> by lazy { listOf(SvgPath.parse("M256 173.5 A92.5 92.5 0 0 0 163.725 259.548 L157.33 351"), SvgPath.parse("M256 173.5 A92.5 92.5 0 0 1 348.275 259.548 L354.67 351")) }
    val outerHalves: List<Path> by lazy { listOf(SvgPath.parse("M256 128.5 A137.5 137.5 0 0 0 118.835 256.408 L112.22 351"), SvgPath.parse("M256 128.5 A137.5 137.5 0 0 1 393.165 256.408 L399.78 351")) }
    /** R295 (Emre: "b looks nice lets polish it and use that"): the bug for Thimble's crash note. The small mark's thumb and nail
     *  as the bug's body, its foot rounded into a belly; six legs and two feelers drawn as lines of [BUG_LINE], 1/6 of the
     *  thumb's width, as in Lucide's bug. Made by R292-bug-icon-make.py (R294-B, middle legs halfway). */
    val bugBody: Path by lazy { SvgPath.parse("M170.495 260.021 A85.714 85.714 0 0 1 341.505 260.021 L345.6 318.0 C351.5 378.0 306.0 412.0 256.0 412.0 C206.0 412.0 160.5 378.0 166.4 318.0 Z M198.996 262.014 A57.143 57.143 0 0 1 256 208.857 A57.143 57.143 0 0 1 313.004 262.014 L314.612 285.02 A8.929 8.929 0 0 1 309.918 293.515 A114.286 114.286 0 0 1 256 307.034 A114.286 114.286 0 0 1 202.082 293.515 A8.929 8.929 0 0 1 197.388 285.02 Z").apply { fillType = Path.FillType.EVEN_ODD } }
    val bugLines: Path by lazy { SvgPath.parse("M178.4 262 C148.2 259.7 129.8 240.2 129.8 216.0|M174.2 321 L120.2 321|M191.8 380.6 L177.8 380.6 C153.7 381.7 134.1 402.4 134.1 426.6|M333.6 262 C363.8 259.7 382.2 240.2 382.2 216.0|M337.8 321 L391.8 321|M320.2 380.6 L334.2 380.6 C358.3 381.7 377.9 402.4 377.9 426.6|M215.8 196.3 L188.7 153.1|M296.2 196.3 L323.3 153.1") }
    const val BUG_LINE = 28f
    /** The square the bug is drawn in: its shape (x 106 to 406, y 139 to 441) at the small mark's share of its own square. */
    const val BUG_X = 70f; const val BUG_Y = 104f; const val BUG_SIDE = 372f
    /** The private tab's ghost: the thumb's outline with a hem of three lobes. Its box: x 186f to 326f or so, y 206f to 396f. */
    val ghost: Path by lazy {
        val body = SvgPath.parse("M193.99 382.25 L202.381 262.251 A53.75 53.75 0 0 1 256 212.25 A53.75 53.75 0 0 1 309.619 262.251 L318.01 382.25 A27.825 27.825 0 0 1 280.003 382.25 Q277.503 376.25 275.003 382.25 A27.825 27.825 0 0 1 236.997 382.25 Q234.497 376.25 231.997 382.25 A27.825 27.825 0 0 1 193.99 382.25 Z")
        val edge = Path(); Paint().apply { style = Paint.Style.STROKE; strokeWidth = 12.5f; strokeJoin = Paint.Join.ROUND }.getFillPath(body, edge)
        Path(body).apply { op(edge, Path.Op.UNION) }
    }
    const val GHOST_TOP = 206f; const val GHOST_MID_Y = 301f; const val GHOST_H = 190f
    const val EYE_DX = 21.25f; const val EYE_Y = 281f; const val EYE_RX = 13.75f; const val EYE_RY = 20f
    const val EYE_S_DX = 24f; const val EYE_S_RX = 18f; const val EYE_S_RY = 25f
    /** The small icon in one colour (one line, the thumb, the nail cut out), in the kit's 64..448 square. */
    val small: Path by lazy { SvgPath.parse("M100.227 343.326 L106.365 255.537 A150 150 0 0 1 256 116 A150 150 0 0 1 405.635 255.537 L411.773 343.326 A17.857 17.857 0 0 1 395.205 362.385 A17.857 17.857 0 0 1 376.146 345.817 L370.007 258.028 A114.286 114.286 0 0 0 256 151.714 A114.286 114.286 0 0 0 141.993 258.028 L135.854 345.817 A17.857 17.857 0 0 1 116.795 362.385 A17.857 17.857 0 0 1 100.227 343.326 Z|M170.495 260.021 A85.714 85.714 0 0 1 256 180.286 A85.714 85.714 0 0 1 341.505 260.021 L350.246 385.02 A8.929 8.929 0 0 1 341.339 394.571 L170.661 394.571 A8.929 8.929 0 0 1 161.754 385.02 Z|M198.996 262.014 A57.143 57.143 0 0 1 256 208.857 A57.143 57.143 0 0 1 313.004 262.014 L314.612 285.02 A8.929 8.929 0 0 1 309.918 293.515 A114.286 114.286 0 0 1 256 307.034 A114.286 114.286 0 0 1 202.082 293.515 A8.929 8.929 0 0 1 197.388 285.02 Z").apply { fillType = Path.FillType.EVEN_ODD } }
}
