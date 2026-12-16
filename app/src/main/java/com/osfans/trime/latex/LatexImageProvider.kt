/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.latex

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Binder
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.provider.OpenableColumns
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

/** Only handles short-lived images with exact read grants. No URI ever resolves to a filesystem path. */
class LatexImageProvider : ContentProvider() {
    internal companion object {
        val images = LatexImageStore(SystemClock::elapsedRealtime)
    }

    override fun onCreate() = true

    private fun readImage(uri: Uri): ByteArray? {
        val ctx = context ?: return null
        if (uri.scheme != "content" || uri.authority != "${ctx.packageName}.latex-image" ||
            uri.encodedQuery != null || uri.encodedFragment != null
        ) return null
        val uid = Binder.getCallingUid()
        val grant = ctx.checkUriPermission(uri, Binder.getCallingPid(), uid, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (grant != PackageManager.PERMISSION_GRANTED) return null
        return images.lookup(uri.encodedPath?.removePrefix("/") ?: return null, uid)
    }

    // Use the suffix alone, so type queries cannot reveal whether a grant is still valid.
    override fun getType(uri: Uri) = LatexImageFormat.entries.find {
        uri.lastPathSegment?.endsWith(".${it.extension}") == true
    }?.mime

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? {
        if (selection != null || selectionArgs != null || sortOrder != null) return null
        val image = readImage(uri) ?: return null
        val name = LatexImageFormat.detect(image)?.fileName ?: return null
        val columns = projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        if (columns.any { it != OpenableColumns.DISPLAY_NAME && it != OpenableColumns.SIZE }) return null
        return MatrixCursor(columns).apply {
            addRow(columns.map { if (it == OpenableColumns.SIZE) image.size.toLong() else name })
        }
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r") throw FileNotFoundException()
        val image = readImage(uri) ?: throw FileNotFoundException()
        val directory = context?.cacheDir ?: throw FileNotFoundException()
        // Some editors seek or reopen the image. Unlink before writing any bytes, then hand
        // out only the independent, read-only descriptor. Even a crash leaves no image file.
        var reader: ParcelFileDescriptor? = null
        try {
            val file = File.createTempFile("latex-", ".tmp", directory)
            try {
                file.outputStream().use { output ->
                    reader = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                    if (!file.delete()) throw IOException()
                    output.write(image)
                }
                return checkNotNull(reader)
            } finally {
                if (file.exists()) file.delete()
            }
        } catch (_: Exception) {
            runCatching { reader?.close() }
            throw FileNotFoundException("Image unavailable")
        }
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
}
