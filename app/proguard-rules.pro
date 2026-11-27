# ProGuard / R8 Rules for A/F YouTube (Enterprise 10/10 Platinum Tier)

# Retain source file and line numbers for de-obfuscation and crash analysis
-keepattributes SourceFile,LineNumberTable
-keepattributes *Annotation*
-keepattributes InnerClasses,EnclosingMethod,Signature

# Keep all WebView JavaScript interfaces and annotated methods
-keepattributes JavascriptInterface
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Preserve WebView classes, callbacks and internal bridges
-keep class com.af.youtube.webview.** { *; }
-keepclassmembers class com.af.youtube.webview.** { *; }

# Keep AdBlock Engine models, parser data classes, and enums
-keep class com.af.youtube.adblock.model.** { *; }
-keep enum com.af.youtube.adblock.model.** { *; }
-keep class com.af.youtube.data.** { *; }
-keep enum com.af.youtube.data.** { *; }

# Jetpack Compose and Material 3 rules
-dontwarn androidx.compose.**
-keep class androidx.compose.** { *; }

# Kotlin Coroutines & Flows
-dontwarn kotlinx.coroutines.**
-keep class kotlinx.coroutines.** { *; }

# OkHttp rules
-dontwarn okhttp3.**
-dontwarn okio.**
-keep class okhttp3.** { *; }

# AndroidX WebKit & DataStore
-dontwarn androidx.webkit.**
-dontwarn androidx.datastore.**
-keep class androidx.webkit.** { *; }
-keep class androidx.datastore.** { *; }
