# AppGo ProGuard / R8 rules (keep rules for open-source native & JSON/XML stack)

# Preserve line numbers for readable crash reports
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# MapLibre Native (JNI callbacks & style/offline classes)
-keep class org.maplibre.android.** { *; }
-keep class org.maplibre.geojson.** { *; }
-dontwarn org.maplibre.android.**

# AndroidX / Compose / Coroutines
-dontwarn kotlinx.coroutines.**
-dontwarn org.xml.sax.**
-dontwarn javax.xml.parsers.**

# Keep Gson/org.json if referenced indirectly
-keep class org.json.** { *; }

# BRouter pure-Java offline routing engine
-keep class btools.** { *; }
-dontwarn btools.**
