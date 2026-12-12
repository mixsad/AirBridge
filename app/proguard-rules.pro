# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses, Signature, RuntimeVisible*Annotations, AnnotationDefault
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { *** Companion; }
-keep,includedescriptorclasses class com.airbridge.relay.**$$serializer { *; }
-keepclassmembers class com.airbridge.relay.** { *** Companion; }
-keepclasseswithmembers class com.airbridge.relay.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# javax.mail（android-mail）
-dontwarn javax.mail.**
-dontwarn com.sun.mail.**
-keep class javax.mail.** { *; }
-keep class com.sun.mail.** { *; }

# OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
