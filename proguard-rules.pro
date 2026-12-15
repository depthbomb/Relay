# Preserve your Main entry point and stack trace line numbers
-keep class com.caprinelogic.relay.MainKt {
    public static void main(java.lang.String[]);
}
-keepattributes SourceFile,LineNumberTable,*Annotation*,InnerClasses,EnclosingMethod,Signature

# Preserve Eclipse SWT widgets and native callbacks
-keep class org.eclipse.swt.** { *; }
-dontwarn org.eclipse.swt.**

# Preserve JNA native mappings, Library interfaces, Structures, and Callbacks
-keep class com.sun.jna.** { *; }
-keep,includedescriptorclasses class * implements com.sun.jna.Library {
    *;
}
-keep,includedescriptorclasses interface * extends com.sun.jna.Library {
    *;
}
-keepclassmembers class * extends com.sun.jna.Structure {
    public <fields>;
    public <init>(...);
}
-keepclassmembers class * implements com.sun.jna.Callback {
    *;
}
-dontwarn com.sun.jna.**

# Preserve kotlinx.serialization generated serializers and @Serializable companions
-keepattributes *Annotation*,InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.caprinelogic.**$$serializer { *; }
-keepclassmembers class com.caprinelogic.** {
    *** Companion;
}
-keepclasseswithmembers class com.caprinelogic.** {
    kotlinx.serialization.KSerializer serializer(...);
}
