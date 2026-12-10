# kotlinx.serialization: keep generated serializers and companion objects.
-keepattributes *Annotation*, InnerClasses, Signature
-keepclassmembers class **$$serializer {
    *;
}
-keepclasseswithmembers class ** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class dev.zelect0r.zamr.data.**$$serializer {
    *;
}

# JavaScript interfaces are called by name from WebView pages.
-keepclassmembers class dev.zelect0r.zamr.data.KsuBridge {
    public *;
}
-keepclassmembers class dev.zelect0r.zamr.data.RootJsBridge {
    public *;
}

# NanoHTTPD serves WebUI files through reflection-free but anonymous classes;
# keep the implementation entry points stable.
-keep class fi.iki.elonen.** {
    *;
}
-dontwarn fi.iki.elonen.**

# Room-generated database implementations are instantiated via reflection
# (e.g. androidx.work.impl.WorkDatabase_Impl). R8 drops their no-arg
# constructor otherwise, crashing startup with NoSuchMethodException.
-keep class * extends androidx.room.RoomDatabase {
    *;
}
-keep class androidx.work.impl.WorkDatabase_Impl {
    *;
}

# Macrobenchmark instrumentation runs androidx.test inside the app process;
# R8 cannot see the test classpath, so keep the Kotlin stdlib internals it
# references (e.g. kotlin.jvm.internal.Intrinsics) and the tracing classes
# androidx.test uses (androidx.tracing.Trace). The androidx.test/org.junit
# rules are inert on release (classes not present in the app).
-keep class kotlin.** {
    *;
}
-keep class androidx.tracing.** {
    *;
}
-keep class androidx.test.** {
    *;
}
-keep class org.junit.** {
    *;
}
