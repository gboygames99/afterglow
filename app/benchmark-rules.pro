# Only for the "benchmark" build used by device tests: keep names so the test APK can call into the app.
-dontobfuscate
-keep class com.afterglow.** { *; }
