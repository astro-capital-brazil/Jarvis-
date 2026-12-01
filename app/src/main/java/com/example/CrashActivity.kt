package com.example

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class CrashActivity : Activity() {

    private var errorMessage: String = ""
    private var fullStackTrace: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        errorMessage = intent?.getStringExtra(EXTRA_ERROR_MESSAGE)
            ?.takeIf { it.isNotBlank() }
            ?: "Unknown crash error"

        fullStackTrace = intent?.getStringExtra(EXTRA_STACK_TRACE)
            ?.takeIf { it.isNotBlank() }
            ?: "No stacktrace available"

        val density = resources.displayMetrics.density
        fun dp(value: Int): Int = (value * density).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.WHITE)
            setPadding(dp(20), dp(24), dp(20), dp(20))
            fitsSystemWindows = true
        }

        root.setOnApplyWindowInsetsListener { view, insets ->
            @Suppress("DEPRECATION")
            val topInset = insets.systemWindowInsetTop
            @Suppress("DEPRECATION")
            val bottomInset = insets.systemWindowInsetBottom
            view.setPadding(
                dp(20),
                maxOf(dp(24), topInset + dp(12)),
                dp(20),
                maxOf(dp(20), bottomInset + dp(12))
            )
            insets
        }

        val titleView = TextView(this).apply {
            text = "JARVIS CRASH DETECTED"
            setTextColor(Color.parseColor("#B00020"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, 0, 0, dp(12))
        }
        root.addView(titleView)

        val buttonRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.START
            setPadding(0, 0, 0, dp(14))
        }

        val copyButton = Button(this).apply {
            text = "Copy Error"
            setAllCaps(false)
            minimumHeight = dp(48)
            contentDescription = "Copy error message and full stacktrace"
        }
        copyButton.setOnClickListener {
            val fullReport = buildReportText(errorMessage, fullStackTrace)
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("JARVIS Crash Report", fullReport))
            Toast.makeText(this, "Error & stacktrace copied", Toast.LENGTH_SHORT).show()
            copyButton.text = "Copied!"
        }

        val restartButton = Button(this).apply {
            text = "Restart App"
            setAllCaps(false)
            minimumHeight = dp(48)
            contentDescription = "Restart JARVIS"
            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = dp(12)
            }
            layoutParams = params
        }
        restartButton.setOnClickListener {
            val launchIntent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            }
            startActivity(launchIntent)
            finish()
        }

        buttonRow.addView(copyButton)
        buttonRow.addView(restartButton)
        root.addView(buttonRow)

        val scrollView = ScrollView(this).apply {
            isFillViewport = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            setBackgroundColor(Color.parseColor("#F5F7FA"))
        }

        val detailsTextView = TextView(this).apply {
            id = View.generateViewId()
            text = buildReportText(errorMessage, fullStackTrace)
            setTextColor(Color.parseColor("#111111"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
            setPadding(dp(14), dp(14), dp(14), dp(14))
            setLineSpacing(dp(4).toFloat(), 1.0f)
        }

        scrollView.addView(detailsTextView)
        root.addView(scrollView)
        setContentView(root)
    }

    companion object {
        const val EXTRA_ERROR_MESSAGE = "extra_error_message"
        const val EXTRA_STACK_TRACE = "extra_stack_trace"

        fun buildReportText(errorMessage: String, fullStackTrace: String): String {
            return buildString {
                appendLine("1. ERROR MESSAGE:")
                appendLine(errorMessage)
                appendLine()
                appendLine("2. FULL STACKTRACE:")
                appendLine(fullStackTrace)
            }
        }
    }
}
