# Share N Care ProGuard rules

# Keep data models for Gson serialization
-keepclassmembers class com.sharencare.app.data.remote.api.** { *; }
-keepclassmembers class com.sharencare.app.data.webrtc.** { *; }
-keepclassmembers class com.sharencare.app.domain.model.** { *; }

# Keep WebRTC classes
-keep class org.webrtc.** { *; }
-dontwarn org.webrtc.**

# Keep Room entities
-keep class com.sharencare.app.data.local.entities.** { *; }

# Keep Hilt generated code
-keep class dagger.hilt.** { *; }
-dontwarn dagger.hilt.**

# Keep OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
-keepnames class okhttp3.internal.publicsuffix.PublicSuffixDatabase

# Keep Retrofit
-keepattributes Signature
-keepattributes *Annotation*
-keep class retrofit2.** { *; }

# Keep JWT
-keep class io.jsonwebtoken.** { *; }
-dontwarn io.jsonwebtoken.**

# Keep Gson
-keep class com.google.gson.** { *; }
-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName <fields>;
}

# Remove logging in release
-assumenosideeffects class android.util.Log {
    public static *** d(...);
    public static *** v(...);
}

# Keep accessibility service
-keep class com.sharencare.app.service.ShareNAccessibilityService { *; }
