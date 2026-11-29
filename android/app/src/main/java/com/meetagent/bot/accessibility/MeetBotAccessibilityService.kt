package com.meetagent.bot.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.meetagent.bot.BotState

/**
 * Meet Agent — on-device meeting agent (v0.01 "Base Form").
 *
 * What it does (and nothing else):
 *  1. Watches ONLY the Google Meet app (com.google.android.apps.tachyon) and
 *     Chrome (https://meet.google.com fallback), and only while a user-started
 *     session is armed.
 *  2. On the pre-join screen: mutes mic & camera, dismisses consent popups,
 *     then presses "Join now" / "Ask to join" / "Switch here".
 *  3. While in call: reports the IN_CALL state (button "Leave call" visible).
 *  4. When the user asks to leave: presses "Leave call" (and the confirmation
 *     sheet), then tears the session down.
 *
 * What it never does: reads passwords/2FA, reads chat, records audio, touches
 * anything outside the meeting screen, or acts while disarmed.
 */
class MeetBotAccessibilityService : AccessibilityService() {

    interface BotStateListener {
        fun onBotState(state: BotState, message: String)
    }

    companion object {
        @Volatile private var instance: MeetBotAccessibilityService? = null
        @Volatile private var listener: BotStateListener? = null

        @Volatile var currentState: BotState = BotState.IDLE
            private set
        @Volatile private var currentMessage: String = ""

        /** Set true when the user starts a Meet session from inside the app. */
        @Volatile var armed: Boolean = false
            private set
        @Volatile private var pendingLeave: Boolean = false
        @Volatile private var leaveAttempts: Int = 0
        @Volatile private var pendingSince: Long = 0L

        private val recentActions = HashMap<String, Long>()

        // —— labels the agent reacts to (English Meet UI, late-2026) ——
        private val LEAVE_LABELS = listOf("leave call", "end call", "leave meeting", "hang up")
        private val IN_CALL_LABELS = listOf("leave call", "leave meeting")
        private val POPUP_LABELS = listOf("got it", "dismiss", "i understand", "not now", "maybe later")
        private val MUTE_MIC_LABELS = listOf("turn off microphone")
        private val MUTE_CAM_LABELS = listOf("turn off camera")
        private val CONTINUE_WITHOUT_LABELS = listOf(
            "continue without microphone and camera",
            "continue without mic and camera",
            "continue without microphone",
            "continue without camera"
        )
        private val JOIN_NOW_LABELS = listOf("join now", "switch here")
        private val ASK_TO_JOIN_LABELS = listOf("ask to join")
        private val GUEST_LABELS = listOf("continue as guest", "join as guest")

        fun setListener(l: BotStateListener?) {
            listener = l
            if (l != null) l.onBotState(currentState, currentMessage)
        }

        /** Called when the user taps "Join meeting" — arms the agent for a fresh session. */
        fun armSession() {
            synchronized(recentActions) { recentActions.clear() }
            armed = true
            pendingLeave = false
            leaveAttempts = 0
            setState(BotState.OPENING, "Opening Google Meet…")
        }

        /** Called when the user confirms Leave inside the app. */
        fun requestLeave() {
            pendingLeave = true
            leaveAttempts = 0
            pendingSince = System.currentTimeMillis()
            if (!armed) {
                // Not armed: still try once if Meet is on screen.
                armed = true
            }
            instance?.let { svc ->
                val root = svc.rootInActiveWindow
                if (root != null) {
                    try {
                        svc.handleRoot(root)
                    } finally {
                        runCatching { root.recycle() }
                    }
                }
            }
        }

        fun isConnected(): Boolean = instance != null

        /** Stop the agent entirely (e.g., session done, user dismissed). */
        fun stopSession() {
            armed = false
            pendingLeave = false
            leaveAttempts = 0
            setState(BotState.LEFT, "Session ended")
        }

        private fun setState(state: BotState, message: String) {
            currentState = state
            currentMessage = message
            listener?.onBotState(state, message)
        }
    }

