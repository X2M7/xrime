/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.ime.keyboard

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class T9SymbolSwipeTest :
    StringSpec({
        val first = T9SymbolPage()
        fun gesture(page: T9SymbolPage = first) = T9SymbolSwipe(90f, 100f, 8f, 100f, page)

        "tap jitter and horizontal movement leave the key in control" {
            val swipe = gesture()
            swipe.move(90f, 108f)
            swipe.move(130f, 140f)
            swipe.move(150f, 60f)
            swipe.captured shouldBe false
            swipe.target(0f) shouldBe first
        }

        "a drag follows the finger continuously and settles one row at a time" {
            val swipe = gesture()
            swipe.move(90f, 67f)
            swipe.captured shouldBe true
            swipe.position shouldBe 0.25f
            swipe.target(0f) shouldBe first
            swipe.move(90f, 17f)
            swipe.position shouldBe 0.75f
            swipe.target(0f).firstRow shouldBe 1
            // Once captured, horizontal drift does not reset the vertical position.
            swipe.move(400f, -83f)
            swipe.position shouldBe 1.75f
            swipe.target(0f).firstRow shouldBe 2
            swipe.move(90f, 100f)
            swipe.target(0f) shouldBe first
        }

        "reversing a fast drag back to the touch origin stops on the original row" {
            val page = first.step(1)
            val swipe = T9SymbolSwipe(90f, 100f, 16f, 120f, page)
            swipe.move(90f, -36f)
            swipe.position shouldBe 4f
            swipe.move(90f, 100f)
            swipe.position shouldBe 3f
            swipe.target(1200f) shouldBe page
        }

        "dragging back from the end responds without retracing the overscroll" {
            val swipe = gesture(first.copy(firstRow = 8))
            swipe.move(90f, -108f)
            swipe.position shouldBe 9f
            swipe.move(90f, -83f)
            swipe.position shouldBe 8.75f
        }

        "either initial direction reveals every row without rearranging a page" {
            for (direction in listOf(-1, 1)) {
                val swipe = gesture()
                val rows = mutableSetOf<List<String>>()
                for (step in 0..T9SymbolPage.lastStart) {
                    swipe.move(90f, 100f + direction * (8f + step * 100f))
                    val page = swipe.target(0f)
                    page.firstRow shouldBe step
                    page.hasPrevious shouldBe (step != 0)
                    page.hasNext shouldBe (step != T9SymbolPage.lastStart)
                    page.toggle().firstRow shouldBe step
                    page.toggle().toggle() shouldBe page
                    rows += page.symbols.chunked(6)
                    if (step % 3 == 0) {
                        page.symbols shouldBe first.step(step / 3).symbols
                        page.toggle().symbols shouldBe first.toggle().step(step / 3).symbols
                    }
                }
                rows.size shouldBe 12
                swipe.move(90f, 100f + direction * 2000f)
                swipe.target(direction * 1500f).hasNext shouldBe false
                val back = gesture(swipe.target(0f))
                back.move(90f, 100f - direction * 108f)
                back.target(0f).firstRow shouldBe T9SymbolPage.lastStart - 1
            }
        }

        "a fast flick coasts a bounded distance while a cancelled drag never enters a key" {
            val swipe = gesture(first.step(1))
            swipe.move(90f, 52f)
            swipe.target(0f).firstRow shouldBe 3
            swipe.target(-1000f).firstRow shouldBe 4
            swipe.target(-100000f).firstRow shouldBe 5
            swipe.cancel()
            swipe.move(90f, -600f)
            swipe.captured shouldBe true
            swipe.target(2000f) shouldBe first.step(1)
        }

        "catching an animation never jumps back to its original page" {
            val swipe = T9SymbolSwipe(90f, 100f, 8f, 100f, first, 1.25f, interrupted = true)
            swipe.captured shouldBe true
            swipe.position shouldBe 1.25f
            swipe.target(0f).firstRow shouldBe 1
            swipe.move(90f, 42f)
            swipe.position shouldBe 1.75f
            swipe.target(0f).firstRow shouldBe 2
        }
    })
