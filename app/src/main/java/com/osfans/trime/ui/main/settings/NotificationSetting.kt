// SPDX-License-Identifier: GPL-3.0-or-later
package com.osfans.trime.ui.main.settings

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.preference.SwitchPreference
import com.osfans.trime.R
import com.osfans.trime.data.prefs.AppPrefs
import com.osfans.trime.util.notificationsEnabled
import com.osfans.trime.util.setup
import com.osfans.trime.util.toast

/** Only an explicit attempt to switch on notifications can launch a system UI. */
internal enum class NotificationAction {
    DISABLE, ENABLE, ASK, SETTINGS;

    companion object {
        fun decide(
            enable: Boolean,
            systemEnabled: Boolean,
            missingRuntimePermission: Boolean,
            alreadyAsked: Boolean,
            canAskAgain: Boolean,
        ) = when {
            !enable -> DISABLE
            systemEnabled -> ENABLE
            missingRuntimePermission && (!alreadyAsked || canAskAgain) -> ASK
            else -> SETTINGS
        }
    }
}

internal class NotificationSetting(private val owner: Fragment) {
    private val prefs get() = AppPrefs.defaultInstance()
    private lateinit var toggle: SwitchPreference
    private val permission = owner.registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        prefs.internal.notificationPermissionRequested.setValue(true)
        refresh()
    }

    fun create() = SwitchPreference(owner.requireContext()).apply {
        toggle = this
        key = AppPrefs.General.NOTIFICATIONS
        // Use the effective state, never persist an OS denial over a local choice.
        isPersistent = false
        setup(
            context.getString(R.string.settings_notifications),
            context.getString(R.string.settings_notifications_summary),
            R.drawable.ic_notifications_24,
        )
        isChecked = notificationsEnabled(context)
        setOnPreferenceChangeListener { _, value -> change(value as Boolean) }
    }

    fun refresh() {
        toggle.isChecked = notificationsEnabled(owner.requireContext())
    }

    private fun change(enable: Boolean): Boolean {
        val context = owner.requireContext()
        val manager = NotificationManagerCompat.from(context)
        val android13 = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        val action = NotificationAction.decide(
            enable = enable,
            systemEnabled = manager.areNotificationsEnabled(),
            missingRuntimePermission = android13 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED,
            alreadyAsked = prefs.internal.notificationPermissionRequested.getValue(),
            canAskAgain = android13 && owner.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS),
        )
        prefs.general.notifications.setValue(enable)
        return when (action) {
            NotificationAction.DISABLE -> {
                manager.cancelAll()
                true
            }
            NotificationAction.ENABLE -> true
            NotificationAction.ASK -> {
                permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                false
            }
            NotificationAction.SETTINGS -> {
                val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                } else {
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                }
                try {
                    owner.startActivity(intent)
                } catch (_: ActivityNotFoundException) {
                    context.toast(R.string.settings_notifications_blocked)
                } catch (_: SecurityException) {
                    context.toast(R.string.settings_notifications_blocked)
                }
                false
            }
        }
    }
}
