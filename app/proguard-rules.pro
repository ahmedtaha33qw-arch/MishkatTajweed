# Preserve annotations required by WebView @JavascriptInterface
-keepattributes *Annotation*

# Keep WebView JavaScript Interfaces
-keepclassmembers class com.mishkat.tajweed.MushafFragment$MushafJsBridge {
    @android.webkit.JavascriptInterface <methods>;
}
-keepclassmembers class com.mishkat.tajweed.ExtractorFragment$ExtractorJsBridge {
    @android.webkit.JavascriptInterface <methods>;
}
-keepclassmembers class com.mishkat.tajweed.AdvancedExtractorActivity$AdvTableJsBridge {
    @android.webkit.JavascriptInterface <methods>;
}
