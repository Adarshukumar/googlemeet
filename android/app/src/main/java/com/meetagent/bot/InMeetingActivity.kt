package com.meetagent.bot

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import com.meetagent.bot.accessibility.MeetBotAccessibilityService

/**
 * Live session screen for v0.01.
 * Shows the agent's status, and — crucially — keeps the disconnect controls
 * in the user's hands: [Leave meeting] is always one tap + one confirm away.
 */
class InMeetingActivity : Activity(), MeetBotAccessibilityService.BotStateListener {

    private lateinit var meetUrl: String
    private lateinit var stateDot: ImageView
    private lateinit var stateText: TextView
    private lateinit var stateSub: TextView
    private lateinit var stateIcon: ImageView
    private lateinit var linkText: TextView
    private lateinit var copyLink: TextView
    private lateinit var returnToMeetButton: Button
    private lateinit var leaveButton: Button
    private lateinit var doneButton: Button

    private var leftTheCall = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_in_meeting)

        if (!MeetAgentPrefs.isDisclosureAcknowledged(this)) {
            Toast.makeText(this, "Please acknowledge the disclosure on the home screen first.", Toast.LENGTH_LONG).show()
            finish()
            return
        }

        meetUrl = intent.getStringExtra(EXTRA_MEET_URL).orEmpty()
        if (meetUrl.isBlank()) {
            finish()
            return
        }

        stateDot = findViewById(R.id.state_dot)
        stateText = findViewById(R.id.state_text)
        stateSub = findViewById(R.id.state_sub)
        stateIcon = findViewById(R.id.state_icon)
        linkText = findViewById(R.id.link_text)
        copyLink = findViewById(R.id.copy_link)
        returnToMeetButton = findViewById(R.id.return_to_meet_button)
        leaveButton = findViewById(R.id.leave_button)
        doneButton = findViewById(R.id.done_button)

        linkText.text = meetUrl.removePrefix("https://")

        copyLink.setOnClickListener {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("Google Meet link", meetUrl))
            Toast.makeText(this, "Link copied", Toast.LENGTH_SHORT).show()
        }

        returnToMeetButton.setOnClickListener { launchMeet() }
        leaveButton.setOnClickListener { confirmLeave() }
        doneButton.setOnClickListener { finish() }

        MeetBotAccessibilityService.armSession()
        applyState(MeetBotAccessibilityService.currentState, null)

        // Fire the Meet link — the Meet app opens pre-muted; the service takes it from there.
        launchMeet()

        if (!MeetBotAccessibilityService.isConnected()) {
            Toast.makeText(
                this,
                "Enable Accessibility access so the agent can press Join for you.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    override fun onStart() {
        super.onStart()
        MeetBotAccessibilityService.setListener(this)
    }

    override fun onStop() {
        super.onStop()
        MeetBotAccessibilityService.setListener(null)
    }

    override fun onBotState(state: BotState, message: String) {
        runOnUiThread { applyState(state, message) }
    }

    // ────────────────────────────────────────────────────────────────

    private fun launchMeet() {
        val uri = Uri.parse(meetUrl)
        val meetIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            setPackage("com.google.android.apps.tachyon")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            startActivity(meetIntent)
        } catch (_: android.content.ActivityNotFoundException) {
            // Meet app missing — offer the Play Store listing instead of falling
            // back to the browser (the agent only watches the Meet app).
            showMeetMissingDialog()
        }
    }

    private fun showMeetMissingDialog() {
        AlertDialog.Builder(this)
            .setTitle("Google Meet")
            .setMessage(R.string.meet_not_installed)
            .setPositiveButton(R.string.get_meet) { _, _ ->
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.google.android.apps.tachyon")))
                } catch (_: android.content.ActivityNotFoundException) {
                    stateSub.text = "No app store on this device. Install Google Meet, then try again."
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun confirmLeave() {
        if (leftTheCall) return
        AlertDialog.Builder(this)
            .setTitle(R.string.leave_confirm_title)
            .setMessage(R.string.leave_confirm_message)
            .setNegativeButton(R.string.leave_confirm_no, null)
            .setPositiveButton(R.string.leave_confirm_yes) { _, _ ->
                leaveButton.isEnabled = false
                MeetBotAccessibilityService.requestLeave()
                applyState(BotState.LEAVING, null)
            }
            .show()
    }

    private fun applyState(state: BotState, message: String?) {
        val (dotColor, defaultText, defaultSub) = when (state) {
            BotState.IDLE -> Triple("#8AB4F8", getString(R.string.state_idle), "Starting…")
            BotState.OPENING -> Triple("#FDD663", getString(R.string.state_opening), "Bringing up Google Meet…")
            BotState.PRE_JOIN -> Triple("#FDD663", getString(R.string.state_pre_join), "Allow mic/cam if asked — the agent mutes them first.")
            BotState.JOINING -> Triple("#FDD663", getString(R.string.state_joining), "Pressing Join for you…")
            BotState.LOBBY -> Triple("#FDD663", getString(R.string.state_lobby), "The host will admit the agent from the waiting room.")
            BotState.IN_CALL -> Triple("#81C995", getString(R.string.state_in_call), getString(R.string.state_in_call_sub))
            BotState.LEAVING -> Triple("#F28B82", getString(R.string.state_leaving), "Pressing Leave in Meet…")
            BotState.LEFT -> Triple("#8D97B8", getString(R.string.state_left), "The agent has left the meeting. You did it — nice.")
            BotState.ERROR -> Triple("#F28B82", getString(R.string.state_error), message ?: "Try again from the home screen.")
        }

        stateDot.setColorFilter(Color.parseColor(dotColor))
        stateText.text = defaultText
        stateSub.text = message ?: defaultSub

        when (state) {
            BotState.LEFT, BotState.ERROR -> {
                leftTheCall = state == BotState.LEFT
                leaveButton.visibility = View.GONE
                returnToMeetButton.visibility = View.GONE
                doneButton.visibility = View.VISIBLE
                stateIcon.setImageResource(R.drawable.ic_check)
            }
            BotState.LEAVING -> {
                leaveButton.isEnabled = false
                stateIcon.setImageResource(R.drawable.ic_call_end)
            }
            else -> {
                stateIcon.setImageResource(R.drawable.ic_video)
            }
        }
    }

    companion object {
        const val EXTRA_MEET_URL = "extra_meet_url"
    }
}
