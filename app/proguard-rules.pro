# Amply release R8 rules (Compose, Media3, OkHttp, and Coil ship their own consumer rules).
# Room is not used in this project.

# Preserve Android entry points referenced by the manifest and Media3 SessionToken.
-keep class dev.amply.player.MainActivity { *; }
-keep class dev.amply.player.player.AmplyPlaybackService { *; }

# Keep source file and line numbers for readable crash reports without retaining unused code.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Silence optional JVM/TLS provider warnings referenced by OkHttp.
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
