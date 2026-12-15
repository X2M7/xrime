// SPDX-FileCopyrightText: 2024 Rime community
//
// SPDX-License-Identifier: GPL-3.0-or-later

package com.osfans.trime.ui.main.settings

import android.app.AlertDialog
import android.content.Context
import androidx.lifecycle.LifecycleCoroutineScope
import com.osfans.trime.R
import com.osfans.trime.data.theme.ColorManager
import com.osfans.trime.data.theme.ThemeManager
import kotlinx.coroutines.launch

object ColorPickerDialog {
    suspend fun build(
        scope: LifecycleCoroutineScope,
        context: Context,
        ownerActive: () -> Boolean = { true },
        reportFailure: (Exception) -> Unit = {},
        afterConfirm: (suspend () -> Unit)? = null,
    ): AlertDialog {
        ThemeManager.init(context.resources.configuration)
        val names = ThemeDisplayNames(context)
        val themeId = ThemeManager.prefs.selectedTheme.getValue()
        val presetSchemes = ThemeManager.activeTheme.presetColorSchemes.entries.toList()
        val currentScheme = ColorManager.activeColorScheme
        val currentIndex = presetSchemes.indexOfFirst { it.value == currentScheme }
        return AlertDialog
            .Builder(context)
            .apply {
                setTitle(R.string.normal_mode_color)
                if (presetSchemes.isEmpty()) {
                    setMessage(R.string.no_color_to_select)
                } else {
                    setSingleChoiceItems(
                        presetSchemes.map { (id, scheme) -> names.color(themeId, id, scheme["name"]) }.toTypedArray(),
                        currentIndex,
                    ) { dialog, which ->
                        scope.launch {
                            try {
                                presentColorPicker(
                                    create = { afterConfirm?.invoke() },
                                    ownerActive = ownerActive,
                                    present = {
                                        if (which != currentIndex) ColorManager.setColorScheme(presetSchemes[which].key)
                                    },
                                    reportFailure = reportFailure,
                                )
                            } finally {
                                dialog.dismiss()
                            }
                        }
                    }
                }
                setNegativeButton(android.R.string.cancel, null)
            }.create()
    }
}
