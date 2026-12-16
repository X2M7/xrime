/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.latex

import com.osfans.trime.ime.clipboard.acceptsClipboardImageMime

internal enum class LatexImageFormat(val mime: String, val extension: String, val maxBytes: Int, val maxPixels: Long) {
    JPEG("image/jpeg", "jpg", 4 * 1024 * 1024, 8_000_000),
    PNG("image/png", "png", 2 * 1024 * 1024, 4_000_000),
    ;

    val fileName get() = "formula.$extension"

    companion object {
        private val pngHeader = byteArrayOf(-119, 80, 78, 71, 13, 10, 26, 10)

        fun detect(bytes: ByteArray): LatexImageFormat? = when {
            bytes.size in 6..JPEG.maxBytes && bytes[0] == (-1).toByte() && bytes[1] == (-40).toByte() &&
                bytes[2] == (-1).toByte() && bytes[bytes.lastIndex - 1] == (-1).toByte() && bytes.last() == (-39).toByte() -> JPEG
            bytes.size in (pngHeader.size + 1)..PNG.maxBytes && pngHeader.indices.all { bytes[it] == pngHeader[it] } -> PNG
            else -> null
        }

        // Editors which cannot insert images can still share the full JPEG via the system chooser.
        fun preferJpeg(read: () -> Array<out String?>?): Boolean =
            acceptsClipboardImageMime(JPEG.mime, read) || !acceptsClipboardImageMime(PNG.mime, read)
    }
}
