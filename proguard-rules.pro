# --- Application entry point ------------------------------
-keep class com.caprinelogic.relay.MainKt {
    public static void main(java.lang.String[]);
}

# --- Attributes (stack traces, annotations, generics) -----
-keepattributes SourceFile,LineNumberTable
-keepattributes *Annotation*,InnerClasses,EnclosingMethod,Signature

# --- Eclipse SWT and JFace --------------------------------
# SWT native code looks up classes and members by name
-keep class org.eclipse.swt.** { *; }

# NLS assigns message fields by reflection, using their names
-keepclassmembers class * extends org.eclipse.osgi.util.NLS {
    public static java.lang.String *;
}

# --- JNA --------------------------------------------------
-keep class com.sun.jna.** { *; }

# Native library mappings
-keep,includedescriptorclasses class * implements com.sun.jna.Library { *; }
-keep,includedescriptorclasses interface * extends com.sun.jna.Library { *; }

# Structures and callbacks
-keepclassmembers class * extends com.sun.jna.Structure {
    public <fields>;
    public <init>(...);
}
-keepclassmembers class * implements com.sun.jna.Callback { *; }

# --- kotlinx.serialization --------------------------------
# Library companions and serializer() methods
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Application serializers
-keep,includedescriptorclasses class com.caprinelogic.**$$serializer { *; }
-keepclassmembers class com.caprinelogic.** {
    *** Companion;
}
-keepclasseswithmembers class com.caprinelogic.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# --- Suppressed warnings and notes ------------------------
-dontwarn org.eclipse.swt.**
-dontwarn com.sun.jna.**
# Development-time annotations, not needed when the app runs
-dontwarn org.eclipse.pde.api.tools.annotations.**
-dontwarn org.osgi.annotation.**
-dontnote kotlinx.serialization.AnnotationsKt
