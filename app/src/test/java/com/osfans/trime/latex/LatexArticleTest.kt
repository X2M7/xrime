/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.latex

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class LatexArticleTest : StringSpec({
    "only an explicit request sends an article, even after one successful preview" {
        val draft = LatexInput()
        draft.insert("中文")
        draft.shouldRender(explicit = true) shouldBe false
        draft.choose(LatexInput.Mode.ARTICLE)
        draft.shouldRender(explicit = false) shouldBe false
        draft.shouldRender(explicit = true) shouldBe true
        draft.insert("\n\n更多内容")
        draft.shouldRender(explicit = false) shouldBe false
        shouldThrow<IllegalStateException> { draft.choose(LatexInput.Mode.FORMULA) }
        draft.article shouldBe true
    }
    "article paste preserves math delimiters, blank lines and literal braces" {
        val draft = LatexInput()
        draft.choose(LatexInput.Mode.ARTICLE)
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
        draft.choose(LatexInput.Mode.ARTICLE)
        draft.insert("片段".repeat(2048)) shouldBe true
        draft.move(6)
        draft.insert("越界") shouldBe false
        draft.cursor shouldBe 6
        draft.text shouldBe "片段".repeat(2048)
    }
    "formula mode remains live, limited and single line" {
        val draft = LatexInput()
        draft.choose(LatexInput.Mode.FORMULA)
        draft.insert("\n") shouldBe false
        draft.insert("x".repeat(512)) shouldBe true
        draft.insert("+") shouldBe false
        draft.shouldRender(explicit = false) shouldBe true
    }
})
