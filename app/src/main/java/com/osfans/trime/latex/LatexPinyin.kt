/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.latex

internal enum class LatexInputMode {
    ABC, PINYIN, TEX;

    fun punctuation(value: String): String = when {
        this != PINYIN -> value
        value == "," -> "，"
        value == "." -> "。"
        else -> value
    }
}

/** Unconfirmed keystrokes stay out of the article and out of render requests. */
internal class LatexPinyin {
    var enabled = false
    var spelling = ""
        private set
    var words = emptyList<String>()
        private set
    val composing get() = spelling.isNotEmpty()

    fun append(value: String): Boolean {
        val ch = value.singleOrNull() ?: return false
        if (ch !in 'a'..'z' && !(ch == '\'' && composing && !spelling.endsWith(ch))) return false
        if (spelling.length == 64) return false
        spelling += ch
        words = emptyList()
        return true
    }

    fun delete() {
        spelling = spelling.dropLast(1)
        words = emptyList()
    }

    fun clear() {
        spelling = ""
        words = emptyList()
    }

    fun receive(query: String, results: List<String>): Boolean {
        if (!enabled || query.isEmpty() || spelling != query) return false
        words = results.distinct()
        return true
    }

    // Let the user type variable names and TeX commands without switching languages.
    fun acceptsLetters(draft: LatexInput) = enabled && mode(draft) == LatexInputMode.PINYIN

    fun mode(draft: LatexInput): LatexInputMode {
        var mathEnd = ""
        var i = 0
        val end = draft.cursor
        val text = draft.text
        while (i < end) {
            when (text[i++]) {
                '%' -> {
                    while (i < end && text[i] != '\n') i++
                }
                '\\' -> {
                    if (i == end) return LatexInputMode.TEX
                    if (text[i] in 'a'..'z' || text[i] in 'A'..'Z') {
                        while (i < end && (text[i] in 'a'..'z' || text[i] in 'A'..'Z')) i++
                        if (i == end) return LatexInputMode.TEX
                    } else {
                        val mark = text[i++]
                        mathEnd = when {
                            mathEnd == "" && mark == '[' -> "]"
                            mathEnd == "" && mark == '(' -> ")"
                            mathEnd == "]" && mark == ']' || mathEnd == ")" && mark == ')' -> ""
                            else -> mathEnd
                        }
                    }
                }
                '$' -> when (mathEnd) {
                    "" -> mathEnd = when {
                        i >= end || text[i] != '$' -> "$"
                        draft.emptyPairAt(i - 1) -> {
                            i++
                            ""
                        }
                        else -> {
                            i++
                            "$$"
                        }
                    }
                    "$" -> mathEnd = ""
                    "$$" -> if (i < end && text[i] == '$') {
                        i++
                        mathEnd = ""
                    }
                }
            }
        }
        return when {
            mathEnd.isNotEmpty() -> LatexInputMode.TEX
            enabled -> LatexInputMode.PINYIN
            else -> LatexInputMode.ABC
        }
    }
}
