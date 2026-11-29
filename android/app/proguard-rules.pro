# Meet Agent — R8 / ProGuard rules
# No reflection-heavy libraries (the two Google client AARs ship their own
# consumer rules), so the default optimize rules are sufficient.

# Remove logging in release builds
-assumenosideeffects class android.util.Log {
    public static *** d(...);
    public static *** v(...);
    public static *** i(...);
}
