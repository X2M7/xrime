/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.ime.keyboard

import kotlin.math.abs

/** One horizontal drag. All distances are in pixels relative to the original touch. */
internal class CursorSlide(
    val threshold: Float,
    private val step: Float,
) {
    private val hysteresis = minOf(threshold / 2, step / 4)
    private var position = 0
    var active = false
        private set

    fun move(dx: Float, dy: Float): Int {
        val distance = abs(dx)
        if (!active) {
            if (distance < threshold || distance <= abs(dy)) return 0
            active = true
        }

        // Cross touch slop for the first character, then use the configured step.
        // Reversing across a boundary takes a few extra pixels to avoid jitter.
        val direction = if (dx < 0) -1 else 1
        var count = if (distance < threshold) 0 else 1 + ((distance - threshold) / step).toInt()
        if (position * direction > count && distance >= threshold + count * step - hysteresis) count++
        val next = direction * count
        val delta = next - position
        position = next
        return delta
    }
}
