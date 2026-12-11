# kotlinx.serialization：保留生成的 serializer 与 Companion
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class **$$serializer { *; }
-keepclasseswithmembers class top.jorinedu.yilinreading.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclassmembers class top.jorinedu.yilinreading.core.model.** {
    *** Companion;
}
-keepclasseswithmembers class top.jorinedu.yilinreading.core.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Media3 / ExoPlayer 反射访问
-dontwarn androidx.media3.**

# Ktor + OkHttp
-dontwarn org.slf4j.**
-dontwarn kotlinx.coroutines.debug.**
