/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.data.theme

import com.osfans.trime.core.RimeKeyMapping
import com.osfans.trime.data.theme.model.KeyActionToken
import com.osfans.trime.data.theme.model.PresetKey
import com.osfans.trime.data.theme.model.TextKeyboard
import com.osfans.trime.ime.keyboard.FullPinyinLayout
import com.osfans.trime.ime.keyboard.T9SymbolPage
import com.osfans.trime.ime.keyboard.pairNumberStyle
import com.osfans.trime.ime.keyboard.resolveKeyboardConfig

/** Build actual keys before diagnostics, matching or compatibility fallbacks can use a template. */
internal fun Theme.withXrimeKeyboards(): Theme {
    if (!xrimeLayouts) return this
    val keyboards = presetKeyboards.toMutableMap()
    // An importing theme may replace a template with a complete custom keyboard.
    for (id in listOf("default", "letter")) {
        val source = keyboards[id] ?: continue
        if (!source.fullPinyinLayout) continue
        val clicks = source.keys.map { it.click }.toSet()
        keyboards[id] = if (('a'..'z').all { KeyActionToken.Plain(it.toString()) in clicks }) {
            FullPinyinLayout(source.asciiMode == 1).layout(source)
        } else {
            source.copy(fullPinyinLayout = false)
        }
    }
    val number = keyboards["number"]
    if (number != null && number.keys.isEmpty() && number.importPreset.isEmpty()) {
        val t9 = keyboards["luna_pinyin_t9"]
        if (t9 != null && T9SymbolPage.supports(t9)) {
            keyboards["number"] = pairNumberStyle(number, t9)
        } else {
            // A derived theme can remove a template. Leave its empty page to the compatibility fallback.
            keyboards.remove("number")
        }
    }
    val symbols = keyboards["symbols"]
    if (symbols != null && symbols.keys.isEmpty() && symbols.importPreset.isEmpty()) {
        val english = keyboards["letter"]
        if (english?.fullPinyinLayout == true) {
            keyboards["symbols"] = FullPinyinLayout(true, true).layout(english).copy(name = symbols.name)
        } else {
            keyboards.remove("symbols")
        }
    }
    return copy(presetKeyboards = keyboards)
}

private fun TextKeyboard.TextKey.mapActionTokens(transform: (KeyActionToken?) -> KeyActionToken?): TextKeyboard.TextKey = copy(
    click = transform(click),
    doubleClick = transform(doubleClick),
    lazyDoubleClick = transform(lazyDoubleClick),
    longClick = transform(longClick),
    swipeUp = transform(swipeUp),
    swipeDown = transform(swipeDown),
    swipeLeft = transform(swipeLeft),
    swipeRight = transform(swipeRight),
    composing = transform(composing),
    hasMenu = transform(hasMenu),
    paging = transform(paging),
    combo = transform(combo),
    ascii = transform(ascii),
)

/** In-memory only: never copy a desktop/theme configuration into the user's directory. */
internal fun Theme.withCompatibleKeyboards(builtin: Theme): Theme {
    val layouts = listOf("luna_pinyin_t9", "letter", "number", "symbols")
    var prefix = "__trime_compat_"
    while (presetKeys.keys.any { it.startsWith(prefix) } || presetKeyboards.keys.any { it.startsWith(prefix) }) prefix += "_"
    val ids = layouts.associateWith { prefix + it }
    val actions = mutableMapOf<String, PresetKey>()
    fun remap(key: TextKeyboard.TextKey) =
        key.mapActionTokens { token ->
            if (token !is KeyActionToken.Plain || token.token.isEmpty()) {
                token
            } else {
                val id = prefix + "key_" + token.token
                val literalSymbol = token.token.length == 1 && !token.token[0].isLetterOrDigit() && RimeKeyMapping.charToCode(token.token) == null
                val preset = builtin.presetKeys[token.token] ?: if (literalSymbol || token.token.any { it.code > 127 } || '{' in token.token) {
                    PresetKey(text = token.token, label = token.token)
                } else {
                    PresetKey(send = token.token)
                }
                actions[id] = preset.copy(select = ids[preset.select] ?: preset.select)
                KeyActionToken.Plain(id)
            }
        }

    val keyboards = layouts.associate { name ->
        val keyboard = checkNotNull(resolveKeyboardConfig(name, builtin.presetKeyboards))
        ids.getValue(name) to keyboard.copy(
            fullPinyinLayout = false,
            asciiKeyboard = ids.getValue("letter"),
            landscapeKeyboard = "",
            importPreset = "",
            keys = keyboard.keys.map(::remap),
            t9NumberKeys = keyboard.t9NumberKeys.map(::remap),
        )
    }
    return copy(presetKeys = presetKeys + actions, presetKeyboards = presetKeyboards + keyboards, fallbackKeyboards = ids)
}
