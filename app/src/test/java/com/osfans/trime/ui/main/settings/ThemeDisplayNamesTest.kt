/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.ui.main.settings

import com.osfans.trime.data.theme.ThemeTestSupport
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import java.util.Locale

class ThemeDisplayNamesTest :
    StringSpec({
        val simplified = ThemeDisplayNames(Locale.SIMPLIFIED_CHINESE)
        val traditional = ThemeDisplayNames(Locale.TRADITIONAL_CHINESE)
        val builtin = ThemeTestSupport.decodeBuiltinTheme("trime.yaml")
        val standard = ThemeTestSupport.decodeBuiltinTheme("tongwenfeng.trime.yaml")

        "the theme picker shows the chosen script without modifying the loaded names" {
            simplified.theme("trime", builtin.name) shouldBe "预设"
            traditional.theme("trime", builtin.name) shouldBe "預設"
            simplified.theme("tongwenfeng.trime", standard.name) shouldBe "标准"
            traditional.theme("tongwenfeng.trime", standard.name) shouldBe "標準"
            builtin.name shouldBe "預設"
            standard.name shouldBe "标准"
        }

        "both palettes localize the original labels and keep bilingual suffixes" {
            val preset = builtin.presetColorSchemes.getValue("default")["name"]
            val yushe = standard.presetColorSchemes.getValue("yushe")["name"]
            simplified.color("trime", "default", preset) shouldBe "预设／default"
            simplified.color("tongwenfeng.trime", "yushe", yushe) shouldBe "预设／default"
            traditional.color("trime", "default", preset) shouldBe "預設／default"
            traditional.color("tongwenfeng.trime", "default", standard.presetColorSchemes.getValue("default")["name"]) shouldBe "標準配色！"
            traditional.color("tongwenfeng.trime", "feng03", standard.presetColorSchemes.getValue("feng03")["name"]) shouldBe "一葉清荷"
            simplified.color("trime", "flypy", builtin.presetColorSchemes.getValue("flypy")["name"]) shouldBe "小鹤飞扬／flypy"
        }

        "custom themes, renamed presets, and non-Chinese display languages preserve the author labels" {
            simplified.theme("custom.trime", "預設") shouldBe "預設"
            simplified.theme("trime", "我的預設") shouldBe "我的預設"
            simplified.color("custom.trime", "default", "預設／default") shouldBe "預設／default"
            simplified.color("trime", "default", "預設／custom") shouldBe "預設／custom"
            simplified.color("trime", "my_color", null) shouldBe "my_color"
            ThemeDisplayNames(Locale.ENGLISH).theme("trime", builtin.name) shouldBe builtin.name
        }

        "an explicit Chinese script takes priority over the region" {
            ThemeDisplayNames(Locale.forLanguageTag("zh-Hans-HK")).theme("trime", builtin.name) shouldBe "预设"
            ThemeDisplayNames(Locale.forLanguageTag("zh-Hant-CN")).theme("tongwenfeng.trime", standard.name) shouldBe "標準"
            ThemeDisplayNames(Locale.forLanguageTag("zh-HK")).theme("tongwenfeng.trime", standard.name) shouldBe "標準"
        }
    })
