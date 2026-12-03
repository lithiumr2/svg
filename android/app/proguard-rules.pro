-keepattributes *Annotation*
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.lithiumr2.svgeditor.editor.SvgNativeBridge {
    *;
}
