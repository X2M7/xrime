/*
 * SPDX-FileCopyrightText: 2015 - 2025 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ime.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Typeface
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.FrameLayout
import androidx.core.view.children
import com.osfans.trime.data.prefs.AppPrefs
import com.osfans.trime.data.theme.Theme
import com.osfans.trime.ime.broadcast.EnterKeyDisplayDelegate
import com.osfans.trime.ime.core.TrimeInputMethodService
import com.osfans.trime.ime.popup.PopupDelegate

// TODO: move layout calculation responsibilities from Keyboard to KeyboardView using ConstraintLayout
@SuppressLint("ViewConstructor")
class KeyboardView(
    context: Context,
    private val theme: Theme,
    private val keyboard: Keyboard,
    val popup: PopupDelegate,
    val service: TrimeInputMethodService,
    private val keyboardActionListener: KeyboardActionListener,
    private val enterKeyDisplay: EnterKeyDisplayDelegate,
) : FrameLayout(context) {

    private val keys get() = keyboard.keys

    internal var onSymbolNavigation: ((T9SymbolPage) -> Unit)? = null
    private var symbolSwipe: T9SymbolSwipe? = null

    internal val labelEnter: String
        get() = enterKeyDisplay.keyLabel
    internal val keyTextSize = theme.style.keyTextSize
    internal val keyLongTextSize = theme.style.keyLongTextSize.takeIf { it > 0 } ?: keyTextSize
    internal val symbolTextSize = theme.style.symbolTextSize.takeIf { it > 0 } ?: keyTextSize
    internal data class Fonts(val key: Typeface, val symbol: Typeface)
    private val fontSnapshot = ExpiringKeyboardFontSnapshot(
        intervalMillis = 1_000,
        now = SystemClock::uptimeMillis,
        load = { Fonts(theme.fonts.key, theme.fonts.symbol) },
    )
    internal fun fonts(): Fonts = fontSnapshot.get()
    internal val popupOnKeyPress by AppPrefs.defaultInstance().keyboard.popupOnKeyPress
    internal val hookShiftArrow: Boolean by AppPrefs.defaultInstance().keyboard.hookShiftArrow
    internal val hookShiftLock: Boolean by AppPrefs.defaultInstance().keyboard.hookShiftLock
    internal val hideKeySymbol: Boolean by AppPrefs.defaultInstance().keyboard.hideKeySymbol
    internal val hideKeyHint: Boolean by AppPrefs.defaultInstance().keyboard.hideKeyHint

    init {
        setWillNotDraw(false)
        buildKeyViews()
    }

    private fun buildKeyViews() {
        removeAllViews()

        keys.forEachIndexed { index, key ->
            val keyView = createKeyView(index, key)
            addView(keyView)
        }
    }

    private fun createKeyView(index: Int, key: Key): KeyView = KeyView(context, theme, key, keyboard, this, keyboardActionListener).apply {
        id = index

        val totalWidth = key.width + key.extraWidthLeft + key.extraWidthRight
        layoutParams = LayoutParams(totalWidth, key.height)

        setPadding(
            keyboard.horizontalGap / 2 + key.extraWidthLeft,
            keyboard.verticalGap / 2,
            keyboard.horizontalGap - keyboard.horizontalGap / 2 + key.extraWidthRight,
            keyboard.verticalGap - keyboard.verticalGap / 2,
        )
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        val page = keyboard.t9SymbolPage ?: return super.dispatchTouchEvent(event)
        val action = event.actionMasked
        if (action == MotionEvent.ACTION_DOWN) {
            clearSymbolSwipe()
            val x = event.x.toInt() - paddingLeft
            val y = event.y.toInt() - paddingTop
            val inGrid = keys.any {
                it.row < T9SymbolPage.ROWS && it.column < T9SymbolPage.COLUMNS && it.isInside(x, y)
            }
            if (inGrid && onSymbolNavigation != null) {
                symbolSwipe = T9SymbolSwipe(event.x, event.y, ViewConfiguration.get(context).scaledTouchSlop.toFloat())
                // In compact landscape the surrounding panel can itself be scrollable.
                parent?.requestDisallowInterceptTouchEvent(true)
            }
        }
        val swipe = symbolSwipe ?: return super.dispatchTouchEvent(event)
        if (event.pointerCount > 1) {
            swipe.cancel()
        } else if (action == MotionEvent.ACTION_MOVE || action == MotionEvent.ACTION_UP) {
            for (i in 0 until event.historySize) swipe.move(event.getHistoricalX(i), event.getHistoricalY(i))
            swipe.move(event.x, event.y)
        }

        // Interception makes Android cancel the pressed KeyView, including a flick with no MOVE.
        val handled = super.dispatchTouchEvent(event)
        if (action == MotionEvent.ACTION_CANCEL || (action == MotionEvent.ACTION_DOWN && !handled)) {
            clearSymbolSwipe()
        } else if (action == MotionEvent.ACTION_UP && symbolSwipe === swipe) {
            clearSymbolSwipe()
            val direction = swipe.direction()
            if (direction != 0) onSymbolNavigation?.invoke(page.swipe(direction))
        }
        return handled || swipe.captured
    }

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean =
        symbolSwipe?.captured == true || super.onInterceptTouchEvent(event)

    private fun clearSymbolSwipe() {
        if (symbolSwipe == null) return
        symbolSwipe = null
        parent?.requestDisallowInterceptTouchEvent(false)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val fullWidth = keyboard.minWidth + paddingLeft + paddingRight
        val fullHeight = keyboard.height + paddingTop + paddingBottom

        val measuredWidth = minOf(
            MeasureSpec.getSize(widthMeasureSpec),
            fullWidth,
        )

        measureChildren(widthMeasureSpec, heightMeasureSpec)
        setMeasuredDimension(measuredWidth, fullHeight)
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        // Model coordinates are absolute keyboard positions, independent of RTL.
        // Physical bounds must match the drawn keys: requestRectangleOnScreen
        // walks parent offsets without applying a child's translation.
        keys.forEachIndexed { index, key ->
            getChildAt(index)?.let { child ->
                if (child.visibility != GONE) {
                    val keyLeft = paddingLeft + key.x - key.extraWidthLeft
                    val keyTop = paddingTop + key.y
                    child.layout(keyLeft, keyTop, keyLeft + child.measuredWidth, keyTop + child.measuredHeight)
                }
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
    }

    fun invalidateAllKeys() {
        children.forEach { (it as? KeyView)?.refreshAppearance() ?: it.invalidate() }
    }

    fun updateEnterLabel() {
        keys.forEachIndexed { index, key ->
            if (key.click?.code == KeyEvent.KEYCODE_ENTER) {
                getChildAt(index)?.apply {
                    contentDescription = labelEnter
                    (this as? KeyView)?.refreshAppearance() ?: invalidate()
                }
            }
        }
    }

    fun invalidateKeyByIndex(index: Int) {
        getChildAt(index)?.let { (it as? KeyView)?.refreshAppearance() ?: it.invalidate() }
    }

    val isCapsOn: Boolean
        get() = keyboard.mShiftKey?.isOn == true

    /** Cancel gestures and erase per-key undo text at every editor or privacy boundary. */
    fun clearTransientContent() {
        clearSymbolSwipe()
        children.filterIsInstance<GestureFrame>().forEach { it.cancelGesture() }
        popup.dismissAll()
    }

    fun onDetach() {
        clearTransientContent()
    }
}
