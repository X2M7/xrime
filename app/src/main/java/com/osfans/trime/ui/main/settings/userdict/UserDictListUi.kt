/*
 * SPDX-FileCopyrightText: 2015 - 2026 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ui.main.settings.userdict

import android.content.Context
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.doOnAttach
import androidx.recyclerview.widget.ConcatAdapter
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.snackbar.Snackbar
import com.osfans.trime.R
import splitties.dimensions.dp
import splitties.resources.styledColor
import splitties.views.backgroundColor
import splitties.views.bottomPadding
import splitties.views.dsl.coordinatorlayout.coordinatorLayout
import splitties.views.dsl.coordinatorlayout.defaultLParams
import splitties.views.dsl.core.Ui
import splitties.views.dsl.core.add
import splitties.views.dsl.core.matchParent
import splitties.views.dsl.recyclerview.recyclerView
import splitties.views.recyclerview.verticalLayoutManager

class UserDictListUi(
    override val ctx: Context,
    entries: Array<String>,
    initMoreButton: (ImageButton.(String) -> Unit) = {},
) : Ui {
    val importButton = Button(ctx).apply {
        setText(R.string.settings_import_dictionary)
        isAllCaps = false
    }
    val phraseButton = Button(ctx).apply {
        setText(R.string.userdict_phrases)
        isAllCaps = false
    }
    val snapshotButton = Button(ctx).apply {
        setText(R.string.userdict_merge_snapshot)
        isAllCaps = false
    }

    fun setActionsEnabled(enabled: Boolean) {
        importButton.isEnabled = enabled
        phraseButton.isEnabled = enabled
        snapshotButton.isEnabled = enabled
    }

    fun showSnackBar(text: String) {
        Snackbar.make(root, text, Snackbar.LENGTH_SHORT).show()
    }

    // Keep the actions reachable in landscape and with large accessibility fonts.
    private val actions = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        override fun getItemCount() = 1

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val header = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = RecyclerView.LayoutParams(matchParent, ViewGroup.LayoutParams.WRAP_CONTENT)
                setPadding(ctx.dp(12), ctx.dp(8), ctx.dp(12), ctx.dp(8))
            }
            return object : RecyclerView.ViewHolder(header) {}
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val header = holder.itemView as LinearLayout
            header.removeAllViews()
            header.addView(importButton)
            header.addView(TextView(ctx).apply {
                setText(R.string.settings_dictionary_format)
                setPadding(ctx.dp(8), ctx.dp(4), ctx.dp(8), ctx.dp(12))
            })
            header.addView(phraseButton)
            header.addView(snapshotButton)
        }

        override fun onViewRecycled(holder: RecyclerView.ViewHolder) {
            (holder.itemView as LinearLayout).removeAllViews()
        }
    }

    val adapter = UserDictListAdapter(entries.toList(), initMoreButton)

    private val list = recyclerView {
        layoutManager = verticalLayoutManager()
        adapter = ConcatAdapter(actions, this@UserDictListUi.adapter)
        clipToPadding = false
    }

    override val root = coordinatorLayout {
        backgroundColor = styledColor(android.R.attr.colorBackground)
        add(list, defaultLParams {
            height = matchParent
            width = matchParent
        })
        ViewCompat.setOnApplyWindowInsetsListener(this) { _, insets ->
            list.bottomPadding = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
            insets
        }
        doOnAttach { ViewCompat.requestApplyInsets(this) }
    }
}
