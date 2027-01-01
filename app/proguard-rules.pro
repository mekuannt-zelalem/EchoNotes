# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Uncomment this to preserve the line number information for
# debugging stack traces.
#-keepattributes SourceFile,LineNumberTable

# Keep Moshi / Retrofit Gemini models
-keep class com.example.data.ai.** { *; }
-keepclassmembers class com.example.data.ai.** { *; }

# Moshi is used reflectively for JSON stored in Room columns (cloud sync).
-keep class com.example.data.local.db.ActionItemJson { *; }
-keepclassmembers class com.example.data.local.db.ActionItemJson { *; }

-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod

# JNI entry points are resolved by exact class and method names from native-lib.cpp.
-keep class com.example.data.speech.WhisperTranscriptionEngine { *; }
-keepclasseswithmembernames class * {
    native <methods>;
}
