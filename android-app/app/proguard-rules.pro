# Keep kotlinx.serialization generated serializers for catalog/network models.
-keepattributes *Annotation*, InnerClasses, EnclosingMethod, Signature
-keepclassmembers class com.tvappstore.tv.** {
    *** Companion;
}
-keepclasseswithmembers class com.tvappstore.tv.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.tvappstore.tv.**$$serializer { *; }

# Room generated implementations are referenced from generated code, keep them safe.
-keep class * extends androidx.room.RoomDatabase

# OkHttp optional platform classes that R8 warns about when absent.
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn javax.annotation.**
