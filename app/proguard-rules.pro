# LumaNight TV ProGuard / R8 Rules

# Preserve Kotlin Reflection / Coroutines annotations
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Compose UI & TV Foundation
-keep class androidx.compose.** { *; }
-keep class androidx.tv.** { *; }

# DataStore Preferences Serialization
-keep class androidx.datastore.preferences.** { *; }
-keepclassmembers class * extends androidx.datastore.preferences.core.Preferences { *; }

# Android AudioFX (Equalizer, BassBoost, DynamicsProcessing)
-keep class android.media.audiofx.** { *; }

# Services & Activities (explicitly referenced via Manifest / reflection)
-keep public class com.lumanight.tv.dream.LumaNightDreamService { public *; }
-keep public class com.lumanight.tv.service.ScreenFilterService { public *; }
-keep public class com.lumanight.tv.MainActivity { public *; }
-keep public class com.lumanight.tv.QuickActionActivity { public *; }

# Keep data models
-keep class com.lumanight.tv.model.** { *; }
