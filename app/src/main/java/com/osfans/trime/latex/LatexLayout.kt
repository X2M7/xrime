/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.latex

import com.osfans.trime.data.theme.Theme
import com.osfans.trime.data.theme.model.KeyActionToken.Inline
import com.osfans.trime.data.theme.model.KeyActionToken.Plain
import com.osfans.trime.data.theme.model.PresetKey
import com.osfans.trime.data.theme.model.TextKeyboard
import com.osfans.trime.data.theme.model.TextKeyboard.TextKey
import com.osfans.trime.ime.keyboard.FullPinyinLayout

/** Reuse the normal grid and its styling, but only bind actions local to the formula. */
internal enum class LatexLayout(val grid: FullPinyinLayout?) {
    LETTERS(FullPinyinLayout(true)),
    SYMBOLS(FullPinyinLayout(true, true)),
    NUMBER(null),
    ;

    fun layout(theme: Theme): TextKeyboard {
        val source = theme.presetKeyboards["default"]?.takeIf { it.fullPinyinLayout } ?: TextKeyboard()
        if (grid == null) {
            // Keep the preview and editing row stationary when switching to the numeric keypad.
            return number(theme.presetKeyboards["number"]).copy(
                keyboardHeight = source.keyboardHeight,
                keyboardHeightLand = source.keyboardHeightLand,
            )
        }
        // Discard macros, popup menus and state-dependent bindings from the regular keyboard.
        val templates = source.keys.map { TextKey(click = it.click, keyBackColor = it.keyBackColor, keyTextColor = it.keyTextColor) }
        val base = grid.layout(source.copy(keys = templates, labelTransform = TextKeyboard.LabelTransform.NONE))
        return base.copy(keys = base.keys.map { key ->
            when (key.click) {
                Plain("Keyboard_native") -> key.pair()
                Plain(",") -> key.shortcut("_", "^").copy(keyTextOffsetY = -8f)
                Plain(".") -> key.shortcut("\\", ".")
                Plain("space") -> key.copy(longClick = null)
                Plain("T9_enter") -> key.arrow()
                else -> if (this == SYMBOLS) key.mathSymbol() else key
            }
        })
    }

    private fun TextKey.shortcut(tap: String, hold: String) = copy(
        click = Inline(text = tap, label = tap),
        longClick = Inline(text = hold, label = hold),
        label = tap, hint = hold, keyTextSize = 20f,
    )

    // Always start from the original TeX key, even after several language changes.
    fun punctuation(key: TextKey, mode: LatexInputMode): TextKey? {
        val action = key.click as? Inline ?: return null
        if (this == LETTERS) {
            val tap = action.text ?: return null
            if (tap != "_" && tap != "\\") return null
            if (mode == LatexInputMode.TEX) return key
            val mark = mode.punctuation(if (tap == "_") "," else ".")
            return key.shortcut(mark, tap).copy(
                keyTextOffsetX = if (mode == LatexInputMode.PINYIN) 5f else 0f,
                keyTextOffsetY = -6f,
            )
        }
        val mark = when (action.commit) {
            "," -> mode.punctuation(",")
            "." -> if (this == NUMBER) "." else mode.punctuation(".") // Numeric decimal point.
            else -> return null
        }
        return key.copy(click = Inline(commit = mark, label = mark), label = mark)
    }

    private fun TextKey.pair() = shortcut("$$", "{}").copy(keyTextSize = 18f)

    private fun TextKey.arrow() = copy(
        click = Plain("Right"), longClick = Plain("Left"), label = "→", hint = "←", keyTextSize = 22f, keyTextOffsetY = -5f,
    )

    private fun TextKey.mathSymbol(): TextKey {
        val (mark, command) = when ((click as? Inline)?.commit) {
            "×" -> "×" to "times"
            "÷" -> "÷" to "div"
            "‘" -> "≤" to "le"
            "’" -> "≥" to "ge"
            "¥" -> "±" to "pm"
            "..." -> "∞" to "infty"
            "—" -> "→" to "to"
            "€" -> "≠" to "ne"
            else -> return this
        }
        // The space terminates the TeX command even when the next key is a letter.
        return copy(click = Inline(commit = "\\$command ", label = mark), label = mark, keyTextSize = 20f)
    }

    private fun number(source: TextKeyboard?): TextKeyboard {
        val base = source?.takeIf { it.t9NumberKeys.size == 20 && it.keys.size == 20 }
        val widths = listOf(17f, 22f, 22f, 22f, 17f)
        val keys = listOf("-", "1", "2", "3", "", "+", "4", "5", "6", ".", "=", "7", "8", "9", ",", "", "", "0", "", "")
            .mapIndexed { index, value ->
                val original = base?.keys?.get(index)
                val key = TextKey(
                    width = widths[index % 5], height = original?.height ?: 0f,
                    keyBackColor = original?.keyBackColor.orEmpty(), keyTextColor = original?.keyTextColor.orEmpty(),
                    keyTextSize = 21f,
                )
                when (index) {
                    4 -> key.copy(click = Plain("T9_backspace"), label = "ic@backspace_outline", keyTextSize = 24f)
                    15 -> key.copy(click = Plain("Keyboard_symbols"), label = "!#1", keyTextSize = 18f)
                    16 -> key.copy(click = Plain("Keyboard_return"), label = "ABC", keyTextSize = 16f)
                    18 -> key.copy(click = Plain("space"))
                    19 -> key.arrow()
                    else -> key.copy(click = Inline(commit = value, label = value), label = value)
                }
            }
        return (base ?: TextKeyboard(horizontalGap = 7, verticalGap = 7, roundCorner = 6f))
            .copy(keys = keys, columns = 5, height = 55f, t9Layout = false, t9Sidebar = false, t9NumberKeys = keys)
    }

    companion object {
        // Slide-delete and voice input address the external editor directly. A formula
        // must never inherit them from a theme, even when the same key name is used.
        val actions = mapOf(
            "T9_backspace" to PresetKey(label = "ic@backspace_outline", send = "BackSpace", repeatable = true),
            "space" to PresetKey(label = "ic@keyboard_space", send = "space", slideCursor = true),
            "Shift_L" to PresetKey(label = FullPinyinLayout.SHIFT_ICON, send = "Shift_L"),
            "Right" to PresetKey(label = "→", send = "Right"),
            "Left" to PresetKey(label = "←", send = "Left"),
            "Keyboard_number" to PresetKey(label = "123", send = "Eisu_toggle", select = "number"),
            "Keyboard_symbols" to PresetKey(label = "!#1", send = "Eisu_toggle", select = "symbols"),
            "Keyboard_return" to PresetKey(label = "ABC", send = "Eisu_toggle", select = ".return"),
        )
    }
}
