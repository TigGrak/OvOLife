# Keep methods exposed to JavaScript through @JavascriptInterface (Markdown preview).
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.ovolife.app.ui.component.markdown.MarkdownScrollInterface { *; }

# kotlinx.serialization generated serializers and their companion fields.
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class **$$serializer {
    *;
}
-keepclasseswithmembers class ** {
    kotlinx.serialization.KSerializer serializer(...);
}

# WebView callbacks and manifest components are kept by AGP; avoid stripping model fields
# used by kotlinx.serialization reflection in release builds.
-keep class com.sztu.life.timetable.model.** { *; }
