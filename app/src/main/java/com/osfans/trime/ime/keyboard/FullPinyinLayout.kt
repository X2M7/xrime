/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.ime.keyboard

import com.osfans.trime.data.theme.model.KeyActionToken
import com.osfans.trime.data.theme.model.KeyActionToken.Plain
import com.osfans.trime.data.theme.model.TextKeyboard
import com.osfans.trime.data.theme.model.TextKeyboard.TextKey
import com.osfans.trime.ime.core.EditorKeyboard

/** The two built-in themes share the same physical slots, including the bottom row. */
data class FullPinyinLayout(
    val mainEnglish: Boolean,
    private val punctuationEnglish: Boolean? = null,
    private val editor: EditorKeyboard = EditorKeyboard.USER,
) {
    val symbols: Boolean get() = punctuationEnglish != null
    val english: Boolean get() = punctuationEnglish ?: mainEnglish

    fun layout(source: TextKeyboard): TextKeyboard {
        val templates = source.keys.associateBy { it.click }
        val letters = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
        fun colors(key: TextKey?) = TextKey(
            keyBackColor = key?.keyBackColor.orEmpty(),
            keyTextColor = key?.keyTextColor.orEmpty(),
        )
        val rows = letters.map { colors(templates[Plain(it.first().toString())]) }
        val control = colors(templates[Plain("Keyboard_ascii")] ?: templates[Plain("Keyboard_native")]).let {
            if (it.keyBackColor.isEmpty()) it.copy(keyBackColor = "off_key_back_color", keyTextColor = "off_key_text_color") else it
        }
        fun literal(value: String) = KeyActionToken.Inline(commit = value, label = value)
        fun symbol(value: String, row: Int, width: Float = 10f) = rows[row].copy(
            click = literal(value), label = value, width = width, keyTextSize = if (value.length > 1) 16f else 20f,
        )
        // Let Rime handle the main punctuation keys (including ascii_punct and Shift).
        // The dedicated symbol layer always inserts the exact character displayed.
        fun punctuation(ascii: String, chinese: String) = if (symbols) {
            symbol(if (english) ascii else chinese, 2)
        } else {
            rows[2].copy(click = Plain(ascii), longClick = Plain(if (ascii == ",") "<" else ">"), keyTextSize = 20f)
        }
        fun controlKey(action: String, label: String, size: Float = 18f) =
            control.copy(click = Plain(action), label = label, width = 14f, keyTextSize = size)

        val keys = buildList {
            for ((index, digit) in DIGITS.withIndex()) {
                val mark = SHIFTED[index].toString()
                add(
                    rows[0].copy(
                        height = 43f,
                        click = if (symbols) literal(mark) else Plain(digit.toString()),
                        longClick = if (symbols) null else literal(mark),
                        hint = if (symbols) "" else mark,
                        keyTextSize = 18f,
                    ),
                )
            }
            if (symbols) {
                // No page toggle. Reserve the same rightmost slot as the letter grid for delete.
                val grid = if (english) ENGLISH else CHINESE
                grid.forEachIndexed { row, values ->
                    values.forEachIndexed { column, mark ->
                        add(symbol(mark, row, if (row == 2 && column == 0) 15f else 10f))
                    }
                }
            } else {
                for ((row, line) in letters.withIndex()) {
                    if (row == 1) add(TextKey(width = 5f))
                    if (row == 2) {
                        add(
                            if (english) {
                                control.copy(click = Plain("Shift_L"), label = SHIFT_ICON, width = 15f, keyTextSize = 21f)
                            } else {
                                control.copy(click = Plain("T9_separator"), label = "'", width = 15f, keyTextSize = 22f)
                            },
                        )
                    }
                    for (letter in line) {
                        val token = Plain(letter.toString())
                        // Preserve the theme's letter shortcuts, such as long-press copy and paste.
                        add((templates[token] ?: rows[row]).copy(click = token, width = 10f, height = 50f, keyTextSize = 22f, hint = ""))
                    }
                    if (row == 1) add(TextKey(width = 5f))
                }
            }
            add(controlKey("T9_backspace", "ic@backspace_outline", 24f).copy(width = 15f))
            add(
                if (symbols) {
                    val label = when {
                        editor == EditorKeyboard.NUMBER -> "123"
                        mainEnglish -> "ABC"
                        else -> "中文"
                    }
                    controlKey("Keyboard_return", label, 16f)
                } else {
                    controlKey("Keyboard_symbols", "!#1")
                },
            )
            add(
                if (editor == EditorKeyboard.USER) {
                    controlKey(if (english) "Keyboard_native" else "Keyboard_ascii", "ic@web", 22f)
                        .copy(longClick = Plain("TogglePinyinLayout"))
                } else {
                    // A language switch is disabled here. Keep the slot useful in email and password fields.
                    control.copy(click = literal("@"), longClick = literal("/"), label = "@", hint = "/", width = 14f, keyTextSize = 20f)
                },
            )
            add(punctuation(",", "，"))
            add(rows[0].copy(click = Plain("space"), longClick = Plain("VOICE_ASSIST"), width = 24f))
            add(punctuation(".", "。"))
            add(controlKey("Keyboard_number", "123"))
            add(controlKey("T9_enter", "ic@keyboard_return", 24f))
        }
        return source.copy(
            keys = keys, width = 10f, height = 50f, columns = 10,
            horizontalGap = 5, verticalGap = 10, roundCorner = 5f,
            asciiMode = if (english || symbols) 1 else 0,
            lock = !symbols && source.lock,
            resetAsciiMode = symbols || source.resetAsciiMode,
        )
    }

    companion object {
        const val DIGITS = "1234567890"
        const val SHIFTED = "!@#$%^&*()"
        internal const val SHIFT_ICON = "ic@arrow_up_bold_outline"

        internal fun shiftIcon(shifted: Boolean, locked: Boolean): String = when {
            locked -> "ic@apple_keyboard_caps"
            shifted -> "ic@arrow_up_bold"
            else -> SHIFT_ICON
        }

        private val OPERATORS = listOf("+", "-", "×", "÷", "=", "/", "\\", "_", "|", "~")
        private val CHINESE = listOf(
            OPERATORS,
            listOf("【", "】", "{", "}", "《", "》", "“", "”", "（", "）"),
            listOf("￥", "……", "——", "、", "：", "；", "？", "！"),
        )
        private val ENGLISH = listOf(
            OPERATORS,
            listOf("[", "]", "{", "}", "<", ">", "\"", "'", "‘", "’"),
            listOf("¥", "...", "—", "`", ":", ";", "?", "€"),
        )
    }
}
