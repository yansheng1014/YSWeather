-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-repackageclasses 'o'
-allowaccessmodification

# Release 包彻底裁剪调试日志，降低体积与 I/O
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# kotlinx.serialization
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.ys.weather.model.**$$serializer { *; }
-keepclassmembers class com.ys.weather.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.ys.weather.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Wear OS Tile & Complication Services 入口保活
-keep class com.ys.weather.tile.** { *; }
-keep class com.ys.weather.complication.** { *; }
-keep class com.ys.weather.worker.** { *; }
