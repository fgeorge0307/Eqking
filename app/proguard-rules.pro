# Add project specific ProGuard rules here.

# ─── Keep line numbers for crash stack traces ───────────────────────────────
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# ─── Kotlin ─────────────────────────────────────────────────────────────────
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod
-keep class kotlin.Metadata { *; }
-dontwarn kotlin.**

# ─── Room (Database entities, DAOs, and the Database class itself) ───────────
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-keepclassmembers class * extends androidx.room.RoomDatabase {
    abstract *;
}

# ─── Android AudioFx (DynamicsProcessing, Equalizer, etc.) ──────────────────
# These are system classes but keeping the reference here for clarity.
-keep class android.media.audiofx.** { *; }

# ─── Eqking Data classes (Room entities + data classes used in StateFlow) ────
-keep class com.geofelixprimesolution.eqking.data.** { *; }
-keep class com.geofelixprimesolution.eqking.audio.ConnectedHeadphone { *; }
-keep class com.geofelixprimesolution.eqking.audio.AudioEngine$EffectChain { *; }

# ─── Jetpack Compose ────────────────────────────────────────────────────────
# R8 handles Compose automatically via the Compose compiler plugin;
# no extra rules needed for standard Compose code.

# ─── AndroidX Palette ───────────────────────────────────────────────────────
-keep class androidx.palette.** { *; }