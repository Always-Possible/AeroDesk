# AeroDesk ProGuard / R8 rules (Always Possible)

# Preserve AeroDesk app, profiler, privilege bridge, host bridge, backend stubs, and manifests
-keep class com.alwayspossible.aerodesk.** { *; }
-keep class androidx.core.content.FileProvider { *; }
-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod

# Preserve Android SDK org.json & EGL/GLES interop classes
-keep class org.json.** { *; }
-keep class android.opengl.** { *; }

# Keep Kotlin coroutines & Compose runtime metadata intact
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-dontwarn java.lang.instrument.**
-dontwarn sun.misc.Unsafe
