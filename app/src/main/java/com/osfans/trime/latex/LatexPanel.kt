/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.latex

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.text.SpannableStringBuilder
import android.text.style.ForegroundColorSpan
import android.text.style.UnderlineSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.widget.AppCompatTextView
import androidx.core.graphics.ColorUtils
import androidx.core.view.doOnLayout
import androidx.core.widget.TextViewCompat
import androidx.lifecycle.lifecycleScope
import com.osfans.trime.R
import com.osfans.trime.data.db.ClipboardReadSafety
import com.osfans.trime.data.theme.ThemeScope
import com.osfans.trime.ime.broadcast.EnterKeyDisplayDelegate
import com.osfans.trime.ime.core.PrivacyModeState
import com.osfans.trime.ime.core.TrimeInputMethodService
import com.osfans.trime.ime.popup.PopupDelegate
import com.osfans.trime.ui.common.withSettingsLocale
import com.osfans.trime.util.toast
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import splitties.dimensions.dp
import splitties.systemservices.clipboardManager

/** One instance per invocation. No EditText, IME recursion, persisted drafts or Rime learning. */
internal class LatexPanel(
    private val service: TrimeInputMethodService,
    private val theme: ThemeScope,
    private val epoch: Long,
    popup: PopupDelegate,
    enterKeyDisplay: EnterKeyDisplayDelegate,
    private val exit: (LatexPanel) -> Unit,
) {
    private val ui = service.withSettingsLocale()
    private val editor = service.editorToken
    private val connection = requireNotNull(service.currentInputConnection)
    private val info = requireNotNull(service.currentInputEditorInfo)
    private val draft = LatexInput()
    private val pinyin = LatexPinyin()
    private var lookup: Job? = null
    private var pendingEdit: Job? = null
    private val colors get() = theme.colors
    private var renderJob: Job? = null
    private var delivery: Job? = null
    private var preview: LatexRenderer.Preview? = null
    @Volatile private var disposed = false

    private fun current() = !disposed && service.editorToken == editor && PrivacyModeState.isOrdinaryEpoch(epoch)

    private fun active() = current() && root.isShown && service.isCurrentEditor(editor) &&
        !service.isPrivacyModeActive && service.isInputViewShown && !service.isClipboardSearchEditing &&
        service.currentInputConnection === connection && service.currentInputEditorInfo === info &&
        LatexPlugin.enabled(service)

    private fun row() = LinearLayout(ui).apply { orientation = LinearLayout.HORIZONTAL }
    val root = LinearLayout(ui).apply {
        orientation = LinearLayout.VERTICAL
        isSaveEnabled = false
    }
    private val candidate = row()
    private val controls = row().apply { gravity = Gravity.CENTER_VERTICAL }
    private val articleTools = row()
    private val articleSource = ScrollView(ui).apply {
        isFillViewport = true
        isSaveEnabled = false
    }
    private val keys = LatexKeyboard(
        service, theme.theme, popup, enterKeyDisplay,
        editable = { active() && delivery?.isActive != true },
        insert = ::insert, delete = ::delete, move = ::move,
    )
    private val source = object : AppCompatTextView(ui) {
        override fun performClick(): Boolean = super.performClick()
        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (event.actionMasked == MotionEvent.ACTION_UP && active()) {
                val offset = getOffsetForPosition(event.x, event.y)
                if (offset >= 0) {
                    val before = draft.cursor
                    val length = pinyin.spelling.length
                    edit {
                        if (confirmWord()) {
                            draft.move(LatexInput.sourceOffset(offset, before, length, draft.cursor))
                            showSource()
                        }
                    }
                }
                performClick()
            }
            return true
        }
    }.apply {
        typeface = Typeface.MONOSPACE
        textSize = 16f
        isSingleLine = false
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(8), 0, dp(8), 0)
        setHint(R.string.latex_article_example)
        isSaveEnabled = false
    }
    private val landscape = service.resources.configuration.screenHeightDp < 500

    init {
        root.addView(candidate, -1, -2)
        root.addView(controls, -1, -2)
        root.addView(articleTools, -1, -2)
        root.addView(keys, -1, -2)
        refreshColors()
    }

    private fun label(id: Int) = TextView(ui).apply {
        setText(id)
        gravity = Gravity.CENTER
        textSize = 14f
        setTextColor(colors.keyTextOn(colors.keyboardBackColor))
        setPadding(dp(6), dp(3), dp(6), dp(3))
    }

    private fun key(title: String, control: Boolean = false, onClick: () -> Unit) = TextView(ui).apply {
        text = title
        gravity = Gravity.CENTER
        textSize = if (title.length > 1) 14f else 19f
        val base = if (control) colors.offKeyBackColor else colors.keyBackColor
        setTextColor(colors.keyTextOn(base))
        fun cap(fill: Int) = GradientDrawable().apply {
            cornerRadius = dp(6).toFloat()
            setColor(fill)
        }
        background = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), cap(colors.hilitedKeyBackColor))
            addState(intArrayOf(), cap(base))
        }
        setOnClickListener {
            if (!active()) exit(this@LatexPanel)
            else if (delivery?.isActive != true) onClick()
        }
    }

    private fun LinearLayout.slot(child: View, weight: Float = 1f, height: Int = if (landscape) 29 else 44) {
        addView(child, LinearLayout.LayoutParams(0, dp(height), weight).apply {
            setMargins(dp(2), dp(2), dp(2), dp(2))
        })
    }

    fun refreshColors() {
        val background = colors.keyboardBackColor
        root.setBackgroundColor(background)
        source.setTextColor(colors.keyTextOn(background))
        source.setHintTextColor(colors.keyTextOn(background))
        controls.removeAllViews()
        if (source.parent == null) articleSource.addView(source, -1, -2)
        controls.slot(articleSource, 5f, if (landscape) 44 else 68)
        controls.slot(key(ui.getString(R.string.latex_mode_source), true) {
            edit {
                if (confirmWord() && draft.text.isNotBlank()) {
                    if (connection.commitText(draft.text, 1)) exit(this) else ui.toast(R.string.latex_mode_failed)
                }
            }
        }, 1.45f)
        controls.slot(key("×", true) { exit(this) }.apply {
            contentDescription = ui.getString(R.string.latex_mode_close)
        })
        showTools()
        showSource()
        display()
        keys.refreshColors()
    }

    private fun showTools() {
        articleTools.removeAllViews()
        articleTools.slot(key(ui.getString(R.string.latex_article_paste), true) {
            edit { if (confirmWord()) pasteArticle() }
        })
        articleTools.slot(key(ui.getString(R.string.latex_article_newline), true) { insert("\n") })
        articleTools.slot(key(if (pinyin.enabled) "ABC" else ui.getString(R.string.latex_pinyin), true) {
            edit {
                if (!confirmWord()) return@edit
                pinyin.enabled = !pinyin.enabled
                if (!pinyin.enabled) releasePinyin()
                showTools()
                showSource()
            }
        })
        val action = if (draft.live) R.string.latex_mode_stop else R.string.latex_mode_allow
        articleTools.slot(key(ui.getString(action)) {
            if (!draft.live && !LatexPlugin.available(service)) {
                ui.toast(R.string.latex_plugin_unavailable)
                return@key
            }
            draft.toggleLive()
            showTools()
            edited(immediate = true)
        }.apply { isSelected = draft.live }, 1.65f)
    }

    // Only an explicit tap can import plain text. Do not resolve URIs or forward a clip to the plugin.
    private fun pasteArticle() {
        if (!active()) return
        val text = ClipboardReadSafety.readOrNull {
            val clip = clipboardManager.primaryClip ?: return@readOrNull null
            if (clip.itemCount == 0 || ClipboardReadSafety.sensitiveOrUnreadable(clip)) return@readOrNull null
            clip.getItemAt(0).text
        }
        if (!active()) return
        when {
            text.isNullOrEmpty() -> ui.toast(R.string.latex_article_no_text)
            text.length > 2 * LatexInput.ARTICLE_LIMIT || !draft.insert(text.toString()) -> ui.toast(R.string.latex_article_limit)
            else -> edited()
        }
    }

    // Space may arrive while the last lookup is still running. Keep that key and
    // subsequent edits in order without blocking the UI thread or reading stale words.
    private fun edit(needsWords: Boolean = true, action: () -> Unit) {
        val previous = pendingEdit
        if (previous?.isActive != true && (!needsWords || lookup?.isActive != true)) {
            action()
            return
        }
        pendingEdit = service.lifecycleScope.launch {
            previous?.join()
            if (needsWords) lookup?.join()
            if (active() && delivery?.isActive != true) action()
        }
    }

    private fun insert(value: String) {
        val letter = value.singleOrNull()?.let { it in 'a'..'z' || it == '\'' } == true
        edit(needsWords = !letter || pinyin.spelling.length == 64) {
            if (letter && pinyin.acceptsLetters(draft) && pinyin.append(value)) {
                queryWords()
                return@edit
            }
            if (pinyin.composing) {
                if (!confirmWord() || value == " ") return@edit
                if (letter && pinyin.acceptsLetters(draft) && pinyin.append(value)) {
                    queryWords()
                    return@edit
                }
            }
            val inserted = if (value == "$$" || value == "{}") draft.insertPair(value) else draft.insert(value)
            if (inserted) edited() else ui.toast(R.string.latex_article_limit)
        }
    }

    private fun queryWords() {
        lookup?.cancel()
        val query = pinyin.spelling
        if (query.isEmpty()) {
            edited()
            return
        }
        renderJob?.cancel()
        preview = null
        showSource()
        display()
        lookup = service.postRimeJob {
            if (!active() || query != pinyin.spelling) return@postRimeJob
            val results = latexPinyin(query)
            if (active() && pinyin.receive(query, results)) display()
        }
    }

    private fun confirmWord(word: String = pinyin.words.firstOrNull() ?: pinyin.spelling): Boolean {
        if (!pinyin.composing) return true
        if (!draft.insert(word)) {
            ui.toast(R.string.latex_article_limit)
            return false
        }
        lookup?.cancel()
        lookup = null
        pinyin.clear()
        edited()
        return true
    }

    private fun releasePinyin() {
        lookup?.cancel()
        lookup = null
        pinyin.clear()
        service.postRimeJob { latexPinyin("") }
    }

    private fun move(direction: Int, steps: Int) = edit {
        if (confirmWord()) {
            repeat(steps) { draft.step(direction) }
            showSource()
        }
    }

    private fun delete() = edit(needsWords = false) {
        if (pinyin.composing) {
            pinyin.delete()
            queryWords()
        } else if (draft.backspace()) edited()
    }

    private fun showSource() {
        val i = draft.cursor
        val spelling = pinyin.spelling
        val caret = i + spelling.length
        val ink = colors.keyTextOn(colors.keyboardBackColor)
        val accent = if (ColorUtils.calculateLuminance(ink) > 0.5) 0xff8ecaff.toInt() else 0xff0066ac.toInt()
        val mode = pinyin.mode(draft)
        keys.setInputMode(mode, if (mode == LatexInputMode.PINYIN) ui.getString(R.string.latex_pinyin) else "LaTeX")
        source.text = if (draft.text.isEmpty() && spelling.isEmpty()) "" else SpannableStringBuilder(draft.visibleText).apply {
            // Mark only actual whitespace. A literal middle dot keeps the normal text color.
            WHITESPACE.findAll(draft.text).forEach {
                setSpan(ForegroundColorSpan(accent), it.range.first, it.range.last + 1, 0)
            }
            insert(i, spelling + "│")
            setSpan(ForegroundColorSpan(accent), i, caret + 1, 0)
            if (spelling.isNotEmpty()) setSpan(UnderlineSpan(), i, caret, 0)
        }
        source.doOnLayout {
            if (disposed) return@doOnLayout
            val layout = source.layout ?: return@doOnLayout
            val line = layout.getLineForOffset(caret.coerceAtMost(source.length()))
            val top = source.totalPaddingTop + layout.getLineTop(line)
            val bottom = source.totalPaddingTop + layout.getLineBottom(line)
            val y = articleSource.scrollY
            if (top < y) articleSource.scrollTo(0, top)
            else if (bottom > y + articleSource.height) articleSource.scrollTo(0, bottom - articleSource.height)
        }
    }

    private fun edited(immediate: Boolean = false) {
        renderJob?.cancel()
        preview = null
        showSource()
        if (!draft.shouldRender || pinyin.composing) {
            display()
            return
        }
        val content = draft.text
        display(R.string.latex_mode_waiting)
        renderJob = service.lifecycleScope.launch {
            if (!immediate) delay(500)
            if (!active() || !draft.live || draft.text != content || pinyin.composing) return@launch
            val result = LatexRenderer.render(service.applicationContext, content, LatexImage.preferJpeg(info), ::current)
            if (!active() || !draft.live || draft.text != content || pinyin.composing) return@launch
            preview = result
            display(R.string.latex_article_error)
        }
    }

    private fun showWords() {
        val query = pinyin.spelling
        val strip = row()
        (pinyin.words + query).distinct().forEachIndexed { index, word ->
            strip.addView(key(word, index == 0) {
                if (query == pinyin.spelling && pendingEdit?.isActive != true) confirmWord(word)
            }.apply {
                setSingleLine()
                textSize = 18f
                setPadding(dp(11), 0, dp(11), 0)
                if (index == 0) typeface = Typeface.DEFAULT_BOLD
            }, LinearLayout.LayoutParams(-2, -1).apply { setMargins(ui.dp(2), 0, ui.dp(2), 0) })
        }
        candidate.slot(HorizontalScrollView(ui).apply {
            isHorizontalScrollBarEnabled = false
            addView(strip, -2, -1)
        })
    }

    private fun display(message: Int? = null) {
        candidate.removeAllViews()
        if (pinyin.composing) {
            showWords()
            return
        }
        val value = preview
        val height = if (landscape) 48 else 118
        if (value == null) {
            val notice = if (draft.live) R.string.latex_mode_start else R.string.latex_mode_network
            if (message == null) {
                candidate.slot(label(notice).apply {
                    maxLines = 1
                    TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(this, 9, 13, 1, TypedValue.COMPLEX_UNIT_SP)
                }, height = if (landscape) 22 else 28)
            } else {
                candidate.slot(label(message).apply {
                    if (message == R.string.latex_article_error) setOnClickListener {
                        if (active() && draft.live) edited(immediate = true)
                    }
                }, height = height)
            }
            return
        }
        val image = ImageView(ui).apply {
            setBackgroundColor(Color.WHITE)
            scaleType = ImageView.ScaleType.FIT_CENTER
            adjustViewBounds = true
            // Set the insets before ImageView computes its fit matrix. The already visible
            // preview row includes both 2 dp margins. Keep the entire row tappable.
            val inset = maxOf(dp(4), (candidate.width - dp(4) - dp(value.bitmap.width)) / 2)
            setPadding(inset, dp(3), inset, dp(3))
            setImageBitmap(value.bitmap)
            contentDescription = ui.getString(R.string.latex_mode_insert)
            setOnClickListener { send(value, share = false) }
        }
        // Fit a long page to the available width and let the user read it by scrolling.
        val view = ScrollView(ui).apply {
            isFillViewport = true
            addView(image, -1, -2)
        }
        candidate.slot(view, height = height)
    }

    private fun send(value: LatexRenderer.Preview, share: Boolean) {
        if (!active() || preview !== value || delivery?.isActive == true) return
        delivery = service.lifecycleScope.launch {
            val valid = { active() && preview === value }
            val success = if (share) {
                LatexImage.share(service, value.bytes, valid)
            } else {
                LatexImage.insert(service, info, connection, value.bytes, valid)
            }
            if (success) {
                exit(this@LatexPanel)
            } else if (valid()) {
                if (share) ui.toast(R.string.latex_mode_failed)
                candidate.removeAllViews()
                val height = if (landscape) 48 else 76
                candidate.slot(label(R.string.latex_mode_fallback), 3f, height)
                candidate.slot(key(ui.getString(R.string.latex_mode_share)) { send(value, share = true) }, 1.2f, height)
            }
        }
    }

    fun onKey(event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_BACK && event.isSystem) return false
        if (!active() || delivery?.isActive == true) return true
        // No clipboard, app, or Rime shortcuts from the physical keyboard while editing.
        if (event.isCtrlPressed || event.isMetaPressed || event.isAltPressed) return true
        when (event.keyCode) {
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> if (pinyin.composing) {
                pinyin.clear()
                queryWords()
            } else exit(this)
            KeyEvent.KEYCODE_DEL -> delete()
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                val direction = if (event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT) -1 else 1
                move(direction, 1)
            }
            KeyEvent.KEYCODE_ENTER -> insert("\n")
            else -> {
                val code = event.unicodeChar
                if (!Character.isValidCodePoint(code) || Character.isISOControl(code)) return true
                val value = String(Character.toChars(code))
                insert(if (value == "," || value == ".") pinyin.mode(draft).punctuation(value) else value)
            }
        }
        return true
    }

    fun dispose() {
        disposed = true
        renderJob?.cancel()
        pendingEdit?.cancel()
        if (pinyin.enabled) releasePinyin()
        delivery?.cancel()
        preview = null
        root.removeAllViews()
    }

    private companion object {
        val WHITESPACE = Regex("[ \\t　]+")
    }
}
