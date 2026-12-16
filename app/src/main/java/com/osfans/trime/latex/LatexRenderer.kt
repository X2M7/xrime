/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.latex

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.os.CancellationSignal
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import kotlin.coroutines.resume

/** The network permission and HTTPS client live exclusively in the optional APK. */
internal object LatexRenderer {
    private const val LIMIT = 2 * 1024 * 1024
    private val uri = "content://${LatexPlugin.AUTHORITY}/v1/render".toUri()

    class Preview(val png: ByteArray, val bitmap: Bitmap)

    suspend fun render(context: Context, formula: String, article: Boolean, current: () -> Boolean): Preview? =
        withContext(Dispatchers.IO) {
            suspendCancellableCoroutine { continuation ->
                val signal = CancellationSignal()
                continuation.invokeOnCancellation { signal.cancel() }
                val result = try {
                    if (!LatexPlugin.available(context) || !current() || !continuation.isActive) null else {
                        val args = Bundle().apply {
                            putString("formula", formula)
                            putBoolean("article", article)
                        }
                        val png = context.contentResolver.openTypedAssetFileDescriptor(uri, "image/png", args, signal)
                            ?.use { fd -> fd.createInputStream().use { read(it, signal) } }
                        if (png != null && continuation.isActive && current()) decode(png, article) else null
                    }
                } catch (_: Exception) {
                    // Provider, binder and network failures can carry user text. Never log them.
                    null
                }
                continuation.resume(result)
            }
        }

    private fun read(input: InputStream, signal: CancellationSignal): ByteArray? {
        val bytes = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            signal.throwIfCanceled()
            val count = input.read(buffer)
            if (count < 0) return bytes.toByteArray()
            if (count == 0 || bytes.size() + count > LIMIT) return null
            bytes.write(buffer, 0, count)
        }
    }

    private fun decode(png: ByteArray, article: Boolean): Preview? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(png, 0, png.size, options)
        val w = options.outWidth
        val h = options.outHeight
        if (options.outMimeType != "image/png" || w <= 0 || h <= 0 || w.toLong() * h > 4_000_000) return null
        options.inJustDecodeBounds = false
        options.inSampleSize = 1
        // A white-backed page can use two bytes per pixel. Keep its full text resolution
        // within the same 8 MB preview budget instead of downsampling both axes for a tall page.
        if (article) options.inPreferredConfig = Bitmap.Config.RGB_565
        val maxHeight = if (article) 4096 else 480
        while (w / options.inSampleSize > 1440 || h / options.inSampleSize > maxHeight) {
            options.inSampleSize *= 2
        }
        val bitmap = BitmapFactory.decodeByteArray(png, 0, png.size, options) ?: return null
        return Preview(png, bitmap)
    }
}
