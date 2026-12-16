/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.latex

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class LatexArticleTest : StringSpec({
    "live rendering requires this session's opt-in and can stop and resume" {
        val draft = LatexInput()
        draft.insert("中文")
        draft.shouldRender shouldBe false
        draft.toggleLive()
        draft.shouldRender shouldBe true
        draft.insert("\n\n更多内容")
        draft.shouldRender shouldBe true
        draft.toggleLive()
        draft.insert("离线")
        draft.shouldRender shouldBe false
        draft.toggleLive()
        draft.shouldRender shouldBe true
        LatexInput().live shouldBe false
    }
    "article paste preserves math delimiters, blank lines and literal braces" {
        val draft = LatexInput()
        draft.insert("\\textbf{运动}\r\n\r\n位移为 \$vt\$。\r\\[x=vt\\]\t") shouldBe true
        draft.text shouldBe "\\textbf{运动}\n\n位移为 \$vt\$。\n\\[x=vt\\]\t"
        draft.cursor shouldBe draft.text.length
        draft.insert("\u0000") shouldBe false
        draft.insertPair("{}") shouldBe true
        draft.insert("𝜋") shouldBe true
        draft.backspace() shouldBe true
        draft.backspace() shouldBe true
        draft.text.endsWith("\\]\t") shouldBe true
    }
    "reject pasted articles over the limit as a whole" {
        val draft = LatexInput()
        draft.insert("片段".repeat(2048)) shouldBe true
        draft.move(6)
        draft.insert("越界") shouldBe false
        draft.cursor shouldBe 6
        draft.text shouldBe "片段".repeat(2048)
    }
    "space markers preserve text and cursor offsets including adjacent spaces" {
        val draft = LatexInput()
        draft.insert(" x  y\t　𝜋· ")
        draft.visibleText shouldBe "·x··y→□𝜋··"
        draft.visibleText.length shouldBe draft.cursor
        draft.text shouldBe " x  y\t　𝜋· "
        draft.move(3)
        draft.backspace()
        draft.text shouldBe " x y\t　𝜋· "
    }

    "opening live preview with only placeholders stays local" {
        val draft = LatexInput()
        draft.toggleLive()
        draft.insertPair("$$")
        draft.insert(" ")
        draft.shouldRender shouldBe false
        draft.insert("x")
        draft.shouldRender shouldBe true
    }
})
