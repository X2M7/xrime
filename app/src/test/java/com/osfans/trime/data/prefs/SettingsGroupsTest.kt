/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.data.prefs

import com.osfans.trime.R
import com.osfans.trime.data.prefs.AppPrefs.Candidates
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
            keyboardCategory(Keyboard.KEYBOARD_HEIGHT) shouldBe R.string.settings_layout
        }

        "common and candidate settings are disjoint and retain saved values" {
            val storage = InMemorySharedPreferences(
                mapOf(
                    "keyboard_height_override" to 250,
                    "t9_key_height" to 60,
                    "horizontal_candidate_mode" to "AUTO_FILL",
                    "max_span_count" to 9,
                    "max_span_count_landscape" to 10,
                ),
            )
            val prefs = AppPrefs(storage.preferences)
            val common = prefs.keyboard.preferenceDelegatesUi
            val candidates = prefs.candidates.preferenceDelegatesUi
            val keys = (common + candidates).map { it.key }
            keys.distinct().size shouldBe keys.size
            prefs.keyboard.keyboardHeight.getValue() shouldBe 250
            prefs.candidates.maxSpanCount.getValue() shouldBe 9
            prefs.candidates.maxSpanCountLandscape.getValue() shouldBe 10
            candidates.any { it.key == Candidates.HORIZONTAL_CANDIDATE_MODE } shouldBe true
            val spans = listOf(Candidates.MAX_SPAN_COUNT, Candidates.MAX_SPAN_COUNT_LANDSCAPE).map { key ->
                candidates.single { it.key == key }
            }
            spans.all { it.isEnabled() } shouldBe true
            storage.preferences.edit().putString("horizontal_candidate_mode", "NEVER_FILL").apply()
            spans.none { it.isEnabled() } shouldBe true

            val nineKeyHeight = common.single { it.key == Keyboard.T9_KEY_HEIGHT }
            nineKeyHeight.isEnabled() shouldBe false
            prefs.keyboard.keyboardHeight.setValue(0)
            nineKeyHeight.isEnabled() shouldBe true
            prefs.keyboard.t9KeyHeight.getValue() shouldBe 60
        }
    })
