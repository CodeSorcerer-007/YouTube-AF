# R8 / ProGuard rules for A/F YouTube
# https://developer.android.com/build/shrink-code

# ==============================================================================
# Core Attributes Preservation
# ==============================================================================
# Keep source file names and line numbers for meaningful stack traces
-keepattributes SourceFile,LineNumberTable

# Preserve all annotations (required for runtime reflection, Compose, etc.)
-keepattributes *Annotation*

# Keep inner classes, enclosing methods, and generic signatures for reflection
-keepattributes InnerClasses,EnclosingMethod,Signature

# Preserve JavaScript interface annotations for WebView communication
-keepattributes JavascriptInterface

# ==============================================================================
# WebView JavaScript Interfaces
# ==============================================================================
# Keep all methods annotated with @JavascriptInterface to allow JS → Kotlin calls
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# ==============================================================================
# Custom WebView Clients (Explicit Keep Rules)
# ==============================================================================
# Keep only our specific WebViewClient subclasses to allow R8 to optimize others.
# A broad wildcard `class * extends WebViewClient { *; }` prevents R8 from
# shrinking bridge methods on our custom clients, so we name them explicitly.
-keepclassmembers class com.af.youtube.webview.YouTubeWebViewClient {
    public *;
    protected *;
}
-keepclassmembers class com.af.youtube.webview.YouTubeWebChromeClient {
    public *;
    protected *;
}

# ==============================================================================
# Log Stripping (Release-Only Optimization)
# ==============================================================================
# Strip verbose, debug, and info logs from release builds to reduce APK size
# and improve performance. Warnings and errors are preserved for diagnostics.
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# ==============================================================================
# Third-Party Library Preservation
# ==============================================================================

# yt-dlp-android / FFmpeg wrapper
# Keep all classes to preserve reflection-based native bindings and Python interop
-keep class com.yausername.youtubedl_android.** { *; }
-keep class com.yausername.youtubedl_common.** { *; }
-keep class com.yausername.ffmpeg.** { *; }

# Jackson JSON library
# Keep all classes to preserve JSON serialization/deserialization
-keep class com.fasterxml.jackson.** { *; }

# Apache Commons Compress / Commons IO
# Keep all classes to preserve reflection-based ZIP utilities
-keep class org.apache.commons.compress.** { *; }
-keep class org.apache.commons.io.** { *; }

# ==============================================================================
# Third-Party Library Warnings Suppression
# ==============================================================================
# Suppress warnings for optional dependencies not used in this app
-dontwarn java.beans.ConstructorProperties
-dontwarn java.beans.Transient
-dontwarn org.w3c.dom.bootstrap.DOMImplementationRegistry
-dontwarn org.apache.commons.compress.**
-dontwarn org.apache.commons.io.**

# ==============================================================================
# Native Methods Preservation
# ==============================================================================
# Keep all native methods as they're linked at runtime by JNI
-keepclasseswithmembernames class * {
    native <methods>;
}

# ==============================================================================
# Notes
# ==============================================================================
# - These rules are intentionally narrow to allow R8 maximum optimization.
# - Avoid broad wildcards like `-keep class * { *; }` which disable shrinking.
# - Test release builds thoroughly after modifying these rules.
# - For more information: https://r8.googlesource.com/r8/+/refs/heads/main/compatibility-faq.md
