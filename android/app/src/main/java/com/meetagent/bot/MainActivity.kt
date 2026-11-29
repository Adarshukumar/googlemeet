package com.meetagent.bot

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions

/**
 * Meet Agent — home.
 * v0.2.1 "Embedded browser + Google account chooser": paste a link → the app itself opens the meeting
 * in its own WebView (your signed-in Google session) → you hold the controls.
 */
class MainActivity : Activity() {

    private lateinit var linkInput: EditText
    private lateinit var joinButton: Button
    private lateinit var pasteButton: ImageButton
    private lateinit var errorText: TextView
    private lateinit var accountStatus: TextView
    private lateinit var accountButton: Button
    private lateinit var historyContainer: LinearLayout
    private lateinit var clearHistory: TextView
    private lateinit var installHelp: TextView

    private val prefs by lazy { getSharedPreferences("meet_agent_prefs", Context.MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        linkInput = findViewById(R.id.link_input)
        joinButton = findViewById(R.id.join_button)
        pasteButton = findViewById(R.id.paste_button)
        errorText = findViewById(R.id.error_text)
        accountStatus = findViewById(R.id.account_status)
        accountButton = findViewById(R.id.account_button)
        historyContainer = findViewById(R.id.history_container)
        clearHistory = findViewById(R.id.clear_history)
        installHelp = findViewById(R.id.install_help)

        installHelp.setOnClickListener { showHelpDialog() }
        pasteButton.setOnClickListener { pasteFromClipboard() }
        joinButton.setOnClickListener { attemptJoin() }

        linkInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_GO) {
                attemptJoin()
                true
            } else {
                false
            }
        }
        linkInput.addTextChangedListenerCompat { errorText.visibility = View.GONE }

        accountButton.setOnClickListener {
            if (MeetAgentPrefs.isSignedIn(this)) confirmSignOut() else googleSignIn()
        }
        findViewById<TextView>(R.id.account_secondary).setOnClickListener { startSignIn() }
        findViewById<TextView>(R.id.meet_in_chrome).setOnClickListener {
            MeetBrowser.openExternal(this, "https://meet.google.com")
        }
        clearHistory.setOnClickListener {
            prefs.edit().remove(KEY_RECENT).apply()
            renderHistory()
        }

