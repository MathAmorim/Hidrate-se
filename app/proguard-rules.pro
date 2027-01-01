# Hidrate-se ProGuard / R8 Rules

# Keep Gson backup & Room model classes so encrypted .hds backups remain compatible
-keep class com.mathamorim.hidratese.data.model.** { *; }

# Keep Gson generic type signatures
-keepattributes Signature
-keepattributes *Annotation*
-keep class com.google.gson.** { *; }

# Keep MPAndroidChart classes used via reflection
-keep class com.github.mikephil.charting.** { *; }
-dontwarn io.realm.**

# Keep Cloud Sync Gson payloads
-keep class com.mathamorim.hidratese.cloud.** { *; }
