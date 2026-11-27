package io.github.dakingeman.browserlab

import android.view.animation.PathInterpolator

/**
 * R210: every design number of the app, in one place (the rulebook is DESIGN_GUIDE.md, next to the project).
 *
 * It is built like the logo. The logo counts in parts (1 part = 5 units: the line is 5 parts, every gap 4). The app counts
 * in parts too: 1 part = 4 dp, and every size, gap and corner is a whole number of parts. Screens are moved onto these
 * names one by one (stage 2); `tools/design_audit.py` and DesignAuditTest count what is still typed in by hand, and that
 * count may only go down. Colours live in [Look].
 */
object Design {
    /** One part, in dp. */
    const val PART = 4f

    /** Gaps and paddings, in dp: 1, 2, 3, 4, 6, 8 and 12 parts. Inside a group use the small ones, between groups the big ones. */
    object Space { const val XS = 4f; const val S = 8f; const val M = 12f; const val L = 16f; const val XL = 24f; const val XXL = 32f; const val HUGE = 48f }

    /** Corner roundings, in dp: 2, 3, 4 and 6 parts, and 1 part for small icons (16 and 20 dp). A pill is half its height. A corner inside another is the outer one minus the gap between them. */
    object Corner {
        const val ICON = 4f; const val S = 8f; const val M = 12f; const val L = 16f; const val XL = 24f
        fun pill(height: Float) = height / 2f
        fun inner(outer: Float, gap: Float) = maxOf(0f, outer - gap)
    }

    /** Fixed sizes, in dp. The ring is the one line that is not a whole part: 3 dp, drawn inside its box. */
    object Size { const val ICON_XS = 16f; const val ICON_S = 20f; const val ICON = 24f; const val TILE = 36f; const val CONTROL = 48f; const val ROW = 56f; const val RING = 3f; const val HAIRLINE = 1f
        /** R215: the ring around things smaller than a tile (the tab pill's 24 to 28 dp icons), and the quiet edge around a floating surface. */
        const val RING_S = 2f; const val EDGE = 1.5f }

    /** Text, in sp: five sizes, each on a line height that is a whole number of parts, in two weights. */
    object Type {
        const val CAPTION = 12f; const val BODY = 14f; const val TITLE = 16f; const val HEADING = 20f; const val DISPLAY = 24f
        const val REGULAR = 400; const val STRONG = 600
        fun lineHeight(size: Float) = when (size) { CAPTION -> 16f; BODY -> 20f; TITLE -> 24f; HEADING -> 28f; else -> 32f }
    }

    /** Movement: three lengths in ms and three curves. Arriving slows into place, leaving speeds away, moving does both. */
    object Motion {
        const val FAST = 100L; const val STANDARD = 180L; const val SLOW = 260L
        val ARRIVE by lazy { PathInterpolator(0.05f, 0.7f, 0.1f, 1f) }
        val LEAVE by lazy { PathInterpolator(0.3f, 0f, 0.8f, 0.15f) }
        val MOVE by lazy { PathInterpolator(0.2f, 0f, 0f, 1f) }
    }

    /** How strongly something steps back. Resting: still readable (4.6 : 1 for the quietest words). Off: can't be used right now. */
    object Dim { const val RESTING = 0.70f; const val OFF = 0.38f }

    /** White laid over a surface, for edges and lifted things: 8, 12 and 20 %. */
    object Veil { const val EDGE = 0x14FFFFFF; const val LIFT = 0x1FFFFFFF; const val PRESS = 0x33FFFFFF
        /** R215: the rim of a floating surface (22 % white), so it reads on any page behind it. */
        const val RIM = 0x38FFFFFF }
}
