/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.ime.keyboard

import com.osfans.trime.ime.keyboard.FullPinyinTap.Letter
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class FullPinyinTapTest :
    StringSpec({
        fun grid(slop: Int = 8) = FullPinyinTap(
            listOf(
                Letter(10, 0, 0, 40, 50),
                Letter(11, 40, 0, 40, 50),
                Letter(12, 80, 0, 40, 50),
                Letter(20, 20, 50, 40, 50),
                Letter(21, 60, 50, 40, 50),
            ),
            horizontalGap = 6,
            verticalGap = 10,
            touchSlop = slop,
        )

        "a steady finger crossing a shared gap corrects only the pressed letter" {
            val tap = grid()
            tap.begin(39f, 25f)
            tap.sample(55f, 25f, 15)
            tap.targetIndex(10) shouldBe 10
            tap.release(60f, 25f, 35)
            tap.targetIndex(10) shouldBe 11
            tap.targetIndex(12) shouldBe 12
            tap.begin(41f, 25f)
            tap.sample(25f, 25f, 60)
            tap.release(20f, 25f, 100)
            tap.targetIndex(11) shouldBe 10
        }

        "staggered rows use the physical overlap in both directions" {
            val tap = grid()
            tap.begin(32f, 49f)
            tap.sample(34f, 71f, 10)
            tap.release(37f, 74f, 40)
            tap.targetIndex(10) shouldBe 20
            tap.begin(52f, 52f)
            tap.sample(55f, 27f, 70)
            tap.release(59f, 25f, 110)
            tap.targetIndex(20) shouldBe 11
        }

        "unambiguous presses, corners, gaps without a neighboring letter and split layouts stay put" {
            for ((x, y) in listOf(35f to 25f, 39f to 48f, 1f to 25f)) {
                val tap = grid()
                tap.begin(x, y)
                tap.sample(55f, 25f, 10)
                tap.release(55f, 25f, 50)
                tap.targetIndex(10) shouldBe 10
            }
            val split = FullPinyinTap(listOf(Letter(0, 0, 0, 40, 50), Letter(1, 41, 0, 40, 50)), 6, 10, 8)
            split.begin(39f, 25f)
            split.sample(57f, 25f, 10)
            split.release(60f, 25f, 50)
            split.targetIndex(0) shouldBe 0
        }

        "lift drift, wobble, a brief crossing and an interrupted dwell do not switch letters" {
            val tap = grid()
            tap.begin(39f, 25f)
            tap.release(58f, 25f, 80)
            tap.targetIndex(10) shouldBe 10
            for (x in listOf(41f, 48f, 55f)) {
                tap.begin(39f, 25f)
                tap.sample(x, 25f, 10)
                tap.release(x, 25f, if (x == 55f) 29 else 80)
                tap.targetIndex(10) shouldBe 10
            }
            tap.begin(39f, 25f)
            tap.sample(55f, 25f, 10)
            tap.sample(43f, 25f, 40)
            tap.release(56f, 25f, 80)
            tap.targetIndex(10) shouldBe 10
        }

        "platform slop, a large excursion or cancellation prevent a correction" {
            val tap = grid(slop = 16)
            tap.begin(39f, 25f)
            tap.sample(53f, 25f, 10)
            tap.release(53f, 25f, 40)
            tap.targetIndex(10) shouldBe 10
            for (cancel in listOf(false, true)) {
                tap.begin(39f, 25f)
                if (cancel) tap.cancel() else tap.sample(95f, 25f, 5)
                tap.sample(60f, 25f, 10)
                tap.release(60f, 25f, 50)
                tap.targetIndex(10) shouldBe 10
            }
        }
    })
