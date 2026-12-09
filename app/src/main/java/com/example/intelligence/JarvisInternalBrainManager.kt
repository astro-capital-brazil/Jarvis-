package com.example.intelligence

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale

enum class AutonomousExecutionStage(val label: String) {
    UNDERSTAND("Understand"),
    PLAN("Plan"),
    AUTHORISE("Authorise"),
    EXECUTE("Execute"),
    VERIFY("Verify"),
    SAVE("Save"),
    REPORT("Report")
}

enum class AutonomousOutcomeStatus(val label: String) {
    COMPLETED("Completed"),
    FAILED("Failed"),
    BLOCKED_MISSING_PERMISSION("Blocked (Missing Permission)"),
    UNTESTED("Untested")
}

data class AutonomousPipelineRecord(
    val id: String,
    val command: String,
    val stage: AutonomousExecutionStage,
    val status: AutonomousOutcomeStatus,
    val summary: String,
    val timestampMillis: Long = System.currentTimeMillis()
)

data class JarvisInternalState(
    val autonomousModeEnabled: Boolean = false,
    val operatingMode: ExecutionOperatingMode = ExecutionOperatingMode.ACTIVE_FOREGROUND,
    val backgroundActive: Boolean = false,
    val screenPerceptionActive: Boolean = false,
    val voiceContinuousActive: Boolean = false,
    val offlineForced: Boolean = false,
    val activeCapabilities: List<String> = emptyList(),
    val activeTasks: List<String> = emptyList(),
    val grantedPermissions: List<String> = emptyList(),
    val missingPermissions: List<String> = emptyList(),
    val connectedAiProviders: List<String> = emptyList(),
    val blockedOperations: List<String> = emptyList(),
    val recentPipelineRecords: List<AutonomousPipelineRecord> = emptyList(),
    val memoryCount: Int = 0,
    val lastStateChangeReason: String = "Initialized",
    val lastUpdatedMillis: Long = System.currentTimeMillis()
) {
    fun formatHumanReport(address: String = "Boss"): String = buildString {
        append("Internal Brain Status, $address:\n")
        append("• Autonomous Mode: ${if (autonomousModeEnabled) "ACTIVE (${operatingMode.label})" else "INACTIVE (${operatingMode.label})"}\n")
        append("• Background Service: ${if (backgroundActive) "RUNNING" else "STANDBY"}\n")
        append("• Live Screen Perception: ${if (screenPerceptionActive) "ACTIVE" else "INACTIVE"}\n")
        append("• Network Policy: ${if (offlineForced) "OFFLINE FORCED (Local Brain Active)" else "AUTO / ONLINE READY"}\n")
        append("• Persistent Memories: $memoryCount items\n")
        if (connectedAiProviders.isNotEmpty()) {
            append("• Connected AI Brains: ${connectedAiProviders.joinToString(", ")}\n")
        }
        if (activeTasks.isNotEmpty()) {
            append("• Active Tasks (${activeTasks.size}): ${activeTasks.take(5).joinToString("; ")}\n")
        } else {
            append("• Active Tasks: None running\n")
        }
        if (grantedPermissions.isNotEmpty()) {
            append("• Granted Permissions: ${grantedPermissions.joinToString(", ")}\n")
        }
        if (missingPermissions.isNotEmpty()) {
            append("• Missing Permissions: ${missingPermissions.joinToString(", ")}\n")
        }
        if (blockedOperations.isNotEmpty()) {
            append("• Blocked Operations: ${blockedOperations.take(4).joinToString("; ")}\n")
        }
        recentPipelineRecords.firstOrNull()?.let { latest ->
            append("• Last Execution Pipeline: [${latest.status.label}] ${latest.command.take(60)} (${latest.stage.label}) — ${latest.summary}")
        }
    }.trim()
}

data class BrainCommandResult(
    val handled: Boolean,
    val reply: String = "",
    val stateChanged: Boolean = false
)

/**
 * Connected Internal Brain & State Management Engine shared across Main Chat,
 * Study with J, Floating/Voice HUD, and Background Service.
 * Controlled naturally via conversation — zero Settings UI clutter.
 */
