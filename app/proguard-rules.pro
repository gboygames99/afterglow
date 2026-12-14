# SQLCipher uses JNI callbacks into these classes
-keep class net.zetetic.database.** { *; }
-keep class net.zetetic.database.sqlcipher.** { *; }

# jsoup optional references
-dontwarn org.jspecify.annotations.**
-dontwarn com.google.re2j.**

# No export content is ever logged; strip verbose/debug/info logs from release builds anyway.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
