/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.latex

import com.osfans.trime.data.theme.ThemeTestSupport
import com.osfans.trime.data.theme.model.KeyActionToken.Inline
import com.osfans.trime.data.theme.model.KeyActionToken.Plain
import com.osfans.trime.ime.keyboard.FullPinyinLayout
import com.osfans.trime.ime.keyboard.measureKeyboardRows
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class LatexLayoutTest : StringSpec({
    for (file in listOf("trime.yaml", "tongwenfeng.trime.yaml")) {
        val theme = ThemeTestSupport.decodeBuiltinTheme(file)
        val pinyin = theme.presetKeyboards.getValue("default")
        val main = LatexLayout.LETTERS.layout(theme)
        val bottom = main.keys.takeLast(7)
        "$file reuses the full-pinyin geometry, digit shortcuts and letter targets" {
            main.keys.map { it.width to it.height } shouldBe pinyin.keys.map { it.width to it.height }
            for (width in listOf(320, 360, 411, 720, 1080)) {
                measureKeyboardRows(main, width, 10f, 50) shouldBe measureKeyboardRows(pinyin, width, 10f, 50)
            }
            main.keys.take(10).map { (it.longClick as Inline).commit }.joinToString("") shouldBe FullPinyinLayout.SHIFTED
            for (letter in 'a'..'z') {
                val slot = pinyin.keys.indexOfFirst { it.click == Plain(letter.toString()) }
                val key = main.keys[slot]
                key.click shouldBe Plain(letter.toString())
                key.longClick shouldBe null
                key.swipeDown shouldBe null
                key.popup.isEmpty() shouldBe true
            }
        }
        "$file assigns the three math shortcuts only in the formula draft" {
            val slot = pinyin.keys.indexOfFirst { it.click == Plain("T9_separator") }
            val shortcuts = listOf(bottom[1], bottom[2], bottom[4])
            shortcuts.map { it.label } shouldBe listOf("$$", "_", "\\")
            shortcuts.map { (it.click as Inline).text } shouldBe shortcuts.map { it.label }
            shortcuts.map { it.hint } shouldBe listOf("{}", "^", ".")
            shortcuts.map { (it.longClick as Inline).text } shouldBe shortcuts.map { it.hint }
            main.keys[slot].click shouldBe Plain("Shift_L")
            main.keys[slot].label shouldBe FullPinyinLayout.SHIFT_ICON
            main.keys[slot].longClick shouldBe null
            main.keys.count { it.click == Plain("Shift_L") } shouldBe 1
            LatexLayout.SYMBOLS.layout(theme).keys.takeLast(7)[1] shouldBe bottom[1]
            bottom[3].click shouldBe Plain("space")
            bottom[3].longClick shouldBe null
            bottom.last().click shouldBe Plain("Right")
            bottom.last().longClick shouldBe Plain("Left")
            pinyin.keys[slot].label shouldBe "'"
            pinyin.keys.takeLast(7)[2].click shouldBe Plain(",")
            pinyin.keys.takeLast(7)[4].click shouldBe Plain(".")
        }
        "$file follows the cursor and language without moving the two punctuation keys" {
            val draft = LatexInput()
            val input = LatexPinyin()
            val originals = listOf(bottom[2], bottom[4])
            fun check(taps: List<String>, holds: List<String>) {
                val keys = originals.map { requireNotNull(LatexLayout.LETTERS.punctuation(it, input.mode(draft))) }
                keys.map { it.label } shouldBe taps
                keys.map { (it.click as Inline).text } shouldBe taps
                keys.map { it.hint } shouldBe holds
                keys.map { (it.longClick as Inline).text } shouldBe holds
                keys.map { it.width } shouldBe originals.map { it.width }
            }
            val shortcuts = listOf("_", "\\")
            val english = listOf(",", ".")
            val chinese = listOf("，", "。")
            check(english, shortcuts)
            input.enabled = true
            check(chinese, shortcuts)
            draft.insertPair("$$")
            check(shortcuts, listOf("^", "."))
            draft.insert("x")
            draft.step(1)
            check(chinese, shortcuts)
            input.enabled = false
            check(english, shortcuts)
            draft.step(-1)
            check(shortcuts, listOf("^", "."))
            draft.step(1)
            check(english, shortcuts)
            (main.keys[5].longClick as Inline).commit shouldBe "^"
        }
        "$file localizes literal punctuation on auxiliary pages and preserves decimal input" {
            for (page in listOf(LatexLayout.SYMBOLS, LatexLayout.NUMBER)) {
                val keys = page.layout(theme).keys
                for (mode in LatexInputMode.entries) {
                    val punctuation = keys.mapNotNull { page.punctuation(it, mode) }
                    val comma = if (mode == LatexInputMode.PINYIN) "，" else ","
                    val dot = if (mode == LatexInputMode.PINYIN && page == LatexLayout.SYMBOLS) "。" else "."
                    punctuation.map { it.label }.sorted() shouldBe listOf(comma, dot).sorted()
                    punctuation.map { (it.click as Inline).commit } shouldBe punctuation.map { it.label }
                }
            }
        }
        "$file allows literal punctuation and TeX commands without using external editor actions" {
            val symbols = LatexLayout.SYMBOLS.layout(theme)
            val number = LatexLayout.NUMBER.layout(theme)
            number.keyboardHeight shouldBe main.keyboardHeight
            number.keyboardHeightLand shouldBe main.keyboardHeightLand
            val marks = symbols.keys.mapNotNull { (it.click as? Inline)?.commit }
            marks.containsAll(listOf(".", ",", "'", "{", "}", "\\times ", "\\div ", "\\le ", "\\ge ", "\\infty ")) shouldBe true
            measureKeyboardRows(symbols, 360, 10f, 50).map { it.widthWeight } shouldBe List(5) { 100f }
            measureKeyboardRows(number, 360, 10f, 50).map { it.widthWeight } shouldBe List(4) { 100f }
            for (layout in listOf(main, symbols, number)) {
                val keys = layout.keys
                keys.count { it.click == Plain("space") } shouldBe 1
                keys.count { it.click == Plain("T9_backspace") } shouldBe 1
                keys.flatMap { listOf(it.click, it.longClick) }.filterIsInstance<Plain>().all {
                    it.token in LatexLayout.actions || it.token.singleOrNull()?.isLetterOrDigit() == true
                } shouldBe true
            }
        }
    }
    "no formula key can slide-delete editor text or start voice input" {
        LatexLayout.actions.values.none { it.slideDelete || it.command.isNotEmpty() } shouldBe true
        LatexLayout.actions.getValue("T9_backspace").repeatable shouldBe true
        LatexLayout.actions.getValue("space").slideCursor shouldBe true
    }
    "empty scaffolding stays local until there is a formula to preview" {
        val draft = LatexInput()
        draft.insertPair("$$")
        draft.insertPair("{}")
        draft.insert(" ")
        draft.hasExpression shouldBe false
        draft.insert("0")
        draft.hasExpression shouldBe true
        draft.backspace()
        draft.hasExpression shouldBe false
    }
})
