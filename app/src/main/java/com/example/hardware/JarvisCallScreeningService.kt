package com.example.hardware

import android.os.Build
import android.telecom.Call
import android.telecom.CallScreeningService
import android.util.Log
import com.example.data.JarvisVaultRepository
import com.example.model.TimetableEntry
import com.example.viewmodel.JarvisCallButlerEngine

private const val TAG = "JarvisCallButler"

/**
 * Upgrade 18: JARVIS Call Butler.
 * During active MAU classes (from Timetable), auto-silences/rejects calls 1 & 2 from a caller,
 * and allows the 3rd repeated call within 20 minutes to break through as urgent.
 */
class JarvisCallScreeningService : CallScreeningService() {

    companion object {
        @Volatile
        var cachedTimetableSnapshot: List<TimetableEntry> = emptyList()

        var onCallScreenedCallback: ((caller: String, count: Int, action: String, isUrgent: Boolean) -> Unit)? = null
    }

    override fun onScreenCall(callDetails: Call.Details) {
        val vault = JarvisVaultRepository(applicationContext)
        val butlerEnabled = vault.settings.value.callButlerEnabled
        val rawNumber = callDetails.handle?.schemeSpecificPart?.takeIf { it.isNotBlank() } ?: "Unknown Caller"
        val displayCaller = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            callDetails.callerDisplayName?.takeIf { it.isNotBlank() } ?: rawNumber
        } else {
            rawNumber
        }

        val decision = JarvisCallButlerEngine.evaluateIncomingCall(
            callerKey = displayCaller,
            timetable = cachedTimetableSnapshot,
            butlerEnabled = butlerEnabled
        )

        val responseBuilder = CallResponse.Builder()
        if (decision.shouldAutoReject) {
            responseBuilder
                .setDisallowCall(true)
                .setRejectCall(true)
                .setSkipCallLog(false)
                .setSkipNotification(false)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                responseBuilder.setSilenceCall(true)
            }
            vault.addCallButlerLog(
                callerName = displayCaller,
                callCount = decision.callCountInWindow,
                actionTaken = "Auto-declined during ${decision.activeCourseCode ?: "class"} (attempt #${decision.callCountInWindow})"
            )
            runCatching {
                com.example.intelligence.BusyAndScheduleIntelligenceEngine
                    .getInstance(applicationContext)
                    .recordMissedOrDeclinedCall(
                        callerName = displayCaller,
                        phoneNumber = rawNumber,
                        duringCourse = decision.activeCourseCode
                    )
            }
            onCallScreenedCallback?.invoke(
                displayCaller,
                decision.callCountInWindow,
                decision.bossNotificationText,
                false
            )
        } else {
            responseBuilder.setDisallowCall(false)
            if (decision.isUrgentEscalation) {
                vault.addCallButlerLog(
                    callerName = displayCaller,
                    callCount = decision.callCountInWindow,
                    actionTaken = "Urgent 3rd call allowed through during ${decision.activeCourseCode ?: "schedule"}"
                )
                onCallScreenedCallback?.invoke(
                    displayCaller,
                    decision.callCountInWindow,
                    decision.bossNotificationText,
                    true
                )
            }
        }

        Log.d(TAG, "Screened call from $displayCaller -> reject=${decision.shouldAutoReject}, urgent=${decision.isUrgentEscalation}")
        respondToCall(callDetails, responseBuilder.build())
    }
}
