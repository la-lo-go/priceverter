# R8 rules for release. Library consumer rules cover ML Kit, CameraX, DataStore and kotlinx.serialization.
# Keep the stack trace readable in the mapping file.
-keepattributes SourceFile,LineNumberTable

# ML Kit internal logging reads fields that R8 treats as constant. Keep the internal packages.
-keep class com.google.android.gms.internal.mlkit_** { *; }
-keep class com.google.mlkit.** { *; }
