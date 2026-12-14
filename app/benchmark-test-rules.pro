# Test APK for the benchmark build only. Test libraries reference annotation-only classes that aren't shipped.
-dontwarn **
-dontobfuscate
-keep class com.afterglow.** { *; }
-keep class androidx.test.** { *; }
-keep class org.junit.** { *; }
