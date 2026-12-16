/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.latex

import android.content.ClipData
import android.content.ClipDescription
import android.content.Context
import android.content.Intent
import android.inputmethodservice.InputMethodService
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.core.view.inputmethod.EditorInfoCompat
import androidx.core.view.inputmethod.InputConnectionCompat
import androidx.core.view.inputmethod.InputContentInfoCompat
import com.osfans.trime.ime.clipboard.ClipboardImageDispatchGate
import com.osfans.trime.ime.clipboard.acceptsClipboardImageMime
import com.osfans.trime.ime.core.EditorPolicy
import com.osfans.trime.ime.core.PrivacyModeState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal object LatexImage {
    fun preferJpeg(info: EditorInfo) = LatexImageFormat.preferJpeg { EditorInfoCompat.getContentMimeTypes(info) }

    suspend fun insert(
        context: Context,
        info: EditorInfo,
        connection: InputConnection,
        bytes: ByteArray,
        stillCurrent: () -> Boolean,
    ): Boolean {
        val ime = context as? InputMethodService ?: return false
        val uid = ime.currentInputBinding?.uid ?: return false
        val target = info.packageName?.takeIf { it.isNotBlank() } ?: return false
        if (EditorPolicy.privacy(info, manual = false).active) return false
        val format = LatexImageFormat.detect(bytes) ?: return false
        if (!acceptsClipboardImageMime(format.mime) { EditorInfoCompat.getContentMimeTypes(info) }) return false
        fun current() = stillCurrent() && ime.currentInputBinding?.uid == uid &&
            ime.currentInputEditorInfo === info && ime.currentInputConnection === connection
        return deliver(context, bytes, uid, ::current) { uri, claim ->
            val content = InputContentInfoCompat(uri, ClipDescription(format.fileName, arrayOf(format.mime)), null)
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
                InputConnectionCompat.INPUT_CONTENT_GRANT_READ_URI_PERMISSION
            } else {
                // The compatibility protocol on API 21–24 cannot request read access.
                @Suppress("DEPRECATION")
                val packageUid = context.packageManager.getApplicationInfo(target, 0).uid
                if (packageUid != uid) return@deliver false
                context.grantUriPermission(target, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                0
            }
            // Recheck the live editor after waiting for an IO worker. Only the main thread
            // may inspect the IME view. The potentially blocking remote call stays off it.
            withContext(Dispatchers.IO) {
                val ready = withContext(Dispatchers.Main.immediate) { current() }
                if (!ready || !claim()) return@withContext false
                InputConnectionCompat.commitContent(connection, info, content, flags, null)
            }
        }
    }

    /** Invoked only by a separate user gesture when inline insertion is unavailable. */
    suspend fun share(context: Context, bytes: ByteArray, stillCurrent: () -> Boolean): Boolean {
        val format = LatexImageFormat.detect(bytes) ?: return false
        return deliver(context, bytes, null, stillCurrent) { uri, claim ->
            val send = Intent(Intent.ACTION_SEND).apply {
                type = format.mime
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData(format.fileName, arrayOf(format.mime), ClipData.Item(uri))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (!claim()) return@deliver false
            context.startActivity(chooser)
            true
        }
    }

    private suspend fun deliver(
        context: Context,
        bytes: ByteArray,
        targetUid: Int?,
        stillCurrent: () -> Boolean,
        send: suspend (uri: Uri, claim: () -> Boolean) -> Boolean,
    ): Boolean {
        val epoch = PrivacyModeState.observeOrdinaryPersistence() ?: return false
        if (!stillCurrent()) return false
        val app = context.applicationContext
        val token = LatexImageProvider.images.issue(bytes, targetUid) ?: return false
        val uri = Uri.Builder().scheme("content").authority("${app.packageName}.latex-image").appendPath(token).build()
        val expire = Runnable {
            LatexImageProvider.images.revoke(token)
            runCatching { app.revokeUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }
        val gate = ClipboardImageDispatchGate()
        val job = currentCoroutineContext()[Job]
        try {
            currentCoroutineContext().ensureActive()
            if (!stillCurrent() || !PrivacyModeState.isOrdinaryEpoch(epoch)) return false
            return send(uri) {
                PrivacyModeState.claimIfOrdinaryEpoch(epoch) { job?.isActive != false && gate.tryClaim() }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return false
        } finally {
            // An editor can accept a URI and close the keyboard before Binder returns.
            // Cancellation then discards the return value, but the editor still needs read access.
            gate.cancelBeforeClaim()
            if (!gate.mayHaveDispatched || !Handler(Looper.getMainLooper()).postDelayed(expire, LatexImageStore.LIFETIME_MS)) {
                expire.run()
            }
        }
    }
}
