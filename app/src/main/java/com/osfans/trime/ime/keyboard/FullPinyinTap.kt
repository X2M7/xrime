/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.ime.keyboard

import kotlin.math.abs

/** Resolve ambiguous taps in the drawn gaps between QWERTY letters, in keyboard pixels. */
internal class FullPinyinTap(
    private val letters: List<Letter>,
    horizontalGap: Int,
    verticalGap: Int,
    private val touchSlop: Int,
) {
    class Letter(val index: Int, val left: Int, val top: Int, val width: Int, val height: Int) {
        val right = left + width
        val bottom = top + height

        fun contains(x: Float, y: Float, insetX: Float = 0f, insetY: Float = 0f) =
            x >= left + insetX && x < right - insetX && y >= top + insetY && y < bottom - insetY
    }

    private val gapX = horizontalGap / 2f
    private val gapY = verticalGap / 2f
    private var pressed = -1
    private var neighbor: Letter? = null
    private var startX = 0f
    private var startY = 0f
    private var enteredAt = -1L
    private var settled = false

    fun begin(x: Float, y: Float) {
        cancel()
        val hit = letters.firstOrNull { it.contains(x, y) } ?: return
        val nearSide = !hit.contains(x, y, insetX = gapX)
        val nearRow = !hit.contains(x, y, insetY = gapY)
        if (nearSide == nearRow) return
        // Require one shared edge. Ignore corners, split keyboard spacers and non-letter keys.
        neighbor = letters.singleOrNull {
            when {
                nearSide && (it.right == hit.left || it.left == hit.right) -> it.contains(x, y, -gapX, gapY)
                nearRow && (it.bottom == hit.top || it.top == hit.bottom) -> it.contains(x, y, gapX, -gapY)
                else -> false
            }
        } ?: return
        pressed = hit.index
        startX = x
        startY = y
    }

    fun sample(x: Float, y: Float, time: Long) {
        val target = neighbor ?: return
        val dx = abs(x - startX)
        val dy = abs(y - startY)
        if (dx > target.width * 0.75f || dy > target.height * 0.75f) {
            cancel()
        } else if (maxOf(dx, dy) < touchSlop || !target.contains(x, y, target.width / 4f, target.height / 4f)) {
            enteredAt = -1L
        } else if (enteredAt < 0) {
            enteredAt = time
        }
    }

    // A stray UP sample alone must never change the letter.
    fun release(x: Float, y: Float, time: Long) {
        sample(x, y, time)
        settled = enteredAt >= 0 && time - enteredAt >= 20L
    }

    fun targetIndex(index: Int): Int = if (settled && index == pressed) neighbor?.index ?: index else index

    fun cancel() {
        neighbor = null
        pressed = -1
        enteredAt = -1L
        settled = false
    }
}
