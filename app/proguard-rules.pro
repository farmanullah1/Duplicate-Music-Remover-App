# Preserve line number information for crash stack traces without leaking source paths.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Safai domain models, ViewModels & Room entities
-keepclassmembers class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}
-keep class com.example.data.db.entity.** { *; }
-keep class com.example.data.db.dao.** { *; }
-keep class com.example.domain.model.** { *; }

# Coroutines & DataStore
-keepnames class kotlinx.coroutines.android.AndroidDispatcherFactory
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory
-dontwarn kotlinx.coroutines.**
-keepclassmembers class * implements androidx.datastore.core.Serializer {
    public *;
}

# Media3 & Transformer
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

# Glance AppWidgets & WorkManager
-keep class * extends androidx.glance.appwidget.GlanceAppWidgetReceiver { *; }
-keep class * extends androidx.glance.appwidget.GlanceAppWidget { *; }
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# ExifInterface & ML Kit Text Recognition
-keep class androidx.exifinterface.media.ExifInterface { *; }
-keep class com.google.mlkit.vision.text.** { *; }
-dontwarn com.google.mlkit.**

# Firebase AI Logic & App Check (guarded runtime reflections)
-keep class com.google.firebase.ai.** { *; }
-keep class com.google.firebase.appcheck.** { *; }
-dontwarn com.google.firebase.**
