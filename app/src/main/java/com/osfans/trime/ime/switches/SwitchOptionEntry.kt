/*
 * SPDX-FileCopyrightText: 2015 - 2025 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ime.switches

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.osfans.trime.R
import com.osfans.trime.core.RimeSchema
import com.osfans.trime.daemon.RimeSession

sealed class SwitchOptionEntry(
    val label: String,
    @param:DrawableRes
    val icon: Int,
) {
    class Static(label: String, icon: Int, val type: Type) : SwitchOptionEntry(label, icon) {
        /** Declaration order is the order in the options grid. */
        enum class Type(
            @param:StringRes val titleRes: Int,
            @param:DrawableRes val iconRes: Int,
        ) {
            ThemeList(R.string.theme, R.drawable.ic_baseline_tune_24),
            SchemaList(R.string.schemata, R.drawable.ic_round_view_list_24),
            ColorList(R.string.keyboard_colors, R.drawable.ic_baseline_color_lens_24),
            Keyboard(R.string.quick_settings, R.drawable.ic_baseline_keyboard_24),
            Privacy(R.string.enable_privacy_mode, R.drawable.ic_baseline_lock_24),
        }
    }

    class Custom(
        val switch: RimeSchema.Switch,
        label: String,
        icon: Int,
    ) : SwitchOptionEntry(label, icon)

    companion object {
        fun fromSwitch(rime: RimeSession, it: RimeSchema.Switch, scriptLabels: Pair<String, String>? = null): Custom? {
            val labels = it.states
            if (labels.size <= 1) return null
            return if (it.name.isNotEmpty()) {
                if (labels.size != 2) return null
                // Keep both directions readable in the same script. Respect custom schema labels.
                val (disabledText, enabledText) = if (
                    scriptLabels != null && (it.name == "simplification" || it.name == "zh_simp") &&
                    labels[0] == "漢字" && labels[1] == "汉字"
                ) {
                    scriptLabels
                } else {
                    labels[0] to labels[1]
                }
                val value = rime.run { getRuntimeOptionCached(it.name) }
                val label = if (value) "$enabledText → $disabledText" else "$disabledText → $enabledText"
                Custom(it, label, 0)
            } else {
                val options = it.options
                if (options.size != labels.size) return null
                val index = options.indexOfFirst { rime.run { getRuntimeOptionCached(it) } }
                val label = labels[if (index >= 0) index else 0]
                Custom(it, label, 0)
            }
        }
    }
}
