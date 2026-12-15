/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime

import android.app.Instrumentation
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Bundle
import android.os.SystemClock
import android.util.TypedValue
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.inspector.WindowInspector
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.widget.AppCompatTextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.children
import androidx.recyclerview.widget.RecyclerView
import com.osfans.trime.core.RimeApi
import com.osfans.trime.data.prefs.AppPrefs
import com.osfans.trime.data.prefs.InputLayout
import com.osfans.trime.data.prefs.InputSetupController
import com.osfans.trime.data.prefs.InputSetupSelection
import com.osfans.trime.data.theme.ThemeManager
import com.osfans.trime.ime.bar.InputBarDelegate
import com.osfans.trime.ime.candidates.CandidateViewHolder
import com.osfans.trime.ime.composition.PreeditDelegate
import com.osfans.trime.ime.composition.T9DisambiguationView
import com.osfans.trime.ime.core.InputView
import com.osfans.trime.ime.core.TrimeInputMethodService
import com.osfans.trime.ime.keyboard.KeyView
import com.osfans.trime.ime.keyboard.KeyboardView
import com.osfans.trime.ime.keyboard.KeyboardWindow
import com.osfans.trime.ime.keyboard.T9SymbolPage
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import org.kodein.di.direct
import org.kodein.di.instance
import java.io.File

