/*
 * SPDX-FileCopyrightText: 2015 - 2026 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ui.setup

import android.app.AlertDialog
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.ViewGroup
import android.widget.Button
import androidx.activity.enableEdgeToEdge
import androidx.annotation.Keep
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.os.bundleOf
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.doOnPreDraw
import androidx.core.view.isGone
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.viewpager2.adapter.FragmentStateAdapter
import androidx.viewpager2.widget.ViewPager2
import com.osfans.trime.R
import com.osfans.trime.core.RimeMaintenanceMutex
import com.osfans.trime.core.data.ConfigurationImportException
import com.osfans.trime.core.data.DataStorageMode
import com.osfans.trime.core.data.UserDataManager
import com.osfans.trime.daemon.RimeDaemon
import com.osfans.trime.daemon.RimeSession
import com.osfans.trime.data.prefs.AppPrefs
import com.osfans.trime.data.prefs.ChineseVariant
import com.osfans.trime.data.prefs.InputLayout
import com.osfans.trime.data.prefs.InputSetupException
import com.osfans.trime.data.prefs.InputSetupFailure
import com.osfans.trime.data.prefs.InputSetupSelection
import com.osfans.trime.data.prefs.InputSetupState
import com.osfans.trime.data.prefs.PreferenceDelegate
import com.osfans.trime.databinding.ActivitySetupBinding
import com.osfans.trime.ui.common.dialog.PublicAlertDialogs
import com.osfans.trime.ui.common.settingsLocale
import com.osfans.trime.ui.common.withSettingsLocale
import com.osfans.trime.ui.main.settings.userdict.pickAndImportDictionary
import com.osfans.trime.util.InputMethodUtils
import com.osfans.trime.util.createNotificationChannel
import com.osfans.trime.util.importErrorDialog
import com.osfans.trime.util.postNotification
import com.osfans.trime.util.toast
import io.github.whiredplanck.storageaccess.StorageAccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import splitties.systemservices.notificationManager
import timber.log.Timber
import java.util.Locale
import java.util.UUID

class SetupActivity : FragmentActivity() {
    private var attachedLocale: Locale? = null
    private var recreatingForScript = false

    @Keep
    private val scriptChanged = PreferenceDelegate.OnChangeListener<String> { _, _ ->
        runOnUiThread { refreshSettingsLocale() }
    }

    override fun attachBaseContext(newBase: Context) {
        attachedLocale = settingsLocale()
        super.attachBaseContext(newBase.withSettingsLocale(attachedLocale))
    }

    private fun refreshSettingsLocale() {
        // Wait for the wizard to save its checkpoint and advance the pager before recreating.
        if (changingInput || changingStorageMode || isFinishing || isDestroyed || recreatingForScript) return
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) || settingsLocale() == attachedLocale) return
        recreatingForScript = true
        ActivityCompat.recreate(this)
    }

    private lateinit var viewPager: ViewPager2

    private lateinit var skipButton: Button
    private lateinit var prevButton: Button
    private lateinit var nextButton: Button
    private var skipConfirmationDialog: AlertDialog? = null

    private val storageAccess = StorageAccess(this)
    private var completedPages = emptySet<SetupPage>()
    private var refreshJob: Job? = null
    private var refreshPending = false
    private var storageRevision = 0
    private var selectInitialPage = false
    private var observingInputMethods = false
    private val inputMethodObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            if (!observingInputMethods || isFinishing || isDestroyed) return
            storageRevision++
            refreshCurrentFragment()
        }
    }
    var changingStorageMode = false
        private set

    private val inputSessionName = "setup-input-${UUID.randomUUID()}"
    private var inputSession: RimeSession? = null
    private var inputJob: Job? = null
    private var inputLoaded = false
    private var draftEdited = false
    private var restoreTrialFocus = false
    private var trialFocusFrame: SetupTrialEditText? = null
    internal val isTrialFocusRestorationPending get() = restoreTrialFocus
    var keepCurrentInput = true
        private set
    var inputChoice = InputSetupSelection(InputLayout.FULL_PINYIN, ChineseVariant.SIMPLIFIED)
        private set
    var inputState: InputSetupState? = null
        private set
    var inputStatus: String? = null
        private set
    private enum class InputTask { READING, APPLYING, IMPORTING }
    private var inputTask: InputTask? = null
    val changingInput get() = inputTask != null
    val canEditInput get() = !changingStorageMode && (!changingInput || inputTask == InputTask.READING)
    private val keyboardReady get() = SetupPage.entries.all { it == SetupPage.Try || isPageDone(it) }
    val currentSetupPage get() = SetupPage.entries[viewPager.currentItem]

    fun isPageDone(page: SetupPage) = page in completedPages

    private fun rimeSession() = inputSession ?: RimeDaemon.createSession(inputSessionName).also {
        inputSession = it
    }

    private fun InputSetupState.displayName(): String = when (selection?.layout) {
        InputLayout.FULL_PINYIN -> getString(R.string.quick_settings_full_pinyin)
        InputLayout.T9 -> getString(R.string.quick_settings_t9)
        null -> schemaName.ifEmpty { schemaId }
    }

    fun loadInputState() {
        if (inputLoaded || changingInput || changingStorageMode || !isPageDone(SetupPage.Select)) return
        inputTask = InputTask.READING
        inputJob = lifecycleScope.launch {
            inputStatus = getString(R.string.setup__input_loading)
            renderStatus()
            try {
                val state = withTimeout(60_000) {
                    rimeSession().runOnReady { inspectInputSetup() }
                }
                inputState = state
                if (!draftEdited && keepCurrentInput) state.selection?.let { inputChoice = it }
                inputStatus = if (draftEdited) {
                    getString(R.string.setup_pending_choice)
                } else {
                    getString(R.string.setup__input_current, state.displayName())
                }
                inputLoaded = true
            } catch (e: TimeoutCancellationException) {
                inputStatus = getString(R.string.setup__input_failed)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "Unable to read the input setup")
                inputStatus = getString(R.string.setup__input_failed)
            } finally {
                inputJob = null
                inputTask = null
                renderStatus()
            }
        }
    }

    fun chooseInput(layout: InputLayout, variant: ChineseVariant) {
        val choice = InputSetupSelection(layout, variant)
        if (!canEditInput || (!keepCurrentInput && inputChoice == choice)) return
        keepCurrentInput = false
        inputChoice = choice
        draftEdited = true
        if (!changingInput) inputStatus = getString(R.string.setup_pending_choice)
        SetupProgress.confirmInput(false)
        storageRevision++
        completedPages = completedPages - SetupPage.Input - SetupPage.Try
        renderStatus()
    }

    fun applyInputChoice() {
        if (changingInput || changingStorageMode || !isPageDone(SetupPage.Select)) return
        inputTask = InputTask.APPLYING
        inputJob = lifecycleScope.launch {
            inputStatus = getString(R.string.setup__input_loading)
            renderStatus()
            try {
                val state = withTimeout(60_000) {
                    rimeSession().runOnReady {
                        if (keepCurrentInput) {
                            inspectInputSetup().also {
                                check(it.schemaId.isNotEmpty() && it.schemaId != ".default")
                            }
                        } else {
                            configureInput(inputChoice)
                        }
                    }
                }
                inputState = state
                inputLoaded = true
                draftEdited = false
                keepCurrentInput = true
                state.selection?.let { inputChoice = it }
                SetupProgress.confirmInput(true)
                completedPages = completedPages + SetupPage.Input
                AppPrefs.defaultInstance().profile.freshInputSetupPending.setValue(false)
                inputStatus = getString(R.string.setup__input_applied, state.displayName())
                if (keyboardReady && currentSetupPage == SetupPage.Input && !isFinishing) {
                    viewPager.currentItem = SetupPage.Try.ordinal
                }
            } catch (e: TimeoutCancellationException) {
                inputStatus = getString(R.string.setup__input_failed)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "Unable to apply the input setup")
                inputStatus = getString(
                    when {
                        (e as? InputSetupException)?.previousRestored == false -> R.string.setup__input_restore_failed
                        (e as? InputSetupException)?.reason == InputSetupFailure.PENDING_INPUT -> R.string.setup__input_pending
                        else -> R.string.setup__input_failed
                    },
                )
            } finally {
                inputJob = null
                inputTask = null
                storageRevision++
                refreshCurrentFragment()
                refreshSettingsLocale()
            }
        }
    }

    fun openTrial() {
        if (!isPageDone(SetupPage.Input) || !isPageDone(SetupPage.Select)) return
        val input = supportFragmentManager.fragments.filterIsInstance<SetupFragment>()
            .firstOrNull { it.setupPage == SetupPage.Try }?.trialInput() ?: return
        input.requestFocus()
        WindowCompat.getInsetsController(window, input).show(WindowInsetsCompat.Type.ime())
    }

    /** Fragment pages attach after Window restores its hierarchy, so restore their focus here. */
    internal fun restoreTrialFocusIfReady() {
        if (!restoreTrialFocus || !::viewPager.isInitialized || currentSetupPage != SetupPage.Try ||
            !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) || !hasWindowFocus() || isFinishing || isDestroyed
        ) {
            return
        }
        val input = supportFragmentManager.fragments.filterIsInstance<SetupFragment>()
            .firstOrNull { it.setupPage == SetupPage.Try }?.trialInput() ?: return
        if (!input.isAttachedToWindow || !input.isShown || !input.isEnabled) return
        if (!input.isLaidOut || input.isLayoutRequested) {
            if (trialFocusFrame === input) return
            trialFocusFrame = input
            input.doOnPreDraw {
                if (trialFocusFrame === input) trialFocusFrame = null
                restoreTrialFocusIfReady()
            }
            return
        }
        // Requesting view focus does not explicitly show the IME or change trial checkpoints.
        if (input.requestFocus()) restoreTrialFocus = false
    }

    fun recordChineseCommit() {
        if (currentSetupPage != SetupPage.Try || !isPageDone(SetupPage.Input) ||
            !InputMethodUtils.checkIsTrimeSelected()
        ) {
            return
        }
        SetupProgress.completeTrial()
        storageRevision++
        refreshCurrentFragment()
    }

    fun openDictionaryImport() {
        if (changingInput || changingStorageMode || inputState == null) return
        inputTask = InputTask.IMPORTING
        inputJob = lifecycleScope.launch {
            renderStatus()
            try {
                val count = storageAccess.pickAndImportDictionary(this@SetupActivity, rimeSession()) ?: return@launch
                toast(resources.getQuantityString(R.plurals.import_n_entries, count, count))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                importErrorDialog(e)
            } finally {
                inputTask = null
                inputJob = null
                renderStatus()
            }
        }
    }

    fun pickDataPath() {
        if (changingStorageMode || changingInput) return
        changingStorageMode = true
        storageRevision++
        renderStatus()
        lifecycleScope.launch {
            try {
                val picked = storageAccess.pickDirectory() ?: return@launch
                runCatching {
                    val stats = UserDataManager.importConfigurationWithSession(rimeSession(), picked.uri.toString())
                    storageRevision++
                    inputLoaded = false
                    inputState = null
                    keepCurrentInput = true
                    draftEdited = false
                    SetupProgress.confirmInput(false)
                    refreshCurrentFragment()
                    toast(getString(R.string.configuration_import_validated, stats.validatedConfigs, stats.copied + stats.deleted))
                }.onFailure {
                    if (it is CancellationException) throw it
                    Timber.w(it, "Unable to import selected data folder")
                    storageRevision++
                    refreshCurrentFragment()
                    val failure = it as? ConfigurationImportException
                    when {
                        failure == null -> toast(R.string.setup__data_path_import_failed)

                        failure.previousConfigurationRestored -> toast(R.string.configuration_import_rejected)

                        failure.recoveryDirectory != null -> toast(
                            getString(R.string.configuration_import_recovery_needed, failure.recoveryDirectory),
                        )

                        else -> toast(R.string.configuration_import_recovery_failed)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "Unable to pick data folder")
                toast(R.string.setup__data_path_import_failed)
            } finally {
                changingStorageMode = false
                storageRevision++
                refreshCurrentFragment()
            }
        }
    }

    fun refreshCurrentFragment() {
        refreshPending = true
        if (refreshJob?.isActive == true) return
        refreshJob = lifecycleScope.launch {
            while (refreshPending) {
                refreshPending = false
                val revision = storageRevision
                val pages = withContext(Dispatchers.IO) {
                    SetupPage.entries.filter {
                        runCatching { it.isDone() }
                            .onFailure { error -> Timber.w(error, "Unable to read setup status") }
                            .getOrDefault(false)
                    }.toSet()
                }
                if (revision != storageRevision) {
                    refreshPending = true
                    continue
                }
                completedPages = pages
                if (selectInitialPage) {
                    selectInitialPage = false
                    SetupPage.entries.firstOrNull { it !in pages }?.let {
                        viewPager.setCurrentItem(it.ordinal, false)
                    }
                }
                // A restored pager can select Input before the asynchronous IME checks finish.
                if (currentSetupPage == SetupPage.Input) loadInputState()
                renderStatus()
            }
        }
    }

    private fun renderStatus() {
        supportFragmentManager.fragments.forEach { (it as? SetupFragment)?.sync() }
        updateButtons()
        // The async checkpoint read can enable this editor after the initial focus callbacks.
        restoreTrialFocusIfReady()
    }

    fun changeStorageMode(mode: DataStorageMode) {
        val prefs = AppPrefs.defaultInstance().profile
        if (changingStorageMode || changingInput || prefs.dataStorageMode.getValue() == mode) return
        changingStorageMode = true
        storageRevision++
        completedPages = completedPages - SetupPage.Mode
        renderStatus()
        lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    RimeMaintenanceMutex.withLock {
                        prefs.dataStorageMode.setValue(mode)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "Unable to change storage mode")
                toast(R.string.setup__data_path_import_failed)
            } finally {
                storageRevision++
                changingStorageMode = false
                refreshCurrentFragment()
            }
        }
    }

    private fun completeSetup(deferred: Boolean = false) {
        if (deferred) SetupProgress.defer()
        // Return to the caller, or the launcher when setup was the only activity.
        finish()
    }

    companion object {
        private var shown = false
        private const val CHANNEL_ID = "setup"
        private const val NOTIFY_ID = 87463

        suspend fun shouldShowUp(): Boolean {
            if (shown) return false
            val incomplete = withContext(Dispatchers.IO) {
                runCatching { SetupPage.hasUndonePage() }
                    .onFailure { Timber.w(it, "Unable to read initial setup status") }
                    .getOrDefault(true)
            }
            return !shown && incomplete
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val binding = ActivitySetupBinding.inflate(layoutInflater)
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, windowInsets ->
            val sysBars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            binding.root.setPadding(
                sysBars.left,
                sysBars.top,
                sysBars.right,
                sysBars.bottom,
            )
            windowInsets
        }
        setContentView(binding.root)
        skipButton = binding.skipButton.apply {
            text = getString(R.string.setup__skip)
            setOnClickListener {
                if (!PublicAlertDialogs.canShow(this@SetupActivity) || skipConfirmationDialog?.isShowing == true) return@setOnClickListener
                skipConfirmationDialog = PublicAlertDialogs
                    .builder(this@SetupActivity)
                    .setMessage(R.string.setup__skip_hint)
                    .setPositiveButton(R.string.setup__skip_hint_yes) { _, _ ->
                        completeSetup(deferred = true)
                    }.setNegativeButton(R.string.setup__skip_hint_no, null)
                    .show().also { dialog ->
                        dialog.setOnDismissListener {
                            if (skipConfirmationDialog === dialog) skipConfirmationDialog = null
                        }
                    }
            }
        }
        prevButton =
            binding.prevButton.apply {
                setOnClickListener { viewPager.currentItem -= 1 }
            }
        nextButton =
            binding.nextButton.apply {
                setOnClickListener {
                    if (!isEnabled) return@setOnClickListener
                    when {
                        currentSetupPage == SetupPage.Input && !isPageDone(SetupPage.Input) -> applyInputChoice()
                        currentSetupPage == SetupPage.Try -> completeSetup()
                        else -> viewPager.currentItem += 1
                    }
                }
            }
        viewPager = binding.viewpager
        viewPager.adapter = Adapter()
        viewPager.registerOnPageChangeCallback(
            object : ViewPager2.OnPageChangeCallback() {
                override fun onPageSelected(position: Int) {
                    updateButtons()
                    if (SetupPage.entries[position] == SetupPage.Input) loadInputState()
                    if (SetupPage.entries[position] == SetupPage.Try) {
                        restoreTrialFocusIfReady()
                    } else if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                        restoreTrialFocus = false
                    }
                }
            },
        )
        selectInitialPage = savedInstanceState == null
        keepCurrentInput = savedInstanceState?.getBoolean("keep_current_input")
            ?: !AppPrefs.defaultInstance().profile.freshInputSetupPending.getValue()
        draftEdited = savedInstanceState?.getBoolean("input_draft_edited") ?: false
        restoreTrialFocus = savedInstanceState?.getBoolean("restore_trial_focus") ?: false
        inputChoice = InputSetupSelection(
            savedInstanceState?.getString("input_layout")?.let { InputLayout.valueOf(it) } ?: InputLayout.FULL_PINYIN,
            savedInstanceState?.getString("input_variant")?.let { ChineseVariant.valueOf(it) } ?: ChineseVariant.SIMPLIFIED,
        )
        SetupProgress.begin()
        updateButtons()
        refreshCurrentFragment()
        shown = true
        createNotificationChannel(
            CHANNEL_ID,
            getString(R.string.setup_channel),
        )
    }

    fun updateButtons() {
        val page = currentSetupPage
        val available = !changingStorageMode && !changingInput
        val modeDone = isPageDone(SetupPage.Mode)

        // System steps and activation are required. The trial is always optional.
        viewPager.isUserInputEnabled = false
        prevButton.isGone = page == SetupPage.Mode
        prevButton.isEnabled = canEditInput
        skipButton.isGone = !modeDone || keyboardReady
        skipButton.isEnabled = canEditInput
        nextButton.text = getString(
            when {
                page == SetupPage.Try -> R.string.done
                page != SetupPage.Input || isPageDone(page) -> R.string.setup__next
                keepCurrentInput && inputState?.selection == null -> R.string.setup_use_existing
                else -> R.string.setup__apply_input
            },
        )
        nextButton.isEnabled = available && modeDone &&
            when (page) {
                SetupPage.Input -> isPageDone(SetupPage.Enable) && isPageDone(SetupPage.Select)
                SetupPage.Try -> keyboardReady
                else -> isPageDone(page)
            }
    }

    override fun onStart() {
        super.onStart()
        // The system picker can restore focus before it saves the selected IME.
        // Keep observing while the dialog covers this Activity; resumed pages also refresh.
        contentResolver.registerContentObserver(
            Settings.Secure.getUriFor(Settings.Secure.DEFAULT_INPUT_METHOD),
            false,
            inputMethodObserver,
        )
        contentResolver.registerContentObserver(
            Settings.Secure.getUriFor(Settings.Secure.ENABLED_INPUT_METHODS),
            false,
            inputMethodObserver,
        )
        observingInputMethods = true
        AppPrefs.defaultInstance().general.pinyinVariant.registerOnChangeListener(scriptChanged)
    }

    override fun onStop() {
        AppPrefs.defaultInstance().general.pinyinVariant.unregisterOnChangeListener(scriptChanged)
        observingInputMethods = false
        contentResolver.unregisterContentObserver(inputMethodObserver)
        super.onStop()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) return
        refreshCurrentFragment()
        restoreTrialFocusIfReady()
    }

    override fun onPause() {
        if (!isFinishing && !keyboardReady) {
            NotificationCompat
                .Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_trime_status)
                .setContentTitle(getText(R.string.trime_app_name))
                .setContentText(getText(R.string.setup__notify_hint))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(
                    PendingIntent.getActivity(
                        this,
                        0,
                        Intent(this, javaClass),
                        PendingIntent.FLAG_IMMUTABLE,
                    ),
                ).setAutoCancel(true)
                .build()
                .let { postNotification(NOTIFY_ID, it) }
        }
        super.onPause()
    }

    override fun onResume() {
        notificationManager.cancel(NOTIFY_ID)
        super.onResume()
        refreshSettingsLocale()
        refreshCurrentFragment()
    }

    override fun onPostResume() {
        super.onPostResume()
        restoreTrialFocusIfReady()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("keep_current_input", keepCurrentInput)
        outState.putBoolean("input_draft_edited", draftEdited)
        outState.putString("input_layout", inputChoice.layout.name)
        outState.putString("input_variant", inputChoice.variant.name)
        saveWithTrialFocusOwner {
            outState.putBoolean("restore_trial_focus", restoreTrialFocus)
            super.onSaveInstanceState(outState)
        }
    }

    /** Keep the Window snapshot on a stable focus owner without exposing another editor. */
    internal fun <T> saveWithTrialFocusOwner(save: () -> T): T {
        val input = if (currentSetupPage == SetupPage.Try) {
            supportFragmentManager.fragments.filterIsInstance<SetupFragment>()
                .firstOrNull { it.setupPage == SetupPage.Try }?.trialInput()?.takeIf { it.hasFocus() }
        } else {
            null
        }
        restoreTrialFocus = restoreTrialFocus || input != null
        // Window's immediate focused-ID restoration cannot reach an asynchronously attached page.
        // Preserve that intent ourselves. Restore this same view in the same main-thread call so
        // an ordinary save does not expose another editor or an IME visibility change to a frame.
        val focusable = viewPager.isFocusable
        val focusableInTouchMode = viewPager.isFocusableInTouchMode
        val descendantFocusability = viewPager.descendantFocusability
        try {
            if (input != null) {
                // clearFocus alone can immediately refocus the only touch-focusable child.
                // The stable pager exists before its Fragment pages are attached on restore.
                viewPager.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                viewPager.isFocusableInTouchMode = true
                viewPager.requestFocus()
            }
            return save()
        } finally {
            viewPager.descendantFocusability = descendantFocusability
            viewPager.isFocusableInTouchMode = focusableInTouchMode
            viewPager.isFocusable = focusable
            if (input != null && hasWindowFocus() && !isFinishing && !isDestroyed &&
                currentSetupPage == SetupPage.Try && input.isAttachedToWindow && input.isShown && input.isEnabled
            ) {
                if (input.requestFocus()) restoreTrialFocus = false
            }
        }
    }

    override fun onDestroy() {
        val dialog = skipConfirmationDialog
        skipConfirmationDialog = null
        dialog?.dismiss()
        trialFocusFrame = null
        inputJob?.cancel()
        if (inputSession != null) RimeDaemon.destroySession(inputSessionName)
        super.onDestroy()
    }

    private inner class Adapter : FragmentStateAdapter(this) {
        override fun getItemCount(): Int = SetupPage.entries.size

        override fun createFragment(position: Int): Fragment = SetupFragment().apply {
            arguments = bundleOf("page" to SetupPage.entries[position])
        }
    }
}
