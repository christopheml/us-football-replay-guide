# WorkManager instantiates ListenableWorker subclasses reflectively.
-keep class com.usfootballreplayguide.app.notifications.DigestWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# kotlinx.serialization generated serializers and Companion entry points.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class com.usfootballreplayguide.**$$serializer { *; }
-keepclassmembers class com.usfootballreplayguide.** {
    *** Companion;
}
-keepclasseswithmembers class com.usfootballreplayguide.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class com.usfootballreplayguide.core.data.remote.dto.FlexibleStringSerializer { *; }

# Keep Ktor / OkHttp optional platform integrations quiet under R8 full mode.
-dontwarn io.ktor.**
-dontwarn org.slf4j.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
