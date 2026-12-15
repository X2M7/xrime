/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.ui.main

import com.osfans.trime.ui.common.usesTraditionalChinese
import java.util.Locale

/** The packaged notice and repository policy have the same source text. */
internal fun localizedPrivacyNotice(markdown: String, locale: Locale?): String {
    fun section(heading: String) = markdown.substringAfter(heading, "").substringBefore("\n# ").trim()
    val simplified = section("# xrime 隐私说明")
    val traditional = section("# xrime 隱私說明")
    val english = section("# xrime privacy notice")
    check(simplified.isNotEmpty() && traditional.isNotEmpty() && english.isNotEmpty()) {
        "The bundled privacy notice is incomplete"
    }
    val notice = when {
        locale.usesTraditionalChinese() -> traditional
        locale?.language == "zh" -> simplified
        else -> english
    }
    return notice.replace("\n- ", "\n• ")
}
