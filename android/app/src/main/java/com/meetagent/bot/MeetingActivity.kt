package com.meetagent.bot

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.webkit.WebView
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject

/**
 * Meeting screen — the embedded browser IS the product.
 *
 * The user joins the call inside Meet Agent's own WebView (their signed-in
 * Google session). Every 1.1s we ask the page for its state and, before the
 * call starts, press the right buttons for them: dismiss popups, force mic &
 * camera off, then Join / Ask to join. During the call we show status only.
 * When the user taps our red Leave button, we dispatch a *real* touch to
 * Meet's Leave button (+ the confirmation sheet) — the same gesture a finger
 * would produce — then show the "Call ended" panel.
 */
class MeetingActivity : Activity(), MeetBrowser.BrowserHost {

    private lateinit var webView: WebView
    private lateinit var statusDot: ImageView
    private lateinit var statusText: TextView
    private lateinit var subText: TextView
    private lateinit var linkText: TextView
    private lateinit var leaveButton: Button
    private lateinit var endedPanel: LinearLayout

    private val handler = Handler(Looper.getMainLooper())
    private var leaveAttempts = 0
    private var leaveRequested = false
    private var ended = false
    private var joinPressed = false
    private var lastPopupAt = 0L
    private var lastMuteAt = 0L

    private lateinit var meetUrl: String

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_meeting)

        meetUrl = intent.getStringExtra(EXTRA_MEET_URL).orEmpty()
        if (meetUrl.isBlank()) {
            finish()
            return
        }

        statusDot = findViewById(R.id.state_dot)
        statusText = findViewById(R.id.state_text)
        subText = findViewById(R.id.state_sub)
        linkText = findViewById(R.id.link_text)
        leaveButton = findViewById(R.id.leave_button)
        endedPanel = findViewById(R.id.ended_panel)

        linkText.text = meetUrl.removePrefix("https://")

        webView = MeetBrowser.createWebView(this, enableWideViewport = false)
        val container = findViewById<android.widget.FrameLayout>(R.id.web_container)
        container.addView(webView, android.widget.FrameLayout.LayoutParams(-1, -1))

        leaveButton.setOnClickListener { onLeaveTapped() }
        findViewById<TextView>(R.id.done_button).setOnClickListener { finish() }

        applyStatus(MeetingStatus.OPENING, null)
        webView.loadUrl(meetUrl)
        startPolling()
    }

    override fun onDestroy() {
        stopPolling()
        MeetBrowser.flushCookies()
        webView.destroy()
        super.onDestroy()
    }

    override fun onPageFinished(url: String?) {
        // Cookies flushed by MeetBrowser; nothing else needed here.
    }

    // ────────────────────────────────────────────────────────────────
    // Leave — the one control that matters
    // ────────────────────────────────────────────────────────────────

    private fun onLeaveTapped() {
        if (ended || leaveRequested) return
        leaveRequested = true
        leaveButton.isEnabled = false
        applyStatus(MeetingStatus.LEAVING, null)
        tapAction("leave") { first ->
            handler.postDelayed({ tapAction("leave") { _ -> } }, 1_300)
            // The Leave button sits behind a confirmation sheet — keep tapping.
            handler.postDelayed({
                if (!ended) finishLeaveFlow()
            }, 2_600)
        }
    }

    private fun finishLeaveFlow() {
        ended = true
        MeetBrowser.flushCookies()
        applyStatus(MeetingStatus.LEFT, null)
    }

    // ────────────────────────────────────────────────────────────────
    // Polling — read Meet's DOM, press the right buttons
    // ────────────────────────────────────────────────────────────────

    private val poll = object : Runnable {
        override fun run() {
            if (ended) return
            webView.evaluateJavascript(MeetBrowser.STATE_JS) { raw ->
                val state = parseJsJson(raw)
                if (state != null) handleState(state)
            }
            handler.postDelayed(this, POLL_MS)
        }
    }

    private fun handleState(s: JSONObject) {
        val now = SystemClock.uptimeMillis()
        val micOff = s.optInt("micOff")
        val camOff = s.optInt("camOff")
        val joinNow = s.optInt("joinNow")
        val askJoin = s.optInt("askJoin")
        val switchHere = s.optInt("switchHere")
        val contNo = s.optInt("contNo")
        val leave = s.optInt("leave")
        val gotIt = s.optInt("gotIt")
        val signInWall = s.optInt("signIn") + s.optInt("onAuth")

        // Meet is showing its sign-in wall — Google needs you to trust this session.
        if (signInWall > 0 && !joinPressed) {
            if (now - lastPopupAt > 8_000) {
                lastPopupAt = now
                android.app.AlertDialog.Builder(this)
                    .setTitle("Google sign-in needed")
                    .setMessage("Meet can’t let you in until Google trusts this session — sign in (it takes a few seconds), then come back and paste the link.")
                    .setPositiveButton("Sign in now") { _, _ ->
                        startActivity(Intent(this, SignInActivity::class.java))
                        finish()
                    }
                    .setNegativeButton("Stay", null)
                    .show()
            }
            return
        }

        // In call? The Leave control exists only inside the call UI.
        if (leave > 0) {
            joinPressed = true
            applyStatus(MeetingStatus.IN_CALL, null)
            if (leaveRequested) {
                leaveAttempts++
                if (leaveAttempts >= 3) finishLeaveFlow()
            }
            return
        }

        // Consent / info popups first — they block everything else.
        if (gotIt > 0 && now - lastPopupAt > 2_500) {
            lastPopupAt = now
            tapAction("gotIt") { _ -> }
        }

        // Before joining: mute everything, always.
        if (now - lastMuteAt > 1_400) {
            lastMuteAt = now
            if (contNo > 0) tapAction("contNo") { _ -> }
            else if (micOff > 0) tapAction("micOff") { _ -> }
            else if (camOff > 0) tapAction("camOff") { _ -> }
        }

        if (!joinPressed) {
            if (joinNow > 0 || switchHere > 0) {
                joinPressed = true
                tapAction(if (joinNow > 0) "joinNow" else "switchHere") { ok ->
                    applyStatus(if (ok) MeetingStatus.JOINING else MeetingStatus.PRE_JOIN, null)
                }
            } else if (askJoin > 0) {
                joinPressed = true
                tapAction("askJoin") { ok ->
                    applyStatus(if (ok) MeetingStatus.LOBBY else MeetingStatus.PRE_JOIN, null)
                }
            } else {
                applyStatus(MeetingStatus.PRE_JOIN, null)
            }
        }
    }

    // ────────────────────────────────────────────────────────────────
    // Touch injection helpers
    // ────────────────────────────────────────────────────────────────

    /** Ask the page where [action]'s button is, then dispatch a real touch there. */
    private fun tapAction(action: String, onResult: (Boolean) -> Unit) {
        webView.evaluateJavascript(MeetBrowser.boundsJs(action)) { raw ->
            val b = parseJsJson(raw)
            if (b != null && b.optBoolean("ok", false)) {
                val cssVw = b.optDouble("vw", 0.0)
                val xCss = b.optDouble("x", 0.0)
                val yCss = b.optDouble("y", 0.0)
                val scale = if (cssVw > 0) webView.width.toDouble() / cssVw else 1.0
                val x = (xCss * scale).toFloat()
                val y = (yCss * scale).toFloat()
                dispatchTap(x, y)
                onResult(true)
            } else {
                // Fallback: synthetic element.click() (works on non-protected buttons).
                webView.evaluateJavascript(MeetBrowser.clickJs(action)) { r ->
                    onResult(r != null && r.contains("ok"))
                }
            }
        }
    }

    private fun dispatchTap(x: Float, y: Float) {
        val downTime = SystemClock.uptimeMillis()
        val down = MotionEvent.obtain(
            downTime, downTime, MotionEvent.ACTION_DOWN, x, y, /* pressure */ 1f, 1f,
            0, 1f, 1f, 0, InputDevice.SOURCE_TOUCHSCREEN
        )
        webView.dispatchTouchEvent(down)
        handler.postDelayed({
            val up = MotionEvent.obtain(
                downTime, SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, x, y, 1f, 1f,
                0, 1f, 1f, 0, InputDevice.SOURCE_TOUCHSCREEN
            )
            webView.dispatchTouchEvent(up)
            up.recycle()
            down.recycle()
        }, 45)
    }

    // ────────────────────────────────────────────────────────────────
    // Status UI
    // ────────────────────────────────────────────────────────────────

    private fun applyStatus(status: MeetingStatus, message: String?) {
        when (status) {
            MeetingStatus.OPENING -> {
                dot("#FDD663"); statusText.text = "Opening meeting…"
                subText.text = "Bringing up Google Meet"
            }
            MeetingStatus.PRE_JOIN -> {
                dot("#FDD663"); statusText.text = "Preparing…"
                subText.text = "Muting mic & camera, then joining"
            }
            MeetingStatus.JOINING -> {
                dot("#FDD663"); statusText.text = "Joining…"
                subText.text = "Taking your seat in the call"
            }
            MeetingStatus.LOBBY -> {
                dot("#FDD663"); statusText.text = "In the lobby"
                subText.text = "The host will let you in"
            }
            MeetingStatus.IN_CALL -> {
                dot("#81C995"); statusText.text = "In the call"
                subText.text = "Mic & cam stay muted. Leave anytime."
            }
            MeetingStatus.LEAVING -> {
                dot("#F28B82"); statusText.text = "Leaving…"
                subText.text = "Pressing Leave for you"
            }
            MeetingStatus.LEFT -> {
                dot("#8D97B8"); statusText.text = "Call ended"
                subText.text = "The agent has left the meeting."
                leaveButton.visibility = View.GONE
                endedPanel.visibility = View.VISIBLE
                stopPolling()
            }
        }
    }

    private fun dot(hex: String) {
        statusDot.setColorFilter(android.graphics.Color.parseColor(hex))
    }

    private fun startPolling() {
        handler.postDelayed(poll, 900)
    }

    private fun stopPolling() {
        handler.removeCallbacks(poll)
    }

    private fun parseJsJson(raw: String?): JSONObject? {
        var s = raw?.trim().orEmpty()
        if (s.isEmpty() || s == "null") return null
        if (s.startsWith("\"")) {
            try {
                s = JSONArray("[$s]").getString(0)
            } catch (e: Exception) {
                return null
            }
        }
        return try {
            JSONObject(s)
        } catch (e: Exception) {
            null
        }
    }

    companion object {
        const val EXTRA_MEET_URL = "extra_meet_url"
        private const val POLL_MS = 1_100L
    }
}

private enum class MeetingStatus { OPENING, PRE_JOIN, JOINING, LOBBY, IN_CALL, LEAVING, LEFT }
