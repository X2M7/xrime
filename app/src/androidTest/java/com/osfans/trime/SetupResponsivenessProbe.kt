// SPDX-License-Identifier: GPL-3.0-or-later
package com.osfans.trime

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.widget.Button
import androidx.appcompat.widget.Toolbar
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavController
import androidx.preference.PreferenceGroup
import androidx.preference.SwitchPreference
import com.osfans.trime.data.prefs.AppPrefs
import com.osfans.trime.latex.LatexPlugin
import com.osfans.trime.ui.main.MainActivity
import com.osfans.trime.ui.main.MainFragment
import com.osfans.trime.ui.main.NavigationRoute
import com.osfans.trime.ui.setup.SetupActivity
import com.osfans.trime.util.notificationsEnabled
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/** Repeated wizard navigation/status refresh without changing storage or user dictionaries. */
object SetupResponsivenessProbe {
    private data class MainThreadStallSample(
        val heartbeatUptimeMs: Long,
        val sampledUptimeMs: Long,
        val stage: String,
        val stackMethods: String,
    )

    private val visibleMainMenuItems =
        intArrayOf(
            R.id.action_deploy,
            R.id.action_test_input,
            R.id.action_developer,
            R.id.action_about,
        )
    private val hiddenMainMenuItems =
        intArrayOf(
            R.id.action_edit,
            R.id.action_delete,
        )

    private fun hasExpectedMainToolbarMenu(activity: MainActivity): Boolean {
        val expected = visibleMainMenuItems + hiddenMainMenuItems
        val menu = activity.findViewById<Toolbar>(R.id.toolbar)?.menu ?: return false
        if (menu.size() != expected.size) return false
        val actual = IntArray(menu.size()) { menu.getItem(it).itemId }
        return actual.toSet() == expected.toSet() &&
            actual.size == actual.toSet().size &&
            visibleMainMenuItems.all { menu.findItem(it)?.run { isVisible && isEnabled } == true } &&
            hiddenMainMenuItems.all { menu.findItem(it)?.isVisible == false }
    }

    /**
     * Android 5 also reports the Activity being destroyed to an ActivityMonitor.
     * Keep waiting until the monitor observes the live replacement created by
     * recreate(), then let the old/new lifecycle handoff finish.
     */
    private fun recreateAndAwaitReplacement(
        instrumentation: Instrumentation,
        previous: MainActivity,
    ): MainActivity {
        fun <T> main(block: () -> T): T {
            var result: Result<T>? = null
            instrumentation.runOnMainSync { result = runCatching(block) }
            return checkNotNull(result).getOrThrow()
        }
        val monitor = instrumentation.addMonitor(MainActivity::class.java.name, null, false)
        val deadline = SystemClock.uptimeMillis() + 15_000
        try {
            main { previous.recreate() }
            while (true) {
                val remaining = deadline - SystemClock.uptimeMillis()
                check(remaining > 0) { "MainActivity did not produce a live replacement" }
                val seen = monitor.waitForActivityWithTimeout(remaining) as? MainActivity
                if (seen == null) {
                    check(SystemClock.uptimeMillis() < deadline) { "MainActivity did not recreate" }
                    continue
                }
                if (seen === previous || main { seen.isDestroyed || seen.isFinishing }) continue
                while (
                    !main {
                        previous.isDestroyed &&
                            !seen.isDestroyed &&
                            !seen.isFinishing &&
                            seen.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                    }
                ) {
                    check(SystemClock.uptimeMillis() < deadline) {
                        "MainActivity replacement did not finish its lifecycle handoff"
                    }
                    SystemClock.sleep(50)
                }
                return seen
            }
        } finally {
            instrumentation.removeMonitor(monitor)
        }
    }

