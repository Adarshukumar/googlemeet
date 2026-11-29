package com.meetagent.bot

import android.app.Activity
import android.os.Bundle
import android.view.View
import android.webkit.WebView
import android.widget.ProgressBar
import android.widget.Toast
import org.json.JSONArray

/**
 * One-time Google sign-in, right inside Meet Agent's embedded browser.
 * The session lives in the app's private cookie storage — sign in once,
 * Meet Agent stays signed in until the cookies expire or you sign out.
 */
class SignInActivity : Activity(), MeetBrowser.BrowserHost {

    private lateinit var webView: WebView
    private lateinit var progress: ProgressBar
    private var done = false
    private var blockedDialogShown = false
    private var emailHint: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_sign_in)

        emailHint = intent.getStringExtra(EXTRA_EMAIL_HINT)?.takeIf { it.contains("@") }
        if (emailHint != null) {
            findViewById<android.widget.TextView>(R.id.signin_note).text =
                "Finishing sign-in for $emailHint — one biometric tap (passkey) or your password."
        }

        progress = findViewById(R.id.progress)
        webView = MeetBrowser.createWebView(
            this,
            enableWideViewport = false,
            onProgress = { value ->
                progress.progress = value
                progress.visibility = if (value >= 100) View.GONE else View.VISIBLE
            },
        )
        findViewById<android.widget.FrameLayout>(R.id.web_container).addView(
            webView,
            android.widget.FrameLayout.LayoutParams(-1, -1)
        )
        findViewById<View>(R.id.cancel_button).setOnClickListener { finish() }
        findViewById<View>(R.id.open_chrome).setOnClickListener {
            MeetBrowser.openExternal(this, "https://meet.google.com")
        }

        val target = emailHint?.let { MeetBrowser.signInUrl(it) } ?: MeetBrowser.SIGN_IN_URL
        webView.loadUrl(target)
    }

    override fun onPageFinished(url: String?) {
        progress.visibility = View.GONE
        MeetBrowser.flushCookies()
        checkSignedIn(url)
        detectBlockedPage()
    }

    /** Google serves "this browser may not be secure" pages to WebViews it dislikes.
     *  If we land on one, say so — loudly — and offer the guaranteed path. */
    private fun detectBlockedPage() {
        if (done || blockedDialogShown) return
        webView.evaluateJavascript(MeetBrowser.BLOCK_CHECK_JS) { raw ->
            val text = decodeJsString(raw).lowercase()
            if (text.isBlank() || done || blockedDialogShown) return@evaluateJavascript
            val blocked = listOf(
                "this browser or app may not be secure",
                "this browser isn’t supported",
                "this browser isn't supported",
                "browser isn’t supported",
                "browser isn't supported",
                "isn’t supported",
                "not supported in this",
                "couldn’t verify",
                "disallowed_useragent",
                "unsupported browser",
                "webview"
            ).any { text.contains(it) }
            if (blocked) {
                blockedDialogShown = true
                showBlockedDialog()
            }
        }
    }

    private fun decodeJsString(raw: String?): String {
        val s = raw?.trim().orEmpty()
        if (s.isEmpty() || s == "null") return ""
        return try {
            if (s.startsWith("\"")) JSONArray("[$s]").getString(0) else s
        } catch (e: Exception) {
            s
        }
    }

    private fun showBlockedDialog() {
        android.app.AlertDialog.Builder(this)
            .setTitle("Google blocked the built-in sign-in")
            .setMessage(
                "Google refuses to complete sign-in inside this app’s built-in browser on this device. " +
                    "That’s a Google-side rule, not something Meet Agent can change.\n\n" +
                    "• Continue in Chrome — always works, but the meeting opens outside Meet Agent.\n" +
                    "• Or press Cancel and retry here — typing your email and password manually sometimes gets through."
            )
            .setPositiveButton("Continue in Chrome") { _, _ ->
                MeetBrowser.openExternal(this, "https://meet.google.com")
            }
            .setNegativeButton("Try again here", null)
            .setCancelable(false)
            .show()
    }

    override fun onDestroy() {
        MeetBrowser.flushCookies()
        webView.destroy()
        super.onDestroy()
    }

    private fun checkSignedIn(url: String?) {
        if (done) return
        val host = url?.let { android.net.Uri.parse(it) }?.host?.lowercase().orEmpty()
        // Landing on myaccount.google.com after ServiceLogin means we're in.
        // Also accept any Google page that carries a live SID session cookie.
        if (host.startsWith("myaccount.google.com") || MeetBrowser.hasGoogleSession()) {
            done = true
            scrapeEmailAndFinish()
        }
    }

    private fun scrapeEmailAndFinish() {
        webView.evaluateJavascript(MeetBrowser.EMAIL_SCRAPE_JS) { raw ->
            val email = raw?.trim('"')?.takeIf { it.contains("@") } ?: emailHint
            if (!email.isNullOrBlank()) {
                MeetAgentPrefs.setAccountEmail(this, email)
            }
            MeetAgentPrefs.setSignedIn(this, true)
            MeetBrowser.flushCookies()
            Toast.makeText(this, "Signed in — welcome to Meet Agent", Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    companion object {
        /** Pre-select this account on Google's sign-in page (from the account chooser). */
        const val EXTRA_EMAIL_HINT = "extra_email_hint"
    }
}
