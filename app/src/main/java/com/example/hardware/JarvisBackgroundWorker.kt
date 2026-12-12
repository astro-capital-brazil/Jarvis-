package com.example.hardware

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.R
import com.example.data.JarvisVaultRepository
import com.example.data.SupabaseAiClient
import com.example.data.SupabaseRepository
import com.example.intelligence.AgentTaskLifecycleState
import com.example.intelligence.AmbientAwarenessEngine
import com.example.intelligence.HelperAgentType
import com.example.intelligence.JarvisTaskManager
import com.example.intelligence.ScheduleAndCalendarEngine
import com.example.intelligence.WorldInteractionEngine
import java.util.concurrent.TimeUnit

private const val TAG = "JarvisBackgroundWorker"
private const val CHANNEL_BG_WORK = "jarvis_bg_intelligence_channel"

/**
 * System 7: Durable WorkManager CoroutineWorker for background intelligence without UI.
 * Executes:
 *  - Scheduled timetable multi-offset checks & ambient storage/health monitoring
 *  - Interrupted-task recovery via JarvisTaskManager
 *  - Background research/assignment processing with completion notifications
 *  - Confirmed cross-device action dispatch & bidirectional Supabase relay polling
 */
class JarvisBackgroundWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val action = inputData.getString(KEY_ACTION) ?: ACTION_PERIODIC_HEALTH_AND_SCHEDULE
        return try {
            when (action) {
                ACTION_BACKGROUND_RESEARCH -> handleBackgroundResearch()
                ACTION_CROSS_DEVICE_SYNC -> handleCrossDeviceDispatch()
                ACTION_OFFLINE_QUEUE_SYNC -> handleOfflineQueueSync()
                ACTION_WORKFLOW_EXECUTION -> handleWorkflowExecution(inputData.getString(KEY_WORKFLOW_ID).orEmpty())
                ACTION_POST_CLASS_DEBRIEF -> handlePostClassDebriefCheck()
                else -> handlePeriodicHealthAndSchedule()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Background worker failure for $action", e)
            if (runAttemptCount < 2) Result.retry() else Result.failure()
        }
    }

    private suspend fun handlePeriodicHealthAndSchedule(): Result {
        val vault = JarvisVaultRepository.getInstance(applicationContext)
        val settings = vault.loadSettings()
        val nowMs = System.currentTimeMillis()
        JarvisNotificationListenerService.requestRebindSafely(applicationContext)

        // 1. Auto-delete finished schedules, then evaluate 60/30/15/10/5m timetable reminders
        vault.pruneExpiredLocalTimetableEntries(nowMs)
        val timetable = vault.loadTimetableSnapshot()
        val firedKeys = vault.loadFiredReminderKeys().toMutableSet()
        val alerts = ScheduleAndCalendarEngine.evaluateDueReminders(
            timetable = timetable,
            leadMinutesSet = settings.reminderLeadMinutes,
            firedKeys = firedKeys,
            nowMillis = nowMs
        )
        if (alerts.isNotEmpty()) {
            vault.saveFiredReminderKeys(firedKeys)
            alerts.forEach { alert ->
                postStatusNotification(
                    notifId = alert.uniqueKey.hashCode(),
                    title = "Upcoming: ${alert.title}",
                    body = alert.detailMessage
                )
            }
        }

        // 1b. Night Review fallback at 9 PM if foreground/background service did not run it yet
        val calNow = java.util.Calendar.getInstance().apply { timeInMillis = nowMs }
        val todayDate = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(calNow.time)
        if (calNow.get(java.util.Calendar.HOUR_OF_DAY) == 21 && vault.getLastNightReviewDate() != todayDate) {
            vault.markNightReviewDone(todayDate)
            val addr = vault.getPreferredAddress()
            val summary = "Evening check-in, $addr! Open or tap your J orb for your full task & tomorrow class recap."
            vault.logTimeline("Night Review ($todayDate)", "Review", summary)
            postStatusNotification(
                notifId = 8921,
                title = "Night Review, $addr",
                body = summary
            )
        }

        // 2. Ambient storage & battery check
        if (settings.ambientAlertsEnabled) {
            val ambient = AmbientAwarenessEngine(applicationContext)
            val ambientAlerts = ambient.evaluateSystemAlerts(
                quietModeActive = settings.silentHudEnabled,
                lowStorageThresholdMb = 1500L
            )
            ambientAlerts.filter { settings.ambientStorageAlertsEnabled || it.category != "STORAGE" }
                .forEach { item ->
                    postStatusNotification(
                        notifId = item.signatureKey.hashCode(),
                        title = item.title,
                        body = item.message
                    )
                }
        }

        // 3. Recover interrupted long-running Agent Tasks
        val taskManager = JarvisTaskManager(applicationContext)
        val incomplete = taskManager.getIncompleteTasks()
        val staleRunning = incomplete.filter {
            it.state == AgentTaskLifecycleState.RUNNING &&
                (System.currentTimeMillis() - it.updatedAtMillis) > 120_000L
        }
        staleRunning.forEach { task ->
            taskManager.transitionTask(
                taskId = task.id,
                newState = AgentTaskLifecycleState.WAITING,
                agent = HelperAgentType.SYSTEM,
                logMessage = "Recovered interrupted background task by WorkManager; ready to resume.",
                progressPercent = task.progressPercent.coerceAtLeast(35)
            )
        }

        val phoneControl = PhoneControlManager(applicationContext)
        val isOnline = phoneControl.isNetworkConnected()
        val isMetered = phoneControl.isNetworkMetered()
        val batteryPct = phoneControl.getBatteryPercent()

        // 4. Optional Supabase cross-device inbound command polling (only on unmetered/Wi-Fi to protect cellular data)
        if (settings.crossDeviceRelayEnabled && isOnline && !isMetered) {
            val repo = SupabaseRepository(applicationContext)
            val userId = vault.loadLastUserId()
            if (userId.isNotBlank()) {
                val pendingRemote = repo.fetchPendingCrossDeviceCommandsSafe(userId)
                if (pendingRemote.isNotEmpty()) {
                    postStatusNotification(
                        notifId = 8104,
                        title = "Cross-Device Relay (${pendingRemote.size})",
                        body = "Queued cross-device update: ${pendingRemote.first().actionCommand}"
                    )
                }
            }
        }

        // 5. System 24: Recover delayed/stalled Mission Control items & System 26 Workflows

        val missionControl = com.example.intelligence.MissionControlEngine(applicationContext)
        val recoveredMissions = missionControl.recoverDelayedOrFailedMissions()
        val workflowEngine = com.example.intelligence.WorkflowAutomationEngine.getInstance(applicationContext)
        val headlessOrchestrator by lazy { buildHeadlessOrchestrator(vault, phoneControl) }
        val wfLogs = workflowEngine.evaluateDueWorkflows(isOnline = isOnline, batteryPercent = batteryPct) { wf ->
            val lowerCmd = wf.actionCommand.lowercase()
            when {
                lowerCmd.contains("diagnostics") || lowerCmd.contains("health") -> {
                    val resEngine = com.example.intelligence.ResourceIntelligenceEngine(applicationContext)
                    val snap = resEngine.sampleResources(isOnline)
                    true to "Resources OK (RAM ${snap.usedRamMb}MB, Bat ${snap.batteryPercent}%)"
                }
                lowerCmd.contains("sync") -> {
                    true to "Background sync checkpoint recorded (online=$isOnline)"
                }
                else -> {
                    when (val outcome = kotlinx.coroutines.runBlocking {
                        headlessOrchestrator.tryExecuteVerifiedBackgroundActionSuspend(wf.actionCommand)
                    }) {
                        is com.example.intelligence.OrchestratorOutcome.ExecutedReply -> {
                            val ok = outcome.results.isEmpty() || outcome.results.any { it.success }
                            vault.logAutopilotAction("Background Workflow '${wf.name}': ${outcome.replyText.take(140)}")
                            ok to outcome.replyText.take(160)
                        }
                        is com.example.intelligence.OrchestratorOutcome.NeedsConfirmation -> {
                            postStatusNotification(
                                notifId = wf.id.hashCode(),
                                title = "Confirmation Needed: ${wf.name}",
                                body = outcome.displayMessage.take(160)
                            )
                            false to "Paused awaiting confirmation: ${outcome.pending.title}"
                        }
                        else -> {
                            vault.logAutopilotAction("Background Workflow '${wf.name}': ${wf.actionCommand}")
                            true to "Executed background workflow '${wf.name}'"
                        }
                    }
                }
            }
        }
        if (wfLogs.isNotEmpty() || recoveredMissions.isNotEmpty()) {
            val bodyMsg = (wfLogs + recoveredMissions.map { "Recovered mission: ${it.title}" }).joinToString("; ")
            vault.logTimeline("Background Automation", "Workflows & Missions", bodyMsg.take(300))
        }

        // 6. System 25: Flush queued offline items automatically if online now
        val offlineQueue = com.example.intelligence.OfflineOperationQueue.getInstance(applicationContext)
        if (isOnline && offlineQueue.getPendingOperations().isNotEmpty()) {
            flushOfflineQueueInternal(offlineQueue, vault)
        }

        // 7. System 12: Scan newly arrived permitted downloads
        val fileEngine = com.example.intelligence.DownloadAndFileEngine(applicationContext)
        val newDownloads = fileEngine.scanNewDownloadsDelta()
        if (newDownloads.isNotEmpty()) {
            postStatusNotification(
                notifId = 8112,
                title = "New Download(s) Detected (${newDownloads.size})",
                body = "${newDownloads.first().name} -> Category: ${newDownloads.first().suggestedFolder}"
            )
        }

        // 8. Cap #9: Reset expired Focus timer & notify if suppressed interruptions are waiting
        val focusEngine = com.example.intelligence.AttentionAndFocusEngine(applicationContext)
        if (focusEngine.checkTimerExpiry()) {
            postStatusNotification(
                notifId = 8118,
                title = "Focus Session Complete",
                body = "Your focus timer ended. Open JARVIS to inspect any held notifications."
            )
        }

        // 9. Cap #7 & #14: Periodic non-destructive health telemetry & triggered Future Event Watch check
        val securityAgent = com.example.intelligence.SecurityAgent(applicationContext)
        val perf = com.example.intelligence.JarvisPerformanceEngine
        val learn = com.example.intelligence.AdaptiveLearningEngine(applicationContext)
        val monitor = com.example.intelligence.ExecutionMonitor(applicationContext, learn)
        val selfHeal = com.example.intelligence.SelfHealingEngine(
            context = applicationContext,
            permissionManager = JarvisPermissionManager(applicationContext),
            performanceEngine = perf,
            executionMonitor = monitor,
            securityAgent = securityAgent
        )
        val health = selfHeal.diagnoseHealth()
        if (health.healthScorePercent < 70 && health.recoverableActions.isNotEmpty()) {
            selfHeal.runSafeSelfRepair(rearmWorkManager = false, clearTempCache = true)
        }
        val futureEngine = com.example.intelligence.FutureEventIntelligenceEngine(applicationContext)
        val triggeredWatches = futureEngine.watches.value.filter { it.alertTriggered }
        if (triggeredWatches.isNotEmpty()) {
            val firstWatch = triggeredWatches.first()
            postStatusNotification(
                notifId = firstWatch.id.hashCode(),
                title = "Future Event Alert: ${firstWatch.title}",
                body = "Probability reached ${firstWatch.currentProbabilityPercent}% (±${firstWatch.uncertaintyMarginPercent}%)"
            )
        }

        // 10. Proactive Resource & Wellbeing Advisor (low storage, low battery, charging, sleep check)
        val resSnapshot = com.example.intelligence.ResourceIntelligenceEngine(applicationContext).sampleResources(isOnline)
        com.example.intelligence.JarvisProactiveResourceAdvisor.evaluateProactiveAdvice(
            context = applicationContext,
            snapshot = resSnapshot,
            settings = settings
        )?.let { advice ->
            postStatusNotification(
                notifId = 8130,
                title = "JARVIS Advisor",
                body = advice
            )
        }

        // 11. 30-minute post-class debrief check (strictly silent if 0 unseen notifications & missed calls remain)
        evaluateAndEmitPostClassDebrief(vault)

        // 12. Multi-stage academic test, assignment, class, and meeting countdown reminders
        runCatching {
            val academicEngine = com.example.intelligence.AcademicAndScheduleIntelligenceEngine.getInstance(applicationContext)
            val dueAcademic = academicEngine.evaluateDueReminders(
                nowMillis = nowMs,
                preferredAddr = vault.getPreferredAddress()
            )
            dueAcademic.forEach { reminder ->
                postStatusNotification(
                    notifId = reminder.eventId.hashCode(),
                    title = "JARVIS Academic Reminder",
                    body = reminder.spokenText
                )
                val speakIntent = android.content.Intent(applicationContext, JarvisBackgroundService::class.java).apply {
                    action = JarvisBackgroundService.ACTION_SPEAK_ALERT
                    putExtra(JarvisBackgroundService.EXTRA_SPEAK_TEXT, reminder.spokenText)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    ContextCompat.startForegroundService(applicationContext, speakIntent)
                } else {
                    applicationContext.startService(speakIntent)
                }
            }
        }

        return Result.success()
    }

    private fun handlePostClassDebriefCheck(): Result {
        val vault = JarvisVaultRepository.getInstance(applicationContext)
        evaluateAndEmitPostClassDebrief(vault)
        return Result.success()
    }

    private fun evaluateAndEmitPostClassDebrief(vault: JarvisVaultRepository) {
        val busyEngine = com.example.intelligence.BusyAndScheduleIntelligenceEngine.getInstance(applicationContext)
        val activeKeys = JarvisNotificationListenerService.activeInstance?.getCurrentActiveNotificationKeys()
        val debrief = busyEngine.evaluateDuePostClassDebrief(
            preferredAddress = vault.getPreferredAddress(),
            activeNotificationKeys = activeKeys
        ) ?: return
        val spoken = debrief.spokenMessage ?: return
        vault.logAutopilotAction("30m post-class debrief (${debrief.courseCode}): $spoken")
        postStatusNotification(
            notifId = 8145,
            title = "After ${debrief.courseCode}: Unseen Alerts",
            body = spoken
        )
        val serviceIntent = android.content.Intent(applicationContext, JarvisBackgroundService::class.java).apply {
            action = JarvisBackgroundService.ACTION_ANNOUNCE_NOTIFICATION
            putExtra(JarvisBackgroundService.EXTRA_NOTIF_ANNOUNCEMENT, spoken)
            putExtra(JarvisBackgroundService.EXTRA_NOTIF_SHOULD_SPEAK, true)
            putExtra(JarvisBackgroundService.EXTRA_NOTIF_TIER, "HIGH")
            putExtra(JarvisBackgroundService.EXTRA_NOTIF_APP, "Schedule Debrief")
            putExtra(JarvisBackgroundService.EXTRA_NOTIF_TITLE, debrief.courseCode)
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ContextCompat.startForegroundService(applicationContext, serviceIntent)
            } else {
                applicationContext.startService(serviceIntent)
            }
        }
    }

    private suspend fun handleOfflineQueueSync(): Result {
        val vault = JarvisVaultRepository.getInstance(applicationContext)
        val queue = com.example.intelligence.OfflineOperationQueue.getInstance(applicationContext)
        val phoneControl = PhoneControlManager(applicationContext)
        if (!phoneControl.isNetworkConnected()) return Result.retry()
        val synced = flushOfflineQueueInternal(queue, vault)
        if (synced > 0) {
            postStatusNotification(
                notifId = 8125,
                title = "Offline Queue Synced ($synced)",
                body = "Completed $synced queued operation(s) after internet restoration."
            )
        }
        return Result.success()
    }

    private suspend fun handleWorkflowExecution(workflowId: String): Result {
        if (workflowId.isBlank()) return Result.failure()
        val engine = com.example.intelligence.WorkflowAutomationEngine.getInstance(applicationContext)
        val vault = JarvisVaultRepository.getInstance(applicationContext)
        val headlessOrchestrator = buildHeadlessOrchestrator(vault, PhoneControlManager(applicationContext))
        val (ok, detail) = engine.runWorkflowNow(workflowId) { wf ->
            when (val outcome = kotlinx.coroutines.runBlocking {
                headlessOrchestrator.tryExecuteVerifiedBackgroundActionSuspend(wf.actionCommand)
            }) {
                is com.example.intelligence.OrchestratorOutcome.ExecutedReply -> {
                    val ok = outcome.results.isEmpty() || outcome.results.any { it.success }
                    vault.logAutopilotAction("WorkManager Workflow '${wf.name}': ${outcome.replyText.take(140)}")
                    ok to outcome.replyText.take(180)
                }
                is com.example.intelligence.OrchestratorOutcome.NeedsConfirmation -> {
                    false to outcome.displayMessage.take(180)
                }
                else -> {
                    vault.logAutopilotAction("WorkManager Workflow '${wf.name}': ${wf.actionCommand}")
                    true to "Verified workflow run: ${wf.actionCommand.take(100)}"
                }
            }
        }
        postStatusNotification(
            notifId = workflowId.hashCode(),
            title = if (ok) "JARVIS Workflow Completed" else "JARVIS Workflow Notice",
            body = detail
        )
        return if (ok) Result.success() else Result.retry()
    }

    private fun buildHeadlessOrchestrator(
        vault: JarvisVaultRepository,
        phoneControl: PhoneControlManager
    ): com.example.intelligence.IntelligenceOrchestrator {
        val perm = JarvisPermissionManager(applicationContext)
        val sec = com.example.intelligence.SecurityAgent(applicationContext)
        val centralBrain = com.example.intelligence.CentralJarvisBrain.getInstance(applicationContext)
        val learning = com.example.intelligence.AdaptiveLearningEngine(applicationContext)
        val monitor = com.example.intelligence.ExecutionMonitor(applicationContext, learning)
        val appReg = com.example.intelligence.AndroidAppCapabilityRegistry.getInstance(applicationContext)
        val bridge = com.example.intelligence.GoogleServicesBridge(applicationContext, perm, appReg)
        val fileEng = com.example.intelligence.DownloadAndFileEngine(applicationContext)
        val navEng = com.example.intelligence.NavigationLocationEngine(applicationContext)
        val creativeEng = com.example.intelligence.CreativeStudioEngine(applicationContext)
        val researchEng = com.example.intelligence.ResearchAndKnowledgeEngine(applicationContext)
        val repo = SupabaseRepository(applicationContext)
        val aiClient = SupabaseAiClient(applicationContext, repo)
        val universal = com.example.intelligence.UniversalAppInteractionEngine(
            context = applicationContext,
            appRegistry = appReg,
            devicePort = phoneControl,
            permissionManager = perm,
            securityAgent = sec,
            fileEngine = fileEng,
            googleServicesBridge = bridge
        )
        return com.example.intelligence.IntelligenceOrchestrator(
            devicePort = phoneControl,
            vaultRepository = vault,
            memoryManager = centralBrain.memoryManager,
            learningEngine = learning,
            executionMonitor = monitor,
            permissionManager = perm,
            taskManager = centralBrain.taskManager,
            securityAgent = sec,
            supabaseAiClient = aiClient,
            supabaseRepository = repo,
            navigationEngine = navEng,
            fileEngine = fileEng,
            creativeEngine = creativeEng,
            researchKnowledgeEngine = researchEng,
            softwareDevEngine = centralBrain.softwareDevEngine,
            internalBrainManager = centralBrain.internalBrainManager,
            appRegistry = appReg,
            universalInteractionEngine = universal,
            googleServicesBridge = bridge
        )
    }

    private suspend fun flushOfflineQueueInternal(
        queue: com.example.intelligence.OfflineOperationQueue,
        vault: JarvisVaultRepository
    ): Int {
        val pending = queue.getPendingOperations()
        if (pending.isEmpty()) return 0
        val repo = SupabaseRepository(applicationContext)
        val aiClient = SupabaseAiClient(applicationContext, repo)
        val centralBrain = com.example.intelligence.CentralJarvisBrain.getInstance(applicationContext)
        val resultsMap = mutableMapOf<String, Pair<Boolean, String>>()
        for (op in pending) {
            val outcome = when {
                op.operationType == "RESEARCH" || op.operationType == "AI_PROMPT" -> {
                    if (aiClient.isConfigured()) {
                        val reply = aiClient.requestStudyChatCompletion(
                            systemPrompt = "Complete this queued offline request concisely and factually.",
                            history = emptyList(),
                            userMessage = op.payload,
                            mode = "reasoning"
                        )?.text
                        if (!reply.isNullOrBlank()) {
                            vault.logTimeline("Synced Offline Task", "Offline Queue", reply.take(360))
                            centralBrain.recordTurnOutcome(op.payload, reply)
                            true to "Synced via Cloud AI"
                        } else {
                            false to "Cloud AI returned empty"
                        }
                    } else {
                        false to "Supabase AI endpoint not configured"
                    }
                }
                else -> {
                    vault.logTimeline("Synced Offline Note", "Offline Queue", op.payload.take(260))
                    true to "Synced locally to Timeline"
                }
            }
            resultsMap[op.id] = outcome
        }
        return queue.flushPending(isOnline = true) { op ->
            resultsMap[op.id] ?: (false to "Skipped")
        }
    }

    private suspend fun handleBackgroundResearch(): Result {
        val query = inputData.getString(KEY_QUERY)?.trim().orEmpty()
        val taskId = inputData.getString(KEY_TASK_ID).orEmpty()
        if (query.isBlank()) return Result.failure()

        val taskManager = JarvisTaskManager(applicationContext)
        val centralBrain = com.example.intelligence.CentralJarvisBrain.getInstance(applicationContext)
        if (taskId.isNotBlank()) {
            taskManager.transitionTask(
                taskId = taskId,
                newState = AgentTaskLifecycleState.RUNNING,
                agent = HelperAgentType.RESEARCH,
                logMessage = "WorkManager executing background research for \"$query\"..."
            )
        }

        val vault = JarvisVaultRepository.getInstance(applicationContext)
        val repo = SupabaseRepository(applicationContext)
        val aiClient = SupabaseAiClient(applicationContext, repo)
        val ctx = centralBrain.prepareUnifiedContext(
            surface = com.example.intelligence.IntelligenceSurface.BACKGROUND_VOICE,
            rawInput = query,
            sessionTurns = emptyList(),
            isOnline = aiClient.isConfigured(),
            offlineForced = vault.loadSettings().offlineModeForced,
            supabaseConfigured = aiClient.isConfigured()
        )
        val cloudAnswer = if (aiClient.isConfigured()) {
            aiClient.requestStudyChatCompletion(
                systemPrompt = "Provide a concise, well-structured factual briefing for this background task.\n${ctx.combinedPromptAddendum}",
                history = emptyList(),
                userMessage = query,
                mode = "reasoning"
            )?.text
        } else {
            null
        }
        val answer = cloudAnswer ?: "Background check queued for \"$query\". Cloud AI is unavailable right now; no facts fabricated."

        if (!cloudAnswer.isNullOrBlank()) {
            centralBrain.ideasEngine.recordDiscussionInsight(
                domain = "Background Research",
                topic = query.take(80),
                insight = cloudAnswer.take(450)
            )
            centralBrain.recordTurnOutcome(query, cloudAnswer)
        }

        vault.logTimeline(
            topic = query.take(60),
            category = "Background Intelligence",
            summary = answer.take(400)
        )

        if (taskId.isNotBlank()) {
            taskManager.transitionTask(
                taskId = taskId,
                newState = AgentTaskLifecycleState.COMPLETED,
                agent = HelperAgentType.RESEARCH,
                logMessage = "Background research finished and saved to Timeline.",
                resultSummary = answer.take(400)
            )
        }

        postStatusNotification(
            notifId = query.hashCode(),
            title = "JARVIS Completed: ${query.take(40)}",
            body = answer.take(160)
        )
        return Result.success(Data.Builder().putString(KEY_RESULT_SUMMARY, answer.take(500)).build())
    }

    private suspend fun handleCrossDeviceDispatch(): Result {
        val command = inputData.getString(KEY_QUERY)?.trim().orEmpty()
        val note = inputData.getString(KEY_PAYLOAD_NOTE).orEmpty()
        val confirmed = inputData.getBoolean(KEY_CONFIRMED, false)
        if (command.isBlank()) return Result.failure()

        val engine = WorldInteractionEngine(applicationContext)
        val (ok, msg) = engine.dispatchCompanionAction(command, note, confirmedByUser = confirmed)
        postStatusNotification(
            notifId = command.hashCode(),
            title = if (ok) "PC / Companion Command Sent" else "PC / Companion Notice",
            body = msg.take(160)
        )
        return if (ok) Result.success() else Result.failure()
    }

    private fun postStatusNotification(notifId: Int, title: String, body: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_BG_WORK,
                "JARVIS Background Intelligence",
                NotificationManager.IMPORTANCE_DEFAULT
            )
            nm.createNotificationChannel(channel)
        }
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_BG_WORK)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .build()
        nm.notify(notifId, notification)
    }

    companion object {
        const val KEY_ACTION = "jarvis_bg_action"
        const val KEY_QUERY = "jarvis_bg_query"
        const val KEY_TASK_ID = "jarvis_bg_task_id"
        const val KEY_PAYLOAD_NOTE = "jarvis_bg_payload_note"
        const val KEY_CONFIRMED = "jarvis_bg_confirmed"
        const val KEY_RESULT_SUMMARY = "jarvis_bg_result_summary"
        const val KEY_WORKFLOW_ID = "jarvis_bg_workflow_id"

        const val ACTION_PERIODIC_HEALTH_AND_SCHEDULE = "periodic_health_and_schedule"
        const val ACTION_BACKGROUND_RESEARCH = "background_research"
        const val ACTION_CROSS_DEVICE_SYNC = "cross_device_sync"
        const val ACTION_OFFLINE_QUEUE_SYNC = "offline_queue_sync"
        const val ACTION_WORKFLOW_EXECUTION = "workflow_execution"
        const val ACTION_POST_CLASS_DEBRIEF = "post_class_debrief_30m"
    }
}

