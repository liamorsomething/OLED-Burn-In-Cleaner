# MainActivity is kept by the manifest; keep the custom view constructor used by XML inflation.
-keep class com.liamorsomething.oledcleaner.MainActivity { *; }
-keepclassmembers class com.liamorsomething.oledcleaner.PatternView {
    public <init>(android.content.Context, android.util.AttributeSet);
}
