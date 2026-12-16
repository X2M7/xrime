/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.latex

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class LatexPinyinTest : StringSpec({
    "unconfirmed spelling stays local and outdated lookups cannot select a word" {
        val draft = LatexInput()
        draft.toggleLive()
        val pinyin = LatexPinyin()
        pinyin.acceptsLetters(draft) shouldBe false
        pinyin.enabled = true
        pinyin.acceptsLetters(draft) shouldBe true
        "nihao".forEach { pinyin.append(it.toString()) shouldBe true }
        pinyin.receive("ni", listOf("你")) shouldBe false
        draft.shouldRender shouldBe false
        pinyin.receive("nihao", listOf("你好", "拟好", "你好")) shouldBe true
        pinyin.words shouldBe listOf("你好", "拟好")
        draft.insert(pinyin.words.first())
        pinyin.clear()
        pinyin.receive("nihao", listOf("你好")) shouldBe false
        draft.text shouldBe "你好"
        draft.shouldRender shouldBe true
    }

    "backspace edits the spelling and clears the previous menu" {
        val pinyin = LatexPinyin().apply { enabled = true }
        pinyin.append("'") shouldBe false
        "xi'an".forEach { pinyin.append(it.toString()) shouldBe true }
        pinyin.receive("xi'an", listOf("西安"))
        pinyin.delete()
        pinyin.words.isEmpty() shouldBe true
        pinyin.spelling shouldBe "xi'a"
        pinyin.append("1") shouldBe false
        pinyin.append("A") shouldBe false
        pinyin.append("ab") shouldBe false
        pinyin.clear()
        repeat(64) { pinyin.append("x") shouldBe true }
        pinyin.append("a") shouldBe false
        pinyin.enabled = false
        pinyin.receive(pinyin.spelling, listOf("词")) shouldBe false
    }

    "inline and displayed math or commands temporarily use direct input" {
        val pinyin = LatexPinyin().apply { enabled = true }
        for ((open, close) in listOf("$" to "$", "$$" to "$$", "\\(" to "\\)", "\\[" to "\\]")) {
            val draft = LatexInput()
            draft.insert("正文" + open)
            pinyin.acceptsLetters(draft) shouldBe false
            draft.insert("x_1 + \\alpha" + close)
            pinyin.acceptsLetters(draft) shouldBe true
            draft.move(2 + open.length + 1)
            pinyin.acceptsLetters(draft) shouldBe false
        }
        val draft = LatexInput()
        draft.insert("\\")
        pinyin.acceptsLetters(draft) shouldBe false
        draft.insert("textbf")
        pinyin.acceptsLetters(draft) shouldBe false
        draft.insertPair("{}")
        pinyin.acceptsLetters(draft) shouldBe true
        draft.insert("价格\\$5 % $\n")
        pinyin.acceptsLetters(draft) shouldBe true
    }

    "commas and periods follow the text language except inside math and TeX commands" {
        val pinyin = LatexPinyin()
        val draft = LatexInput()
        for (enabled in listOf(false, true)) {
            pinyin.enabled = enabled
            val prose = if (enabled) LatexInputMode.PINYIN else LatexInputMode.ABC
            pinyin.mode(draft) shouldBe prose
            prose.punctuation(",") shouldBe if (enabled) "，" else ","
            prose.punctuation(".") shouldBe if (enabled) "。" else "."
            draft.insert("\\")
            pinyin.mode(draft) shouldBe LatexInputMode.TEX
            pinyin.mode(draft).punctuation(",") shouldBe ","
            draft.insert("textbf")
            pinyin.mode(draft) shouldBe LatexInputMode.TEX
            draft.insert("{正文}\\[a")
            pinyin.mode(draft) shouldBe LatexInputMode.TEX
            pinyin.mode(draft).punctuation(".") shouldBe "."
            draft.insert(",b\\]")
            pinyin.mode(draft) shouldBe prose
        }
    }

    "tap offsets skip the entire preedit and caret after replacing nihao with 你好" {
        // 第nihao│句 becomes 第你好句
        LatexInput.sourceOffset(0, 1, 5, 3) shouldBe 0
        for (i in 1..7) LatexInput.sourceOffset(i, 1, 5, 3) shouldBe 3
        LatexInput.sourceOffset(8, 1, 5, 3) shouldBe 4
        LatexInput.sourceOffset(4, 1, 0, 1) shouldBe 3
    }

    "leaving an empty dollar shortcut restores pinyin" {
        val draft = LatexInput()
        val pinyin = LatexPinyin().apply { enabled = true }
        draft.insertPair("$$")
        draft.step(1)
        pinyin.acceptsLetters(draft) shouldBe true
    }

    "two taps on the dollar pair make a display math pair" {
        val draft = LatexInput()
        val pinyin = LatexPinyin().apply { enabled = true }
        repeat(2) { draft.insertPair("$$") }
        pinyin.acceptsLetters(draft) shouldBe false
        draft.insert("x")
        draft.step(1)
        pinyin.acceptsLetters(draft) shouldBe false
        draft.step(1)
        pinyin.acceptsLetters(draft) shouldBe true
    }

    "math shortcut and cursor motion leave the surrounding text in pinyin" {
        val draft = LatexInput()
        val pinyin = LatexPinyin().apply { enabled = true }
        draft.insertPair("$$")
        pinyin.acceptsLetters(draft) shouldBe false
        draft.insert("x")
        draft.step(1)
        pinyin.acceptsLetters(draft) shouldBe true
        draft.step(-1)
        pinyin.acceptsLetters(draft) shouldBe false
        draft.move(0)
        pinyin.acceptsLetters(draft) shouldBe true
    }
})
