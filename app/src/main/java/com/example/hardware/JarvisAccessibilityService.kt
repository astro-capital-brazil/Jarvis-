package com.example.hardware

import android.accessibilityservice.AccessibilityService
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo

private const val TAG = "JarvisAccessibility"

/**
 * Upgrade 9 & 16A: Deep App Control & Screen Content Reader.
 * Allows JARVIS to read visible screen text, tap named buttons/switches inside other apps,
 * and trigger system actions (Lock Screen, Quick Settings, Notifications, Recents, Screenshot)
 * when the user grants Accessibility access once in Android Settings.
 */
class JarvisAccessibilityService : AccessibilityService() {

    private var lastObservedStamp = 0L
    private val mainHandler = Handler(Looper.getMainLooper())

    companion object {
        @Volatile
        var activeInstance: JarvisAccessibilityService? = null

        @Volatile
        var lastForegroundPackage: String = ""

        @Volatile
        var lastForegroundTimestamp: Long = 0L

        var onScreenTextChanged: ((packageName: String, visibleText: String) -> Unit)? = null
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        activeInstance = this
        Log.d(TAG, "Jarvis Accessibility Service connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString().orEmpty()
        if (pkg.isBlank() || pkg == packageName) return

        val now = System.currentTimeMillis()
        lastForegroundPackage = pkg
        lastForegroundTimestamp = now

        if (now - lastObservedStamp < 4000L) return
        lastObservedStamp = now

        val cb = onScreenTextChanged ?: return
        val visible = readVisibleScreenText()
        if (visible.isNotBlank()) {
            cb.invoke(pkg, visible)
        }
    }

    override fun onInterrupt() {
        Log.d(TAG, "Jarvis Accessibility Service interrupted")
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        if (activeInstance == this) {
            activeInstance = null
        }
        super.onDestroy()
    }

    data class AccessibilityUiNodeSnapshot(
        val text: String,
        val contentDescription: String,
        val viewIdResourceName: String,
        val className: String,
        val isClickable: Boolean,
        val isEditable: Boolean,
        val isCheckable: Boolean,
        val isChecked: Boolean,
        val isPassword: Boolean
    )

    data class ScreenUiSnapshot(
        val packageName: String,
        val nodes: List<AccessibilityUiNodeSnapshot>,
        val hasSensitiveAuthUi: Boolean,
        val sensitiveReason: String? = null
    )

    data class AccessibilityUiStep(
        val description: String,
        val actionType: String, // "CLICK", "INPUT", "SCROLL_FORWARD", "SCROLL_BACKWARD"
        val targetLabelOrId: String = "",
        val inputText: String = "",
        val desiredChecked: Boolean? = null,
        val delayAfterMs: Long = 550L
    )

    fun captureScreenSnapshot(maxNodes: Int = 40): ScreenUiSnapshot? {
        val root = rootInActiveWindow ?: return null
        val pkg = root.packageName?.toString().orEmpty()
        if (pkg.isBlank() || pkg == packageName) return null
        val nodes = mutableListOf<AccessibilityUiNodeSnapshot>()
        collectNodeSnapshots(root, nodes, maxNodes.coerceIn(5, 80))
        val (sensitive, reason) = detectSensitiveAuthScreenFromNodes(pkg, nodes)
        return ScreenUiSnapshot(
            packageName = pkg,
            nodes = nodes,
            hasSensitiveAuthUi = sensitive,
            sensitiveReason = reason
        )
    }

    fun detectSensitiveAuthScreen(): Pair<Boolean, String?> {
        val root = rootInActiveWindow ?: return false to null
        val pkg = root.packageName?.toString().orEmpty()
        val nodes = mutableListOf<AccessibilityUiNodeSnapshot>()
        collectNodeSnapshots(root, nodes, 40)
        return detectSensitiveAuthScreenFromNodes(pkg, nodes)
    }

    private fun detectSensitiveAuthScreenFromNodes(
        pkg: String,
        nodes: List<AccessibilityUiNodeSnapshot>
    ): Pair<Boolean, String?> {
        val lowerPkg = pkg.lowercase()
        if (lowerPkg.contains("biometric") || lowerPkg.contains("fingerprint") || lowerPkg.contains("keyguard")) {
            return true to "System biometric or lockscreen prompt active ($pkg)"
        }
        val passwordField = nodes.firstOrNull { it.isPassword }
        if (passwordField != null) {
            return true to "Password/PIN input field visible on screen"
        }
        val sensitiveCue = nodes.firstOrNull { n ->
            val combined = "${n.text} ${n.contentDescription} ${n.viewIdResourceName}".lowercase()
            combined.contains("enter pin") ||
                combined.contains("transaction pin") ||
                combined.contains("touch fingerprint") ||
                combined.contains("biometric") ||
                combined.contains("verify it's you") ||
                combined.contains("one-time password") ||
                combined.contains("enter otp")
        }
        return if (sensitiveCue != null) {
            true to "Sensitive authentication or payment PIN prompt detected"
        } else {
            false to null
        }
    }

    private fun collectNodeSnapshots(
        node: AccessibilityNodeInfo?,
        out: MutableList<AccessibilityUiNodeSnapshot>,
        maxNodes: Int
    ) {
        if (node == null || out.size >= maxNodes) return
        val text = node.text?.toString()?.trim().orEmpty()
        val desc = node.contentDescription?.toString()?.trim().orEmpty()
        val hint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            node.hintText?.toString()?.trim().orEmpty()
        } else ""
        val viewId = node.viewIdResourceName.orEmpty()
        val cls = node.className?.toString().orEmpty()
        val resolvedText = text.ifBlank { hint }
        if (resolvedText.isNotEmpty() || desc.isNotEmpty() || node.isClickable || node.isEditable || node.isPassword) {
            out.add(
                AccessibilityUiNodeSnapshot(
                    text = resolvedText,
                    contentDescription = desc,
                    viewIdResourceName = viewId,
                    className = cls,
                    isClickable = node.isClickable,
                    isEditable = node.isEditable,
                    isCheckable = node.isCheckable,
                    isChecked = node.isChecked,
                    isPassword = node.isPassword
                )
            )
        }
        for (i in 0 until node.childCount) {
            if (out.size >= maxNodes) break
            collectNodeSnapshots(node.getChild(i), out, maxNodes)
        }
    }

