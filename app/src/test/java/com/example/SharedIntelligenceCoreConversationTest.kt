package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.JarvisMemoryManager
import com.example.intelligence.EngineeredLocalReasoningProvider
import com.example.intelligence.IntelligenceSurface
import com.example.intelligence.JarvisIntentKind
import com.example.intelligence.QualityControlGate
import com.example.intelligence.SharedConversationTurn
import com.example.intelligence.SharedIntelligenceCore
import com.example.model.ChatMessageRecord
import com.example.model.JarvisMode
import com.example.model.MemoryCategory
import com.example.model.MessageSender
import com.example.model.PdfVaultItem
import com.example.model.StudyMessage
import com.example.model.StudyPersona
import com.example.model.StudySession
import com.example.model.UserProfileMemory
import com.example.model.VoiceStyle
import com.example.viewmodel.JarvisOfflineBrain
import com.example.viewmodel.LearnV2Engine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SharedIntelligenceCoreConversationTest {

    private lateinit var context: Context
    private lateinit var memoryManager: JarvisMemoryManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("jarvis_persistent_memory_store_v2", Context.MODE_PRIVATE).edit().clear().commit()
        memoryManager = JarvisMemoryManager.getInstance(context)
    }

    @Test
    fun `casual greetings across Study with J and Offline Brain reply naturally without fake lessons or bio dumps`() {
        val greetings = listOf("hi man", "hello dude", "yo chief", "Hey Jarvis", "how far boss")
        val studySession = StudySession(id = "s1", title = "New Study", persona = StudyPersona.JARVIS_2_1)
        val profile = UserProfileMemory(
            userName = "Elijah",
            school = "MAU Yola",
            courses = "MEE 201",
            friends = "Imam, Usman"
        )

        greetings.forEach { greeting ->
            val studyAnalysis = SharedIntelligenceCore.analyzeTurn(
                surface = IntelligenceSurface.STUDY_TUTOR,
                rawInput = greeting,
                sessionTurns = emptyList(),
                memoryManager = memoryManager,
                isOnline = false,
                offlineForced = true
            )
            assertEquals("Expected GREETING for \"$greeting\"", JarvisIntentKind.GREETING, studyAnalysis.intentKind)
            assertTrue(studyAnalysis.relevantMemories.isEmpty())

            val studyReply = LearnV2Engine.buildOfflineStudyReply(studySession, greeting, null, precomputedAnalysis = studyAnalysis)
            assertFalse("Study reply should never lecture on \"$greeting\"", studyReply.replyText.contains("Core Idea of", ignoreCase = true))
            assertFalse(studyReply.replyText.contains("Do you understand this part?", ignoreCase = true))
            assertFalse(studyReply.awaitingUnderstandConfirm)

            val offlineReply = JarvisOfflineBrain.buildReply(
                userText = greeting,
                mode = JarvisMode.NORMAL,
                memory = profile,
                memoryManager = memoryManager
            )
            assertFalse(offlineReply.contains("Imam"))
            assertFalse(offlineReply.contains("Core Idea of", ignoreCase = true))
        }
    }

    @Test
    fun `ambiguous or incomplete prompts trigger clarification instead of hallucinating lessons`() {
        val studySession = StudySession(id = "s2", title = "New Study", persona = StudyPersona.JARVIS_2_1)
        listOf("explain", "compare", "solve it").forEach { vague ->
            val analysis = SharedIntelligenceCore.analyzeTurn(
                surface = IntelligenceSurface.STUDY_TUTOR,
                rawInput = vague,
                sessionTurns = emptyList(),
                memoryManager = memoryManager
            )
            assertEquals(JarvisIntentKind.AMBIGUOUS_OR_INCOMPLETE, analysis.intentKind)
            assertNotNull(analysis.clarificationQuestion)

            val studyReply = LearnV2Engine.buildOfflineStudyReply(studySession, vague, null, precomputedAnalysis = analysis)
            assertFalse(studyReply.replyText.contains("Core Idea of", ignoreCase = true))
            assertFalse(studyReply.awaitingUnderstandConfirm)

            val offlineReply = JarvisOfflineBrain.buildReply(userText = vague, memoryManager = memoryManager)
            assertTrue(
                offlineReply.contains("clarify", ignoreCase = true) ||
                    offlineReply.contains("what", ignoreCase = true) ||
                    offlineReply.contains("equation", ignoreCase = true)
            )
        }
    }

    @Test
    fun `multi-turn coreference resolves ordinal points, simpler follow-ups, and session recaps accurately`() {
        val assistantList = """
            Heat transfer occurs through three main modes:
            1. Conduction through solid lattice vibrations and free electrons.
            2. Convection via bulk fluid motion carrying thermal energy across boundaries.
            3. Radiation emitted as electromagnetic waves requiring no medium.
        """.trimIndent()

        val history = listOf(
            ChatMessageRecord(sender = MessageSender.USER.name, text = "What are the modes of heat transfer?", mood = JarvisMode.STUDY.name),
            ChatMessageRecord(sender = MessageSender.JARVIS.name, text = assistantList, mood = JarvisMode.STUDY.name)
        )

        val secondPointReply = JarvisOfflineBrain.buildReply(
            userText = "explain the second one",
            recentMessages = history,
            memoryManager = memoryManager
        )
        assertTrue(secondPointReply.contains("point #2", ignoreCase = true) || secondPointReply.contains("Convection", ignoreCase = true))
        assertTrue(secondPointReply.contains("Convection", ignoreCase = true))

        val simplerReply = JarvisOfflineBrain.buildReply(
            userText = "make it simpler",
            recentMessages = history,
            memoryManager = memoryManager
        )
        assertTrue(simplerReply.contains("simpler terms", ignoreCase = true))

        val recapReply = JarvisOfflineBrain.buildReply(
            userText = "what did we discuss earlier?",
            recentMessages = history + ChatMessageRecord(
                sender = MessageSender.USER.name,
                text = "explain the second one",
                mood = JarvisMode.STUDY.name
            ),
            memoryManager = memoryManager
        )
        assertTrue(recapReply.contains("heat transfer", ignoreCase = true))
    }

    @Test
    fun `correction handling converts prior temperature to Kelvin and persists user rule`() {
        val turns = listOf(
            SharedConversationTurn(isUser = true, text = "What is room temperature?"),
            SharedConversationTurn(isUser = false, text = "Standard room temperature is 25.00°C.")
        )
        val analysis = SharedIntelligenceCore.analyzeTurn(
            surface = IntelligenceSurface.MAIN_CHAT,
            rawInput = "No, I meant in Kelvin",
            sessionTurns = turns,
            memoryManager = memoryManager
        )
        assertEquals(JarvisIntentKind.CORRECTION, analysis.intentKind)
        assertTrue(analysis.isCorrection)

        val reply = EngineeredLocalReasoningProvider.tryGenerateStructuredReply(
            analysis = analysis,
            sessionTurns = turns,
            profile = null,
            pdfs = emptyList(),
            tasks = emptyList(),
            timetable = emptyList(),
            voiceStyle = VoiceStyle.ENGLISH
        )
        assertNotNull(reply)
        assertTrue(reply!!.contains("298.15 K"))
        assertTrue(memoryManager.memories.value.any { it.content.contains("Kelvin", ignoreCase = true) })
    }

    @Test
    fun `session context stays isolated between Main Chat and Study while shared preferences persist`() {
        memoryManager.saveMemory(MemoryCategory.USER_PREFERENCES, "Answer Style", "Keep engineering answers step-by-step in SI units")

        val mainTurns = listOf(
            SharedConversationTurn(isUser = true, text = "Open Spotify and remind me about dentist"),
            SharedConversationTurn(isUser = false, text = "Opened Spotify.")
        )
        // Study starts with its own empty sessionTurns — Main Chat turns must NOT appear in Study session summary
        val studyTurn = SharedIntelligenceCore.analyzeTurn(
            surface = IntelligenceSurface.STUDY_TUTOR,
            rawInput = "what are my preferences?",
            sessionTurns = emptyList<StudyMessage>().let { SharedIntelligenceCore.studyMessagesToTurns(it) },
            memoryManager = memoryManager
        )
        assertFalse(studyTurn.compressedSessionSummary.contains("Spotify"))
        assertFalse(studyTurn.compressedSessionSummary.contains("dentist"))
        assertTrue(studyTurn.relevantMemories.any { it.content.contains("SI units") })

        // Suppress unused parameter warning via multi-turn Main Chat summary verification
        val longMainTurns = mainTurns + List(8) { idx ->
            SharedConversationTurn(isUser = idx % 2 == 0, text = "Main chat message #$idx about MEE 202 stress")
        }
        val mainAnalysis = SharedIntelligenceCore.analyzeTurn(
            surface = IntelligenceSurface.MAIN_CHAT,
            rawInput = "continue",
            sessionTurns = longMainTurns,
            memoryManager = memoryManager,
            pdfs = listOf(PdfVaultItem(id = "p1", title = "MEE_202.pdf", subject = "MEE 202", filePath = "", summaryText = "", pageCount = 5))
        )
        assertTrue(mainAnalysis.compressedSessionSummary.contains("Main chat message"))
    }

    @Test
    fun `offline mode reports honest web boundary and QualityControlGate blocks defective replies`() {
        val webAnalysis = SharedIntelligenceCore.analyzeTurn(
            surface = IntelligenceSurface.MAIN_CHAT,
            rawInput = "Search latest NBA scores today",
            sessionTurns = emptyList(),
            isOnline = false,
            offlineForced = true
        )
        val offlineWebReply = JarvisOfflineBrain.buildReply(
            userText = "Search latest NBA scores today",
            precomputedAnalysis = webAnalysis
        )
        assertTrue(offlineWebReply.contains("offline", ignoreCase = true))
        assertTrue(offlineWebReply.contains("never fabricate", ignoreCase = true) || offlineWebReply.contains("cannot", ignoreCase = true) || offlineWebReply.contains("can't", ignoreCase = true))

        // QualityControlGate catches greeting-as-lecture bug ("Core Idea of hi man")
        val greetAnalysis = SharedIntelligenceCore.analyzeTurn(
            surface = IntelligenceSurface.STUDY_TUTOR,
            rawInput = "hi man",
            sessionTurns = emptyList(),
            isOnline = true
        )
        val repairedGreeting = QualityControlGate.validateAndRefine(
            candidateReply = "Alright, let's break \"hi man\" down: Core Idea of hi man — Do you understand this part?",
            analysis = greetAnalysis,
            userName = "Boss"
        ) { "Hey Boss!" }
        assertFalse(repairedGreeting.contains("Core Idea of"))
        assertFalse(repairedGreeting.contains("Do you understand this part?"))
        assertTrue(repairedGreeting.contains("Boss"))

        // QualityControlGate catches leaked JSON error payload
        val repairedError = QualityControlGate.validateAndRefine(
            candidateReply = """{"error":"All configured AI providers failed"}""",
            analysis = greetAnalysis,
            userName = "Boss"
        ) { "Hey Boss! Fallback clean reply." }
        assertEquals("Hey Boss! Fallback clean reply.", repairedError)

        // QualityControlGate catches hallucinated live search when offline
        val repairedOfflineHallucination = QualityControlGate.validateAndRefine(
            candidateReply = "I just searched Google live search results from today: Lakers won.",
            analysis = webAnalysis,
            userName = "Boss"
        ) { "Offline fallback." }
        assertTrue(repairedOfflineHallucination.contains("offline", ignoreCase = true))
        assertFalse(repairedOfflineHallucination.contains("I just searched Google", ignoreCase = true))
    }
}
