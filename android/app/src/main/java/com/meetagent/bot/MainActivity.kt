package com.meetagent.bot

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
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

/**
 * Meet Agent — home screen.
 * v0.01 "Base Form": paste a Google Meet link → agent joins → you control leaving.
 */
class MainActivity : Activity() {

    private lateinit var linkInput: EditText
    private lateinit var joinButton: Button
    private lateinit var pasteButton: ImageButton
    private lateinit var errorText: TextView
    private lateinit var accessibilityStatus: TextView
    private lateinit var accessibilityButton: Button
    private lateinit var historyContainer: LinearLayout
    private lateinit var clearHistory: TextView
    private lateinit var accessibilityHelp: TextView

    private val prefs by lazy { getSharedPreferences("meet_agent_prefs", Context.MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        linkInput = findViewById(R.id.link_input)
        joinButton = findViewById(R.id.join_button)
        pasteButton = findViewById(R.id.paste_button)
        errorText = findViewById(R.id.error_text)
        accessibilityStatus = findViewById(R.id.accessibility_status)
        accessibilityButton = findViewById(R.id.accessibility_button)
        historyContainer = findViewById(R.id.history_container)
        clearHistory = findViewById(R.id.clear_history)
        accessibilityHelp = findViewById(R.id.accessibility_help)

        accessibilityHelp.setOnClickListener { showHelpDialog() }

        // First-run capability disclosure — Play Protect treats sideloaded
        // Accessibility apps as high-risk; we tell the user exactly what the app does.
        if (!MeetAgentPrefs.isDisclosureAcknowledged(this)) {
            showDisclosure()
        }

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
        // Hide the error as soon as the user edits the link.
        linkInput.addTextChangedListenerCompat { errorText.visibility = View.GONE }

        accessibilityButton.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        clearHistory.setOnClickListener {
            prefs.edit().remove(KEY_RECENT).apply()
            renderHistory()
        }

        renderHistory()
    }

    override fun onResume() {
        super.onResume()
        updateAccessibilityStatus()
    }

    /**
     * First-run capability disclosure, modeled on permission-rationale best
     * practice and Google's Accessibility policy expectations for apps that
     * rely on the Accessibility API. Non-cancelable: the user must
     * acknowledge what the app can see, or leave the app.
     */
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

    /** Sideloaded-install help: shows the exact Play Protect / restricted-settings steps. */
    private fun showHelpDialog() {
        android.app.AlertDialog.Builder(this)
            .setTitle(R.string.help_title)
            .setMessage(R.string.help_body)
            .setPositiveButton(R.string.help_close, null)
            .show()
    }

    // ────────────────────────────────────────────────────────────────
    // Join
    // ────────────────────────────────────────────────────────────────

    private fun attemptJoin() {
        if (!MeetAgentPrefs.isDisclosureAcknowledged(this)) {
            showDisclosure()
            return
        }
        val normalized = MeetLinkValidator.normalize(linkInput.text?.toString().orEmpty())
        if (normalized == null) {
            errorText.visibility = View.VISIBLE
            return
        }
        saveToHistory(normalized)
        val intent = Intent(this, InMeetingActivity::class.java).apply {
            putExtra(InMeetingActivity.EXTRA_MEET_URL, normalized)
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
    // Accessibility status
    // ────────────────────────────────────────────────────────────────

    private fun isAccessibilityServiceEnabled(): Boolean {
        val expected = ComponentName(this, com.meetagent.bot.accessibility.MeetBotAccessibilityService::class.java)
            .flattenToString()
        val expectedShort = "$packageName/.accessibility.MeetBotAccessibilityService"
        val expectedLegacy = "$packageName/${com.meetagent.bot.accessibility.MeetBotAccessibilityService::class.java.name}"
        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?: return false
        return enabled.split(':').any { entry ->
            entry.equals(expected, ignoreCase = true) ||
                entry.equals(expectedShort, ignoreCase = true) ||
                entry.equals(expectedLegacy, ignoreCase = true)
        }
    }

    private fun updateAccessibilityStatus() {
        val on = isAccessibilityServiceEnabled()
        if (on) {
            accessibilityStatus.text = getString(R.string.accessibility_enabled)
            accessibilityStatus.setTextColor(Color.parseColor("#81C995"))
            accessibilityButton.text = "On"
            accessibilityButton.isEnabled = false
            accessibilityButton.alpha = 0.55f
        } else {
            accessibilityStatus.text = getString(R.string.accessibility_disabled)
            accessibilityStatus.setTextColor(Color.parseColor("#F28B82"))
            accessibilityButton.text = getString(R.string.accessibility_enable)
            accessibilityButton.isEnabled = true
            accessibilityButton.alpha = 1f
        }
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
