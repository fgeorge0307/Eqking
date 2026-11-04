# Add project specific ProGuard / R8 rules here.

# ─── Keep line numbers for crash stack traces ───────────────────────────────
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# ─── Android AudioFx (DynamicsProcessing, Equalizer, etc.) ──────────────────
-keep class android.media.audiofx.** { *; }

# ─── Gson DTOs: Keep only no-arg constructors for reflection instantiation ──
# Note: @SerializedName fields, Room entities/DAOs, Retrofit interfaces,
# Coroutines, Compose, and AndroidX Palette are automatically handled by
# their bundled library consumer keep rules.
-keepclassmembers class com.geofelixprimesolution.eqking.network.** {
    <init>(...);
}
