/*
 * SPDX-FileCopyrightText: 2015 - 2025 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ui.main.settings

import androidx.lifecycle.lifecycleScope
import androidx.preference.Preference
import androidx.preference.PreferenceScreen
import com.osfans.trime.R
import com.osfans.trime.data.prefs.AppPrefs
import com.osfans.trime.data.prefs.AppPrefs.Keyboard
import com.osfans.trime.data.prefs.PreferenceDelegateFragment
import kotlinx.coroutines.launch

open class KeyboardSettingsFragment : PreferenceDelegateFragment(AppPrefs.defaultInstance().keyboard) {
    override fun createPreferenceUi(screen: PreferenceScreen) {
        screen.addSettingsSections(::keyboardCategory)
    }

    override fun onPreferenceUiCreated(screen: PreferenceScreen) {
        screen.findPreference<Preference>(Keyboard.CUSTOM_SOUND_EFFECT)?.apply {
            setOnPreferenceClickListener {
                val scope = viewLifecycleOwner.lifecycleScope
                isEnabled = false
                scope.launch {
                    try {
                        SoundEffectPickerDialog.build(scope, requireContext()).show()
                    } finally {
                        isEnabled = true
                    }
                }
                true
            }
        }
    }
}

internal fun keyboardCategory(key: String): Int = when (key) {
    Keyboard.SOUND_ON_KEYPRESS,
    Keyboard.KEY_SOUND_VOLUME,
    Keyboard.USE_CUSTOM_SOUND_EFFECT,
    Keyboard.CUSTOM_SOUND_EFFECT,
    Keyboard.VIBRATE_ON_KEY_PRESS,
    Keyboard.VIBRATE_ON_KEY_RELEASE,
    Keyboard.VIBRATE_ON_KEY_REPEAT,
    Keyboard.VIBRATION_DURATION,
    Keyboard.VIBRATION_AMPLITUDE,
    Keyboard.SPEAK_ON_KEYPRESS,
    Keyboard.SPEAK_ON_COMMIT,
    -> R.string.quick_settings_feedback

    Keyboard.EXPAND_KEYPRESS_AREA,
    Keyboard.SWIPE_TRAVEL,
    Keyboard.SWIPE_VELOCITY,
    Keyboard.LONG_PRESS_TIMEOUT,
    Keyboard.REPEAT_INTERVAL,
    Keyboard.DOUBLE_TAP_TIMEOUT,
    Keyboard.SLIDE_STEP_SIZE,
    -> R.string.settings_gestures

    else -> when {
        key.startsWith("t9_") -> R.string.settings_t9
        key.startsWith("hook_") -> R.string.settings_shortcuts
        else -> R.string.settings_layout
    }
}
