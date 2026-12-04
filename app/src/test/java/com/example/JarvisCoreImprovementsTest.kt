package com.example

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.example.data.JarvisAiRepository
import com.example.data.JarvisMemoryManager
import com.example.data.JarvisPdfManager
import com.example.data.JarvisVaultRepository
import com.example.hardware.JarvisBackgroundService
import com.example.hardware.PhoneControlManager
import com.example.model.JarvisMode
import com.example.model.StudyMessage
import com.example.model.UserProfileMemory
import com.example.model.VoiceGender
import com.example.model.VoicePersona
import com.example.ui.FormattedBlock
import com.example.ui.JarvisFormattedContent
import com.example.ui.JarvisTextFormatter
import com.example.ui.theme.ArcCyan
import com.example.ui.theme.JarvisTheme
import com.example.viewmodel.JarvisOfflineBrain
import com.example.viewmodel.JarvisResearchClassifier
import com.example.viewmodel.LearnV2Coordinator
import kotlinx.coroutines.test.TestScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class JarvisCoreImprovementsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun `markdown and latex math normalizer converts headings rules superscripts subscripts fractions and preserves currency`() {
        val raw = """
            ### Kinematics Summary
            ---
            __Velocity__ satisfies $ v^2 = u^2 + 2as $ and \frac{1}{2}m v^2 + T_1 = \sqrt{2gh}.
            - Price estimate is $50 only and \pi \approx 3.14.
        """.trimIndent()

        val blocks = JarvisTextFormatter.parseBlocks(raw)
        assertTrue(blocks.any { it is FormattedBlock.Heading && it.text == "Kinematics Summary" })
        // Horizontal rule '---' must not appear as text
        assertFalse(blocks.any { it.toString().contains("---") })

        val normalized = JarvisTextFormatter.normalizeMathAndDelimiters(raw)
        assertTrue("Expected v² in: $normalized", normalized.contains("v²"))
        assertTrue("Expected u² in: $normalized", normalized.contains("u²"))
        assertTrue("Expected T₁ in: $normalized", normalized.contains("T₁"))
        assertTrue("Expected 1/2 in: $normalized", normalized.contains("1/2"))
        assertTrue("Expected √(2gh) in: $normalized", normalized.contains("√(2gh)"))
        assertTrue("Expected π ≈ in: $normalized", normalized.contains("π ≈"))
        assertTrue("Currency $50 must be preserved: $normalized", normalized.contains("$50"))
        assertFalse("Raw latex $ delimiter around math should be stripped", normalized.contains("$ v"))
    }

    @Test
    fun `formatted content composable renders headings and equations without raw ###`() {
        composeRule.setContent {
            JarvisTheme {
                JarvisFormattedContent(
                    text = "### Solution\n---\nArea = x^2 + \\pi r^2",
                    textColor = Color.White,
                    linkColor = ArcCyan
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Solution").assertIsDisplayed()
        composeRule.onNodeWithText("Area = x² + π r²").assertIsDisplayed()
    }

    @Test
    fun `background service calls startForeground immediately without RemoteServiceException`() {
        val controller = Robolectric.buildService(JarvisBackgroundService::class.java)
        val service = controller.create().startCommand(0, 0).get()
        assertNotNull(service)
        // Switching app foreground state should never crash
        JarvisBackgroundService.notifyAppForegroundState(context, false)
        JarvisBackgroundService.notifyAppForegroundState(context, true)
        controller.destroy()
    }

    @Test
    fun `bare image generation detector distinguishes vague vs specific prompts`() {
        assertTrue(JarvisResearchClassifier.isBareImageGenRequest("generate an image"))
        assertTrue(JarvisResearchClassifier.isBareImageGenRequest("Jarvis create a picture please"))
        assertFalse(JarvisResearchClassifier.isBareImageGenRequest("generate an image of futuristic Lagos skyline at sunset"))
    }

    @Test
    fun `voice persona catalog provides more than two distinct natural presets compatible with firestore rules`() {
        val entries = VoicePersona.entries
        assertTrue("Expected > 2 voice personas, found ${entries.size}", entries.size > 2)
        entries.forEach { persona ->
            assertTrue(persona.displayLabel.isNotBlank())
            assertTrue(persona.baseGender == VoiceGender.MALE || persona.baseGender == VoiceGender.FEMALE)
        }
    }

    @Test
    fun `learn coordinator stages study image without auto sending and manages reply target`() {
        val vault = JarvisVaultRepository(context)
        val coordinator = LearnV2Coordinator(
            appContext = context,
            vaultRepository = vault,
            pdfManager = JarvisPdfManager(context),
            aiRepository = JarvisAiRepository(),
            phoneControlManager = PhoneControlManager(context),
            scope = TestScope()
        )
        val sessionBefore = coordinator.activeStudySession.value
        val countBefore = sessionBefore?.messages?.size ?: 0

        val tmpFile = File(context.cacheDir, "test_study_diagram.png")
        val bmp = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        tmpFile.outputStream().use { out -> bmp.compress(Bitmap.CompressFormat.PNG, 100, out) }

        coordinator.attachStudyImage(Uri.fromFile(tmpFile))
        assertNotNull(coordinator.pendingStudyImage.value)
        assertEquals(countBefore, coordinator.activeStudySession.value?.messages?.size ?: 0)

        coordinator.clearPendingStudyImage()
        assertNull(coordinator.pendingStudyImage.value)

        val msg = StudyMessage(id = "m1", isFromUser = false, text = "Sample explanation")
        coordinator.setStudyReplyTarget(msg)
        assertEquals("m1", coordinator.replyingToStudyMessage.value?.id)
        coordinator.clearStudyReplyTarget()
        assertNull(coordinator.replyingToStudyMessage.value)
        tmpFile.delete()
    }

    @Test
    fun `offline brain responds naturally to simple hi without forcing unsolicited MEE physics`() {
        val reply = JarvisOfflineBrain.buildReply(
            userText = "hi",
            mode = JarvisMode.JIST,
            memory = UserProfileMemory(userName = "Elijah")
        )
        assertTrue(reply.isNotBlank())
        assertFalse("Should not inject unsolicited MEE 201 on greeting: $reply", reply.contains("MEE 201"))
        assertFalse("Should not inject unsolicited PHY lecture on greeting: $reply", reply.contains("Thermodynamics equation"))
    }

    @Test
    fun `memory manager persists explicit user correction rule`() {
        val mem = JarvisMemoryManager.getInstance(context)
        mem.recordExplicitCorrection("Always respond in simple Nigerian English first before equations")
        assertTrue(
            mem.memories.value.any {
                it.content.contains("Always respond in simple Nigerian English", ignoreCase = true)
            }
        )
    }
}
