# R8 / ProGuard rules for A/F YouTube

-keepattributes SourceFile,LineNumberTable
-keepattributes *Annotation*
-keepattributes InnerClasses,EnclosingMethod,Signature
-keepattributes JavascriptInterface

-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Keep only the specific WebViewClient subclasses used in this app (narrow rule).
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

# Strip verbose debug/info logs from release builds
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# Preserve youtubedl-android / FFmpeg wrapper, Commons Compress (ZipUtils reflection), and Jackson models under R8
-keep class com.yausername.youtubedl_android.** { *; }
-keep class com.yausername.youtubedl_common.** { *; }
-keep class com.yausername.ffmpeg.** { *; }
-keep class com.fasterxml.jackson.** { *; }
-keep class org.apache.commons.compress.** { *; }
-keep class org.apache.commons.io.** { *; }
-dontwarn java.beans.ConstructorProperties
-dontwarn java.beans.Transient
-dontwarn org.w3c.dom.bootstrap.DOMImplementationRegistry
-dontwarn org.apache.commons.compress.**
-dontwarn org.apache.commons.io.**
-keepclasseswithmembernames class * {
    native <methods>;
}
