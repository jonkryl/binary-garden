package com.jonkryl.binarygarden

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

internal class GardenTutorial(
    private val activity: Activity,
    startStep: Int,
    private val onFinished: () -> Unit,
) {
    private data class Example(
        val instruction: Int,
        val feedback: Int,
        val row: List<Int>,
        val focus: Int,
        val answer: Int,
        val comparison: List<Int>? = null,
    )

    private val examples = listOf(
        Example(R.string.tutorial_triple, R.string.tutorial_retry_triple, listOf(0, 0, -1, 1, 0, 1), 2, 1),
        Example(R.string.tutorial_balance, R.string.tutorial_retry_balance, listOf(1, 0, 1, 1, 0, -1), 5, 0),
        Example(
            R.string.tutorial_unique, R.string.tutorial_retry_unique, listOf(0, 1, -1, 0, -1, 1), 2, 0,
            comparison = listOf(0, 1, 1, 0, 0, 1),
        ),
    )
    var step: Int = startStep.coerceIn(examples.indices)
        private set
    private lateinit var content: LinearLayout
    private lateinit var dialog: AlertDialog
    private val green = Color.rgb(33, 100, 77)
    private val ink = Color.rgb(34, 51, 47)
    private fun dp(value: Int) = (value * activity.resources.displayMetrics.density).toInt()

    fun show() {
        content = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(4))
        }
        val scroll = ScrollView(activity).apply { addView(content) }
        dialog = AlertDialog.Builder(activity).setTitle(R.string.tutorial_title).setView(scroll)
            .setNegativeButton(R.string.tutorial_skip) { _, _ -> onFinished() }
            .setOnCancelListener { onFinished() }
            .create()
        render()
        dialog.show()
    }

    fun dismiss() {
        if (::dialog.isInitialized) dialog.dismiss()
    }

    private fun render() {
        val example = examples[step]
        content.removeAllViews()
        content.addView(label(activity.getString(R.string.tutorial_progress, step + 1, examples.size), 13f).apply {
            setTextColor(green)
            setTypeface(typeface, Typeface.BOLD)
        })
        content.addView(label(activity.getString(example.instruction), 17f).apply {
            setPadding(0, dp(8), 0, dp(12))
        })
        example.comparison?.let { content.addView(row(it)) }
        content.addView(row(example.row, example.focus))

        val feedback = label("", 14f).apply {
            visibility = View.GONE
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            setPadding(0, dp(8), 0, 0)
        }
        content.addView(feedback)
        val actions = LinearLayout(activity).apply { setPadding(0, dp(12), 0, 0) }
        for (value in 0..1) {
            val button = Button(activity).apply {
                id = if (value == 0) R.id.tutorial_value_0 else R.id.tutorial_value_1
                text = value.toString()
                textSize = 21f
                minWidth = 0
                minHeight = dp(48)
                setTextColor(green)
                setOnClickListener {
                    if (value != example.answer) {
                        feedback.setText(example.feedback)
                        feedback.visibility = View.VISIBLE
                    } else if (step < examples.lastIndex) {
                        step++
                        render()
                    } else {
                        onFinished()
                        dialog.dismiss()
                    }
                }
            }
            actions.addView(button, LinearLayout.LayoutParams(0, -2, 1f))
        }
        content.addView(actions)
    }

    private fun row(values: List<Int>, focus: Int? = null) = LinearLayout(activity).apply {
        layoutDirection = View.LAYOUT_DIRECTION_LTR
        values.forEachIndexed { index, value ->
            val selected = index == focus
            val cell = label(if (value < 0) "□" else value.toString(), 20f).apply {
                gravity = Gravity.CENTER
                if (selected) {
                    id = R.id.tutorial_focus
                    contentDescription = activity.getString(R.string.tutorial_focus)
                }
                background = GradientDrawable().apply {
                    cornerRadius = dp(8).toFloat()
                    setColor(when {
                        selected -> Color.rgb(255, 239, 191)
                        value < 0 -> Color.WHITE
                        else -> Color.rgb(221, 239, 226)
                    })
                    setStroke(dp(if (selected) 2 else 1), if (selected) green else Color.rgb(204, 221, 208))
                }
            }
            addView(cell, LinearLayout.LayoutParams(0, dp(46), 1f).apply {
                setMargins(dp(2), dp(2), dp(2), dp(2))
            })
        }
    }

    private fun label(value: String, size: Float) = TextView(activity).apply {
        text = value
        textSize = size
        setTextColor(ink)
    }
}
