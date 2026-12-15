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
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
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

    private val symbolPanel = keyboard.t9SymbolPage?.let { T9SymbolPanel(this, keyboard) }
    internal val isScrollingSymbols get() = symbolPanel?.scrolling == true

    private val speakOnKeyPress by AppPrefs.defaultInstance().keyboard.speakOnKeyPress
    private val letterTap = if (keyboard.fullPinyin?.symbols == false) {
        val letters = keys.mapNotNull { key ->
            if (key.code !in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z ||
                key.hasAction(KeyBehavior.DOUBLE_CLICK) || key.hasAction(KeyBehavior.LAZY_DOUBLE_CLICK)
            ) return@mapNotNull null
            FullPinyinTap.Letter(key.index, key.x, key.y, key.width, key.height)
        }
        FullPinyinTap(letters, keyboard.horizontalGap, keyboard.verticalGap, ViewConfiguration.get(context).scaledTouchSlop)
    } else {
        null
    }

    internal fun tapTarget(pressed: Key): Key {
        val index = letterTap?.targetIndex(pressed.index) ?: return pressed
        if (index == pressed.index || speakOnKeyPress) return pressed
        val child = getChildAt(index) ?: return pressed
        return if (child.isEnabled && child.visibility == VISIBLE) keys[index] else pressed
    }

    internal fun navigateSymbols(target: T9SymbolPage) {
        symbolPanel?.navigate(target)
    }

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
        letterTap?.let { tap ->
            // Track before Android splits multiple fingers into separate child gestures.
            val action = event.actionMasked
            val x = event.x - paddingLeft
            val y = event.y - paddingTop
            when {
                event.pointerCount > 1 || action == MotionEvent.ACTION_CANCEL || !event.isFromSource(InputDevice.SOURCE_TOUCHSCREEN) -> tap.cancel()
                // Key speech announces the original key on DOWN. Keep its letter on release.
                action == MotionEvent.ACTION_DOWN -> if (speakOnKeyPress) tap.cancel() else tap.begin(x, y)
                action == MotionEvent.ACTION_MOVE || action == MotionEvent.ACTION_UP -> {
                    for (i in 0 until event.historySize) {
                        tap.sample(event.getHistoricalX(i) - paddingLeft, event.getHistoricalY(i) - paddingTop, event.getHistoricalEventTime(i))
                    }
                    if (action == MotionEvent.ACTION_UP) {
                        tap.release(x, y, event.eventTime)
                        return try {
                            super.dispatchTouchEvent(event)
                        } finally {
                            tap.cancel()
                        }
                    }
                    tap.sample(x, y, event.eventTime)
                }
            }
        }
        val panel = symbolPanel ?: return super.dispatchTouchEvent(event)
        panel.beforeDispatch(event)
        // Android cancels the pressed KeyView on interception, even for a flick with no MOVE.
        return panel.afterDispatch(event.actionMasked, super.dispatchTouchEvent(event))
    }

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean =
        symbolPanel?.captured == true || super.onInterceptTouchEvent(event)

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
        symbolPanel?.draw(canvas)
    }

    override fun drawChild(canvas: Canvas, child: View, drawingTime: Long): Boolean {
        if (symbolPanel?.scrolling == true && symbolPanel.inGrid(child.id)) return false
        return super.drawChild(canvas, child, drawingTime)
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
        letterTap?.cancel()
        symbolPanel?.reset()
        children.filterIsInstance<GestureFrame>().forEach { it.cancelGesture() }
        popup.dismissAll()
    }

    fun onDetach() {
        clearTransientContent()
    }
}
