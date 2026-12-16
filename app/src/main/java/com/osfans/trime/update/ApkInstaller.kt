/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import com.osfans.trime.R
import com.osfans.trime.latex.LatexPlugin
import com.osfans.trime.ui.common.withSettingsLocale
import com.osfans.trime.util.toast
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.util.zip.ZipFile

@Suppress("DEPRECATION")
internal object ApkInstaller {
    private const val ENABLE_PLUGIN = "enablePlugin"
    private val flags get() = if (Build.VERSION.SDK_INT >= 28) {
        PackageManager.GET_SIGNING_CERTIFICATES
    } else {
        PackageManager.GET_SIGNATURES
    }

    private fun signer(info: PackageInfo) = requireNotNull(
        if (Build.VERSION.SDK_INT >= 28) info.signingInfo?.apkContentsSigners?.singleOrNull()
        else info.signatures?.singleOrNull(),
    )

    fun installed(pm: PackageManager, product: Product): PackageInfo? =
        try {
            pm.getPackageInfo(product.packageName, 0)
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }

    /** Verify against the installed host, not just the release metadata served alongside the APK. */
    fun verify(context: Context, file: File, release: Release) {
        val pm = context.packageManager
        val archive = requireNotNull(pm.getPackageArchiveInfo(file.path, flags))
        require(archive.packageName == release.product.packageName && archive.versionName == release.version)
        require(signer(archive) == signer(pm.getPackageInfo(context.packageName, flags)))
        val old = installed(pm, release.product)
        if (old != null) {
            require(Release.newer(release.version, requireNotNull(old.versionName)))
            require(PackageInfoCompat.getLongVersionCode(archive) > PackageInfoCompat.getLongVersionCode(old))
        }
        if (release.product == Product.APP) {
            val abi = Build.SUPPORTED_ABIS.first { it == "arm64-v8a" || it == "x86_64" }
            ZipFile(file).use { require(it.getEntry("lib/$abi/librime_jni.so") != null) }
        }
    }

    /** The file is private to xrime. Android receives its bytes and never a public file URI. */
    suspend fun stage(installer: PackageInstaller, file: File, release: Release): Int {
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(release.product.packageName)
            setSize(release.size)
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED)
        }
        val id = installer.createSession(params)
        try {
            installer.openSession(id).use { session ->
                session.openWrite("base.apk", 0, release.size).use { output ->
                    file.inputStream().use { it.copyTo(output) }
                    session.fsync(output)
                }
            }
            currentCoroutineContext().ensureActive()
            return id
        } catch (e: Exception) {
            installer.abandonSession(id)
            throw e
        }
    }

    fun commit(context: Context, id: Int, enablePlugin: Boolean) {
        val result = Intent(context, InstallResultReceiver::class.java).putExtra(ENABLE_PLUGIN, enablePlugin)
        // Android's installer fills in EXTRA_STATUS and the user confirmation intent.
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
        val callback = PendingIntent.getBroadcast(context, id, result, flags)
        context.packageManager.packageInstaller.openSession(id).use { it.commit(callback.intentSender) }
    }

    fun onResult(context: Context, intent: Intent) {
        val ui = context.withSettingsLocale()
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                try {
                    val prompt = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                    context.startActivity(requireNotNull(prompt).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (_: RuntimeException) {
                    val id = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
                    if (id >= 0) runCatching { context.packageManager.packageInstaller.abandonSession(id) }
                    ui.toast(R.string.updater_failed)
                }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                if (intent.getBooleanExtra(ENABLE_PLUGIN, false)) {
                    if (!LatexPlugin.installed(context)) {
                        ui.toast(R.string.latex_plugin_unavailable)
                        return
                    }
                    LatexPlugin.setEnabled(context, true)
                    ui.toast(R.string.latex_plugin_on)
                } else {
                    ui.toast(R.string.updater_installed)
                }
            }
            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                // A developer verification error and an ordinary user cancellation can share this code.
                if (Build.VERSION.SDK_INT >= 36 && Build.VERSION.SDK_INT_FULL >= Build.VERSION_CODES_FULL.BAKLAVA_1 &&
                    intent.hasExtra(PackageInstaller.EXTRA_DEVELOPER_VERIFICATION_FAILURE_REASON)
                ) ui.toast(R.string.updater_system_verification)
            }
            else -> ui.toast(R.string.updater_failed)
        }
    }
}

/** Private, explicit PendingIntent target. Installation can outlive the original settings screen. */
class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = ApkInstaller.onResult(context, intent)
}
