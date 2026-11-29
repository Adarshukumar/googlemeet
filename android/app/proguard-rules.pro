# Meet Agent — R8 / ProGuard rules
# No reflection-based libraries and no third-party dependencies,
# so the default optimize rules are sufficient.

# Remove logging in release builds
-assumenosideeffects class android.util.Log {
    public static *** d(...);
    public static *** v(...);
    public static *** i(...);
}
