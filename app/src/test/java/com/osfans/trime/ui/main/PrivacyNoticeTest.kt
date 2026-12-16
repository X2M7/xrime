/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.ui.main

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import java.io.File
import java.util.Locale

class PrivacyNoticeTest :
    StringSpec({
        val bundled = File("src/main/res/raw/privacy_notice.md")
        val text = bundled.readText(Charsets.UTF_8)

        "the bundled notice is identical to the repository policy" {
            bundled.readBytes().toList() shouldBe File("../PRIVACY.md").readBytes().toList()
        }

        "the dialog displays one complete section with bullets and no Markdown headings" {
            val simplified = localizedPrivacyNotice(text, Locale.SIMPLIFIED_CHINESE)
            val traditional = localizedPrivacyNotice(text, Locale.TRADITIONAL_CHINESE)
            val english = localizedPrivacyNotice(text, Locale.ENGLISH)
            simplified shouldContain "文字转语音"
            simplified shouldContain "私有复制"
            simplified shouldContain "不写入系统剪贴板"
            traditional shouldContain "文字轉語音"
            traditional shouldContain "私有複製"
            traditional shouldContain "不會寫入系統剪貼簿"
            english shouldContain "text-to-speech"
            english shouldContain "Private copy"
            english shouldContain "without writing to the system clipboard"
            for (notice in listOf(simplified, traditional, english)) {
                notice shouldNotContain "# xrime"
                notice shouldNotContain "SPDX"
                notice shouldContain "tex.xumin.net"
                notice shouldContain "xrime-latex"
                notice shouldNotContain "\n- "
                notice.lines().count { it.startsWith("• ") } shouldBe 7
            }
        }

        "explicit Chinese script takes precedence over region and non-Chinese locales use English" {
            val simplified = localizedPrivacyNotice(text, Locale.SIMPLIFIED_CHINESE)
            val traditional = localizedPrivacyNotice(text, Locale.TRADITIONAL_CHINESE)
            val english = localizedPrivacyNotice(text, Locale.ENGLISH)
            for (tag in listOf("zh", "zh-CN", "zh-SG", "zh-Hans", "zh-Hans-TW")) {
                localizedPrivacyNotice(text, Locale.forLanguageTag(tag)) shouldBe simplified
            }
            for (tag in listOf("zh-TW", "zh-HK", "zh-MO", "zh-Hant", "zh-Hant-CN")) {
                localizedPrivacyNotice(text, Locale.forLanguageTag(tag)) shouldBe traditional
            }
            localizedPrivacyNotice(text, Locale.FRENCH) shouldBe english
            localizedPrivacyNotice(text, Locale.forLanguageTag("en-HK")) shouldBe english
            localizedPrivacyNotice(text, null) shouldBe english
        }

        "missing translations are caught even when the selected section exists" {
            shouldThrow<IllegalStateException> {
                localizedPrivacyNotice(text.replace("# xrime 隱私說明", ""), Locale.ENGLISH)
            }
        }
    })
