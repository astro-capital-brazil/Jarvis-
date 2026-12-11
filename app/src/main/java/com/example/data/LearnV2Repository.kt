package com.example.data

import android.content.Context
import com.example.model.AssessmentType
import com.example.model.DifficultyLevel
import com.example.model.LearnAttemptRecord
import com.example.model.LearnQuestionFeedback
import com.example.model.StudyMessage
import com.example.model.StudyPersona
import com.example.model.StudySession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private const val LEARN_PREFS = "jarvis_learn_v2_prefs"
private const val KEY_STUDY_SESSIONS = "study_sessions_v2"
private const val KEY_LEARN_HISTORY = "learn_history_v2"
private const val KEY_ACTIVE_STUDY_ID = "active_study_session_id"

/**
 * Phone-first unlimited local persistence for ALL Study sessions, Quizzes, Tests, and Exams.
 */
class LearnV2Repository(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(LEARN_PREFS, Context.MODE_PRIVATE)

    private val _studySessions = MutableStateFlow(loadStudySessions())
    val studySessions: StateFlow<List<StudySession>> = _studySessions.asStateFlow()

    private val _activeStudySessionId = MutableStateFlow(
        prefs.getString(KEY_ACTIVE_STUDY_ID, null)?.takeIf { id ->
            _studySessions.value.any { it.id == id }
        } ?: _studySessions.value.firstOrNull()?.id
    )
    val activeStudySessionId: StateFlow<String?> = _activeStudySessionId.asStateFlow()

    private val _learnHistory = MutableStateFlow(loadLearnHistory())
    val learnHistory: StateFlow<List<LearnAttemptRecord>> = _learnHistory.asStateFlow()

    fun setActiveStudySession(sessionId: String?) {
        _activeStudySessionId.value = sessionId
        prefs.edit().putString(KEY_ACTIVE_STUDY_ID, sessionId).apply()
    }

    fun createNewStudySession(
        title: String = "New Study",
        pdfId: String? = null,
        pdfTitle: String? = null,
        persona: StudyPersona = StudyPersona.JARVIS_1_0
    ): StudySession {
        val session = StudySession(
            id = UUID.randomUUID().toString(),
            title = title.take(70),
            pdfId = pdfId,
            pdfTitle = pdfTitle,
            persona = persona,
            messages = emptyList(),
            updatedAtMillis = System.currentTimeMillis()
        )
        val updated = listOf(session) + _studySessions.value
        _studySessions.value = updated
        saveStudySessions(updated)
        setActiveStudySession(session.id)
        return session
    }

    fun upsertStudySession(session: StudySession) {
        val current = _studySessions.value.filterNot { it.id == session.id }
        val updated = listOf(session.copy(updatedAtMillis = System.currentTimeMillis())) + current
        _studySessions.value = updated
        saveStudySessions(updated)
    }

    fun deleteStudySession(sessionId: String) {
        val updated = _studySessions.value.filterNot { it.id == sessionId }
        _studySessions.value = updated
        saveStudySessions(updated)
        if (_activeStudySessionId.value == sessionId) {
            setActiveStudySession(updated.firstOrNull()?.id)
        }
    }

    fun editAndTruncateStudyMessage(sessionId: String, messageId: String, editedText: String): StudySession? {
        val clean = editedText.trim()
        if (clean.isEmpty()) return null
        val target = _studySessions.value.firstOrNull { it.id == sessionId } ?: return null
        val idx = target.messages.indexOfFirst { it.id == messageId }
        if (idx < 0) return null
        val updatedMessages = target.messages.take(idx + 1).mapIndexed { i, m ->
            if (i == idx) m.copy(text = clean, isEdited = true) else m
        }
        val updatedSession = target.copy(
            messages = updatedMessages,
            awaitingUnderstandConfirm = false,
            updatedAtMillis = System.currentTimeMillis()
        )
        upsertStudySession(updatedSession)
        return updatedSession
    }

    fun appendAttemptRecord(record: LearnAttemptRecord) {
        val updated = listOf(record) + _learnHistory.value
        _learnHistory.value = updated
        saveLearnHistory(updated)
    }

    private fun loadStudySessions(): List<StudySession> {
        val raw = prefs.getString(KEY_STUDY_SESSIONS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                val msgsArr = obj.optJSONArray("messages") ?: JSONArray()
                val msgs = (0 until msgsArr.length()).map { m ->
                    val mo = msgsArr.getJSONObject(m)
                    StudyMessage(
                        id = mo.optString("id"),
                        isFromUser = mo.optBoolean("isFromUser", true),
                        text = mo.optString("text"),
                        attachmentLabel = mo.optString("attachmentLabel").takeIf { it.isNotBlank() },
                        attachmentPath = mo.optString("attachmentPath").takeIf { it.isNotBlank() },
                        attachmentMimeType = mo.optString("attachmentMimeType").takeIf { it.isNotBlank() },
                        isEdited = mo.optBoolean("isEdited", false),
                        timestampMillis = mo.optLong("timestampMillis", System.currentTimeMillis())
                    )
                }
                StudySession(
                    id = obj.optString("id"),
                    title = obj.optString("title", "Study Session"),
                    pdfId = obj.optString("pdfId").takeIf { it.isNotBlank() },
                    pdfTitle = obj.optString("pdfTitle").takeIf { it.isNotBlank() },
                    persona = StudyPersona.fromRaw(obj.optString("persona")),
                    messages = msgs,
                    currentConceptIndex = obj.optInt("currentConceptIndex", 0),
                    awaitingUnderstandConfirm = obj.optBoolean("awaitingUnderstandConfirm", false),
                    activeConceptTitle = obj.optString("activeConceptTitle", ""),
                    updatedAtMillis = obj.optLong("updatedAtMillis", System.currentTimeMillis())
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun saveStudySessions(list: List<StudySession>) {
        val arr = JSONArray()
        list.forEach { s ->
            val msgsArr = JSONArray()
            s.messages.forEach { m ->
                msgsArr.put(JSONObject().apply {
                    put("id", m.id)
                    put("isFromUser", m.isFromUser)
                    put("text", m.text)
                    put("attachmentLabel", m.attachmentLabel.orEmpty())
                    put("attachmentPath", m.attachmentPath.orEmpty())
                    put("attachmentMimeType", m.attachmentMimeType.orEmpty())
                    put("isEdited", m.isEdited)
                    put("timestampMillis", m.timestampMillis)
                })
            }
            arr.put(JSONObject().apply {
                put("id", s.id)
                put("title", s.title)
                put("pdfId", s.pdfId.orEmpty())
                put("pdfTitle", s.pdfTitle.orEmpty())
                put("persona", s.persona.name)
                put("messages", msgsArr)
                put("currentConceptIndex", s.currentConceptIndex)
                put("awaitingUnderstandConfirm", s.awaitingUnderstandConfirm)
                put("activeConceptTitle", s.activeConceptTitle)
                put("updatedAtMillis", s.updatedAtMillis)
            })
        }
        prefs.edit().putString(KEY_STUDY_SESSIONS, arr.toString()).apply()
    }

    private fun loadLearnHistory(): List<LearnAttemptRecord> {
        val raw = prefs.getString(KEY_LEARN_HISTORY, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                val fbArr = obj.optJSONArray("feedbacks") ?: JSONArray()
                val feedbacks = (0 until fbArr.length()).map { f ->
                    val fo = fbArr.getJSONObject(f)
                    LearnQuestionFeedback(
                        questionIndex = fo.optInt("questionIndex", f + 1),
                        prompt = fo.optString("prompt"),
                        userAnswer = fo.optString("userAnswer"),
                        correctAnswer = fo.optString("correctAnswer"),
                        earnedMark = fo.optInt("earnedMark", 0),
                        isCorrect = fo.optBoolean("isCorrect", false),
                        explanation = fo.optString("explanation"),
                        mistakeNote = fo.optString("mistakeNote"),
                        nextTimeTip = fo.optString("nextTimeTip"),
                        pageCitation = fo.optString("pageCitation")
                    )
                }
                LearnAttemptRecord(
                    id = obj.optString("id"),
                    type = AssessmentType.fromRaw(obj.optString("type")),
                    pdfTitle = obj.optString("pdfTitle"),
                    difficulty = DifficultyLevel.fromRaw(obj.optString("difficulty")),
                    score = obj.optInt("score", 0),
                    totalMarks = obj.optInt("totalMarks", 0),
                    percent = obj.optInt("percent", 0),
                    timeUsedSeconds = obj.optInt("timeUsedSeconds", 0),
                    timestampMillis = obj.optLong("timestampMillis", System.currentTimeMillis()),
                    dateLabel = obj.optString("dateLabel", ""),
                    feedbacks = feedbacks
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun saveLearnHistory(list: List<LearnAttemptRecord>) {
        val arr = JSONArray()
        list.forEach { r ->
            val fbArr = JSONArray()
            r.feedbacks.forEach { fb ->
                fbArr.put(JSONObject().apply {
                    put("questionIndex", fb.questionIndex)
                    put("prompt", fb.prompt)
                    put("userAnswer", fb.userAnswer)
                    put("correctAnswer", fb.correctAnswer)
                    put("earnedMark", fb.earnedMark)
                    put("isCorrect", fb.isCorrect)
                    put("explanation", fb.explanation)
                    put("mistakeNote", fb.mistakeNote)
                    put("nextTimeTip", fb.nextTimeTip)
                    put("pageCitation", fb.pageCitation)
                })
            }
            arr.put(JSONObject().apply {
                put("id", r.id)
                put("type", r.type.name)
                put("pdfTitle", r.pdfTitle)
                put("difficulty", r.difficulty.name)
                put("score", r.score)
                put("totalMarks", r.totalMarks)
                put("percent", r.percent)
                put("timeUsedSeconds", r.timeUsedSeconds)
                put("timestampMillis", r.timestampMillis)
                put("dateLabel", r.dateLabel)
                put("feedbacks", fbArr)
            })
        }
        prefs.edit().putString(KEY_LEARN_HISTORY, arr.toString()).apply()
    }
}
