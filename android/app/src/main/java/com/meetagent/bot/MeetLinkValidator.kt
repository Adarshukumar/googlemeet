package com.meetagent.bot

/**
 * Validates and normalizes Google Meet links.
 * Accepts:
 *   https://meet.google.com/abc-defg-hij
 *   meet.google.com/abc-defg-hij?authuser=0   (query params preserved)
 *   https://meet.google.com/new               (start an instant meeting)
 */
object MeetLinkValidator {

    private val MEET_REGEX = Regex(
        pattern = """^(https://)?meet\.google\.com/(new|[a-z]{3}-[a-z]{4}-[a-z]{3})([/?#]\S*)?$""",
        option = RegexOption.IGNORE_CASE
    )

    /** Returns the normalized https URL if valid, otherwise null. */
    fun normalize(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val withScheme = if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
            trimmed
        } else {
            "https://$trimmed"
        }
        // Only https is allowed — never downgrade a call someone else hosts.
        if (!withScheme.startsWith("https://", true)) return null
        return if (MEET_REGEX.matches(withScheme)) withScheme else null
    }

    fun isValid(raw: String): Boolean = normalize(raw) != null
}
