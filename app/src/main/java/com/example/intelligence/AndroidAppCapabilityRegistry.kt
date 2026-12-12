package com.example.intelligence

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

enum class AppFunctionalCategory(val label: String) {
    MESSAGING("Messaging & Chat"),
    EMAIL("Email"),
    BROWSER("Web Browser"),
    MEDIA_AUDIO("Music & Audio"),
    MEDIA_VIDEO("Video & Streaming"),
    FINANCE_PAYMENT("Finance & Payments"),
    SOCIAL("Social"),
    PRODUCTIVITY("Productivity & Docs"),
    FILES_STORAGE("Files & Storage"),
    CAMERA_PHOTOS("Camera & Photos"),
    MAPS_NAVIGATION("Maps & Navigation"),
    SHOPPING("Shopping"),
    SYSTEM_UTILITY("System & Settings"),
    OTHER("General App")
}

enum class AppInteractionMethod(val label: String) {
    DIRECT_LAUNCH("Direct Launcher"),
    INTENT_VIEW_SEARCH("Intent / Deep Link / Search"),
    INTENT_SEND_SHARE("Android Share Sheet"),
    INTENT_SENDTO("Direct Compose (mailto/smsto)"),
    NOTIFICATION_INLINE_REPLY("Notification Inline Reply"),
    ACCESSIBILITY_UI_CONTROL("Accessibility UI Automation"),
    MEDIA_SESSION_CONTROL("MediaSession / KeyEvent"),
    CONTENT_PROVIDER("Authorized Provider / SAF")
}

data class AppCapabilityProfile(
    val packageName: String,
    val appName: String,
    val categories: Set<AppFunctionalCategory>,
    val supportedMethods: Set<AppInteractionMethod>,
    val launchableActivityName: String? = null,
    val isSystemApp: Boolean = false,
    val versionName: String? = null,
    val supportsInlineReplyObserved: Boolean = false,
    val lastUpdatedMillis: Long = System.currentTimeMillis()
) {
    fun toInstalledAppInfo(): InstalledAppInfo {
        return InstalledAppInfo(
            packageName = packageName,
            label = appName,
            categories = categories.map { it.name }.toSet()
        )
    }
}

/**
 * Dynamic Installed App Discovery & Capability Registry.
 * Discovers installed applications from Android PackageManager without relying solely on static
 * hardcoded packages, infers their functional categories and supported interaction mechanisms,
 * and updates automatically when packages are added, removed, or replaced.
 */
class AndroidAppCapabilityRegistry private constructor(context: Context) {

    private val appContext: Context = context.applicationContext ?: context
    private val _profiles = MutableStateFlow<List<AppCapabilityProfile>>(emptyList())
    val profiles: StateFlow<List<AppCapabilityProfile>> = _profiles.asStateFlow()

    private val inlineReplyPackages = LinkedHashSet<String>()

    @Volatile
    private var lastRefreshReason: String = "init"

    @Volatile
    private var lastRefreshedAtMillis: Long = 0L

    init {
        refreshRegistry("initial_boot")
    }

