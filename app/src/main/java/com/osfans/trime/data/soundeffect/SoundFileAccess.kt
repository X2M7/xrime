/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.data.soundeffect

import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.annotation.Keep
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException

/** Small lazy boundary; no engine startup or UI/file IO is performed by initialization. */
internal class OwnedSoundFdAccess<T : Any>(
    private val load: () -> Unit,
    private val openFd: (String, String, String) -> Int,
    private val closeFd: (Int) -> Unit,
    private val adopt: (Int) -> T,
) {
    private val available by lazy {
        try {
            load()
            true
        } catch (_: UnsatisfiedLinkError) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    fun <R> ifAvailable(block: () -> R): R? {
        if (!available) return null
        return try {
            block()
        } catch (_: UnsatisfiedLinkError) {
            null
        } catch (_: SecurityException) {
            null
        }
    }

    fun open(root: String, folder: String, name: String): T? {
        val fd = ifAvailable { openFd(root, folder, name) } ?: return null
        if (fd < 0) return null
        return try {
            adopt(fd)
        } catch (failure: Throwable) {
            try {
                closeFd(fd)
            } catch (cleanup: Throwable) {
                if (cleanup !== failure) failure.addSuppressed(cleanup)
            }
            throw failure
        }
    }
}

/** Files are opened from a trusted root using directory handles, never a checked pathname. */
@Keep
internal object SoundFileAccess {
    @JvmStatic
    private external fun openNative(root: String, folder: String, name: String): Int

    @JvmStatic
    private external fun closeNative(fd: Int)

    @JvmStatic
    private external fun listNative(root: String, names: ArrayList<ByteArray>): Boolean

    private val access = OwnedSoundFdAccess(
        load = {
            System.loadLibrary("xrime_sound_file")
            // Resolve the cleanup symbol before any fd can be handed to Java.
            closeNative(-1)
        },
        openFd = ::openNative,
        closeFd = ::closeNative,
        adopt = ParcelFileDescriptor::adoptFd,
    )

    /** The caller owns the result and must close it. Null means unavailable or rejected. */
    fun open(root: File, folder: String, name: String): ParcelFileDescriptor? = access.open(root.absolutePath, folder, name)

    fun configNames(root: File): Sequence<String> {
        val names = ArrayList<ByteArray>()
        if (access.ifAvailable { listNative(root.absolutePath, names) } != true) return emptySequence()
        val legacy = Build.VERSION.SDK_INT < Build.VERSION_CODES.M
        return names.asSequence().mapNotNull { decodeSoundFileName(it, legacy) }
    }
}

// Reject invalid names instead of replacing bytes and opening a different file.
internal fun decodeSoundFileName(bytes: ByteArray, legacy: Boolean): String? = try {
    if (!legacy) {
        bytes.decodeToString(throwOnInvalidSequence = true)
    } else {
        // Android 5 uses modified UTF-8 for filesystem paths. readUTF accepts some
        // noncanonical sequences, so check the exact bytes before reopening a name.
        val framed = byteArrayOf((bytes.size shr 8).toByte(), bytes.size.toByte()) + bytes
        val name = DataInputStream(framed.inputStream()).readUTF()
        name.encodeToByteArray(throwOnInvalidSequence = true) // reject unpaired surrogates
        val encoded = ByteArrayOutputStream(framed.size)
        DataOutputStream(encoded).writeUTF(name)
        name.takeIf { encoded.toByteArray().contentEquals(framed) }
    }
} catch (_: IOException) {
    null
}
