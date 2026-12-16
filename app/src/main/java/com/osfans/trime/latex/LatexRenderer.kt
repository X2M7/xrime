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

/** Only the optional plugin connects to the rendering service. */
internal object LatexRenderer {
    private val uri = "content://${LatexPlugin.AUTHORITY}/v1/render".toUri()

    class Preview(val bytes: ByteArray, val bitmap: Bitmap)

    suspend fun render(context: Context, body: String, preferJpeg: Boolean, current: () -> Boolean): Preview? =
        withContext(Dispatchers.IO) {
            suspendCancellableCoroutine { continuation ->
                val signal = CancellationSignal()
                continuation.invokeOnCancellation { signal.cancel() }
                val result = try {
                    if (!LatexPlugin.available(context) || !current() || !continuation.isActive) null else {
                        val args = Bundle().apply {
                            putString("formula", body)
                            putBoolean("article", true)
                        }
                        // Negotiate once, without submitting the draft. Never resend after a render failure.
                        val resolver = context.contentResolver
                        val jpeg = LatexImageFormat.JPEG
                        val format = if (preferJpeg && resolver.getStreamTypes(uri, jpeg.mime)?.contains(jpeg.mime) == true) {
                            jpeg
                        } else {
                            LatexImageFormat.PNG
                        }
                        signal.throwIfCanceled()
                        val bytes = if (!current()) null else resolver.openTypedAssetFileDescriptor(uri, format.mime, args, signal)
                            ?.use { fd -> fd.createInputStream().use { read(it, signal, format.maxBytes) } }
                        if (bytes != null && continuation.isActive && current()) decode(bytes, format) else null
                    }
                } catch (_: Exception) {
                    // Provider, binder and network failures can carry user text. Never log them.
                    null
                }
                continuation.resume(result)
            }
        }

    private fun read(input: InputStream, signal: CancellationSignal, limit: Int): ByteArray? {
        val bytes = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            signal.throwIfCanceled()
            val count = input.read(buffer)
            if (count < 0) return bytes.toByteArray()
            if (count == 0 || bytes.size() + count > limit) return null
            bytes.write(buffer, 0, count)
        }
    }

    private fun decode(bytes: ByteArray, format: LatexImageFormat): Preview? {
        if (LatexImageFormat.detect(bytes) != format) return null
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        val w = options.outWidth
        val h = options.outHeight
        if (options.outMimeType != format.mime || w <= 0 || h <= 0 || w.toLong() * h > format.maxPixels) return null
        options.inJustDecodeBounds = false
        options.inSampleSize = 1
        // A white-backed page can use two bytes per pixel. Keep its full text resolution
        // within the same 8 MB preview budget instead of downsampling both axes for a tall page.
        options.inPreferredConfig = Bitmap.Config.RGB_565
        while (w / options.inSampleSize > 1440 || h / options.inSampleSize > 4096 ||
            w.toLong() * h > 4_000_000L * options.inSampleSize * options.inSampleSize
        ) {
            options.inSampleSize *= 2
        }
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
        return Preview(bytes, bitmap)
    }
}
