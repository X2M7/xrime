/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.ime.keyboard

import com.osfans.trime.data.theme.ThemeTestSupport
import com.osfans.trime.data.theme.model.KeyActionToken.Inline
import com.osfans.trime.data.theme.model.KeyActionToken.Plain
import com.osfans.trime.ime.core.EditorKeyboard
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class FullPinyinLayoutTest :
    StringSpec({
        val marks = "!@#$%^&*()".map { it.toString() }
        "Shift uses distinct icons for lowercase, one uppercase letter and caps lock" {
            FullPinyinLayout.shiftIcon(shifted = false, locked = false) shouldBe "ic@arrow_up_bold_outline"
            FullPinyinLayout.shiftIcon(shifted = true, locked = false) shouldBe "ic@arrow_up_bold"
            FullPinyinLayout.shiftIcon(shifted = true, locked = true) shouldBe "ic@apple_keyboard_caps"
        }
        for (file in listOf("trime.yaml", "tongwenfeng.trime.yaml")) {
            val theme = ThemeTestSupport.decodeBuiltinTheme(file)
            val boards = theme.presetKeyboards
            "$file enables the new layouts without changing the nine-key symbol grid" {
                boards.getValue("symbols").fullPinyinLayout shouldBe true
                boards.getValue("luna_pinyin_t9").fullPinyinLayout shouldBe false
                theme.presetKeys.getValue("TogglePinyinLayout").command shouldBe "toggle_pinyin_layout"
            }
            "$file starts the English Z row with the Shift icon" {
                val keys = boards.getValue("letter").keys
                val shift = keys[keys.indexOfFirst { it.click == Plain("z") } - 1]
                shift.click shouldBe Plain("Shift_L")
                shift.label shouldBe FullPinyinLayout.SHIFT_ICON
            }
            "$file uses the same five rows for password, email and forced ASCII, including their symbols" {
                val letters = boards.getValue("letter")
                for (symbols in listOf(null, true)) {
                    val layout = FullPinyinLayout(true, symbols, EditorKeyboard.ASCII).layout(letters)
                    measureKeyboardRows(layout, 360, 10f, 50).map { it.widthWeight } shouldBe List(5) { 100f }
                    layout.asciiMode shouldBe 1
                    (layout.keys.takeLast(7)[1].click as Inline).commit shouldBe "@"
                    layout.keys.none { it.longClick == Plain("TogglePinyinLayout") } shouldBe true
                }
            }
            for (name in listOf("default", "letter")) {
                val source = boards.getValue(name)
                val english = source.asciiMode == 1
                val main = FullPinyinLayout(english).layout(source)
                val symbols = FullPinyinLayout(english, punctuationEnglish = english).layout(source)
                "$file $name places the ellipsis and dash after yuan in both punctuation languages" {
                    for (punctuationEnglish in listOf(false, true)) {
                        val layout = FullPinyinLayout(english, punctuationEnglish).layout(source)
                        val row = layout.keys.drop(30).take(8)
                        val expected = if (punctuationEnglish) {
                            listOf("¥", "...", "—", "`", ":", ";", "?", "€")
                        } else {
                            listOf("￥", "……", "——", "、", "：", "；", "？", "！")
                        }
                        row.map { it.label } shouldBe expected
                        row.map { (it.click as Inline).commit } shouldBe expected
                    }
                }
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
