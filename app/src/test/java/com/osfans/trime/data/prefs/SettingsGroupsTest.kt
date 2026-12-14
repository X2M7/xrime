/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.data.prefs

import com.osfans.trime.R
import com.osfans.trime.data.prefs.AppPrefs.Keyboard
import com.osfans.trime.data.theme.ThemePrefs
import com.osfans.trime.data.theme.ThemePrefs.KeyboardFont
import com.osfans.trime.ui.main.settings.keyboardCategory
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class SettingsGroupsTest :
    StringSpec({
        "font follows the theme until a shared setup or settings choice is saved" {
            val storage = InMemorySharedPreferences()
            val prefs = ThemePrefs(storage.preferences)
            prefs.keyboardFont.getValue() shouldBe KeyboardFont.THEME
            prefs.preferenceDelegates[prefs.keyboardFont.key] shouldBe prefs.keyboardFont
            prefs.preferenceDelegatesUi.none { it.key == prefs.keyboardFont.key } shouldBe true
            KeyboardFont.entries.forEach { font ->
                prefs.keyboardFont.setValue(font)
                ThemePrefs(storage.preferences).keyboardFont.getValue() shouldBe font
            }
        }

        "an obsolete font falls back to the theme and is safe to mirror at boot" {
            val source = InMemorySharedPreferences(mapOf("keyboard_font_family" to "unknown"))
            val device = InMemorySharedPreferences()
            val font = ThemePrefs(source.preferences).keyboardFont
            font.getValue() shouldBe KeyboardFont.THEME
            font.setValue(KeyboardFont.BOLD)
            device.preferences.edit().also(font::putValueTo).apply()
            ThemePrefs(device.preferences).keyboardFont.getValue() shouldBe KeyboardFont.BOLD
        }

        "all nine-key rules and dependent controls stay with their parent settings" {
            val keyboard = AppPrefs(InMemorySharedPreferences().preferences).keyboard
            keyboard.t9AssistOptions.forEach { keyboardCategory(it.key) shouldBe R.string.settings_t9 }
            keyboardCategory(Keyboard.T9_ONE_HAND) shouldBe R.string.settings_t9
            keyboardCategory(Keyboard.SLIDE_STEP_SIZE) shouldBe R.string.settings_gestures
            keyboardCategory(Keyboard.CUSTOM_SOUND_EFFECT) shouldBe R.string.quick_settings_feedback
            keyboardCategory(Keyboard.VIBRATION_DURATION) shouldBe R.string.quick_settings_feedback
            keyboardCategory(Keyboard.HOOK_SHIFT_SPACE) shouldBe R.string.settings_shortcuts
            keyboardCategory(Keyboard.MAX_SPAN_COUNT) shouldBe R.string.candidates_window
            keyboardCategory(Keyboard.KEYBOARD_HEIGHT) shouldBe R.string.settings_layout
        }
    })
