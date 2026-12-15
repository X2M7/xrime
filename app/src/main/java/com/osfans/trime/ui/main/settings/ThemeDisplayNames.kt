/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.ui.main.settings

import android.content.Context
import androidx.core.os.ConfigurationCompat
import com.osfans.trime.ui.common.usesTraditionalChinese
import java.util.Locale

/** Only translate exact built-in labels. Theme and color IDs also identify user overrides. */
internal class ThemeDisplayNames(private val locale: Locale?) {
    constructor(context: Context) : this(ConfigurationCompat.getLocales(context.resources.configuration)[0])

    private val traditional = locale?.language == "zh" && locale.usesTraditionalChinese()

    fun theme(id: String, name: String): String = when {
        locale?.language != "zh" -> name
        id == "trime" && name == "預設" && !traditional -> "预设"
        id == "tongwenfeng.trime" && name == "标准" && traditional -> "標準"
        else -> name
    }

    fun color(themeId: String, id: String, name: String?): String {
        if (name.isNullOrBlank()) return id
        if (!traditional || (themeId != "trime" && themeId != "tongwenfeng.trime")) return name
        // The Standard theme has its own default and exposes the shared preset as "yushe".
        val label = when {
            themeId == "tongwenfeng.trime" && id == "default" -> "标准／Standard" to "標準／Standard"
            themeId == "tongwenfeng.trime" && id == "yushe" -> traditionalColors["default"]
            else -> traditionalColors[id]
        } ?: return name
        return if (name == label.first) label.second else name
    }

    private companion object {
        val traditionalColors = mapOf(
            "default" to ("预设／Default" to "預設／Default"),
            "starcraft" to ("星际争霸／StarCraft" to "星際爭霸／StarCraft"),
            "solarized_rock" to ("晒经石／Solarized Rock" to "曬經石／Solarized Rock"),
            "doraemon" to ("哆啦A梦／Doraemon" to "哆啦A夢／Doraemon"),
            "gholabok" to ("胡萝卜／Carrot" to "胡蘿蔔／Carrot"),
            "kuma_shuzboz" to ("熊出没／Boonie Bears" to "熊出沒／Boonie Bears"),
            "macau" to ("澳门／Macau" to "澳門／Macau"),
            "nba" to ("美职篮／NBA" to "美職籃／NBA"),
            "ps4" to ("电玩蓝／PS4" to "電玩藍／PS4"),
            "skype" to ("天际蓝／Skype" to "天際藍／Skype"),
            "xbox_silver" to ("银色主机／Xbox Silver" to "銀色主機／Xbox Silver"),
            "youtube" to ("影音红／YouTube" to "影音紅／YouTube"),
            "smurfs" to ("蓝精灵／Smurfs" to "藍精靈／Smurfs"),
            "wii" to ("体感白／Wii" to "體感白／Wii"),
            "cool_breeze" to ("清风／Cool Breeze" to "清風／Cool Breeze"),
            "google_plus" to ("谷歌红／Google+" to "谷歌紅／Google+"),
            "modern_warfare" to ("现代战争／Modern Warfare" to "現代戰爭／Modern Warfare"),
            "brisk" to ("轻盈／Brisk" to "輕盈／Brisk"),
            "starcraft_ii" to ("星际争霸Ⅱ／StarCraft II" to "星際爭霸Ⅱ／StarCraft II"),
            "flypy" to ("小鹤飞扬／Flypy" to "小鶴飛揚／Flypy"),
            "yygc" to ("一叶孤城／Lone City" to "一葉孤城／Lone City"),
            "feng02" to ("独立日／Independence Day" to "獨立日／Independence Day"),
            "feng03" to ("一叶清荷／Lotus Leaf" to "一葉清荷／Lotus Leaf"),
            "feng04" to ("往事回忆／Memories" to "往事回憶／Memories"),
            "feng05" to ("黄黑／Yellow and Black" to "黃黑／Yellow and Black"),
            "feng06" to ("花香流转／Floral Breeze" to "花香流轉／Floral Breeze"),
            "feng07" to ("巴黎遗梦／Paris Dream" to "巴黎遺夢／Paris Dream"),
        )
    }
}
