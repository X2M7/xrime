/*
 * SPDX-FileCopyrightText: 2015 - 2026 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ui.setup

import android.app.AlertDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.doOnAttach
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import com.osfans.trime.R
import com.osfans.trime.core.data.DataStorageMode
import com.osfans.trime.data.prefs.AppPrefs
import com.osfans.trime.data.prefs.ChineseVariant
import com.osfans.trime.data.prefs.InputLayout
import com.osfans.trime.databinding.FragmentSetupBinding
import com.osfans.trime.ui.main.settings.KeyboardFontPicker
import com.osfans.trime.util.serializable

class SetupFragment : Fragment() {
    private var binding: FragmentSetupBinding? = null

    private val page: SetupPage by lazy { requireArguments().serializable("page")!! }
    val setupPage get() = page

    private val prefs = AppPrefs.defaultInstance().profile
    private var rendering = false
    private var fontDialog: AlertDialog? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val content = FragmentSetupBinding.inflate(inflater, container, false).apply {
            stepProgress.max = SetupPage.entries.size
            stepProgress.progress = page.ordinal + 1
            stepCounter.text = getString(R.string.setup_page_number, page.ordinal + 1, SetupPage.entries.size)
            stepText.text = page.getStepText(requireContext())
            hintText.text = page.getHintText(requireContext())
            storageModeOptions.isVisible = page == SetupPage.Mode
            inputOptions.isVisible = page == SetupPage.Input
            trialOptions.isVisible = page == SetupPage.Try
            dictionaryButton.isVisible = page == SetupPage.Input
            advancedButton.isVisible = page == SetupPage.Input || page == SetupPage.Try
            storageModeOptions.setOnCheckedChangeListener { _, checkedId ->
                if (rendering) return@setOnCheckedChangeListener
                val newMode = when (checkedId) {
                    R.id.sync_from_external_option -> DataStorageMode.EXTERNAL_SYNC
                    R.id.app_specific_storage_option -> DataStorageMode.APP_STORAGE
                    else -> return@setOnCheckedChangeListener
                }
                val activity = requireActivity() as SetupActivity
                if (newMode == DataStorageMode.EXTERNAL_SYNC && prefs.dataStorageMode.getValue() != newMode) {
                    activity.pickDataPath()
                } else {
                    activity.changeStorageMode(newMode)
                }
            }
            syncFromExternalDesc.setOnClickListener { syncFromExternalOption.isChecked = true }
            appSpecificStorageDesc.setOnClickListener { appSpecificStorageOption.isChecked = true }
            fun updateInputChoice() {
                if (rendering || inputLayoutOptions.checkedRadioButtonId == View.NO_ID) return
                val activity = requireActivity() as SetupActivity
                activity.chooseInput(
                    layout = if (inputLayoutOptions.checkedRadioButtonId == R.id.nine_key_option) {
                        InputLayout.T9
                    } else {
                        InputLayout.FULL_PINYIN
                    },
                    variant = if (charsetOptions.checkedRadioButtonId == R.id.traditional_option) {
                        ChineseVariant.TRADITIONAL
                    } else {
                        ChineseVariant.SIMPLIFIED
                    },
                )
            }
            inputLayoutOptions.setOnCheckedChangeListener { _, _ -> updateInputChoice() }
            charsetOptions.setOnCheckedChangeListener { _, _ -> updateInputChoice() }
            keyboardFontButton.setOnClickListener {
                if (fontDialog?.isShowing == true) return@setOnClickListener
                fontDialog = KeyboardFontPicker.show(requireActivity()) { sync() }
            }
            dictionaryButton.setOnClickListener { (requireActivity() as SetupActivity).openDictionaryImport() }
            trialInput.onChineseCommitted = { (requireActivity() as SetupActivity).recordChineseCommit() }
            trialLaterButton.setOnClickListener { (requireActivity() as SetupActivity).deferTrial() }
            advancedButton.setOnClickListener { (requireActivity() as SetupActivity).openAdvancedSettings() }
            actionButton.text = page.getButtonText(requireContext())
            actionButton.setOnClickListener { page.getButtonAction(requireActivity()) }
        }
        binding = content
        return content.root
    }

    fun sync() {
        val content = binding ?: return
        val activity = requireActivity() as SetupActivity
        val done = activity.isPageDone(page)
        val available = !activity.changingInput && !activity.changingStorageMode
        val selected = activity.isPageDone(SetupPage.Select)
        with(content) {
            when (page) {
                SetupPage.Mode -> syncStorage(activity)
                SetupPage.Input -> syncInput(activity, available)
                SetupPage.Try -> {
                    trialInput.isEnabled = activity.isPageDone(SetupPage.Input) && selected
                    trialLaterButton.isEnabled = activity.isPageDone(SetupPage.Input)
                    trialLaterButton.isVisible = !done
                    trialStatus.text = when {
                        SetupProgress.trialCompleted -> getString(R.string.setup__trial_done)
                        SetupProgress.deferred -> getString(R.string.setup__trial_deferred)
                        else -> ""
                    }
                    trialStatus.isVisible = trialStatus.text.isNotEmpty()
                }
                SetupPage.Enable, SetupPage.Select -> Unit
            }
            advancedButton.isEnabled = available
            actionButton.isVisible = (page == SetupPage.Input || page == SetupPage.Try || !done) && page.showActionButton()
            actionButton.isEnabled = available &&
                when (page) {
                    SetupPage.Input -> selected
                    SetupPage.Try -> activity.isPageDone(SetupPage.Input) && selected
                    else -> true
                }
            doneRow.isVisible = done && page != SetupPage.Input && page != SetupPage.Try
        }
    }

    private fun FragmentSetupBinding.syncStorage(activity: SetupActivity) {
        rendering = true
        storageModeOptions.check(
            when (prefs.dataStorageMode.getValue()) {
                DataStorageMode.EXTERNAL_SYNC -> R.id.sync_from_external_option
                DataStorageMode.APP_STORAGE -> R.id.app_specific_storage_option
            },
        )
        rendering = false
        syncFromExternalOption.isEnabled = !activity.changingStorageMode
        appSpecificStorageOption.isEnabled = !activity.changingStorageMode
        syncFromExternalDesc.isEnabled = !activity.changingStorageMode
        appSpecificStorageDesc.isEnabled = !activity.changingStorageMode
    }

    private fun FragmentSetupBinding.syncInput(activity: SetupActivity, available: Boolean) {
        // An imported custom schema need not correspond to either built-in layout.
        // Never select a replacement on the user's behalf.
        val choice = if (activity.keepCurrentInput) activity.inputState?.selection else activity.inputChoice
        rendering = true
        inputLayoutOptions.check(
            when (choice?.layout) {
                InputLayout.T9 -> R.id.nine_key_option
                InputLayout.FULL_PINYIN -> R.id.full_pinyin_option
                null -> View.NO_ID
            },
        )
        charsetOptions.check(
            when (choice?.variant) {
                ChineseVariant.TRADITIONAL -> R.id.traditional_option
                ChineseVariant.SIMPLIFIED -> R.id.simplified_option
                null -> View.NO_ID
            },
        )
        rendering = false
        fullPinyinOption.isEnabled = activity.canEditInput
        nineKeyOption.isEnabled = activity.canEditInput
        simplifiedOption.isEnabled = activity.canEditInput && choice != null
        traditionalOption.isEnabled = activity.canEditInput && choice != null
        keyboardFontButton.isEnabled = activity.canEditInput
        keyboardFontButton.text = getString(
            R.string.setup_font_label,
            getString(R.string.settings_keyboard_font),
            KeyboardFontPicker.label(requireContext()),
        )
        dictionaryButton.isEnabled = available && activity.inputState != null
        inputStatus.text = activity.inputStatus.orEmpty()
        inputStatus.isVisible = inputStatus.text.isNotEmpty()
        actionButton.text = getString(if (choice == null) R.string.setup_use_existing else R.string.setup__apply_input)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        sync()
        val activity = requireActivity() as SetupActivity
        if (page == SetupPage.Input && activity.currentSetupPage == page) activity.loadInputState()
    }

    override fun onViewStateRestored(savedInstanceState: Bundle?) {
        super.onViewStateRestored(savedInstanceState)
        if (page == SetupPage.Try) {
            (requireActivity() as SetupActivity).restoreTrialFocusIfReady()
            // Fragment state is restored before ViewPager2 necessarily attaches this page.
            view?.doOnAttach { (activity as? SetupActivity)?.restoreTrialFocusIfReady() }
        }
    }

    fun trialInput() = binding?.trialInput

    override fun onDestroyView() {
        fontDialog?.dismiss()
        fontDialog = null
        binding?.trialInput?.onChineseCommitted = null
        binding = null
        super.onDestroyView()
    }
}
