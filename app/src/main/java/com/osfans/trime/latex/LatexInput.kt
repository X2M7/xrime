/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.latex

/** Only retain a match length, never a history of keystrokes or text from another application. */
internal class LatexCommand {
    private var length = 0
    val pending get() = length > 0
    val slash get() = length == 1

    fun reset() { length = 0 }

    fun committed(part: String): Boolean {
        length = when {
            part == "/" -> 1
            part.isNotEmpty() && COMMAND.startsWith(part, length) -> length + part.length
            else -> 0
        }
        if (length != COMMAND.length) return false
        reset()
        return true
    }

    companion object {
        const val COMMAND = "/latex"

        // Check the actual cursor immediately before removing a command. Do not
        // consume a path component, URL, or text at a different cursor position.
        fun matches(before: String?, expected: String): Boolean {
            if (before == null || !before.endsWith(expected)) return false
            val boundary = before.length - expected.length
            return boundary == 0 || before[boundary - 1].isWhitespace() || before[boundary - 1] in "，。！？：；、（「【"
        }
    }
}

/** A draft lives in the IME only, and is never fed to the language model. */
internal class LatexInput {
    var live = false
        private set

    fun toggleLive() { live = !live }

    val shouldRender get() = live && hasExpression

    // Preserve UTF-16 offsets for touch hit-testing. These marks are display-only.
    val visibleText get() = text.replace(' ', '·').replace('\t', '→').replace('　', '□')

    var text: String = ""
        private set
    var cursor: Int = 0
        private set

    // An empty pair is a local placeholder, not a render request.
    val hasExpression: Boolean
        get() = text.any { !it.isWhitespace() && it !in "\${}" }

    // Only the two original delimiters of a shortcut may be erased together.
    private var pairs = mutableListOf<IntRange>()

    private fun replace(start: Int, end: Int, value: String) {
        val removed = start until end
        val delta = value.length - (end - start)
        fun shift(index: Int) = if (index < start) index else index + delta
        if (pairs.isNotEmpty()) {
            pairs = pairs.mapNotNullTo(mutableListOf()) {
                if (it.first in removed || it.last in removed) null else shift(it.first)..shift(it.last)
            }
        }
        text = text.replaceRange(start, end, value)
        cursor = start + value.length
    }

    fun insert(value: String): Boolean {
        val normalized = value.replace("\r\n", "\n").replace('\r', '\n')
        if (normalized.length > ARTICLE_LIMIT - text.length || normalized.isEmpty() ||
            normalized.any { it.isISOControl() && it != '\n' && it != '\t' }
        ) return false
        replace(cursor, cursor, normalized)
        return true
    }

    fun insertPair(pair: String): Boolean {
        if (pair != "$$" && pair != "{}") return false
        if (!insert(pair)) return false
        cursor--
        pairs.add((cursor - 1)..cursor)
        return true
    }

    fun emptyPairAt(start: Int) = (start..start + 1) in pairs

    fun move(position: Int) {
        val next = position.coerceIn(0, text.length)
        cursor = if (next in 1 until text.length && text[next].isLowSurrogate()) next - 1 else next
    }

    fun step(direction: Int) {
        when {
            direction < 0 && cursor > 0 -> cursor = text.offsetByCodePoints(cursor, -1)
            direction > 0 && cursor < text.length -> cursor = text.offsetByCodePoints(cursor, 1)
        }
    }

    fun backspace(): Boolean {
        if (cursor == 0) return false
        val start = text.offsetByCodePoints(cursor, -1)
        val end = if ((start..cursor) in pairs) cursor + 1 else cursor
        replace(start, end, "")
        return true
    }

    companion object {
        const val ARTICLE_LIMIT = 4096

        // The displayed spelling and caret are replaced by the selected word at commit time.
        fun sourceOffset(touch: Int, before: Int, spellingLength: Int, after: Int): Int = when {
            touch < before -> touch
            else -> after + (touch - before - spellingLength - 1).coerceAtLeast(0)
        }
    }
}
