# Keep kotlinx.serialization classes
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.lukasschwei.diceroller.**$$serializer { *; }
-keepclassmembers class com.lukasschwei.diceroller.** {
    *** Companion;
}
-keepclasseswithmembers class com.lukasschwei.diceroller.** {
    kotlinx.serialization.KSerializer serializer(...);
}
