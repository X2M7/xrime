// SPDX-License-Identifier: GPL-3.0-or-later
package com.osfans.trime.ui.main.settings

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class NotificationSettingTest : StringSpec({
    "disabling never requests a permission or opens system settings" {
        for (allowed in listOf(false, true)) {
            NotificationAction.decide(false, allowed, !allowed, false, false) shouldBe NotificationAction.DISABLE
        }
    }

    "re-enabling when Android permits notifications takes effect immediately" {
        NotificationAction.decide(true, true, false, true, false) shouldBe NotificationAction.ENABLE
    }

    "ask the OS on the first explicit attempt and when it permits retries" {
        NotificationAction.decide(true, false, true, false, false) shouldBe NotificationAction.ASK
        NotificationAction.decide(true, false, true, true, true) shouldBe NotificationAction.ASK
    }

    "use system settings when the OS has blocked permission prompts or there is no runtime permission" {
        NotificationAction.decide(true, false, true, true, false) shouldBe NotificationAction.SETTINGS
        NotificationAction.decide(true, false, false, false, false) shouldBe NotificationAction.SETTINGS
    }
})
