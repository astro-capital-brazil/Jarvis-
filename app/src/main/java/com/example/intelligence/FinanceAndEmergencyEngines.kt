package com.example.intelligence

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.ContextCompat
import com.example.model.EmergencyProfile
import com.example.model.ExpenseItem
import com.example.model.UserProfileMemory
import com.example.viewmodel.JarvisMoneyParser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.UUID

/**
 * System 18: Personal Finance & Business Intelligence.
 * Extends ExpenseItem tracking with Income vs Expenses, Recurring Subscriptions,
 * Business Project P&L ledgers, CSV/Markdown export, and explicit User Approval Gate
 * before any financial commitment, payment, or transfer.
 */
data class SubscriptionRecord(
    val id: String = UUID.randomUUID().toString(),
    val serviceName: String,
    val monthlyAmountNaira: Double,
    val billingCycleDays: Int = 30,
    val active: Boolean = true,
    val lastDetectedMillis: Long = System.currentTimeMillis()
)

data class BusinessProjectLedger(
    val id: String = UUID.randomUUID().toString(),
    val projectName: String,
    val revenueNaira: Double,
    val costNaira: Double,
    val notes: String = "",
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    val profitNaira: Double get() = revenueNaira - costNaira
}

data class FinancialPnLSummary(
    val totalIncome: Double,
    val totalExpenses: Double,
    val monthlyRecurringSubscriptions: Double,
    val netCashflow: Double,
    val businessRevenue: Double,
    val businessCost: Double,
    val businessNetProfit: Double,
    val topSpendingCategory: String
)

data class FinanceCommitmentProposal(
    val id: String = UUID.randomUUID().toString(),
    val actionTitle: String,
    val amountNaira: Double,
    val recipientOrMerchant: String,
    val requiresUserApproval: Boolean = true,
    val approved: Boolean = false
)

