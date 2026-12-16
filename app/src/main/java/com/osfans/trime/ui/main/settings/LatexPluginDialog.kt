/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.ui.main.settings

import android.app.AlertDialog
import android.app.Dialog
import android.content.ActivityNotFoundException
import android.content.DialogInterface
import android.content.Intent
import android.os.Bundle
import androidx.core.net.toUri
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.Fragment
import com.osfans.trime.R
import com.osfans.trime.latex.LatexPlugin
import com.osfans.trime.latex.LatexPlugin.Installation
import com.osfans.trime.ui.common.dialog.PublicAlertDialogs
import com.osfans.trime.util.toast

/** A single opt-in flow shared by the setup wizard and the settings home. */
class LatexPluginDialog : DialogFragment() {
    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog =
        PublicAlertDialogs.builder(requireActivity())
            .setTitle(R.string.latex_plugin_title)
            .setMessage(R.string.latex_plugin_summary)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.latex_plugin_download, null)
            .create()

    override fun onResume() {
        super.onResume()
        // Returning from the browser/installer must never grant consent by itself.
        refresh()
    }

    private fun refresh() {
        val alert = requireDialog() as AlertDialog
        val context = requireContext()
        val installation = LatexPlugin.installation(context)
        val enabled = LatexPlugin.enabled(context)
        val status = when (installation) {
            Installation.MISSING -> R.string.latex_plugin_missing
            Installation.UNAVAILABLE -> R.string.latex_plugin_unavailable
            Installation.VERIFIED -> if (enabled) R.string.latex_plugin_on else R.string.latex_plugin_off
        }
        alert.setMessage(getString(R.string.latex_plugin_details, getString(status)))
        val action = alert.getButton(DialogInterface.BUTTON_POSITIVE)
        if (installation != Installation.VERIFIED) {
            action.setText(R.string.latex_plugin_download)
            action.setOnClickListener { openReleases() }
        } else {
            action.setText(if (enabled) R.string.latex_plugin_disable else R.string.latex_plugin_enable)
            action.setOnClickListener {
                if (!enabled && !LatexPlugin.installed(context)) {
                    refresh()
                    return@setOnClickListener
                }
                LatexPlugin.setEnabled(context, !enabled)
                context.toast(if (enabled) R.string.latex_plugin_off else R.string.latex_plugin_on)
                dismiss()
            }
        }
    }

    private fun openReleases() {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, RELEASES.toUri()))
        } catch (_: ActivityNotFoundException) {
            requireContext().toast(getString(R.string.latex_plugin_browser_error, RELEASES))
        } catch (_: SecurityException) {
            requireContext().toast(getString(R.string.latex_plugin_browser_error, RELEASES))
        }
    }

    companion object {
        private const val TAG = "xrime-latex"
        private const val RELEASES = "https://github.com/X2M7/xrime-latex/releases/latest"

        fun open(owner: Fragment) {
            val manager = owner.childFragmentManager
            if (manager.isStateSaved || manager.findFragmentByTag(TAG) != null || !PublicAlertDialogs.canShow(owner.requireActivity())) return
            LatexPluginDialog().showNow(manager, TAG)
        }
    }
}