class JarvisInternalBrainManager private constructor(context: Context) {

    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        "jarvis_internal_brain_prefs",
        Context.MODE_PRIVATE
    )

    private val initialAuto = prefs.getBoolean(KEY_AUTONOMOUS_ENABLED, false)
    private val initialMode = if (initialAuto) {
        ExecutionOperatingMode.AUTHORIZED_AUTONOMOUS
    } else {
        ExecutionOperatingMode.ACTIVE_FOREGROUND
    }

    private val _state = MutableStateFlow(
        JarvisInternalState(
            autonomousModeEnabled = initialAuto,
            operatingMode = initialMode,
            lastStateChangeReason = if (initialAuto) "Restored autonomous session" else "Default interactive state"
        )
    )
    val state: StateFlow<JarvisInternalState> = _state.asStateFlow()

    fun setAutonomousMode(
        enabled: Boolean,
        reason: String = if (enabled) "Natural language activation" else "Natural language deactivation"
    ): JarvisInternalState {
        val nextMode = if (enabled) {
            ExecutionOperatingMode.AUTHORIZED_AUTONOMOUS
        } else {
            ExecutionOperatingMode.ACTIVE_FOREGROUND
        }
        prefs.edit().putBoolean(KEY_AUTONOMOUS_ENABLED, enabled).apply()
        _state.update { current ->
            // Cleanly transitions autonomous flag without discarding unrelated ongoing user/study tasks.
            current.copy(
                autonomousModeEnabled = enabled,
                operatingMode = nextMode,
                lastStateChangeReason = reason,
                lastUpdatedMillis = System.currentTimeMillis()
            )
        }
        return _state.value
    }

    fun syncRuntimeSnapshot(
        operatingMode: ExecutionOperatingMode? = null,
        backgroundActive: Boolean? = null,
        screenPerceptionActive: Boolean? = null,
        voiceContinuousActive: Boolean? = null,
        offlineForced: Boolean? = null,
        activeCapabilities: List<String>? = null,
        activeTasks: List<String>? = null,
        grantedPermissions: List<String>? = null,
        missingPermissions: List<String>? = null,
        connectedAiProviders: List<String>? = null,
        blockedOperations: List<String>? = null,
        memoryCount: Int? = null
    ) {
        _state.update { current ->
            current.copy(
                operatingMode = operatingMode ?: current.operatingMode,
                autonomousModeEnabled = if (operatingMode != null) {
                    operatingMode == ExecutionOperatingMode.AUTHORIZED_AUTONOMOUS || current.autonomousModeEnabled
                } else current.autonomousModeEnabled,
                backgroundActive = backgroundActive ?: current.backgroundActive,
                screenPerceptionActive = screenPerceptionActive ?: current.screenPerceptionActive,
                voiceContinuousActive = voiceContinuousActive ?: current.voiceContinuousActive,
                offlineForced = offlineForced ?: current.offlineForced,
                activeCapabilities = activeCapabilities ?: current.activeCapabilities,
                activeTasks = activeTasks ?: current.activeTasks,
                grantedPermissions = grantedPermissions ?: current.grantedPermissions,
                missingPermissions = missingPermissions ?: current.missingPermissions,
                connectedAiProviders = connectedAiProviders ?: current.connectedAiProviders,
                blockedOperations = blockedOperations ?: current.blockedOperations,
                memoryCount = memoryCount ?: current.memoryCount,
                lastUpdatedMillis = System.currentTimeMillis()
            )
        }
    }

    fun recordPipelineOutcome(
        command: String,
        stage: AutonomousExecutionStage,
        status: AutonomousOutcomeStatus,
        summary: String
    ) {
        val entry = AutonomousPipelineRecord(
            id = "pipe_${System.currentTimeMillis()}_${(command.hashCode() and 0xFFFF)}",
            command = command.take(120),
            stage = stage,
            status = status,
            summary = summary.take(220)
        )
        _state.update { current ->
            val updatedBlocked = if (status == AutonomousOutcomeStatus.BLOCKED_MISSING_PERMISSION) {
                (listOf(summary.take(90)) + current.blockedOperations).distinct().take(8)
            } else {
                current.blockedOperations
            }
            current.copy(
                recentPipelineRecords = (listOf(entry) + current.recentPipelineRecords).take(25),
                blockedOperations = updatedBlocked,
                lastUpdatedMillis = System.currentTimeMillis()
            )
        }
    }

    fun tryHandleBrainCommand(
        rawInput: String,
        preferredAddress: String = "Boss",
        onAutonomousToggled: ((Boolean) -> Unit)? = null
    ): BrainCommandResult {
        val cleaned = SharedIntelligenceCore.stripWakePrefix(rawInput)
            .lowercase(Locale.ROOT)
            .replace(Regex("[.!?,]+$"), "")
            .trim()
        if (cleaned.isBlank()) return BrainCommandResult(handled = false)

        val isActivateAuto = cleaned in setOf(
            "activate autonomous mode",
            "enable autonomous mode",
            "turn on autonomous mode",
            "start autonomous mode",
            "enter autonomous mode",
            "autonomous mode on",
            "activate autonomy",
            "enable autonomy"
        ) || Regex("^(?:please\\s+)?(?:activate|enable|turn on|start)\\s+(?:your\\s+)?autonomous\\s+mode$").matches(cleaned)

        if (isActivateAuto) {
            val updated = setAutonomousMode(true, "User activated autonomous mode via conversation")
            onAutonomousToggled?.invoke(true)
            recordPipelineOutcome(
                command = rawInput,
                stage = AutonomousExecutionStage.REPORT,
                status = AutonomousOutcomeStatus.COMPLETED,
                summary = "Autonomous mode activated (${updated.operatingMode.label})"
            )
            return BrainCommandResult(
                handled = true,
                stateChanged = true,
                reply = "Autonomous mode is now ACTIVE, $preferredAddress. I will plan, verify permissions, execute permitted tasks end-to-end, log outcomes honestly, and continue background operations smoothly."
            )
        }

        val isDeactivateAuto = cleaned in setOf(
            "deactivate autonomous mode",
            "disable autonomous mode",
            "turn off autonomous mode",
            "stop autonomous mode",
            "exit autonomous mode",
            "autonomous mode off",
            "deactivate autonomy",
            "disable autonomy"
        ) || Regex("^(?:please\\s+)?(?:deactivate|disable|turn off|stop|exit)\\s+(?:your\\s+)?autonomous\\s+mode$").matches(cleaned)

        if (isDeactivateAuto) {
            val activeCount = _state.value.activeTasks.size
            setAutonomousMode(false, "User deactivated autonomous mode via conversation")
            onAutonomousToggled?.invoke(false)
            recordPipelineOutcome(
                command = rawInput,
                stage = AutonomousExecutionStage.REPORT,
                status = AutonomousOutcomeStatus.COMPLETED,
                summary = "Autonomous mode deactivated cleanly; activeTasksPreserved=$activeCount"
            )
            val preserveNote = if (activeCount > 0) {
                " Your $activeCount unrelated active task(s) remain intact."
            } else {
                ""
            }
            return BrainCommandResult(
                handled = true,
                stateChanged = true,
                reply = "Autonomous mode deactivated cleanly, $preferredAddress. Switched back to Active Interactive mode.$preserveNote"
            )
        }

        val isStateQuery = cleaned in setOf(
            "what is your current internal state",
            "what is your internal state",
            "what is your current state",
            "what's your current state",
            "whats your current state",
            "show internal state",
            "internal state",
            "brain state",
            "autonomous status",
            "autonomous mode status",
            "what mode are you in",
            "what tasks are running",
            "show active tasks"
        ) || (cleaned.contains("internal state") && !cleaned.contains("what is a ")) ||
            (cleaned.contains("autonomous") && (cleaned.contains("status") || cleaned.contains("active") || cleaned.contains("on or off")))

        if (isStateQuery) {
            return BrainCommandResult(
                handled = true,
                stateChanged = false,
                reply = _state.value.formatHumanReport(preferredAddress)
            )
        }

        return BrainCommandResult(handled = false)
    }

    companion object {
        private const val KEY_AUTONOMOUS_ENABLED = "autonomous_mode_enabled"

        @Volatile
        private var instance: JarvisInternalBrainManager? = null

        fun getInstance(context: Context): JarvisInternalBrainManager =
            instance ?: synchronized(this) {
                instance ?: JarvisInternalBrainManager(context.applicationContext).also { instance = it }
            }
    }
}
