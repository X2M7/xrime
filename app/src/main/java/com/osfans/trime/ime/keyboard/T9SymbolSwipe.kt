/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.ime.keyboard

import kotlin.math.abs

/** A vertical drag cancels the key early, but only a deliberate displacement on lift turns a page. */
internal class T9SymbolSwipe(
    private val startX: Float,
    private val startY: Float,
    private val touchSlop: Float,
) {
    var captured = false
        private set
    private var cancelled = false
    private var verticalTravel = 0f

    fun move(x: Float, y: Float) {
        val dy = y - startY
        verticalTravel = if (abs(dy) > abs(x - startX)) dy else 0f
        if (abs(verticalTravel) > touchSlop) captured = true
    }

    fun cancel() {
        captured = true
        cancelled = true
    }

    fun direction(): Int = when {
        !captured || cancelled || abs(verticalTravel) < 3 * touchSlop -> 0
        verticalTravel > 0 -> 1
        else -> -1
    }
}
