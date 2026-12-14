/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.ui.main.settings

import android.os.Bundle
import android.view.View
import androidx.annotation.Keep
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.preference.Preference
import androidx.preference.PreferenceGroup
import com.osfans.trime.R
import com.osfans.trime.data.prefs.AppPrefs
import com.osfans.trime.data.prefs.PreferenceDelegateProvider
import com.osfans.trime.ui.common.PaddingPreferenceFragment
import com.osfans.trime.ui.main.NavigationRoute
import com.osfans.trime.util.addCategory
import com.osfans.trime.util.addPreference
import com.osfans.trime.util.navigateWithAnim
import kotlinx.coroutines.launch

class QuickSettingsFragment : PaddingPreferenceFragment() {
    private val prefs = AppPrefs.defaultInstance()

    @Keep
    private val keyboardPreferencesChanged = PreferenceDelegateProvider.OnChangeListener {
        viewLifecycleOwner.lifecycleScope.launch { refreshKeyboardDependencies() }
    }

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        preferenceScreen = preferenceManager.createPreferenceScreen(requireContext()).apply {
            addCategory(R.string.quick_settings_input) {
                addPreference(R.string.schemata, R.string.settings_input_summary) {
                    findNavController().navigateWithAnim(NavigationRoute.SchemaList)
                }
            }
            addCategory(R.string.quick_settings_appearance) {
                addExisting(prefs.candidates, AppPrefs.Candidates.TEXT_SIZE)
                addExisting(prefs.candidates, "candidate_show_comments")
                addExisting(prefs.candidates, "candidate_horizontal_scroll")
                addExisting(prefs.keyboard, AppPrefs.Keyboard.KEYBOARD_HEIGHT)
                addExisting(prefs.keyboard, AppPrefs.Keyboard.T9_ONE_HAND)
            }
            addCategory(R.string.quick_settings_feedback) {
                addExisting(prefs.keyboard, AppPrefs.Keyboard.VIBRATE_ON_KEY_PRESS)
                addExisting(prefs.keyboard, AppPrefs.Keyboard.VIBRATION_DURATION)
                addExisting(prefs.keyboard, AppPrefs.Keyboard.VIBRATION_AMPLITUDE)
                addExisting(prefs.keyboard, AppPrefs.Keyboard.SOUND_ON_KEYPRESS)
            }
            addCategory(R.string.quick_settings_fuzzy) {
                addPreference(
                    Preference(context).apply {
                        setTitle(R.string.quick_settings_fuzzy_hint)
                        isSelectable = false
                        isIconSpaceReserved = false
                        isSingleLineTitle = false
                    },
                )
                prefs.keyboard.t9AssistOptions.take(6).forEach { addExisting(prefs.keyboard, it.key) }
            }
            addCategory(R.string.quick_settings_dictionary) {
                addExisting(prefs.candidates, AppPrefs.Candidates.NEXT_WORD_PREDICTION)
                addPreference(R.string.user_dictionary, R.string.settings_dictionary_summary) {
                    findNavController().navigateWithAnim(NavigationRoute.UserDict)
                }
                addPreference(R.string.profile, R.string.settings_profile_summary) {
                    findNavController().navigateWithAnim(NavigationRoute.Profile)
                }
            }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        prefs.keyboard.registerOnChangeListener(keyboardPreferencesChanged)
        refreshKeyboardDependencies()
    }

    private fun PreferenceGroup.addExisting(provider: PreferenceDelegateProvider, key: String) {
        val ui = provider.preferenceDelegatesUi.first { it.key == key }
        addPreference(ui.createUi(context).apply { isEnabled = ui.isEnabled() })
    }

    private fun refreshKeyboardDependencies() {
        prefs.keyboard.preferenceDelegatesUi.forEach { ui ->
            findPreference<Preference>(ui.key)?.isEnabled = ui.isEnabled()
        }
    }

    override fun onDestroyView() {
        prefs.keyboard.unregisterOnChangeListener(keyboardPreferencesChanged)
        super.onDestroyView()
    }
}