    @SuppressLint("QueryPermissionsNeeded")
    @Synchronized
    fun refreshRegistry(reason: String = "manual"): List<AppCapabilityProfile> {
        val pm = appContext.packageManager
        val discovered = LinkedHashMap<String, MutableProfileAccumulator>()

        fun ensureEntry(pkg: String, labelHint: String? = null, activityName: String? = null): MutableProfileAccumulator {
            val existing = discovered[pkg]
            if (existing != null) {
                if (existing.launchableActivityName.isNullOrBlank() && !activityName.isNullOrBlank()) {
                    existing.launchableActivityName = activityName
                }
                if (!labelHint.isNullOrBlank() && (existing.appName == pkg || existing.appName.isBlank())) {
                    existing.appName = labelHint
                }
                return existing
            }
            val resolvedLabel = labelHint?.takeIf { it.isNotBlank() } ?: resolveAppLabel(pm, pkg)
            val appInfo = runCatching { getAppInfoCompat(pm, pkg) }.getOrNull()
            val isSystem = appInfo != null && ((appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0)
            val versionName = runCatching { getVersionNameCompat(pm, pkg) }.getOrNull()
            return MutableProfileAccumulator(
                packageName = pkg,
                appName = resolvedLabel,
                launchableActivityName = activityName,
                isSystemApp = isSystem,
                versionName = versionName
            ).also {
                discovered[pkg] = it
            }
        }

        // 1. Primary discovery: all launchable applications visible via PackageManager
        runCatching {
            val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            queryActivitiesCompat(pm, launcherIntent).forEach { resolveInfo ->
                val act = resolveInfo.activityInfo ?: return@forEach
                val pkg = act.packageName ?: return@forEach
                val label = runCatching { resolveInfo.loadLabel(pm).toString().trim() }.getOrNull()
                val entry = ensureEntry(pkg, label, act.name)
                entry.supportedMethods.add(AppInteractionMethod.DIRECT_LAUNCH)
                entry.supportedMethods.add(AppInteractionMethod.ACCESSIBILITY_UI_CONTROL)
            }
        }

        // 2. Intent-capability probes across core Android actions/categories
        val intentProbes: List<Pair<Intent, Pair<AppFunctionalCategory, Set<AppInteractionMethod>>>> = listOf(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MUSIC) to
                Pair(AppFunctionalCategory.MEDIA_AUDIO, setOf(AppInteractionMethod.DIRECT_LAUNCH, AppInteractionMethod.MEDIA_SESSION_CONTROL)),
            Intent(MediaStore.INTENT_ACTION_MUSIC_PLAYER) to
                Pair(AppFunctionalCategory.MEDIA_AUDIO, setOf(AppInteractionMethod.DIRECT_LAUNCH, AppInteractionMethod.MEDIA_SESSION_CONTROL)),
            Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH) to
                Pair(AppFunctionalCategory.MEDIA_AUDIO, setOf(AppInteractionMethod.INTENT_VIEW_SEARCH, AppInteractionMethod.MEDIA_SESSION_CONTROL)),
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING) to
                Pair(AppFunctionalCategory.MESSAGING, setOf(AppInteractionMethod.DIRECT_LAUNCH, AppInteractionMethod.INTENT_SENDTO)),
            Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")) to
                Pair(AppFunctionalCategory.MESSAGING, setOf(AppInteractionMethod.INTENT_SENDTO)),
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_EMAIL) to
                Pair(AppFunctionalCategory.EMAIL, setOf(AppInteractionMethod.DIRECT_LAUNCH, AppInteractionMethod.INTENT_SENDTO)),
            Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")) to
                Pair(AppFunctionalCategory.EMAIL, setOf(AppInteractionMethod.INTENT_SENDTO)),
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_BROWSER) to
                Pair(AppFunctionalCategory.BROWSER, setOf(AppInteractionMethod.DIRECT_LAUNCH, AppInteractionMethod.INTENT_VIEW_SEARCH)),
            Intent(Intent.ACTION_VIEW, Uri.parse("https://www.example.com")) to
                Pair(AppFunctionalCategory.BROWSER, setOf(AppInteractionMethod.INTENT_VIEW_SEARCH)),
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR) to
                Pair(AppFunctionalCategory.PRODUCTIVITY, setOf(AppInteractionMethod.DIRECT_LAUNCH, AppInteractionMethod.CONTENT_PROVIDER)),
            Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=map")) to
                Pair(AppFunctionalCategory.MAPS_NAVIGATION, setOf(AppInteractionMethod.INTENT_VIEW_SEARCH)),
            Intent(MediaStore.ACTION_IMAGE_CAPTURE) to
                Pair(AppFunctionalCategory.CAMERA_PHOTOS, setOf(AppInteractionMethod.INTENT_VIEW_SEARCH)),
            Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
            } to Pair(AppFunctionalCategory.FILES_STORAGE, setOf(AppInteractionMethod.CONTENT_PROVIDER)),
            Intent(Intent.ACTION_SEND).apply { type = "*/*" } to
                Pair(AppFunctionalCategory.OTHER, setOf(AppInteractionMethod.INTENT_SEND_SHARE)),
            Intent(Intent.ACTION_SEARCH) to
                Pair(AppFunctionalCategory.OTHER, setOf(AppInteractionMethod.INTENT_VIEW_SEARCH))
        )

        intentProbes.forEach { (probeIntent, spec) ->
            val (categoryHint, methods) = spec
            runCatching {
                queryActivitiesCompat(pm, probeIntent).forEach { resolveInfo ->
                    val act = resolveInfo.activityInfo ?: return@forEach
                    val pkg = act.packageName ?: return@forEach
                    val label = runCatching { resolveInfo.loadLabel(pm).toString().trim() }.getOrNull()
                    val entry = ensureEntry(pkg, label, act.name)
                    if (categoryHint != AppFunctionalCategory.OTHER) {
                        entry.categories.add(categoryHint)
                    }
                    entry.supportedMethods.addAll(methods)
                }
            }
        }

        // 3. Fallback check for well-known launchable packages that may omit generic CATEGORY_LAUNCHER filters on OEMs
        val fallbackPackageChecks = listOf(
            "com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger", "com.facebook.orca",
            "com.instagram.android", "com.facebook.katana", "com.google.android.gm",
            "com.android.chrome", "com.spotify.music", "com.google.android.apps.youtube.music",
            "com.google.android.youtube", "com.audiomack", "com.afmobi.boomplayer",
            "com.google.android.apps.photos", "com.google.android.apps.docs",
            "com.google.android.calendar", "com.google.android.apps.maps", "com.android.vending"
        )
        fallbackPackageChecks.forEach { pkg ->
            if (!discovered.containsKey(pkg) && pm.getLaunchIntentForPackage(pkg) != null) {
                val entry = ensureEntry(pkg)
                entry.supportedMethods.add(AppInteractionMethod.DIRECT_LAUNCH)
            }
        }

        // 4. Classify every discovered app dynamically from ApplicationInfo.category + package/label metadata
        val now = System.currentTimeMillis()
        val list = discovered.values
            .filter { it.packageName != appContext.packageName }
            .map { acc ->
                val appInfo = runCatching { getAppInfoCompat(pm, acc.packageName) }.getOrNull()
                classifyAppIntoCategories(acc, appInfo)
                if (acc.packageName in inlineReplyPackages) {
                    acc.supportedMethods.add(AppInteractionMethod.NOTIFICATION_INLINE_REPLY)
                }
                if (acc.categories.isEmpty()) {
                    acc.categories.add(AppFunctionalCategory.OTHER)
                }
                AppCapabilityProfile(
                    packageName = acc.packageName,
                    appName = acc.appName,
                    categories = acc.categories.toSet(),
                    supportedMethods = acc.supportedMethods.toSet(),
                    launchableActivityName = acc.launchableActivityName,
                    isSystemApp = acc.isSystemApp,
                    versionName = acc.versionName,
                    supportsInlineReplyObserved = acc.packageName in inlineReplyPackages,
                    lastUpdatedMillis = now
                )
            }
            .sortedWith(compareBy<AppCapabilityProfile> { it.isSystemApp }.thenBy { it.appName.lowercase(Locale.ROOT) })

        lastRefreshReason = reason
        lastRefreshedAtMillis = now
        _profiles.value = list
        return list
    }

    fun markInlineReplyObserved(packageName: String) {
        if (packageName.isBlank() || packageName == appContext.packageName) return
        val added = synchronized(this) { inlineReplyPackages.add(packageName) }
        if (added) {
            _profiles.value = _profiles.value.map { profile ->
                if (profile.packageName == packageName) {
                    profile.copy(
                        supportedMethods = profile.supportedMethods + AppInteractionMethod.NOTIFICATION_INLINE_REPLY,
                        supportsInlineReplyObserved = true,
                        lastUpdatedMillis = System.currentTimeMillis()
                    )
                } else {
                    profile
                }
            }
        }
    }

    fun getCurrentProfiles(ensureLoaded: Boolean = true): List<AppCapabilityProfile> {
        if (ensureLoaded && _profiles.value.isEmpty()) {
            return refreshRegistry("lazy_access")
        }
        return _profiles.value
    }

    fun findAppsByCategory(category: AppFunctionalCategory): List<AppCapabilityProfile> {
        return getCurrentProfiles().filter { category in it.categories }
    }

    fun findBestAppForQuery(query: String, preferredPackage: String? = null): AppCapabilityProfile? {
        val current = getCurrentProfiles()
        val clean = query
            .replace(Regex("^(?:my|the|open|launch|start)\\s+", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+(?:app|now|please|for me)$", RegexOption.IGNORE_CASE), "")
            .trim()
        if (clean.isBlank() && !preferredPackage.isNullOrBlank()) {
            return current.firstOrNull { it.packageName.equals(preferredPackage, ignoreCase = true) }
        }
        if (clean.isBlank()) return null

        val lower = clean.lowercase(Locale.ROOT)
        if (!preferredPackage.isNullOrBlank()) {
            current.firstOrNull {
                it.packageName.equals(preferredPackage, ignoreCase = true) &&
                    (it.appName.lowercase(Locale.ROOT).contains(lower) || it.packageName.lowercase(Locale.ROOT).contains(lower))
            }?.let { return it }
        }

        // Exact package or label match first
        current.firstOrNull {
            it.packageName.equals(clean, ignoreCase = true) ||
                it.appName.equals(clean, ignoreCase = true)
        }?.let { return it }

        // Substring match against app name or package segment
        current.firstOrNull {
            it.appName.lowercase(Locale.ROOT).contains(lower) ||
                lower.contains(it.appName.lowercase(Locale.ROOT))
        }?.let { return it }

        return current.firstOrNull { profile ->
            profile.packageName.lowercase(Locale.ROOT).split('.').any { seg -> seg == lower || (lower.length >= 4 && seg.contains(lower)) }
        }
    }

    fun toInstalledAppInfos(categoryFilter: AppFunctionalCategory? = null): List<InstalledAppInfo> {
        val source = if (categoryFilter == null) getCurrentProfiles() else findAppsByCategory(categoryFilter)
        return source.map { it.toInstalledAppInfo() }
    }

    fun formatRegistrySummary(categoryFilter: AppFunctionalCategory? = null): String {
        val all = getCurrentProfiles()
        val filtered = if (categoryFilter != null) all.filter { categoryFilter in it.categories } else all
        val grouped = AppFunctionalCategory.entries.mapNotNull { cat ->
            val items = filtered.filter { cat in it.categories }
            if (items.isEmpty()) null else cat to items
        }
        return buildString {
            append("**Universal App Capability Registry** (${filtered.size} app(s) indexed, refresh=\"$lastRefreshReason\")\n")
            grouped.take(10).forEach { (cat, apps) ->
                val sample = apps.take(5).joinToString(", ") { "${it.appName} [${it.supportedMethods.size} methods]" }
                val suffix = if (apps.size > 5) " +${apps.size - 5} more" else ""
                append("• **${cat.label} (${apps.size}):** $sample$suffix\n")
            }
        }.trim()
    }

    private fun classifyAppIntoCategories(acc: MutableProfileAccumulator, appInfo: ApplicationInfo?) {
        val combined = "${acc.packageName} ${acc.appName}".lowercase(Locale.ROOT)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && appInfo != null) {
            when (appInfo.category) {
                ApplicationInfo.CATEGORY_AUDIO -> {
                    acc.categories.add(AppFunctionalCategory.MEDIA_AUDIO)
                    acc.supportedMethods.add(AppInteractionMethod.MEDIA_SESSION_CONTROL)
                }
                ApplicationInfo.CATEGORY_VIDEO -> acc.categories.add(AppFunctionalCategory.MEDIA_VIDEO)
                ApplicationInfo.CATEGORY_SOCIAL -> acc.categories.add(AppFunctionalCategory.SOCIAL)
                ApplicationInfo.CATEGORY_IMAGE -> acc.categories.add(AppFunctionalCategory.CAMERA_PHOTOS)
                ApplicationInfo.CATEGORY_MAPS -> acc.categories.add(AppFunctionalCategory.MAPS_NAVIGATION)
                ApplicationInfo.CATEGORY_PRODUCTIVITY -> acc.categories.add(AppFunctionalCategory.PRODUCTIVITY)
            }
        }

        if (FINANCE_KEYWORDS.any { combined.contains(it) }) {
            acc.categories.add(AppFunctionalCategory.FINANCE_PAYMENT)
        }
        if (MESSAGING_KEYWORDS.any { combined.contains(it) }) {
            acc.categories.add(AppFunctionalCategory.MESSAGING)
            acc.supportedMethods.add(AppInteractionMethod.INTENT_SEND_SHARE)
        }
        if (EMAIL_KEYWORDS.any { combined.contains(it) }) {
            acc.categories.add(AppFunctionalCategory.EMAIL)
            acc.supportedMethods.add(AppInteractionMethod.INTENT_SENDTO)
        }
        if (BROWSER_KEYWORDS.any { combined.contains(it) }) {
            acc.categories.add(AppFunctionalCategory.BROWSER)
            acc.supportedMethods.add(AppInteractionMethod.INTENT_VIEW_SEARCH)
        }
        if (MUSIC_KEYWORDS.any { combined.contains(it) } && !combined.contains("mxplayer")) {
            acc.categories.add(AppFunctionalCategory.MEDIA_AUDIO)
            acc.supportedMethods.add(AppInteractionMethod.MEDIA_SESSION_CONTROL)
        }
        if (VIDEO_KEYWORDS.any { combined.contains(it) }) {
            acc.categories.add(AppFunctionalCategory.MEDIA_VIDEO)
        }
        if (SOCIAL_KEYWORDS.any { combined.contains(it) }) {
            acc.categories.add(AppFunctionalCategory.SOCIAL)
        }
        if (FILES_KEYWORDS.any { combined.contains(it) }) {
            acc.categories.add(AppFunctionalCategory.FILES_STORAGE)
        }
        if (CAMERA_PHOTOS_KEYWORDS.any { combined.contains(it) }) {
            acc.categories.add(AppFunctionalCategory.CAMERA_PHOTOS)
        }
        if (MAPS_KEYWORDS.any { combined.contains(it) }) {
            acc.categories.add(AppFunctionalCategory.MAPS_NAVIGATION)
        }
        if (PRODUCTIVITY_KEYWORDS.any { combined.contains(it) }) {
            acc.categories.add(AppFunctionalCategory.PRODUCTIVITY)
        }
        if (SHOPPING_KEYWORDS.any { combined.contains(it) }) {
            acc.categories.add(AppFunctionalCategory.SHOPPING)
        }
        if (SYSTEM_KEYWORDS.any { combined.contains(it) } || acc.isSystemApp) {
            if (acc.categories.isEmpty()) {
                acc.categories.add(AppFunctionalCategory.SYSTEM_UTILITY)
            }
        }
    }

    private fun resolveAppLabel(pm: PackageManager, pkg: String): String {
        return runCatching {
            val info = getAppInfoCompat(pm, pkg)
            pm.getApplicationLabel(info).toString().trim()
        }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: pkg.substringAfterLast('.').replaceFirstChar { it.uppercase(Locale.ROOT) }
    }

    @SuppressLint("QueryPermissionsNeeded")
    private fun queryActivitiesCompat(pm: PackageManager, intent: Intent) =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }

    private fun getAppInfoCompat(pm: PackageManager, pkg: String): ApplicationInfo =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getApplicationInfo(pkg, 0)
        }

    private fun getVersionNameCompat(pm: PackageManager, pkg: String): String? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0)).versionName
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(pkg, 0).versionName
        }

    private class MutableProfileAccumulator(
        val packageName: String,
        var appName: String,
        var launchableActivityName: String?,
        val isSystemApp: Boolean,
        val versionName: String?,
        val categories: LinkedHashSet<AppFunctionalCategory> = LinkedHashSet(),
        val supportedMethods: LinkedHashSet<AppInteractionMethod> = LinkedHashSet()
    )

    companion object {
        @Volatile
        private var instance: AndroidAppCapabilityRegistry? = null

        fun getInstance(context: Context): AndroidAppCapabilityRegistry {
            return instance ?: synchronized(this) {
                instance ?: AndroidAppCapabilityRegistry(context.applicationContext ?: context).also { instance = it }
            }
        }

        private val FINANCE_KEYWORDS = listOf(
            "bank", "pay", "wallet", "opay", "palmpay", "kuda", "moniepoint", "zenith",
            "gtbank", "gtworld", "access", "firstbank", "firstmobile", "uba", "fcmb",
            "fidelity", "sterling", "wema", "alat", "paypal", "revolut", "wise",
            "cashapp", "venmo", "zelle", "chipper", "paga", "carbon", "fairmoney", "fintech"
        )
        private val MESSAGING_KEYWORDS = listOf("whatsapp", "telegram", "messenger", "signal", "sms", "mms", "messages", "viber", "wechat")
        private val EMAIL_KEYWORDS = listOf("gmail", "google.android.gm", "outlook", "yahoo.mobile.client.android.mail", "protonmail", "mail")
        private val BROWSER_KEYWORDS = listOf("chrome", "firefox", "opera", "brave", "edge", "browser", "duckduckgo", "ucmobile")
        private val MUSIC_KEYWORDS = listOf("music", "spotify", "audiomack", "boomplay", "deezer", "tidal", "apple.android.music", "soundcloud", "audiobooks")
        private val VIDEO_KEYWORDS = listOf("youtube", "netflix", "primevideo", "tiktok", "musically", "vlc", "mxplayer", "disney", "video")
        private val SOCIAL_KEYWORDS = listOf("instagram", "facebook.katana", "twitter", "x.android", "snapchat", "linkedin", "reddit", "threads")
        private val FILES_KEYWORDS = listOf("files", "documentsui", "xender", "shareit", "drive", "dropbox", "filemanager", "zarchiver")
        private val CAMERA_PHOTOS_KEYWORDS = listOf("camera", "photos", "gallery", "snapseed", "lightroom")
        private val MAPS_KEYWORDS = listOf("maps", "waze", "uber", "bolt", "navigation")
        private val PRODUCTIVITY_KEYWORDS = listOf("calendar", "docs", "sheets", "slides", "keep", "notion", "notes", "office", "adobe.reader", "tasks", "clock")
        private val SHOPPING_KEYWORDS = listOf("amazon", "jumia", "konga", "aliexpress", "ebay", "temu", "jiji")
        private val SYSTEM_KEYWORDS = listOf("settings", "vending", "play store", "telecom", "dialer", "contacts")
    }
}
