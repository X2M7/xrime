/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.ime.keyboard

import android.animation.ValueAnimator
import android.graphics.Canvas
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.ViewConfiguration
import android.view.animation.DecelerateInterpolator
import androidx.core.animation.doOnEnd
import com.osfans.trime.ime.keyboard.T9SymbolPage.Companion.COLUMNS
import com.osfans.trime.ime.keyboard.T9SymbolPage.Companion.ROWS
import kotlin.math.abs
import kotlin.math.floor

/** Only the six symbol columns move. The side controls and bottom row keep their hit targets. */
internal class T9SymbolPanel(
    private val view: KeyboardView,
    private val keyboard: Keyboard,
) {
    private val config = ViewConfiguration.get(view.context)
    private val page get() = checkNotNull(keyboard.t9SymbolPage)
    private var order = page
    private var position = page.firstRow.toFloat()
    private var swipe: T9SymbolSwipe? = null
    private var tracker: VelocityTracker? = null
    private var animation: ValueAnimator? = null

    val captured get() = swipe?.captured == true
    val scrolling get() = captured || animation != null

    fun inGrid(index: Int): Boolean = index in 0 until ROWS * (COLUMNS + 1) && index % (COLUMNS + 1) < COLUMNS

    fun beforeDispatch(event: MotionEvent) {
        val action = event.actionMasked
        if (action == MotionEvent.ACTION_DOWN) {
            releaseTouch()
            val x = event.x.toInt() - view.paddingLeft
            val y = event.y.toInt() - view.paddingTop
            val cell = keyboard.keys.firstOrNull { inGrid(it.index) && it.isInside(x, y) }
            if (cell == null || cell.height <= 0) {
                animation?.end()
                return
            }

            // A finger can catch a coasting list without selecting the cell underneath.
            val interrupted = animation != null
            stopAnimation()
            swipe = T9SymbolSwipe(
                event.x, event.y, config.scaledTouchSlop.toFloat(), cell.height.toFloat(),
                order, position, interrupted,
            )
            tracker = VelocityTracker.obtain()
            // A compact landscape panel can itself scroll. Keep this gesture inside the grid.
            view.parent?.requestDisallowInterceptTouchEvent(true)
        }
        val gesture = swipe ?: return
        tracker?.addMovement(event)
        if (event.pointerCount > 1 || action == MotionEvent.ACTION_CANCEL) {
            gesture.cancel()
        } else if (action == MotionEvent.ACTION_MOVE || action == MotionEvent.ACTION_UP) {
            for (i in 0 until event.historySize) gesture.move(event.getHistoricalX(i), event.getHistoricalY(i))
            gesture.move(event.x, event.y)
            if (gesture.captured) {
                order = gesture.order
                position = gesture.position
                view.invalidate()
            }
        }
    }

    fun afterDispatch(action: Int, handled: Boolean): Boolean {
        val gesture = swipe ?: return handled
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            val velocity = tracker?.run {
                computeCurrentVelocity(1000, config.scaledMaximumFlingVelocity.toFloat())
                yVelocity.takeIf { abs(it) >= config.scaledMinimumFlingVelocity } ?: 0f
            } ?: 0f
            releaseTouch()
            if (gesture.captured) navigate(gesture.target(velocity))
        } else if (action == MotionEvent.ACTION_DOWN && !handled && !gesture.captured) {
            releaseTouch()
        }
        return handled || gesture.captured
    }

    private fun releaseTouch() {
        if (swipe == null) return
        tracker?.recycle()
        tracker = null
        swipe = null
        view.parent?.requestDisallowInterceptTouchEvent(false)
    }

    fun navigate(target: T9SymbolPage) {
        stopAnimation()
        if (!view.isAttachedToWindow || !view.service.allowInputAction()) {
            reset()
            return
        }
        val end = target.firstRow.toFloat()
        val distance = abs(end - position)
        if (distance < 0.001f || target.english != page.english) {
            settle(target)
            return
        }
        order = target
        val animator = ValueAnimator.ofFloat(position, end)
        animation = animator
        animator.duration = (100 + 55 * distance).toLong()
        animator.interpolator = DecelerateInterpolator()
        animator.addUpdateListener {
            position = it.animatedValue as Float
            view.invalidate()
        }
        animator.doOnEnd {
            if (animation === it) {
                animation = null
                settle(target)
            }
        }
        animator.start()
    }

    private fun settle(target: T9SymbolPage) {
        // Rebind just once, after motion. Never reattach the keyboard or change the engine mode.
        val next = if (target.firstRow == 0 && target.downward) target.copy(downward = false) else target
        if (next != page && view.service.allowInputAction()) {
            keyboard.bindSymbols(next)
            view.getChildAt(T9SymbolPage.PREVIOUS).isEnabled = next.hasPrevious
            view.getChildAt(T9SymbolPage.NEXT).isEnabled = next.hasNext
            view.invalidateAllKeys()
        }
        reset()
    }

    private fun stopAnimation() {
        val old = animation
        animation = null
        old?.cancel()
    }

    fun reset() {
        releaseTouch()
        stopAnimation()
        order = page
        position = page.firstRow.toFloat()
        view.invalidate()
    }

    /** Draw at most four rows, including the two partially visible edges. */
    fun draw(canvas: Canvas) {
        val first = view.getChildAt(0)
        val rowHeight = first.height
        if (!scrolling || rowHeight == 0) return
        val top = if (order.downward) T9SymbolPage.lastStart - position else position
        val start = floor(top).toInt()
        val end = minOf(start + ROWS, T9SymbolPage.lastStart + ROWS - 1)
        val clip = canvas.save()
        canvas.clipRect(first.left, first.top, view.getChildAt(COLUMNS).left, view.getChildAt(ROWS * (COLUMNS + 1)).top)
        for (row in start..end) {
            val y = first.top + (row - top) * rowHeight
            for (column in 0 until COLUMNS) {
                val cell = view.getChildAt(row % ROWS * (COLUMNS + 1) + column) as KeyView
                val saved = canvas.save()
                canvas.translate(cell.left.toFloat(), y)
                cell.drawSymbolCell(canvas, order.glyph(row, column))
                canvas.restoreToCount(saved)
            }
        }
        canvas.restoreToCount(clip)
    }
}
