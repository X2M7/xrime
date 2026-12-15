/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.ui.common

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.view.ContextThemeWrapper
import androidx.core.os.ConfigurationCompat
import com.osfans.trime.R
import com.osfans.trime.data.prefs.AppPrefs
import com.osfans.trime.data.prefs.ChineseVariant
import java.util.Locale

/** Follow the device until a supported Chinese script has been confirmed by Rime. */
internal fun settingsLocale(variant: String = AppPrefs.defaultInstance().general.pinyinVariant.getValue()): Locale? =
    when (variant) {
        ChineseVariant.SIMPLIFIED.name -> Locale.SIMPLIFIED_CHINESE
        ChineseVariant.TRADITIONAL.name -> Locale.TRADITIONAL_CHINESE
        else -> null
    }

internal fun Locale?.usesTraditionalChinese(): Boolean =
    this != null && language == "zh" &&
        (script == "Hant" || (script.isEmpty() && (country == "TW" || country == "HK" || country == "MO")))

// The IME outlives its settings dialogs. Resolve the choice when each dialog opens,
// keeping its themed window context and leaving application and editor resources alone.
@SuppressLint("AppBundleLocaleChanges")
internal fun Context.withSettingsLocale(locale: Locale? = settingsLocale()): Context {
    if (locale == null || ConfigurationCompat.getLocales(resources.configuration)[0] == locale) return this
    // During Activity.attachBaseContext the base theme cannot be read yet.
    return ContextThemeWrapper(this, R.style.SettingsLocaleOverlay).also { wrapper ->
        wrapper.applyOverrideConfiguration(
            Configuration().apply {
                fontScale = 0f
                setLocale(locale)
            },
        )
    }
}
