/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.core

import com.osfans.trime.ime.core.InlinePreeditMode

internal data class EditorPreeditResponse(
    val inlinePreedit: InlinePreeditProto,
    val composition: CompositionProto,
)

/** A suggested next word is readable only from its candidate row until explicitly selected. */
internal fun compositionForEditor(composition: CompositionProto, isPrediction: Boolean): CompositionProto = if (isPrediction) CompositionProto() else composition

internal fun editorPreeditResponse(
    composition: CompositionProto,
    mode: InlinePreeditMode,
    t9: Boolean,
    isPrediction: Boolean,
): EditorPreeditResponse {
    // T9 digits are pending key codes. Keep them in the engine, out of both
    // the editor's composing range and the floating preedit.
    if (isPrediction || (t9 && composition.preedit.orEmpty().any(Char::isDigit))) {
        return EditorPreeditResponse(InlinePreeditProto(""), CompositionProto())
    }
    val inline = when {
        mode == InlinePreeditMode.DISABLE -> InlinePreeditProto("")

        mode == InlinePreeditMode.COMPOSING_TEXT || t9 ->
            InlinePreeditProto(composition.preedit ?: "", composition.cursorPos)

        else -> InlinePreeditProto(composition.commitTextPreview ?: "")
    }
    return EditorPreeditResponse(
        inline,
        if (mode == InlinePreeditMode.COMPOSING_TEXT) CompositionProto() else composition,
    )
}
