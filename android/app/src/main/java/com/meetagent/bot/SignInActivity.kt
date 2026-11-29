package com.meetagent.bot

import android.app.Activity
import android.os.Bundle
import android.view.View
import android.webkit.WebView
import android.widget.ProgressBar
import android.widget.Toast

/**
 * One-time Google sign-in, right inside Meet Agent's embedded browser.
 * The session lives in the app's private cookie storage — sign in once,
 * Meet Agent stays signed in until the cookies expire or you sign out.
 */
class SignInActivity : Activity(), MeetBrowser.BrowserHost {

    private lateinit var webView: WebView
    private lateinit var progress: ProgressBar
    private var done = false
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

        val target = emailHint?.let { MeetBrowser.signInUrl(it) } ?: MeetBrowser.SIGN_IN_URL
        webView.loadUrl(target)
    }

    override fun onPageFinished(url: String?) {
        progress.visibility = View.GONE
        MeetBrowser.flushCookies()
        checkSignedIn(url)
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
