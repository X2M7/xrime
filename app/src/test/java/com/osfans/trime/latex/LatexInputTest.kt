/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.latex

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class LatexInputTest : StringSpec({
    "the keyboard can commit the command in pieces or in one operation" {
        val command = LatexCommand()
        command.committed("/") shouldBe false
        command.slash shouldBe true
        command.committed("la") shouldBe false
        command.committed("tex") shouldBe true
        command.pending shouldBe false
        command.committed("/latex") shouldBe true
        command.committed("/latex notes") shouldBe false
    }
    "wrong letters and editor changes discard only the trigger" {
        val command = LatexCommand()
        command.committed("/")
        command.committed("lab") shouldBe false
        command.pending shouldBe false
        command.committed("/late")
        command.reset()
        command.committed("x") shouldBe false
        command.committed("latex") shouldBe false
    }
    "verify a separate command at the actual caret, including inline pinyin" {
        listOf("/latex", " /latex", "。/latex").forEach { LatexCommand.matches(it, "/latex") shouldBe true }
        listOf(null, "/late", "a/latex", "//latex", "/latex ", "另一个输入框").forEach {
            LatexCommand.matches(it, "/latex") shouldBe false
        }
        LatexCommand.matches("/la te x", "/la te x") shouldBe true
    }
    "edit without splitting UTF-16 pairs or changing surrounding text" {
        val draft = LatexInput()
        draft.insert("a𝜋b") shouldBe true
        draft.move(2)
        draft.cursor shouldBe 1
        draft.step(1)
        draft.cursor shouldBe 3
        draft.step(-1)
        draft.cursor shouldBe 1
        draft.step(1)
        draft.backspace() shouldBe true
        draft.insert("\\frac{1}{2}") shouldBe true
        draft.text shouldBe "a\\frac{1}{2}b"
        draft.move(-10)
        draft.backspace() shouldBe false
        draft.move(100)
        draft.cursor shouldBe draft.text.length
    }
    "shortcuts place the caret inside nested delimiters and allow stepping out" {
        val draft = LatexInput()
        draft.insert("ab")
        draft.move(1)
        draft.insertPair("$$") shouldBe true
        draft.text shouldBe "a\$\$b"
        draft.cursor shouldBe 2
        draft.insert("x_")
        draft.insertPair("{}") shouldBe true
        draft.insert("i")
        draft.step(1)
        draft.insert("^2")
        draft.step(1)
        draft.insert("!")
        draft.text shouldBe "a\$x_{i}^2\$!b"
    }
    "backspace removes only an empty shortcut pair, including after edits and movement" {
        val draft = LatexInput()
        draft.insertPair("$$")
        draft.insertPair("{}")
        draft.insert("𝜋")
        draft.move(0)
        draft.insert("a")
        draft.move(5)
        draft.backspace() shouldBe true
        draft.text shouldBe "a\${}\$"
        draft.backspace() shouldBe true
        draft.text shouldBe "a\$\$"
        draft.cursor shouldBe 2
        draft.backspace() shouldBe true
        draft.text shouldBe "a"
        draft.cursor shouldBe 1
    }
    "typed and replaced delimiters remain independent" {
        val draft = LatexInput()
        draft.insert("{}")
        draft.step(-1)
        draft.backspace()
        draft.text shouldBe "}"
        draft.insertPair("{}")
        draft.step(1)
        draft.backspace()
        draft.text shouldBe "{}"
        draft.backspace()
        draft.text shouldBe "}"
    }
    "pair insertion is atomic even at the length limit" {
        val draft = LatexInput()
        draft.insertPair("{") shouldBe false
        draft.insertPair("ab") shouldBe false
        draft.insert("x".repeat(4095))
        draft.insertPair("$$") shouldBe false
        draft.cursor shouldBe 4095
        draft.text shouldBe "x".repeat(4095)
        draft.backspace()
        draft.insertPair("{}") shouldBe true
        draft.text.length shouldBe 4096
        draft.cursor shouldBe 4095
    }
    "reject oversized and control input before dispatch" {
        val draft = LatexInput()
        draft.insert("\u0000") shouldBe false
        draft.insert("x".repeat(4096)) shouldBe true
        draft.insert("+") shouldBe false
        draft.text.length shouldBe 4096
        draft.backspace() shouldBe true
        draft.insert("y") shouldBe true
    }
})
