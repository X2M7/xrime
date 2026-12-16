/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.latex

import com.osfans.trime.latex.LatexPlugin.Installation
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class LatexPluginTest :
    StringSpec({
        fun checkRenderer(
            authority: String = "com.x2m7.xrime.latex.renderer",
            packageName: String = "com.x2m7.xrime.latex",
            permission: String? = "com.x2m7.xrime.latex.permission.RENDER",
            enabled: Boolean = true,
            exported: Boolean = true,
            sameSigner: Boolean = true,
            permissionGranted: Boolean = true,
        ) = LatexPlugin.verifyProvider(authority, packageName, permission, enabled, exported, sameSigner, permissionGranted)

        "a signed, enabled renderer with the expected read permission is usable" {
            checkRenderer() shouldBe Installation.VERIFIED
        }

        "the provider name alone does not identify the official plugin" {
            checkRenderer(packageName = "other.app") shouldBe Installation.UNAVAILABLE
            checkRenderer(authority = "other.renderer") shouldBe Installation.UNAVAILABLE
            checkRenderer(sameSigner = false) shouldBe Installation.UNAVAILABLE
        }

        "never submit to a provider without the permission contract" {
            checkRenderer(permission = null) shouldBe Installation.UNAVAILABLE
            checkRenderer(permission = "other.RENDER") shouldBe Installation.UNAVAILABLE
            checkRenderer(permissionGranted = false) shouldBe Installation.UNAVAILABLE
        }

        "inactive or internal providers cannot handle formulas" {
            checkRenderer(enabled = false) shouldBe Installation.UNAVAILABLE
            checkRenderer(exported = false) shouldBe Installation.UNAVAILABLE
        }
    })
