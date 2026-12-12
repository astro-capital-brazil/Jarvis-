package com.example

import android.app.Activity
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.ResolveInfo
import android.net.Uri
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import com.example.data.JarvisMemoryManager
import com.example.data.JarvisVaultRepository
import com.example.hardware.JarvisBootReceiver
import com.example.hardware.JarvisNotificationListenerService
import com.example.hardware.JarvisPermissionManager
import com.example.hardware.PackageChangeReceiver
import com.example.hardware.PhoneControlManager
import com.example.intelligence.AdaptiveLearningEngine
import com.example.intelligence.AndroidAppCapabilityRegistry
import com.example.intelligence.AppFunctionalCategory
import com.example.intelligence.AppInteractionMethod
import com.example.intelligence.AutonomyLevel
import com.example.intelligence.DownloadAndFileEngine
import com.example.intelligence.ExecutionMonitor
import com.example.intelligence.GoogleServiceAccessLevel
import com.example.intelligence.GoogleServicesBridge
import com.example.intelligence.IntelligenceOrchestrator
import com.example.intelligence.OrchestratorOutcome
import com.example.intelligence.SecurityAgent
import com.example.intelligence.UniversalAppInteractionEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class JarvisUniversalAssistantUpgradeTest {

    private fun ctx(): Context = ApplicationProvider.getApplicationContext()

    private fun registerFakeLauncherApp(packageName: String, appLabel: String, activityName: String = "$packageName.MainActivity") {
        val context = ctx()
        val shadowPm = shadowOf(context.packageManager)

        val appInfo = ApplicationInfo().apply {
            this.packageName = packageName
            this.name = appLabel
            this.nonLocalizedLabel = appLabel
        }
        val pkgInfo = PackageInfo().apply {
            this.packageName = packageName
            this.versionName = "1.0.0"
            this.applicationInfo = appInfo
        }
        shadowPm.installPackage(pkgInfo)

        val comp = ComponentName(packageName, activityName)
        val actInfo = ActivityInfo().apply {
            this.packageName = packageName
            this.name = activityName
            this.applicationInfo = appInfo
            this.nonLocalizedLabel = appLabel
            this.exported = true
        }
        shadowPm.addOrUpdateActivity(actInfo)

        val filter = IntentFilter(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        shadowPm.addIntentFilterForActivity(comp, filter)
        shadowPm.addResolveInfoForIntent(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),
            ResolveInfo().apply {
                activityInfo = actInfo
                nonLocalizedLabel = appLabel
            }
        )
    }

    private fun buildOrchestrator(): IntelligenceOrchestrator {
        val c = ctx()
        val port = PhoneControlManager(c)
        val vault = JarvisVaultRepository.getInstance(c)
        val mem = JarvisMemoryManager.getInstance(c)
        val learning = AdaptiveLearningEngine(c)
        val monitor = ExecutionMonitor(c, learning)
        val perms = JarvisPermissionManager(c)
        val sec = SecurityAgent(c)
        val files = DownloadAndFileEngine(c)
        val registry = AndroidAppCapabilityRegistry.getInstance(c)
        val google = GoogleServicesBridge(c, perms, registry)
        val universal = UniversalAppInteractionEngine(
            context = c,
            appRegistry = registry,
            devicePort = port,
            permissionManager = perms,
            securityAgent = sec,
            fileEngine = files,
            googleServicesBridge = google
        )
        return IntelligenceOrchestrator(
            devicePort = port,
            vaultRepository = vault,
            memoryManager = mem,
            learningEngine = learning,
            executionMonitor = monitor,
            permissionManager = perms,
            securityAgent = sec,
            fileEngine = files,
            appRegistry = registry,
            universalInteractionEngine = universal,
            googleServicesBridge = google
        )
    }

    @Test
    fun `dynamic app registry discovers installed apps, classifies finance apps, and refreshes on package broadcast`() {
        registerFakeLauncherApp("ng.com.opay.wallet", "OPay")
        registerFakeLauncherApp("com.example.browser.test", "Test Browser")

        val registry = AndroidAppCapabilityRegistry.getInstance(ctx())
        val profiles = registry.refreshRegistry("unit_test")
        assertTrue(profiles.any { it.packageName == "ng.com.opay.wallet" })

        val financeApps = registry.findAppsByCategory(AppFunctionalCategory.FINANCE_PAYMENT)
        assertTrue(financeApps.any { it.appName == "OPay" })

        val bestMatch = registry.findBestAppForQuery("open my OPay app")
        assertNotNull(bestMatch)
        assertEquals("ng.com.opay.wallet", bestMatch?.packageName)

        // Inline reply observation upgrades capabilities dynamically
        registry.markInlineReplyObserved("ng.com.opay.wallet")
        val updated = registry.getCurrentProfiles().first { it.packageName == "ng.com.opay.wallet" }
        assertTrue(AppInteractionMethod.NOTIFICATION_INLINE_REPLY in updated.supportedMethods)

        // PackageChangeReceiver handles ACTION_PACKAGE_ADDED safely & logs timeline
        registerFakeLauncherApp("com.kuda.android", "Kuda Bank")
        val pkgIntent = Intent(Intent.ACTION_PACKAGE_ADDED, Uri.parse("package:com.kuda.android"))
        PackageChangeReceiver().onReceive(ctx(), pkgIntent)
        val afterBroadcast = registry.findAppsByCategory(AppFunctionalCategory.FINANCE_PAYMENT)
        assertTrue(afterBroadcast.any { it.packageName == "com.kuda.android" })
    }

    @Test
    fun `financial transfer request triggers clarification when incomplete and confirmation gate before safe handoff`() {
        registerFakeLauncherApp("ng.com.opay.wallet", "OPay")
        AndroidAppCapabilityRegistry.getInstance(ctx()).refreshRegistry("finance_test")

        val orch = buildOrchestrator()

        // Incomplete transfer prompt -> ClarifyFirst (never auto-executes or guesses)
        val ambiguous = orch.processCommand(
            rawInput = "send money",
            autonomyLevel = AutonomyLevel.LEVEL_2_ASSISTED,
            hasActivePdfOrStudyTopic = false,
            onOpenStudyWorkspace = { "Study" },
            onRunFullDiagnosticsText = { "Diag" }
        )
        assertTrue("Expected ClarifyFirst for missing recipient/amount, got $ambiguous", ambiguous is OrchestratorOutcome.ClarifyFirst)

        // Explicit transfer with bank app, amount, and recipient -> NeedsConfirmation
        val needsConfirm = orch.processCommand(
            rawInput = "send 5000 naira via OPay to Ada",
            autonomyLevel = AutonomyLevel.LEVEL_2_ASSISTED,
            hasActivePdfOrStudyTopic = false,
            onOpenStudyWorkspace = { "Study" },
            onRunFullDiagnosticsText = { "Diag" }
        )
        assertTrue("Expected NeedsConfirmation gate for payment handoff, got $needsConfirm", needsConfirm is OrchestratorOutcome.NeedsConfirmation)
        val pending = (needsConfirm as OrchestratorOutcome.NeedsConfirmation).pending
        assertTrue(pending.prompt.contains("PIN", ignoreCase = true) || pending.prompt.contains("biometric", ignoreCase = true))

        // Approving the confirmation executes the safe handoff step without bypassing PIN/biometrics
        val executed = orch.executePlan(pending.plan, onOpenStudyWorkspace = { "Study" }, trackedTaskId = pending.id)
        assertTrue(executed.results.isNotEmpty())
        assertTrue(executed.replyText.contains("OPay", ignoreCase = true))
        assertTrue(executed.replyText.contains("PIN", ignoreCase = true) || executed.replyText.contains("biometric", ignoreCase = true))
    }

    @Test
    fun `universal engine routes app discovery, usage stats permission check, and targeted notification reply`() {
        registerFakeLauncherApp("ng.com.opay.wallet", "OPay")
        AndroidAppCapabilityRegistry.getInstance(ctx()).refreshRegistry("discovery_test")
        val orch = buildOrchestrator()

        // 1. Banking apps query
        val bankingReply = orch.processCommand(
            rawInput = "what banking apps do I have",
            autonomyLevel = AutonomyLevel.LEVEL_2_ASSISTED,
            hasActivePdfOrStudyTopic = false,
            onOpenStudyWorkspace = { "Study" },
            onRunFullDiagnosticsText = { "Diag" }
        ) as OrchestratorOutcome.ExecutedReply
        assertTrue(bankingReply.replyText.contains("OPay"))

        // 2. UsageStats query respects AppOps permission gating cleanly
        val usageOutcome = orch.processCommand(
            rawInput = "what apps did i use most today",
            autonomyLevel = AutonomyLevel.LEVEL_2_ASSISTED,
            hasActivePdfOrStudyTopic = false,
            onOpenStudyWorkspace = { "Study" },
            onRunFullDiagnosticsText = { "Diag" }
        ) as OrchestratorOutcome.ExecutedReply
        assertTrue(
            usageOutcome.replyText.contains("Usage Access", ignoreCase = true) ||
                usageOutcome.replyText.contains("Most Used Apps", ignoreCase = true)
        )

        // 3. Notification inline reply targets sender & app filter cleanly
        JarvisNotificationListenerService.clearBufferForTests()
        val pi = PendingIntent.getActivity(ctx(), 101, Intent(Intent.ACTION_MAIN), PendingIntent.FLAG_IMMUTABLE)
        val ri = RemoteInput.Builder("reply_key").setLabel("Reply").build()
        JarvisNotificationListenerService.recordIncomingForTesting(
            appName = "WhatsApp",
            sender = "Alex",
            body = "Are you coming to class?",
            key = "k_alex",
            contentIntent = pi,
            replyActionIntent = pi,
            replyRemoteInputs = listOf(ri)
        )
        val replyOutcome = orch.processCommand(
            rawInput = "reply to WhatsApp message from Alex saying On my way",
            autonomyLevel = AutonomyLevel.LEVEL_2_ASSISTED,
            hasActivePdfOrStudyTopic = false,
            onOpenStudyWorkspace = { "Study" },
            onRunFullDiagnosticsText = { "Diag" }
        ) as OrchestratorOutcome.ExecutedReply
        assertTrue(replyOutcome.results.firstOrNull()?.success == true)
        assertTrue(replyOutcome.replyText.contains("On my way"))
    }

    @Test
    fun `permission manager, SAF document safeguards, FileProvider share, and GoogleServicesBridge work accurately`() {
        val c = ctx()
        val perms = JarvisPermissionManager(c)
        val entries = perms.syncAndDetectRevokedPermissions()
        assertTrue(entries.any { it.id == "usage_access" })
        assertTrue(entries.any { it.id == "dnd_access" })
        assertTrue(entries.any { it.id == "write_contacts" })
        assertTrue(perms.getOemAutostartIntents().isNotEmpty())
        val auditText = perms.buildAndroidVersionCapabilityAudit()
        assertTrue(auditText.contains("Android API"))
        assertTrue(auditText.contains("Usage Access"))

        // GoogleServicesBridge separates live Firebase/device capabilities from Workspace OAuth scopes
        val bridge = GoogleServicesBridge(c, perms, AndroidAppCapabilityRegistry.getInstance(c))
        val caps = bridge.inspectCapabilities()
        assertTrue(caps.any { it.serviceName.contains("Drive") && it.accessLevel == GoogleServiceAccessLevel.REQUIRES_OAUTH_SCOPES })
        val report = bridge.buildHonestCapabilityReport()
        assertTrue(report.contains("Requires Additional Workspace OAuth Scopes"))

        // DownloadAndFileEngine SAF persistence & explicit approval guard + FileProvider URI
        val fileEngine = DownloadAndFileEngine(c)
        val fakeTree = Uri.parse("content://com.android.externalstorage.documents/tree/primary%3ADocuments")
        fileEngine.persistSafTreeUri(fakeTree)
        assertTrue(fileEngine.getPersistedSafTreeUris().any { it == fakeTree })
        fileEngine.removeSafTreeUri(fakeTree)
        assertFalse(fileEngine.getPersistedSafTreeUris().any { it == fakeTree })

        assertFalse(fileEngine.deleteSafDocument(fakeTree, approvedByUser = false))
        assertFalse(fileEngine.renameSafDocument(fakeTree, "renamed.txt", approvedByUser = false).first)

        val vaultDir = File(c.filesDir, "jarvis_exports").apply { mkdirs() }
        val exportFile = File(vaultDir, "jarvis_test_note.txt").apply { writeText("hello saf") }
        val shareUri = fileEngine.getShareableFileUri(exportFile.absolutePath)
        assertNotNull("Expected FileProvider URI for vault export", shareUri)
        assertEquals("content", shareUri?.scheme)

        // Boot receiver triggers registry refresh safely
        JarvisBootReceiver().onReceive(c, Intent(Intent.ACTION_BOOT_COMPLETED))
    }

    @Test
    fun `agentic context addendum reflects dynamic registry and Google OAuth posture`() {
        registerFakeLauncherApp("ng.com.opay.wallet", "OPay")
        AndroidAppCapabilityRegistry.getInstance(ctx()).refreshRegistry("context_test")
        val orch = buildOrchestrator()
        val outcome = orch.processCommand(
            rawInput = "Explain quantum tunneling briefly for my physics exam",
            autonomyLevel = AutonomyLevel.LEVEL_2_ASSISTED,
            hasActivePdfOrStudyTopic = false,
            onOpenStudyWorkspace = { "Study" },
            onRunFullDiagnosticsText = { "Diag" }
        )
        assertTrue(outcome is OrchestratorOutcome.DelegateToReasoningAi)
        val addendum = (outcome as OrchestratorOutcome.DelegateToReasoningAi).reasoningContextAddendum
        assertTrue(addendum.contains("Dynamic App Registry"))
        assertTrue(addendum.contains("Workspace OAuth scopes"))
    }
}
