/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.ui.main.settings

import android.app.AlertDialog
import android.content.Context
import android.graphics.Typeface
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.TextView
import com.osfans.trime.R
import com.osfans.trime.data.theme.ThemeManager
import com.osfans.trime.data.theme.ThemePrefs.KeyboardFont
import com.osfans.trime.data.theme.typeface
import com.osfans.trime.ui.common.dialog.PublicAlertDialogs

internal object KeyboardFontPicker {
    fun label(context: Context): String = context.getString(ThemeManager.keyboardFont.stringRes)

    fun show(context: Context, onChanged: () -> Unit = {}): AlertDialog {
        val builder = PublicAlertDialogs.builder(context)
        val options = KeyboardFont.entries
        val labels = options.map { context.getString(it.stringRes) }
        val adapter = object : ArrayAdapter<String>(builder.context, android.R.layout.simple_list_item_single_choice, labels) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View =
                (super.getView(position, convertView, parent) as TextView).apply {
                    typeface = options[position].typeface ?: Typeface.DEFAULT
                }
        }
        return builder
            .setTitle(R.string.settings_keyboard_font)
            .setSingleChoiceItems(adapter, ThemeManager.keyboardFont.ordinal) { dialog, index ->
                ThemeManager.selectKeyboardFont(options[index])
                dialog.dismiss()
                onChanged()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }
}
