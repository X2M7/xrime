/*
 * SPDX-FileCopyrightText: 2015 - 2026 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ui.main.settings.schema

import android.app.AlertDialog
import android.os.Bundle
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import androidx.preference.ListPreference
import androidx.preference.Preference
import com.osfans.trime.R
import com.osfans.trime.data.prefs.ChineseVariant
import com.osfans.trime.data.prefs.InputLayout
import com.osfans.trime.data.prefs.InputSetupController
import com.osfans.trime.data.prefs.InputSetupException
import com.osfans.trime.data.prefs.InputSetupFailure
import com.osfans.trime.data.prefs.InputSetupSelection
import com.osfans.trime.data.prefs.InputSetupState
import com.osfans.trime.ui.common.PaddingPreferenceFragment
import com.osfans.trime.ui.main.MainViewModel
import com.osfans.trime.ui.main.settings.KeyboardFontPicker
import com.osfans.trime.util.addCategory
import com.osfans.trime.ui.common.withSettingsLocale
import com.osfans.trime.util.toast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Change the active layout without rewriting an imported configuration's schema list. */
class SchemaListFragment : PaddingPreferenceFragment() {
    private lateinit var fontPreference: Preference
    private var fontDialog: AlertDialog? = null
    private val viewModel: MainViewModel by activityViewModels()
    private lateinit var layoutPreference: ListPreference
    private lateinit var variantPreference: ListPreference
    private var state: InputSetupState? = null
    private var changingInput = false
    private var inputReadFailed = false

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        preferenceScreen = preferenceManager.createPreferenceScreen(requireContext()).apply {
            addCategory(R.string.quick_settings_input) {
                layoutPreference = ListPreference(context).apply {
                    key = "quick_input_layout"
                    isPersistent = false
                    isIconSpaceReserved = false
                    setTitle(R.string.quick_settings_layout)
                    setDialogTitle(R.string.quick_settings_layout)
                    entries = arrayOf(getString(R.string.quick_settings_full_pinyin), getString(R.string.quick_settings_t9))
                    entryValues = arrayOf(InputLayout.FULL_PINYIN.name, InputLayout.T9.name)
                    setOnPreferenceChangeListener { _, value ->
                        if (!changingInput) {
                            changeInput(
                                InputSetupSelection(
                                    InputLayout.valueOf(value.toString()),
                                    state?.selection?.variant ?: ChineseVariant.SIMPLIFIED,
                                ),
                            )
                        }
                        false // Only a confirmed native selection updates the displayed value.
                    }
                }
                addPreference(layoutPreference)
            }
            addCategory(R.string.quick_settings_variant) {
                variantPreference = ListPreference(context).apply {
                    key = "quick_chinese_variant"
                    isPersistent = false
                    isIconSpaceReserved = false
                    setTitle(R.string.settings_output_script)
                    setDialogTitle(R.string.quick_settings_variant)
                    entries = arrayOf(getString(R.string.quick_settings_simplified), getString(R.string.quick_settings_traditional))
                    entryValues = ChineseVariant.entries.map { it.name }.toTypedArray()
                    setOnPreferenceChangeListener { _, value ->
                        val selected = state?.selection
                        if (!changingInput && selected != null) {
                            changeInput(selected.copy(variant = ChineseVariant.valueOf(value.toString())))
                        }
                        false
                    }
                }
                addPreference(variantPreference)
                fontPreference = Preference(context).apply {
                    isIconSpaceReserved = false
                    setTitle(R.string.settings_keyboard_font)
                    setOnPreferenceClickListener {
                        if (fontDialog?.isShowing != true) {
                            fontDialog = KeyboardFontPicker.show(context) { summary = KeyboardFontPicker.label(context) }
                        }
                        true
                    }
                }
                addPreference(fontPreference)
            }
        }
        updateInputUi()
    }

    override fun onResume() {
        super.onResume()
        fontPreference.summary = KeyboardFontPicker.label(requireContext())
        if (!changingInput) readInputState()
    }

    private fun readInputState() {
        changingInput = true
        inputReadFailed = false
        updateInputUi()
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                state = viewModel.rime.runOnReady { InputSetupController.inspect(this) }
            } catch (failure: CancellationException) {
                throw failure
            } catch (_: Exception) {
                state = null
                inputReadFailed = true
                context?.toast(R.string.quick_settings_read_failed)
            } finally {
                changingInput = false
                if (isAdded && view != null) updateInputUi()
            }
        }
    }

    private fun changeInput(selection: InputSetupSelection) {
        changingInput = true
        updateInputUi()
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                state = viewModel.rime.runOnReady { InputSetupController.apply(this, selection) }
                context?.withSettingsLocale()?.toast(R.string.quick_settings_applied)
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: InputSetupException) {
                if (!failure.previousRestored) {
                    state = null
                    inputReadFailed = true
                }
                val message = when {
                    !failure.previousRestored -> R.string.quick_settings_restore_failed
                    failure.reason == InputSetupFailure.UNAVAILABLE_SCHEMA -> R.string.quick_settings_schema_unavailable
                    failure.reason == InputSetupFailure.PENDING_INPUT -> R.string.quick_settings_pending_input
                    failure.reason == InputSetupFailure.UNSUPPORTED_CONFIGURATION -> R.string.quick_settings_unsupported
                    else -> R.string.quick_settings_apply_failed
                }
                context?.toast(message)
            } catch (_: Exception) {
                context?.toast(R.string.quick_settings_apply_failed)
            } finally {
                changingInput = false
                if (isAdded && view != null) updateInputUi()
            }
        }
    }

    private fun updateInputUi() {
        val selected = state?.selection
        layoutPreference.value = selected?.layout?.name
        variantPreference.value = selected?.variant?.name
        layoutPreference.summary = when {
            selected != null -> layoutPreference.entry
            state != null -> getString(R.string.quick_settings_keep_custom)
            inputReadFailed -> getString(R.string.quick_settings_read_failed)
            else -> getString(R.string.quick_settings_loading)
        }
        variantPreference.summary = variantPreference.entry
        layoutPreference.isEnabled = !changingInput && state != null
        variantPreference.isEnabled = !changingInput && selected != null
    }

    override fun onDestroyView() {
        fontDialog?.dismiss()
        fontDialog = null
        super.onDestroyView()
    }
}
