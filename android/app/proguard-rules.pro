# ── JNA (required for UniFFI Kotlin bindings) ────────────────────────────────
# JNA includes optional AWT integration (for desktop). These classes don't
# exist on Android — suppress the R8 "missing class" error.
-dontwarn java.awt.**
-dontwarn sun.awt.**
-dontwarn com.sun.jna.Native$AWT


# UniFFI 0.28 generates JNA-based Kotlin bindings. Without these rules, R8
# strips the JNA reflection entry points and the app crashes with
# java.lang.UnsatisfiedLinkError or ClassNotFoundException at runtime.
-keep class com.sun.jna.** { *; }
-keep interface com.sun.jna.** { *; }
-keepclassmembers class * extends com.sun.jna.Structure {
    <fields>;
}
-keepclassmembers class * extends com.sun.jna.Callback {
    <methods>;
}

# ── UniFFI generated classes and JNI entry points ────────────────────────────
-keep class uniffi.nexus_core.** { *; }
-keep class com.nexusfiles.uniffi.** { *; }

# Prevent R8 from renaming fields accessed reflectively by JNA
-keepclassmembernames class * {
    @com.sun.jna.* *;
}

# Keep Hilt generated classes
-keep class dagger.hilt.** { *; }
-keep class * extends dagger.hilt.android.internal.managers.ApplicationComponentManager { *; }

# Keep Kotlin coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}

# Preserve line numbers for crash reporting
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
