# ============================================================
# Brahmastra Launcher ProGuard / R8 Rules
# ============================================================
# Rely on AndroidX/Material consumer ProGuard rules and AGP's
# aapt2-generated keep rules for manifest components.
# Only keep classes loaded via reflection or serialization here.

# Loaded via Class.forName() in TrampolineActivity
-keep class com.example.brahmastra.services.KioskPersistenceService { *; }

# Keep Device Admin Receiver metadata/entry points
-keep class com.example.brahmastra.receivers.BrahmastraDeviceAdminReceiver { *; }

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

# Keep annotations and generic signatures
-keepattributes *Annotation*
-keepattributes Signature
-keepattributes Exceptions

# Keep line numbers for crash deobfuscation (archive mapping.txt per release)
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