/** Runs on the current real emulator viewport. The caller also runs the unchanged T02 probe. */
class T9LayoutProbe(
    private val instrumentation: Instrumentation,
    private val service: TrimeInputMethodService,
    private val field: EditText,
) {
    private val prefs = AppPrefs.defaultInstance().keyboard
    private val shifted = "!@#$%^&*()"

    private fun <T> main(block: () -> T): T {
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) return block()
        var value: Result<T>? = null
        instrumentation.runOnMainSync { value = runCatching(block) }
        return checkNotNull(value).getOrThrow()
    }

    private fun descendants(view: View): Sequence<View> = sequence {
        yield(view)
        if (view is ViewGroup) view.children.forEach { yieldAll(descendants(it)) }
    }

    private fun input() = WindowInspector.getGlobalWindowViews().asSequence().flatMap(::descendants)
        .filterIsInstance<InputView>().first { it.isShown }

    private fun window() = input().di.direct.instance<KeyboardWindow>()

    private fun keyboard() = descendants(input()).filterIsInstance<KeyboardView>().first { it.isShown }

    private suspend fun api(block: suspend RimeApi.() -> Unit) {
        var outcome: Result<Unit>? = null
        val job = main { service.postRimeJob { outcome = runCatching { block() } } }
        job.join()
        check(!job.isCancelled) { "Engine/editor job cancelled" }
        checkNotNull(outcome) { "Editor changed before operation ran" }.getOrThrow()
        delay(150)
    }

    private suspend fun settle() {
        withTimeout(30_000) {
            while (!main { runCatching { window().currentKeyboard.isT9Layout && keyboard().width > 0 }.getOrDefault(false) }) delay(100)
        }
        delay(600)
    }

    private fun phase(text: String) = instrumentation.sendStatus(0, Bundle().apply { putString("stream", "$text\n") })

    private fun keys() = keyboard().children.filterIsInstance<KeyView>().toList()

    private fun key(code: Int): KeyView {
        val index = window().currentKeyboard.keys.indexOfFirst { it.click?.code == code }
        check(index >= 0) { "Missing key $code" }
        return keys()[index]
    }

    private fun commandKey(command: String): KeyView {
        val index = window().currentKeyboard.keys.indexOfFirst { it.click?.command == command }
        check(index >= 0) { "Missing key $command" }
        return keys()[index]
    }

    private fun punctuation(mark: String): TextView {
        val sidebar = descendants(input()).filterIsInstance<T9DisambiguationView>().single().sidebar
        return descendants(sidebar).filterIsInstance<TextView>().single { it.isShown && it.text == mark }
    }

    private fun bounds(): List<Rect> = keys().map { view ->
        val point = IntArray(2)
        view.getLocationOnScreen(point)
        Rect(point[0], point[1], point[0] + view.width, point[1] + view.height)
    }

    private fun candidateTextVisible(label: String, candidateBar: View) {
        val recycler = candidateBar.findViewById<RecyclerView>(R.id.candidate_view)
        check(recycler != null && recycler.isShown && recycler.childCount > 0) { "$label: missing visible candidates" }
        fun screenBounds(view: View): Rect {
            val point = IntArray(2)
            view.getLocationOnScreen(point)
            return Rect(point[0], point[1], point[0] + view.width, point[1] + view.height)
        }
        val viewport = Rect()
        check(recycler.getLocalVisibleRect(viewport))
        val origin = screenBounds(recycler)
        viewport.offset(origin.left, origin.top)
        var checked = 0
        for (item in recycler.children) {
            val bounds = screenBounds(item)
            if (!Rect.intersects(viewport, bounds)) continue
            // A viewport can expose part of the next horizontal candidate. Vertical
            // clipping is always a failure, including on those partial candidates.
            check(bounds.top >= viewport.top && bounds.bottom <= viewport.bottom) { "$label: candidate row clipped: $bounds in $viewport" }
            val fullyVisibleWidth = bounds.left >= viewport.left && bounds.right <= viewport.right
            val holder = recycler.getChildViewHolder(item) as CandidateViewHolder
            val labels = descendants(holder.ui.root).filterIsInstance<TextView>()
                .filter { it.isShown && it.text.isNotEmpty() }.toList()
            val expected = buildList {
                add(holder.text)
                if (AppPrefs.defaultInstance().candidates.showComments.getValue() && holder.comment.isNotEmpty()) add(holder.comment)
            }
            check(labels.map { it.text.toString() } == expected) { "$label: visible candidate labels differ from native text and comment preference: expected=$expected" }
            for (text in labels) {
                val textBounds = screenBounds(text)
                check(text.width > 0 && text.height > 0 && textBounds.top >= bounds.top && textBounds.bottom <= bounds.bottom) { "$label: candidate label ${text.text} vertically outside its row: $textBounds in $bounds" }
                if (fullyVisibleWidth) {
                    check(bounds.contains(textBounds)) { "$label: candidate label ${text.text} outside its row: $textBounds in $bounds" }
                }
                if (!Rect.intersects(viewport, textBounds)) continue
                val visible = Rect()
                val textVisible = text.getLocalVisibleRect(visible)
                // View reports content coordinates, including this TextView's scroll.
                // Compare clipping in the unscrolled viewport coordinates instead.
                visible.offset(-text.scrollX, -text.scrollY)
                check(textVisible && visible.top == 0 && visible.bottom == text.height) { "$label: candidate label ${text.text} vertically clipped: $visible of ${text.width}x${text.height}" }
                if (fullyVisibleWidth) {
                    check(visible == Rect(0, 0, text.width, text.height)) { "$label: candidate label ${text.text} clipped: $visible of ${text.width}x${text.height}" }
                }
            }
            if (fullyVisibleWidth) checked++
        }
        check(checked > 0) { "$label: no fully visible candidate checked" }
    }

    private suspend fun snapshot(label: String) {
        settle()
        val before = main {
            val boxes = bounds()
            val density = keyboard().resources.displayMetrics.density
            val display = keyboard().resources.displayMetrics
            val sidebar = descendants(input()).filterIsInstance<T9DisambiguationView>().single().sidebar
            check(sidebar.isShown && sidebar.width > 0) { "$label: missing left column" }
            check(descendants(sidebar).filterIsInstance<TextView>().count { it.isShown && it.isClickable } == 4)
            check(boxes.size == 17)
            boxes.forEach { box ->
                check(box.width() >= 48 * density - 1 && box.height() >= 48 * density - 1) { "$label: touch target $box at density $density" }
                check(box.left >= 0 && box.top >= 0 && box.right <= display.widthPixels && box.bottom <= display.heightPixels) { "$label: offscreen $box (${display.widthPixels}x${display.heightPixels})" }
            }
            boxes.forEachIndexed { i, box ->
                boxes.drop(i + 1).forEach { check(!Rect.intersects(box, it)) { "$label: overlapping keys $box $it" } }
            }
            for (row in 0..2) {
                for (column in 0..2) {
                    check(boxes[row * 4 + column].left == boxes[column].left)
                    check(boxes[row * 4 + column].top == boxes[row * 4].top)
                }
            }
            boxes
        }
        val editorBefore = main { field.text.toString() }
        api { "64426".forEach { processKey(it.code) } }
        delay(250)
        val bar = main { descendants(input()).filterIsInstance<T9DisambiguationView>().single() }
        main {
            check(bounds() == before) { "$label: candidates moved the primary keys" }
            check(!bar.isShown && bar.sidebar.isShown) { "$label: unexpected key history or missing pinyin choices" }
            check(field.text.toString() == editorBefore) { "$label: raw digits in editor" }
            check(!input().di.direct.instance<PreeditDelegate>().ui.visible) { "$label: raw digits in floating preedit" }
        }
        screenshot("$label-pending")
        api {
            val ni = t9Cached.choices.first { it.spelling == "ni" && !it.completion }
            check(t9Action(t9Cached.revision, com.osfans.trime.core.T9Action.Lock, ni.start, ni.end, ni.spelling))
        }
        check(main { bounds() } == before) { "$label: locking moved the primary keys" }
        main {
            check(bar.isShown && bar.height > 0)
            check(descendants(bar).filterIsInstance<TextView>().none { it.text.any(Char::isDigit) }) {
                "$label: raw digits next to locked syllable"
            }
            val position = IntArray(2)
            bar.getLocationOnScreen(position)
            check(position[1] >= 0 && position[1] + bar.height <= before.minOf { it.top }) { "$label: composition controls overlap the keyboard" }
            val candidate = input().di.direct.instance<InputBarDelegate>().view
            val candidatePosition = IntArray(2)
            candidate.getLocationOnScreen(candidatePosition)
            val topInset = ViewCompat.getRootWindowInsets(input())?.getInsets(WindowInsetsCompat.Type.statusBars())?.top ?: 0
            check(candidatePosition[1] >= topInset && candidatePosition[1] + candidate.height <= position[1]) { "$label: candidates overlap status or composition controls" }
            candidateTextVisible(label, candidate)
            check(!input().di.direct.instance<PreeditDelegate>().ui.visible) { "$label: duplicated floating preedit" }
            val labelView = descendants(bar).filterIsInstance<AppCompatTextView>().first()
            check(labelView.context.theme.resolveAttribute(androidx.appcompat.R.attr.windowActionBar, TypedValue(), true)) { "$label: pinyin label lacks an AppCompat theme" }
            if (bar.sidebar.width > 0) {
                bar.sidebar.getLocationOnScreen(position)
                val sidebar = Rect(position[0], position[1], position[0] + bar.sidebar.width, position[1] + bar.sidebar.height)
                before.forEach { check(!Rect.intersects(sidebar, it)) { "$label: pinyin sidebar overlaps $it" } }
                check(sidebar.left >= before[12].left && sidebar.right <= before[0].left)
                check(sidebar.top >= before[0].top && sidebar.bottom <= before[12].top)
                check(sidebar.height() >= before[0].height() * 2)
            }
        }
        screenshot(label)
        api { clearComposition() }
        check(main { bounds() } == before) { "$label: clearing candidates moved the primary keys" }
        tap(main { keys()[15] }) // 123
        api { check(getRuntimeOption("ascii_mode")) }
        main {
            check(window().currentKeyboard.isT9Number)
            check(!bar.sidebar.isShown) { "$label: spelling column obscures number keys" }
            val number = bounds()
            check(number.size == 20)
            check(number.filterIndexed { index, _ -> index !in listOf(0, 5, 10) } == before) {
                "$label: number page shifted. Before $before, after $number"
            }
            for (index in listOf(0, 5, 10)) {
                val row = number[index + 1]
                val expected = Rect(number[15].left, row.top, number[15].right, row.bottom)
                check(number[index] == expected) { "$label: misplaced punctuation key ${number[index]}" }
            }
        }
        screenshot("$label-number")
        tap(main { keys()[16] }) // 中文
        settle()
        api { check(!getRuntimeOption("ascii_mode")) }
        check(main { bounds() } == before) { "$label: returning from numbers moved the keyboard" }
        phase("PASS layout $label: pinyin and number keys aligned, no overlap or raw digits")
        tap(main { keys()[12] }) // !@#
        main {
            val boxes = bounds()
            check(window().currentKeyboard.t9SymbolPage != null && boxes.size == 26)
            check(!bar.sidebar.isShown) { "$label: spelling column obscures symbols" }
            val rows = listOf(0, 7, 14, 21)
            for ((row, start) in rows.withIndex()) {
                val reference = before[row * 4]
                val line = boxes.subList(start, rows.getOrNull(row + 1) ?: boxes.size)
                check(line.all { it.top == reference.top && it.bottom == reference.bottom && it.width() > 0 }) {
                    "$label: symbol row $row moved or collapsed"
                }
                check(line.first().left == before[12].left && line.last().right == before.last().right)
                check(line.zipWithNext().all { (left, right) -> left.right <= right.left })
                if (row < 3) check(line.map { it.left } == boxes.take(7).map { it.left })
            }
            check(boxes[23].width() > 2 * boxes[22].width()) { "$label: symbol spacebar is too narrow" }
        }
        screenshot("$label-symbols")
        tap(main { keys()[21] }) // 中文
        settle()
        check(main { bounds() == before && field.text.toString() == editorBefore })
        phase("PASS symbols $label: 18 symbols, three side controls and five bottom keys aligned with pinyin rows")
    }

    private fun screenshot(label: String) {
        instrumentation.uiAutomation.takeScreenshot()?.let { bitmap ->
            try {
                File(instrumentation.targetContext.cacheDir, "$label.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            } finally {
                bitmap.recycle()
            }
        } ?: error("Screenshot unavailable")
    }

    private fun touch(view: View, action: Int, down: Long, x: Float = view.width / 2f, y: Float = view.height / 2f) = main {
        MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, y, 0).let {
            it.source = InputDevice.SOURCE_TOUCHSCREEN
            try {
                view.dispatchTouchEvent(it)
            } finally {
                it.recycle()
            }
        }
    }

    private suspend fun reset() {
        api { clearComposition() }
        main {
            field.setText("P:")
            field.setSelection(2)
        }
        delay(200)
    }

    private suspend fun tap(view: View) {
        val down = SystemClock.uptimeMillis()
        touch(view, MotionEvent.ACTION_DOWN, down)
        touch(view, MotionEvent.ACTION_UP, down)
        api { }
    }

    private suspend fun verifySlideAfterCommit(layout: String) {
        check(main { field.text.toString() } == "P:你好") { "$layout: candidate commit failed" }
        val space = main { key(KeyEvent.KEYCODE_SPACE) }
        val down = SystemClock.uptimeMillis()
        val end = space.width / 2f - 40 * space.resources.displayMetrics.density
        touch(space, MotionEvent.ACTION_DOWN, down)
        touch(space, MotionEvent.ACTION_MOVE, down, end)
        touch(space, MotionEvent.ACTION_UP, down, end)
        api { }
        check(main { field.selectionStart < 4 && field.text.toString() == "P:你好" }) { "$layout: slide after commit failed" }
    }

    private suspend fun verifySpaceSlide(layout: String) {
        val travel = prefs.swipeTravel.getValue()
        // Replacing the whole EditText restarts the IME and leaves auxiliary pages.
        val text = main { field.text.toString().also { field.setSelection(it.length) } }
        try {
            prefs.swipeTravel.setValue(0)
            val space = main { key(KeyEvent.KEYCODE_SPACE) }
            val start = space.width / 2f
            val distance = 48 * space.resources.displayMetrics.density
            val down = SystemClock.uptimeMillis()
            touch(space, MotionEvent.ACTION_DOWN, down)
            delay(prefs.longPressTimeout.getValue().toLong() + 100)
            touch(space, MotionEvent.ACTION_MOVE, down, start - distance)
            api { }
            val left = main { field.selectionStart }
            check(left < text.length) { "$layout: long hold then left slide did not move the cursor" }
            touch(space, MotionEvent.ACTION_MOVE, down, start)
            touch(space, MotionEvent.ACTION_UP, down, start)
            api { }
            main {
                check(field.selectionStart > left && field.selectionStart == field.selectionEnd) { "$layout: failed to reverse" }
                check(field.text.toString() == text) { "$layout: space swipe changed the text" }
            }
            phase("PASS $layout: hold, slide and reverse with ordinary swipes disabled")
        } finally {
            prefs.swipeTravel.setValue(travel)
        }
    }

    // Exercise child hit-testing and parent interception with the same event path.
    private suspend fun symbolTouch(index: Int, dragTo: Int = index, flick: Boolean = false) {
        val view = main { keyboard() }
        val (x, start, end) = main {
            val from = checkNotNull(view.getChildAt(index))
            val to = checkNotNull(view.getChildAt(dragTo))
            Triple(from.left + from.width / 2f, from.top + from.height / 2f, to.top + to.height / 2f)
        }
        val down = SystemClock.uptimeMillis()
        touch(view, MotionEvent.ACTION_DOWN, down, x, start)
        if (dragTo != index && !flick) {
            touch(view, MotionEvent.ACTION_MOVE, down, x, (start + end) / 2)
            touch(view, MotionEvent.ACTION_MOVE, down, x, end)
            delay(150) // A stationary finger before lift should stop without coasting.
        }
        touch(view, MotionEvent.ACTION_UP, down, x, end)
        awaitSymbolIdle()
    }

    private suspend fun awaitSymbolIdle() {
        api { }
        withTimeout(3_000) {
            while (main { keyboard().isScrollingSymbols }) delay(16)
        }
    }

    private suspend fun symbolGestures(label: String) {
        val before = main { field.text.toString() }
        symbolTouch(12) // !@#
        val first = T9SymbolPage()
        val geometry = main { bounds() }
        val panel = main { keyboard() }
        fun expect(page: T9SymbolPage) = main {
            val active = window().currentKeyboard
            check(active.t9SymbolPage == page && bounds() == geometry) { "$label: expected stable layout on $page" }
            val views = keys()
            check(views[13].isEnabled == page.hasPrevious && views[20].isEnabled == page.hasNext)
            val outputs = active.keys.take(21).filterIndexed { i, _ -> i % 7 != 6 }.map { it.click?.commit }
            check(outputs == page.symbols) { "$label: symbol key order differs from $page" }
        }
        expect(first)
        symbolTouch(13) // Disabled first-page arrow.
        expect(first)
        symbolTouch(20)
        check(main { keyboard() === panel }) { "$label: arrow replaced the keyboard" }
        val second = first.step(1)
        expect(second)
        symbolTouch(22)
        expect(second.toggle())
        symbolTouch(13)
        expect(first.toggle())
        screenshot("$label-symbols-en")
        symbolTouch(22)
        expect(first)

        // A fractional drag must scroll the grid while the finger is still down.
        val cell = main { keys()[16] }
        val start = cell.top + cell.height / 2f
        val x = cell.left + cell.width / 2f
        val slop = ViewConfiguration.get(panel.context).scaledTouchSlop
        val down = SystemClock.uptimeMillis()
        touch(panel, MotionEvent.ACTION_DOWN, down, x, start)
        touch(panel, MotionEvent.ACTION_MOVE, down, x, start - slop - cell.height * 0.5f)
        delay(80)
        check(main { panel.isScrollingSymbols && keyboard() === panel && bounds() == geometry })
        screenshot("$label-symbols-moving")
        val end = start - slop - cell.height
        touch(panel, MotionEvent.ACTION_MOVE, down, x, end)
        delay(150)
        touch(panel, MotionEvent.ACTION_UP, down, x, end)
        awaitSymbolIdle()
        val oneRow = first.copy(firstRow = 1)
        expect(oneRow)
        check(main { keyboard() === panel && field.text.toString() == before })
        symbolTouch(22)
        expect(oneRow.toggle())
        symbolTouch(1)
        check(main { field.text.toString() == before + ":" }) { "$label: wrong key after scrolling and changing language" }
        symbolTouch(6)
        symbolTouch(22)
        symbolTouch(13)
        expect(first)

        // Pull down from the first row, then return without typing either endpoint.
        symbolTouch(2, 16)
        expect(first.copy(firstRow = 2, downward = true))
        screenshot("$label-symbols-more")
        symbolTouch(16, 2, flick = true) // A fast upward flick can arrive without any MOVE.
        expect(first)
        symbolTouch(20)
        expect(second)
        var page = second
        while (page.hasNext) {
            symbolTouch(20)
            page = page.step(1)
            expect(page)
        }
        symbolTouch(20) // Disabled last-page arrow.
        expect(page)
        while (page.hasPrevious) {
            symbolTouch(13)
            page = page.step(-1)
            expect(page)
        }
        check(main { field.text.toString() } == before) { "$label: paging or toggling inserted a symbol" }
        symbolTouch(0)
        symbolTouch(22)
        symbolTouch(0)
        check(main { field.text.toString() } == before + "，,") { "$label: same slot must enter the two commas" }
        symbolTouch(6)
        check(main { field.text.toString() } == before + "，")
        symbolTouch(22)
        symbolTouch(24) // 123
        check(main { window().currentKeyboard.isT9Number })
        symbolTouch(15) // !@# on number page
        expect(first)
        symbolTouch(21) // 中文
        settle()
        api { check(!getRuntimeOption("ascii_mode")) }
        reset()
        api { "64426".forEach { processKey(it.code) } }
        symbolTouch(12)
        symbolTouch(20)
        symbolTouch(22)
        api { check(getRawInput() == "64426") { "$label: paging changed pending pinyin" } }
        symbolTouch(21)
        settle()
        api { check(getRawInput() == "64426") { "$label: leaving the symbol page lost pending pinyin" } }
        symbolTouch(12)
        symbolTouch(0)
        api { check(getRawInput().isEmpty()) { "$label: a literal left stale pinyin" } }
        val committed = main { field.text.toString() }
        check(committed.startsWith("P:") && committed.endsWith("，") && committed.length > 3) {
            "$label: a literal replaced uncommitted pinyin"
        }
        symbolTouch(21)
        settle()
        phase("PASS $label: symbol arrows, language toggle, swipe, literal input, pending pinyin and number round trip")
    }

    private suspend fun gestures(label: String) {
        reset()
        symbolGestures(label)
        reset()
        api {
            "64426".forEach { processKey(it.code) }
            val candidate = getCandidates(0, 100).indexOfFirst { it.text == "你好" }
            check(candidate >= 0 && selectCandidate(candidate, true))
        }
        verifySlideAfterCommit("T9")
        verifySpaceSlide("T9")
        reset()
        for (digit in 2..9) tap(main { key(KeyEvent.KEYCODE_0 + digit) })
        api { check(getRawInput() == "23456789") { "Ordinary taps no longer enter T9 digits" } }
        reset()
        for (digit in 2..9) {
            val view = main { key(KeyEvent.KEYCODE_0 + digit) }
            val down = SystemClock.uptimeMillis()
            touch(view, MotionEvent.ACTION_DOWN, down)
            delay(prefs.longPressTimeout.getValue().toLong() + 180)
            touch(view, MotionEvent.ACTION_UP, down)
            api { check(getRawInput().isEmpty()) { "Long press entered T9 encoding" } }
            check(main { field.text.toString() } == "P:" + (2..digit).joinToString("")) { "Long press $digit duplicated or selected a candidate" }
        }
        reset()
        api {
            "64426".forEach { processKey(it.code) }
            moveCursorPos(1)
        }
        val digit = main { key(KeyEvent.KEYCODE_2) }
        var down = SystemClock.uptimeMillis()
        touch(digit, MotionEvent.ACTION_DOWN, down)
        delay(prefs.longPressTimeout.getValue().toLong() + 180)
        touch(digit, MotionEvent.ACTION_UP, down)
        api { check(getRawInput().isEmpty()) }
        check(main { field.text.toString() } == "P:644262") { "Middle-caret literal digit lost or selected composition: ${main { field.text }}" }

        reset()
        val density = main { digit.resources.displayMetrics.density }
        down = SystemClock.uptimeMillis()
        touch(digit, MotionEvent.ACTION_DOWN, down)
        touch(digit, MotionEvent.ACTION_MOVE, down, digit.width / 2f + (prefs.swipeTravel.getValue() + 5) * density)
        touch(digit, MotionEvent.ACTION_MOVE, down)
        touch(digit, MotionEvent.ACTION_UP, down)
        api { check(getRawInput().isEmpty()) }
        check(main { field.text.toString() } == "P:") { "Swipe back to origin triggered click" }

        down = SystemClock.uptimeMillis()
        touch(digit, MotionEvent.ACTION_DOWN, down)
        touch(digit, MotionEvent.ACTION_CANCEL, down)
        delay(prefs.longPressTimeout.getValue().toLong() + 100)
        api { check(getRawInput().isEmpty()) }
        check(main { field.text.toString() } == "P:")

        api { "64426".forEach { processKey(it.code) } }
        val space = main { key(KeyEvent.KEYCODE_SPACE) }
        down = SystemClock.uptimeMillis()
        val slideEnd = space.width / 2f - (prefs.swipeTravel.getValue() + 5) * density
        touch(space, MotionEvent.ACTION_DOWN, down)
        touch(space, MotionEvent.ACTION_MOVE, down, slideEnd)
        touch(space, MotionEvent.ACTION_UP, down, slideEnd)
        api {
            check(getRawInput() == "64426") { "Space swipe committed or changed raw input" }
            processKey('7'.code)
            check(getRawInput().indexOf('7') in 0..3) { "Space swipe did not move the caret by multiple steps" }
        }
        phase("PASS gestures: literal 2-9, pending composition, middle caret, swipe-back, cancel, multi-step space slide")
        reset()
        api { "64".forEach { processKey(it.code) } }
        tap(main { keys().first() })
        api { check(getRawInput() == "64'") { "Separator did not delimit the syllable: ${getRawInput()}" } }
        tap(main { commandKey("t9_cancel") })
        api { check(getRawInput().isEmpty()) { "Retype left a pending syllable" } }
        tap(main { commandKey("t9_cancel") })
        check(main { field.text.toString() } == "P:") { "Retype deleted committed text" }
        reset()
        tap(main { commandKey("t9_digit") })
        check(main { field.text.toString() } == "P:0") { "0 was treated as a candidate number" }
        tap(main { punctuation("，") })
        tap(main { punctuation("。") })
        check(main { field.text.toString() } == "P:0，。") { "Punctuation differs from the T9 schema: ${main { field.text }}" }
        reset()
        api {
            processKey('6'.code)
            processKey(0xff08)
            check(t9Cached.canUndo)
        }
        tap(main { commandKey("t9_digit") })
        api { check(!t9Cached.canUndo && getRawInput().isEmpty()) { "Literal digit retained the previous composition undo history" } }
        reset()
        api {
            "64426".forEach { processKey(it.code) }
            val ni = t9Cached.choices.first { it.spelling == "ni" && !it.completion }
            check(t9Action(t9Cached.revision, com.osfans.trime.core.T9Action.Lock, ni.start, ni.end, ni.spelling))
            moveCursorPos(0)
        }
        tap(main { commandKey("t9_digit") })
        check(main { field.text.toString() } == "P:644260") { "Literal 0 lost locked input or exposed private encoding: ${main { field.text }}" }
        reset()
        api { "64".forEach { processKey(it.code) } }
        main { window().switchKeyboard("number") }
        main { }
        api { check(getRuntimeOption("ascii_mode")) }
        val prefix = main { field.text.toString() }
        val number = main {
            val code = if (window().currentKeyboard.keys.any { it.click?.code == KeyEvent.KEYCODE_NUMPAD_2 }) KeyEvent.KEYCODE_NUMPAD_2 else KeyEvent.KEYCODE_2
            key(code)
        }
        tap(number)
        check(main { field.text.toString() } == prefix + "2") { "Number page selected a candidate instead of inserting 2" }
        check(main { window().currentKeyboard.isT9Number })
        tap(main { keys()[4] })
        check(main { field.text.toString() } == prefix)
        for (index in listOf(1, 2, 3, 6, 7, 8, 11, 12, 13, 17, 0, 5, 10, 9, 14)) {
            tap(main { keys()[index] })
        }
        check(main { field.text.toString() } == prefix + "1234567890-@:.,") { "Unexpected number-page text: ${main { field.text }}" }
        tap(main { keys()[4] })
        tap(main { keys()[18] })
        check(main { field.text.toString() } == prefix + "1234567890-@:. ") { "Backspace or space failed on number page" }
        verifySpaceSlide("T9 number page")
        main { window().switchKeyboard(".default") }
        main { }
        api { check(!getRuntimeOption("ascii_mode")) }
        settle()
        reset()
        phase("PASS key semantics: separator, literal 0, comma/period, number-page round trip")
    }

    private suspend fun hold(view: View) {
        val down = SystemClock.uptimeMillis()
        touch(view, MotionEvent.ACTION_DOWN, down)
        delay(prefs.longPressTimeout.getValue().toLong() + 200)
        touch(view, MotionEvent.ACTION_UP, down)
        api { }
    }

    private suspend fun checkFullGrid(english: Boolean, symbols: Boolean = false) {
        withTimeout(30_000) {
            while (!main {
                    runCatching {
                        val current = window().currentKeyboard
                        current.isFullPinyinGrid && current.fullPinyin?.english == english &&
                            current.fullPinyin.symbols == symbols && keyboard().width > 0
                    }.getOrDefault(false)
                }
            ) delay(100)
        }
        main {
            val model = window().currentKeyboard.keys
            val rows = model.groupBy { it.row }.values.map { it.size }
            check(rows == listOf(10, 10, if (symbols) 10 else 9, 9, 7)) { "Unexpected full-pinyin rows: $rows" }
            check(keys().size == model.size && bounds().all { it.width() > 0 && it.height() > 0 })
            val marks = model.take(10).joinToString("") { if (symbols) it.getLabel() else it.hint }
            check(marks == shifted) { "Unexpected shifted symbols: $marks" }
            val controls = model.takeLast(7)
            check(controls[1].longClick?.command == "toggle_pinyin_layout")
            if (symbols) {
                check(controls[2].click?.commit == if (english) "," else "，")
                check(controls[4].click?.commit == if (english) "." else "。")
            } else {
                check(controls[2].code == KeyEvent.KEYCODE_COMMA && controls[4].code == KeyEvent.KEYCODE_PERIOD)
            }
            check(controls[3].click?.code == KeyEvent.KEYCODE_SPACE)
            check(controls[5].getLabel() == "123")
            if (!symbols) {
                check(controls[0].getLabel() == "!#1")
                check(if (english) model[29].isShift else model[29].getLabel() == "'")
            }
        }
    }

    private suspend fun verifyLetterTaps(english: Boolean) {
        // Dispatch at the parent so Android picks the original child and keeps it on MOVE/UP.
        suspend fun cross(fromGap: Boolean, expected: String) {
            val (board, start, end) = main {
                val n = key(KeyEvent.KEYCODE_N)
                val m = key(KeyEvent.KEYCODE_M)
                check(n.right == m.left && n.paddingRight > 0 && n.paddingBottom > 0)
                val y = n.top + n.height / 2f
                val x = if (fromGap) n.right - 1f else n.left + n.width / 2f
                val target = minOf(m.left + m.width / 2f, x + 58f * n.resources.displayMetrics.density)
                Triple(keyboard(), x to y, target)
            }
            val down = SystemClock.uptimeMillis()
            touch(board, MotionEvent.ACTION_DOWN, down, start.first, start.second)
            touch(board, MotionEvent.ACTION_MOVE, down, end, start.second)
            delay(40)
            touch(board, MotionEvent.ACTION_UP, down, end, start.second)
            if (english) {
                api { }
                main { check(field.text.toString() == "P:$expected") { "Expected English <$expected>, got ${field.text}" } }
            } else {
                api { check(getRawInput() == expected) { "Expected pinyin <$expected>, got ${getRawInput()}" } }
            }
        }
        cross(fromGap = true, expected = "m")
        cross(fromGap = false, expected = "mn")
        prefs.swipeTravel.setValue(10)
        cross(fromGap = true, expected = "mnm")
        cross(fromGap = false, expected = "mnm") // An intentional unbound swipe stays silent.
        prefs.swipeTravel.setValue(60)
        prefs.swipeVelocity.setValue(100)
        cross(fromGap = true, expected = "mnmm")
        prefs.swipeVelocity.setValue(0)
        prefs.speakOnKeyPress.setValue(true)
        cross(fromGap = true, expected = "mnmmn")
        prefs.speakOnKeyPress.setValue(false)
        reset()
        phase("PASS full-pinyin letter taps: gap, center, short swipes, velocity and speech (english=$english)")
    }

    private suspend fun fullPinyin(theme: String) {
        val label = "full-pinyin-$theme"
        val schema = if (theme == "trime") "luna_pinyin" else "luna_pinyin_simp"
        phase("Checking $label ($schema)")
        reset()
        api {
            check(selectSchema(schema))
            setRuntimeOption("ascii_mode", false)
        }
        main { window().switchLanguage(false) }
        checkFullGrid(english = false)
        verifyLetterTaps(english = false)
        for (letter in "nihao") tap(main { key(KeyEvent.KEYCODE_A + (letter - 'a')) })
        check(main { input().di.direct.instance<PreeditDelegate>().ui.visible }) { "Full-pinyin floating preedit was hidden" }
        api {
            check(getRawInput() == "nihao") { "Full-pinyin taps changed after the gesture update" }
            val candidate = getCandidates(0, 100).indexOfFirst { it.text == "你好" }
            check(candidate >= 0 && selectCandidate(candidate, true))
        }
        verifySlideAfterCommit("Full pinyin")
        verifySpaceSlide("Full pinyin")
        phase("PASS full pinyin: real letter taps, Hanzi candidate commit and space slide")

        fun bottom(slot: Int) = main { keys().takeLast(7)[slot] }
        fun editor(expected: String) = main {
            check(field.text.toString() == expected) { "$label: expected <$expected>, got <${field.text}>" }
        }
        val digits = "1234567890"
        reset()
        checkFullGrid(english = false)
        screenshot(label)
        for (i in digits.indices) tap(main { keys()[i] })
        editor("P:$digits")
        for (i in digits.indices) hold(main { keys()[i] })
        editor("P:$digits$shifted")
        tap(bottom(0))
        checkFullGrid(english = false, symbols = true)
        screenshot("$label-symbols")
        for (i in digits.indices) tap(main { keys()[i] })
        editor("P:$digits$shifted$shifted")
        tap(bottom(1))
        checkFullGrid(english = true, symbols = true)
        screenshot("$label-symbols-english")
        tap(bottom(0))
        checkFullGrid(english = false)
        editor("P:$digits$shifted$shifted")
        phase("PASS $label: digits, shifted long presses and matching symbol slots")

        reset()
        for (letter in "ni") tap(main { key(KeyEvent.KEYCODE_A + (letter - 'a')) })
        hold(bottom(1))
        var candidate = ""
        api {
            check(selectedSchemaId() == schema && !getRuntimeOption("ascii_mode") && getRawInput() == "ni") {
                "Layout switch lost pending pinyin"
            }
            candidate = getCandidates(0, 1).first().text
        }
        hold(main { keys().first() })
        api { check(getRawInput().isEmpty()) }
        editor("P:$candidate!")
        reset()
        tap(bottom(1))
        checkFullGrid(english = true)
        api { check(getRuntimeOption("ascii_mode")) }
        screenshot("$label-english")
        verifyLetterTaps(english = true)
        tap(bottom(1))
        checkFullGrid(english = false)
        lateinit var original: InputSetupSelection
        api {
            check(!getRuntimeOption("ascii_mode"))
            original = checkNotNull(InputSetupController.inspect(this).selection)
            check(original.layout == InputLayout.FULL_PINYIN)
        }
        // Start once in Chinese and once in English. Both routes must land on Chinese T9.
        for (english in listOf(false, true)) {
            if (english) tap(bottom(1))
            hold(bottom(1))
            settle()
            api {
                check(InputSetupController.inspect(this).selection == original.copy(layout = InputLayout.T9))
                check(!getRuntimeOption("ascii_mode"))
            }
            val globe = main { keys()[window().currentKeyboard.keys.single { it.click?.select == ".ascii" }.index] }
            if (english) {
                tap(globe)
                checkFullGrid(english = true)
                hold(bottom(1))
            } else {
                hold(globe)
            }
            checkFullGrid(english = false)
            api {
                check(InputSetupController.inspect(this).selection == original)
                check(!getRuntimeOption("ascii_mode"))
            }
            editor("P:")
        }
        phase("PASS $label: pending input, language and scheme round trips")
    }

    suspend fun run(geometryOnly: Boolean = false, fullPinyinOnly: Boolean = false) {
        val originalTheme = ThemeManager.prefs.selectedTheme.getValue()
        val originalHand = prefs.t9OneHand.getValue()
        val originalHeight = prefs.t9KeyHeight.getValue()
        val originalTravel = prefs.swipeTravel.getValue()
        val originalVelocity = prefs.swipeVelocity.getValue()
        val originalSpeech = prefs.speakOnKeyPress.getValue()
        val unset = listOf(prefs.swipeTravel, prefs.swipeVelocity, prefs.speakOnKeyPress)
            .filterNot { it.sharedPreferences.contains(it.key) }
        val general = AppPrefs.defaultInstance().general
        val originalSettings = listOf(general.lastFullPinyinSchema, general.pinyinVariant, prefs.manualLanguageMode)
            .associateWith { it.sharedPreferences.getString(it.key, null) }
        val remembered = main { service.keyboardLanguage.remembered }
        val themes = listOf("trime", "tongwenfeng.trime")
        try {
            prefs.swipeTravel.setValue(60)
            prefs.swipeVelocity.setValue(0)
            prefs.speakOnKeyPress.setValue(false)
            for (theme in themes) {
                val selected = ThemeManager.selectTheme(theme)
                check(selected == theme) { "Expected theme $theme, loaded $selected" }
                prefs.t9OneHand.setValue(AppPrefs.Keyboard.OneHandMode.OFF)
                prefs.t9KeyHeight.setValue(0)
                if (fullPinyinOnly) {
                    fullPinyin(theme)
                    continue
                }
                settle()
                val config = main { keyboard().resources.configuration }
                val prefix = "t03-$theme-${config.screenWidthDp}x${config.screenHeightDp}-font${config.fontScale}"
                snapshot(prefix)
                if (!geometryOnly) gestures(prefix)
                for (hand in listOf(AppPrefs.Keyboard.OneHandMode.LEFT, AppPrefs.Keyboard.OneHandMode.RIGHT)) {
                    prefs.t9OneHand.setValue(hand)
                    prefs.t9KeyHeight.setValue(48)
                    snapshot("$prefix-${hand.name.lowercase()}")
                }
                prefs.t9KeyHeight.setValue(80)
                snapshot("$prefix-height80")
            }
            if (!geometryOnly && !fullPinyinOnly) fullPinyin(themes.last())
        } finally {
            // A null original value removes the key, preserving an unset preference.
            originalSettings.forEach { (pref, value) -> pref.sharedPreferences.edit().putString(pref.key, value).apply() }
            main { service.keyboardLanguage.reloadRemembered(remembered) }
            prefs.t9OneHand.setValue(originalHand)
            prefs.t9KeyHeight.setValue(originalHeight)
            prefs.swipeTravel.setValue(originalTravel)
            prefs.swipeVelocity.setValue(originalVelocity)
            prefs.speakOnKeyPress.setValue(originalSpeech)
            unset.forEach { it.sharedPreferences.edit().remove(it.key).apply() }
            ThemeManager.selectTheme(originalTheme)
        }
    }
}
