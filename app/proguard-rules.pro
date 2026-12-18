# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Uncomment this to preserve the line number information for
# debugging stack traces.
#-keepattributes SourceFile,LineNumberTable

# If you keep the line number information, uncomment this to
# hide the original source file name.
#-renamesourcefileattribute SourceFile

# ============================================================
# Brahmastra Launcher ProGuard Rules
# ============================================================

# Keep native methods - prevent stripping
-keepclasseswithmembernames class * {
    native <methods>;
}

# Keep classes that load native libraries
-keep class * {
    static { System.loadLibrary(...); }
}

# Lottie animations - keep all classes
-keep class com.airbnb.lottie.** { *; }
-dontwarn com.airbnb.lottie.**

# AndroidX and Material Components
-keep class androidx.** { *; }
-keep class com.google.android.material.** { *; }
-dontwarn androidx.**
-dontwarn com.google.android.material.**

# Keep Device Admin Receiver
-keep class com.example.brahmastra.receivers.BrahmastraDeviceAdminReceiver { *; }

# Keep all Services
-keep class com.example.brahmastra.services.** { *; }

# Keep all Receivers
-keep class com.example.brahmastra.receivers.** { *; }

# Keep Permission Manager
-keep class com.example.brahmastra.managers.PermissionManager { *; }
-keep class com.example.brahmastra.managers.PermissionManager$** { *; }

# Keep Animation Utils
-keep class com.example.brahmastra.utils.AdvancedAnimationUtils { *; }
-keep class com.example.brahmastra.utils.AdvancedAnimationUtils$** { *; }

# Keep all Activities
-keep class com.example.brahmastra.**Activity { *; }

# Suppress warnings for missing native libraries
-dontwarn libpenguin
-dontnote libpenguin

# Keep RecyclerView adapters
-keep class com.example.brahmastra.adapters.** { *; }

# Keep model classes
-keep class com.example.brahmastra.models.** { *; }

# Keep Parcelable implementations
-keep class * implements android.os.Parcelable {
  public static final android.os.Parcelable$Creator *;
}

# Keep Serializable classes
-keepclassmembers class * implements java.io.Serializable {
    static final long serialVersionUID;
    private static final java.io.ObjectStreamField[] serialPersistentFields;
    !static !transient <fields>;
    private void writeObject(java.io.ObjectOutputStream);
    private void readObject(java.io.ObjectInputStream);
    java.lang.Object writeReplace();
    java.lang.Object readResolve();
}

# Keep enums
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Keep annotations
-keepattributes *Annotation*
-keepattributes Signature
-keepattributes Exceptions

# Keep line numbers for debugging
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
