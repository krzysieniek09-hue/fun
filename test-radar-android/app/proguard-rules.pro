# Keep kotlinx.serialization serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.testradar.app.data.**$$serializer { *; }
-keepclassmembers class com.testradar.app.data.** {
    *** Companion;
}
-keep,includedescriptorclasses class com.testradar.app.util.**$$serializer { *; }
-keepclassmembers class com.testradar.app.util.** {
    *** Companion;
}