    private fun toolbarMenuLifecycle(instrumentation: Instrumentation): Int {
        fun <T> main(block: () -> T): T {
            var result: Result<T>? = null
            instrumentation.runOnMainSync { result = runCatching(block) }
            return checkNotNull(result).getOrThrow()
        }
        fun await(activity: MainActivity, message: String) {
            val deadline = SystemClock.uptimeMillis() + 15_000
            while (!main { hasExpectedMainToolbarMenu(activity) && activity.hasWindowFocus() }) {
                check(SystemClock.uptimeMillis() < deadline) { message }
                SystemClock.sleep(50)
            }
        }
        val requestedBefore = AppPrefs.defaultInstance().internal.notificationPermissionRequested.getValue()
        fun checkSettings(activity: MainActivity) {
            instrumentation.waitForIdleSync()
            main {
                check(activity.hasWindowFocus()) { "A launch dialog obscured settings" }
                check(AppPrefs.defaultInstance().internal.notificationPermissionRequested.getValue() == requestedBefore)
                val host = checkNotNull(activity.supportFragmentManager.findFragmentById(R.id.nav_host_fragment))
                val page = host.childFragmentManager.fragments.filterIsInstance<MainFragment>().single { it.isResumed }
                val root = checkNotNull(page.preferenceScreen)
                val notifications = checkNotNull(root.findPreference<SwitchPreference>(AppPrefs.General.NOTIFICATIONS))
                check(notifications.isEnabled && notifications.isChecked == notificationsEnabled(activity))
                val categories = (0 until root.preferenceCount).map { root.getPreference(it) as PreferenceGroup }
                val rows = categories.flatMap { group -> (0 until group.preferenceCount).map(group::getPreference) }
                val plugin = rows.single { it.title == page.getString(R.string.latex_plugin_title) } as SwitchPreference
                check(plugin.isChecked == LatexPlugin.available(activity))
                check(plugin.summary == page.getString(R.string.latex_plugin_summary))
                check(rows.last().title == page.getString(R.string.settings_check_updates))
            }
        }
        var checks = 0
        fun passed(name: String) {
            checks++
            instrumentation.sendStatus(0, Bundle().apply { putString("stream", "PASS toolbar $checks: $name\n") })
        }
        val activities = mutableListOf<Activity>()
        try {
            val first = (
                instrumentation.startActivitySync(
                    Intent(instrumentation.targetContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                ) as MainActivity
                ).also { activities += it }
            await(first, "Toolbar menu was not installed after the first pre-draw and focus handoff")
            passed("first launch installs one correctly configured menu")
            checkSettings(first)
            passed("settings show plugin and notification switches and an update entry without a startup prompt")

            val recreated = recreateAndAwaitReplacement(instrumentation, first).also { activities += it }
            check(recreated !== first)
            await(recreated, "Recreated Activity did not install one correctly configured menu")
            passed("recreation preserves one correctly configured menu")
            checkSettings(recreated)
            passed("recreation keeps switch states and focus without requesting permissions")
            return checks
        } finally {
            main { activities.asReversed().forEach { if (!it.isFinishing && !it.isDestroyed) it.finish() } }
            val deadline = SystemClock.uptimeMillis() + 15_000
            while (!main { activities.all { it.isDestroyed } }) {
                check(SystemClock.uptimeMillis() < deadline) { "Toolbar test Activity cleanup did not finish" }
                SystemClock.sleep(50)
            }
        }
    }

    private fun actionRunRestoration(instrumentation: Instrumentation): Int {
        fun <T> main(block: () -> T): T {
            var result: Result<T>? = null
            instrumentation.runOnMainSync { result = runCatching(block) }
            return checkNotNull(result).getOrThrow()
        }
        fun await(message: String, condition: () -> Boolean) {
            val deadline = SystemClock.uptimeMillis() + 15_000
            while (!condition()) {
                check(SystemClock.uptimeMillis() < deadline) { message }
                SystemClock.sleep(50)
            }
        }
        val controllerField = MainActivity::class.java.getDeclaredField("navController").apply { isAccessible = true }
        fun controller(activity: MainActivity): NavController? = runCatching { controllerField.get(activity) as? NavController }.getOrNull()
        fun awaitRoute(activity: MainActivity, route: String, message: String) {
            await(message) { main { controller(activity)?.currentDestination?.route == route } }
        }
        fun awaitOwnerWindowFocused(activity: MainActivity, message: String) {
            await(message) {
                main {
                    !activity.isDestroyed &&
                        !activity.isFinishing &&
                        activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
                        activity.hasWindowFocus()
                }
            }
        }
        val activities = mutableListOf<Activity>()
        try {
            val command =
                Intent(instrumentation.targetContext, MainActivity::class.java)
                    .setAction(Intent.ACTION_RUN)
                    .putExtra(MainActivity.EXTRA_SETTINGS_ROUTE, NavigationRoute.About)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val first = (instrumentation.startActivitySync(command) as MainActivity).also { activities += it }
            awaitRoute(first, NavigationRoute.About.path, "ACTION_RUN did not reach the requested destination")
            main {
                check(first.intent.action == null && !first.intent.hasExtra(MainActivity.EXTRA_SETTINGS_ROUTE)) {
                    "MainActivity retained a consumed ACTION_RUN command"
                }
                val nav = checkNotNull(controller(first))
                nav.popBackStack(NavigationRoute.Main.path, false)
                nav.navigate(NavigationRoute.Developer.path)
            }
            awaitRoute(first, NavigationRoute.Developer.path, "Could not leave the direct destination")

            val recreated = recreateAndAwaitReplacement(instrumentation, first).also { activities += it }
            check(recreated !== first)
            awaitRoute(
                recreated,
                NavigationRoute.Developer.path,
                "Recreation replayed ACTION_RUN or lost the restored non-default destination",
            )
            main {
                check(recreated.intent.action == null && !recreated.intent.hasExtra(MainActivity.EXTRA_SETTINGS_ROUTE))
            }
            instrumentation.waitForIdleSync()
            awaitOwnerWindowFocused(recreated, "ACTION_RUN recreation did not finish its focus handoff")

            // MainActivity is singleTask. A command sent while it is alive must
            // be consumed through onNewIntent without becoming persistent state.
            val warmCommand =
                Intent(instrumentation.targetContext, MainActivity::class.java)
                    .setAction(Intent.ACTION_RUN)
                    .putExtra(MainActivity.EXTRA_SETTINGS_ROUTE, NavigationRoute.About)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            instrumentation.targetContext.startActivity(warmCommand)
            awaitRoute(recreated, NavigationRoute.About.path, "Warm ACTION_RUN did not reach the existing MainActivity")
            main {
                check(recreated.intent.action == null && !recreated.intent.hasExtra(MainActivity.EXTRA_SETTINGS_ROUTE)) {
                    "MainActivity retained a warm ACTION_RUN command"
                }
                val nav = checkNotNull(controller(recreated))
                nav.popBackStack(NavigationRoute.Main.path, false)
                nav.navigate(NavigationRoute.General.path)
            }
            awaitRoute(recreated, NavigationRoute.General.path, "Could not leave the warm direct destination")

            val warmRecreated = recreateAndAwaitReplacement(instrumentation, recreated).also { activities += it }
            check(warmRecreated !== recreated)
            awaitRoute(
                warmRecreated,
                NavigationRoute.General.path,
                "Warm recreation replayed ACTION_RUN or lost the restored non-default destination",
            )
            main {
                check(warmRecreated.intent.action == null && !warmRecreated.intent.hasExtra(MainActivity.EXTRA_SETTINGS_ROUTE))
            }
            instrumentation.sendStatus(
                0,
                Bundle().apply {
                    putString(
                        "stream",
                        "PASS: cold and warm ACTION_RUN commands are consumed and preserve later destinations across recreation\n",
                    )
                },
            )
            return 2
        } finally {
            main { activities.asReversed().forEach { if (!it.isFinishing && !it.isDestroyed) it.finish() } }
            await("ACTION_RUN test Activity cleanup did not finish") { main { activities.all { it.isDestroyed } } }
        }
    }

    fun run(instrumentation: Instrumentation) {
        val handler = Handler(Looper.getMainLooper())
        val ticks = AtomicInteger()
        val maxGap = AtomicLong()
        val stage = AtomicReference("wizard-launch")
        val maxGapStage = AtomicReference("wizard-launch")
        val maxGapStartUptime = AtomicLong(-1)
        val maxGapEndUptime = AtomicLong(-1)
        val maxGapStartElapsed = AtomicLong(-1)
        val maxGapEndElapsed = AtomicLong(-1)
        var previousUptime = SystemClock.uptimeMillis()
        var previousElapsed = SystemClock.elapsedRealtime()
        var previousStage = stage.get()
        val lastHeartbeatUptime = AtomicLong(previousUptime)
        val heartbeatActive = AtomicBoolean(true)
        val heartbeat = object : Runnable {
            override fun run() {
                if (!heartbeatActive.get()) return
                val nowUptime = SystemClock.uptimeMillis()
                val nowElapsed = SystemClock.elapsedRealtime()
                val currentStage = stage.get()
                val gap = nowUptime - previousUptime
                if (gap > maxGap.get()) {
                    maxGap.set(gap)
                    maxGapStartUptime.set(previousUptime)
                    maxGapEndUptime.set(nowUptime)
                    maxGapStartElapsed.set(previousElapsed)
                    maxGapEndElapsed.set(nowElapsed)
                    maxGapStage.set(if (previousStage == currentStage) currentStage else "$previousStage->$currentStage")
                }
                previousUptime = nowUptime
                previousElapsed = nowElapsed
                previousStage = currentStage
                lastHeartbeatUptime.set(nowUptime)
                ticks.incrementAndGet()
                if (heartbeatActive.get()) handler.postDelayed(this, 50)
            }
        }
        val sampling = AtomicBoolean(true)
        val stallSamples = mutableListOf<MainThreadStallSample>()
        val mainThread = Looper.getMainLooper().thread
        val sampler = Thread({
            var sampledHeartbeatUptime = -1L
            while (sampling.get()) {
                val heartbeatUptime = lastHeartbeatUptime.get()
                val nowUptime = SystemClock.uptimeMillis()
                if (nowUptime - heartbeatUptime >= 2_000 && sampledHeartbeatUptime != heartbeatUptime) {
                    val methods = mainThread.stackTrace.take(32).joinToString(" > ") { "${it.className}.${it.methodName}" }
                    synchronized(stallSamples) {
                        if (stallSamples.size == 32) stallSamples.removeAt(0)
                        stallSamples.add(MainThreadStallSample(heartbeatUptime, nowUptime, stage.get(), methods))
                    }
                    sampledHeartbeatUptime = heartbeatUptime
                }
                try {
                    Thread.sleep(100)
                } catch (_: InterruptedException) {
                    break
                }
            }
        }, "setup-main-stall-sampler").apply { isDaemon = true }
        val result = Bundle()
        var activity: SetupActivity? = null
        var clicks = 0
        var toolbarChecks = 0
        var actionRunChecks = 0
        var passed = false
        try {
            check(Build.HARDWARE in setOf("ranchu", "goldfish"))
            handler.post(heartbeat)
            sampler.start()
            val intent = Intent(instrumentation.targetContext, SetupActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            activity = instrumentation.startActivitySync(intent) as SetupActivity
            val wizard = activity
            // IO refreshes may coalesce, but must never block navigation or the looper.
            stage.set("wizard-navigation")
            repeat(30) { index ->
                instrumentation.runOnMainSync {
                    repeat(10) { wizard.refreshCurrentFragment() }
                    val id = if (index % 2 == 0) R.id.next_button else R.id.prev_button
                    wizard.findViewById<Button>(id)?.let {
                        // The same footer control also applies the layout and finishes setup.
                        val navigation = id == R.id.prev_button || it.text == wizard.getString(R.string.setup__next)
                        if (it.isShown && it.isEnabled && navigation) {
                            it.performClick()
                            clicks++
                        }
                    }
                }
                SystemClock.sleep(100)
            }
            instrumentation.runOnMainSync { wizard.finish() }
            SystemClock.sleep(200)
            stage.set("ACTION_RUN")
            actionRunChecks = actionRunRestoration(instrumentation)
            stage.set("toolbar and notification switch")
            toolbarChecks = toolbarMenuLifecycle(instrumentation)
            check(ticks.get() >= 20) { "Main looper did not progress" }
            check(clicks >= 5) { "Wizard navigation was not exercised: $clicks clicks" }
            check(maxGap.get() < 4000) { "Wizard blocked main for ${maxGap.get()} ms" }
            passed = true
            result.putString("stream", "PASS: setup launch, 300 refresh requests, $clicks navigation clicks and pause; $actionRunChecks ACTION_RUN restoration check; $toolbarChecks toolbar and settings checks; ticks=${ticks.get()}, maximum gap=${maxGap.get()} ms\n")
        } catch (error: Throwable) {
            result.putString("stream", "FAIL: ${error.stackTraceToString()}\n")
        } finally {
            heartbeatActive.set(false)
            handler.removeCallbacks(heartbeat)
            sampling.set(false)
            sampler.interrupt()
            if (sampler.isAlive) sampler.join(1_000)
            activity?.let { instrumentation.runOnMainSync { if (!it.isFinishing) it.finish() } }
        }
        result.putBoolean("passed", passed)
        result.putLong("max_main_gap_ms", maxGap.get())
        result.putLong("max_main_gap_start_uptime_ms", maxGapStartUptime.get())
        result.putLong("max_main_gap_end_uptime_ms", maxGapEndUptime.get())
        result.putLong("max_main_gap_start_elapsed_realtime_ms", maxGapStartElapsed.get())
        result.putLong("max_main_gap_end_elapsed_realtime_ms", maxGapEndElapsed.get())
        result.putString("max_main_gap_stage", maxGapStage.get())
        val samples = synchronized(stallSamples) { stallSamples.toList() }
        val sample = samples.lastOrNull { it.heartbeatUptimeMs == maxGapStartUptime.get() }
            ?: samples.maxByOrNull { it.sampledUptimeMs - it.heartbeatUptimeMs }
        result.putInt("main_stall_sample_count", samples.size)
        result.putLong("main_stall_sample_uptime_ms", sample?.sampledUptimeMs ?: -1)
        result.putString("main_stall_sample_stage", sample?.stage ?: "")
        result.putString("main_stall_stack_methods", sample?.stackMethods ?: "")
        result.putInt("main_ticks", ticks.get())
        result.putInt("toolbar_menu_checks", toolbarChecks)
        result.putInt("action_run_checks", actionRunChecks)
        instrumentation.finish(if (passed) Activity.RESULT_OK else Activity.RESULT_CANCELED, result)
    }
}
