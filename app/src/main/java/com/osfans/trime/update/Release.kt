/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.update

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import java.net.URI

internal enum class Product(val repo: String, val packageName: String) {
    APP("xrime", "com.x2m7.xrime"),
    LATEX("xrime-latex", "com.x2m7.xrime.latex"),
    ;

    val latest get() = "https://api.github.com/repos/X2M7/$repo/releases/latest"
}

internal data class Release(
    val product: Product,
    val version: String,
    val url: String,
    val size: Long,
    val digest: String,
) {
    companion object {
        private val stable = Regex("""(0|[1-9]\d*)\.(0|[1-9]\d*)\.(0|[1-9]\d*)""")
        private val sha256 = Regex("sha256:[a-f0-9]{64}")

        private fun components(version: String): List<Int> {
            require(stable.matches(version))
            return version.split('.').map(String::toInt)
        }

        fun newer(candidate: String, current: String): Boolean {
            val next = components(candidate)
            val old = components(current.removeSuffix("-debug"))
            return next.zip(old).firstOrNull { (n, o) -> n != o }?.let { (n, o) -> n > o } ?: false
        }

        fun parse(product: Product, response: String, abis: List<String>): Release {
            val release = Json.parseToJsonElement(response).jsonObject
            require(!release.getValue("draft").jsonPrimitive.boolean && !release.getValue("prerelease").jsonPrimitive.boolean)
            val tag = release.getValue("tag_name").jsonPrimitive.content
            val version = tag.removePrefix("v")
            require(tag == "v$version" && stable.matches(version))
            val suffix = if (product == Product.APP) {
                val abi = abis.first { it == "arm64-v8a" || it == "x86_64" }
                "-$abi"
            } else {
                ""
            }
            val name = "${product.repo}-$version$suffix.apk"
            val url = "https://github.com/X2M7/${product.repo}/releases/download/$tag/$name"
            val asset = release.getValue("assets").jsonArray.single {
                it.jsonObject["name"]?.jsonPrimitive?.content == name
            }.jsonObject
            require(asset.getValue("browser_download_url").jsonPrimitive.content == url)
            require(asset.getValue("state").jsonPrimitive.content == "uploaded")
            val size = asset.getValue("size").jsonPrimitive.long
            val digest = asset.getValue("digest").jsonPrimitive.content
            require(size in 1L..64L * 1024 * 1024 && sha256.matches(digest))
            return Release(product, version, url, size, digest.removePrefix("sha256:"))
        }

        fun trustedUrl(url: String): Boolean {
            val uri = URI(url)
            return uri.scheme == "https" && uri.port == -1 && uri.rawUserInfo == null && uri.rawFragment == null &&
                uri.host in setOf("api.github.com", "github.com", "release-assets.githubusercontent.com", "objects.githubusercontent.com")
        }
    }
}