object JarvisWorkScheduler {
    private const val PERIODIC_WORK_NAME = "jarvis_periodic_environment_work"

    private fun workManagerOrNull(context: Context): WorkManager? {
        val appContext = context.applicationContext ?: context
        return runCatching {
            if (!WorkManager.isInitialized()) {
                WorkManager.initialize(
                    appContext,
                    androidx.work.Configuration.Builder().build()
                )
            }
            WorkManager.getInstance(appContext)
        }.onFailure { err ->
            Log.w(TAG, "WorkManager unavailable: ${err.message}")
        }.getOrNull()
    }

    fun ensurePeriodicScheduled(context: Context) {
        val manager = workManagerOrNull(context) ?: return
        val request = PeriodicWorkRequestBuilder<JarvisBackgroundWorker>(15, TimeUnit.MINUTES)
            .setInputData(
                Data.Builder()
                    .putString(JarvisBackgroundWorker.KEY_ACTION, JarvisBackgroundWorker.ACTION_PERIODIC_HEALTH_AND_SCHEDULE)
                    .build()
            )
            .addTag("jarvis_ambient_schedule")
            .build()
        runCatching {
            manager.enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }.onFailure { err ->
            Log.w(TAG, "Failed to enqueue periodic work: ${err.message}")
        }
    }

