/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.ime.keyboard

import com.osfans.trime.data.theme.ThemeTestSupport
import com.osfans.trime.data.theme.model.KeyActionToken
import com.osfans.trime.data.theme.withCompatibleKeyboards
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class T9SymbolPageTest :
    StringSpec({
        val first = T9SymbolPage()
        val pages = generateSequence(first) { if (it.hasNext) it.step(1) else null }.toList()
        val builtin = ThemeTestSupport.decodeBuiltinTheme("trime.yaml")

        "the first page maps each Chinese symbol to its English key in place" {
            first.symbols shouldBe listOf(
                "，", "。", "？", "！", "、", "……",
                "@", "：", "；", "&", "^", "~",
                "“”", "“", "”", "（）", "（", "）",
            )
            first.toggle().symbols shouldBe listOf(
                ",", ".", "?", "!", "\\", "...",
                "@", ":", ";", "&", "^", "~",
                "\"\"", "\"", "\"", "()", "(", ")",
            )
        }

        "swapping languages preserves page, slot and navigation boundaries" {
            pages.size shouldBe 4
            for ((index, page) in pages.withIndex()) {
                page.symbols.size shouldBe 18
                page.toggle().index shouldBe index
                page.toggle().toggle() shouldBe page
                page.hasPrevious shouldBe (index > 0)
                page.hasNext shouldBe (index < pages.lastIndex)
                page.toggle().step(1) shouldBe page.step(1).toggle()
                page.toggle().step(-1) shouldBe page.step(-1).toggle()
                page.step(Int.MIN_VALUE) shouldBe first
                page.step(Int.MAX_VALUE) shouldBe pages.last()
            }
            first.step(-1) shouldBe first
            pages.last().step(1) shouldBe pages.last()
            pages[1].symbols.take(6) shouldBe listOf("/", "-", "♡", "*", "_", "%")
            pages[2].symbols.take(6) shouldBe listOf("【】", "【", "】", "《》", "《", "》")
            pages[2].toggle().symbols.take(6) shouldBe listOf("[]", "[", "]", "<>", "<", ">")
            pages[2].toggle().symbols.slice(9..11) shouldBe listOf("''", "'", "'")
            val english = pages.flatMap { it.toggle().symbols }
            val asciiSymbols = ('!'..'~').filterNot { it.isLetterOrDigit() }.map { it.toString() }
            english.containsAll(asciiSymbols) shouldBe true
        }

        "both themes retain four aligned rows, auxiliary controls and literal commits on every page" {
            for (theme in listOf(builtin, ThemeTestSupport.decodeBuiltinTheme("tongwenfeng.trime.yaml"))) {
                val t9 = theme.presetKeyboards.getValue("luna_pinyin_t9")
                val original = theme.presetKeyboards.getValue("symbols")
                T9SymbolPage.supports(t9) shouldBe true
                for (page in pages + pages.map { it.toggle() }) {
                    val layout = page.layout(t9, original)
                    layout.asciiMode shouldBe original.asciiMode
                    layout.resetAsciiMode shouldBe original.resetAsciiMode
                    layout.lock shouldBe false
                    layout.t9Layout shouldBe false
                    layout.t9Sidebar shouldBe false
                    layout.t9NumberKeys.isEmpty() shouldBe true
                    layout.horizontalGap shouldBe t9.horizontalGap
                    layout.verticalGap shouldBe t9.verticalGap
                    layout.keyboardHeight shouldBe t9.keyboardHeight
                    layout.keyboardHeightLand shouldBe t9.keyboardHeightLand
                    layout.roundCorner shouldBe t9.roundCorner

                    val keys = layout.keys
                    keys.size shouldBe 26
                    keys.all { it.hasKeyboardSlot } shouldBe true
                    for (width in listOf(320, 360, 412, 720, 1600)) {
                        measureKeyboardRows(layout, width, 10f, 55).map { it.widthWeight } shouldBe List(4) { 100f }
                    }
                    page.symbols.forEachIndexed { slot, glyph ->
                        val row = slot / 6
                        val key = keys[slot + row]
                        key.click shouldBe KeyActionToken.Inline(commit = glyph, label = glyph)
                        key.keyBackColor shouldBe t9.keys[row * 5 + 1].keyBackColor
                        key.keyTextColor shouldBe t9.keys[row * 5 + 1].keyTextColor
                    }
                    keys[6].click shouldBe t9.keys[4].click
                    keys[T9SymbolPage.PREVIOUS].click shouldBe KeyActionToken.Inline(commit = "", label = "△")
                    keys[T9SymbolPage.NEXT].click shouldBe KeyActionToken.Inline(commit = "", label = "▽")
                    keys[T9SymbolPage.TOGGLE].click shouldBe KeyActionToken.Inline(commit = "", label = "中/英")
                    keys[21].click shouldBe t9.t9NumberKeys[16].click
                    keys[23].click shouldBe t9.t9NumberKeys[18].click
                    keys[23].width shouldBe 3 * keys.first().width
                    keys[24].click shouldBe t9.keys[18].click
                    keys[25].click shouldBe t9.keys[19].click
                }
            }
        }

        "custom keyboards without the paired T9 controls keep their own symbols layout" {
            val t9 = builtin.presetKeyboards.getValue("luna_pinyin_t9")
            T9SymbolPage.supports(t9.copy(t9Layout = false)) shouldBe false
            T9SymbolPage.supports(t9.copy(t9Sidebar = false)) shouldBe false
            T9SymbolPage.supports(t9.copy(t9NumberKeys = emptyList())) shouldBe false
            T9SymbolPage.supports(t9.copy(keys = t9.keys.dropLast(1))) shouldBe false
        }

        "compatibility layout retains namespaced function keys and bypasses literal-key collisions" {
            val compatible = builtin.withCompatibleKeyboards(builtin)
            val t9 = compatible.presetKeyboards.getValue(compatible.fallbackKeyboards.getValue("luna_pinyin_t9"))
            val keys = first.layout(t9).keys
            fun action(index: Int) = compatible.presetKeys.getValue((keys[index].click as KeyActionToken.Plain).token)
            action(21).select shouldBe ".return"
            action(23).slideCursor shouldBe true
            action(24).select shouldBe compatible.fallbackKeyboards.getValue("number")
            keys[0].click shouldBe KeyActionToken.Inline(commit = "，", label = "，")
        }
    })
