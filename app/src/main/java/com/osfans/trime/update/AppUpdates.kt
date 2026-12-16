/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.update

import android.app.AlertDialog
import android.app.Dialog
import android.content.Context
import android.content.DialogInterface
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.net.toUri
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import com.osfans.trime.R
import com.osfans.trime.latex.LatexPlugin
import com.osfans.trime.ui.common.dialog.PublicAlertDialogs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

internal object AppUpdates {
    fun check(owner: Fragment) = open(owner, false)
    fun installPlugin(owner: Fragment) = open(owner, true)

    private fun open(owner: Fragment, install: Boolean) {
        val manager = owner.childFragmentManager
        if (manager.isStateSaved || manager.findFragmentByTag("updates") != null) return
        UpdateDialog().apply { arguments = bundleOf("install" to install) }.show(manager, "updates")
    }
}

internal sealed interface UpdateState {
    data class Message(val text: Int) : UpdateState
    data class Available(val releases: List<Release>, val incomplete: Boolean) : UpdateState
    data class Permission(val release: Release) : UpdateState
    data class Download(val release: Release, val percent: Int) : UpdateState
    data class Ready(val session: Int) : UpdateState
}

internal fun Context.canInstall() = Build.VERSION.SDK_INT < 26 || packageManager.canRequestPackageInstalls()

/** One job per user request, retained across rotation and cancelled on dismissal. */
internal class UpdateModel : ViewModel() {
    val state = MutableStateFlow<UpdateState?>(null)
    private var abandon: (() -> Unit)? = null

    fun start(app: Context, install: Boolean) {
        state.value = UpdateState.Message(R.string.updater_checking)
        viewModelScope.launch {
            if (install) {
                val release = latest(Product.LATEX)
                if (release != null) select(app, release) else errorMessage(R.string.updater_check_failed)
                return@launch
            }
            val products = if (LatexPlugin.installed(app)) Product.entries else listOf(Product.APP)
            val releases = mutableListOf<Release>()
            var incomplete = false
            for (product in products) {
                val release = latest(product)
                val current = ApkInstaller.installed(app.packageManager, product)?.versionName
                if (release == null || current == null) {
                    incomplete = true
                    continue
                }
                try {
                    if (Release.newer(release.version, current)) releases.add(release)
                } catch (_: IllegalArgumentException) {
                    incomplete = true
                }
            }
            state.value = when {
                releases.isNotEmpty() -> UpdateState.Available(releases, incomplete)
                incomplete -> UpdateState.Message(R.string.updater_check_failed)
                else -> UpdateState.Message(R.string.updater_latest)
            }
        }
    }

    private suspend fun latest(product: Product) = try {
        withContext(Dispatchers.IO) { GithubReleases.latest(product) }
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (_: Exception) {
        null
    }

    fun errorMessage(text: Int) {
        state.value = UpdateState.Message(text)
    }

    fun select(app: Context, release: Release) {
        if (!app.canInstall()) {
            state.value = UpdateState.Permission(release)
            return
        }
        state.value = UpdateState.Download(release, 0)
        viewModelScope.launch {
            var failure = R.string.updater_download_failed
            val installer = app.packageManager.packageInstaller
            var staged: Int? = null
            try {
                // Create a unique file even if setup and settings are open in separate windows.
                val id = withContext(Dispatchers.IO) {
                    val apk = File.createTempFile("update-", ".apk", app.cacheDir)
                    try {
                        GithubReleases.download(release, apk) { state.value = UpdateState.Download(release, it) }
                        ensureActive()
                        failure = R.string.updater_invalid
                        ApkInstaller.verify(app, apk, release)
                        ensureActive()
                        failure = R.string.updater_failed
                        ApkInstaller.stage(installer, apk, release).also { staged = it }
                    } finally {
                        apk.delete()
                    }
                }
                abandon = { runCatching { installer.abandonSession(id) } }
                staged = null
                state.value = UpdateState.Ready(id)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                errorMessage(failure)
            } finally {
                // Cancellation can discard the return value when switching back from IO.
                staged?.let { id -> runCatching { installer.abandonSession(id) } }
            }
        }
    }

    fun commit(app: Context, id: Int, enable: Boolean): Boolean = try {
        ApkInstaller.commit(app, id, enable)
        abandon = null
        state.value = null
        true
    } catch (_: Exception) {
        errorMessage(R.string.updater_failed)
        false
    }

    override fun onCleared() {
        abandon?.invoke()
    }
}

class UpdateDialog : DialogFragment() {
    private val model: UpdateModel by viewModels()
    private val install get() = requireArguments().getBoolean("install")
    private val permission = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val pending = model.state.value as? UpdateState.Permission ?: return@registerForActivityResult
        val app = requireContext().applicationContext
        if (app.canInstall()) model.select(app, pending.release) else model.errorMessage(R.string.updater_permission_denied)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (model.state.value == null) {
            // A restored back stack after process death cannot authorize another download.
            if (savedInstanceState == null) model.start(requireContext().applicationContext, install) else {
                model.errorMessage(R.string.updater_interrupted)
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                model.state.filterNotNull().collect(::showState)
            }
        }
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog =
        PublicAlertDialogs.builder(requireActivity())
            .setTitle(if (install) R.string.latex_plugin_title else R.string.settings_check_updates)
            .setMessage(R.string.updater_checking)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.updater_update, null)
            .setNeutralButton(R.string.updater_plugin, null)
            .create()

    private fun showState(state: UpdateState) {
        val dialog = requireDialog() as AlertDialog
        val positive = dialog.getButton(DialogInterface.BUTTON_POSITIVE)
        val neutral = dialog.getButton(DialogInterface.BUTTON_NEUTRAL)
        val cancel = dialog.getButton(DialogInterface.BUTTON_NEGATIVE)
        positive.isVisible = false
        neutral.isVisible = false
        val app = requireContext().applicationContext
        when (state) {
            is UpdateState.Message -> {
                dialog.setMessage(getString(state.text))
                if (state.text != R.string.updater_checking) cancel.setText(android.R.string.ok)
            }
            is UpdateState.Available -> {
                val lines = state.releases.map { getString(R.string.updater_available, it.product.repo, it.version) }
                dialog.setMessage((if (state.incomplete) lines + getString(R.string.updater_partial) else lines).joinToString("\n"))
                state.releases.forEachIndexed { index, release ->
                    val button = if (index == 0) positive else neutral
                    button.isVisible = true
                    button.setText(if (release.product == Product.APP) R.string.updater_update else R.string.updater_plugin)
                    button.setOnClickListener { model.select(app, release) }
                }
            }
            is UpdateState.Permission -> {
                dialog.setMessage(getString(R.string.updater_permission))
                positive.isVisible = true
                positive.setText(R.string.updater_settings)
                positive.setOnClickListener {
                    try {
                        permission.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${app.packageName}".toUri()))
                    } catch (_: RuntimeException) {
                        model.errorMessage(R.string.updater_permission_denied)
                    }
                }
            }
            is UpdateState.Download -> {
                val release = state.release
                dialog.setMessage(getString(R.string.updater_progress, release.product.repo, release.version, state.percent))
            }
            is UpdateState.Ready -> {
                // A cancelled dialog can be hidden before its fragment transaction runs.
                if (dialog.isShowing && !isStateSaved && !isRemoving && model.commit(app, state.session, install)) dismiss()
            }
        }
    }
}
