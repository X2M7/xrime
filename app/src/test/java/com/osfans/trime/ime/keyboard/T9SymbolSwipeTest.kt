/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.ime.keyboard

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class T9SymbolSwipeTest :
    StringSpec({
        fun gesture() = T9SymbolSwipe(90f, 100f, 8f)

        "tap jitter and horizontal movement leave the key in control" {
            val swipe = gesture()
            swipe.move(90f, 108f)
            swipe.move(130f, 140f)
            swipe.move(150f, 60f)
            swipe.captured shouldBe false
            swipe.direction() shouldBe 0
        }

        "a short drag or a batched excursion back to the start cancels the tap without paging" {
            val swipe = gesture()
            swipe.move(90f, 115f)
            swipe.captured shouldBe true
            swipe.direction() shouldBe 0
            swipe.move(90f, 180f)
            swipe.move(90f, 100f)
            swipe.captured shouldBe true
            swipe.direction() shouldBe 0
        }

        "a single flick or a long drag advances just one page with either scroll direction" {
            for (direction in listOf(-1, 1)) {
                val swipe = gesture()
                swipe.move(96f, 100f + direction * 24f)
                swipe.captured shouldBe true
                val first = T9SymbolPage()
                val next = first.swipe(direction)
                next.index shouldBe 1
                next.swipe(-direction).index shouldBe 0
                val third = next.toggle().swipe(direction)
                third.index shouldBe 2
                val last = third.step(100)
                last.swipe(direction) shouldBe last
                last.swipe(-direction).index shouldBe last.index - 1
                swipe.direction() shouldBe direction
                swipe.move(110f, 100f + direction * 480f)
                swipe.direction() shouldBe direction
            }
        }

        "a second pointer cancels the key and any later page turn until lift" {
            val swipe = gesture()
            swipe.cancel()
            swipe.move(90f, 160f)
            swipe.captured shouldBe true
            swipe.direction() shouldBe 0
        }
    })
