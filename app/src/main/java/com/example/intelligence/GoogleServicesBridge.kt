package com.example.intelligence

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import android.provider.ContactsContract
import com.example.firebase.getRememberedGoogleEmail
import com.example.firebase.getRememberedUserId
import com.example.hardware.JarvisPermissionManager
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class GoogleServiceAccessLevel(val label: String) {
    AVAILABLE_NOW("Available Now"),
    LOCAL_DEVICE_PROVIDER("Device Provider (Permission-Gated)"),
    INTENT_HANDOFF_ONLY("Installed App Intent Handoff"),
    REQUIRES_OAUTH_SCOPES("Requires Additional Workspace OAuth Scopes")
}

data class GoogleServiceCapabilityStatus(
    val serviceName: String,
    val accessLevel: GoogleServiceAccessLevel,
    val detail: String
)

data class LocalCalendarEventSummary(
    val title: String,
    val startTimeMillis: Long,
    val location: String
)

data class WorkspaceMessageSummary(
    val sender: String,
    val subject: String,
    val snippet: String,
    val receivedAtMillis: Long
)

data class WorkspaceDriveFileSummary(
    val id: String,
    val name: String,
    val mimeType: String,
    val modifiedAtMillis: Long
)

/**
 * Extension port for future Google Workspace REST APIs (Gmail/Drive/Calendar OAuth scopes).
 * Keeps today's implementation 100% honest when additional OAuth scopes are not yet authorized.
 */
interface GoogleWorkspaceApiAdapter {
    fun isAuthorizedFor(scope: String): Boolean
    suspend fun fetchRecentGmailMessages(query: String, limit: Int = 5): List<WorkspaceMessageSummary>
    suspend fun listDriveFiles(query: String, limit: Int = 8): List<WorkspaceDriveFileSummary>
    suspend fun fetchCalendarEvents(limit: Int = 6): List<LocalCalendarEventSummary>
}

object UnconfiguredGoogleWorkspaceAdapter : GoogleWorkspaceApiAdapter {
    override fun isAuthorizedFor(scope: String): Boolean = false
    override suspend fun fetchRecentGmailMessages(query: String, limit: Int): List<WorkspaceMessageSummary> = emptyList()
    override suspend fun listDriveFiles(query: String, limit: Int): List<WorkspaceDriveFileSummary> = emptyList()
    override suspend fun fetchCalendarEvents(limit: Int): List<LocalCalendarEventSummary> = emptyList()
}

/**
 * Modular Google Account & Services Bridge.
 * Uses currently active Google Sign-In identity (Jetpack Credential Manager ID token -> Firebase Auth),
 * Android device Contacts/Calendar ContentProviders when granted, and installed Google app Intent handoffs,
 * while strictly distinguishing live capabilities from ungranted Cloud Workspace OAuth scopes (Gmail/Drive/Photos/Tasks/Docs/Sheets).
 */
