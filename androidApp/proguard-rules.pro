# Keep Kotlin Serialization, Ktor, Coil, OkHttp, and Media3 classes intact under R8
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod, Exceptions, RuntimeVisibleAnnotations

# kotlinx.serialization
-keepclassmembers class * {
    @kotlinx.serialization.Serializable <fields>;
}
-keep,includedescriptorclasses class dev.couchplay.shared.model.**$$serializer { *; }
-keepclassmembers class dev.couchplay.shared.model.** {
    *** Companion;
}
-keepclasseswithmembers class dev.couchplay.shared.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class dev.couchplay.shared.data.**$$serializer { *; }
-keepclassmembers class dev.couchplay.shared.data.** {
    *** Companion;
}
-keepclasseswithmembers class dev.couchplay.shared.data.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class kotlinx.serialization.json.** { *; }

# Ktor + Coroutines + OkHttp + Coil 3 service loaders
-keep class io.ktor.** { *; }
-dontwarn io.ktor.**
-keep class coil3.** { *; }
-dontwarn coil3.**
-keep class okhttp3.** { *; }
-dontwarn okhttp3.**
-keep class okio.** { *; }
-dontwarn okio.**
-dontwarn org.slf4j.**
-dontwarn java.lang.invoke.**
-dontwarn org.bouncycastle.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**

# Media3 / ExoPlayer + Jellyfin FFmpeg Audio Decoder (loaded via reflection by DefaultRenderersFactory)
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**
-keep class org.jellyfin.media3.** { *; }
-dontwarn org.jellyfin.media3.**

# WebView @JavascriptInterface bridges (used for TV sign-in keyboard trigger)
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
