/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.latex

import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.edit

/** Checking installation must not start the renderer or grant permission to send a formula. */
internal object LatexPlugin {
    const val AUTHORITY = "com.x2m7.xrime.latex.renderer"
    private const val PACKAGE = "com.x2m7.xrime.latex"
    private const val PERMISSION = "com.x2m7.xrime.latex.permission.RENDER"
    private const val KEY = "latex_enabled"

    enum class Installation { MISSING, UNAVAILABLE, VERIFIED }

    fun preferences(context: Context) = context.getSharedPreferences("xrime_plugins", Context.MODE_PRIVATE)

    fun enabled(context: Context): Boolean = try {
        preferences(context).getBoolean(KEY, false)
    } catch (_: IllegalStateException) {
        // The direct-boot IME cannot read credential-protected preferences yet.
        false
    }

    fun setEnabled(context: Context, value: Boolean) {
        preferences(context).edit { putBoolean(KEY, value) }
    }

    fun available(context: Context): Boolean = enabled(context) && installed(context)

    fun installed(context: Context): Boolean = installation(context) == Installation.VERIFIED

    /** The authority alone is insufficient. A different package could register it first. */
    fun installation(context: Context): Installation {
        val pm = context.packageManager
        return try {
            @Suppress("DEPRECATION")
            val provider = pm.resolveContentProvider(AUTHORITY, 0)
            if (provider == null) {
                // Disabled or incompatible installs cannot be fixed by re-downloading the same APK.
                @Suppress("DEPRECATION")
                pm.getPackageInfo(PACKAGE, 0)
                return Installation.UNAVAILABLE
            }
            verifyProvider(
                authority = provider.authority,
                packageName = provider.packageName,
                permission = provider.readPermission,
                enabled = provider.enabled && provider.applicationInfo?.enabled == true,
                exported = provider.exported,
                sameSigner = pm.checkSignatures(context.packageName, PACKAGE) == PackageManager.SIGNATURE_MATCH,
                permissionGranted = pm.checkPermission(PERMISSION, context.packageName) == PackageManager.PERMISSION_GRANTED,
            )
        } catch (_: PackageManager.NameNotFoundException) {
            Installation.MISSING
        } catch (_: SecurityException) {
            Installation.UNAVAILABLE
        }
    }

    internal fun verifyProvider(
        authority: String?,
        packageName: String?,
        permission: String?,
        enabled: Boolean,
        exported: Boolean,
        sameSigner: Boolean,
        permissionGranted: Boolean,
    ): Installation =
        if (authority == AUTHORITY && packageName == PACKAGE && permission == PERMISSION &&
            enabled && exported && sameSigner && permissionGranted
        ) {
            Installation.VERIFIED
        } else {
            Installation.UNAVAILABLE
        }
}
