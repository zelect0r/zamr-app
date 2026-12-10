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
