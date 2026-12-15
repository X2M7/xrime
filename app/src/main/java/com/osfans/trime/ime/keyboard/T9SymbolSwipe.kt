/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.ime.keyboard

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

/** Positions are measured in rows so the same drag works in compact and tall layouts. */
internal class T9SymbolSwipe(
    private val startX: Float,
    private val startY: Float,
    private val touchSlop: Float,
    private val rowHeight: Float,
    page: T9SymbolPage,
    private val start: Float = page.firstRow.toFloat(),
    interrupted: Boolean = false,
) {
    var captured = interrupted
        private set
    var position = start
        private set
    var order = page
        private set
    private var cancelled = false
    private var dragging = false
    private var lastTravel = 0f

    fun move(x: Float, y: Float) {
        if (cancelled) return
        val dy = y - startY
        if (!dragging) {
            if (abs(dy) <= touchSlop || abs(dy) <= abs(x - startX)) return
            captured = true
            // At the beginning either an upward or downward stroke can reveal more symbols.
            // Keep that ordering until the user returns to the beginning.
            if (start == 0f) order = order.copy(downward = dy > 0)
            dragging = true
        }
        // Subtract slop in both directions so a quick return to the origin has no momentum.
        val travel = dy.sign * (abs(dy) - touchSlop).coerceAtLeast(0f) / rowHeight
        // Discard motion beyond an edge so a reversal takes effect immediately.
        val delta = travel - lastTravel
        lastTravel = travel
        position = (position + if (order.downward) delta else -delta).coerceIn(0f, T9SymbolPage.lastStart.toFloat())
    }

    fun cancel() {
        captured = true
        cancelled = true
    }

    fun target(velocityY: Float): T9SymbolPage {
        // Project a short, bounded coast before aligning to the nearest row.
        val velocity = if (order.downward) velocityY else -velocityY
        val coast = if (cancelled || !dragging || abs(position - start) < 0.1f) {
            0f
        } else {
            (velocity * 0.10f / rowHeight).coerceIn(-2f, 2f)
        }
        val end = if (cancelled) start else position + coast
        return order.copy(firstRow = end.roundToInt().coerceIn(0, T9SymbolPage.lastStart))
    }
}
