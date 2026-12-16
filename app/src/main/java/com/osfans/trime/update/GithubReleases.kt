/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.update

import android.os.Build
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.net.URL
import java.security.DigestOutputStream
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

/** No account, cookies, analytics or recurring checks. Only fixed public repositories are queried. */
internal object GithubReleases {
    suspend fun latest(product: Product): Release {
        val response = ByteArrayOutputStream()
        fetch(product.latest, response, 512 * 1024L)
        return Release.parse(product, response.toString("UTF-8"), Build.SUPPORTED_ABIS.toList())
    }

    suspend fun download(release: Release, apk: File, progress: (Int) -> Unit) {
        val digest = MessageDigest.getInstance("SHA-256")
        val length = DigestOutputStream(apk.outputStream(), digest).use {
            fetch(release.url, it, release.size) { size -> progress((100 * size / release.size).toInt()) }
        }
        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        require(length == release.size && actual == release.digest)
    }

    private suspend fun fetch(url: String, out: OutputStream, limit: Long, progress: (Long) -> Unit = {}): Long {
        var next = url
        val context = currentCoroutineContext()
        repeat(5) {
            context.ensureActive()
            require(Release.trustedUrl(next))
            val connection = URL(next).openConnection() as HttpsURLConnection
            try {
                connection.instanceFollowRedirects = false
                connection.useCaches = false
                connection.connectTimeout = 12_000
                connection.readTimeout = 25_000
                connection.setRequestProperty("User-Agent", "xrime-updater")
                connection.setRequestProperty("Accept-Encoding", "identity")
                when (connection.responseCode) {
                    301, 302, 303, 307, 308 -> {
                        val location = connection.getHeaderField("Location") ?: throw IOException()
                        next = URL(connection.url, location).toExternalForm()
                    }
                    200 -> {
                        require(connection.contentLength <= limit)
                        return connection.inputStream.use { input ->
                            var total = 0L
                            val block = ByteArray(32768)
                            while (true) {
                                context.ensureActive()
                                val count = input.read(block)
                                if (count < 0) break
                                total += count
                                require(count > 0 && total <= limit)
                                out.write(block, 0, count)
                                progress(total)
                            }
                            total
                        }
                    }
                    else -> throw IOException()
                }
            } finally {
                connection.disconnect()
            }
        }
        throw IOException()
    }
}
