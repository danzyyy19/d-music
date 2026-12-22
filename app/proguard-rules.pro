# D'Music Release R8 / ProGuard Configuration
# Aggressive minification + resource shrinking with safe keep rules for Kotlinx Serialization,
# Jetpack Media3 (ExoPlayer, SimpleCache, MediaLibraryService, Cast), OkHttp3, Coil 3, & Widgets.

-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod

# Entry points & Android components
-keep public class com.dmusic.app.MusicApplication { *; }
-keep public class com.dmusic.app.MainActivity { *; }
-keep public class com.dmusic.app.LockScreenActivity { *; }
-keep public class com.dmusic.app.core.player.MusicPlaybackService { *; }
-keep public class com.dmusic.app.widget.** { *; }

# Kotlinx Serialization (preserve @Serializable serializers & Companion factories)
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.dmusic.app.**$$serializer { *; }
-keepclassmembers class com.dmusic.app.** {
    *** Companion;
}
-keepclasseswithmembers class com.dmusic.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Media3 / ExoPlayer / Cast / MediaSession / SimpleCache
-keep class androidx.media3.cast.DefaultCastOptionsProvider { *; }
-keep class androidx.media3.ui.PlayerView { *; }
-keep class androidx.media3.exoplayer.** { *; }
-keep class androidx.media3.session.** { *; }
-dontwarn androidx.media3.**

# OkHttp3 / Okio optional platform TLS providers
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn javax.annotation.**
-dontwarn java.lang.invoke.StringConcatFactory

# Coil 3 image pipeline
-keep class coil3.** { *; }
-dontwarn coil3.**

# AndroidX JavaScriptEngine (YouTube Music EJS cipher solver)
-keep class androidx.javascriptengine.** { *; }
-dontwarn androidx.javascriptengine.**

# AndroidX ProfileInstaller (ART Baseline Profiles)
-keep class androidx.profileinstaller.** { *; }

# Keep enum values() / valueOf() for safe backup serialization
-keepclassmembers enum com.dmusic.app.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Strip verbose debug logging in release builds while keeping warn/error diagnostics
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}
