/*
 * SPDX-FileCopyrightText: 2015 - 2025 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ui.main

import android.os.Bundle
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.fragment.app.activityViewModels
import androidx.navigation.fragment.findNavController
import androidx.preference.PreferenceGroup
import com.osfans.trime.R
import com.osfans.trime.ui.common.PaddingPreferenceFragment
import com.osfans.trime.ui.main.settings.LatexPluginDialog
import com.osfans.trime.util.addCategory
import com.osfans.trime.util.addPreference
import com.osfans.trime.util.navigateWithAnim

class MainFragment : PaddingPreferenceFragment() {
    private val viewModel: MainViewModel by activityViewModels()

    override fun onStart() {
        super.onStart()
        viewModel.enableTopOptionsMenu()
    }

    override fun onStop() {
        viewModel.disableTopOptionsMenu()
        super.onStop()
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
                addPreference(
                    R.string.latex_plugin_title,
                    R.string.latex_plugin_summary,
                    icon = R.drawable.ic_latex_formula_24,
                ) {
                    LatexPluginDialog.open(this@MainFragment)
                }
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
                addDestinationPreference(
                    R.string.advanced,
                    R.drawable.ic_baseline_more_horiz_24,
                    NavigationRoute.Advanced,
                )
            }
        }
    }
}
