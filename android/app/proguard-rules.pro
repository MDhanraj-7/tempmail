-keepattributes *Annotation*,JavascriptInterface
-keep class com.mdhanraj.tempmail.OtaEngine { *; }
-keep class com.mdhanraj.tempmail.OtaEngine$Bridge { *; }
-keepclassmembers class com.mdhanraj.tempmail.OtaEngine$Bridge {
    @android.webkit.JavascriptInterface <methods>;
    public *;
}
-assumenosideeffects class android.util.Log {
    public static *** d(...);
    public static *** v(...);
    public static *** i(...);
}
