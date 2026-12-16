/*
 * SPDX-FileCopyrightText: 2015 - 2025 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ui.main

import android.content.SharedPreferences
import android.os.Bundle
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.fragment.app.activityViewModels
import androidx.navigation.fragment.findNavController
import androidx.preference.PreferenceGroup
import androidx.preference.SwitchPreference
import com.osfans.trime.R
import com.osfans.trime.latex.LatexPlugin
import com.osfans.trime.ui.common.PaddingPreferenceFragment
import com.osfans.trime.ui.main.settings.LatexPluginDialog
import com.osfans.trime.ui.main.settings.NotificationSetting
import com.osfans.trime.update.AppUpdates
import com.osfans.trime.util.Const
import com.osfans.trime.util.addCategory
import com.osfans.trime.util.addPreference
import com.osfans.trime.util.navigateWithAnim
import com.osfans.trime.util.setup

class MainFragment : PaddingPreferenceFragment() {
    private val viewModel: MainViewModel by activityViewModels()

    private val notifications = NotificationSetting(this)
    private lateinit var latexToggle: SwitchPreference
    private val pluginChanged = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        context?.let { latexToggle.isChecked = LatexPlugin.available(it) }
    }

    override fun onStart() {
        super.onStart()
        viewModel.enableTopOptionsMenu()
        LatexPlugin.preferences(requireContext()).registerOnSharedPreferenceChangeListener(pluginChanged)
    }

    override fun onResume() {
        super.onResume()
        latexToggle.isChecked = LatexPlugin.available(requireContext())
        notifications.refresh()
    }

    override fun onStop() {
        LatexPlugin.preferences(requireContext()).unregisterOnSharedPreferenceChangeListener(pluginChanged)
        viewModel.disableTopOptionsMenu()
        super.onStop()
    }

    private fun latexPreference() = SwitchPreference(requireContext()).apply {
        latexToggle = this
        isPersistent = false
        setup(
            getString(R.string.latex_plugin_title),
            getString(R.string.latex_plugin_summary),
            R.drawable.ic_latex_formula_24,
        )
        isChecked = LatexPlugin.available(context)
        setOnPreferenceChangeListener { _, value ->
            val enable = value as Boolean
            if (enable && !LatexPlugin.installed(context)) {
                LatexPluginDialog.open(this@MainFragment)
                false
            } else {
                LatexPlugin.setEnabled(context, enable)
                true
            }
        }
    }

    private fun PreferenceGroup.addDestinationPreference(
        @StringRes title: Int,
        @DrawableRes icon: Int,
        route: NavigationRoute,
        @StringRes summary: Int? = null,
    ) {
        addPreference(title, summary, icon = icon) {
            findNavController().navigateWithAnim(route)
        }
    }

    override fun onCreatePreferences(
        savedInstanceState: Bundle?,
        rootKey: String?,
    ) {
        preferenceScreen = preferenceManager.createPreferenceScreen(requireContext()).apply {
            addCategory(R.string.quick_settings_input) {
                addDestinationPreference(
                    R.string.schemata,
                    R.drawable.ic_baseline_text_fields_24,
                    NavigationRoute.SchemaList,
                    R.string.settings_input_summary,
                )
                addDestinationPreference(
                    R.string.quick_settings,
                    R.drawable.ic_baseline_keyboard_24,
                    NavigationRoute.QuickSettings,
                    R.string.settings_quick_summary,
                )
            }
            addCategory(R.string.quick_settings_appearance) {
                addDestinationPreference(
                    R.string.candidates_window,
                    R.drawable.ic_baseline_list_alt_24,
                    NavigationRoute.CandidatesWindow,
                    R.string.settings_candidates_summary,
                )
                addDestinationPreference(
                    R.string.theme,
                    R.drawable.ic_baseline_tune_24,
                    NavigationRoute.Theme,
                )
            }
            addCategory(R.string.settings_dictionaries_data) {
                addDestinationPreference(
                    R.string.user_dictionary,
                    R.drawable.ic_baseline_book_24,
                    NavigationRoute.UserDict,
                    R.string.settings_dictionary_summary,
                )
                addPreference(latexPreference())
                addDestinationPreference(
                    R.string.profile,
                    R.drawable.ic_baseline_snippet_folder_24,
                    NavigationRoute.Profile,
                    R.string.settings_profile_summary,
                )
            }
            addCategory(R.string.settings_privacy_system) {
                addDestinationPreference(
                    R.string.general,
                    R.drawable.ic_baseline_settings_24,
                    NavigationRoute.General,
                    R.string.settings_general_summary,
                )
                addDestinationPreference(
                    R.string.clipboard,
                    R.drawable.ic_clipboard_24,
                    NavigationRoute.Clipboard,
                )
                addPreference(notifications.create())
                addDestinationPreference(
                    R.string.advanced,
                    R.drawable.ic_baseline_more_horiz_24,
                    NavigationRoute.Advanced,
                )
                addPreference(
                    R.string.settings_check_updates,
                    getString(R.string.settings_update_summary, Const.VERSION_NAME),
                    icon = R.drawable.ic_app_update_24,
                ) {
                    AppUpdates.check(this@MainFragment)
                }
            }
        }
    }
}
