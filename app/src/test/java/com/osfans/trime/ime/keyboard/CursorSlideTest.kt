/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.ime.keyboard

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class CursorSlideTest :
    StringSpec({
        "tap jitter, vertical travel and diagonals do not acquire the cursor" {
            val slide = CursorSlide(8f, 24f)
            slide.move(7.9f, 0f) shouldBe 0
            slide.move(9f, 30f) shouldBe 0
            slide.move(-10f, 10f) shouldBe 0
            slide.active shouldBe false
        }

        "the first step follows touch slop and further steps follow the configured distance" {
            val slide = CursorSlide(8f, 24f)
            slide.move(8f, 2f) shouldBe 1
            slide.active shouldBe true
            slide.move(31.9f, 6f) shouldBe 0
            slide.move(32f, 4f) shouldBe 1
            slide.move(80f, 4f) shouldBe 2
            slide.move(80f, 4f) shouldBe 0
        }

        "a slow drag can take over after the finger initially drifts vertically" {
            val slide = CursorSlide(8f, 24f)
            slide.move(-2f, 12f) shouldBe 0
            repeat(60) { slide.move(-6f, 11f) shouldBe 0 }
            slide.active shouldBe false
            slide.move(-12f, 11f) shouldBe -1
            slide.move(-32f, 40f) shouldBe -1
            slide.move(-56f, 60f) shouldBe -1
        }

        "a batched drag returning to the touch point still consumes the space tap" {
            val slide = CursorSlide(8f, 24f)
            val offsets = listOf(0f, -33f, -9f, 0f)
            offsets.sumOf { slide.move(it, 0f) } shouldBe 0
            slide.active shouldBe true
        }

        "sparse events and small increments cover the same distance in either direction" {
            for (direction in listOf(-1, 1)) {
                val slide = CursorSlide(8f, 24f)
                val sum = (1..65).sumOf { slide.move(it * direction.toFloat(), 0f) }
                val flick = CursorSlide(8f, 24f)
                flick.move(65f * direction, 0f) shouldBe sum
                sum shouldBe 3 * direction
            }
        }

        "reversing across a step rejects small jitter and never re-enables the space tap" {
            val slide = CursorSlide(8f, 24f)
            slide.move(-33f, 0f) shouldBe -2
            slide.move(-31f, 0f) shouldBe 0
            slide.move(-27f, 0f) shouldBe 1
            slide.move(-30f, 0f) shouldBe 0
            slide.move(0f, 0f) shouldBe 1
            slide.active shouldBe true
            slide.move(8f, 40f) shouldBe 1
            slide.move(-32f, 40f) shouldBe -3
        }

        "small configured steps do not cause a jump at activation" {
            val slide = CursorSlide(16f, 2f)
            slide.move(15f, 0f) shouldBe 0
            slide.move(16f, 0f) shouldBe 1
            slide.move(18f, 0f) shouldBe 1
            slide.move(17.8f, 0f) shouldBe 0
            slide.move(0f, 0f) shouldBe -2
        }
    })