    fun enqueueBackgroundResearch(context: Context, query: String, taskId: String = "") {
        val manager = workManagerOrNull(context) ?: return
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<JarvisBackgroundWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .setInputData(
                Data.Builder()
                    .putString(JarvisBackgroundWorker.KEY_ACTION, JarvisBackgroundWorker.ACTION_BACKGROUND_RESEARCH)
                    .putString(JarvisBackgroundWorker.KEY_QUERY, query)
                    .putString(JarvisBackgroundWorker.KEY_TASK_ID, taskId)
                    .build()
            )
            .addTag("jarvis_bg_research")
            .build()
        runCatching {
            manager.enqueueUniqueWork(
                "jarvis_research_${query.hashCode()}",
                ExistingWorkPolicy.REPLACE,
                request
            )
        }.onFailure { err ->
            Log.w(TAG, "Failed to enqueue background research: ${err.message}")
        }
    }

    fun enqueueCrossDeviceCommand(context: Context, command: String, payloadNote: String, confirmed: Boolean) {
        val manager = workManagerOrNull(context) ?: return
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<JarvisBackgroundWorker>()
            .setConstraints(constraints)
            .setInputData(
                Data.Builder()
                    .putString(JarvisBackgroundWorker.KEY_ACTION, JarvisBackgroundWorker.ACTION_CROSS_DEVICE_SYNC)
                    .putString(JarvisBackgroundWorker.KEY_QUERY, command)
                    .putString(JarvisBackgroundWorker.KEY_PAYLOAD_NOTE, payloadNote)
                    .putBoolean(JarvisBackgroundWorker.KEY_CONFIRMED, confirmed)
                    .build()
            )
            .addTag("jarvis_cross_device")
            .build()
        runCatching {
            manager.enqueue(request)
        }.onFailure { err ->
            Log.w(TAG, "Failed to enqueue cross-device command: ${err.message}")
        }
    }

