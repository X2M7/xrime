/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.data.soundeffect

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class SoundFileNameTest :
    StringSpec({
        "sound filenames use strict filesystem UTF-8 without aliasing invalid bytes" {
            val name = "敲😀.sound.yaml"
            decodeSoundFileName(name.encodeToByteArray(), legacy = false) shouldBe name
            for (legacy in listOf(true, false)) {
                decodeSoundFileName(byteArrayOf(0xff.toByte()) + ".sound.yaml".encodeToByteArray(), legacy) shouldBe null
                decodeSoundFileName("\uFFFD.sound.yaml".encodeToByteArray(), legacy) shouldBe "\uFFFD.sound.yaml"
            }
        }

        "Android 5 filenames must round trip through modified UTF-8" {
            val high = byteArrayOf(0xed.toByte(), 0xa0.toByte(), 0xbd.toByte())
            val low = byteArrayOf(0xed.toByte(), 0xb8.toByte(), 0x80.toByte())
            decodeSoundFileName(high + low, legacy = true) shouldBe "😀"
            decodeSoundFileName(high + low, legacy = false) shouldBe null
            decodeSoundFileName(high, legacy = true) shouldBe null
            decodeSoundFileName("😀".encodeToByteArray(), legacy = true) shouldBe null
            decodeSoundFileName(byteArrayOf(0xc1.toByte(), 0x81.toByte()), legacy = true) shouldBe null
        }
    })
