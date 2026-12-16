/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.latex

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class LatexImageStoreTest : StringSpec({
    // The renderer performs the decode. This store only checks the PNG signature and size.
    fun png() = byteArrayOf(-119, 80, 78, 71, 13, 10, 26, 10, 1)

    "inline grants are bound to the editor uid and cannot be redirected or modified" {
        val store = LatexImageStore { 0L }
        val bytes = png()
        val token = checkNotNull(store.issue(bytes, 1234))
        bytes.fill(0)
        store.lookup(token, 1234)?.toList() shouldBe png().toList()
        store.lookup(token, 1235) shouldBe null
        store.lookup("../$token", 1234) shouldBe null
        store.lookup("$token/extra", 1234) shouldBe null
    }

    "revocation affects one delivery only and expiry is checked on every access" {
        var now = 100L
        val store = LatexImageStore { now }
        val insert = checkNotNull(store.issue(png(), 1234))
        val share = checkNotNull(store.issue(png(), null))
        store.revoke(insert)
        store.lookup(insert, 1234) shouldBe null
        now += LatexImageStore.LIFETIME_MS - 1
        store.lookup(share, 1235)?.toList() shouldBe png().toList()
        now++
        store.lookup(share, 1235) shouldBe null
    }

    "reject empty, malformed and oversized images and invalid target uids" {
        val store = LatexImageStore { 1L }
        store.issue(byteArrayOf(), 1234) shouldBe null
        store.issue(ByteArray(24), 1234) shouldBe null
        store.issue(png().copyOf(LatexImageStore.MAX_PNG_BYTES + 1), 1234) shouldBe null
        store.issue(png(), 0) shouldBe null
    }

    "memory stays bounded without evicting active grants" {
        var now = 0L
        val store = LatexImageStore { now }
        val max = png().copyOf(LatexImageStore.MAX_PNG_BYTES)
        val first = checkNotNull(store.issue(max, 1234))
        repeat(3) { checkNotNull(store.issue(max, 1234)) }
        store.issue(png(), 1234) shouldBe null
        store.lookup(first, 1234)?.size shouldBe max.size
        now += LatexImageStore.LIFETIME_MS
        checkNotNull(store.issue(png(), 1234))
        store.lookup(first, 1234) shouldBe null
    }

    "many tiny images have distinct tokens and cannot exhaust the grant table" {
        val store = LatexImageStore { 1L }
        val tokens = List(64) { checkNotNull(store.issue(png(), 1234)) }
        tokens.toSet().size shouldBe tokens.size
        store.issue(png(), 1234) shouldBe null
        store.revoke(tokens.first())
        checkNotNull(store.issue(png(), 1234))
        store.lookup(tokens.first(), 1234) shouldBe null
    }
})
