/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.ui.common

import com.osfans.trime.data.prefs.ChineseVariant
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import java.util.Locale

class SettingsLocaleTest :
    StringSpec({
        "only explicitly confirmed scripts override the system locale" {
            settingsLocale("") shouldBe null
            settingsLocale("custom") shouldBe null
            settingsLocale(ChineseVariant.SIMPLIFIED.name) shouldBe Locale.SIMPLIFIED_CHINESE
            settingsLocale(ChineseVariant.TRADITIONAL.name) shouldBe Locale.TRADITIONAL_CHINESE
        }

        "explicit Chinese scripts take precedence over a region" {
            for (tag in listOf("zh-TW", "zh-HK", "zh-MO", "zh-Hant-CN")) {
                Locale.forLanguageTag(tag).usesTraditionalChinese() shouldBe true
            }
            for (tag in listOf("zh-CN", "zh-Hans-TW", "en-HK")) {
                Locale.forLanguageTag(tag).usesTraditionalChinese() shouldBe false
            }
        }
    })
