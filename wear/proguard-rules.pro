# kotlinx.serialization: keep generated serializers of wear and core models.
-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod
-keepclassmembers class com.zailinn.c001apk.** {
    *** Companion;
}
-keepclasseswithmembers class com.zailinn.c001apk.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# GeckoView relies heavily on JNI callbacks and reflection across org.mozilla.**
-keep class org.mozilla.** { *; }
-keep interface org.mozilla.** { *; }
-dontwarn org.mozilla.**

# Coil / OkHttp / TLS optional providers
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn javax.annotation.**
