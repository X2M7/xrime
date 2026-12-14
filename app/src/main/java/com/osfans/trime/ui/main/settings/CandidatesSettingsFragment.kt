/*
 * SPDX-FileCopyrightText: 2015 - 2024 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ui.main.settings

import androidx.preference.PreferenceScreen
import com.osfans.trime.R
import com.osfans.trime.data.prefs.AppPrefs
import com.osfans.trime.data.prefs.AppPrefs.Candidates
import com.osfans.trime.data.prefs.PreferenceDelegateFragment

class CandidatesSettingsFragment : PreferenceDelegateFragment(AppPrefs.defaultInstance().candidates) {
    override fun createPreferenceUi(screen: PreferenceScreen) {
        screen.addSettingsSections { key ->
            when (key) {
                Candidates.MODE, Candidates.LAYOUT, Candidates.POSITION -> R.string.settings_candidate_popup
                else -> R.string.settings_candidate_bar
            }
        }
    }
}
