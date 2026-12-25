# Preserve libXlorie JNI classes, native methods, and callbacks
-keep class com.termux.x11.** { *; }
-keep class com.alwayspossible.aerodesk.x11.** { *; }
-keepclasseswithmembernames class * {
    native <methods>;
}
