# JNI: the Rust library looks these symbols up by name.
-keep class com.healthcoach.app.core.NativeCore { *; }
-keepclasseswithmembernames class * { native <methods>; }

# kotlinx.serialization data classes
-keepattributes *Annotation*, InnerClasses
-keep,includedescriptorclasses class com.healthcoach.app.core.**$$serializer { *; }
-keepclassmembers class com.healthcoach.app.core.** { *** Companion; }
-keepclasseswithmembers class com.healthcoach.app.core.** { kotlinx.serialization.KSerializer serializer(...); }
