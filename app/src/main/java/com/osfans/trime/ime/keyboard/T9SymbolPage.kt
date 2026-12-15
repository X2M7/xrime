/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.ime.keyboard

import com.osfans.trime.data.theme.model.KeyActionToken
import com.osfans.trime.data.theme.model.TextKeyboard

/** The punctuation selector changes glyphs in place, independently of the engine's ASCII mode. */
data class T9SymbolPage(
    val firstRow: Int = 0,
    val english: Boolean = false,
    internal val downward: Boolean = false,
) {
    init {
        require(firstRow in 0..lastStart)
    }

    val index get() = firstRow / ROWS
    val hasPrevious get() = firstRow > 0
    val hasNext get() = firstRow < lastStart
    val symbols = List(ROWS * COLUMNS) { slot ->
        glyph(topRow(firstRow) + slot / COLUMNS, slot % COLUMNS)
    }

    // Keep the three rows inside each page upright, even when pulling new pages in from above.
    internal fun topRow(start: Int) = if (downward) lastStart - start else start

    internal fun glyph(row: Int, column: Int): String {
        val page = if (downward) pages.lastIndex - row / ROWS else row / ROWS
        val pair = pages[page][row % ROWS * COLUMNS + column]
        return if (english) pair.second else pair.first
    }

    fun step(delta: Int) = copy(firstRow = (firstRow + delta.coerceIn(-pages.size, pages.size) * ROWS).coerceIn(0, lastStart))

    fun toggle() = copy(english = !english)

    fun layout(t9: TextKeyboard, symbolsConfig: TextKeyboard? = null): TextKeyboard {
        require(supports(t9))
        val numbers = t9.t9NumberKeys
        val returnKey = numbers[16]

        fun control(label: String, width: Float, size: Float) = returnKey.copy(
            width = width,
            label = label,
            click = KeyActionToken.Inline(commit = "", label = label),
            keyTextSize = size,
        )

        val keys = buildList {
            symbols.chunked(COLUMNS).forEachIndexed { row, glyphs ->
                // Each pair of symbols takes the colors of the corresponding digit.
                glyphs.forEachIndexed { column, glyph ->
                    val digit = numbers[row * 5 + 1 + column / 2]
                    add(
                        digit.copy(
                            width = CELL,
                            label = glyph,
                            click = KeyActionToken.Inline(commit = glyph, label = glyph),
                            keyTextSize = textSize(glyph),
                        ),
                    )
                }
                when (row) {
                    0 -> add(numbers[4].copy(width = SIDE))
                    1 -> add(control("△", SIDE, 20f))
                    else -> add(control("▽", SIDE, 20f))
                }
            }
            // Reuse the theme's actions, including namespaced compatibility actions.
            add(returnKey.copy(width = CELL, keyTextSize = 16f))
            add(control("中/英", CELL, 13f))
            add(numbers[18].copy(width = CELL * 3))
            add(t9.keys[18].copy(width = CELL, keyTextSize = 18f))
            add(numbers[19].copy(width = SIDE))
        }
        return t9.copy(
            name = symbolsConfig?.name ?: "symbols",
            width = CELL,
            columns = COLUMNS + 1,
            asciiMode = symbolsConfig?.asciiMode ?: 1,
            resetAsciiMode = symbolsConfig?.resetAsciiMode ?: false,
            lock = false,
            t9Layout = false,
            t9Sidebar = false,
            t9NumberKeys = emptyList(),
            keys = keys,
        )
    }

    companion object {
        const val ROWS = 3
        const val COLUMNS = 6
        const val PREVIOUS = 13
        const val NEXT = 20
        const val TOGGLE = 22
        private const val CELL = 14f
        private const val SIDE = 16f

        // Only the five-column T9 layout supplies these companion actions.
        fun supports(t9: TextKeyboard): Boolean =
            t9.t9Layout && t9.t9Sidebar && t9.keys.size == 20 && t9.t9NumberKeys.size == 20

        internal val lastStart get() = pages.lastIndex * ROWS

        internal fun textSize(glyph: String) = if (glyph.length > 1) 18f else 20f

        private fun same(value: String) = value to value

        // Each row describes six physical slots, with Chinese and English in the same pair.
        private val pages = listOf(
            "，" to ",", "。" to ".", "？" to "?", "！" to "!", "、" to "\\", "……" to "...",
            same("@"), "：" to ":", "；" to ";", same("&"), same("^"), same("~"),
            "“”" to "\"\"", "“" to "\"", "”" to "\"", "（）" to "()", "（" to "(", "）" to ")",

            same("/"), same("-"), same("♡"), same("*"), same("_"), same("%"),
            same("#"), same("+"), same("="), same("|"), same("`"), same("$"),
            "￥" to "¥", same("€"), same("£"), same("·"), "——" to "--", same("…"),

            "【】" to "[]", "【" to "[", "】" to "]", "《》" to "<>", "《" to "<", "》" to ">",
            "｛｝" to "{}", "｛" to "{", "｝" to "}", "‘’" to "''", "‘" to "'", "’" to "'",
            same("「」"), same("「"), same("」"), same("『』"), same("『"), same("』"),

            same("〈〉"), same("〈"), same("〉"), same("←"), same("→"), same("℃"),
            same("±"), same("×"), same("÷"), same("√"), same("≈"), same("≠"),
            same("≤"), same("≥"), same("∞"), same("°"), same("○"), same("●"),
        ).chunked(ROWS * COLUMNS)
    }
}
