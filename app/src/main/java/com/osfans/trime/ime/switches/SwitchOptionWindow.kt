/*
 * SPDX-FileCopyrightText: 2015 - 2025 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ime.switches

import android.app.Dialog
import android.view.View
import android.widget.PopupMenu
import androidx.annotation.Keep
import androidx.lifecycle.lifecycleScope
import com.osfans.trime.R
import com.osfans.trime.core.RimeApi
import com.osfans.trime.core.RimeConfig
import com.osfans.trime.core.RimeMessage
import com.osfans.trime.core.RimeSchema
import com.osfans.trime.core.SchemaItem
import com.osfans.trime.daemon.RimeSession
import com.osfans.trime.daemon.launchOnReady
import com.osfans.trime.data.prefs.AppPrefs
import com.osfans.trime.data.prefs.InputSetupController
import com.osfans.trime.data.prefs.PreferenceDelegate
import com.osfans.trime.data.theme.Theme
import com.osfans.trime.data.theme.ThemeScope
import com.osfans.trime.ime.bar.ui.ToolButton
import com.osfans.trime.ime.broadcast.InputBroadcastReceiver
import com.osfans.trime.ime.core.TrimeInputMethodService
import com.osfans.trime.ime.dialog.EnabledSchemaPickerDialog
import com.osfans.trime.ime.keyboard.CommonKeyboardActionListener
import com.osfans.trime.ime.keyboard.KeyboardWindow
import com.osfans.trime.ime.window.BoardWindow
import com.osfans.trime.ui.common.withSettingsLocale
import com.osfans.trime.util.AppUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.kodein.di.DI
import org.kodein.di.instance
import splitties.dimensions.dp
import splitties.views.dsl.constraintlayout.constraintLayout
import splitties.views.dsl.constraintlayout.endOfParent
import splitties.views.dsl.constraintlayout.lParams
import splitties.views.dsl.core.add
import splitties.views.dsl.recyclerview.recyclerView
import splitties.views.recyclerview.gridLayoutManager

class SwitchOptionWindow(di: DI) :
    BoardWindow.BarBoardWindow(di),
    InputBroadcastReceiver {
    private val service: TrimeInputMethodService by instance()
    private val rime: RimeSession by instance()
    private val keyboardWindow: KeyboardWindow by instance()
    private val keyboardActions: CommonKeyboardActionListener by instance()
    private val scope: ThemeScope by instance()
    private val theme: Theme get() = scope.theme

    private val manualPrivacyMode = AppPrefs.defaultInstance().general.manualPrivacyMode
    private val variant = AppPrefs.defaultInstance().general.pinyinVariant

    @Keep
    private val scriptChanged = PreferenceDelegate.OnChangeListener<String> { _, _ ->
        // The native notification can precede the saved choice, including for hardware shortcuts.
        service.lifecycleScope.launch {
            if (viewCreated && view.isAttachedToWindow) updateSchemaOptionEntries()
        }
    }

    private fun submitEntries(switches: List<RimeSchema.Switch>) {
        val localized = context.withSettingsLocale()
        val entries = SwitchOptionEntry.Static.Type.entries.map { type ->
            val title = if (type == SwitchOptionEntry.Static.Type.Privacy && manualPrivacyMode.getValue()) {
                R.string.disable_privacy_mode
            } else {
                type.titleRes
            }
            SwitchOptionEntry.Static(localized.getString(title), type.iconRes, type)
        }
        val scripts = localized.getString(R.string.setup__traditional) to localized.getString(R.string.setup__simplified)
        adapter.submitList(entries + switches.mapNotNull { SwitchOptionEntry.fromSwitch(rime, it, scripts) })
    }

    var popupMenu: PopupMenu? = null

    private val saveOptions by lazy {
        RimeConfig.openConfig("default").use {
            it.getList("switcher/save_options", RimeConfig::getString).toSet()
        }
    }

    private suspend fun RimeApi.applyOption(option: String, value: Boolean) {
        setRuntimeOption(option, value)
        persistOption(option, value)
        if (option == "simplification" || option == "zh_simp") {
            InputSetupController.rememberVariant(inspectInputSetup())
        }
    }

    private suspend fun persistOption(option: String, value: Boolean) {
        withContext(Dispatchers.IO) {
            if (option in saveOptions) {
                RimeConfig.openUserConfig("user").use {
                    it.setBool("var/option/$option", value)
                }
            }
        }
    }

    private fun showDialog(builder: suspend (RimeApi) -> Dialog) {
        val editorToken = service.editorToken
        service.postRimeJob {
            val dialog = builder(this)
            if (service.isCurrentEditor(editorToken)) service.showDialog(dialog)
        }
    }

    private val adapter: SwitchOptionAdapter by lazy {
        object : SwitchOptionAdapter() {
            override val scope: ThemeScope = this@SwitchOptionWindow.scope

            override fun onItemClick(
                view: View,
                entry: SwitchOptionEntry,
            ) {
                when (entry) {
                    is SwitchOptionEntry.Static -> when (entry.type) {
                        SwitchOptionEntry.Static.Type.SchemaList -> showDialog { r ->
                            EnabledSchemaPickerDialog.build(r, service.lifecycleScope, context.withSettingsLocale()) {
                                setNegativeButton(R.string.enable_schemata) { _, _ ->
                                    AppUtils.launchMainToSchemaList(context)
                                }
                            }
                        }

                        SwitchOptionEntry.Static.Type.ColorList -> keyboardActions.showColorPicker()

                        SwitchOptionEntry.Static.Type.Keyboard -> AppUtils.launchMainToKeyboard(context)

                        SwitchOptionEntry.Static.Type.Privacy -> {
                            manualPrivacyMode.setValue(!manualPrivacyMode.getValue())
                            updateSchemaOptionEntries()
                        }

                        SwitchOptionEntry.Static.Type.ThemeList -> keyboardActions.showThemePicker()
                    }

                    is SwitchOptionEntry.Custom -> {
                        val editorToken = service.editorToken
                        val options = entry.switch.options
                        if (options.isEmpty() && entry.switch.name == "ascii_mode") {
                            keyboardWindow.switchLanguage { value -> persistOption("ascii_mode", value) }
                        } else if (options.isEmpty()) {
                            service.postRimeJob {
                                val oldValue = getRuntimeOption(entry.switch.name)
                                applyOption(entry.switch.name, !oldValue)
                            }
                        } else {
                            val popup = PopupMenu(context.withSettingsLocale(), view)
                            val menu = popup.menu
                            entry.switch.states.forEachIndexed { i, state ->
                                menu.add(0, 0, 0, state).apply {
                                    setOnMenuItemClickListener {
                                        service.postRimeJob {
                                            if (service.isCurrentEditor(editorToken)) {
                                                options.forEachIndexed { j, option ->
                                                    applyOption(option, i == j)
                                                }
                                            }
                                        }
                                        true
                                    }
                                }
                            }
                            popupMenu?.dismiss()
                            popupMenu = popup
                            popup.show()
                        }
                    }
                }
            }
        }
    }

    val view by lazy {
        context.recyclerView {
            layoutManager = gridLayoutManager(4)
            adapter = this@SwitchOptionWindow.adapter
        }
    }

    private fun updateSchemaOptionEntries() {
        submitEntries(rime.run { schemaCached }.switches)
    }

    override fun onRimeSchemaUpdated(schema: SchemaItem) {
        updateSchemaOptionEntries()
    }

    override fun onRimeOptionUpdated(value: RimeMessage.OptionMessage.Data) {
        updateSchemaOptionEntries()
    }

    private var viewCreated = false

    override fun onCreateView(): View {
        viewCreated = true
        return view
    }

    override fun refreshColors() {
        if (!viewCreated) return
        (view.adapter as? SwitchOptionAdapter)?.refreshColors()
        settingsButton.refreshColors()
    }

    private val settingsButton by lazy {
        ToolButton(context, R.drawable.ic_baseline_settings_24, scope).apply {
            setOnClickListener { AppUtils.launchMainActivity(context) }
        }
    }

    private val barExternalView by lazy {
        context.constraintLayout {
            val size = dp(theme.style.run { candidateViewHeight + commentHeight })
            add(
                settingsButton,
                lParams(size, size) {
                    endOfParent()
                },
            )
        }
    }

    override fun onCreateBarView() = barExternalView

    override fun onAttached() {
        variant.registerOnChangeListener(scriptChanged)
        rime.launchOnReady { api ->
            val data = api.currentSchema().switches
            service.lifecycleScope.launch {
                submitEntries(data)
            }
        }
    }

    override fun onDetached() {
        variant.unregisterOnChangeListener(scriptChanged)
        popupMenu?.dismiss()
        popupMenu = null
    }
}
