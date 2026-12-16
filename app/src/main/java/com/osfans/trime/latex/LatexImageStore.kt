/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.latex

import java.util.UUID

/** Keep only images the user actually chose to send. A process restart invalidates every URI. */
internal class LatexImageStore(private val now: () -> Long) {
    companion object {
        const val LIFETIME_MS = 5 * 60 * 1_000L
        private const val MAX_TOTAL_BYTES = 8 * 1024 * 1024
        private const val MAX_IMAGES = 64
    }

    private class Image(val bytes: ByteArray, val uid: Int?, val created: Long)
    private val images = mutableMapOf<String, Image>()

    /** A null target is reserved for the system chooser, which grants access to the selected app. */
    @Synchronized
    fun issue(bytes: ByteArray, targetUid: Int?): String? {
        if (targetUid != null && targetUid <= 0) return null
        val format = LatexImageFormat.detect(bytes) ?: return null
        val time = now()
        images.values.removeAll { time - it.created !in 0L until LIFETIME_MS }
        if (images.size >= MAX_IMAGES || images.values.sumOf { it.bytes.size } + bytes.size > MAX_TOTAL_BYTES) return null
        val token = "${UUID.randomUUID()}.${format.extension}"
        images[token] = Image(bytes.copyOf(), targetUid, time)
        return token
    }

    /** The provider checks Android's per-URI read grant before consulting this table. */
    @Synchronized
    fun lookup(token: String, callerUid: Int): ByteArray? {
        val image = images[token] ?: return null
        if (now() - image.created !in 0L until LIFETIME_MS) {
            images.remove(token)
            return null
        }
        return image.bytes.takeIf { image.uid == null || image.uid == callerUid }
    }

    @Synchronized
    fun revoke(token: String) {
        images.remove(token)
    }
}
