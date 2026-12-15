/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.ime.switches

import com.osfans.trime.R
import com.osfans.trime.core.RimeApi
import com.osfans.trime.core.RimeSchema
import com.osfans.trime.daemon.RimeSession
import com.osfans.trime.ime.switches.SwitchOptionEntry.Static.Type
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.runBlocking
import java.lang.reflect.Proxy

private fun cachedSession(options: Map<String, Boolean>): RimeSession {
    val api = Proxy.newProxyInstance(RimeApi::class.java.classLoader, arrayOf(RimeApi::class.java)) { _, method, args ->
        check(method.name == "getRuntimeOptionCached") { "UI tried to call engine API: ${method.name}" }
        options[args[0] as String] ?: false
    } as RimeApi
    return object : RimeSession {
        override fun <T> run(block: suspend RimeApi.() -> T): T = runBlocking { block(api) }
        override suspend fun <T> runOnReady(block: suspend RimeApi.() -> T): T = error("Must not wait for engine")
        override fun runIfReady(block: suspend RimeApi.() -> Unit): Unit = error("Must not query engine")
        override val lifecycleScope: CoroutineScope get() = error("No asynchronous query needed")
    }
}

class SwitchOptionEntryTest :
    StringSpec({
        "the options grid opens keyboard colors in slot three and reserves the palette icon for it" {
            Type.entries.toList() shouldBe listOf(Type.ThemeList, Type.SchemaList, Type.ColorList, Type.Keyboard, Type.Privacy)
            Type.ColorList.titleRes shouldBe R.string.keyboard_colors
            Type.ColorList.iconRes shouldBe R.drawable.ic_baseline_color_lens_24
            Type.ThemeList.titleRes shouldBe R.string.theme
            Type.ThemeList.iconRes shouldBe R.drawable.ic_baseline_tune_24
        }

        "the built-in script toggle uses localized names without replacing custom switch labels" {
            for (name in listOf("simplification", "zh_simp")) {
                val switch = RimeSchema.Switch(name = name, states = listOf("漢字", "汉字"))
                val simplified = cachedSession(mapOf(name to true))
                val traditional = cachedSession(mapOf(name to false))
                SwitchOptionEntry.fromSwitch(simplified, switch, "繁体" to "简体")?.label shouldBe "简体 → 繁体"
                SwitchOptionEntry.fromSwitch(traditional, switch, "繁體" to "簡體")?.label shouldBe "繁體 → 簡體"
                val custom = RimeSchema.Switch(name = name, states = listOf("A", "B"))
                SwitchOptionEntry.fromSwitch(traditional, custom, "繁體" to "簡體")?.label shouldBe "A → B"
            }
        }

        "binary switch label uses the cached state" {
            val switch = RimeSchema.Switch(name = "ascii_mode", states = listOf("Chinese", "English"))
            val entry = SwitchOptionEntry.fromSwitch(cachedSession(mapOf("ascii_mode" to true)), switch)
            entry?.label shouldBe "English → Chinese"
        }

        "option groups use the active cached member" {
            val switch = RimeSchema.Switch(options = listOf("one", "two"), states = listOf("First", "Second"))
            SwitchOptionEntry.fromSwitch(cachedSession(mapOf("two" to true)), switch)?.label shouldBe "Second"
        }

        "missing cached members safely default to the first state" {
            val switch = RimeSchema.Switch(options = listOf("one", "two"), states = listOf("First", "Second"))
            SwitchOptionEntry.fromSwitch(cachedSession(emptyMap()), switch)?.label shouldBe "First"
        }

        "invalid switch shapes do not query engine" {
            val switch = RimeSchema.Switch(name = "bad", states = listOf("Only"))
            SwitchOptionEntry.fromSwitch(cachedSession(emptyMap()), switch) shouldBe null
        }
    })
