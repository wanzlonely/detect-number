# MetaDetect — keep WebView bridge, BuildConfig, and auth models

# JavascriptInterface methods must keep their names (called from JS by string).
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Main activity + inner bridges
-keep class com.wadetector.app.MainActivity { *; }
-keep class com.wadetector.app.MainActivity$* { *; }
-keep class com.wadetector.app.AccountSessionStore { *; }

# BuildConfig fields read at runtime
-keep class com.wadetector.app.BuildConfig { *; }

# OkHttp / TLS
-dontwarn okhttp3.**
-dontwarn okio.**
-keep class okhttp3.internal.publicsuffix.PublicSuffixDatabase { *; }

# Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}

# Credentials / Google ID
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }

# Enums used in JSON-ish flows
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Line numbers for crash traces (optional, small size cost)
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
