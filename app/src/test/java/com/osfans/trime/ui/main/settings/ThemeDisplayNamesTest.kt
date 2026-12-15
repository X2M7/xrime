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

        "both palettes use one bilingual format and have unambiguous names in each script" {
            for ((themeId, theme) in listOf("trime" to builtin, "tongwenfeng.trime" to standard)) {
                val labels = theme.presetColorSchemes.mapValues { (id, scheme) ->
                    val source = scheme.getValue("name")
                    val hans = simplified.color(themeId, id, source)
                    val hant = traditional.color(themeId, id, source)
                    hans shouldBe source
                    for (name in listOf(hans, hant)) {
                        name.count { it == '／' } shouldBe 1
                        val (chinese, english) = name.split('／')
                        chinese.first().let { it in '一'..'龥' } shouldBe true
                        chinese.trim() shouldBe chinese
                        english.first().isUpperCase() shouldBe true
                        english.trim() shouldBe english
                        english.contains("  ") shouldBe false
                    }
                    hant.substringAfter('／') shouldBe hans.substringAfter('／')
                    hans to hant
                }
                labels.values.map { it.first }.distinct().size shouldBe labels.size
                labels.values.map { it.second }.distinct().size shouldBe labels.size
            }
        }

        "the same colors have matching labels, including the shared default with a different ID" {
            for (names in listOf(simplified, traditional)) {
                for ((id, scheme) in builtin.presetColorSchemes) {
                    if (id == "graphite") continue
                    val otherId = if (id == "default") "yushe" else id
                    names.color("trime", id, scheme["name"]) shouldBe
                        names.color("tongwenfeng.trime", otherId, standard.presetColorSchemes.getValue(otherId)["name"])
                }
            }
            val defaults = standard.presetColorSchemes.getValue("default")["name"]
            simplified.color("tongwenfeng.trime", "default", defaults) shouldBe "标准／Standard"
            traditional.color("tongwenfeng.trime", "default", defaults) shouldBe "標準／Standard"
            traditional.color("tongwenfeng.trime", "yushe", standard.presetColorSchemes.getValue("yushe")["name"]) shouldBe "預設／Default"
            traditional.color("tongwenfeng.trime", "feng03", standard.presetColorSchemes.getValue("feng03")["name"]) shouldBe "一葉清荷／Lotus Leaf"
            simplified.color("trime", "starcraft", builtin.presetColorSchemes.getValue("starcraft")["name"]) shouldBe "星际争霸／StarCraft"
            traditional.color("trime", "flypy", builtin.presetColorSchemes.getValue("flypy")["name"]) shouldBe "小鶴飛揚／Flypy"
        }

        "custom themes, renamed presets, and non-Chinese display languages preserve the author labels" {
            simplified.theme("custom.trime", "預設") shouldBe "預設"
            simplified.theme("trime", "我的預設") shouldBe "我的預設"
            traditional.color("custom.trime", "default", "预设／Default") shouldBe "预设／Default"
            traditional.color("trime", "default", "预设／custom") shouldBe "预设／custom"
            traditional.color("trime", "my_color", "预设／Default") shouldBe "预设／Default"
            ThemeDisplayNames(Locale.ENGLISH).color("trime", "default", "预设／Default") shouldBe "预设／Default"
            simplified.color("trime", "my_color", null) shouldBe "my_color"
            ThemeDisplayNames(Locale.ENGLISH).theme("trime", builtin.name) shouldBe builtin.name
        }

        "an explicit Chinese script takes priority over the region" {
            ThemeDisplayNames(Locale.forLanguageTag("zh-Hans-HK")).theme("trime", builtin.name) shouldBe "预设"
            ThemeDisplayNames(Locale.forLanguageTag("zh-Hant-CN")).theme("tongwenfeng.trime", standard.name) shouldBe "標準"
            ThemeDisplayNames(Locale.forLanguageTag("zh-HK")).theme("tongwenfeng.trime", standard.name) shouldBe "標準"
        }
    })
