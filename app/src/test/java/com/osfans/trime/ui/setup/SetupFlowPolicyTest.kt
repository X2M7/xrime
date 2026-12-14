/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.ui.setup

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class SetupFlowPolicyTest :
    StringSpec({
        "an upgrade does not require repeating the new wizard steps" {
            needsInputSetup(false, false, false, false) shouldBe false
        }

        "a fresh install needs input choice after system IME steps finish" {
            needsInputSetup(false, true, false, false) shouldBe true
        }

        "an interrupted input choice resumes until confirmed, without requiring a trial" {
            needsInputSetup(true, false, false, false) shouldBe true
            needsInputSetup(true, false, true, false) shouldBe false
        }

        "explicitly skipping input choice does not open the wizard again" {
            needsInputSetup(true, true, false, true) shouldBe false
        }
    })
