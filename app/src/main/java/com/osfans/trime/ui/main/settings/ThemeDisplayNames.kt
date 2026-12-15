/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.ui.main.settings

import android.content.Context
import androidx.core.os.ConfigurationCompat
import com.osfans.trime.ui.common.usesTraditionalChinese
import java.util.Locale

/** Built-in YAML metadata mixes scripts. Translate only the original labels, never config IDs. */
internal class ThemeDisplayNames(locale: Locale?) {
    constructor(context: Context) : this(ConfigurationCompat.getLocales(context.resources.configuration)[0])

    private val translations = when {
        locale?.language != "zh" -> emptyMap()
        locale.usesTraditionalChinese() -> traditional
        else -> simplified
    }

    fun theme(id: String, name: String): String = when (id) {
        "trime", "tongwenfeng.trime" -> localize(id, name)
        else -> name
    }

    fun color(themeId: String, id: String, name: String?): String {
        if (name.isNullOrBlank()) return id
        if (themeId != "trime" && themeId != "tongwenfeng.trime") return name
        if (id == "trime" || id == "tongwenfeng.trime") return name
        return localize(id, name)
    }

    private fun localize(id: String, name: String): String {
        val (source, translation) = translations[id] ?: return name
        return if (name == source) translation else name
    }

    private companion object {
        // Only names whose spelling changes need an entry. Exact matches leave user overrides alone.
        val simplified = mapOf(
            "trime" to ("預設" to "预设"),
            "default" to ("預設／default" to "预设／default"),
            "yushe" to ("預設／default" to "预设／default"),
            "starcraft" to ("星際我爭霸／StarCraft" to "星际争霸／StarCraft"),
            "solarized_rock" to ("曬經石／Solarized Rock" to "晒经石／Solarized Rock"),
            "doraemon" to ("銅鑼衛門／Doraemon" to "铜锣卫门／Doraemon"),
            "espagna" to ("埃斯巴尼亞／España" to "埃斯巴尼亚／España"),
            "gholabok" to ("胡蘿菔／Gholabok" to "胡萝菔／Gholabok"),
            "kuma_shuzboz" to ("熊出沒／Kuma Shuzboz" to "熊出没／Kuma Shuzboz"),
            "macau" to ("澳門／Macau" to "澳门／Macau"),
            "ps4" to ("遊驛四／PS4" to "游驿四／PS4"),
            "skype" to ("斯蓋普／Skype" to "斯盖普／Skype"),
            "xbox_silver" to ("銀色叉盒／Xbox Silver" to "银色叉盒／Xbox Silver"),
            "smurfs" to ("藍精靈／Smurfs" to "蓝精灵／Smurfs"),
            "cool_breeze" to ("清風／Cool Breeze" to "清风／Cool Breeze"),
            "modern_warfare" to ("現代戰爭／Modern Warfare" to "现代战争／Modern Warfare"),
            "brisk" to ("輕盈／Brisk" to "轻盈／Brisk"),
            "starcraft_ii" to ("星際爭霸Ⅱ／StarCraft Ⅱ" to "星际争霸Ⅱ／StarCraft Ⅱ"),
            "flypy" to ("小鶴飛揚／flypy" to "小鹤飞扬／flypy"),
            "yygc" to ("一葉孤城" to "一叶孤城"),
        )
        val traditional = mapOf(
            "tongwenfeng.trime" to ("标准" to "標準"),
            "default" to ("标准配色！" to "標準配色！"),
            "starcraft" to ("星際我爭霸／StarCraft" to "星際爭霸／StarCraft"),
            "feng02" to ("独立日" to "獨立日"),
            "feng03" to ("一叶清荷" to "一葉清荷"),
            "feng04" to ("往事回忆" to "往事回憶"),
            "feng05" to ("黄黑" to "黃黑"),
            "feng06" to ("花香流转" to "花香流轉"),
            "feng07" to ("巴黎遗梦" to "巴黎遺夢"),
        )
    }
}
