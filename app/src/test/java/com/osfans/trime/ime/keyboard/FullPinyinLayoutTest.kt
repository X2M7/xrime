/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.ime.keyboard

import com.osfans.trime.data.theme.ThemeTestSupport
import com.osfans.trime.data.theme.model.KeyActionToken.Inline
import com.osfans.trime.data.theme.model.KeyActionToken.Plain
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class FullPinyinLayoutTest :
    StringSpec({
        val marks = "!@#$%^&*()".map { it.toString() }
        for (file in listOf("trime.yaml", "tongwenfeng.trime.yaml")) {
            val theme = ThemeTestSupport.decodeBuiltinTheme(file)
            val boards = theme.presetKeyboards
            "$file enables the new layouts without changing the nine-key symbol grid" {
                boards.getValue("symbols").fullPinyinLayout shouldBe true
                boards.getValue("luna_pinyin_t9").fullPinyinLayout shouldBe false
                theme.presetKeys.getValue("TogglePinyinLayout").command shouldBe "toggle_pinyin_layout"
            }
            val names = if (file == "trime.yaml") listOf("qwerty", "qwerty_ascii", "letter") else listOf("default", "letter")
            for (name in names) {
                val source = boards.getValue(name)
                val english = source.asciiMode == 1
                val main = FullPinyinLayout(english).layout(source)
                val symbols = FullPinyinLayout(english, punctuationEnglish = english).layout(source)
                "$file $name keeps the same five rows, bottom controls and backspace across layers" {
                    source.fullPinyinLayout shouldBe true
                    for (board in listOf(main, symbols)) {
                        for (width in listOf(320, 360, 411, 720, 1080, 1600)) {
                            measureKeyboardRows(board, width, 10f, 50).map { it.widthWeight } shouldBe List(5) { 100f }
                        }
                        val keys = board.keys.filter { it.hasKeyboardSlot }
                        keys.size shouldBe if (board === main) 45 else 46
                        keys[keys.size - 8].click shouldBe Plain("T9_backspace")
                        val bottom = keys.takeLast(7)
                        bottom.map { it.width.takeIf { width -> width > 0f } ?: board.width } shouldBe
                            listOf(14f, 14f, 10f, 24f, 10f, 14f, 14f)
                        bottom[1].longClick shouldBe Plain("TogglePinyinLayout")
                        bottom[3].click shouldBe Plain("space")
                        bottom[5].click shouldBe Plain("Keyboard_number")
                        bottom[6].click shouldBe Plain("T9_enter")
                    }
                    val switched = FullPinyinLayout(english, punctuationEnglish = !english).layout(source)
                    switched.keys.takeLast(7).first() shouldBe symbols.keys.takeLast(7).first()
                    main.keys.takeLast(7)[2].click shouldBe Plain(",")
                    main.keys.takeLast(7)[4].click shouldBe Plain(".")
                    main.keys.drop(10).all { it.hint.isEmpty() } shouldBe true
                    main.keys.takeLast(7).first().click shouldBe Plain("Keyboard_symbols")
                    symbols.keys.takeLast(7).first().click shouldBe Plain("Keyboard_return")
                }
                "$file $name shifts digits to literal punctuation in the same positions on a single page" {
                    val digits = main.keys.take(10)
                    digits.map { it.click } shouldBe "1234567890".map { Plain(it.toString()) }
                    digits.map { it.hint } shouldBe marks
                    digits.map { (it.longClick as Inline).commit } shouldBe marks
                    symbols.keys.take(10).map { it.click } shouldBe digits.map { it.longClick }
                    val values = symbols.keys.mapNotNull { (it.click as? Inline)?.commit }
                    values.size shouldBe 40
                    values.distinct().size shouldBe values.size
                    if (english) {
                        val ascii = ('!'..'~').filterNot { it.isLetterOrDigit() }.map { it.toString() }
                        values.containsAll(ascii) shouldBe true
                    }
                }
            }
        }
    })
