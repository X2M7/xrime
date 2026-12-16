/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.update

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class ReleaseTest : StringSpec({
    val digest = "8c".repeat(32)
    val arm = "xrime-1.0.10-arm64-v8a.apk"
    val x86 = "xrime-1.0.10-x86_64.apk"
    val plugin = "xrime-latex-1.0.10.apk"
    fun asset(name: String, repo: String = "xrime"): String {
        val url = "https://github.com/X2M7/$repo/releases/download/v1.0.10/$name"
        return """{"state":"uploaded","name":"$name","digest":"sha256:$digest","size":18000,"browser_download_url":"$url"}"""
    }
    fun metadata(vararg assets: String) =
        """{"tag_name":"v1.0.10","draft":false,"prerelease":false,"assets":[${assets.joinToString(",")}]}"""
    val release = metadata(asset(x86), asset(arm))
    fun parse(raw: String) = Release.parse(Product.APP, raw, listOf("arm64-v8a", "armeabi-v7a"))

    "compare version numbers numerically and reject non-release tags" {
        Release.newer("1.0.10", "1.0.9") shouldBe true
        Release.newer("1.1.0", "1.0.99") shouldBe true
        Release.newer("1.1.0", "1.1.0-debug") shouldBe false
        Release.newer("1.0.10", "2.0.0") shouldBe false
        Release.newer("1.0.9", "1.0.9") shouldBe false
        shouldThrow<IllegalArgumentException> { Release.newer("1.2.0-beta", "1.0.0") }
    }

    "select the exact ABI and the separate universal plugin" {
        val result = parse(release)
        result.url.endsWith("/$arm") shouldBe true
        result.digest shouldBe digest
        result.size shouldBe 18000L
        Release.parse(Product.APP, release, listOf("x86_64", "arm64-v8a")).url.endsWith("/$x86") shouldBe true
        val latex = Release.parse(Product.LATEX, metadata(asset(plugin, "xrime-latex")), emptyList())
        latex.url.endsWith("/$plugin") shouldBe true
        shouldThrow<Exception> { Release.parse(Product.APP, release, listOf("x86")) }
    }

    "reject ambiguous, incomplete, oversized or mismatched assets and previews" {
        listOf(
            metadata(asset(x86)),
            metadata(asset(arm), asset(arm)),
            release.replace("uploaded", "open"),
            release.replace("18000", "999999999"),
            release.replace("18000", "0"),
            release.replace(digest, "xyz"),
            release.replace("/X2M7/", "/other/"),
            release.replace("/download/v1", "/download/v2"),
            release.replace("draft\":false", "draft\":true"),
            release.replace("prerelease\":false", "prerelease\":true"),
            release.replace("1.0.10", "1.0.10-rc1"),
        ).forEach { bad -> shouldThrow<Exception> { parse(bad) } }
    }

    "restrict every redirect to the HTTPS GitHub endpoints used for releases" {
        Release.trustedUrl(Product.APP.latest) shouldBe true
        Release.trustedUrl("https://release-assets.githubusercontent.com/a?b=c") shouldBe true
        listOf(
            "http://github.com/file",
            "https://github.com.other.test/file",
            "https://other.test@github.com/file",
            "https://github.com@other.test/file",
            "https://github.com:444/file",
            "file:///tmp/file",
        ).forEach { Release.trustedUrl(it) shouldBe false }
    }
})
