package com.meetagent.bot

import android.content.Context

/** Small shared persistence — disclosure flag + Google account display info. */
object MeetAgentPrefs {
    private const val PREFS = "meet_agent_prefs"
    private const val KEY_DISCLOSURE = "disclosure_acknowledged_v1"
    private const val KEY_SIGNED_IN = "google_signed_in_v1"
    private const val KEY_EMAIL = "google_account_email_v1"

    fun isDisclosureAcknowledged(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_DISCLOSURE, false)

    fun setDisclosureAcknowledged(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_DISCLOSURE, true).apply()
    }

    fun isSignedIn(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_SIGNED_IN, false)

    fun setSignedIn(context: Context, value: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_SIGNED_IN, value).apply()
    }

    fun accountEmail(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_EMAIL, null)

    fun setAccountEmail(context: Context, email: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_EMAIL, email).apply()
    }

    /** Local-only sign-out: drops the flag and the stored display email. */
    fun signOutLocally(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove(KEY_SIGNED_IN).remove(KEY_EMAIL).apply()
    }
}
