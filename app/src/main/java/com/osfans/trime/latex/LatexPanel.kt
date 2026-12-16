/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.latex

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.text.SpannableStringBuilder
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.widget.AppCompatTextView
import androidx.core.view.doOnLayout
import androidx.core.view.isVisible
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
    private val controls = row()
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
                    draft.move(if (offset > draft.cursor) offset - 1 else offset)
                    showSource()
                }
                performClick()
            }
            return true
        }
    }.apply {
        typeface = Typeface.MONOSPACE
        textSize = 16f
        isSingleLine = true
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(8), 0, dp(8), 0)
        setHint(R.string.latex_mode_example)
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
        if (source.parent === root) root.removeView(source)
        controls.removeAllViews()
        candidate.removeAllViews()
        articleTools.removeAllViews()
        if (draft.mode == null) {
            candidate.addView(label(R.string.latex_mode_network), -1, -2)
            if (draft.text.isNotEmpty()) showPendingSource()
            controls.slot(key(ui.getString(R.string.latex_mode_cancel), true) { exit(this) }, 0.8f)
            controls.slot(key(ui.getString(R.string.latex_article_choose)) { choose(LatexInput.Mode.ARTICLE) }, 1.3f)
            controls.slot(key(ui.getString(R.string.latex_mode_allow)) { choose(LatexInput.Mode.FORMULA) }, 1.3f)
        } else {
            if (draft.article) {
                source.isSingleLine = false
                source.setHint(R.string.latex_article_example)
                if (source.parent == null) articleSource.addView(source, -1, -2)
                controls.slot(articleSource, 5f, if (landscape) 44 else 74)
                articleTools.slot(key(ui.getString(R.string.latex_article_paste), true) { pasteArticle() })
                articleTools.slot(key(ui.getString(R.string.latex_article_newline), true) { insert("\n") })
                articleTools.slot(key(ui.getString(R.string.latex_article_render)) { edited(explicit = true) }, 1.5f)
            } else {
                controls.slot(source, 5f)
            }
            controls.slot(key(ui.getString(R.string.latex_mode_source), true) {
                if (draft.text.isNotBlank()) {
                    if (connection.commitText(draft.text, 1)) exit(this) else ui.toast(R.string.latex_mode_failed)
                }
            }, 1.45f)
            controls.slot(key("×", true) { exit(this) }.apply {
                contentDescription = ui.getString(R.string.latex_mode_close)
            })
            showSource()
            display()
        }
        keys.refreshColors()
    }

    private fun choose(mode: LatexInput.Mode) {
        if (draft.mode != null) return
        if (!LatexPlugin.available(service)) {
            ui.toast(R.string.latex_plugin_unavailable)
            exit(this)
            return
        }
        draft.choose(mode)
        refreshColors()
        edited()
    }

    // Only an explicit tap can import plain text. Do not resolve URIs or forward a clip to the plugin.
    private fun pasteArticle() {
        if (!draft.article || !active()) return
        val text = ClipboardReadSafety.readOrNull {
            val clip = clipboardManager.primaryClip ?: return@readOrNull null
            if (clip.itemCount == 0 || ClipboardReadSafety.sensitiveOrUnreadable(clip)) return@readOrNull null
            clip.getItemAt(0).text
        }
        if (!active()) return
        when {
            text.isNullOrEmpty() -> ui.toast(R.string.latex_article_no_text)
            text.length > 2 * draft.limit || !draft.insert(text.toString()) -> ui.toast(R.string.latex_article_limit)
            else -> edited()
        }
    }

    private fun insert(value: String) {
        val inserted = if (value == "$$" || value == "{}") draft.insertPair(value) else draft.insert(value)
        if (inserted) edited() else ui.toast(if (draft.article) R.string.latex_article_limit else R.string.latex_mode_limit)
    }

    private fun move(direction: Int, steps: Int) {
        repeat(steps) { draft.step(direction) }
        showSource()
    }

    private fun delete() {
        if (draft.backspace()) edited()
    }

    private fun showSource() {
        val i = draft.cursor
        source.text = if (draft.text.isEmpty()) "" else SpannableStringBuilder(draft.text).apply {
            insert(i, "│")
            setSpan(ForegroundColorSpan(colors.keyTextOn(colors.keyboardBackColor)), i, i + 1, 0)
        }
        source.doOnLayout {
            if (disposed) return@doOnLayout
            if (draft.article) {
                val layout = source.layout ?: return@doOnLayout
                val line = layout.getLineForOffset(draft.cursor)
                val top = source.totalPaddingTop + layout.getLineTop(line)
                val bottom = source.totalPaddingTop + layout.getLineBottom(line)
                val y = articleSource.scrollY
                if (top < y) articleSource.scrollTo(0, top)
                else if (bottom > y + articleSource.height) articleSource.scrollTo(0, bottom - articleSource.height)
            } else {
                source.bringPointIntoView(draft.cursor)
            }
        }
    }

    private fun showPendingSource() {
        if (source.parent == null) root.addView(source, 2, LinearLayout.LayoutParams(-1, service.dp(if (landscape) 30 else 40)))
        showSource()
    }

    private fun edited(explicit: Boolean = false) {
        renderJob?.cancel()
        preview = null
        if (draft.mode == null) {
            // Typing ahead is local. Keep both the disclosure and buttons on screen.
            showPendingSource()
            return
        }
        showSource()
        if (!draft.shouldRender(explicit)) {
            display()
            if (explicit) ui.toast(R.string.latex_article_empty)
            return
        }
        val content = draft.text
        display(R.string.latex_mode_waiting)
        renderJob = service.lifecycleScope.launch {
            if (!draft.article) delay(420)
            if (!active()) return@launch
            val result = LatexRenderer.render(service.applicationContext, content, draft.article, ::current)
            if (!active() || draft.text != content) return@launch
            preview = result
            display(if (draft.article) R.string.latex_article_error else R.string.latex_mode_error)
        }
    }

    private fun display(message: Int = R.string.latex_mode_start) {
        candidate.removeAllViews()
        val value = preview
        if (draft.article && value == null && message == R.string.latex_mode_start) return
        val height = when {
            landscape -> 48
            draft.article -> 118
            else -> 76
        }
        if (value == null) {
            candidate.slot(label(message).apply {
                if (message == R.string.latex_mode_error) setOnClickListener { if (active()) edited() }
            }, height = height)
            return
        }
        val image = ImageView(ui).apply {
            setBackgroundColor(Color.WHITE)
            scaleType = ImageView.ScaleType.FIT_CENTER
            adjustViewBounds = draft.article
            setImageBitmap(value.bitmap)
            contentDescription = ui.getString(R.string.latex_mode_insert)
            setOnClickListener { send(value, share = false) }
        }
        // Fit a long page to the available width and let the user read it by scrolling.
        val view = if (draft.article) ScrollView(ui).apply {
            isFillViewport = true
            addView(image, -1, -2)
        } else image
        candidate.slot(view, height = height)
    }

    private fun send(value: LatexRenderer.Preview, share: Boolean) {
        if (!active() || preview !== value || delivery?.isActive == true) return
        delivery = service.lifecycleScope.launch {
            val valid = { active() && preview === value }
            val success = if (share) {
                LatexImage.share(service, value.png, valid)
            } else {
                LatexImage.insert(service, info, connection, value.png, valid)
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
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> exit(this)
            KeyEvent.KEYCODE_DEL -> delete()
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                val direction = if (event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT) -1 else 1
                move(direction, 1)
            }
            KeyEvent.KEYCODE_ENTER -> if (draft.article) insert("\n")
            else -> {
                val code = event.unicodeChar
                if (!Character.isValidCodePoint(code) || Character.isISOControl(code)) return true
                insert(String(Character.toChars(code)))
            }
        }
        return true
    }

    fun dispose() {
        disposed = true
        renderJob?.cancel()
        delivery?.cancel()
        preview = null
        root.removeAllViews()
    }
}
