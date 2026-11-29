package com.meetagent.bot

import android.content.Context

/** Shared tiny persistence — just the first-run disclosure acknowledgement. */
object MeetAgentPrefs {
    private const val PREFS = "meet_agent_prefs"
    private const val KEY_DISCLOSURE = "disclosure_acknowledged_v1"

    fun isDisclosureAcknowledged(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_DISCLOSURE, false)

    fun setDisclosureAcknowledged(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_DISCLOSURE, true)
            .apply()
    }
}
