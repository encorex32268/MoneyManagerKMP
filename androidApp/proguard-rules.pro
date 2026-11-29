# Keep Room database, entities, DAOs, and constructors
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keep class * implements androidx.room.RoomDatabaseConstructor { *; }
-dontwarn androidx.room.**

# Keep kotlinx.serialization serializers & @Serializable models
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class core.domain.model.**$$serializer { *; }
-keep,includedescriptorclasses class feature.home.presentation.navigation.**$$serializer { *; }
-keep,includedescriptorclasses class feature.chart.presentation.navigation.**$$serializer { *; }
-keepclassmembers class * {
    @kotlinx.serialization.SerialName <fields>;
}

# Keep Koin & ViewModels
-keep class org.koin.** { *; }
-keep class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}

# Suppress R8 warnings for optional JVM/desktop/SLF4J references from KMP libraries
-dontwarn java.lang.instrument.**
-dontwarn org.slf4j.**
-dontwarn de.halfbit.csv.**
-dontwarn io.github.vinceglb.filekit.**
