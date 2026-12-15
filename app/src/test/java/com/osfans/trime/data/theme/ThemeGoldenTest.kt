/*
 * SPDX-FileCopyrightText: 2015 - 2026 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.data.theme

import com.osfans.trime.data.theme.model.KeyActionToken
import com.osfans.trime.data.theme.model.TextKeyboard
import com.osfans.trime.ime.keyboard.measureKeyboardRows
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.maps.shouldContainKey
import io.kotest.matchers.shouldBe

/** Check the source templates and the actual keyboards used after decoding both themes. */
class ThemeGoldenTest :
    BehaviorSpec({
        Given("the built-in tongwenfeng.trime.yaml") {
            val theme = ThemeTestSupport.decodeBuiltinTheme("tongwenfeng.trime.yaml")

            When("the whole file is decoded") {
                Then("theme header and style scalars are preserved") {
                    theme.name shouldBe "标准"
                    val style = theme.style
                    style.autoCaps shouldBe false
                    style.candidateTextSize shouldBe 18f
                    style.keyTextSize shouldBe 24f
                    style.keyWidth shouldBe 10f
                    style.keyboardHeight shouldBe 250
                    style.keyboardHeightLand shouldBe 200
                }

                Then("style values referenced through anchors/aliases resolve to the anchored values") {
                    // File defines height: {4: &jpgd4 48}, 6: &hgap 4, 7: &sgap 12, 1: &round1 6;
                    // style references them via *jpgd4 / *hgap / *sgap / *round1.
                    val style = theme.style
                    style.keyHeight shouldBe 48
                    style.horizontalGap shouldBe 4
                    style.verticalGap shouldBe 12
                    style.roundCorner shouldBe 6f
                }

                Then("enter labels are decoded") {
                    val enterLabel = theme.style.enterLabels
                    enterLabel.go shouldBe "前往"
                    enterLabel.done shouldBe "完成"
                    enterLabel.default shouldBe "Enter"
                }

                Then("letter shortcuts and row colors survive layout generation") {
                    for (name in listOf("default", "letter")) {
                        val keyboard = theme.presetKeyboards.getValue(name)
                        val q = keyboard.keys.single { it.click == KeyActionToken.Plain("q") }
                        q.longClick shouldBe KeyActionToken.Plain("1")
                        q.keyBackColor shouldBe "bh1"
                        q.keyTextColor shouldBe "th1"
                        keyboard.keys.first().keyBackColor shouldBe q.keyBackColor
                        keyboard.keys.first().keyTextColor shouldBe q.keyTextColor
                        keyboard.keys.single { it.click == KeyActionToken.Plain("a") }.keyBackColor shouldBe "bh2"
                        keyboard.keys.single { it.click == KeyActionToken.Plain("z") }.keyBackColor shouldBe "bh3"
                    }
                }

                Then("all 46 color schemes are decoded, with the default scheme intact") {
                    theme.presetColorSchemes.size shouldBe 46
                    val defaultScheme = theme.presetColorSchemes.entries.first { it.key == "default" }
                    defaultScheme.value["name"] shouldBe "标准／Standard"
                    defaultScheme.value["dark_scheme"] shouldBe "steam"
                }

                Then("fallback colors override table is decoded") {
                    theme.fallbackColors shouldBe mapOf("candidate_text_color" to "text_color")
                }

                Then("preset keys with inline maps are decoded") {
                    theme.presetKeys shouldContainKey "BRIGHTNESS_DOWN"
                    val brightnessDown = theme.presetKeys.getValue("BRIGHTNESS_DOWN")
                    brightnessDown.label shouldBe "亮度-"
                    brightnessDown.send shouldBe "BRIGHTNESS_DOWN"
                }
            }
        }

        Given("the built-in trime.yaml") {
            val theme = ThemeTestSupport.decodeBuiltinTheme("trime.yaml")

            When("the whole file is decoded") {
                Then("theme header and style scalars are preserved") {
                    theme.name shouldBe "預設"
                    val style = theme.style
                    style.candidateTextSize shouldBe 22f
                    style.keyHeight shouldBe 44
                    style.horizontalGap shouldBe 1
                }

                Then("color schemes and preset keys are decoded") {
                    theme.presetColorSchemes.size shouldBe 38
                    theme.presetColorSchemes.getValue("default")["dark_scheme"] shouldBe "graphite"
                    theme.presetColorSchemes.getValue("graphite")["light_scheme"] shouldBe "default"
                    val brightnessDown = theme.presetKeys.getValue("BRIGHTNESS_DOWN")
                    brightnessDown.label shouldBe "亮度-"
                    brightnessDown.send shouldBe "BRIGHTNESS_DOWN"
                }

                Then("the timestamp gesture is available on the standard full keyboards") {
                    val timestamp = theme.presetKeys.getValue("TimestampISO8601")
                    timestamp.command shouldBe "date_iso8601"
                    listOf("default", "letter").forEach { name ->
                        val b = theme.presetKeyboards.getValue(name).keys.single { it.click == KeyActionToken.Plain("b") }
                        b.swipeDown shouldBe KeyActionToken.Plain("TimestampISO8601")
                    }
                }
            }
        }
        Given("the generated layouts in both built-in themes") {
            listOf("tongwenfeng.trime.yaml", "trime.yaml").forEach { name ->
                val (theme, node) = ThemeTestSupport.themeAndNode("src/main/assets/shared/$name")
                val boards = theme.presetKeyboards
                val layouts = setOf("default", "letter", "luna_pinyin_t9", "number", "symbols", "xrime_text_editor")
                val letters = "qwertyuiopasdfghjklzxcvbnm".map { it.toString() }
                fun key(layout: String, click: String): TextKeyboard.TextKey =
                    boards.getValue(layout).keys.single { it.click == KeyActionToken.Plain(click) }

                Then("$name ships only six layouts with letter templates and metadata for generated pages") {
                    val source = ThemeTestSupport.yaml.decodeFromYamlNode<Theme>(node)
                    source.xrimeLayouts shouldBe true
                    source.presetKeyboards.keys shouldBe layouts
                    for (id in listOf("default", "letter")) {
                        source.presetKeyboards.getValue(id).keys.map { it.click } shouldBe
                            (letters + "Keyboard_ascii").map { KeyActionToken.Plain(it) }
                    }
                    for (id in listOf("number", "symbols")) {
                        val metadata = source.presetKeyboards.getValue(id)
                        metadata.keys shouldBe emptyList()
                        boards.getValue(id).name shouldBe metadata.name
                    }
                    boards.keys shouldBe layouts
                    boards.filterValues { it.keys.isEmpty() }.keys shouldBe emptySet()
                    for (id in listOf("luna_pinyin_t9", "xrime_text_editor")) {
                        boards.getValue(id) shouldBe source.presetKeyboards.getValue(id)
                    }
                }

                Then("$name defaults to the same five rows for Chinese and English, including the digit strip") {
                    val default = boards.getValue("default")
                    val letter = boards.getValue("letter")
                    default.name shouldBe "全拼"
                    default.asciiMode shouldBe 0
                    default.asciiKeyboard shouldBe "letter"
                    default.lock shouldBe true
                    letter.name shouldBe "英文"
                    letter.asciiMode shouldBe 1
                    letter.resetAsciiMode shouldBe true
                    letter.lock shouldBe false
                    val digits = "1234567890".map { it.toString() }
                    val shifted = "!@#$%^&*()".map { it.toString() }
                    for (id in listOf("default", "letter", "symbols")) {
                        val layout = boards.getValue(id)
                        layout.width shouldBe 10f
                        layout.height shouldBe 50f
                        layout.columns shouldBe 10
                        measureKeyboardRows(layout, 360, theme.style.keyWidth, theme.style.keyHeight).map { it.widthWeight } shouldBe
                            List(5) { 100f }
                        val literal = shifted.map { KeyActionToken.Inline(commit = it, label = it) }
                        if (id == "symbols") {
                            layout.keys.take(10).map { it.click } shouldBe literal
                            layout.keys.count { it.click != null } shouldBe 46
                            key(id, "Keyboard_return").label shouldBe "ABC"
                            continue
                        }
                        val strip = layout.keys.take(10)
                        strip.map { it.hint } shouldBe shifted
                        strip.map { it.longClick } shouldBe literal
                        val shift = if (id == "letter") "Shift_L" else "T9_separator"
                        val language = if (id == "letter") "Keyboard_native" else "Keyboard_ascii"
                        val controls = listOf("T9_backspace", "Keyboard_symbols", language, ",", "space", ".", "Keyboard_number", "T9_enter")
                        val expected = digits + letters.take(19) + shift + letters.drop(19) + controls
                        layout.keys.mapNotNull { it.click } shouldBe expected.map { KeyActionToken.Plain(it) }
                        val globe = key(id, language)
                        globe.label shouldBe "ic@web"
                        globe.longClick shouldBe KeyActionToken.Plain("TogglePinyinLayout")
                        globe.sendBindings shouldBe true
                        globe.ascii shouldBe null
                        globe.composing shouldBe null
                        globe.hasMenu shouldBe null
                        globe.paging shouldBe null
                    }
                    letter.keys.map { it.width to it.height } shouldBe default.keys.map { it.width to it.height }
                }

                Then("$name uses the T9 number keys and the same twenty slots for direct numeric input") {
                    val t9 = boards.getValue("luna_pinyin_t9")
                    val number = boards.getValue("number")
                    number.asciiMode shouldBe 1
                    number.t9Layout shouldBe false
                    number.t9Sidebar shouldBe false
                    number.keys.map { it.width to it.height } shouldBe t9.keys.map { it.width to it.height }
                    number.keys.map { it.click } shouldBe t9.t9NumberKeys.map { it.click }
                    number.keys.map { it.click } shouldBe listOf(
                        "-", "1", "2", "3", "T9_backspace",
                        "@", "4", "5", "6", ".",
                        ":", "7", "8", "9", ",",
                        "Keyboard_symbols", "Keyboard_return", "0", "T9_space", "T9_enter",
                    ).map {
                        if (it in listOf("-", "@", ".", ":", ",")) KeyActionToken.Inline(commit = it, label = it) else KeyActionToken.Plain(it)
                    }
                }

                Then("$name provides a working text editor with a private copy gesture and return action") {
                    val panel = boards.getValue("xrime_text_editor")
                    panel.width shouldBe 20f
                    panel.height shouldBe 44f
                    panel.keys.map { it.click } shouldBe listOf(
                        "select_all", "Home", "Up", "End", "clipboard_window",
                        "cut", "Left", "Down", "Right", "copy",
                        "paste", "undo", "Tab", "redo", "BackSpace", "Keyboard_return",
                    ).map { KeyActionToken.Plain(it) }
                    key("xrime_text_editor", "copy").longClick shouldBe KeyActionToken.Plain("private_copy")
                    panel.keys.last().width shouldBe 100f
                    theme.presetKeys.getValue("clipboard_window").command shouldBe "clipboard_window"
                    theme.presetKeys.getValue("private_copy").command shouldBe "private_copy"
                }

                Then("$name defines three distinct navigation commands and the expected layouts") {
                    mapOf("Keyboard_ascii" to ".ascii", "Keyboard_native" to ".native", "Keyboard_return" to ".return")
                        .forEach { (action, target) ->
                            val preset = theme.presetKeys.getValue(action)
                            preset.send shouldBe "Eisu_toggle"
                            preset.select shouldBe target
                            preset.toggle shouldBe ""
                        }
                    theme.presetKeys.getValue("Keyboard_ascii").label shouldBe "EN"
                    theme.presetKeys.getValue("Keyboard_native").label shouldBe "中文"
                    listOf("Keyboard_return", "liquid_keyboard_exit").forEach {
                        theme.presetKeys.getValue(it).label shouldBe "ic@arrow_left"
                    }
                    theme.presetKeys.size shouldBe if (name == "trime.yaml") 120 else 106
                    theme.presetKeys.getValue("TogglePinyinLayout").command shouldBe "toggle_pinyin_layout"
                    theme.presetKeys.getValue("Keyboard_symbols").select shouldBe "symbols"
                    theme.presetKeys.getValue("Keyboard_number").select shouldBe "number"
                }

                Then("$name opens xrime rather than another installed Trime") {
                    theme.presetKeys.getValue("TrimeApp").option shouldBe "com.x2m7.xrime"
                    theme.presetKeys.getValue("TrimeCmp").option shouldBe "com.x2m7.xrime/com.osfans.trime.ui.main.MainActivity"
                }

                Then("$name gives full pinyin and T9 the same space and backspace icons and space gestures") {
                    val space = theme.presetKeys.getValue("space")
                    space.label shouldBe "ic@keyboard_space"
                    space.send shouldBe "space"
                    space.slideCursor shouldBe true
                    theme.presetKeys.getValue("T9_space") shouldBe space
                    val t9Space = key("luna_pinyin_t9", "T9_space")
                    t9Space.label shouldBe ""
                    t9Space.longClick shouldBe KeyActionToken.Plain("VOICE_ASSIST")
                    for (layout in listOf("default", "letter", "symbols")) {
                        val fullSpace = key(layout, "space")
                        fullSpace.label shouldBe t9Space.label
                        fullSpace.longClick shouldBe t9Space.longClick
                        key(layout, "T9_backspace").label shouldBe "ic@backspace_outline"
                    }
                    listOf("BackSpace", "T9_backspace").forEach {
                        theme.presetKeys.getValue(it).label shouldBe "ic@backspace_outline"
                    }
                    key("luna_pinyin_t9", "T9_backspace").label shouldBe ""
                }

                Then("$name auxiliary return keys stay usable while composition or candidates are present") {
                    listOf("number", "symbols").forEach { layout ->
                        val back = key(layout, "Keyboard_return")
                        back.sendBindings shouldBe true
                        back.ascii shouldBe null
                        back.composing shouldBe null
                        back.hasMenu shouldBe null
                        back.paging shouldBe null
                    }
                    val number = key("symbols", "Keyboard_number")
                    number.composing shouldBe null
                    number.hasMenu shouldBe null
                    number.paging shouldBe null
                }
            }
        }
        Given("the T9 layouts in both built-in themes") {
            listOf("tongwenfeng.trime.yaml", "trime.yaml").forEach { name ->
                Then("$name preserves numeric T9 input and its alphabetic fallback") {
                    val theme = ThemeTestSupport.decodeBuiltinTheme(name)
                    val keyboard = theme.presetKeyboards.getValue("luna_pinyin_t9")
                    keyboard.asciiMode shouldBe 0
                    keyboard.asciiKeyboard shouldBe "letter"
                    keyboard.keyboardHeightLand shouldBe 200
                    keyboard.t9Layout shouldBe true
                    keyboard.t9Sidebar shouldBe true
                    val rows = keyboard.keys.chunked(5)
                    rows.size shouldBe 4
                    rows.forEach { row ->
                        row.map { it.width } shouldBe listOf(17f, 22f, 22f, 22f, 17f)
                    }
                    val upperRows = rows.take(3)
                    upperRows.forEach { it.first().click shouldBe null }
                    upperRows.map { it.last().click } shouldBe
                        listOf("T9_backspace", "T9_retype", "T9_digit_0").map { KeyActionToken.Plain(it) }
                    val grid = upperRows.flatMap { it.subList(1, 4) }
                    grid.map { it.label } shouldBe listOf("分词", "abc", "def", "ghi", "jkl", "mno", "pqrs", "tuv", "wxyz")
                    grid.map { it.hint } shouldBe (1..9).map { it.toString() }
                    grid.map { it.click } shouldBe
                        listOf(KeyActionToken.Plain("T9_separator")) + (2..9).map { KeyActionToken.Plain(it.toString()) }
                    grid.map { it.longClick } shouldBe
                        (1..9).map { KeyActionToken.Plain("T9_digit_$it") }
                    theme.presetKeys.getValue("T9_separator").send shouldBe "apostrophe"
                    (0..9).forEach {
                        theme.presetKeys.getValue("T9_digit_$it").command shouldBe "t9_digit"
                        theme.presetKeys.getValue("T9_digit_$it").option shouldBe it.toString()
                    }
                    theme.presetKeys.getValue("T9_retype").label shouldBe "重输"
                    theme.presetKeys.getValue("T9_retype").command shouldBe "t9_cancel"
                    theme.presetKeys.getValue("T9_backspace").repeatable shouldBe true
                    val bottom = rows.last()
                    bottom.map { it.click } shouldBe
                        listOf("Keyboard_symbols", "Keyboard_ascii", "T9_space", "Keyboard_number", "T9_enter")
                            .map { KeyActionToken.Plain(it) }
                    bottom[1].longClick shouldBe KeyActionToken.Plain("TogglePinyinLayout")
                    bottom.map { it.label } shouldBe listOf("!@#", "ic@web", "", "123", "")
                    theme.presetKeys.getValue("T9_enter").label shouldBe "ic@keyboard_return"
                }
            }
        }
    })
