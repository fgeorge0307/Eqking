# Add project specific ProGuard / R8 rules here.
#
# Note:
# - Gson >= 2.11.0, Retrofit >= 2.10.0, Room, Kotlin Coroutines, Compose,
#   Kotlinx Serialization, and AndroidX libraries all ship their own surgical
#   consumer R8 keep rules.
# - Android platform framework APIs (e.g. android.media.audiofx.*) live on the
#   bootclasspath and are never shrunk by R8.

# ─── Keep line numbers for crash stack traces ───────────────────────────────
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# ─── Jetpack Glance ActionCallback zero-arg constructors ────────────────────
# RunCallbackAction instantiates ActionCallback implementations via
# Class.getDeclaredConstructor().newInstance() at runtime.
-keep class * implements androidx.glance.appwidget.action.ActionCallback {
    public <init>();
}