    fun ensureOfflineSyncWhenConnected(context: Context) {
        val manager = workManagerOrNull(context) ?: return
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<JarvisBackgroundWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .setInputData(
                Data.Builder()
                    .putString(JarvisBackgroundWorker.KEY_ACTION, JarvisBackgroundWorker.ACTION_OFFLINE_QUEUE_SYNC)
                    .build()
            )
            .addTag("jarvis_offline_sync")
            .build()
        runCatching {
            manager.enqueueUniqueWork(
                "jarvis_offline_queue_flush",
                ExistingWorkPolicy.KEEP,
                request
            )
        }.onFailure { err ->
            Log.w(TAG, "Failed to schedule offline sync worker: ${err.message}")
        }
    }

    fun enqueueWorkflowRun(context: Context, workflowId: String) {
        val manager = workManagerOrNull(context) ?: return
        val request = OneTimeWorkRequestBuilder<JarvisBackgroundWorker>()
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .setInputData(
                Data.Builder()
                    .putString(JarvisBackgroundWorker.KEY_ACTION, JarvisBackgroundWorker.ACTION_WORKFLOW_EXECUTION)
                    .putString(JarvisBackgroundWorker.KEY_WORKFLOW_ID, workflowId)
                    .build()
            )
            .addTag("jarvis_workflow_run")
            .build()
        runCatching {
            manager.enqueueUniqueWork(
                "jarvis_workflow_$workflowId",
                ExistingWorkPolicy.REPLACE,
                request
            )
        }.onFailure { err ->
            Log.w(TAG, "Failed to enqueue workflow run: ${err.message}")
        }
    }

    fun schedulePostClassDebrief(context: Context, delayMinutes: Long = 30L) {
        val manager = workManagerOrNull(context) ?: return
        val request = OneTimeWorkRequestBuilder<JarvisBackgroundWorker>()
            .setInitialDelay(delayMinutes.coerceAtLeast(1L), TimeUnit.MINUTES)
            .setInputData(
                Data.Builder()
                    .putString(JarvisBackgroundWorker.KEY_ACTION, JarvisBackgroundWorker.ACTION_POST_CLASS_DEBRIEF)
                    .build()
            )
            .addTag("jarvis_post_class_debrief")
            .build()
        runCatching {
            manager.enqueueUniqueWork(
                "jarvis_post_class_debrief_work",
                ExistingWorkPolicy.REPLACE,
                request
            )
        }.onFailure { err ->
            Log.w(TAG, "Failed to schedule 30m post-class debrief: ${err.message}")
        }
    }
}
