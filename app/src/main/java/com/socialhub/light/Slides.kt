package com.socialhub.light

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes

/** One page of the tour. [glow] is the pair of background colours behind it. */
sealed class Slide(val glow: IntArray) {

    class Welcome(glow: IntArray) : Slide(glow)
    class Worth(glow: IntArray) : Slide(glow)
    class Get(glow: IntArray) : Slide(glow)

    /**
     * A heading, a sentence or two, and one or two screenshots of the real app.
     *
     * @param show how much of the screenshot's height must be visible, from the top. When a
     * phone screen is too short for all of it, the picture runs off the bottom edge.
     */
    class Shot(
        glow: IntArray,
        @param:StringRes val title: Int,
        @param:StringRes val body: Int,
        @param:StringRes val description: Int,
        @param:DrawableRes val front: Int,
        @param:DrawableRes val back: Int? = null,
        val show: Float = 0.7f,
    ) : Slide(glow)
}

/** The tour, in order. Add, remove or reorder slides here. */
object Tour {
    /** The full app on Google Play. */
    const val FULL_APP_PACKAGE = "com.socialhub"

    private fun glow(first: Long, second: Long) = intArrayOf(first.toInt(), second.toInt())

    val slides: List<Slide> = listOf(
        Slide.Welcome(glow(0xFF1E6BFF, 0xFFC026D3)),
        Slide.Shot(
            glow(0xFFE52D27, 0xFF5865F2),
            R.string.home_title, R.string.home_body, R.string.home_shot,
            R.drawable.shot_home, show = 0.8f,
        ),
        Slide.Shot(
            glow(0xFF8B5CF6, 0xFFFF8A5B),
            R.string.write_title, R.string.write_body, R.string.write_shot,
            R.drawable.shot_mega1, show = 0.72f,
        ),
        Slide.Shot(
            glow(0xFF7C3AED, 0xFF1877F2),
            R.string.send_title, R.string.send_body, R.string.send_shot,
            R.drawable.shot_mega2, R.drawable.shot_progress,
        ),
        Slide.Shot(
            glow(0xFF009688, 0xFF3B82F6),
            R.string.custom_title, R.string.custom_body, R.string.custom_shot,
            R.drawable.shot_custom, R.drawable.shot_addhub,
        ),
        Slide.Shot(
            glow(0xFF22A06B, 0xFF7C3AED),
            R.string.limits_title, R.string.limits_body, R.string.limits_shot,
            R.drawable.shot_well, show = 0.84f,
        ),
        Slide.Shot(
            glow(0xFF1E2A8A, 0xFF4F6BFF),
            R.string.bed_title, R.string.bed_body, R.string.bed_shot,
            R.drawable.shot_bed, show = 0.8f,
        ),
        Slide.Shot(
            glow(0xFF6D28D9, 0xFFDB2777),
            R.string.lock_title, R.string.lock_body, R.string.lock_shot,
            R.drawable.shot_lock, R.drawable.shot_sec,
        ),
        Slide.Shot(
            glow(0xFFF59E0B, 0xFF4338CA),
            R.string.look_title, R.string.look_body, R.string.look_shot,
            R.drawable.shot_light, R.drawable.shot_home,
        ),
        Slide.Worth(glow(0xFF16A34A, 0xFF7C3AED)),
        Slide.Get(glow(0xFFC026D3, 0xFF1E6BFF)),
    )
}
