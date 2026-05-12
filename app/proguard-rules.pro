# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.

-keepattributes *Annotation*
-keepattributes SourceFile,LineNumberTable

-keep class com.arthenica.ffmpegkit.** { *; }
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.exoplayer2.** { *; }