    fun readVisibleScreenText(maxChars: Int = 2400): String {
        val sb = StringBuilder()
        runCatching {
            val appWindows = windows.orEmpty()
                .filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
                .sortedByDescending { it.isActive }
            for (win in appWindows) {
                val winRoot = win.root ?: continue
                if (winRoot.packageName?.toString() == packageName) continue
                collectNodeText(winRoot, sb, maxChars)
                if (sb.length >= maxChars) break
            }
        }
        if (sb.isEmpty()) {
            val root = rootInActiveWindow
            if (root != null && root.packageName?.toString() != packageName) {
                collectNodeText(root, sb, maxChars)
            }
        }
        return sb.toString().trim()
    }

    private fun collectNodeText(node: AccessibilityNodeInfo?, sb: StringBuilder, maxChars: Int) {
        if (node == null || sb.length >= maxChars) return
        val text = node.text?.toString()?.trim().orEmpty()
        val desc = node.contentDescription?.toString()?.trim().orEmpty()
        val hint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            node.hintText?.toString()?.trim().orEmpty()
        } else ""
        val primary = text.ifBlank { desc }.ifBlank { hint }
        if (primary.isNotEmpty()) {
            sb.append(primary).append('\n')
        }
        for (i in 0 until node.childCount) {
            if (sb.length >= maxChars) break
            collectNodeText(node.getChild(i), sb, maxChars)
        }
    }

    fun clickNodeByViewIdOrText(targetLabelOrId: String, desiredChecked: Boolean? = null): Boolean {
        val (sensitive, _) = detectSensitiveAuthScreen()
        if (sensitive) {
            Log.w(TAG, "Refusing UI click on sensitive/biometric screen.")
            return false
        }
        val root = rootInActiveWindow ?: return false
        if (targetLabelOrId.contains(":id/") || targetLabelOrId.startsWith("id/")) {
            val idMatches = root.findAccessibilityNodeInfosByViewId(targetLabelOrId).orEmpty()
            for (node in idMatches) {
                if (performClickWithCheckState(node, desiredChecked)) return true
            }
        }
        return clickNodeByText(targetLabelOrId, desiredChecked)
    }

    fun clickNodeByText(targetLabel: String, desiredChecked: Boolean? = null): Boolean {
        val root = rootInActiveWindow ?: return false
        val matches = root.findAccessibilityNodeInfosByText(targetLabel).orEmpty()
        for (node in matches) {
            if (performClickWithCheckState(node, desiredChecked)) return true
        }
        return false
    }

    private fun performClickWithCheckState(node: AccessibilityNodeInfo, desiredChecked: Boolean?): Boolean {
        if (desiredChecked != null) {
            val toggleNode = findNearbyCheckableNode(node)
            if (toggleNode != null) {
                if (toggleNode.isChecked == desiredChecked) {
                    return true
                }
                if (toggleNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    return true
                }
            }
        }
        var cursor: AccessibilityNodeInfo? = node
        var depth = 0
        while (cursor != null && depth < 5) {
            if (cursor.isClickable) {
                if (desiredChecked != null && cursor.isCheckable && cursor.isChecked == desiredChecked) {
                    return true
                }
                return cursor.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
            cursor = cursor.parent
            depth++
        }
        return false
    }

    fun executeMultiStepSequence(
        steps: List<AccessibilityUiStep>,
        onCompleted: ((Boolean, String) -> Unit)? = null
    ) {
        if (steps.isEmpty()) {
            onCompleted?.invoke(true, "No UI steps required.")
            return
        }
        fun runStep(index: Int) {
            if (index >= steps.size) {
                onCompleted?.invoke(true, "Completed ${steps.size} accessibility UI step(s).")
                return
            }
            val (sensitive, reason) = detectSensitiveAuthScreen()
            if (sensitive) {
                onCompleted?.invoke(false, "Stopped safely before sensitive screen: ${reason ?: "PIN/Biometric guard"}.")
                return
            }
            val step = steps[index]
            val ok = when (step.actionType.uppercase()) {
                "CLICK" -> clickNodeByViewIdOrText(step.targetLabelOrId, step.desiredChecked)
                "INPUT" -> inputTextIntoNode(step.targetLabelOrId.ifBlank { null }, step.inputText)
                "SCROLL_FORWARD" -> scrollWindow(forward = true)
                "SCROLL_BACKWARD" -> scrollWindow(forward = false)
                else -> false
            }
            if (!ok) {
                onCompleted?.invoke(false, "Stopped at step ${index + 1} (${step.description}): target unavailable.")
                return
            }
            mainHandler.postDelayed({ runStep(index + 1) }, step.delayAfterMs.coerceIn(200L, 4000L))
        }
        runStep(0)
    }

    private fun findNearbyCheckableNode(anchor: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (anchor.isCheckable) return anchor
        var container: AccessibilityNodeInfo? = anchor.parent
        var depth = 0
        while (container != null && depth < 3) {
            val found = findFirstCheckableDescendant(container)
            if (found != null) return found
            container = container.parent
            depth++
        }
        return null
    }

    private fun findFirstCheckableDescendant(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isCheckable) return node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val res = findFirstCheckableDescendant(child)
            if (res != null) return res
        }
        return null
    }

    /**
     * Schedules an accessibility UI tap after launching Settings or Google Play Store so JARVIS
     * can complete switches/buttons (Update, Install, Hotspot, Mobile Data, Eye Comfort) hands-free.
     */
    fun scheduleClickAnyOf(
        labels: List<String>,
        desiredChecked: Boolean? = null,
        delayMs: Long = 1200L
    ) {
        if (labels.isEmpty()) return
        val attemptTimes = listOf(delayMs, delayMs + 900L)
        var acted = false
        attemptTimes.forEach { waitMs ->
            mainHandler.postDelayed({
                if (acted) return@postDelayed
                for (label in labels) {
                    if (clickNodeByText(label, desiredChecked)) {
                        acted = true
                        Log.d(TAG, "Auto-tapped '$label' (desiredChecked=$desiredChecked)")
                        break
                    }
                }
            }, waitMs)
        }
    }

    fun readFocusedEditableText(targetHint: String? = null): String? {
        val root = rootInActiveWindow ?: return null
        val hintLower = targetHint?.lowercase()?.trim().orEmpty()
        val editable = findEditableNode(root, hintLower)
            ?: root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.takeIf { it.isEditable }
            ?: findEditableNode(root, "")
            ?: return null
        val showingHint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            editable.isShowingHintText
        } else {
            false
        }
        return if (showingHint) "" else editable.text?.toString().orEmpty()
    }

    fun updateFocusedEditableText(targetHint: String? = null, newText: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val hintLower = targetHint?.lowercase()?.trim().orEmpty()
        val editable = findEditableNode(root, hintLower)
            ?: root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.takeIf { it.isEditable }
            ?: findEditableNode(root, "")
            ?: return false
        editable.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = android.os.Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, newText)
        }
        val setOk = editable.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        if (setOk) {
            val selArgs = android.os.Bundle().apply {
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, newText.length)
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, newText.length)
            }
            runCatching { editable.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, selArgs) }
        }
        return setOk
    }

    fun hasFocusedEditableField(targetHint: String? = null): Boolean {
        val root = rootInActiveWindow ?: return false
        val hintLower = targetHint?.lowercase()?.trim().orEmpty()
        return findEditableNode(root, hintLower) != null ||
            root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.isEditable == true ||
            findEditableNode(root, "") != null
    }

    fun inputTextIntoNode(targetHint: String?, textToInput: String): Boolean =
        updateFocusedEditableText(targetHint, textToInput)

    private fun findEditableNode(node: AccessibilityNodeInfo?, hintLower: String): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isEditable) {
            if (hintLower.isBlank()) return node
            val nodeHint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                node.hintText?.toString()?.lowercase().orEmpty()
            } else ""
            val nodeText = node.text?.toString()?.lowercase().orEmpty()
            val nodeDesc = node.contentDescription?.toString()?.lowercase().orEmpty()
            if (nodeHint.contains(hintLower) || nodeText.contains(hintLower) || nodeDesc.contains(hintLower)) {
                return node
            }
        }
        for (i in 0 until node.childCount) {
            val found = findEditableNode(node.getChild(i), hintLower)
            if (found != null) return found
        }
        return null
    }

    fun scrollWindow(forward: Boolean): Boolean {
        val root = rootInActiveWindow ?: return false
        val scrollable = findScrollableNode(root) ?: return false
        val action = if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        return scrollable.performAction(action)
    }

    private fun findScrollableNode(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isScrollable) return node
        for (i in 0 until node.childCount) {
            val found = findScrollableNode(node.getChild(i))
            if (found != null) return found
        }
        return null
    }

    fun scheduleInAppSequence(
        textToInput: String? = null,
        inputHint: String? = null,
        clickLabelsAfter: List<String> = emptyList(),
        delayMs: Long = 1300L
    ) {
        mainHandler.postDelayed({
            if (!textToInput.isNullOrBlank()) {
                inputTextIntoNode(inputHint, textToInput)
            }
            if (clickLabelsAfter.isNotEmpty()) {
                scheduleClickAnyOf(clickLabelsAfter, desiredChecked = null, delayMs = 650L)
            }
        }, delayMs)
    }

    fun performLockScreen(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
        } else {
            false
        }
    }

    fun performTakeScreenshot(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)
        } else {
            false
        }
    }

    fun openQuickSettings(): Boolean = performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
    fun openNotificationsShade(): Boolean = performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
    fun openRecentApps(): Boolean = performGlobalAction(GLOBAL_ACTION_RECENTS)
    fun performNavigateBack(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)
    fun performNavigateHome(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)
}
