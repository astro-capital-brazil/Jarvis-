package com.example

import android.app.Application
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

import androidx.compose.ui.test.performScrollTo

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w360dp-h820dp-xhdpi")
class CrashHandlerAndSimpleLaunchTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `main activity launches restored step 2 full app with live notifier and offline session`() {
        composeRule.waitForIdle()
        composeRule.onNodeWithText("J.A.R.V.I.S.").assertIsDisplayed()
        composeRule.onNodeWithTag("diag_notifier_bar").assertIsDisplayed()

        // Copy button directly on pinned notifier works cleanly
        composeRule.onNodeWithTag("diag_copy_button").performClick()
        val context = ApplicationProvider.getApplicationContext<Context>()
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val copied = clipboard.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
        assertTrue("Expected diagnostic log on clipboard, got: $copied", copied.contains("J.A.R.V.I.S. DEVICE DIAGNOSTIC LOG"))
        assertTrue("Expected per-module breakdown on clipboard, got: $copied", copied.contains("MODULE BREAKDOWN"))

        // Continue offline into clean main chat (diagnostic banner moved out of chat by default)
        composeRule.onNodeWithTag("continue_offline_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("main_hamburger_menu_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("chat_text_input").assertIsDisplayed()
        composeRule.onNodeWithTag("send_message_button").assertIsDisplayed()
        composeRule.onNodeWithTag("hey_jarvis_mic_button").assertIsDisplayed()

        // Navigate into Settings -> System Diagnostics where Live Diagnostic Notifier now lives
        composeRule.onNodeWithTag("main_hamburger_menu_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("menu_item_settings").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_tab_system").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("diag_notifier_bar").assertIsDisplayed()

        // Expand live diagnostic sheet & test filter pills
        composeRule.onNodeWithTag("diag_expand_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("diag_filter_pass").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("diag_filter_all").performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun `uncaught crash handler dispatches CrashActivity with error message and stacktrace`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val originalHandler = Thread.getDefaultUncaughtExceptionHandler()
        try {
            JarvisApplication.installCrashHandler(app)
            assertNotNull(Thread.getDefaultUncaughtExceptionHandler())

            val exception = IllegalStateException("Simulated TECNO Android 11 startup failure")
            val handled = JarvisApplication.handleUncaughtCrash(
                context = app,
                thread = Thread.currentThread(),
                throwable = exception,
                terminateProcess = false
            )
            assertTrue(handled)

            val startedIntent = shadowOf(app).nextStartedActivity
            assertNotNull("Expected CrashActivity to be started", startedIntent)
            assertEquals(CrashActivity::class.java.name, startedIntent.component?.className)

            val errMsg = startedIntent.getStringExtra(CrashActivity.EXTRA_ERROR_MESSAGE).orEmpty()
            val stack = startedIntent.getStringExtra(CrashActivity.EXTRA_STACK_TRACE).orEmpty()
            assertTrue(errMsg.contains("IllegalStateException"))
            assertTrue(errMsg.contains("Simulated TECNO Android 11 startup failure"))
            assertTrue(stack.contains("CrashHandlerAndSimpleLaunchTest"))
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(originalHandler)
        }
    }

    @Test
    fun `crash activity renders white screen with error message stacktrace and working copy button`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val crashIntent = Intent(context, CrashActivity::class.java).apply {
            putExtra(CrashActivity.EXTRA_ERROR_MESSAGE, "RuntimeException: Boom on startup")
            putExtra(CrashActivity.EXTRA_STACK_TRACE, "java.lang.RuntimeException: Boom on startup\n\tat com.example.MainActivity.onCreate(MainActivity.kt:25)")
        }

        val activity = Robolectric.buildActivity(CrashActivity::class.java, crashIntent).setup().get()
        val root = activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0)

        val bg = root.background as? ColorDrawable
        assertEquals(Color.WHITE, bg?.color)

        val texts = collectTexts(root)
        val combined = texts.joinToString("\n")
        assertTrue(combined.contains("RuntimeException: Boom on startup"))
        assertTrue(combined.contains("MainActivity.kt:25"))

        val copyButton = findButton(root, "Copy Error")
        assertNotNull("Copy Error button must exist", copyButton)
        copyButton!!.performClick()

        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val copiedText = clipboard.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
        assertTrue(copiedText.contains("RuntimeException: Boom on startup"))
        assertTrue(copiedText.contains("MainActivity.kt:25"))
    }

    private fun collectTexts(view: View): List<String> {
        val result = mutableListOf<String>()
        if (view is TextView && view !is Button) {
            result.add(view.text.toString())
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                result.addAll(collectTexts(view.getChildAt(i)))
            }
        }
        return result
    }

    private fun findButton(view: View, label: String): Button? {
        if (view is Button && view.text.toString() == label) {
            return view
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                val found = findButton(view.getChildAt(i), label)
                if (found != null) return found
            }
        }
        return null
    }
}