    private val handler = Handler(Looper.getMainLooper())

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        serviceInfo = serviceInfo?.apply {
            eventTypes = AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED or
                AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
            feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
            flags = flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS or
                AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
            notificationTimeout = 120
        } ?: serviceInfo
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (!armed && !pendingLeave) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg != "com.google.android.apps.tachyon" && pkg != "com.android.chrome") return
        val root = rootInActiveWindow ?: return
        try {
            handleRoot(root)
        } catch (_: Throwable) {
            // Never crash the Meet app because of us.
        } finally {
            runCatching { root.recycle() }
        }
    }

    override fun onInterrupt() {}

    private fun handleRoot(root: AccessibilityNodeInfo) {
        val now = System.currentTimeMillis()
        val nodes = ArrayList<AccessibilityNodeInfo>(64)
        collectNodes(root, nodes, 0)
        try {
            // 1) Leave request always wins.
            if (pendingLeave) {
                if (clickAny(nodes, LEAVE_LABELS, "leave", 1100, now)) {
                    leaveAttempts += 1
                    setState(BotState.LEAVING, "Leaving the call…")
                    if (leaveAttempts >= 2) finalizeLeft()
                } else {
                    // No Leave button visible. If this persists >2.5s the call is
                    // already over (user left in Meet directly) — settle to LEFT.
                    if (now - pendingSince > 2500) finalizeLeft()
                }
                return
            }

            // 2) In-call detection.
            val inCall = hasAny(nodes, IN_CALL_LABELS)
            if (inCall && currentState != BotState.IN_CALL && currentState != BotState.LEAVING) {
                setState(BotState.IN_CALL, "You're in the call — mic & cam stay muted")
            }

            // 3) Consent / info popups ("Got it", "Dismiss"…).
            clickAny(nodes, POPUP_LABELS, "popup", 2200, now)

            // 4) Everything below only matters before the call starts.
            if (currentState.weight >= BotState.IN_CALL.weight) return

            clickAny(nodes, CONTINUE_WITHOUT_LABELS, "continue-without", 4000, now)
            clickAny(nodes, MUTE_MIC_LABELS, "mute-mic", 5000, now)
            clickAny(nodes, MUTE_CAM_LABELS, "mute-cam", 5000, now)

            if (currentState != BotState.LOBBY) {
                if (clickAny(nodes, JOIN_NOW_LABELS, "join-now", 2500, now)) {
                    setState(BotState.JOINING, "Joining…")
                } else if (clickAny(nodes, ASK_TO_JOIN_LABELS, "ask-to-join", 2500, now)) {
                    setState(BotState.LOBBY, "Waiting in the lobby — the host will admit you")
                } else if (clickAny(nodes, GUEST_LABELS, "join-guest", 2500, now)) {
                    setState(BotState.JOINING, "Joining as guest…")
                } else if (currentState == BotState.OPENING) {
                    setState(BotState.PRE_JOIN, "Getting the pre-join screen ready…")
                }
            }
        } finally {
            nodes.forEach { runCatching { it.recycle() } }
        }
    }

    private fun finalizeLeft() {
        pendingLeave = false
        armed = false
        setState(BotState.LEFT, "You've left the call")
    }

    private fun collectNodes(node: AccessibilityNodeInfo?, out: MutableList<AccessibilityNodeInfo>, depth: Int) {
        if (node == null || depth > 60) return
        out.add(node)
        val count = node.childCount
        for (i in 0 until count) {
            collectNodes(node.getChild(i), out, depth + 1)
        }
    }

    private fun hasAny(nodes: List<AccessibilityNodeInfo>, labels: List<String>): Boolean =
        nodes.any { matches(it, labels) }

    /** Clicks the first node matching [labels], respecting a per-key throttle. */
    private fun clickAny(
        nodes: List<AccessibilityNodeInfo>,
        labels: List<String>,
        key: String,
        minIntervalMs: Long,
        now: Long
    ): Boolean {
        synchronized(recentActions) {
            if (now - (recentActions[key] ?: 0L) < minIntervalMs) return false
        }
        // Prefer clickable matches; fall back to any match (parent resolved on click).
        val match = nodes.firstOrNull { it.isClickable && matches(it, labels) }
            ?: nodes.firstOrNull { matches(it, labels) }
            ?: return false
        if (!clickWithParent(match)) return false
        synchronized(recentActions) { recentActions[key] = now }
        return true
    }

    private fun matches(node: AccessibilityNodeInfo, labels: List<String>): Boolean {
        val text = node.text?.toString()?.lowercase()
        val desc = node.contentDescription?.toString()?.lowercase()
        val viewId = node.viewIdResourceName?.lowercase()
        return labels.any { needle ->
            (text?.contains(needle) == true) ||
                (desc?.contains(needle) == true) ||
                (viewId?.contains(needle) == true)
        }
    }

    /** ACTION_CLICK on the node, or its nearest clickable ancestor (1–2 levels). */
    private fun clickWithParent(node: AccessibilityNodeInfo): Boolean {
        if (node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
        val parent = node.parent
        if (parent != null) {
            try {
                if (parent.isClickable && parent.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
                val grandparent = parent.parent
                if (grandparent != null) {
                    try {
                        if (grandparent.isClickable &&
                            grandparent.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                        ) return true
                    } finally {
                        runCatching { grandparent.recycle() }
                    }
                }
            } finally {
                runCatching { parent.recycle() }
            }
        }
        return false
    }
}
