/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.latex

import android.annotation.SuppressLint
import android.view.KeyEvent
import android.widget.FrameLayout
import com.osfans.trime.data.theme.Theme
import com.osfans.trime.data.theme.model.TextKeyboard.TextKey
import com.osfans.trime.ime.broadcast.EnterKeyDisplayDelegate
import com.osfans.trime.ime.core.TrimeInputMethodService
import com.osfans.trime.ime.keyboard.InputFeedbackManager
import com.osfans.trime.ime.keyboard.KeyAction
import com.osfans.trime.ime.keyboard.Keyboard
import com.osfans.trime.ime.keyboard.KeyboardActionListener
import com.osfans.trime.ime.keyboard.KeyboardView
import com.osfans.trime.ime.keyboard.hasKeyboardSlot
import com.osfans.trime.ime.popup.PopupDelegate

/** A normal xrime keyboard with a private action listener and no direct access to the external editor. */
@SuppressLint("ViewConstructor")
internal class LatexKeyboard(
    private val service: TrimeInputMethodService,
    private val theme: Theme,
    private val popup: PopupDelegate,
    private val enterKeyDisplay: EnterKeyDisplayDelegate,
    private val editable: () -> Boolean,
    private val insert: (String) -> Unit,
    private val delete: () -> Unit,
    private val move: (Int, Int) -> Unit,
) : FrameLayout(service), KeyboardActionListener {
    private val localTheme = theme.copy(presetKeys = LatexLayout.actions)
    private var page = LatexLayout.LETTERS
    private var gridWidth = 0
    private var grid: KeyboardView? = null
    private lateinit var model: Keyboard
    private var mode = LatexInputMode.ABC
    private var caption = "LaTeX"
    private var template = emptyList<TextKey>()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        // Use the actual viewport. The previous keyboard may have a nine-key sidebar.
        val available = MeasureSpec.getSize(widthMeasureSpec)
        if (available > 0 && gridWidth != available) {
            grid?.onDetach()
            removeAllViews()
            gridWidth = available
            val layout = page.layout(theme)
            template = layout.keys.filter { it.hasKeyboardSlot }
            model = Keyboard(context, localTheme, available, layout, fullPinyin = page.grid, spaceCaption = caption)
            updatePunctuation()
            grid = KeyboardView(context, theme, model, popup, service, this, enterKeyDisplay).also {
                addView(it, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
            }
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    fun setInputMode(value: LatexInputMode, spaceCaption: String) {
        if (mode == value && caption == spaceCaption) return
        mode = value
        caption = spaceCaption
        if (gridWidth == 0) return
        model.spaceCaption = caption
        updatePunctuation()
        grid?.invalidateAllKeys()
    }

    private fun updatePunctuation() {
        template.forEachIndexed { index, original ->
            page.punctuation(original, mode)?.let { model.keys[index].bindPunctuation(it) }
        }
    }

    fun refreshColors() = grid?.invalidateAllKeys()

    override fun onDetachedFromWindow() {
        grid?.onDetach()
        super.onDetachedFromWindow()
    }

    override fun onPress(keyEventCode: Int) {
        if (editable()) InputFeedbackManager.keyPressSound(keyEventCode)
    }

    override fun onAction(action: KeyAction) {
        if (!editable()) return
        when {
            action.select.isNotEmpty() -> {
                page = when (action.select) {
                    "symbols" -> LatexLayout.SYMBOLS
                    "number" -> LatexLayout.NUMBER
                    else -> LatexLayout.LETTERS
                }
                gridWidth = 0
                requestLayout()
            }
            action.commit.isNotEmpty() -> insert(action.commit)
            action.text.isNotEmpty() -> insert(action.text)
            action.code in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z ||
                action.code in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> insert(action.getLabel(model))
            else -> onKey(action.code, 0)
        }
    }

    override fun onCursorSlide(arrow: Int, steps: Int) {
        if (editable()) move(if (arrow == KeyEvent.KEYCODE_DPAD_RIGHT) 1 else -1, steps)
    }

    override fun onKey(keyEventCode: Int, metaState: Int) {
        if (!editable()) return
        when (keyEventCode) {
            KeyEvent.KEYCODE_DEL -> delete()
            KeyEvent.KEYCODE_SPACE -> insert(" ")
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> onCursorSlide(keyEventCode, 1)
        }
    }

    override fun onText(input: String) {
        if (editable()) insert(input)
    }
}
