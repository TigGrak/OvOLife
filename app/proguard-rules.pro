# Keep methods exposed to JavaScript through @JavascriptInterface (Markdown preview).
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.ovolife.app.ui.component.markdown.MarkdownScrollInterface { *; }

# kotlinx.serialization ships R8 rules for reflective serializer lookup. OvOLife's
# persisted timetable and remote calendar use generated serializers explicitly, so
# do not pin all model members or serializers from every dependency.

# Release builds do not include the Compose profiler. Discard compiler-generated
# trace hooks across app and dependencies; composition, animations, frame stats and
# startup/baseline profiles still run normally. Debug retains tracing.
-assumenosideeffects public class androidx.compose.runtime.ComposerKt {
    public static boolean isTraceInProgress() return false;
    public static void traceEventStart(...);
    public static void traceEventEnd();
}
