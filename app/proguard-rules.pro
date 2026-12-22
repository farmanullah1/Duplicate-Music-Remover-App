# Preserve line number information for crash stack traces without leaking source paths.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# ViewModel instantiation via ViewModelProvider
-keepclassmembers class * extends androidx.lifecycle.ViewModel {
    public <init>(...);
}

# Room generated database implementation & annotated schema classes
-keep class * extends androidx.room.RoomDatabase {
    <init>();
}
-keep class com.example.data.db.AppDatabase_Impl {
    <init>();
}
-keep @androidx.room.Entity class com.example.data.db.**
-keep @androidx.room.Dao interface com.example.data.db.**

# Coroutines dispatcher ServiceLoader & DataStore serializers
-keepnames class kotlinx.coroutines.android.AndroidDispatcherFactory
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory
-keepclassmembers class * implements androidx.datastore.core.Serializer {
    public *;
}

# Glance AppWidgets & WorkManager reflective constructors
-keep class * extends androidx.glance.appwidget.GlanceAppWidgetReceiver {
    public <init>();
}
-keep class * extends androidx.glance.appwidget.GlanceAppWidget {
    public <init>(...);
}
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Media3, ML Kit Text Recognition, Firebase AI Logic, and Firebase App Check
# rely on their bundled consumer ProGuard rules. Add only targeted rules here
# if R8 reports a specific missing class or reflection path.
