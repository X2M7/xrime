/*
 * SPDX-FileCopyrightText: 2015 - 2024 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.data.prefs

import android.os.Build
import android.os.Bundle
import androidx.annotation.CallSuper
import androidx.annotation.Keep
import androidx.lifecycle.lifecycleScope
import androidx.preference.Preference
import androidx.preference.PreferenceScreen
import com.osfans.trime.ui.common.PaddingPreferenceFragment
import com.osfans.trime.util.addCategory
import kotlinx.coroutines.launch

abstract class PreferenceDelegateFragment(
    private val preferenceProvider: PreferenceDelegateProvider,
) : PaddingPreferenceFragment() {
    private val visibility = mutableMapOf<String, Boolean>()

    // it would be better to declare the dependency relationship, rather than reevaluating on each value changed
    @Keep
    private val onValueChangeListener = PreferenceDelegateProvider.OnChangeListener {
        evaluateVisibility()
    }

    init {
        preferenceProvider.registerOnChangeListener(onValueChangeListener)
    }

    open fun onPreferenceUiCreated(screen: PreferenceScreen) {}

    protected open fun createPreferenceUi(screen: PreferenceScreen) {
        preferenceProvider.createUi(screen)
    }

    protected fun PreferenceScreen.addSettingsSections(categoryFor: (String) -> Int) {
        preferenceProvider.preferenceDelegatesUi.groupBy { categoryFor(it.key) }.forEach { (title, group) ->
            addCategory(title) {
                group.forEach { item ->
                    addPreference(item.createUi(context).apply { isEnabled = item.isEnabled() })
                }
            }
        }
    }

    @CallSuper
    override fun onCreatePreferences(
        savedInstanceState: Bundle?,
        rootKey: String?,
    ) {
        evaluateVisibility()
        preferenceScreen =
            preferenceManager.createPreferenceScreen(preferenceManager.context).also { screen ->
                createPreferenceUi(screen)
                onPreferenceUiCreated(screen)
            }
    }

    fun evaluateVisibility() {
        val changed = mutableMapOf<String, Boolean>()
        preferenceProvider.preferenceDelegatesUi.forEach { ui ->
            val old = visibility[ui.key]
            val new = ui.isEnabled()
            if (old != null && old != new) {
                changed[ui.key] = new
            }
            visibility[ui.key] = new
        }
        if (changed.isNotEmpty()) {
            lifecycleScope.launch {
                changed.forEach { (key, enable) ->
                    findPreference<Preference>(key)?.isEnabled = enable
                }
            }
        }
    }

    override fun onStop() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            AppPrefs.defaultInstance().syncToDeviceEncryptedStorage()
        }
        super.onStop()
    }

    override fun onDestroy() {
        preferenceProvider.unregisterOnChangeListener(onValueChangeListener)
        super.onDestroy()
    }
}
