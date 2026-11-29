# Meet Agent — R8 / ProGuard rules
# v0.01 has no reflection-based libraries and no third-party dependencies,
# so the aggressive default optimize rules are sufficient.
# Keep AccessibilityService entry points intact (framework-instantiated).
-keep class com.meetagent.bot.accessibility.MeetBotAccessibilityService { *; }
-keep class com.meetagent.bot.BotState { *; }

# Remove logging in release builds
-assumenosideeffects class android.util.Log {
    public static *** d(...);
    public static *** v(...);
    public static *** i(...);
}
