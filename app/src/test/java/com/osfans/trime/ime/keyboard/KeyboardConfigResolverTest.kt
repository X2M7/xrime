/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.ime.keyboard

import com.osfans.trime.data.theme.ThemeTestSupport
import com.osfans.trime.data.theme.model.KeyActionToken
import com.osfans.trime.data.theme.model.TextKeyboard
import com.osfans.trime.ime.core.EditorKeyboard
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class KeyboardConfigResolverTest :
    StringSpec({
        val base = ThemeTestSupport.decodeBuiltinTheme("trime.yaml").presetKeyboards.getValue("default")

        "built-in T9 number pages use the same twenty slots as pinyin" {
            for (themeName in listOf("trime.yaml", "tongwenfeng.trime.yaml")) {
                val presets = ThemeTestSupport.decodeBuiltinTheme(themeName).presetKeyboards
                val numeric = presets.getValue("number")
                val t9 = presets.getValue("luna_pinyin_t9")
                val paired = pairNumberStyle(numeric, t9)
                paired.horizontalGap shouldBe t9.horizontalGap
                paired.verticalGap shouldBe t9.verticalGap
                paired.keys.map { it.width to it.height } shouldBe t9.keys.map { it.width to it.height }
                paired.keys.map {
                    when (val click = it.click) {
                        is KeyActionToken.Inline -> click.commit
                        is KeyActionToken.Plain -> click.token
                        null -> null
                    }
                } shouldBe listOf(
                    "-", "1", "2", "3", "T9_backspace",
                    "@", "4", "5", "6", ".",
                    ":", "7", "8", "9", ",",
                    "Keyboard_symbols", "Keyboard_return", "0", "T9_space", "T9_enter",
                )
                paired.keys[16].label shouldBe "中文"
                paired.keys[1].keyBackColor shouldBe t9.keys[1].keyBackColor
                paired.asciiMode shouldBe 1
                paired.t9Layout shouldBe false
                paired.t9Sidebar shouldBe false
                val incomplete = t9.copy(t9NumberKeys = t9.t9NumberKeys.dropLast(1))
                pairNumberStyle(numeric, incomplete).keys.map { it.click } shouldBe numeric.keys.map { it.click }
            }
        }

        "the numeric page ignores empty sidebar slots when taking colors from each T9 row" {
            fun key(color: String) = TextKeyboard.TextKey(click = KeyActionToken.Plain("1"), keyBackColor = color, width = 50f)
            val blank = TextKeyboard.TextKey(width = 50f, keyBackColor = "sidebar")
            val t9 = TextKeyboard(keys = listOf(blank, key("row1"), blank, key("row2")))
            val number = TextKeyboard(keys = List(4) { key("old") })
            pairNumberStyle(number, t9).keys.map { it.keyBackColor } shouldBe listOf("row1", "row1", "row2", "row2")
        }

        "paired style respects explicit columns and zero-width empty keys" {
            fun key(color: String) = TextKeyboard.TextKey(click = KeyActionToken.Plain("1"), keyBackColor = color)
            val source = TextKeyboard(width = 25f, columns = 2, keys = listOf(key("row1"), key("row1"), key("row2")))
            val number = TextKeyboard(width = 25f, columns = 2, keys = listOf(key("old"), TextKeyboard.TextKey(), key("old"), key("old")))
            val paired = pairNumberStyle(number, source)
            paired.keys.last().keyBackColor shouldBe "row2"
            paired.keys.map { it.click } shouldBe number.keys.map { it.click }
        }

        "standalone numeric editors and the English number page share the nine-key geometry" {
            val number = ThemeTestSupport.decodeBuiltinTheme("trime.yaml").presetKeyboards.getValue("number")
            val custom = number.copy(keys = number.keys.take(12))
            custom.forNumberEditor(EditorKeyboard.NUMBER) shouldBe custom
            val numeric = number.forNumberEditor(EditorKeyboard.NUMBER)
            numeric.keys.map { it.width } shouldBe number.keys.map { it.width }
            listOf(5, 10, 16).map { (numeric.keys[it].click as KeyActionToken.Inline).commit } shouldBe listOf("*", "#", "+")
            number.forNumberEditor(EditorKeyboard.ASCII).keys[16].label shouldBe "ABC"
            number.forNumberEditor(EditorKeyboard.USER).keys[16].label shouldBe "中文"
        }

        "standard full-pinyin Chinese and English layouts share geometry and letters" {
            val presets = ThemeTestSupport.decodeBuiltinTheme("trime.yaml").presetKeyboards
            val chinese = presets.getValue("default")
            val english = presets.getValue(chinese.asciiKeyboard)
            english.asciiMode shouldBe 1
            english.keys.map { it.width to it.height } shouldBe chinese.keys.map { it.width to it.height }
            english.keys.take(20) shouldBe chinese.keys.take(20)
            english.width shouldBe chinese.width
            english.height shouldBe chinese.height
        }

        "valid import chains and unknown-keyboard fallback retain the complete preset" {
            val presets = mapOf("default" to base, "a" to base.copy(importPreset = "b"), "b" to base.copy(importPreset = "default"))
            resolveKeyboardConfig("a", presets) shouldBe base
            resolveKeyboardConfig("missing", presets) shouldBe base
            resolveKeyboardConfig("missing", emptyMap()) shouldBe null
        }

        "self imports and missing alias targets cannot recurse through the default forever" {
            shouldThrow<IllegalArgumentException> { resolveKeyboardConfig("default", mapOf("default" to base.copy(importPreset = "default"))) }
            shouldThrow<IllegalArgumentException> { resolveKeyboardConfig("default", mapOf("default" to base.copy(importPreset = "missing"))) }
        }

        "multi-keyboard cycles are bounded" {
            shouldThrow<IllegalArgumentException> {
                resolveKeyboardConfig("a", mapOf("a" to base.copy(importPreset = "b"), "b" to base.copy(importPreset = "a")))
            }
        }

        "switch targets resolve existing and compatible layouts before the default" {
            val presets =
                linkedMapOf(
                    "default" to base,
                    "custom" to base,
                    "__compat_symbols" to base,
                )
            val fallbacks = mapOf("symbols" to "__compat_symbols", "number" to "missing")

            normalizeKeyboardTarget("custom", presets, fallbacks) shouldBe "custom"
            normalizeKeyboardTarget("symbols", presets, fallbacks) shouldBe "__compat_symbols"
            normalizeKeyboardTarget("number", presets, fallbacks) shouldBe "default"
            normalizeKeyboardTarget("unknown", presets, fallbacks) shouldBe "default"
        }

        "a missing default still resolves to an existing compatible letter layout" {
            val presets = linkedMapOf("custom" to base, "__compat_letter" to base)
            normalizeKeyboardTarget("unknown", presets, mapOf("letter" to "__compat_letter")) shouldBe "__compat_letter"
        }

        "landscape targets can reuse compatibility lookup without replacing a valid base" {
            val presets = mapOf("base" to base.copy(landscapeKeyboard = "symbols"), "__compat_symbols" to base)
            val fallbacks = mapOf("symbols" to "__compat_symbols")

            resolveLandscapeKeyboard("base", presets, fallbacks) shouldBe "__compat_symbols"
            resolveLandscapeKeyboard(
                "base",
                presets + ("base" to base.copy(landscapeKeyboard = "missing_landscape")),
                fallbacks,
            ) shouldBe "base"
        }

        for (theme in listOf("trime", "tongwenfeng.trime")) {
            "manual ASCII keeps the schema letter layout after hide show in $theme" {
                val presets = ThemeTestSupport.decodeBuiltinTheme("$theme.yaml").presetKeyboards
                val native = resolveKeyboardConfig("luna_pinyin_t9", presets)!!
                val letter = presets.getValue("letter")
                val actual = presets + ("__compat_letter" to letter)
                val fallbacks = mapOf("letter" to "__compat_letter")
                native.asciiKeyboard shouldBe "letter"
                letter.asciiKeyboard shouldBe ""
                resolveAsciiKeyboard(native.asciiKeyboard, actual, fallbacks) shouldBe "letter"
            }
        }

        "the native schema custom imported ASCII layout precedes theme letter and compatibility" {
            val presets = mapOf(
                "default" to base,
                "letter" to base.copy(asciiMode = 1),
                "custom_alias" to base.copy(importPreset = "custom_ascii"),
                "custom_ascii" to base.copy(asciiMode = 1),
                "__compat_letter" to base.copy(asciiMode = 1),
            )
            resolveAsciiKeyboard("custom_alias", presets, mapOf("letter" to "__compat_letter")) shouldBe "custom_alias"
        }

        "missing or non ASCII schema targets preserve a valid current theme letter layout" {
            val presets = mapOf("default" to base, "letter" to base.copy(asciiMode = 1), "native_only" to base)
            resolveAsciiKeyboard("missing", presets, emptyMap()) shouldBe "letter"
            resolveAsciiKeyboard("native_only", presets, emptyMap()) shouldBe "letter"
        }

        "an invalid current letter can use a valid compatible ASCII fallback" {
            val presets = mapOf("default" to base, "letter" to base, "__compat_letter" to base.copy(asciiMode = 1))
            resolveAsciiKeyboard("", presets, mapOf("letter" to "__compat_letter")) shouldBe "__compat_letter"
        }

        "cyclic ASCII imports remain bounded and fall back to a valid letter" {
            val presets = mapOf("default" to base, "cycle" to base.copy(importPreset = "cycle"), "letter" to base.copy(asciiMode = 1))
            resolveAsciiKeyboard("cycle", presets, emptyMap()) shouldBe "letter"
        }

        "a theme without an ASCII layout retains its existing default fallback" {
            resolveAsciiKeyboard("missing", mapOf("default" to base), emptyMap()) shouldBe "default"
        }

        "landscape native schema configuration selects its own ASCII layout before the final override" {
            val presets = mapOf(
                "default" to base,
                "native" to base.copy(landscapeKeyboard = "native_land"),
                "native_land" to base.copy(asciiKeyboard = "english_land"),
                "letter" to base.copy(asciiMode = 1),
                "english_land" to base.copy(asciiMode = 1, landscapeKeyboard = "english_final"),
                "english_final" to base.copy(asciiMode = 1),
            )
            val native = resolveLandscapeKeyboard("native", presets, emptyMap())
            val ascii = resolveAsciiKeyboard(resolveKeyboardConfig(native, presets)!!.asciiKeyboard, presets, emptyMap())
            resolveLandscapeKeyboard(ascii, presets, emptyMap()) shouldBe "english_final"
        }
    })