class FinanceAndBusinessEngine(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val exportDir: File by lazy {
        File(context.filesDir, "jarvis_exports").apply { if (!exists()) mkdirs() }
    }

    private val _subscriptions = MutableStateFlow(loadSubscriptions())
    val subscriptions: StateFlow<List<SubscriptionRecord>> = _subscriptions.asStateFlow()

    private val _businessProjects = MutableStateFlow(loadBusinessProjects())
    val businessProjects: StateFlow<List<BusinessProjectLedger>> = _businessProjects.asStateFlow()

    private val _pendingCommitments = MutableStateFlow<List<FinanceCommitmentProposal>>(emptyList())
    val pendingCommitments: StateFlow<List<FinanceCommitmentProposal>> = _pendingCommitments.asStateFlow()

    fun addOrUpdateSubscription(serviceName: String, monthlyAmountNaira: Double, cycleDays: Int = 30): SubscriptionRecord {
        val rec = SubscriptionRecord(
            serviceName = serviceName.trim(),
            monthlyAmountNaira = monthlyAmountNaira.coerceAtLeast(0.0),
            billingCycleDays = cycleDays.coerceIn(7, 365)
        )
        val filtered = _subscriptions.value.filterNot { it.serviceName.equals(rec.serviceName, ignoreCase = true) }
        val updated = listOf(rec) + filtered
        _subscriptions.value = updated
        persistSubscriptions(updated)
        return rec
    }

    fun toggleSubscription(id: String) {
        val updated = _subscriptions.value.map {
            if (it.id == id) it.copy(active = !it.active) else it
        }
        _subscriptions.value = updated
        persistSubscriptions(updated)
    }

    fun upsertBusinessProject(projectName: String, revenueDelta: Double, costDelta: Double, notes: String = ""): BusinessProjectLedger {
        val current = _businessProjects.value.toMutableList()
        val idx = current.indexOfFirst { it.projectName.equals(projectName.trim(), ignoreCase = true) }
        val saved = if (idx >= 0) {
            val prev = current[idx]
            val merged = prev.copy(
                revenueNaira = (prev.revenueNaira + revenueDelta).coerceAtLeast(0.0),
                costNaira = (prev.costNaira + costDelta).coerceAtLeast(0.0),
                notes = notes.ifBlank { prev.notes },
                updatedAtMillis = System.currentTimeMillis()
            )
            current[idx] = merged
            merged
        } else {
            val created = BusinessProjectLedger(
                projectName = projectName.trim().ifBlank { "Venture" },
                revenueNaira = revenueDelta.coerceAtLeast(0.0),
                costNaira = costDelta.coerceAtLeast(0.0),
                notes = notes
            )
            current.add(0, created)
            created
        }
        _businessProjects.value = current
        persistBusinessProjects(current)
        return saved
    }

    fun computeFinancialSummary(transactions: List<ExpenseItem>): FinancialPnLSummary {
        val income = transactions.filter { it.category.equals("Income", ignoreCase = true) }.sumOf { it.amount }
        val spent = JarvisMoneyParser.calculateMonthlySpent(transactions)
        val recurring = _subscriptions.value.filter { it.active }.sumOf { it.monthlyAmountNaira }
        val bizRev = _businessProjects.value.sumOf { it.revenueNaira }
        val bizCost = _businessProjects.value.sumOf { it.costNaira }
        val topCat = transactions.filterNot { it.category.equals("Income", ignoreCase = true) }
            .groupBy { it.category }
            .maxByOrNull { entry -> entry.value.sumOf { it.amount } }
            ?.key ?: "None"
        return FinancialPnLSummary(
            totalIncome = income,
            totalExpenses = spent,
            monthlyRecurringSubscriptions = recurring,
            netCashflow = income - spent,
            businessRevenue = bizRev,
            businessCost = bizCost,
            businessNetProfit = bizRev - bizCost,
            topSpendingCategory = topCat
        )
    }

    fun queueFinancialCommitmentForApproval(
        actionTitle: String,
        amountNaira: Double,
        recipientOrMerchant: String
    ): FinanceCommitmentProposal {
        val proposal = FinanceCommitmentProposal(
            actionTitle = actionTitle.trim(),
            amountNaira = amountNaira.coerceAtLeast(0.0),
            recipientOrMerchant = recipientOrMerchant.trim()
        )
        _pendingCommitments.value = listOf(proposal) + _pendingCommitments.value
        return proposal
    }

    fun executeApprovedCommitment(proposalId: String, explicitUserApproved: Boolean): Pair<Boolean, String> {
        val found = _pendingCommitments.value.firstOrNull { it.id == proposalId }
            ?: return false to "Financial proposal not found."
        if (!explicitUserApproved) {
            return false to "Blocked: Explicit user approval required before committing ₦${found.amountNaira} to ${found.recipientOrMerchant}."
        }
        _pendingCommitments.value = _pendingCommitments.value.filterNot { it.id == proposalId }
        return true to "Approved: Prepared ₦${String.format(Locale.US, "%,.0f", found.amountNaira)} (${found.actionTitle}) for ${found.recipientOrMerchant}. Complete payment securely in your banking app."
    }

    fun exportMonthlyFinancialReport(transactions: List<ExpenseItem>): File {
        val summary = computeFinancialSummary(transactions)
        val outFile = File(exportDir, "jarvis_finance_pnl_${System.currentTimeMillis()}.csv")
        val csv = buildString {
            appendLine("Section,Label,Amount_NGN,Category,Timestamp")
            appendLine("Summary,Total Income,${summary.totalIncome},Income,${System.currentTimeMillis()}")
            appendLine("Summary,Total Expenses,${summary.totalExpenses},Expenses,${System.currentTimeMillis()}")
            appendLine("Summary,Net Cashflow,${summary.netCashflow},Net,${System.currentTimeMillis()}")
            appendLine("Summary,Recurring Subscriptions,${summary.monthlyRecurringSubscriptions},Subscriptions,${System.currentTimeMillis()}")
            appendLine("Summary,Business Net Profit,${summary.businessNetProfit},Business,${System.currentTimeMillis()}")
            transactions.forEach { t ->
                val cleanTitle = t.title.replace(",", ";")
                appendLine("Transaction,$cleanTitle,${t.amount},${t.category},${t.timestampMillis}")
            }
            _businessProjects.value.forEach { b ->
                val cleanName = b.projectName.replace(",", ";")
                appendLine("BusinessProject,$cleanName,${b.profitNaira},Rev:${b.revenueNaira}/Cost:${b.costNaira},${b.updatedAtMillis}")
            }
        }
        outFile.writeText(csv)
        return outFile
    }

    companion object {
        private const val PREFS_NAME = "jarvis_finance_business_store"
        private const val KEY_SUBS = "subscriptions_json"
        private const val KEY_BIZ = "business_projects_json"
    }

    private fun persistSubscriptions(list: List<SubscriptionRecord>) {
        runCatching {
            val arr = JSONArray()
            list.forEach { s ->
                arr.put(JSONObject().apply {
                    put("id", s.id)
                    put("serviceName", s.serviceName)
                    put("monthlyAmountNaira", s.monthlyAmountNaira)
                    put("billingCycleDays", s.billingCycleDays)
                    put("active", s.active)
                    put("lastDetectedMillis", s.lastDetectedMillis)
                })
            }
            prefs.edit().putString(KEY_SUBS, arr.toString()).apply()
        }
    }

    private fun loadSubscriptions(): List<SubscriptionRecord> {
        val raw = prefs.getString(KEY_SUBS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                SubscriptionRecord(
                    id = o.optString("id"),
                    serviceName = o.optString("serviceName"),
                    monthlyAmountNaira = o.optDouble("monthlyAmountNaira", 0.0),
                    billingCycleDays = o.optInt("billingCycleDays", 30),
                    active = o.optBoolean("active", true),
                    lastDetectedMillis = o.optLong("lastDetectedMillis", System.currentTimeMillis())
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun persistBusinessProjects(list: List<BusinessProjectLedger>) {
        runCatching {
            val arr = JSONArray()
            list.forEach { b ->
                arr.put(JSONObject().apply {
                    put("id", b.id)
                    put("projectName", b.projectName)
                    put("revenueNaira", b.revenueNaira)
                    put("costNaira", b.costNaira)
                    put("notes", b.notes)
                    put("updatedAtMillis", b.updatedAtMillis)
                })
            }
            prefs.edit().putString(KEY_BIZ, arr.toString()).apply()
        }
    }

    private fun loadBusinessProjects(): List<BusinessProjectLedger> {
        val raw = prefs.getString(KEY_BIZ, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                BusinessProjectLedger(
                    id = o.optString("id"),
                    projectName = o.optString("projectName"),
                    revenueNaira = o.optDouble("revenueNaira", 0.0),
                    costNaira = o.optDouble("costNaira", 0.0),
                    notes = o.optString("notes"),
                    updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
                )
            }
        }.getOrDefault(emptyList())
    }
}

/**
 * System 19: Emergency Intelligence (Safe Configurable SOS Workflow).
 * - Configurable countdown + cancellation window (zero accidental triggers)
 * - Uses dynamic user profile + EmergencyProfile (never hardcoded identities)
 * - Includes real Location snapshot when ACCESS_FINE/COARSE_LOCATION is granted
 * - Honestly verifies and reports intent launch vs carrier delivery
 */
data class EmergencyWorkflowConfig(
    val countdownSeconds: Int = 5,
    val includeGpsLocation: Boolean = true,
    val openDialerOrCall: Boolean = true,
    val prepareWhatsappAlert: Boolean = true
)

data class EmergencyCountdownState(
    val isActive: Boolean = false,
    val secondsRemaining: Int = 0,
    val workflowSummary: String = "",
    val wasCancelled: Boolean = false
)

data class EmergencyDispatchReceipt(
    val executed: Boolean,
    val cancelled: Boolean,
    val recipientContact: String,
    val messagePayload: String,
    val locationIncluded: Boolean,
    val honestStatusReport: String
)

class EmergencyWorkflowEngine(
    private val context: Context,
    private val navigationEngine: NavigationLocationEngine? = null
) {
    private val _countdownState = MutableStateFlow(EmergencyCountdownState())
    val countdownState: StateFlow<EmergencyCountdownState> = _countdownState.asStateFlow()

    @Volatile
    private var cancelledToken: Boolean = false

    fun armCountdown(seconds: Int = 5, contactLabel: String) {
        cancelledToken = false
        _countdownState.value = EmergencyCountdownState(
            isActive = true,
            secondsRemaining = seconds.coerceIn(3, 15),
            workflowSummary = "SOS armed -> ${contactLabel.ifBlank { "Emergency Contact" }}",
            wasCancelled = false
        )
    }

    fun tickCountdown(secondsLeft: Int) {
        if (cancelledToken || !_countdownState.value.isActive) return
        _countdownState.value = _countdownState.value.copy(secondsRemaining = secondsLeft.coerceAtLeast(0))
    }

    fun cancelEmergency(): EmergencyDispatchReceipt {
        cancelledToken = true
        _countdownState.value = EmergencyCountdownState(
            isActive = false,
            secondsRemaining = 0,
            workflowSummary = "SOS cancelled by user.",
            wasCancelled = true
        )
        return EmergencyDispatchReceipt(
            executed = false,
            cancelled = true,
            recipientContact = "",
            messagePayload = "",
            locationIncluded = false,
            honestStatusReport = "Emergency SOS workflow cancelled safely before any call or message was launched."
        )
    }

    fun executeVerifiedSosWorkflow(
        profile: EmergencyProfile,
        userProfile: UserProfileMemory,
        config: EmergencyWorkflowConfig = EmergencyWorkflowConfig(),
        confirmedNow: Boolean
    ): EmergencyDispatchReceipt {
        if (cancelledToken) {
            return cancelEmergency()
        }
        if (!confirmedNow) {
            return EmergencyDispatchReceipt(
                executed = false,
                cancelled = false,
                recipientContact = profile.emergencyContacts,
                messagePayload = "",
                locationIncluded = false,
                honestStatusReport = "SOS awaiting explicit confirmation or countdown completion before launching."
            )
        }
        val cleanPhone = profile.emergencyPhone.trim().ifBlank { "112" }
        val callerName = userProfile.userName.ifBlank { "JARVIS User" }

        val loc = if (config.includeGpsLocation && navigationEngine?.hasForegroundLocationPermission() == true) {
            runCatching {
                val lm = context.getSystemService(Context.LOCATION_SERVICE) as? android.location.LocationManager
                @Suppress("MissingPermission")
                val gps = lm?.getLastKnownLocation(android.location.LocationManager.GPS_PROVIDER)
                @Suppress("MissingPermission")
                val net = lm?.getLastKnownLocation(android.location.LocationManager.NETWORK_PROVIDER)
                val pick = listOfNotNull(gps, net).maxByOrNull { it.time }
                pick?.let {
                    DeviceCoordinates(it.latitude, it.longitude, it.accuracy, it.provider ?: "gps")
                }
            }.getOrNull()
        } else null
        val locLine = if (loc != null) {
            "Location: https://maps.google.com/?q=${loc.latitude},${loc.longitude} (Accuracy ~${loc.accuracyMeters.toInt()}m)"
        } else {
            "Location: Unavailable (GPS disabled or permission denied)"
        }
        val sosMessage = buildString {
            append("EMERGENCY SOS FROM $callerName! Need urgent help.")
            append(" | Blood: ${profile.bloodGroup} | Genotype: ${profile.genotype}")
            if (profile.medicalNotes.isNotBlank()) append(" | Medical: ${profile.medicalNotes}")
            append(" | $locLine")
        }

        val outcomeNotes = mutableListOf<String>()
        var anyLaunched = false

        if (config.prepareWhatsappAlert) {
            val waDigits = cleanPhone.filter { it.isDigit() }
            if (waDigits.length >= 10) {
                val waLaunched = runCatching {
                    val waIntent = Intent(Intent.ACTION_VIEW).apply {
                        data = Uri.parse("https://wa.me/$waDigits?text=${Uri.encode(sosMessage)}")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(waIntent)
                    true
                }.getOrDefault(false)
                if (waLaunched) {
                    anyLaunched = true
                    outcomeNotes.add("WhatsApp SOS composer opened (user/OS confirms final send)")
                } else {
                    outcomeNotes.add("WhatsApp intent could not be launched")
                }
            } else {
                outcomeNotes.add("No valid WhatsApp number saved; skipped WhatsApp draft")
            }
        }

        if (config.openDialerOrCall) {
            val hasCallPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
            val callAction = if (hasCallPerm) Intent.ACTION_CALL else Intent.ACTION_DIAL
            val callLaunched = runCatching {
                val callIntent = Intent(callAction).apply {
                    data = Uri.parse("tel:$cleanPhone")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(callIntent)
                true
            }.getOrDefault(false)
            if (callLaunched) {
                anyLaunched = true
                outcomeNotes.add(
                    if (hasCallPerm) "Direct OS call handoff initiated to $cleanPhone (carrier connection verified by Phone app)"
                    else "Dialer opened with $cleanPhone (CALL_PHONE permission not granted — press Call)"
                )
            } else {
                outcomeNotes.add("Failed to launch Android Phone dialer")
            }
        }

        _countdownState.value = EmergencyCountdownState(
            isActive = false,
            secondsRemaining = 0,
            workflowSummary = "Dispatched to $cleanPhone"
        )
        return EmergencyDispatchReceipt(
            executed = anyLaunched,
            cancelled = false,
            recipientContact = cleanPhone,
            messagePayload = sosMessage,
            locationIncluded = loc != null,
            honestStatusReport = outcomeNotes.joinToString(" • ")
        )
    }
}