        if (!MeetAgentPrefs.isDisclosureAcknowledged(this)) {
            showDisclosure()
        }
        renderHistory()
    }

    override fun onResume() {
        super.onResume()
        refreshAccountCard()
    }

    // ────────────────────────────────────────────────────────────────
    // Disclosure (first run)
    // ────────────────────────────────────────────────────────────────

    private fun showDisclosure() {
        android.app.AlertDialog.Builder(this)
            .setTitle(R.string.disclosure_title)
            .setMessage(R.string.disclosure_body)
            .setPositiveButton(R.string.disclosure_ack) { dialog, _ ->
                MeetAgentPrefs.setDisclosureAcknowledged(this)
                dialog.dismiss()
            }
            .setNegativeButton(R.string.disclosure_exit) { _, _ ->
                finishAffinity()
            }
            .setCancelable(false)
            .show()
    }

    private fun showHelpDialog() {
        android.app.AlertDialog.Builder(this)
            .setTitle(R.string.help_title)
            .setMessage(R.string.help_body)
            .setPositiveButton(R.string.help_close, null)
            .show()
    }

    // ────────────────────────────────────────────────────────────────
    // Google account
    // ────────────────────────────────────────────────────────────────

    /** Primary path: the standard Android "Sign in with Google" account chooser.
     *  Shows every Google account signed in on this phone — one tap to pick one. */
    private fun googleSignIn() {
        val playServicesOk = try {
            com.google.android.gms.common.GoogleApiAvailability.getInstance()
                .isGooglePlayServicesAvailable(this) == com.google.android.gms.common.ConnectionResult.SUCCESS
        } catch (e: Exception) {
            false
        }
        if (!playServicesOk) {
            Toast.makeText(this, "Google Play services unavailable — use the sign-in page", Toast.LENGTH_LONG).show()
            startSignIn()
            return
        }
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            .build()
        startActivityForResult(
            GoogleSignIn.getClient(this, gso).signInIntent,
            RC_GOOGLE_SIGN_IN
        )
    }

    /** Fallback path: sign in on the embedded browser's Google page. */
    private fun startSignIn() {
        startActivity(Intent(this, SignInActivity::class.java))
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != RC_GOOGLE_SIGN_IN) return

        val task = GoogleSignIn.getSignedInAccountFromIntent(data)
        if (resultCode == Activity.RESULT_OK && task.isSuccessful) {
            val email = task.result?.email
            if (!email.isNullOrBlank()) {
                MeetAgentPrefs.setAccountEmail(this, email)
            }
            if (!MeetBrowser.hasGoogleSession()) {
                // Account picked — the actual session is created on Google's own page.
                Toast.makeText(this, "Finishing sign-in for ${email ?: "your account"}…", Toast.LENGTH_SHORT).show()
                startActivity(
                    Intent(this, SignInActivity::class.java)
                        .putExtra(SignInActivity.EXTRA_EMAIL_HINT, email)
                )
            } else {
                MeetAgentPrefs.setSignedIn(this, true)
                Toast.makeText(this, "Signed in" + (email?.let { " as $it" } ?: ""), Toast.LENGTH_SHORT).show()
            }
            refreshAccountCard()
        } else if (resultCode == Activity.RESULT_CANCELED) {
            // Dismissed, or Google refused silently — never stay silent about it.
            val code = (task.exception as? com.google.android.gms.common.api.ApiException)?.statusCode
            if (code != null) {
                Toast.makeText(
                    this,
                    "Google sign-in couldn’t complete (error $code) — opening the sign-in page instead",
                    Toast.LENGTH_LONG
                ).show()
                startSignIn()
            } else {
                Toast.makeText(this, "Sign-in dismissed", Toast.LENGTH_SHORT).show()
            }
        } else {
            val code = (task.exception as? com.google.android.gms.common.api.ApiException)?.statusCode
            Toast.makeText(
                this,
                "Google sign-in failed (error ${code ?: resultCode}) — opening the sign-in page instead",
                Toast.LENGTH_LONG
            ).show()
            startSignIn()
        }
    }

    private fun confirmSignOut() {
        android.app.AlertDialog.Builder(this)
            .setTitle("Sign out of Google?")
            .setMessage("The agent will forget your Google session on this device. You can sign back in anytime.")
            .setNegativeButton("Stay signed in", null)
            .setPositiveButton("Sign out") { _, _ ->
                MeetBrowser.signOut()
                MeetAgentPrefs.signOutLocally(this)
                try {
                    GoogleSignIn.getClient(this, GoogleSignInOptions.DEFAULT_SIGN_IN).signOut()
                } catch (e: Exception) { /* browser session already cleared */ }
                refreshAccountCard()
                Toast.makeText(this, "Signed out", Toast.LENGTH_SHORT).show()
            }
            .show()
    }

    private fun refreshAccountCard() {
        val hasSession = MeetBrowser.hasGoogleSession()
        if (hasSession) {
            MeetAgentPrefs.setSignedIn(this, true)
            val email = MeetAgentPrefs.accountEmail(this)
            accountStatus.text = if (!email.isNullOrBlank()) "✓ Signed in as $email" else "✓ Google session active"
            accountStatus.setTextColor(Color.parseColor("#81C995"))
            accountButton.text = "Sign out"
        } else {
            val wasSigned = MeetAgentPrefs.isSignedIn(this)
            accountStatus.text = if (wasSigned) "Session not found — please sign in again"
                else getString(R.string.account_signed_out)
            accountStatus.setTextColor(Color.parseColor("#F28B82"))
            accountButton.text = "Sign in with Google"
        }
    }

    // ────────────────────────────────────────────────────────────────
    // Join
    // ────────────────────────────────────────────────────────────────

    private fun attemptJoin() {
        if (!MeetAgentPrefs.isDisclosureAcknowledged(this)) {
            showDisclosure()
            return
        }
        if (!MeetBrowser.hasGoogleSession()) {
            Toast.makeText(this, "First sign in with Google (top card) — Meet only works once Google trusts you", Toast.LENGTH_LONG).show()
            googleSignIn()
            return
        }
        val normalized = MeetLinkValidator.normalize(linkInput.text?.toString().orEmpty())
        if (normalized == null) {
            errorText.visibility = View.VISIBLE
            return
        }
        saveToHistory(normalized)
        val intent = Intent(this, MeetingActivity::class.java).apply {
            putExtra(MeetingActivity.EXTRA_MEET_URL, normalized)
        }
        startActivity(intent)
    }

    private fun pasteFromClipboard() {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        val text = clipboard.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString()?.trim()
        if (text.isNullOrEmpty()) {
            Toast.makeText(this, R.string.clipboard_empty, Toast.LENGTH_SHORT).show()
            return
        }
        linkInput.setText(text)
        linkInput.setSelection(text.length)
        errorText.visibility = View.GONE
    }

    // ────────────────────────────────────────────────────────────────
    // Recent links
    // ────────────────────────────────────────────────────────────────

    private fun recentLinks(): List<String> =
        prefs.getString(KEY_RECENT, "")?.split('\n')?.filter { it.isNotBlank() } ?: emptyList()

    private fun saveToHistory(link: String) {
        val updated = LinkedHashSet<String>().apply {
            add(link)
            addAll(recentLinks())
        }.take(5)
        prefs.edit().putString(KEY_RECENT, updated.joinToString("\n")).apply()
        renderHistory()
    }

    private fun renderHistory() {
        historyContainer.removeAllViews()
        val links = recentLinks()
        clearHistory.visibility = if (links.isEmpty()) View.GONE else View.VISIBLE
        for (link in links) {
            historyContainer.addView(historyRow(link))
        }
    }

    private fun historyRow(link: String): View {
        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.chip_bg)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
            isClickable = true
            isFocusable = true
            setOnClickListener {
                linkInput.setText(link)
                linkInput.setSelection(link.length)
                errorText.visibility = View.GONE
            }
        }

        val icon = ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(16), dp(16))
            setImageResource(R.drawable.ic_history)
            contentDescription = ""
        }
        val label = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(10)
            }
            text = link
            setTextColor(Color.parseColor("#C4CBE0"))
            textSize = 12.5f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.MIDDLE
        }
        val fill = TextView(this).apply {
            text = "Use"
            setTextColor(Color.parseColor("#8AB4F8"))
            textSize = 12f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }

        row.addView(icon)
        row.addView(label)
        row.addView(fill)
        return row
    }

    companion object {
        private const val KEY_RECENT = "recent_links"
        private const val RC_GOOGLE_SIGN_IN = 7101
    }
}

/** Tiny helper so we don't need androidx.core for one callback. */
private fun EditText.addTextChangedListenerCompat(onChanged: () -> Unit) {
    addTextChangedListener(object : android.text.TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = onChanged()
        override fun afterTextChanged(s: android.text.Editable?) = Unit
    })
}