class GoogleServicesBridge(
    private val context: Context,
    private val permissionManager: JarvisPermissionManager,
    private val appRegistry: AndroidAppCapabilityRegistry,
    var workspaceAdapter: GoogleWorkspaceApiAdapter = UnconfiguredGoogleWorkspaceAdapter
) {

    fun getSignedInIdentitySummary(): Triple<String?, String?, Boolean> {
        val fbUser = runCatching { Firebase.auth.currentUser }.getOrNull()
        val email = fbUser?.email ?: getRememberedGoogleEmail(context)
        val uid = fbUser?.uid ?: getRememberedUserId(context)
        val liveSession = fbUser != null
        return Triple(email, uid, liveSession)
    }

    fun inspectCapabilities(): List<GoogleServiceCapabilityStatus> {
        val (email, uid, live) = getSignedInIdentitySummary()
        val installed = appRegistry.getCurrentProfiles()
        fun hasPkg(pkg: String): Boolean = installed.any { it.packageName.equals(pkg, ignoreCase = true) }

        val authStatus = if (!email.isNullOrBlank() || !uid.isNullOrBlank()) {
            GoogleServiceCapabilityStatus(
                serviceName = "Google Sign-In & Firebase Identity",
                accessLevel = GoogleServiceAccessLevel.AVAILABLE_NOW,
                detail = "Account: ${email ?: "uid=${uid?.take(8)}"} (${if (live) "active Firebase session" else "remembered profile"}, ID-token authentication only)."
            )
        } else {
            GoogleServiceCapabilityStatus(
                serviceName = "Google Sign-In & Firebase Identity",
                accessLevel = GoogleServiceAccessLevel.AVAILABLE_NOW,
                detail = "No active Google user signed in yet."
            )
        }

        val contactsStatus = if (permissionManager.isContactsGranted()) {
            val count = countLocalContacts()
            GoogleServiceCapabilityStatus(
                serviceName = "Contacts (Android ContactsContract)",
                accessLevel = GoogleServiceAccessLevel.LOCAL_DEVICE_PROVIDER,
                detail = "Granted — can search/read $count synced device contact(s) locally."
            )
        } else {
            GoogleServiceCapabilityStatus(
                serviceName = "Contacts (Android ContactsContract)",
                accessLevel = GoogleServiceAccessLevel.LOCAL_DEVICE_PROVIDER,
                detail = "Needs READ_CONTACTS runtime permission to read device contacts."
            )
        }

        val calendarStatus = if (permissionManager.isCalendarGranted()) {
            val upcomingCount = readUpcomingLocalCalendarEvents(limit = 5).size
            GoogleServiceCapabilityStatus(
                serviceName = "Calendar (Android CalendarContract)",
                accessLevel = GoogleServiceAccessLevel.LOCAL_DEVICE_PROVIDER,
                detail = "Granted — found $upcomingCount upcoming event(s) in synced device calendars."
            )
        } else {
            GoogleServiceCapabilityStatus(
                serviceName = "Calendar (Android CalendarContract)",
                accessLevel = GoogleServiceAccessLevel.LOCAL_DEVICE_PROVIDER,
                detail = "Needs READ_CALENDAR/WRITE_CALENDAR permission (Intent creation still available)."
            )
        }

        val gmailAuthorized = workspaceAdapter.isAuthorizedFor("gmail.readonly")
        val gmailStatus = GoogleServiceCapabilityStatus(
            serviceName = "Gmail Cloud Inbox API",
            accessLevel = when {
                gmailAuthorized -> GoogleServiceAccessLevel.AVAILABLE_NOW
                hasPkg("com.google.android.gm") -> GoogleServiceAccessLevel.INTENT_HANDOFF_ONLY
                else -> GoogleServiceAccessLevel.REQUIRES_OAUTH_SCOPES
            },
            detail = when {
                gmailAuthorized -> "Authorized via Workspace OAuth adapter (gmail.readonly)."
                hasPkg("com.google.android.gm") ->
                    "Can compose via mailto: or open Gmail app, and read active Gmail notifications if Notification Listener is enabled. Direct Gmail REST API requires gmail.readonly OAuth scope."
                else -> "Direct Gmail REST inbox/send API requires Google OAuth scopes & user consent."
            }
        )

        val driveAuthorized = workspaceAdapter.isAuthorizedFor("drive.readonly")
        val driveStatus = GoogleServiceCapabilityStatus(
            serviceName = "Google Drive / Docs / Sheets",
            accessLevel = if (driveAuthorized) GoogleServiceAccessLevel.AVAILABLE_NOW else GoogleServiceAccessLevel.REQUIRES_OAUTH_SCOPES,
            detail = if (driveAuthorized) {
                "Authorized via Workspace OAuth adapter (drive.readonly)."
            } else {
                "Files in Drive can be opened by the user via Android SAF Picker or Drive app (${if (hasPkg("com.google.android.apps.docs")) "installed" else "not detected"}). Direct Drive/Docs/Sheets REST sync requires Workspace OAuth scopes."
            }
        )

        val photosTasksStatus = GoogleServiceCapabilityStatus(
            serviceName = "Google Photos & Google Tasks Cloud",
            accessLevel = GoogleServiceAccessLevel.REQUIRES_OAUTH_SCOPES,
            detail = "No Google Photos Library or Tasks API OAuth scopes are configured; JARVIS manages local tasks and uses the zero-permission Android Photo Picker when sharing media."
        )

        return listOf(authStatus, contactsStatus, calendarStatus, gmailStatus, driveStatus, photosTasksStatus)
    }

    fun buildHonestCapabilityReport(): String {
        val statuses = inspectCapabilities()
        return buildString {
            append("**Google Account & Workspace Access Status**\n")
            statuses.forEach { st ->
                append("• **${st.serviceName}** [${st.accessLevel.label}]: ${st.detail}\n")
            }
        }.trim()
    }

    fun readUpcomingLocalCalendarEvents(limit: Int = 5): List<LocalCalendarEventSummary> {
        if (!permissionManager.isCalendarGranted()) return emptyList()
        val out = mutableListOf<LocalCalendarEventSummary>()
        val now = System.currentTimeMillis()
        val endWindow = now + 7L * 24L * 60L * 60L * 1000L
        runCatching {
            val proj = arrayOf(
                CalendarContract.Events.TITLE,
                CalendarContract.Events.DTSTART,
                CalendarContract.Events.EVENT_LOCATION
            )
            val sel = "${CalendarContract.Events.DTSTART} >= ? AND ${CalendarContract.Events.DTSTART} <= ?"
            val args = arrayOf(now.toString(), endWindow.toString())
            context.contentResolver.query(
                CalendarContract.Events.CONTENT_URI,
                proj,
                sel,
                args,
                "${CalendarContract.Events.DTSTART} ASC"
            )?.use { cursor ->
                val titleIdx = cursor.getColumnIndex(CalendarContract.Events.TITLE)
                val startIdx = cursor.getColumnIndex(CalendarContract.Events.DTSTART)
                val locIdx = cursor.getColumnIndex(CalendarContract.Events.EVENT_LOCATION)
                while (cursor.moveToNext() && out.size < limit) {
                    val title = if (titleIdx >= 0) cursor.getString(titleIdx).orEmpty().trim() else ""
                    if (title.isBlank()) continue
                    val start = if (startIdx >= 0) cursor.getLong(startIdx) else now
                    val loc = if (locIdx >= 0) cursor.getString(locIdx).orEmpty().trim() else ""
                    out.add(LocalCalendarEventSummary(title, start, loc))
                }
            }
        }
        return out
    }

    fun summarizeUpcomingLocalCalendarEvents(): String {
        if (!permissionManager.isCalendarGranted()) {
            return "Local device Calendar access is not granted yet (READ_CALENDAR). Grant Calendar permission in Settings or let me open your Calendar app directly."
        }
        val events = readUpcomingLocalCalendarEvents(limit = 6)
        if (events.isEmpty()) {
            return "No upcoming calendar events were found in your synced Android calendars for the next 7 days."
        }
        val fmt = SimpleDateFormat("EEE d MMM, h:mm a", Locale.US)
        return buildString {
            append("**Upcoming Synced Device Calendar Events (${events.size})**\n")
            events.forEach { ev ->
                val whenStr = fmt.format(Date(ev.startTimeMillis))
                val locSuffix = if (ev.location.isNotBlank()) " @ ${ev.location}" else ""
                append("• **${ev.title}** — $whenStr$locSuffix\n")
            }
        }.trim()
    }

    fun launchInstalledGoogleApp(packageName: String, label: String): ActionExecutionResult {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
            ?: return ActionExecutionResult(
                success = false,
                toolName = "GOOGLE_APP_HANDOFF",
                target = label,
                methodUsed = "package_manager",
                userMessage = "$label ($packageName) is not installed on this device.",
                rootCause = FailureRootCause.NOT_INSTALLED
            )
        return runCatching {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launchIntent)
            ActionExecutionResult(
                success = true,
                toolName = "GOOGLE_APP_HANDOFF",
                target = label,
                methodUsed = "google_app_launch",
                packageLaunched = packageName,
                userMessage = "Opened $label."
            )
        }.getOrElse { err ->
            ActionExecutionResult(
                success = false,
                toolName = "GOOGLE_APP_HANDOFF",
                target = label,
                methodUsed = "google_app_launch",
                userMessage = "Could not open $label: ${err.localizedMessage ?: "restricted"}.",
                rootCause = FailureRootCause.ACTIVITY_NOT_FOUND
            )
        }
    }

    fun buildOpenDocumentPickerIntent(): Intent =
        Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }

    fun buildDriveWebHandoffUri(): Uri = Uri.parse("https://drive.google.com")

    private fun countLocalContacts(): Int {
        return runCatching {
            context.contentResolver.query(
                ContactsContract.Contacts.CONTENT_URI,
                arrayOf(ContactsContract.Contacts._ID),
                null,
                null,
                null
            )?.use { it.count } ?: 0
        }.getOrDefault(0)
    }
}
