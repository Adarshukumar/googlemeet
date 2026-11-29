package com.meetagent.bot

/**
 * Shared bot session states for v0.01.
 * Ordered roughly by call lifecycle; [weight] is used for simple "has the call started?" checks.
 */
enum class BotState(val weight: Int) {
    IDLE(0),
    OPENING(1),      // Meet link fired, Meet app is starting
    PRE_JOIN(2),     // Pre-join screen visible, muting mic/cam
    JOINING(3),      // Pressed Join / Ask to join / Switch here
    LOBBY(4),        // Waiting for the host to admit the agent
    IN_CALL(5),      // "Leave call" control visible — agent is in the meeting
    LEAVING(6),      // User asked to leave; pressing Leave in Meet
    LEFT(7),         // Call ended / agent session torn down
    ERROR(8)
}
